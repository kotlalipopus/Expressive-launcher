@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.example.expressivelauncher.ui.home

import com.example.expressivelauncher.data.boundedIconSide
import com.example.expressivelauncher.data.effectiveHomeIconScale

import com.example.expressivelauncher.ui.components.accentGlow
import com.example.expressivelauncher.data.displayLabel
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import com.example.expressivelauncher.data.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.expressivelauncher.LauncherViewModel
import com.example.expressivelauncher.R
import com.example.expressivelauncher.data.AppInfo
import com.example.expressivelauncher.data.HomeItem
import com.example.expressivelauncher.ui.LocalSettings
import com.example.expressivelauncher.ui.LocalFx
import com.example.expressivelauncher.ui.components.AppIconImage
import com.example.expressivelauncher.ui.components.AppLabel
import com.example.expressivelauncher.ui.components.bouncyClickable
import com.example.expressivelauncher.ui.components.HapticGroup
import com.example.expressivelauncher.ui.components.HapticKind
import com.example.expressivelauncher.ui.LocalHaptics
import com.example.expressivelauncher.ui.components.staggerIn
import com.example.expressivelauncher.ui.theme.LocalThemeSpec
import com.example.expressivelauncher.ui.theme.accentColors
import kotlin.math.min

/**
 * Папка «вытекает» из своей плитки ([source] в координатах окна) и втягивается в неё при закрытии:
 * форма тянется от плитки к панели и обратно, содержимое проявляется по ходу, чтобы не растягиваться.
 */
@OptIn(ExperimentalAnimationApi::class)
@Composable
fun FolderOverlay(
    folder: HomeItem,
    appMap: Map<String, AppInfo>,
    vm: LauncherViewModel,
    source: Rect,
    open: Boolean,
    onClosed: () -> Unit,
    onDismiss: () -> Unit,
    onLaunch: (AppInfo, Rect?) -> Unit,
    onAppInfo: (AppInfo) -> Unit,
    onDropOutside: (AppInfo, Offset) -> Unit,
) {
    val settings = LocalSettings.current
    val spec = LocalThemeSpec.current
    val cs = MaterialTheme.colorScheme
    val density = androidx.compose.ui.platform.LocalDensity.current
    // Expressive: папка — насыщенная панель акцента, как док и меню стола; у стекла и Lite свой цвет
    val accent = if (spec.accentChrome) accentColors() else null
    val fg = accent?.onPanel ?: cs.onSurface
    val apps = remember(folder.children, appMap) { folder.children.distinct().mapNotNull(appMap::get) }
    val default = stringResource(R.string.folder_default_name)
    var title by remember(folder.id) { mutableStateOf(folder.title) }
    var showSettings by remember(folder.id) { mutableStateOf(false) }
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    val fx = LocalFx.current
    val blur = settings.blurBackground && fx.blur
    // Lite и энергосбережение: никаких тяжёлых слоёв размытия/стекла поверх обоев — папка просто чистая панель
    val lite = spec.lite || fx.lite
    val large = folder.largeFolder
    // Большая папка открывается шире и показывает больше значков в строке: по умолчанию 4, обычная — 3
    val gridCols = folder.folderColumns.takeIf { it in 3..5 } ?: if (large) 4 else 3
    // Крупные значки: чем меньше столбцов, тем крупнее плитка приложения в открытой папке
    val iconBase = when (gridCols) { 3 -> 76f; 4 -> 66f; else -> 58f }
    val preferredIconSize = iconBase * settings.effectiveHomeIconScale
    val haptics = LocalHaptics.current
    val dropOutside by androidx.compose.runtime.rememberUpdatedState(onDropOutside)
    val liveApps by androidx.compose.runtime.rememberUpdatedState(appMap)
    var menuKey by remember(folder.id) { mutableStateOf<String?>(null) }
    val gridState = rememberLazyGridState()
    val cells = remember(folder.id) { mutableMapOf<String, Rect>() }
    var dragged by remember(folder.id) { mutableStateOf<AppInfo?>(null) }
    var pointer by remember(folder.id) { mutableStateOf(Offset.Zero) }
    var gridBounds by remember(folder.id) { mutableStateOf(Rect.Zero) }
    var panelBounds by remember(folder.id) { mutableStateOf(Rect.Zero) }
    var rootOrigin by remember { mutableStateOf(Offset.Zero) }
    LaunchedEffect(dragged?.key) {
        if (dragged == null) return@LaunchedEffect
        val edge = with(density) { 36.dp.toPx() }
        val speed = with(density) { 7.dp.toPx() }
        while (true) {
            val p = pointer
            val bounds = gridBounds
            if (p in bounds) {
                when {
                    p.y < bounds.top + edge -> gridState.scrollBy(-speed)
                    p.y > bounds.bottom - edge -> gridState.scrollBy(speed)
                }
            }
            kotlinx.coroutines.delay(24)
        }
    }
    fun iconSide(app: AppInfo): androidx.compose.ui.unit.Dp {
        val personal = com.example.expressivelauncher.data.AppStyles.of(app.key)?.scale ?: 1f
        val available = with(density) { (gridBounds.width / gridCols).toDp().value - 8f }
        return boundedIconSide(preferredIconSize, if (gridBounds.width > 0f) available else preferredIconSize, personal).dp
    }
    val iconTopPx = with(androidx.compose.ui.platform.LocalDensity.current) { 4.dp.toPx() }
    // Lite — единое умеренное скругление всех панелей; Expressive и стекло — крупные «таблетки»
    val panelShape = androidx.compose.foundation.shape.RoundedCornerShape(spec.uniformCorner ?: 44.dp)

    // Прогресс формы: 0 — папка совпадает со своей плиткой, 1 — раскрыта (физика motionScheme M3 Expressive)
    val progress = remember { androidx.compose.animation.core.Animatable(0f) }
    val openSpec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val closeSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    LaunchedEffect(open) {
        progress.animateTo(
            if (open) 1f else 0f,
            if (open) openSpec else closeSpec,
        )
        // Форма втянулась в плитку — только теперь окно можно убирать из композиции
        if (!open) onClosed()
    }
    // Куда панель встанет при раскрытии — измеряем, раскладка от анимации не зависит
    var target by remember { mutableStateOf<Rect?>(null) }
    val panelColor = accent?.panel ?: cs.surfaceContainerHigh
    val targetRadius = with(density) { (spec.uniformCorner ?: 44.dp).toPx() }
    // У плитки своё, более круглое скругление; по ходу роста форма переходит к скруглению панели
    val sourceRadius = min(source.width, source.height) * 0.3f
    val scrim = when {
        spec.lite -> 0f
        fx.lite -> 0.34f
        blur -> 0.18f
        else -> 0.28f
    }
    // У темы со сплошной плиткой и панелью из-под неё можно «вытягивать» форму: цвета совпадают
    val solidTile = spec.accentChrome || lite
    // В облегчённом режиме панель папки всё равно плавно вытекает из своей плитки чистым GPU-масштабом (без шейдеров стекла)
    val glassPanel = (spec.glass && !fx.minimalAnim) || fx.lightAnim

    // Папка только что открылась: касание, которым её открыли (и случайный второй палец),
    // не должно сразу закрыть её новым полноэкранным слоем
    val openedAt = remember(folder.id) { android.os.SystemClock.uptimeMillis() }
    Box(Modifier.fillMaxSize().onGloballyPositioned { rootOrigin = it.positionInRoot() }) {
        // Затемнение и «жидкая» форма — только рисование: содержимое папки не рекомпонуется каждый кадр
        androidx.compose.foundation.Canvas(
            Modifier.fillMaxSize()
                .clickable(interactionSource = null, indication = null) {
                    if (android.os.SystemClock.uptimeMillis() - openedAt >= FOLDER_TAP_GUARD_MS) onDismiss()
                },
        ) {
            val p = progress.value
            val dim = smoothStep(0.15f, 0.8f, p)
            if (scrim > 0f && dim > 0f) drawRect(Color.Black.copy(alpha = scrim * dim))
            val to = target
            // Форма тянется от прямоугольника плитки к прямоугольнику панели: растёт из папки, а не из центра экрана
            val rect = if (to != null && to.width > 0f && to.height > 0f) morphRect(source, to, p) else source
            // У самой плитки форма гаснет: её место занимает настоящая плитка папки, стык незаметен
            val blob = smoothStep(0f, 0.04f, p) * (1f - smoothStep(0.92f, 1f, p))
            if (!glassPanel && blob > 0.001f) {
                drawRoundRect(
                    color = panelColor,
                    topLeft = rect.topLeft,
                    size = rect.size,
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(
                        (sourceRadius + (targetRadius - sourceRadius) * p.coerceIn(0f, 1f)).coerceAtLeast(0f),
                    ),
                    alpha = blob,
                )
                // Сама плитка папки остаётся на месте: панель вытекает из-под неё, как в референсе.
                // Только там, где плитка и панель одного цвета: у стеклянной плитки подложка другая
                if (solidTile) {
                    drawRoundRect(
                        color = panelColor,
                        topLeft = source.topLeft,
                        size = source.size,
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(sourceRadius),
                        alpha = blob,
                    )
                }
            }
        }
        Box(
            Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            com.example.expressivelauncher.ui.components.GlassPanel(
                shape = panelShape,
                color = accent?.panel ?: cs.surfaceContainerHigh,
                glassAlpha = if (spec.accentChrome) 0.78f else 0.68f,
                solidAlpha = if (spec.accentChrome) 1f else 0.96f,
                elevation = if (spec.glass) 0.dp else 6.dp,
                contentColor = fg,
                // Стол под папкой уже размыт одним слоем: сквозь стекло видно его, обои не подкладываем
                overBlur = blur,
                modifier = Modifier.padding(20.dp).widthIn(max = if (large) 640.dp else 480.dp).fillMaxWidth()
                    .onGloballyPositioned { target = it.boundsInParent(); panelBounds = it.boundsInRoot() }
                    // Стекло растягивается из плитки целиком: на всём пути виден настоящий Liquid Glass,
                    // а не сплошная заливка, которая потом подменялась панелью
                    .graphicsLayer {
                        val p = progress.value
                        if (glassPanel) {
                            val t = target
                            if (t != null && t.width > 0f && t.height > 0f) {
                                val r = morphRect(source, t, p)
                                transformOrigin = TransformOrigin(0f, 0f)
                                scaleX = r.width / t.width
                                scaleY = r.height / t.height
                                translationX = r.left - t.left
                                translationY = r.top - t.top
                            }
                            // Панель не прячем, даже если размер ещё не измерен: иначе папка
                            // открывалась бы пустым затемнением без стекла. В самом начале она
                            // гаснет, чтобы не мигнуть сразу во весь размер
                            alpha = smoothStep(0f, 0.06f, p)
                        } else {
                            alpha = smoothStep(0.65f, 0.95f, p)
                        }
                        if (fx.lite) {
                            compositingStrategy = if (p < 0.999f) {
                                androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                            } else androidx.compose.ui.graphics.CompositingStrategy.Auto
                        }
                    }
                    .clickable(interactionSource = null, indication = null) { },
            ) {
                Column(
                    Modifier
                        .graphicsLayer {
                            val p = progress.value
                            alpha = if (glassPanel) smoothStep(0.6f, 0.95f, p) else 1f
                            if (fx.lite) {
                                compositingStrategy = if (p < 0.999f) {
                                    androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                                } else androidx.compose.ui.graphics.CompositingStrategy.Auto
                            }
                        }
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BasicTextField(
                            value = title,
                            onValueChange = { title = it.take(24); vm.renameFolder(folder.id, title) },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.headlineSmallEmphasized.copy(
                                color = fg, textAlign = TextAlign.Center,
                            ),
                            cursorBrush = SolidColor(cs.primary),
                            keyboardOptions = KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                            modifier = Modifier.weight(1f),
                            decorationBox = { inner ->
                                Box(contentAlignment = Alignment.Center) {
                                    if (title.isEmpty()) {
                                        Text(
                                            default, style = MaterialTheme.typography.headlineSmallEmphasized,
                                            color = fg.copy(alpha = 0.5f),
                                        )
                                    }
                                    inner()
                                }
                            },
                        )
                        IconButton(onClick = { showSettings = !showSettings }) {
                            Icon(
                                Icons.Rounded.Tune, stringResource(R.string.folder_settings),
                                tint = fg.copy(alpha = if (showSettings) 1f else 0.75f),
                            )
                        }
                    }
                    // Настройки папки: размер (1×1 / 2×2), число значков в строке и название на столе
                    AnimatedVisibility(showSettings) {
                        Column(
                            Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    stringResource(R.string.folder_large), Modifier.weight(1f),
                                    style = MaterialTheme.typography.labelLarge, color = fg,
                                )
                                Switch(
                                    checked = large,
                                    onCheckedChange = { vm.setFolderSize(folder.id, it) },
                                    enabled = !settings.lockLayout && !folder.inDock,
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    stringResource(R.string.folder_columns), Modifier.weight(1f),
                                    style = MaterialTheme.typography.labelLarge, color = fg,
                                )
                                for (n in 3..5) {
                                    FilterChip(
                                        selected = gridCols == n,
                                        onClick = { vm.setFolderColumns(folder.id, n) },
                                        label = { Text("$n") },
                                        modifier = Modifier.padding(start = 6.dp),
                                    )
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    stringResource(R.string.folder_show_name), Modifier.weight(1f),
                                    style = MaterialTheme.typography.labelLarge, color = fg,
                                )
                                Switch(
                                    checked = folder.folderLabel,
                                    onCheckedChange = { vm.setFolderLabel(folder.id, it) },
                                )
                            }
                        }
                    }
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(gridCols),
                        state = gridState,
                        userScrollEnabled = dragged == null,
                        modifier = Modifier.heightIn(max = if (large) 600.dp else 480.dp)
                            .onGloballyPositioned { gridBounds = it.boundsInRoot() }
                            .then(if (!open || settings.lockLayout) Modifier else Modifier.pointerInput(folder.id) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    val start = gridBounds.topLeft + down.position
                                    val key = cells.entries.firstOrNull { start in it.value }?.key ?: return@awaitEachGesture
                                    val app = liveApps[key] ?: return@awaitEachGesture
                                    val held = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
                                    pointer = gridBounds.topLeft + held.position
                                    dragged = app
                                    haptics.play(HapticKind.HEAVY, HapticGroup.TOUCH)
                                    var moved = false
                                    try {
                                        while (true) {
                                            val event = awaitPointerEvent(PointerEventPass.Initial)
                                            val change = event.changes.firstOrNull { it.id == held.id } ?: break
                                            if (change.isConsumed || event.changes.size > 1) break
                                            change.consume()
                                            pointer = gridBounds.topLeft + change.position
                                            moved = moved || (pointer - start).getDistance() > viewConfiguration.touchSlop
                                            if (!change.pressed) {
                                                val point = pointer
                                                when {
                                                    !moved -> menuKey = key
                                                    point !in panelBounds -> dropOutside(app, point)
                                                    point in gridBounds -> {
                                                        val nearest = cells.entries.asSequence()
                                                            .filter { it.value.width > 0 && it.value.height > 0 }
                                                            .minByOrNull { (point - it.value.center).getDistanceSquared() }
                                                        if (nearest != null && nearest.key != key) {
                                                            vm.reorderFolder(folder.id, key, nearest.key)
                                                            haptics.play(HapticKind.DROP, HapticGroup.DRAG)
                                                        }
                                                    }
                                                }
                                                break
                                            }
                                        }
                                    } finally {
                                        dragged = null
                                    }
                                }
                            }),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        itemsIndexed(apps, key = { _, a -> a.key }) { i, app ->
                            val iconSize = iconSide(app)
                            val iconSizePx = with(density) { iconSize.toPx() }
                            androidx.compose.runtime.DisposableEffect(app.key) {
                                onDispose { cells.remove(app.key) }
                            }
                            Column(
                                Modifier
                                    .then(
                                        when {
                                            fx.minimalAnim -> Modifier
                                            fx.lightAnim -> Modifier.staggerIn(i, stepMs = 16L)
                                            else -> Modifier.animateItem().staggerIn(i, stepMs = 30L)
                                        }
                                    )
                                    .onGloballyPositioned { cells[app.key] = it.boundsInRoot() }
                                    .bouncyClickable(
                                        { r -> onLaunch(app, Rect(r.center.x - iconSizePx / 2f, r.top + iconTopPx, r.center.x + iconSizePx / 2f, r.top + iconTopPx + iconSizePx)) },
                                        if (settings.lockLayout) { _ -> menuKey = app.key } else null,
                                    )
                                    .then(if (dragged?.key == app.key) Modifier.graphicsLayer { alpha = 0.28f } else Modifier)
                                    .padding(4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                AppIconImage(app, iconSize, applyAppScale = false)
                                AppLabel(app.displayLabel, Modifier.padding(top = 4.dp), color = fg)
                                val menuGlass = spec.glass
                                val menuDark = com.example.expressivelauncher.ui.theme.isDarkFor(settings)
                                DropdownMenu(
                                    expanded = menuKey == app.key,
                                    onDismissRequest = { menuKey = null },
                                    shape = if (menuGlass) androidx.compose.foundation.shape.RoundedCornerShape(22.dp) else MaterialTheme.shapes.large,
                                    containerColor = if (menuGlass) (if (menuDark) LiquidDarkMenuColor else Color(0xFFF6F7FB)).copy(alpha = 0.94f) else MaterialTheme.colorScheme.surfaceContainer,
                                    border = if (menuGlass) androidx.compose.foundation.BorderStroke(0.75.dp, if (menuDark) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.08f)) else null,
                                    tonalElevation = if (menuGlass) 0.dp else 3.dp,
                                ) {
                                    DropdownMenuItem(
                                        enabled = !settings.lockLayout,
                                        text = { Text(stringResource(R.string.menu_take_out)) },
                                        onClick = { menuKey = null; vm.removeFromFolder(folder.id, app.key) },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.menu_app_info)) },
                                        onClick = { menuKey = null; onAppInfo(app) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        dragged?.let { app ->
            val iconSize = iconSide(app)
            val iconSizePx = with(density) { iconSize.toPx() }
            AppIconImage(
                app, iconSize,
                Modifier.offset {
                    val local = pointer - rootOrigin
                    IntOffset((local.x - iconSizePx / 2f).roundToInt(), (local.y - iconSizePx / 2f).roundToInt())
                },
                applyAppScale = false,
            )
        }
    }
}

/** Касание фона в первые мгновения после открытия папку не закрывает: это тот же тап, которым её открыли. */
private const val FOLDER_TAP_GUARD_MS = 260L

/** Плавный шаг 0..1 для [x] в промежутке [from]..[to]. */
private fun smoothStep(from: Float, to: Float, x: Float): Float {
    val k = ((x - from) / (to - from)).coerceIn(0f, 1f)
    return k * k * (3f - 2f * k)
}

/**
 * Прямоугольник на пути от плитки [from] к панели [to]. [p] — прогресс пружины: он перелетает за единицу,
 * и панель на мгновение выходит чуть больше своего места — это и даёт «жидкий» отскок.
 */
private fun morphRect(from: Rect, to: Rect, p: Float): Rect {
    val k = p.coerceIn(-0.2f, 1.15f)
    fun l(a: Float, b: Float) = a + (b - a) * k
    return Rect(l(from.left, to.left), l(from.top, to.top), l(from.right, to.right), l(from.bottom, to.bottom))
}
