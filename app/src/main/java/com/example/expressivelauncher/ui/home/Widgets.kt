@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.example.expressivelauncher.ui.home

import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.view.View
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import com.example.expressivelauncher.ui.components.scrollEdgeFade
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import com.example.expressivelauncher.data.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.runtime.State
import androidx.core.graphics.drawable.toBitmap
import com.example.expressivelauncher.LauncherViewModel
import com.example.expressivelauncher.R
import com.example.expressivelauncher.data.HomeItem
import com.example.expressivelauncher.data.WidgetHolder
import com.example.expressivelauncher.ui.LocalHaptics
import com.example.expressivelauncher.ui.components.HapticGroup
import com.example.expressivelauncher.ui.components.HapticKind
import com.example.expressivelauncher.ui.components.LiquidSurface
import com.example.expressivelauncher.ui.components.cornerGlints
import com.example.expressivelauncher.ui.components.liquidPress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.ceil

/** Виджет внутри ячейки. View берётся из кэша [WidgetHolder]: перелистывание страниц её не пересоздаёт. */
@Composable
fun HomeWidget(item: HomeItem, holder: WidgetHolder, visible: State<Boolean>, modifier: Modifier = Modifier) {
    val spec = com.example.expressivelauncher.ui.theme.LocalThemeSpec.current
    val s = com.example.expressivelauncher.ui.LocalSettings.current
    val fx = com.example.expressivelauncher.ui.LocalFx.current
    val glint = if (spec.glass && !fx.lite && s.glassIconHighlight != com.example.expressivelauncher.data.IconHighlight.OFF)
        GlintSpec(s.glassHighlightStrength, s.glassIconHighlight == com.example.expressivelauncher.data.IconHighlight.FULL) else null
    WidgetView(item, holder, visible, modifier, glint)
}

private val glassWidgetCorner = 26.dp

private const val WIDGET_EDGE_AGSL = """
uniform shader content;
uniform float2 size;
uniform float w;
uniform float k;
uniform float full;
uniform float cornerRadius;
float alphaAt(float2 q) {
    if (q.x < 0.0 || q.y < 0.0 || q.x > size.x || q.y > size.y) return 0.0;
    return float(content.eval(q).a);
}

half4 main(float2 p) {
    half4 c = content.eval(p);
    float a = float(c.a);
    // Игнорируем прозрачный фон и мягкие тени виджета: блик рисуется только на реальной непрозрачной грани
    if (a < 0.72) return c;
    float2 uv = p / max(size, float2(1.0));
    float uvSum = uv.x + uv.y;
    float nearTL = clamp(1.0 - uvSum * 1.25, 0.0, 1.0);
    float nearBR = clamp(uvSum * 1.25 - 1.25, 0.0, 1.0);
    // Ранний выход для ~60% внутренней площади виджета, где угловые блики равны 0 — без лишних выборок текстуры.
    if (full <= 0.5 && nearTL <= 0.001 && nearBR <= 0.001) return c;
    float solid = smoothstep(0.72, 0.96, a);
    // Compose clips the host after this effect. Include that boundary in the same rim.
    float2 halfSize = size * 0.5;
    float radius = min(cornerRadius, min(halfSize.x, halfSize.y));
    float2 q = abs(p - halfSize) - halfSize + float2(radius);
    float d = length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - radius;
    float clipEdge = smoothstep(-w - 0.5, -w + 0.5, d);
    float g = 0.0;
    if (nearTL > 0.001) {
        float tl = alphaAt(p + float2(-w, -w));
        float tl2 = alphaAt(p + float2(-w * 0.5, -w * 0.5));
        float edgeTL = solid * max(clipEdge, 1.0 - smoothstep(0.25, 0.85, min(tl, tl2)));
        g += k * edgeTL * nearTL * nearTL * 1.05;
    }
    if (nearBR > 0.001) {
        float br = alphaAt(p + float2(w, w));
        float edgeBR = solid * max(clipEdge, 1.0 - smoothstep(0.25, 0.85, br));
        g += k * edgeBR * nearBR * nearBR * 0.58;
    }
    if (full > 0.5) {
        float l = alphaAt(p + float2(-w, w));
        float r = alphaAt(p + float2(w, -w));
        g = max(g, k * 0.42 * solid * max(clipEdge, 1.0 - smoothstep(0.25, 0.85, min(l, r))));
    }
    g = clamp(g, 0.0, 0.85);
    return half4(c.rgb + half3(g * a) * (1.0 - c.rgb), c.a);
}
"""

private val widgetEdgeCache = android.util.LruCache<Long, android.graphics.RenderEffect>(12)

@androidx.annotation.RequiresApi(33)
internal fun warmWidgetShader() {
    runCatching { android.graphics.RuntimeShader(WIDGET_EDGE_AGSL) }
}

@androidx.annotation.RequiresApi(33)
private fun widgetEdgeEffect(spec: GlintSpec, density: Float, width: Int, height: Int): android.graphics.RenderEffect {
    val key = ((width and 0x1FFF).toLong() shl 45) or
        ((height and 0x1FFF).toLong() shl 32) or
        (((density * 100f).toInt() and 0xFFF).toLong() shl 20) or
        (((spec.strength * 100f).toInt() and 0xFFF).toLong() shl 8) or
        (if (spec.full) 1L else 0L)
    widgetEdgeCache.get(key)?.let { return it }
    val shader = android.graphics.RuntimeShader(WIDGET_EDGE_AGSL).apply {
        setFloatUniform("size", width.toFloat(), height.toFloat())
        setFloatUniform("cornerRadius", glassWidgetCorner.value * density)
        setFloatUniform("w", 1f * density)
        setFloatUniform("k", (spec.strength * 1.2f).coerceIn(0f, 1.4f))
        setFloatUniform("full", if (spec.full) 1f else 0f)
    }
    return android.graphics.RenderEffect.createRuntimeShaderEffect(shader, "content").also {
        widgetEdgeCache.put(key, it)
    }
}

private data class GlintSpec(val strength: Float, val full: Boolean)

@Composable
private fun widgetCorner(): androidx.compose.ui.unit.Dp {
    val context = LocalContext.current
    val density = LocalDensity.current
    return remember(context, density) {
        val px = if (Build.VERSION.SDK_INT >= 31) {
            runCatching { context.resources.getDimension(android.R.dimen.system_app_widget_background_radius) }.getOrNull()
        } else null
        px?.takeIf { it > 0f }?.let { with(density) { it.toDp() } } ?: 16.dp
    }
}

private class WidgetBox(context: Context) : android.widget.FrameLayout(context) {
    var hostView: View? = null

    fun attachHost(view: View) {
        if (hostView === view && view.parent === this) return
        detachHost()
        (view.parent as? android.view.ViewGroup)?.removeView(view)
        hostView = view
        addView(
            view,
            LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )
    }

    fun detachHost() {
        for (i in childCount - 1 downTo 0) {
            val child = getChildAt(i) ?: continue
            runCatching { super.removeView(child) }
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        val hv = hostView
        if (hv != null && hv.parent == null) {
            runCatching {
                addView(
                    hv,
                    LayoutParams(
                        android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                        android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                    ),
                )
            }
        }
    }

    override fun removeView(view: View?) { runCatching { super.removeView(view) } }
    override fun removeViewInLayout(view: View?) { runCatching { super.removeViewInLayout(view) } }
    override fun removeViewsInLayout(start: Int, count: Int) { runCatching { super.removeViewsInLayout(start, count) } }
    override fun removeAllViews() { runCatching { super.removeAllViews() } }
    override fun removeAllViewsInLayout() { runCatching { super.removeAllViewsInLayout() } }
}

@Composable
private fun WidgetView(item: HomeItem, holder: WidgetHolder, visible: State<Boolean>, modifier: Modifier, glint: GlintSpec?) {
    val density = LocalDensity.current
    var sizeDp by remember { mutableStateOf(0 to 0) }
    var sizePx by remember { mutableStateOf(0 to 0) }
    val glassTheme = com.example.expressivelauncher.ui.theme.LocalThemeSpec.current.glass
    val corner = if (glassTheme) glassWidgetCorner else widgetCorner()
    val widgetShape = RoundedCornerShape(corner.coerceAtLeast(0.dp))
    AndroidView(
        factory = { ctx ->
            val box = WidgetBox(ctx)
            holder.createView(ctx, item.widgetId)?.let { box.attachHost(it) }
            box
        },
        modifier = modifier
            .clip(widgetShape)
            .onSizeChanged {
                sizePx = it.width to it.height
                sizeDp = with(density) { it.width.toDp().value.toInt() to it.height.toDp().value.toInt() }
            },
        onRelease = { box ->
            if (Build.VERSION.SDK_INT >= 33) {
                box.hostView?.let { v ->
                    v.setTag(R.id.widget_glint, null)
                    v.setRenderEffect(null)
                }
            }
            // Отцепляем кэшированный hostView, чтобы он мог переиспользоваться на другой странице без ошибки parent
            box.detachHost()
        },
        update = { box ->
            // Если при первом создании виджет ещё не был готов — подхватываем его, когда провайдер поднялся
            if (box.hostView !is android.appwidget.AppWidgetHostView) {
                holder.createView(box.context, item.widgetId)?.let { box.attachHost(it) }
            }
            // Скрываем View в Android, чтобы анимация RemoteViews не продолжала рисоваться в RenderThread.
            val isVisible = visible.value
            box.visibility = if (isVisible) View.VISIBLE else View.INVISIBLE
            val v = box.hostView ?: box
            if (Build.VERSION.SDK_INT >= 31) {
                val background = v.findViewById<View>(android.R.id.background)
                if (background != null && background !is android.view.ViewGroup && background !is android.widget.TextView) {
                    background.setRenderEffect(null)
                }
            }
            if (Build.VERSION.SDK_INT >= 33) {
                val (pw, ph) = sizePx
                val tagKey = if (isVisible && glint != null && pw > 0 && ph > 0) Triple(pw, ph, glint) else null
                if (v.getTag(R.id.widget_glint) != tagKey) {
                    v.setTag(R.id.widget_glint, tagKey)
                    v.setRenderEffect(
                        if (tagKey != null) runCatching { widgetEdgeEffect(glint!!, density.density, pw, ph) }.getOrNull()
                        else null,
                    )
                }
            }
            val (w, h) = sizeDp
            if (v is android.appwidget.AppWidgetHostView && w > 0 && h > 0 && holder.shouldSendSize(item.widgetId, w, h)) {
                val opts = Bundle().apply {
                    putInt(android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, w)
                    putInt(android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, w)
                    putInt(android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, h)
                    putInt(android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, h)
                    if (Build.VERSION.SDK_INT >= 31) {
                        putParcelableArrayList(
                            android.appwidget.AppWidgetManager.OPTION_APPWIDGET_SIZES,
                            arrayListOf(SizeF(w.toFloat(), h.toFloat())),
                        )
                    }
                }
                // WidgetHolder zeroes the default host padding. updateAppWidgetSize would still
                // subtract it from both dimensions, causing RemoteViews to pick a smaller layout.
                v.updateAppWidgetOptions(opts)
            }
        },
    )
}

private class WidgetGroup(
    val pkg: String,
    val label: String,
    val appIcon: ImageBitmap?,
    val providers: List<Pair<String, AppWidgetProviderInfo>>,
) {
    fun initialWidgetPage(query: String): Int {
        val search = query.trim()
        if (search.isEmpty()) return 0
        val exact = providers.indexOfFirst { it.first.equals(search, ignoreCase = true) }
        if (exact >= 0) return exact
        return providers.indexOfFirst { it.first.contains(search, ignoreCase = true) }.coerceAtLeast(0)
    }
}

/**
 * Выбор виджета в стиле Apple iOS 26 (скриншот 3):
 * 1) Скруглённая шторка со строкой «Поиск в виджетах» и чистым списком приложений с иконками.
 * 2) При выборе приложения — экран с каруселью предпросмотра виджетов, точками страниц и синей капсулой «⊕ Добавить виджет».
 */
@Composable
fun WidgetPicker(vm: LauncherViewModel, onDismiss: () -> Unit, onPick: (AppWidgetProviderInfo) -> Unit) =
    WidgetPicker(vm.widgets, onDismiss, onPick)

@Composable
fun WidgetPicker(holder: WidgetHolder, onDismiss: () -> Unit, onPick: (AppWidgetProviderInfo) -> Unit) {
    val context = LocalContext.current
    val haptics = LocalHaptics.current
    val cs = MaterialTheme.colorScheme
    val dark = cs.surface.luminance() < 0.5f

    var reload by remember { mutableStateOf(0) }
    val loaded by produceState<List<WidgetGroup>?>(null, reload) {
        value = null
        value = withContext(Dispatchers.Default) {
            val pm = context.packageManager
            holder.providers()
                .groupBy { it.provider.packageName }
                .map { (pkg, list) ->
                    val ai = runCatching { pm.getApplicationInfo(pkg, 0) }.getOrNull()
                    val label = ai?.let { runCatching { pm.getApplicationLabel(it).toString() }.getOrNull() } ?: pkg
                    val iconBmp = ai?.let {
                        runCatching { pm.getApplicationIcon(it).toBitmap(112, 112).asImageBitmap() }.getOrNull()
                    }
                    val providers = list.map { info ->
                        val title = runCatching { info.loadLabel(pm) }.getOrNull()?.takeIf { it.isNotBlank() } ?: label
                        title to info
                    }
                    WidgetGroup(pkg, label, iconBmp, providers.sortedBy { it.first.lowercase() })
                }
                .sortedBy { it.label.lowercase() }
        }
    }

    var query by remember { mutableStateOf("") }
    var selectedGroup by remember { mutableStateOf<WidgetGroup?>(null) }

    BackHandler {
        if (selectedGroup != null) selectedGroup = null else onDismiss()
    }

    val groups = loaded.orEmpty()
    val filtered = remember(groups, query) {
        if (query.isBlank()) groups
        else groups.filter { g ->
            g.label.contains(query.trim(), ignoreCase = true) ||
                g.providers.any { it.first.contains(query.trim(), ignoreCase = true) }
        }
    }

    val glass = com.example.expressivelauncher.ui.theme.LocalThemeSpec.current.glass
    val fx = com.example.expressivelauncher.ui.LocalFx.current
    val motion = MaterialTheme.motionScheme
    val sheetBg = if (glass) (if (dark) Color(0xFF1C1C1E) else Color.White) else cs.surfaceContainerLow
    val fg = if (glass) (if (dark) Color.White else Color(0xFF1C1C1E)) else cs.onSurface
    val subFg = if (glass) (if (dark) Color(0xFF98989F) else Color(0xFF6E6E73)) else cs.onSurfaceVariant
    val searchBg = if (glass) {
        if (dark) Color.White.copy(alpha = 0.12f) else Color(0xFF767680).copy(alpha = 0.12f)
    } else cs.surfaceContainerHigh
    val dividerColor = if (dark) Color.White.copy(alpha = 0.09f) else Color.Black.copy(alpha = 0.07f)
    val drag = rememberSheetDrag(onDismiss)
    val sheetShape = RoundedCornerShape(topStart = if (glass) 32.dp else 28.dp, topEnd = if (glass) 32.dp else 28.dp)

    Box(
        Modifier
            .fillMaxSize()
            .background(if (glass) Color.Black.copy(alpha = 0.44f) else cs.scrim.copy(alpha = 0.36f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onDismiss() },
        contentAlignment = Alignment.BottomCenter,
    ) {
        val sheetContent: @Composable () -> Unit = {
            Column(
                Modifier
                    .fillMaxSize()
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .imePadding(),
            ) {
                // Верхняя ручка шторки (M3E Drag Handle: 32×4 dp)
                Box(Modifier.fillMaxWidth().then(drag.handle).padding(top = 14.dp, bottom = 13.dp), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier
                            .width(if (glass) 38.dp else 32.dp)
                            .height(if (glass) 5.dp else 4.dp)
                            .clip(CircleShape)
                            .background(subFg.copy(alpha = 0.40f)),
                    )
                }

                AnimatedContent(
                    targetState = selectedGroup,
                    transitionSpec = {
                        val sp = motion.defaultSpatialSpec<androidx.compose.ui.unit.IntOffset>()
                        val ef = motion.fastEffectsSpec<Float>()
                        if (targetState != null) {
                            (slideInHorizontally(sp) { it / 3 } + fadeIn(ef)) togetherWith (slideOutHorizontally(sp) { -it / 5 } + fadeOut(ef))
                        } else {
                            (slideInHorizontally(sp) { -it / 5 } + fadeIn(ef)) togetherWith (slideOutHorizontally(sp) { it / 3 } + fadeOut(ef))
                        }
                    },
                    label = "widgetSheetPage",
                    modifier = Modifier.fillMaxSize(),
                ) { group ->
                    if (group == null) {
                        Column(Modifier.fillMaxSize()) {
                            if (!glass) {
                                Text(
                                    stringResource(R.string.home_widgets),
                                    style = MaterialTheme.typography.headlineSmallEmphasized,
                                    color = cs.onSurface,
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                                )
                            }
                            Box(
                                Modifier
                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                                    .fillMaxWidth()
                                    .height(if (glass) 44.dp else 52.dp)
                                    .clip(CircleShape)
                                    .background(searchBg)
                                    .padding(horizontal = 16.dp),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                BasicTextField(
                                    value = query,
                                    onValueChange = { query = it },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = fg),
                                    cursorBrush = SolidColor(if (glass) com.example.expressivelauncher.ui.theme.glassAccentColors().tint else cs.primary),
                                    modifier = Modifier.fillMaxWidth(),
                                    decorationBox = { inner ->
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Rounded.Search, null, tint = subFg, modifier = Modifier.size(20.dp))
                                            Spacer(Modifier.width(10.dp))
                                            Box(Modifier.weight(1f)) {
                                                if (query.isEmpty()) {
                                                    Text(stringResource(R.string.widget_search_placeholder), color = subFg, style = MaterialTheme.typography.bodyLarge)
                                                }
                                                inner()
                                            }
                                            if (query.isNotEmpty()) {
                                                IconButton(onClick = { query = "" }, modifier = Modifier.size(32.dp)) {
                                                    Icon(Icons.Rounded.Close, stringResource(R.string.clear_search), tint = subFg, modifier = Modifier.size(18.dp))
                                                }
                                            }
                                        }
                                    },
                                )
                            }

                            val widgetList = androidx.compose.foundation.lazy.rememberLazyListState()
                            LazyColumn(
                                Modifier.fillMaxSize().scrollEdgeFade(
                                    if (widgetList.canScrollBackward) 1.dp else 0.dp,
                                    if (widgetList.canScrollForward) 1.dp else 0.dp,
                                    sheetBg,
                                    enabled = !fx.lite,
                                ),
                                state = widgetList,
                                contentPadding = PaddingValues(
                                    start = if (glass) 0.dp else 16.dp,
                                    end = if (glass) 0.dp else 16.dp,
                                    top = 4.dp,
                                    bottom = 40.dp,
                                ),
                                verticalArrangement = Arrangement.spacedBy(if (glass) 0.dp else 2.dp),
                            ) {
                                if (filtered.isEmpty()) {
                                    item {
                                        Column(
                                            Modifier.fillMaxWidth().padding(24.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                        ) {
                                            when {
                                                loaded == null -> androidx.compose.material3.CircularProgressIndicator()
                                                groups.isEmpty() -> {
                                                    Text(stringResource(R.string.widget_list_empty), color = fg)
                                                    androidx.compose.material3.TextButton(onClick = { reload++ }) {
                                                        Text(stringResource(R.string.widget_list_retry))
                                                    }
                                                }
                                                else -> Text(stringResource(R.string.nothing_found), color = fg)
                                            }
                                        }
                                    }
                                }
                                itemsIndexed(filtered, key = { _, g -> g.pkg }) { index, g ->
                                    if (glass) {
                                        Row(
                                            Modifier
                                                .fillMaxWidth()
                                                .drawBehind {
                                                    if (index > 0) {
                                                        drawLine(
                                                            dividerColor,
                                                            Offset(72.dp.toPx(), 0f),
                                                            Offset(size.width - 18.dp.toPx(), 0f),
                                                            strokeWidth = 0.6.dp.toPx(),
                                                        )
                                                    }
                                                }
                                                .clickable {
                                                    haptics.play(HapticKind.CLICK, HapticGroup.TOUCH)
                                                    selectedGroup = g
                                                }
                                                .padding(horizontal = 20.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                                        ) {
                                            Box(
                                                Modifier
                                                    .size(38.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(searchBg),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                if (g.appIcon != null) {
                                                    Image(g.appIcon, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                                } else {
                                                    Icon(Icons.Rounded.Widgets, null, tint = subFg, modifier = Modifier.size(22.dp))
                                                }
                                            }
                                            Text(
                                                g.label,
                                                color = fg,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                    } else {
                                        // M3 Expressive grouped list item (как в Android 16 Widget Picker)
                                        val topR = if (index == 0) 20.dp else 4.dp
                                        val botR = if (index == filtered.lastIndex) 20.dp else 4.dp
                                        val itemShape = RoundedCornerShape(topStart = topR, topEnd = topR, bottomStart = botR, bottomEnd = botR)
                                        Row(
                                            Modifier
                                                .fillMaxWidth()
                                                .clip(itemShape)
                                                .background(cs.surfaceContainerHigh)
                                                .clickable(
                                                    interactionSource = remember { MutableInteractionSource() },
                                                    indication = ripple(),
                                                ) {
                                                    haptics.play(HapticKind.CLICK, HapticGroup.TOUCH)
                                                    selectedGroup = g
                                                }
                                                .padding(horizontal = 16.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                                        ) {
                                            Box(
                                                Modifier
                                                    .size(40.dp)
                                                    .clip(CircleShape)
                                                    .background(cs.surfaceContainerHighest),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                if (g.appIcon != null) {
                                                    Image(g.appIcon, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                                } else {
                                                    Icon(Icons.Rounded.Widgets, null, tint = cs.onSurfaceVariant, modifier = Modifier.size(22.dp))
                                                }
                                            }
                                            Column(Modifier.weight(1f)) {
                                                Text(
                                                    g.label,
                                                    color = cs.onSurface,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    "${g.providers.size}",
                                                    color = cs.onSurfaceVariant,
                                                    style = MaterialTheme.typography.bodySmall,
                                                )
                                            }
                                            Icon(Icons.Rounded.ChevronRight, null, tint = cs.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        WidgetGroupDetail(
                            group = group,
                            initialPage = group.initialWidgetPage(query),
                            fg = fg,
                            subFg = subFg,
                            dark = dark,
                            glass = glass,
                            onBack = { selectedGroup = null },
                            onPick = onPick,
                        )
                    }
                }
            }
        }
        val sheetMod = drag.panel
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(top = 36.dp)
            .fillMaxWidth()
            .fillMaxHeight()
        if (glass) {
            Box(
                sheetMod
                    .clip(sheetShape)
                    .background(sheetBg),
            ) { sheetContent() }
        } else {
            Surface(
                shape = sheetShape,
                color = sheetBg,
                contentColor = cs.onSurface,
                shadowElevation = if (fx.lite) 0.dp else 6.dp,
                modifier = sheetMod,
            ) { sheetContent() }
        }
    }
}

@Composable
private fun WidgetGroupDetail(
    group: WidgetGroup,
    initialPage: Int,
    fg: Color,
    subFg: Color,
    dark: Boolean,
    glass: Boolean,
    onBack: () -> Unit,
    onPick: (AppWidgetProviderInfo) -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val haptics = LocalHaptics.current
    val fx = com.example.expressivelauncher.ui.LocalFx.current
    val cs = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val pagerState = rememberPagerState(initialPage = initialPage) { group.providers.size }
    val currentPair = group.providers.getOrNull(pagerState.currentPage) ?: group.providers.first()
    val infoCur = currentPair.second
    val (spanW, spanH) = widgetDefaultSpan(infoCur, density.density)

    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Шапка: значок + имя приложения слева, кнопка закрытия справа
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(30.dp).clip(if (glass) RoundedCornerShape(7.dp) else CircleShape)) {
                    if (group.appIcon != null) Image(group.appIcon, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                }
                Text(group.label, color = fg, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            if (glass) {
                Box(
                    Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(if (dark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.06f))
                        .clickable(role = Role.Button) {
                            haptics.play(HapticKind.CLICK, HapticGroup.TOUCH)
                            onBack()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Close, stringResource(R.string.cancel), tint = subFg, modifier = Modifier.size(18.dp))
                }
            } else {
                FilledTonalIconButton(
                    onClick = {
                        haptics.play(HapticKind.CLICK, HapticGroup.TOUCH)
                        onBack()
                    },
                    shapes = IconButtonDefaults.shapes(),
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(Icons.Rounded.Close, stringResource(R.string.cancel), modifier = Modifier.size(18.dp))
                }
            }
        }

        Spacer(Modifier.height(20.dp))

        // Заголовок и описание текущего виджета
        Text(
            currentPair.first,
            color = fg,
            style = if (glass) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.headlineSmallEmphasized,
            fontWeight = if (glass) FontWeight.Bold else null,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "${stringResource(R.string.widget_size_hint)} ($spanW × $spanH)",
            color = subFg,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 16.dp),
        )

        // Карусель карточек предпросмотра
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 24.dp),
            pageSpacing = 16.dp,
        ) { page ->
            val (_, info) = group.providers[page]
            val preview by produceState<ImageBitmap?>(null, info) {
                value = withContext(Dispatchers.Default) {
                    runCatching {
                        (info.loadPreviewImage(context, 0) ?: info.loadIcon(context, 0))?.let { d ->
                            val iw = d.intrinsicWidth.coerceAtLeast(1)
                            val ih = d.intrinsicHeight.coerceAtLeast(1)
                            val k = minOf(480f / iw, 340f / ih)
                            val soft = d.toBitmap((iw * k).toInt().coerceAtLeast(1), (ih * k).toInt().coerceAtLeast(1))
                            val hw = if (Build.VERSION.SDK_INT >= 28) soft.copy(Bitmap.Config.HARDWARE, false) else null
                            if (hw != null) {
                                soft.recycle()
                                hw.asImageBitmap()
                            } else soft.asImageBitmap()
                        }
                    }.getOrNull()
                }
            }
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                val cardShape = if (glass) RoundedCornerShape(28.dp) else MaterialTheme.shapes.extraLarge
                if (glass) {
                    Box(
                        Modifier
                            .fillMaxWidth(0.86f)
                            .heightIn(min = 160.dp, max = 260.dp)
                            .then(
                                if (fx.lite) Modifier else Modifier.shadow(16.dp, cardShape, ambientColor = Color.Black.copy(alpha = 0.18f), spotColor = Color.Black.copy(alpha = 0.18f))
                            )
                            .clip(cardShape)
                            .background(if (glass) { if (dark) Color(0xFF2C2C2E) else Color.White } else cs.surfaceContainerHigh)
                            .border(0.8.dp, (if (dark) Color.White else Color.Black).copy(
                                alpha = (if (dark) 0.12f else 0.05f) * com.example.expressivelauncher.ui.LocalSettings.current.glassHighlightStrength,
                            ), cardShape)
                            .padding(18.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        preview?.let {
                            Image(it, null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                        }
                    }
                } else {
                    Surface(
                        shape = cardShape,
                        color = cs.surfaceContainerHigh,
                        modifier = Modifier
                            .fillMaxWidth(0.88f)
                            .heightIn(min = 160.dp, max = 260.dp),
                    ) {
                        Box(Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
                            preview?.let {
                                Image(it, null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                            }
                        }
                    }
                }
            }
        }

        // Точки страниц
        if (group.providers.size > 1) {
            Row(
                Modifier.padding(vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(group.providers.size) { i ->
                    val sel = i == pagerState.currentPage
                    val dotW by animateDpAsState(
                        if (!glass && sel) 20.dp else 7.dp,
                        motion.fastSpatialSpec(),
                        label = "widgetDotW",
                    )
                    Box(
                        Modifier
                            .height(7.dp)
                            .width(dotW)
                            .clip(CircleShape)
                            .background(
                                when {
                                    glass -> if (sel) fg else subFg.copy(alpha = 0.35f)
                                    sel -> cs.primary
                                    else -> cs.outlineVariant
                                },
                            ),
                    )
                }
            }
        } else {
            Spacer(Modifier.height(14.dp))
        }

        if (glass) {
            val ga = com.example.expressivelauncher.ui.theme.glassAccentColors()
            Box(
                Modifier
                    .padding(bottom = 14.dp)
                    .fillMaxWidth()
                    .height(52.dp)
                    .clip(CircleShape)
                    .background(ga.button)
                    .clickable {
                        haptics.play(HapticKind.CLICK, HapticGroup.TOUCH)
                        onPick(currentPair.second)
                    },
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.AddCircle, null, tint = ga.onButton, modifier = Modifier.size(20.dp))
                    Text(
                        stringResource(R.string.widget_add_button),
                        color = ga.onButton,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        } else {
            // Настоящая M3 Expressive Medium Button (никакого Apple Blue #007AFF!)
            Button(
                onClick = {
                    haptics.play(HapticKind.CLICK, HapticGroup.TOUCH)
                    onPick(currentPair.second)
                },
                shapes = ButtonDefaults.shapesFor(ButtonDefaults.MediumContainerHeight),
                contentPadding = ButtonDefaults.contentPaddingFor(ButtonDefaults.MediumContainerHeight),
                modifier = Modifier
                    .padding(bottom = 14.dp)
                    .fillMaxWidth()
                    .heightIn(min = ButtonDefaults.MediumContainerHeight),
            ) {
                Icon(Icons.Rounded.Add, null, modifier = Modifier.size(ButtonDefaults.IconSize))
                Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                Text(
                    stringResource(R.string.widget_add_button),
                    style = ButtonDefaults.textStyleFor(ButtonDefaults.MediumContainerHeight),
                )
            }
        }
    }
}

internal fun widgetDefaultSpan(info: AppWidgetProviderInfo, density: Float): Pair<Int, Int> {
    val width = if (Build.VERSION.SDK_INT >= 31 && info.targetCellWidth > 0) info.targetCellWidth
        else ceil(info.minWidth / density / 72f).toInt()
    val height = if (Build.VERSION.SDK_INT >= 31 && info.targetCellHeight > 0) info.targetCellHeight
        else ceil(info.minHeight / density / 72f).toInt()
    return width.coerceIn(1, 5) to height.coerceIn(1, 5)
}
