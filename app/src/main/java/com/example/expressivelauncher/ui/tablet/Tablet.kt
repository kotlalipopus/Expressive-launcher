package com.example.expressivelauncher.ui.tablet

import com.example.expressivelauncher.data.uiString

import android.app.ActivityOptions
import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.graphics.Rect as AndroidRect
import android.os.Process
import android.view.KeyEvent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import com.example.expressivelauncher.ui.components.glassDockShape
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.ViewSidebar
import androidx.compose.material.icons.rounded.VerticalSplit
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import com.example.expressivelauncher.data.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.expressivelauncher.LauncherViewModel
import com.example.expressivelauncher.R
import com.example.expressivelauncher.data.AppInfo
import com.example.expressivelauncher.data.GestureAccessibilityService
import com.example.expressivelauncher.data.HomeItem
import com.example.expressivelauncher.data.ItemType
import com.example.expressivelauncher.data.TabletConfig
import com.example.expressivelauncher.data.TabletPrefs
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.example.expressivelauncher.data.barHeightDp
import com.example.expressivelauncher.data.BarSlot
import com.example.expressivelauncher.data.BarStyle
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import com.example.expressivelauncher.ui.LocalSettings
import com.example.expressivelauncher.ui.theme.accentColors
import com.example.expressivelauncher.ui.components.IosIconShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.zIndex
import com.example.expressivelauncher.ui.components.liquidGlass
import com.example.expressivelauncher.ui.theme.LocalThemeSpec
import com.example.expressivelauncher.ui.LocalFx
import com.example.expressivelauncher.ui.components.AppIconImage
import com.example.expressivelauncher.ui.components.LauncherToast
import com.example.expressivelauncher.ui.home.HomeWidget
import com.example.expressivelauncher.ui.motion.Motion
import com.example.expressivelauncher.ui.motion.rememberGestureDriver
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import kotlin.math.abs
import kotlin.math.exp

// ===================================================================================================
//  Запущенные приложения, многооконность, горячие клавиши
// ===================================================================================================

/** «Запущенные» приложения для панели задач. Точнее всего работает со статистикой использования. */
object RunningApps {
    /** Приложения, открытые из этого лаунчера в текущем сеансе (последнее — первым). */
    val launched = mutableStateListOf<String>()

    fun note(packageName: String) {
        launched.remove(packageName)
        launched.add(0, packageName)
        while (launched.size > 8) launched.removeAt(launched.size - 1)
    }

    fun hasUsageAccess(context: Context): Boolean = runCatching {
        val ops = context.getSystemService(AppOpsManager::class.java)
        @Suppress("DEPRECATION")
        ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName) == AppOpsManager.MODE_ALLOWED
    }.getOrDefault(false)

    /** Пакеты, которыми пользовались за последние 45 минут (нужен доступ к статистике использования). */
    fun recentByUsage(context: Context, limit: Int): List<String> = runCatching {
        val stats = context.getSystemService(UsageStatsManager::class.java)
        val now = System.currentTimeMillis()
        stats.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, now - 3 * 3600_000L, now)
            .filter { it.lastTimeUsed > now - 45 * 60_000L && it.packageName != context.packageName }
            .sortedByDescending { it.lastTimeUsed }
            .map { it.packageName }
            .filter { context.packageManager.getLaunchIntentForPackage(it) != null }
            .take(limit)
    }.getOrDefault(emptyList())
}

/** Запуск приложений в многооконном режиме Android. */
object TabletLaunch {
    private fun intentFor(context: Context, packageName: String): Intent? =
        context.packageManager.getLaunchIntentForPackage(packageName)

    /** Рядом с текущим окном (работает, когда лаунчер сам в разделённом экране или в режиме окон). */
    fun adjacent(context: Context, packageName: String): Boolean {
        val intent = intentFor(context, packageName) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT)
        return runCatching { context.startActivity(intent); true }.getOrDefault(false)
    }

    /** В свободном окне заданного размера; на устройствах без режима окон откроется как обычно. */
    fun window(context: Context, packageName: String, screenWidthPx: Int, screenHeightPx: Int): Boolean {
        val intent = intentFor(context, packageName) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val w = (screenWidthPx * 0.62f).toInt()
        val h = (screenHeightPx * 0.7f).toInt()
        val left = (screenWidthPx - w) / 2
        val top = (screenHeightPx - h) / 3
        val options = ActivityOptions.makeBasic().setLaunchBounds(AndroidRect(left, top, left + w, top + h))
        return runCatching { context.startActivity(intent, options.toBundle()); true }.getOrDefault(false)
    }

    /** Разделённый экран: через службу доступности; без неё подсказываем включить. */
    fun toggleSplit(context: Context) {
        if (!GestureAccessibilityService.toggleSplitScreen()) LauncherToast.show(context.uiString(R.string.tablet_split_need))
    }
}

/** Горячие клавиши планшетного режима. Принимает события от `MainActivity.dispatchKeyEvent`. */
object TabletHotkeys {
    class Handler(
        val drawer: () -> Unit,
        val search: () -> Unit,
        val desktop: () -> Unit,
        val page: (Int) -> Unit,
        val settings: () -> Unit,
        val sidebar: () -> Unit,
        val nextApp: () -> Unit,
    )

    @Volatile
    var handler: Handler? = null

    fun handle(event: KeyEvent): Boolean {
        val h = handler ?: return false
        if (!TabletPrefs.config.hotkeys || event.action != KeyEvent.ACTION_DOWN || event.repeatCount > 0) return false
        val meta = event.isMetaPressed
        val ctrl = event.isCtrlPressed
        val alt = event.isAltPressed
        return when {
            meta && (event.keyCode == KeyEvent.KEYCODE_A || event.keyCode == KeyEvent.KEYCODE_SPACE) -> { h.drawer(); true }
            ctrl && event.keyCode == KeyEvent.KEYCODE_SPACE -> { h.search(); true }
            meta && event.keyCode == KeyEvent.KEYCODE_D -> { h.desktop(); true }
            (meta || ctrl) && event.keyCode == KeyEvent.KEYCODE_DPAD_LEFT -> { h.page(-1); true }
            (meta || ctrl) && event.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT -> { h.page(1); true }
            alt && event.keyCode == KeyEvent.KEYCODE_TAB -> { h.nextApp(); true }
            ctrl && event.keyCode == KeyEvent.KEYCODE_COMMA -> { h.settings(); true }
            ctrl && event.keyCode == KeyEvent.KEYCODE_B -> { h.sidebar(); true }
            else -> false
        }
    }
}

// ===================================================================================================
//  Жесты планшета: три пальца и колесо мыши. Ставится на корневой контейнер, поэтому ничего не перехватывает
// ===================================================================================================

fun Modifier.tabletRootGestures(
    enabled: Boolean,
    onThreeUp: () -> Unit,
    onThreeDown: () -> Unit,
    onPage: (Int) -> Unit,
): Modifier = if (!enabled) this else this
    .pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var start: Offset? = null
            var done = false
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val pressed = event.changes.filter { it.pressed }
                if (pressed.isEmpty()) break
                if (pressed.size >= 3 && !done) {
                    val c = Offset(pressed.map { it.position.x }.average().toFloat(), pressed.map { it.position.y }.average().toFloat())
                    val from = start
                    if (from == null) start = c else {
                        val d = c - from
                        val threshold = 90.dp.toPx()
                        if (abs(d.y) > threshold && abs(d.y) > abs(d.x)) {
                            done = true
                            if (d.y < 0) onThreeUp() else onThreeDown()
                        } else if (abs(d.x) > threshold * 1.2f && abs(d.x) > abs(d.y)) {
                            done = true
                            onPage(if (d.x < 0) 1 else -1)
                        }
                    }
                }
            }
        }
    }
    .pointerInput(Unit) {
        var last = 0L
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.type == PointerEventType.Scroll) {
                    val delta = event.changes.firstOrNull()?.scrollDelta ?: continue
                    val now = System.currentTimeMillis()
                    val amount = if (abs(delta.x) > abs(delta.y)) delta.x else delta.y
                    if (abs(amount) >= 0.5f && now - last > 350) {
                        last = now
                        onPage(if (amount > 0) 1 else -1)
                    }
                }
            }
        }
    }

// ===================================================================================================
//  Слой планшетного режима: панель задач, боковая панель, плавающие виджеты
// ===================================================================================================

@Composable
fun TabletLayer(
    vm: LauncherViewModel,
    unobstructed: Boolean,
    items: List<HomeItem>,
    appMap: Map<String, AppInfo>,
    onLaunch: (AppInfo, Rect?) -> Unit,
    onDrawer: () -> Unit,
    onSearch: () -> Unit,
    onSettings: () -> Unit,
    onEditHome: () -> Unit,
    onWidgetPicker: () -> Unit,
    onPage: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val fx = LocalFx.current
    val config = TabletPrefs.config
    val sidebarOpen = rememberGestureDriver()
    // Приложения на панели: закреплённые из дока и недавние
    val pinned = remember(items, appMap) {
        items.filter { it.inDock && it.type == ItemType.APP }.sortedBy { it.x }.mapNotNull { appMap[it.appKey] }
    }
    val usageRecent by produceState(emptyList<String>(), config.showRunning, fx.pauseBackground) {
        while (config.showRunning) {
            value = withContext(Dispatchers.IO) { RunningApps.recentByUsage(context, 6) }
            delay(if (fx.pauseBackground) 30_000 else 10_000)
        }
    }
    val recentLimit = if (LocalThemeSpec.current.glass) 3 else 6
    val running = remember(usageRecent, RunningApps.launched.toList(), appMap, pinned, config.showRunning, recentLimit) {
        if (!config.showRunning) return@remember emptyList<AppInfo>()
        val packages = (usageRecent + RunningApps.launched).distinct()
        val pinnedPackages = pinned.map { it.packageName }.toSet()
        packages.filter { it !in pinnedPackages }.mapNotNull { pkg -> appMap.values.firstOrNull { it.packageName == pkg && !it.isWork } }.take(recentLimit)
    }
    val runningPackages = if (!config.showRunning) emptySet() else remember(usageRecent, RunningApps.launched.toList()) { (usageRecent + RunningApps.launched).toSet() }

    // Горячие клавиши
    if (unobstructed) DisposableEffect(config.hotkeys, config.sidebar, pinned, running) {
        TabletHotkeys.handler = TabletHotkeys.Handler(
            drawer = onDrawer, search = onSearch, desktop = { sidebarOpen.animateTo(0f, androidx.compose.animation.core.spring()) },
            page = onPage, settings = onSettings,
            sidebar = { if (config.sidebar) sidebarOpen.animateTo(if (sidebarOpen.progress > 0.5f) 0f else 1f, androidx.compose.animation.core.spring(0.8f, 400f)) },
            nextApp = {
                val next = running.firstOrNull() ?: pinned.firstOrNull()
                if (next != null) onLaunch(next, null)
            },
        )
        onDispose { TabletHotkeys.handler = null }
    }

    Box(modifier.fillMaxSize()) {
        if (unobstructed) FloatingWidgetsLayer(vm)
        if (unobstructed && config.sidebar) {
            TabletSidebar(
                driver = sidebarOpen, pinned = pinned, running = running, config = config,
                onLaunch = onLaunch, onSettings = onSettings, onEditHome = onEditHome, onWidgetPicker = {
                    onWidgetPicker()
                },
                onSplit = { TabletLaunch.toggleSplit(context) },
            )
        }
        if (config.taskbar) {
            Taskbar(
                pinned = pinned, running = running, runningPackages = runningPackages, config = config,
                onLaunch = onLaunch, onDrawer = onDrawer, onSearch = onSearch,
                onPin = { app -> vm.addAppToDock(app) },
                onUnpin = { app -> items.firstOrNull { it.inDock && it.appKey == app.key }?.let { vm.removeItem(it.id) } },
                onSidebar = {
                    if (unobstructed) sidebarOpen.animateTo(if (sidebarOpen.progress > 0.5f) 0f else 1f, androidx.compose.animation.core.spring(0.8f, 400f))
                },
                onSplit = { TabletLaunch.toggleSplit(context) },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}

// ---------- Панель задач ----------

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Taskbar(
    pinned: List<AppInfo>,
    running: List<AppInfo>,
    runningPackages: Set<String>,
    config: TabletConfig,
    onLaunch: (AppInfo, Rect?) -> Unit,
    onDrawer: () -> Unit,
    onSearch: () -> Unit,
    onPin: (AppInfo) -> Unit,
    onUnpin: (AppInfo) -> Unit,
    onSidebar: () -> Unit,
    onSplit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val fx = LocalFx.current
    val cfg = LocalConfiguration.current
    val density = LocalDensity.current
    val theme = LocalThemeSpec.current
    val settings = LocalSettings.current
    val colors = MaterialTheme.colorScheme
    val buttons = config.buttons
    val slots = remember(buttons, theme.glass, config.sidebar) { buttons.visible(theme.glass, config.sidebar) }
    val start = slots.takeWhile { it != BarSlot.APPS }
    val end = slots.drop(start.size + 1)
    val hasApps = pinned.isNotEmpty() || running.isNotEmpty()
    if (!hasApps && start.isEmpty() && end.isEmpty()) return
    fun invokeTool(slot: BarSlot) {
        when (slot) {
            BarSlot.DRAWER -> onDrawer()
            BarSlot.SEARCH -> onSearch()
            BarSlot.SIDEBAR -> onSidebar()
            BarSlot.SPLIT -> onSplit()
            BarSlot.APPS -> Unit
        }
    }
    val barHeight = config.barHeightDp(cfg.smallestScreenWidthDp, theme.glass, theme.lite, settings.glassReferenceLayout).dp
    val glass = theme.glass && !fx.lite
    val barShape = when {
        theme.glass -> settings.glassDockShape()
        theme.accentChrome -> RoundedCornerShape(settings.dockRadius.dp)
        else -> CircleShape
    }
    val background = when {
        glass -> Color.Transparent
        theme.glass -> colors.surfaceContainerHigh.copy(alpha = 0.82f)
        theme.accentChrome -> accentColors().panel
        else -> colors.surfaceContainer
    }
    val reference = theme.glass && settings.glassReferenceLayout
    val iconSize = barHeight * if (reference) 64f / 101f else if (theme.glass) 0.64f else 0.70f
    val gap = iconSize * if (theme.glass) 17f / 64f else 0.20f
    val inset = (barHeight - iconSize) / 2
    var hover by remember { mutableStateOf<Float?>(null) }
    var lastHover by remember { mutableFloatStateOf(0f) }
    var revealed by remember { mutableStateOf(true) }
    var menuFor by remember { mutableStateOf<String?>(null) }
    val centers = remember { HashMap<String, Float>() }

    val strength = if (fx.reducedAnim) 0f else animateFloatAsState(if (hover != null && config.magnify) 1f else 0f, Motion.spring(fx, Motion.Role.Expressive), label = "dockStrength").value
    val hoverX = if (fx.reducedAnim) 0f else animateFloatAsState(hover ?: lastHover, Motion.spring(fx, Motion.Role.Spatial), label = "dockHover").value
    val shown by animateFloatAsState(if (!config.autoHide || revealed) 1f else 0f, Motion.spring(fx, Motion.Role.Expressive), label = "dockShown")
    LaunchedEffect(hover, revealed, config.autoHide) {
        if (config.autoHide && revealed && hover == null) {
            delay(3000)
            if (hover == null) revealed = false
        }
    }

    val bottom = if (theme.glass) {
        val bars = androidx.compose.foundation.layout.WindowInsets.systemBars
        val nav = with(density) { bars.getBottom(this).toDp().value }
        Modifier.padding(bottom = com.example.expressivelauncher.data.GlassLayout.bottomInset(nav, 20f).dp)
    } else Modifier.navigationBarsPadding().padding(bottom = 10.dp)
    Box(modifier.fillMaxWidth().then(bottom), contentAlignment = Alignment.BottomCenter) {
        // Полоска у нижнего края возвращает скрытую панель
        if (config.autoHide && shown < 0.05f) {
            Box(
                Modifier.fillMaxWidth(0.5f).height(18.dp).pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val e = awaitPointerEvent(PointerEventPass.Initial)
                            if (e.type == PointerEventType.Press || e.type == PointerEventType.Enter || e.type == PointerEventType.Move) revealed = true
                        }
                    }
                },
            )
        }
        com.example.expressivelauncher.ui.components.DockSurface(
            shape = barShape,
            glass = glass,
            surfaceColor = background,
            elevation = if (theme.glass || theme.lite || fx.lite) 0.dp else 6.dp,
            modifier = Modifier
                .graphicsLayer {
                    translationY = (1f - shown) * (barHeight.toPx() + 40.dp.toPx())
                    alpha = shown.coerceIn(0f, 1f)
                }
                .padding(horizontal = 12.dp),
        ) {
            Row(
                Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = if (reference) iconSize * (19f / 64f) else inset, vertical = inset)
                    .pointerInput(config.magnify) {
                        awaitPointerEventScope {
                            while (true) {
                                val e = awaitPointerEvent(PointerEventPass.Initial)
                                val c = e.changes.firstOrNull() ?: continue
                                when (e.type) {
                                    PointerEventType.Press, PointerEventType.Move, PointerEventType.Enter ->
                                        if (c.type != PointerType.Mouse || e.type != PointerEventType.Press || !e.buttons.isSecondaryPressed) {
                                            hover = c.position.x
                                            lastHover = c.position.x
                                            revealed = true
                                        }
                                    PointerEventType.Release, PointerEventType.Exit -> hover = null
                                    else -> Unit
                                }
                                if (!c.pressed && e.type != PointerEventType.Move && e.type != PointerEventType.Enter) hover = null
                            }
                        }
                    },
                horizontalArrangement = Arrangement.spacedBy(gap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                @Composable fun commands(group: List<BarSlot>) {
                    if (group.isEmpty()) return
                    if (buttons.grouped(theme.glass)) {
                        GroupedTools(if (reference) iconSize * (60f / 64f) else iconSize, group, ::invokeTool)
                    } else {
                        for (slot in group) {
                            ToolButton(slot, buttons.style, iconSize, centers, hoverX, strength) { invokeTool(slot) }
                        }
                    }
                }
                commands(start)
                if (start.isNotEmpty() && hasApps) Divider(iconSize)
                pinned.forEachIndexed { index, app ->
                    if (config.groupSize > 0 && index > 0 && index % config.groupSize == 0) Divider(iconSize)
                    TaskIcon(app, iconSize, centers, hoverX, strength, runningPackages.contains(app.packageName), menuFor == app.key, { menuFor = it }, onLaunch, context, cfg.screenWidthDp, cfg.screenHeightDp, density.density, true, onPin, onUnpin)
                }
                if (config.showRunning && running.isNotEmpty()) {
                    if (pinned.isNotEmpty()) Divider(iconSize)
                    running.forEach { app ->
                        TaskIcon(app, iconSize, centers, hoverX, strength, true, menuFor == app.key, { menuFor = it }, onLaunch, context, cfg.screenWidthDp, cfg.screenHeightDp, density.density, false, onPin, onUnpin)
                    }
                }
                if (end.isNotEmpty() && hasApps && (!theme.glass || running.isEmpty())) Divider(iconSize)
                commands(end)
            }
        }
    }
}

internal val BarSlot.glyph: ImageVector
    @Composable get() = if (LocalThemeSpec.current.glass) {
        ImageVector.vectorResource(when (this) {
            BarSlot.DRAWER, BarSlot.APPS -> R.drawable.ic_glass_apps
            BarSlot.SEARCH -> R.drawable.ic_glass_search
            BarSlot.SIDEBAR -> R.drawable.ic_glass_sidebar
            BarSlot.SPLIT -> R.drawable.ic_glass_split
        })
    } else when (this) {
        BarSlot.DRAWER -> Icons.Rounded.Apps
        BarSlot.SEARCH -> Icons.Rounded.Search
        BarSlot.SIDEBAR -> Icons.Rounded.ViewSidebar
        BarSlot.SPLIT -> Icons.Rounded.VerticalSplit
        BarSlot.APPS -> Icons.Rounded.Apps
    }

internal val BarSlot.title: Int
    get() = when (this) {
        BarSlot.DRAWER -> R.string.tablet_launcher
        BarSlot.SEARCH -> R.string.search
        BarSlot.SIDEBAR -> R.string.tablet_sidebar_toggle
        BarSlot.SPLIT -> R.string.tablet_split
        BarSlot.APPS -> R.string.tablet_pinned_section
    }

private val BarSlot.tileColor: Color
    get() = when (this) {
        BarSlot.DRAWER -> Color(0xFF188AF7)
        BarSlot.SEARCH -> Color(0xFF655DE6)
        BarSlot.SPLIT -> Color(0xFF2D394A)
        BarSlot.SIDEBAR -> Color(0xFF009E90)
        BarSlot.APPS -> Color.Transparent
    }

@Composable
private fun GroupedTools(size: Dp, slots: List<BarSlot>, runTool: (BarSlot) -> Unit) {
    var open by remember(slots) { mutableStateOf(false) }
    val single = slots.singleOrNull()
    val label = stringResource(single?.title ?: R.string.tablet_tools)
    Box {
        Box(
            Modifier.size(size).clip(IosIconShape).background(single?.tileColor ?: Color.White.copy(alpha = 0.26f))
                .semantics { contentDescription = label }
                .clickable { if (single != null) runTool(single) else open = true },
            contentAlignment = Alignment.Center,
        ) {
            if (single != null) {
                Icon(single.glyph, null, Modifier.size(size * 0.6f), tint = Color.White)
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(size * 0.07f), horizontalAlignment = Alignment.CenterHorizontally) {
                    slots.chunked(2).forEach { pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(size * 0.07f)) {
                            for (slot in pair) {
                                Box(Modifier.size(size * 0.36f).clip(IosIconShape).background(slot.tileColor), contentAlignment = Alignment.Center) {
                                    Icon(slot.glyph, null, Modifier.size(size * 0.26f), tint = Color.White)
                                }
                            }
                        }
                    }
                }
            }
        }
        val toolGlass = LocalThemeSpec.current.glass
        val toolDark = com.example.expressivelauncher.ui.theme.isDarkFor(LocalSettings.current)
        DropdownMenu(
            expanded = open, onDismissRequest = { open = false },
            shape = RoundedCornerShape(24.dp),
            containerColor = if (toolGlass) (if (toolDark) com.example.expressivelauncher.ui.home.LiquidDarkMenuColor else Color(0xFFF6F7FB)).copy(alpha = 0.94f) else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
            border = if (toolGlass) androidx.compose.foundation.BorderStroke(0.75.dp, if (toolDark) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.08f)) else null,
            tonalElevation = if (toolGlass) 0.dp else 3.dp,
        ) {
            for (slot in slots) {
                DropdownMenuItem(text = { Text(stringResource(slot.title)) }, leadingIcon = { Icon(slot.glyph, null) },
                    onClick = { open = false; runTool(slot) })
            }
        }
    }
}

@Composable
private fun Divider(iconSize: Dp) {
    val spec = LocalThemeSpec.current
    val color = when {
        spec.glass -> Color.White.copy(alpha = 0.35f)
        spec.accentChrome -> accentColors().onPanel.copy(alpha = 0.34f)
        else -> MaterialTheme.colorScheme.outlineVariant
    }
    Box(Modifier.width(1.dp).height(iconSize * if (spec.glass) 62f / 64f else 0.86f).background(color, CircleShape))
}

/** Масштаб значка по расстоянию до пальца/курсора: гауссиана с шириной около полутора значков. */
private fun magnification(centerX: Float, hoverX: Float, strength: Float, sigma: Float): Float {
    val d = (hoverX - centerX) / sigma
    return 1f + 0.18f * strength.coerceIn(0f, 1f) * exp(-(d * d))
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TaskIcon(
    app: AppInfo,
    iconSize: androidx.compose.ui.unit.Dp,
    centers: HashMap<String, Float>,
    hoverX: Float,
    strength: Float,
    running: Boolean,
    menuOpen: Boolean,
    setMenu: (String?) -> Unit,
    onLaunch: (AppInfo, Rect?) -> Unit,
    context: Context,
    screenWidthDp: Int,
    screenHeightDp: Int,
    density: Float,
    isPinned: Boolean,
    onPin: (AppInfo) -> Unit,
    onUnpin: (AppInfo) -> Unit,
) {
    var bounds by remember { mutableStateOf<Rect?>(null) }
    val sigma = with(LocalDensity.current) { iconSize.toPx() * 1.5f }
    Box(
        Modifier
            .size(iconSize)
            .onGloballyPositioned {
                centers[app.key] = it.boundsInParent().center.x
                bounds = it.boundsInRoot()
            }
            .graphicsLayer {
                val s = magnification(centers[app.key] ?: 0f, hoverX, strength, sigma)
                scaleX = s
                scaleY = s
                transformOrigin = TransformOrigin(0.5f, 1f)
            }
            // Правая кнопка мыши — контекстное меню
            .pointerInput(app.key) {
                awaitPointerEventScope {
                    while (true) {
                        val e = awaitPointerEvent(PointerEventPass.Initial)
                        if (e.type == PointerEventType.Press && e.buttons.isSecondaryPressed) {
                            setMenu(app.key)
                            e.changes.forEach { it.consume() }
                        }
                    }
                }
            }
            .semantics { contentDescription = app.label }
            .combinedClickable(onClick = { onLaunch(app, bounds) }, onLongClick = { setMenu(app.key) }),
        contentAlignment = Alignment.Center,
    ) {
        AppIconImage(app, iconSize)
        if (running && !LocalThemeSpec.current.glass) {
            Box(Modifier.align(Alignment.BottomCenter).offset(y = 5.dp).size(5.dp).background(MaterialTheme.colorScheme.primary, CircleShape))
        }
        val spec = LocalThemeSpec.current
        val taskDark = com.example.expressivelauncher.ui.theme.isDarkFor(LocalSettings.current)
        DropdownMenu(
            expanded = menuOpen, onDismissRequest = { setMenu(null) },
            shape = RoundedCornerShape(if (spec.lite) 14.dp else 24.dp),
            containerColor = if (spec.glass) (if (taskDark) com.example.expressivelauncher.ui.home.LiquidDarkMenuColor else Color(0xFFF6F7FB)).copy(alpha = 0.94f) else MaterialTheme.colorScheme.surfaceContainerHigh,
            border = if (spec.glass) androidx.compose.foundation.BorderStroke(0.75.dp, if (taskDark) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.08f)) else null,
            tonalElevation = if (spec.glass) 0.dp else 3.dp,
        ) {
            DropdownMenuItem(text = { Text(stringResource(R.string.tablet_open)) }, onClick = { setMenu(null); onLaunch(app, bounds) })
            DropdownMenuItem(text = { Text(stringResource(R.string.tablet_open_window)) }, onClick = {
                setMenu(null)
                val w = (screenWidthDp * density).toInt()
                val h = (screenHeightDp * density).toInt()
                if (TabletLaunch.window(context, app.packageName, w, h)) RunningApps.note(app.packageName)
            })
            DropdownMenuItem(text = { Text(stringResource(R.string.tablet_open_side)) }, onClick = {
                setMenu(null)
                if (TabletLaunch.adjacent(context, app.packageName)) RunningApps.note(app.packageName)
            })
            DropdownMenuItem(
                text = { Text(stringResource(if (isPinned) R.string.tablet_unpin else R.string.tablet_pin)) },
                onClick = { setMenu(null); if (isPinned) onUnpin(app) else onPin(app) },
            )
        }
    }
}

@Composable
private fun ToolButton(
    slot: BarSlot,
    style: BarStyle,
    iconSize: Dp,
    centers: HashMap<String, Float>,
    hoverX: Float,
    strength: Float,
    onClick: () -> Unit,
) {
    val spec = LocalThemeSpec.current
    val accent = accentColors()
    val cs = MaterialTheme.colorScheme
    val key = slot.name
    val label = stringResource(slot.title)
    val bare = style == BarStyle.ICONS
    val ink = when {
        bare && spec.accentChrome -> accent.onPanel
        bare && spec.glass -> if (com.example.expressivelauncher.ui.LocalWallpaperLight.current) Color(0xFF202127) else Color.White
        bare -> cs.onSurface
        spec.accentChrome -> accent.onField
        else -> cs.onSecondaryContainer
    }
    val sigma = with(LocalDensity.current) { iconSize.toPx() * 1.5f }
    Box(
        Modifier
            .size(iconSize)
            .semantics { contentDescription = label }
            .onGloballyPositioned { centers[key] = it.boundsInParent().center.x }
            .graphicsLayer {
                val s = magnification(centers[key] ?: 0f, hoverX, strength, sigma)
                scaleX = s
                scaleY = s
                transformOrigin = TransformOrigin(0.5f, 1f)
            }
            .clip(if (spec.lite || style != BarStyle.THEME) CircleShape else RoundedCornerShape(iconSize * 0.3f))
            .background(if (bare) Color.Transparent else if (spec.accentChrome) accent.field else cs.secondaryContainer)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(slot.glyph, null, Modifier.size(iconSize * if (bare && spec.glass) 0.55f else if (bare) 0.62f else 0.5f), tint = ink)
    }
}

// ---------- Боковая панель ----------

@Composable
private fun TabletSidebar(
    driver: com.example.expressivelauncher.ui.motion.GestureDriver,
    pinned: List<AppInfo>,
    running: List<AppInfo>,
    config: TabletConfig,
    onLaunch: (AppInfo, Rect?) -> Unit,
    onSettings: () -> Unit,
    onEditHome: () -> Unit,
    onWidgetPicker: () -> Unit,
    onSplit: () -> Unit,
) {
    val fx = LocalFx.current
    val cfg = LocalConfiguration.current
    val density = LocalDensity.current
    val spec = LocalThemeSpec.current
    val accent = accentColors()
    val cs = MaterialTheme.colorScheme
    val glass = spec.glass && !fx.lite
    val panelShape = RoundedCornerShape(if (spec.lite) 18.dp else 30.dp)
    val panelInk = if (spec.accentChrome) accent.onPanel else cs.onSurface
    val hint = panelInk.copy(alpha = 0.78f)
    val panelWidth = minOf(320f, cfg.screenWidthDp * 0.4f).coerceAtLeast(240f).dp
    val panelPx = with(density) { panelWidth.toPx() }
    val end = config.sidebarEnd
    val sign = if (end) 1f else -1f
    val progress = driver.progress.coerceIn(0f, 1f)

    // Перетаскивание: палец ведёт панель, после отпускания она доезжает пружиной с учётом скорости
    fun Modifier.dragToOpen(): Modifier = pointerInput(end, panelPx) {
        val tracker = VelocityTracker()
        detectDragGestures(
            onDragStart = { driver.begin(); tracker.resetTracking() },
            onDragEnd = {
                val v = tracker.calculateVelocity().x / panelPx * -sign
                driver.release(v, Motion.spring(fx, Motion.Role.Expressive))
            },
            onDragCancel = { driver.animateTo(if (driver.progress > 0.5f) 1f else 0f, Motion.spring(fx, Motion.Role.Expressive)) },
        ) { change, drag ->
            tracker.addPosition(change.uptimeMillis, change.position)
            change.consume()
            driver.dragBy(-sign * drag.x / panelPx)
        }
    }

    androidx.activity.compose.BackHandler(progress > 0.01f) {
        driver.animateTo(0f, Motion.spring(fx, Motion.Role.Expressive))
    }
    Box(Modifier.fillMaxSize().zIndex(1f)) {
        if (progress > 0.01f) {
            Box(
                Modifier.fillMaxSize()
                    .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.32f * progress.coerceIn(0f, 1f)))
                    .clickable(indication = null, interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }) {
                        driver.animateTo(0f, Motion.spring(fx, Motion.Role.Expressive))
                    },
            )
        }
        // Язычок у края экрана
        Box(
            Modifier
                .align(if (end) Alignment.CenterEnd else Alignment.CenterStart)
                .fillMaxHeight(0.5f)
                .width(22.dp)
                .dragToOpen()
                .clickable(indication = null, interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }) {
                    driver.animateTo(1f, Motion.spring(fx, Motion.Role.Expressive))
                },
            contentAlignment = if (end) Alignment.CenterEnd else Alignment.CenterStart,
        ) {
            Box(Modifier.padding(horizontal = 4.dp).width(4.dp).height(64.dp).alpha(1f - progress.coerceIn(0f, 1f)).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f), CircleShape))
        }
        if (progress > 0.001f) {
            Surface(
                modifier = Modifier
                    .align(if (end) Alignment.CenterEnd else Alignment.CenterStart)
                    .statusBarsPadding().navigationBarsPadding().padding(10.dp)
                    .fillMaxHeight()
                    .width(panelWidth)
                    .graphicsLayer { translationX = (1f - progress) * (panelPx + 40.dp.toPx()) * sign }
                    .dragToOpen()
                    .then(if (glass) Modifier.liquidGlass(panelShape, cs.surface, frosted = true, tintAlphaOverride = 0.78f) else Modifier),
                shape = panelShape,
                color = when {
                    glass -> Color.Transparent
                    spec.accentChrome -> accent.panel
                    else -> cs.surfaceContainerHigh
                },
                contentColor = panelInk,
                shadowElevation = if (spec.accentChrome && !fx.lite) 10.dp else 0.dp,
            ) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.tablet_sidebar), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    val apps = (pinned + running).distinctBy { it.key }.take(12)
                    Text(stringResource(R.string.tablet_launcher), style = MaterialTheme.typography.labelLarge, color = hint)
                    apps.chunked(3).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { app ->
                                Column(
                                    Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).clickable { driver.animateTo(0f, Motion.spring(fx)); onLaunch(app, null) }.padding(6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    AppIconImage(app, 44.dp)
                                    Text(app.label, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            repeat(3 - row.size) { Box(Modifier.weight(1f)) }
                        }
                    }
                    Text(stringResource(R.string.tablet_tools), style = MaterialTheme.typography.labelLarge, color = hint)
                    SideTool(BarSlot.SPLIT.glyph, stringResource(R.string.tablet_split)) { driver.animateTo(0f, Motion.spring(fx)); onSplit() }
                    SideTool(Icons.Rounded.Widgets, stringResource(R.string.tablet_float_widget)) { driver.animateTo(0f, Motion.spring(fx)); onWidgetPicker() }
                    SideTool(Icons.Rounded.Edit, stringResource(R.string.tablet_edit_home)) { driver.animateTo(0f, Motion.spring(fx)); onEditHome() }
                    SideTool(Icons.Rounded.Settings, stringResource(R.string.tablet_settings)) { driver.animateTo(0f, Motion.spring(fx)); onSettings() }
                }
            }
        }
    }
}

@Composable
private fun SideTool(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    val spec = LocalThemeSpec.current
    val accent = accentColors()
    val cs = MaterialTheme.colorScheme
    val color = when {
        spec.accentChrome -> accent.field
        spec.glass -> cs.surface.copy(alpha = 0.54f)
        else -> cs.secondaryContainer
    }
    val ink = when {
        spec.accentChrome -> accent.onField
        spec.glass -> cs.onSurface
        else -> cs.onSecondaryContainer
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(if (spec.lite) 12.dp else 18.dp))
            .background(color).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint = ink)
        Text(label, style = MaterialTheme.typography.bodyMedium, color = ink)
    }
}

// ---------- Плавающие виджеты ----------

@Composable
private fun FloatingWidgetsLayer(vm: LauncherViewModel) {
    val list = TabletPrefs.floating
    val visible = remember { mutableStateOf(true) }
    for (widget in list.toList()) {
        androidx.compose.runtime.key(widget.widgetId) {
            FloatingWindow(vm, widget, visible)
        }
    }
}

@Composable
private fun FloatingWindow(vm: LauncherViewModel, widget: com.example.expressivelauncher.data.FloatingWidget, visible: State<Boolean>) {
    val density = LocalDensity.current
    val fx = LocalFx.current
    var x by remember(widget.widgetId) { mutableFloatStateOf(widget.x) }
    var y by remember(widget.widgetId) { mutableFloatStateOf(widget.y) }
    var w by remember(widget.widgetId) { mutableFloatStateOf(widget.w) }
    var h by remember(widget.widgetId) { mutableFloatStateOf(widget.h) }
    var raised by remember { mutableStateOf(false) }
    val appear by animateFloatAsState(1f, Motion.spring(fx, Motion.Role.Expressive), label = "floatAppear")
    val item = remember(widget.widgetId) {
        HomeItem(id = "float-${widget.widgetId}", type = ItemType.WIDGET, page = 0, x = 0, y = 0, widgetId = widget.widgetId, provider = widget.provider)
    }
    val display = LocalConfiguration.current
    val width = display.screenWidthDp.toFloat().coerceAtLeast(120f)
    val height = display.screenHeightDp.toFloat().coerceAtLeast(144f)
    fun constrain() {
        w = w.coerceAtMost(width)
        h = h.coerceAtMost(height - 36f)
        x = x.coerceIn(0f, width - w)
        y = y.coerceIn(28f, maxOf(28f, height - h))
    }
    androidx.compose.runtime.LaunchedEffect(width, height) { constrain() }
    fun save() {
        constrain()
        val index = TabletPrefs.floating.indexOfFirst { it.widgetId == widget.widgetId }
        if (index >= 0) TabletPrefs.setFloating(index, widget.copy(x = x, y = y, w = w, h = h))
    }
    val spec = LocalThemeSpec.current
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(if (spec.lite) 16.dp else 24.dp)
    val glass = spec.glass && !LocalFx.current.lite
    val chrome = if (spec.accentChrome) accentColors().panel else cs.surfaceContainerHigh
    val ink = if (spec.accentChrome) accentColors().onPanel else cs.onSurface
    Surface(
        modifier = Modifier
            .offset { IntOffset(with(density) { x.dp.roundToPx() }, with(density) { y.dp.roundToPx() }) }
            .size(w.dp, h.dp)
            .graphicsLayer { scaleX = 0.92f + 0.08f * appear; scaleY = 0.92f + 0.08f * appear; alpha = appear.coerceIn(0f, 1f) }
            .then(if (glass) Modifier.liquidGlass(shape, cs.surface, tintAlphaOverride = 0.56f) else Modifier),
        shape = shape,
        color = if (glass) Color.Transparent else cs.surfaceContainer,
        contentColor = ink,
        shadowElevation = if (glass || spec.lite || fx.lite) 0.dp else if (raised) 18.dp else 10.dp,
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().height(30.dp).background(if (glass) Color.Transparent else chrome)
                    .pointerInput(widget.widgetId) {
                        detectDragGestures(
                            onDragStart = { raised = true; TabletPrefs.bringToFront(widget.widgetId) },
                            onDragEnd = { raised = false; save() },
                            onDragCancel = { raised = false; save() },
                        ) { change, drag ->
                            change.consume()
                            x += drag.x / density.density
                            y += drag.y / density.density
                            constrain()
                        }
                    }
                    .padding(start = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f).height(4.dp).padding(end = 60.dp).background(ink.copy(alpha = 0.32f), CircleShape))
                Box(
                    Modifier.size(30.dp).clickable {
                        TabletPrefs.removeFloating(widget.widgetId)
                        vm.widgets.delete(widget.widgetId)
                    },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.Close, null, Modifier.size(16.dp)) }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                HomeWidget(item, vm.widgets, visible, Modifier.fillMaxSize())
                // Угол изменения размера
                Box(
                    Modifier.align(Alignment.BottomEnd).size(34.dp)
                        .pointerInput(widget.widgetId) {
                            detectDragGestures(onDragEnd = { save() }, onDragCancel = { save() }) { change, drag ->
                                change.consume()
                                w = (w + drag.x / density.density).coerceIn(120f, 900f)
                                h = (h + drag.y / density.density).coerceIn(96f, 900f)
                            }
                        },
                    contentAlignment = Alignment.BottomEnd,
                ) {
                    Box(Modifier.padding(8.dp).size(10.dp).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f), CircleShape))
                }
            }
        }
    }
}
