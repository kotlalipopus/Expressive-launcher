package com.example.expressivelauncher.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.expressivelauncher.ui.LocalHaptics
import com.example.expressivelauncher.ui.LocalSettings
import io.github.fletchmckee.liquid.LiquidState
import io.github.fletchmckee.liquid.liquid
import kotlin.math.roundToInt

internal val segmentTextStyle = androidx.compose.ui.text.TextStyle(
    fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center,
)

/** One moving lens for a small, mutually exclusive set. Commit only on release. */
@Composable
internal fun GlassSegments(
    labels: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    surface: Color,
    ink: Color,
    dark: Boolean,
    modifier: Modifier,
    source: LiquidState? = null,
    icons: List<ImageVector>? = null,
    allowPageScroll: Boolean = false,
) {
    val count = labels.size
    require(count >= 2 && selected in labels.indices)
    val last = count - 1
    val haptics = LocalHaptics.current
    val fx = com.example.expressivelauncher.ui.LocalFx.current
    val motion = !fx.lite && !fx.reducedAnim
    val strength = LocalSettings.current.glassHighlightStrength
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val select by rememberUpdatedState(onSelect)
    var finger by remember { mutableStateOf<Float?>(null) }
    val resting = (if (rtl) last - selected else selected).toFloat()
    val target = finger ?: resting
    val position = if (motion) animateFloatAsState(
        target, spring(if (finger == null) 0.77f else 1f, if (finger == null) 480f else 1650f),
        label = "profilePosition",
    ) else rememberUpdatedState(target)
    val lift = if (motion) animateFloatAsState(
        if (finger != null) 1f else 0f, spring(0.78f, 600f), label = "profileLift",
    ) else rememberUpdatedState(0f)
    val accent = com.example.expressivelauncher.ui.theme.glassAccentColors().tint
    val fluidity = LocalSettings.current.glassFluidity
    val glass = if (source != null) {
        Modifier.liquid(source) {
            shape = CircleShape
            frost = 12.dp
            refraction = 0.5f
            curve = (0.16f * fluidity).coerceIn(0.005f, 0.45f)
            edge = (0.06f * strength).coerceIn(0.005f, 0.18f)
            dispersion = 0f
            saturation = 1.04f
            tint = surface.copy(alpha = if (dark) 0.70f else 0.80f)
        }
    } else Modifier
    Box(
        modifier.menuEdge(CircleShape, strength).background(surface, CircleShape).then(glass),
        propagateMinConstraints = true,
    ) {
        Box(
            Modifier.fillMaxSize().padding(4.dp).selectableGroup()
                .pointerInput(selected, count, rtl, allowPageScroll) {
                    awaitEachGesture {
                        val down = awaitFirstDown(pass = PointerEventPass.Initial)
                        if (!allowPageScroll) down.consume()
                        val slot = (size.width.toFloat() / count).coerceAtLeast(1f)
                        val initial = (down.position.x / slot).toInt().coerceIn(0, last)
                        var marked = initial
                        var dragging = false
                        finger = initial.toFloat()
                        try {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (change.isConsumed || event.changes.size > 1) break
                                val delta = change.position - down.position
                                val ax = kotlin.math.abs(delta.x)
                                val ay = kotlin.math.abs(delta.y)
                                if (ay > size.height * 1.6f) break
                                // Yield vertical gestures to the settings page before claiming a drag.
                                if (allowPageScroll && !dragging && ay > viewConfiguration.touchSlop && ay > ax) break
                                if (ax > viewConfiguration.touchSlop) dragging = true
                                if (dragging || !allowPageScroll || !change.pressed) change.consume()
                                if (dragging) {
                                    val next = (initial + delta.x / slot).coerceIn(0f, last.toFloat())
                                    finger = next
                                    val side = next.roundToInt()
                                    if (side != marked) {
                                        haptics.play(HapticKind.TICK, HapticGroup.TOUCH)
                                        marked = side
                                    }
                                }
                                if (!change.pressed) {
                                    val result = if (rtl) last - marked else marked
                                    if (!dragging) haptics.play(HapticKind.CLICK, HapticGroup.TOUCH)
                                    if (result != selected) select(result)
                                    break
                                }
                            }
                        } finally {
                            finger = null
                        }
                    }
                },
        ) {
            val lens = Modifier.align(Alignment.CenterStart).fillMaxWidth(1f / count).fillMaxHeight()
                .graphicsLayer {
                    val travel = kotlin.math.abs(target - position.value).coerceAtMost(0.55f)
                    translationX = (position.value - if (rtl) last.toFloat() else 0f) * size.width
                    scaleX = 1f + lift.value * 0.055f + travel * 0.30f
                    scaleY = 1f + lift.value * 0.27f - travel * 0.13f
                }
            Box(lens.graphicsLayer {
                alpha = 1f - lift.value.coerceIn(0f, 1f) * 0.80f
            }.background(
                if (allowPageScroll && !dark) Color.White else ink.copy(alpha = if (dark) 0.15f else 0.09f),
                CircleShape,
            ))
            if (motion) Box(lens.graphicsLayer {
                alpha = lift.value.coerceIn(0f, 1f)
                shadowElevation = if (dark) 0f else 6.dp.toPx()
                shape = CircleShape
            }.then(if (dark) Modifier else Modifier.panelEdge(CircleShape, strength, gloss = true))
                .background(ink.copy(alpha = if (dark) 0.10f else 0.09f), CircleShape))
            val mask = remember { Path() }
            Row(Modifier.fillMaxSize().drawWithContent {
                val raised = lift.value.coerceIn(0f, 1f)
                if (raised < 0.01f) {
                    drawContent()
                } else {
                    val slot = size.width / count
                    val focus = Offset(slot * (0.5f + position.value), center.y)
                    val radius = center.y * (1f + 0.27f * raised)
                    val span = slot * (0.5f + 0.0275f * raised)
                    mask.rewind()
                    mask.addRoundRect(RoundRect(focus.x - span, focus.y - radius,
                        focus.x + span, focus.y + radius, CornerRadius(radius)))
                    clipPath(mask, ClipOp.Difference) { this@drawWithContent.drawContent() }
                    clipPath(mask) {
                        scale(1f + 0.11f * raised, pivot = focus) { this@drawWithContent.drawContent() }
                    }
                }
            }) {
                for (i in labels.indices) {
                    val marked = if (rtl) last - target.roundToInt() else target.roundToInt()
                    val tint = if (i == marked) accent else ink
                    Row(
                        Modifier.weight(1f).fillMaxHeight().clip(CircleShape)
                            .selectable(selected == i, role = if (allowPageScroll) Role.RadioButton else Role.Tab) { select(i) },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                    ) {
                        if (icons != null) Icon(icons[i], null,
                            modifier = Modifier.size(19.dp), tint = tint)
                        Text(labels[i],
                            style = if (allowPageScroll) segmentTextStyle else androidx.compose.material3.LocalTextStyle.current,
                            color = tint, fontSize = 14.sp, lineHeight = 18.sp, maxLines = if (allowPageScroll) 2 else 1, textAlign = TextAlign.Center,
                            overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }
}
