package com.example.expressivelauncher.ui.home

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import com.example.expressivelauncher.data.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.expressivelauncher.R
import com.example.expressivelauncher.ui.LocalHaptics
import com.example.expressivelauncher.ui.components.HapticGroup
import com.example.expressivelauncher.ui.components.HapticKind
import com.example.expressivelauncher.ui.components.LiquidSurface
import com.example.expressivelauncher.ui.theme.LocalThemeSpec
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.*

internal const val FREE_DOCK = "@dock"
internal const val FREE_KUMO = "@kumo"
internal const val FREE_SEARCH = "@search"

private fun Offset.turned(degrees: Float): Offset {
    val r = degrees * PI.toFloat() / 180f
    return Offset(x * cos(r) - y * sin(r), x * sin(r) + y * cos(r))
}

private fun normAngle(angle: Float): Float {
    var a = angle % 360f
    if (a > 180f) a -= 360f
    if (a < -180f) a += 360f
    return if (abs(a) < 0.001f) 0f else a
}

// Store only deviations from the grid, in fractions of the viewport.
internal data class FreePose(val x: Float = 0f, val y: Float = 0f, val scale: Float = 1f, val angle: Float = 0f) {
    fun shift(view: Size) = Offset(x * view.width, y * view.height)

    fun inverse(point: Offset, base: Rect, view: Size) =
        base.center + (point - base.center - shift(view)).turned(-angle) / scale

    fun transformOffset(offset: Offset) = offset.turned(angle) * scale - offset
    fun contains(point: Offset, base: Rect, view: Size) = base.contains(inverse(point, base, view))

    fun bounds(base: Rect, view: Size): Rect {
        val c = base.center + shift(view)
        val u = Offset(base.width * 0.5f, 0f).turned(angle) * scale
        val v = Offset(0f, base.height * 0.5f).turned(angle) * scale
        val half = Offset(abs(u.x) + abs(v.x), abs(u.y) + abs(v.y))
        return Rect(c - half, c + half)
    }

    fun moved(base: Rect, view: Size, pivot: Offset, pan: Offset, zoom: Float, turn: Float): FreePose {
        if (pan == Offset.Zero && zoom == 1f && turn == 0f) return this
        if (view.isEmpty() || !zoom.isFinite() || !turn.isFinite() || !pan.isFinite || !pivot.isFinite) return this
        val next = (scale * zoom).coerceIn(0.35f, 3f)
        val center = pivot + pan + (base.center + shift(view) - pivot).turned(turn) * (next / scale)
        return FreePose(
            (center.x.coerceIn(0f, view.width) - base.center.x) / view.width,
            (center.y.coerceIn(0f, view.height) - base.center.y) / view.height,
            next, normAngle(angle + turn),
        )
    }
}

internal class FreeLayout(context: Context) {
    private val store = context.getSharedPreferences("free_layout", Context.MODE_PRIVATE)
    private val poses = mutableStateMapOf<String, FreePose>()
    private val before = ArrayDeque<Change>()
    private val after = ArrayDeque<Change>()
    private data class Change(val key: String, val from: FreePose, val to: FreePose)
    val anchors = mutableStateMapOf<String, Rect>()
    var viewport by mutableStateOf(Size.Zero)
    var active by mutableStateOf(false)
        private set
    var paused by mutableStateOf(false)
    var selected by mutableStateOf<String?>(null)
    var inspectorOpen by mutableStateOf(true)
    var canUndo by mutableStateOf(false)
        private set
    var canRedo by mutableStateOf(false)
        private set

    init {
        for ((key, raw) in store.all) {
            val p = (raw as? String)?.split(',')?.map { it.toFloatOrNull() ?: Float.NaN } ?: continue
            if (p.size == 4 && p.all { it.isFinite() } && abs(p[0]) <= 1f && abs(p[1]) <= 1f && p[2] in 0.35f..3f) {
                poses[key] = FreePose(p[0], p[1], p[2], p[3])
            }
        }
    }

    fun start() {
        active = true
        paused = false
        selected = null
        inspectorOpen = true
    }

    fun finish() {
        val editor = store.edit().clear()
        for ((key, p) in poses) editor.putString(key, listOf(p.x, p.y, p.scale, p.angle).joinToString(","))
        editor.apply()
        active = false
        paused = false
        selected = null
        inspectorOpen = true
        before.clear()
        after.clear()
        updateHistory()
    }

    val hasTransforms by derivedStateOf { poses.isNotEmpty() }

    private fun clampPose(key: String, pose: FreePose): FreePose {
        val safeScale = pose.scale.coerceIn(0.35f, 3f).let { if (abs(it - 1f) < 0.0005f) 1f else it }
        val safeAngle = normAngle(pose.angle)
        if (viewport.isEmpty()) {
            return FreePose(pose.x.coerceIn(-1f, 1f), pose.y.coerceIn(-1f, 1f), safeScale, safeAngle)
        }
        val base = anchors[key]
        val rx = if (abs(pose.x * viewport.width) < 0.25f) 0f else pose.x
        val ry = if (abs(pose.y * viewport.height) < 0.25f) 0f else pose.y
        if (base == null) {
            return FreePose(rx.coerceIn(-1f, 1f), ry.coerceIn(-1f, 1f), safeScale, safeAngle)
        }
        val candidate = FreePose(rx, ry, safeScale, safeAngle)
        val rawCenter = base.center + candidate.shift(viewport)
        val cx = rawCenter.x.coerceIn(0f, viewport.width)
        val cy = rawCenter.y.coerceIn(0f, viewport.height)
        var nx = (cx - base.center.x) / viewport.width
        var ny = (cy - base.center.y) / viewport.height
        if (key == FREE_KUMO || key == FREE_DOCK || key == FREE_SEARCH) {
            val rect = FreePose(nx, ny, safeScale, safeAngle).bounds(base, viewport)
            val mx = min(rect.width, viewport.width) / 2f
            val my = min(rect.height, viewport.height) / 2f
            nx = (rect.center.x.coerceIn(mx, viewport.width - mx) - base.center.x) / viewport.width
            ny = (rect.center.y.coerceIn(my, viewport.height - my) - base.center.y) / viewport.height
        }
        if (abs(nx * viewport.width) < 0.25f) nx = 0f
        if (abs(ny * viewport.height) < 0.25f) ny = 0f
        return FreePose(nx, ny, safeScale, safeAngle)
    }

    operator fun get(key: String): FreePose {
        val pose = poses[key] ?: return FreePose()
        if (key != FREE_KUMO && key != FREE_DOCK && key != FREE_SEARCH) return pose
        val base = anchors[key] ?: return pose
        if (viewport.isEmpty()) return pose
        // Search and Kumo are anchored differently when changing themes. Keep the controls reachable.
        val rect = pose.bounds(base, viewport)
        val mx = min(rect.width, viewport.width) / 2f
        val my = min(rect.height, viewport.height) / 2f
        return pose.copy(
            x = (rect.center.x.coerceIn(mx, viewport.width - mx) - base.center.x) / viewport.width,
            y = (rect.center.y.coerceIn(my, viewport.height - my) - base.center.y) / viewport.height,
        )
    }
    fun changed(key: String) = poses.containsKey(key)
    fun put(key: String, value: FreePose) {
        if (value.x == 0f && value.y == 0f && value.angle == 0f && value.scale == 1f) poses.remove(key)
        else poses[key] = value
    }
    fun record(key: String, from: FreePose) {
        val applied = get(key)
        put(key, applied)
        if (from == applied) return
        before.addLast(Change(key, from, get(key)))
        if (before.size > 100) before.removeFirst()
        after.clear()
        updateHistory()
    }
    fun nudge(key: String, dxPx: Float = 0f, dyPx: Float = 0f, dScale: Float = 0f, dAngle: Float = 0f) {
        if (viewport.isEmpty()) return
        val cur = get(key)
        val next = clampPose(
            key,
            FreePose(
                cur.x + dxPx / viewport.width,
                cur.y + dyPx / viewport.height,
                cur.scale + dScale,
                cur.angle + dAngle,
            ),
        )
        put(key, next)
    }
    fun setExact(
        key: String,
        xPx: Float? = null,
        yPx: Float? = null,
        scalePct: Float? = null,
        angleDeg: Float? = null,
    ) {
        if (viewport.isEmpty()) return
        val initial = get(key)
        val next = clampPose(
            key,
            FreePose(
                xPx?.div(viewport.width) ?: initial.x,
                yPx?.div(viewport.height) ?: initial.y,
                scalePct?.div(100f) ?: initial.scale,
                angleDeg ?: initial.angle,
            ),
        )
        put(key, next)
        record(key, initial)
    }
    fun centerAxis(key: String, horizontal: Boolean) {
        if (viewport.isEmpty()) return
        val base = anchors[key] ?: return
        val initial = get(key)
        val next = clampPose(
            key,
            FreePose(
                if (horizontal) (viewport.width * 0.5f - base.center.x) / viewport.width else initial.x,
                if (!horizontal) (viewport.height * 0.5f - base.center.y) / viewport.height else initial.y,
                initial.scale,
                initial.angle,
            ),
        )
        put(key, next)
        record(key, initial)
    }
    private fun updateHistory() {
        canUndo = before.isNotEmpty()
        canRedo = after.isNotEmpty()
    }
    fun history(forward: Boolean) {
        val entry = (if (forward) after else before).removeLastOrNull() ?: return
        put(entry.key, if (forward) entry.to else entry.from)
        (if (forward) before else after).addLast(entry)
        selected = entry.key
        updateHistory()
    }
    fun reset() {
        val key = selected ?: return
        val previous = get(key)
        put(key, FreePose())
        record(key, previous)
    }

    fun pick(point: Offset, geometry: HomeGeometry): String? {
        fun hit(id: String) = anchors[id]?.let { get(id).contains(point, it, viewport) } == true
        for (id in listOf(FREE_KUMO, FREE_SEARCH, FREE_DOCK)) if (hit(id)) return id
        val page = geometry.items.filter { it.page == geometry.page && !it.inDock }.asReversed()
        return (page.firstOrNull { changed(it.id) && hit(it.id) } ?: page.firstOrNull { hit(it.id) })?.id
    }
}

@Composable
internal fun Modifier.freeElement(free: FreeLayout, key: String): Modifier {
    if (!free.active && !free.changed(key)) return this
    DisposableEffect(free, key) { onDispose { free.anchors.remove(key) } }
    return this
        .zIndex(if (free.changed(key)) 1f else 0f)
        .onGloballyPositioned {
            val center = it.localToRoot(Offset(it.size.width * 0.5f, it.size.height * 0.5f))
            val half = Offset(it.size.width / 2f, it.size.height / 2f)
            free.anchors[key] = Rect(center - half, center + half)
        }
        .graphicsLayer {
            val pose = free[key]
            val shift = pose.shift(free.viewport)
            translationX = shift.x
            translationY = shift.y
            rotationZ = pose.angle
            scaleX = pose.scale
            scaleY = pose.scale
        }
}

private fun FreePose.handle(base: Rect, view: Size) =
    base.center + shift(view) + (base.bottomRight - base.center).turned(angle) * scale

private enum class InspectorField { X, Y, SCALE, ANGLE }

@Composable
internal fun FreeLayoutOverlay(geometry: HomeGeometry) {
    val free = geometry.free
    val accent = MaterialTheme.colorScheme.primary
    val isGlass = LocalThemeSpec.current.glass
    val density = LocalDensity.current
    if (!free.paused) {
        Canvas(Modifier.fillMaxSize().zIndex(10f).pointerInput(free) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                down.consume()
                val old = free.selected
                val rect = old?.let { free.anchors[it] }
                val handle = old != null && rect != null &&
                    (free[old].handle(rect, free.viewport) - down.position).getDistance() <= 22.dp.toPx()
                val key = if (handle) old else free.pick(down.position, geometry)
                free.selected = key
                if (key == null) return@awaitEachGesture
                val base = free.anchors[key] ?: return@awaitEachGesture
                val initial = free[key]
                try {
                    do {
                        val event = awaitPointerEvent()
                        val pose = free[key]
                        val change = event.changes.first()
                        if (handle && event.changes.size == 1) {
                            val center = base.center + pose.shift(free.viewport)
                            val a = change.previousPosition - center
                            val b = change.position - center
                            if (a.getDistance() > 1f) {
                                val angle = atan2(a.x * b.y - a.y * b.x, a.x * b.x + a.y * b.y)
                                free.put(key, pose.moved(base, free.viewport, center, Offset.Zero,
                                    b.getDistance() / a.getDistance(), angle * 180f / PI.toFloat()))
                            }
                        } else {
                            free.put(key, pose.moved(base, free.viewport, event.calculateCentroid(false),
                                event.calculatePan(), event.calculateZoom(), event.calculateRotation()))
                        }
                        event.changes.forEach { it.consume() }
                    } while (event.changes.any { it.pressed })
                } finally {
                    free.record(key, initial)
                }
            }
        }) {
            val key = free.selected ?: return@Canvas
            val base = free.anchors[key] ?: return@Canvas
            val pose = free[key]
            val center = base.center + pose.shift(size)
            val extent = base.size * pose.scale
            if (abs(center.x - size.width * 0.5f) < 1.5f) {
                drawLine(
                    color = accent.copy(alpha = 0.80f),
                    start = Offset(size.width * 0.5f, 0f),
                    end = Offset(size.width * 0.5f, size.height),
                    strokeWidth = 1.25.dp.toPx(),
                )
            }
            if (abs(center.y - size.height * 0.5f) < 1.5f) {
                drawLine(
                    color = accent.copy(alpha = 0.80f),
                    start = Offset(0f, size.height * 0.5f),
                    end = Offset(size.width, size.height * 0.5f),
                    strokeWidth = 1.25.dp.toPx(),
                )
            }
            rotate(pose.angle, center) {
                val start = center - Offset(extent.width / 2, extent.height / 2)
                drawRoundRect(Color.Black.copy(alpha = 0.40f), start, extent, CornerRadius(14.dp.toPx()), Stroke(3.dp.toPx()))
                drawRoundRect(Color.White, start, extent, CornerRadius(14.dp.toPx()), Stroke(1.5.dp.toPx()))
            }
            val knob = pose.handle(base, size)
            drawCircle(Color.White, 11.dp.toPx(), knob)
            drawCircle(accent, 8.dp.toPx(), knob)
        }
        // Compact floating coordinate HUD above (or below) the selected item.
        val hudKey = free.selected
        val hudBase = hudKey?.let { free.anchors[it] }
        if (hudKey != null && hudBase != null && !free.viewport.isEmpty()) {
            val pose = free[hudKey]
            val vp = free.viewport
            val bounds = pose.bounds(hudBase, vp)
            val xPx = (pose.x * vp.width).roundToInt()
            val yPx = (pose.y * vp.height).roundToInt()
            val scalePct = (pose.scale * 100f).roundToInt()
            val angleDeg = normAngle(pose.angle).roundToInt()
            val label = buildString {
                append("X ").append(xPx).append("  Y ").append(yPx).append("  ").append(scalePct).append('%')
                if (angleDeg != 0) append("  ").append(angleDeg).append('°')
            }
            val hudH = with(density) { 26.dp.roundToPx() }
            val gap = with(density) { 8.dp.roundToPx() }
            val topEdge = with(density) { 76.dp.roundToPx() }
            val placeAbove = bounds.top - gap - hudH > topEdge
            val rawY = if (placeAbove) bounds.top - gap - hudH else bounds.bottom + gap
            var hudWidth by remember { mutableIntStateOf(0) }
            val maxX = (vp.width - hudWidth).coerceAtLeast(0f)
            val posX = (bounds.center.x - hudWidth / 2f).coerceIn(0f, maxX).roundToInt()
            val posY = rawY.coerceIn(topEdge.toFloat(), (vp.height - hudH - gap).coerceAtLeast(0f)).roundToInt()
            Box(
                Modifier
                    .zIndex(12f)
                    .offset { IntOffset(posX, posY) }
                    .onSizeChanged { hudWidth = it.width }
                    .clip(CircleShape)
                    .background(Color(0xF2111318))
                    .border(0.75.dp, Color.White.copy(alpha = 0.24f), CircleShape)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    color = Color.White,
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                )
            }
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize().zIndex(15f).windowInsetsPadding(WindowInsets.safeDrawing).padding(6.dp)) {
        var offset by remember { mutableStateOf(Offset.Zero) }
        var measured by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
        val roomX = (constraints.maxWidth - measured.width).coerceAtLeast(0).toFloat()
        val roomY = (constraints.maxHeight - measured.height).coerceAtLeast(0).toFloat()
        val bar = Modifier
            .offset { IntOffset((roomX / 2 + offset.x).coerceIn(0f, roomX).roundToInt(), offset.y.coerceIn(0f, roomY).roundToInt()) }
            .onSizeChanged { measured = it }
            .pointerInput(roomX, roomY) {
                detectDragGestures { event, delta ->
                    event.consume()
                    offset = Offset((offset.x + delta.x).coerceIn(-roomX / 2, roomX / 2), (offset.y + delta.y).coerceIn(0f, roomY))
                }
            }
        val controls: @Composable () -> Unit = {
            Row(Modifier.padding(horizontal = 8.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.DragIndicator, null, Modifier.size(20.dp))
                IconButton({ free.history(false) }, enabled = free.canUndo) {
                    Icon(Icons.AutoMirrored.Rounded.Undo, stringResource(R.string.free_undo))
                }
                IconButton({ free.history(true) }, enabled = free.canRedo) {
                    Icon(Icons.AutoMirrored.Rounded.Redo, stringResource(R.string.free_redo))
                }
                if (!free.paused && free.selected != null) {
                    val activeTint = if (free.inspectorOpen) accent else LocalContentColor.current
                    IconButton({ free.inspectorOpen = !free.inspectorOpen }) {
                        Icon(Icons.Rounded.Tune, stringResource(R.string.free_inspector), tint = activeTint)
                    }
                    IconButton({ free.reset() }, enabled = free.changed(free.selected!!)) {
                        Icon(Icons.Rounded.RestartAlt, stringResource(R.string.reset))
                    }
                }
                IconButton({ free.paused = !free.paused; free.selected = null }) {
                    if (free.paused) Icon(Icons.Rounded.PlayArrow, stringResource(R.string.free_resume))
                    else Icon(Icons.Rounded.Pause, stringResource(R.string.free_pause))
                }
                if (free.paused) {
                    IconButton({ free.finish() }) {
                        Icon(Icons.Rounded.Close, stringResource(R.string.free_save_close))
                    }
                }
            }
        }
        if (isGlass) {
            LiquidSurface(CircleShape, bar, clearTint = Color.Black, tintAlphaOverride = 0.55f,
                contentColor = Color.White, shadow = false) { controls() }
        } else {
            Surface(bar, CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh, shadowElevation = 5.dp) { controls() }
        }

        val selKey = free.selected
        if (!free.paused && selKey != null && free.inspectorOpen) {
            val base = free.anchors[selKey]
            val pose = free[selKey]
            val imeVisible = WindowInsets.ime.getBottom(density) > 0
            val centerY = if (base != null) base.center.y + pose.shift(free.viewport).y else 0f
            val dockTop = !imeVisible && !free.viewport.isEmpty() && centerY > free.viewport.height * 0.58f
            val inspectorModifier = Modifier
                .align(if (dockTop) Alignment.TopCenter else Alignment.BottomCenter)
                .then(if (dockTop) Modifier.padding(top = 60.dp) else Modifier.imePadding().padding(bottom = 4.dp))
                .widthIn(max = 400.dp)
                .fillMaxWidth()
                .padding(horizontal = 4.dp)
            FreePrecisionInspector(
                free = free,
                selectedKey = selKey,
                isGlass = isGlass,
                accent = accent,
                modifier = inspectorModifier,
            )
        }
    }
}

@Composable
private fun FreePrecisionInspector(
    free: FreeLayout,
    selectedKey: String,
    isGlass: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    val haptics = LocalHaptics.current
    var stepPx by remember { mutableIntStateOf(1) }
    var editingField by remember { mutableStateOf<InspectorField?>(null) }
    var inputText by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(selectedKey) {
        editingField = null
        inputText = ""
    }
    LaunchedEffect(editingField) {
        if (editingField != null) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    val vp = free.viewport
    val pose = free[selectedKey]
    val xPx = (pose.x * vp.width).roundToInt()
    val yPx = (pose.y * vp.height).roundToInt()
    val scalePct = (pose.scale * 100f).roundToInt()
    val angleDeg = normAngle(pose.angle).roundToInt()

    val scaleStepPct = when (stepPx) {
        1 -> 1
        5 -> 5
        else -> 10
    }
    val angleStepDeg = when (stepPx) {
        1 -> 1f
        5 -> 5f
        else -> 15f
    }

    fun startEdit(field: InspectorField) {
        if (editingField == field) {
            editingField = null
            focusManager.clearFocus()
            return
        }
        inputText = when (field) {
            InspectorField.X -> xPx.toString()
            InspectorField.Y -> yPx.toString()
            InspectorField.SCALE -> scalePct.toString()
            InspectorField.ANGLE -> angleDeg.toString()
        }
        editingField = field
    }

    fun applyEdit() {
        val field = editingField ?: return
        val parsed = inputText.trim().replace(',', '.').toFloatOrNull()
        if (parsed != null && parsed.isFinite()) {
            when (field) {
                InspectorField.X -> free.setExact(selectedKey, xPx = parsed)
                InspectorField.Y -> free.setExact(selectedKey, yPx = parsed)
                InspectorField.SCALE -> free.setExact(selectedKey, scalePct = parsed)
                InspectorField.ANGLE -> free.setExact(selectedKey, angleDeg = parsed)
            }
            haptics.play(HapticKind.TICK, HapticGroup.TOUCH)
        }
        editingField = null
        focusManager.clearFocus()
    }

    val onCard = if (isGlass) Color.White else MaterialTheme.colorScheme.onSurface
    val subtleBg = if (isGlass) Color.White.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceContainerHighest
    val onAccent = if (accent.luminance() > 0.55f) Color(0xFF111111) else Color.White
    val shape = RoundedCornerShape(24.dp)

    val touchGuard = modifier.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                awaitPointerEvent().changes.forEach { it.consume() }
            }
        }
    }

    val content: @Composable () -> Unit = {
        Column(
            Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Row 1: Step selector + center helpers + collapse
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                for (step in listOf(1, 5, 10, 25)) {
                    val active = stepPx == step
                    Box(
                        Modifier
                            .clip(CircleShape)
                            .background(if (active) accent else subtleBg)
                            .clickable {
                                haptics.play(HapticKind.TICK, HapticGroup.TOUCH)
                                stepPx = step
                            }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "${step}px",
                            color = if (active) onAccent else onCard,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                IconButton(
                    onClick = {
                        haptics.play(HapticKind.TICK, HapticGroup.TOUCH)
                        free.centerAxis(selectedKey, horizontal = true)
                    },
                    modifier = Modifier.size(34.dp),
                ) {
                    Icon(
                        Icons.Rounded.AlignHorizontalCenter,
                        stringResource(R.string.free_center_x),
                        tint = onCard,
                        modifier = Modifier.size(18.dp),
                    )
                }
                IconButton(
                    onClick = {
                        haptics.play(HapticKind.TICK, HapticGroup.TOUCH)
                        free.centerAxis(selectedKey, horizontal = false)
                    },
                    modifier = Modifier.size(34.dp),
                ) {
                    Icon(
                        Icons.Rounded.AlignVerticalCenter,
                        stringResource(R.string.free_center_y),
                        tint = onCard,
                        modifier = Modifier.size(18.dp),
                    )
                }
                IconButton(
                    onClick = {
                        editingField = null
                        focusManager.clearFocus()
                        free.inspectorOpen = false
                    },
                    modifier = Modifier.size(34.dp),
                ) {
                    Icon(
                        Icons.Rounded.KeyboardArrowDown,
                        stringResource(R.string.free_inspector),
                        tint = onCard,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            // Row 2: 4 tappable Figma numeric value boxes
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                NumericFieldChip("X", "${xPx}px", editingField == InspectorField.X, accent, subtleBg, onCard, Modifier.weight(1f)) {
                    startEdit(InspectorField.X)
                }
                NumericFieldChip("Y", "${yPx}px", editingField == InspectorField.Y, accent, subtleBg, onCard, Modifier.weight(1f)) {
                    startEdit(InspectorField.Y)
                }
                NumericFieldChip("%", "$scalePct%", editingField == InspectorField.SCALE, accent, subtleBg, onCard, Modifier.weight(1f)) {
                    startEdit(InspectorField.SCALE)
                }
                NumericFieldChip("°", "$angleDeg°", editingField == InspectorField.ANGLE, accent, subtleBg, onCard, Modifier.weight(1f)) {
                    startEdit(InspectorField.ANGLE)
                }
            }

            // Inline exact-value input row when a field chip is active
            val activeField = editingField
            if (activeField != null) {
                val fieldLabel = when (activeField) {
                    InspectorField.X -> "X (px)"
                    InspectorField.Y -> "Y (px)"
                    InspectorField.SCALE -> "${stringResource(R.string.free_size)} (%)"
                    InspectorField.ANGLE -> "${stringResource(R.string.free_angle)} (°)"
                }
                val allowNegative = activeField != InspectorField.SCALE
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(subtleBg)
                        .border(1.dp, accent.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        fieldLabel,
                        color = onCard.copy(alpha = 0.72f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    BasicTextField(
                        value = inputText,
                        onValueChange = { next ->
                            if (next.length <= 7 && next.all { it.isDigit() || it == '-' || it == '.' }) {
                                inputText = next
                            }
                        },
                        singleLine = true,
                        textStyle = LocalTextStyle.current.copy(
                            color = onCard,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.End,
                        ),
                        cursorBrush = SolidColor(accent),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(onDone = { applyEdit() }),
                        modifier = Modifier.weight(1f).focusRequester(focusRequester),
                    )
                    if (allowNegative) {
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(onCard.copy(alpha = 0.12f))
                                .clickable {
                                    inputText = if (inputText.startsWith("-")) inputText.drop(1)
                                    else "-$inputText"
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("±", color = onCard, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(accent)
                            .clickable { applyEdit() }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.Check,
                            stringResource(R.string.free_apply),
                            tint = onAccent,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }

            // Row 3: Hold-to-repeat D-pad + Scale/Angle steppers
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Compact cross D-pad
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    HoldRepeatButton(
                        free = free,
                        selectedKey = selectedKey,
                        bg = subtleBg,
                        modifier = Modifier.size(34.dp),
                        onStep = { free.nudge(selectedKey, dyPx = -stepPx.toFloat()) },
                    ) {
                        Icon(Icons.Rounded.KeyboardArrowUp, null, tint = onCard, modifier = Modifier.size(20.dp))
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(26.dp),
                    ) {
                        HoldRepeatButton(
                            free = free,
                            selectedKey = selectedKey,
                            bg = subtleBg,
                            modifier = Modifier.size(34.dp),
                            onStep = { free.nudge(selectedKey, dxPx = -stepPx.toFloat()) },
                        ) {
                            Icon(Icons.Rounded.KeyboardArrowLeft, null, tint = onCard, modifier = Modifier.size(20.dp))
                        }
                        HoldRepeatButton(
                            free = free,
                            selectedKey = selectedKey,
                            bg = subtleBg,
                            modifier = Modifier.size(34.dp),
                            onStep = { free.nudge(selectedKey, dxPx = stepPx.toFloat()) },
                        ) {
                            Icon(Icons.Rounded.KeyboardArrowRight, null, tint = onCard, modifier = Modifier.size(20.dp))
                        }
                    }
                    HoldRepeatButton(
                        free = free,
                        selectedKey = selectedKey,
                        bg = subtleBg,
                        modifier = Modifier.size(34.dp),
                        onStep = { free.nudge(selectedKey, dyPx = stepPx.toFloat()) },
                    ) {
                        Icon(Icons.Rounded.KeyboardArrowDown, null, tint = onCard, modifier = Modifier.size(20.dp))
                    }
                }

                // Right side: Size (%) and Angle (°) steppers
                Column(
                    Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StepperRow(
                        free = free,
                        selectedKey = selectedKey,
                        label = stringResource(R.string.free_size),
                        value = "$scalePct%",
                        bg = subtleBg,
                        ink = onCard,
                        onMinus = { free.nudge(selectedKey, dScale = -scaleStepPct / 100f) },
                        onPlus = { free.nudge(selectedKey, dScale = scaleStepPct / 100f) },
                    )
                    StepperRow(
                        free = free,
                        selectedKey = selectedKey,
                        label = stringResource(R.string.free_angle),
                        value = "$angleDeg°",
                        bg = subtleBg,
                        ink = onCard,
                        onMinus = { free.nudge(selectedKey, dAngle = -angleStepDeg) },
                        onPlus = { free.nudge(selectedKey, dAngle = angleStepDeg) },
                    )
                }
            }
        }
    }

    if (isGlass) {
        LiquidSurface(
            shape = shape,
            modifier = touchGuard,
            clearTint = Color.Black,
            tintAlphaOverride = 0.68f,
            contentColor = Color.White,
            shadow = false,
            blockTouches = false,
        ) { content() }
    } else {
        Surface(
            modifier = touchGuard,
            shape = shape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shadowElevation = 6.dp,
        ) { content() }
    }
}

@Composable
private fun NumericFieldChip(
    prefix: String,
    value: String,
    selected: Boolean,
    accent: Color,
    bg: Color,
    ink: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Row(
        modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) accent.copy(alpha = 0.22f) else bg)
            .border(
                width = if (selected) 1.dp else 0.dp,
                color = if (selected) accent else Color.Transparent,
                shape = RoundedCornerShape(10.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            prefix,
            color = if (selected) accent else ink.copy(alpha = 0.58f),
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
        )
        Text(
            value,
            color = ink,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
private fun StepperRow(
    free: FreeLayout,
    selectedKey: String,
    label: String,
    value: String,
    bg: Color,
    ink: Color,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        HoldRepeatButton(
            free = free,
            selectedKey = selectedKey,
            bg = ink.copy(alpha = 0.10f),
            modifier = Modifier.size(32.dp),
            onStep = onMinus,
        ) {
            Icon(Icons.Rounded.Remove, null, tint = ink, modifier = Modifier.size(18.dp))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, color = ink.copy(alpha = 0.60f), fontSize = 10.sp, lineHeight = 11.sp)
            Text(value, color = ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, lineHeight = 14.sp)
        }
        HoldRepeatButton(
            free = free,
            selectedKey = selectedKey,
            bg = ink.copy(alpha = 0.10f),
            modifier = Modifier.size(32.dp),
            onStep = onPlus,
        ) {
            Icon(Icons.Rounded.Add, null, tint = ink, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun HoldRepeatButton(
    free: FreeLayout,
    selectedKey: String,
    bg: Color,
    modifier: Modifier = Modifier,
    onStep: () -> Unit,
    content: @Composable () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val haptics = LocalHaptics.current
    val currentStep by rememberUpdatedState(onStep)
    var pressed by remember { mutableStateOf(false) }

    Box(
        modifier
            .clip(CircleShape)
            .background(if (pressed) bg.copy(alpha = (bg.alpha + 0.22f).coerceAtMost(1f)) else bg)
            .pointerInput(free, selectedKey) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    pressed = true
                    val initial = free[selectedKey]
                    currentStep()
                    haptics.play(HapticKind.TICK, HapticGroup.TOUCH)
                    val repeater = scope.launch {
                        delay(340L)
                        while (true) {
                            currentStep()
                            delay(55L)
                        }
                    }
                    try {
                        waitForUpOrCancellation()
                    } finally {
                        repeater.cancel()
                        pressed = false
                        free.record(selectedKey, initial)
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}
