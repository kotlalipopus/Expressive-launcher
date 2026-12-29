package com.example.expressivelauncher

import com.example.expressivelauncher.data.uiString

import com.example.expressivelauncher.data.LauncherUiPacks

import com.example.expressivelauncher.data.TabletPrefs
import android.app.Activity
import android.app.WallpaperColors
import android.app.WallpaperManager
import android.app.role.RoleManager
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.pm.LauncherApps
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.IntentFilter
import android.os.PowerManager
import android.view.WindowManager
import androidx.compose.runtime.remember
import androidx.core.content.ContextCompat
import com.example.expressivelauncher.data.LockScreenOptions
import com.example.expressivelauncher.data.readLockDeviceSecure
import com.example.expressivelauncher.data.Permissions
import com.example.expressivelauncher.data.AppLanguage
import com.example.expressivelauncher.ui.Fx
import com.example.expressivelauncher.ui.LocalFx
import java.util.Locale
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.AlarmClock
import android.provider.OpenableColumns
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import com.example.expressivelauncher.ui.theme.themeFadeSource
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import com.example.expressivelauncher.data.AppInfo
import com.example.expressivelauncher.data.AppFont
import com.example.expressivelauncher.data.Badges
import com.example.expressivelauncher.data.GestureAccessibilityService
import com.example.expressivelauncher.ui.LocalBadges
import com.example.expressivelauncher.ui.LocalHostView
import com.example.expressivelauncher.ui.LocalRepo
import com.example.expressivelauncher.ui.LocalSettings
import com.example.expressivelauncher.ui.LocalWallpaperLight
import io.github.fletchmckee.liquid.liquefiable
import com.example.expressivelauncher.ui.components.backdropSource
import com.example.expressivelauncher.ui.components.WallpaperGlass
import com.example.expressivelauncher.ui.home.HomeActions
import com.example.expressivelauncher.ui.home.HomeScreen
import com.example.expressivelauncher.ui.settings.SettingsScreen
import com.example.expressivelauncher.ui.theme.CUSTOM_FONT_FILE
import com.example.expressivelauncher.ui.theme.LauncherTheme
import com.example.expressivelauncher.ui.theme.isDarkFor
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity(), HomeActions {
    private val vm: LauncherViewModel by viewModels()
    private var pinWidget by mutableStateOf<Pair<LauncherApps.PinItemRequest, AppWidgetProviderInfo>?>(null)

    override var homePressSignal: Int by mutableIntStateOf(0)
    override var assistSignal: Int by mutableIntStateOf(0)
    override var homeFromForeground: Boolean = false
    private val haptics by lazy { com.example.expressivelauncher.ui.components.Haptics(this) { vm.settings.value } }
    override var wakeSignal: Int by mutableIntStateOf(0)
    override var resumeSignal: Int by mutableIntStateOf(0)
    override var resumeHook: (() -> Unit)? = null
    override var hiddenHook: (() -> Unit)? = null
    override var homePressHook: ((fromForeground: Boolean) -> Unit)? = null
    override var defaultHomeSignal: Int by mutableIntStateOf(0)
    override var isPaused: Boolean = false
    override var pauseCount: Int = 0
    override var hiddenSignal: Int by mutableIntStateOf(0)
    private var wallpaperLight by mutableStateOf(false)
    private var darkTheme = false
    private var overSurface = false
    private var pendingIconApp: AppInfo? = null
    private var colorsListener: WallpaperManager.OnColorsChangedListener? = null
    private var lastSystemWallpaperId: Int? = null
    private var wallpaperCheck: kotlinx.coroutines.Job? = null
    private var showSettings by mutableStateOf(false)
    private var initialSettingsPage by mutableStateOf(com.example.expressivelauncher.ui.settings.SettingsPage.HOME)
    private var showLockScreen by mutableStateOf(false)
    private var lockDeviceSecure by mutableStateOf(true)
    private var systemColorsTick by mutableIntStateOf(0)
    private var unlockQueuedThisWake = false
    private var pendingUnlockAnim = false
    private var pendingUnlockAtMs = 0L
    private var homeWasVisible = false
    private val keyguard by lazy { getSystemService(android.app.KeyguardManager::class.java) }
    private val displayPower by lazy { getSystemService(PowerManager::class.java) }
    private val sleepingLock = LockDisplayPreparation(this) {
        if (keyguard.isKeyguardLocked) prepareLockScreen()
    }
    private val lockReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            sleepingLock.cancel()
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    unlockQueuedThisWake = false
                    autoAuthHandler.removeCallbacks(autoAuthRunnable)
                    autoAuthAttemptedThisWake = false
                    keyguardFallback = false
                    unlockingKeyguard = false
                    pendingUnlockAnim = false
                    pendingUnlockAtMs = 0L
                    if (homeWasVisible && usesLauncherLockScreen()) sleepingLock.schedule()
                }
                Intent.ACTION_SCREEN_ON -> if (keyguard.isKeyguardLocked) {
                    prepareLockScreen()
                    autoAuthAttemptedThisWake = false
                    scheduleAutoAuth()
                } else if (homeWasVisible && !showLockScreen) {
                    // With no keyguard Android may omit USER_PRESENT entirely.
                    queueUnlockWave()
                }
                Intent.ACTION_USER_PRESENT -> {
                    val wasLock = showLockScreen
                    // On Pixel the separate task can stop Home before SCREEN_OFF.
                    // Queue on USER_PRESENT even if Home has not resumed yet.
                    val unlockedToHome = wasLock || homeWasVisible || LockScreenActivity.isVisible ||
                        (GestureAccessibilityService.instance != null && vm.settings.value.lockScreen.enabled)
                    closeLockScreen()
                    if (unlockedToHome && !wasLock) queueUnlockWave()
                }
            }
        }
    }
    /** Системная настройка «Убрать анимации» выключена; перечитывается при возвращении в лаунчер. */
    private var animatorsOn by mutableStateOf(android.animation.ValueAnimator.areAnimatorsEnabled())
    /** Размытие обоев за окном: его просят стол (меню приложений, папка) и стеклянные настройки/онбординг. */
    private var homeBlurDp = 0
    private var overlayBlurDp = 0
    /** Размыт ли фон за окном сейчас: так же размываются и свои обои лаунчера, которые лежат в самом окне. */
    private var behindBlurred by mutableStateOf(false)
    /** Размыт ли фон под меню приложений (его просит стол). */
    private var drawerBlurred by mutableStateOf(false)
    /** Яркость своих обоев лаунчера, если они включены и загружены; null — решают системные обои. */
    private var customWallpaperLight: Boolean? = null
    private var powerSave by mutableStateOf(false)
    override var crossWindowBlur: Boolean by mutableStateOf(false)
    private val blurListener = java.util.function.Consumer<Boolean> { crossWindowBlur = it }
    private val powerReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) { readPowerSave() }
    }

    private companion object {
        const val REQ_CONFIGURE = 4711
        const val REQ_RECONFIGURE = 4712
        /** Смена языка пересоздаёт окно; пользователь должен остаться в настройках. */
        var reopenSettings = false
    }

    /** Язык применяем к контексту окна, а не меняем для всего процесса: так работает на всех версиях Android. */
    override fun attachBaseContext(base: Context) {
        val configured = LauncherUiPacks.configuredContext(base)
        val locale = configured.resources.configuration.locales[0]
        Locale.setDefault(locale)
        super.attachBaseContext(configured)
    }

    override fun setLanguage(language: AppLanguage) {
        val previous = vm.settings.value
        if (previous.language == language && previous.remoteUiLanguageTag == null) return
        vm.updateSettings { it.copy(language = language, remoteUiLanguageTag = null) }
        LauncherUiPacks.activate(this, null)
        reopenSettings = true
        recreate()
    }

    override fun setRemoteLanguage(tag: String) {
        if (LauncherUiPacks.canonical(tag) != tag || !LauncherUiPacks.activate(this, tag)) return
        vm.updateSettings {
            it.copy(
                language = AppLanguage.entries.firstOrNull { lang -> lang.tag == tag } ?: it.language,
                remoteUiLanguageTag = tag,
            )
        }
        reopenSettings = true
        recreate()
    }

    private fun isPowerSaveActive(s: com.example.expressivelauncher.data.Settings = vm.settings.value): Boolean =
        when (s.powerSaveTrigger) {
            com.example.expressivelauncher.data.PowerSaveTrigger.ALWAYS -> true
            com.example.expressivelauncher.data.PowerSaveTrigger.SYSTEM -> powerSave
            com.example.expressivelauncher.data.PowerSaveTrigger.OFF -> false
        }

    private fun readPowerSave() {
        val next = getSystemService(PowerManager::class.java).isPowerSaveMode
        if (powerSave != next) {
            powerSave = next
            requestMaxRefreshRate()
            applyBlur()
            if (isPowerSaveActive()) com.example.expressivelauncher.ui.motion.AdaptiveMotion.detach()
            else if (!isPaused) com.example.expressivelauncher.ui.motion.AdaptiveMotion.attach(this)
        }
    }

    private fun syncSystemColors(forceThemeTick: Boolean = false) {
        val iconsChanged = vm.repo.checkSystemColorsChanged()
        if (iconsChanged || forceThemeTick) systemColorsTick++
    }

    /** На планшетах рабочий стол работает и в горизонтальной ориентации; на телефонах остаётся вертикальным. */
    private fun applyTabletOrientation() {
        val tablet = TabletPrefs.active(resources.configuration.smallestScreenWidthDp) && TabletPrefs.config.rotate
        val wanted = if (tablet) android.content.pm.ActivityInfo.SCREEN_ORIENTATION_FULL_USER else android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        if (requestedOrientation != wanted) requestedOrientation = wanted
    }

    /** Горячие клавиши планшетного режима (Meta+A, Ctrl+Пробел, Alt+Tab и другие). */
    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        if (com.example.expressivelauncher.ui.tablet.TabletHotkeys.handle(event)) return true
        return super.dispatchKeyEvent(event)
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        applyTabletOrientation()
        syncSystemColors(forceThemeTick = true)
        applySystemBars()
    }

    private val exportLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) lifecycleScope.launch(Dispatchers.IO) {
            val ok = runCatching {
                contentResolver.openOutputStream(uri)?.use { it.write(vm.exportLayout().toByteArray()) } != null
            }.getOrDefault(false)
            toast(if (ok) R.string.export_done else R.string.backup_failed)
        }
    }

    private val importLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) lifecycleScope.launch {
            val json = withContext(Dispatchers.IO) {
                runCatching { contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() } }.getOrNull()
            }
            val before = vm.settings.value.let { it.language to it.remoteUiLanguageTag }
            val ok = json != null && vm.importLayout(json)
            toast(if (ok) R.string.import_settings_done else R.string.backup_failed)
            // Язык применяется к окну при создании: после восстановления другого языка окно пересоздаём
            if (ok && vm.settings.value.let { it.language to it.remoteUiLanguageTag } != before) { reopenSettings = true; recreate() }
        }
    }

    private val fontLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) lifecycleScope.launch {
            val name = withContext(Dispatchers.IO) { installFont(uri) }
            if (name != null) {
                vm.updateSettings { it.copy(font = AppFont.CUSTOM, fontCustomized = true, customFontName = name, customFontRev = it.customFontRev + 1) }
            } else toast(R.string.font_failed)
        }
    }

    /** Копирует шрифт во внутреннее хранилище; возвращает имя файла или null, если это не шрифт. */
    private fun installFont(uri: Uri): String? = runCatching {
        val tmp = File(filesDir, "$CUSTOM_FONT_FILE.tmp")
        val rev = vm.settings.value.customFontRev + 1
        contentResolver.openInputStream(uri)?.use { input -> tmp.outputStream().use { input.copyTo(it) } } ?: return null
        if (Typeface.Builder(tmp).build() == null) { tmp.delete(); return null }
        val dest = File(filesDir, "custom_font_$rev.ttf")
        // Старые шрифты удаляем только после того, как новый файл готов: иначе неудачная копия
        // оставила бы настройки со ссылкой на уже удалённый файл
        val ok = if (tmp.renameTo(dest)) true else runCatching { tmp.copyTo(dest, overwrite = true); true }.getOrDefault(false)
        tmp.delete()
        if (!ok) { dest.delete(); return null }
        filesDir.listFiles { f -> f.name.startsWith("custom_font") && f.name != dest.name }?.forEach { it.delete() }
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        } ?: "font"
    }.getOrNull()

    private val iconThemeLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) lifecycleScope.launch {
            val theme = withContext(Dispatchers.IO) { vm.repo.themes.importZip(uri) }
            if (theme != null) {
                vm.updateSettings { it.withIconTheme(theme.id) }
                toast(R.string.icon_theme_imported)
            } else toast(R.string.icon_theme_failed)
        }
    }

    private val appIconLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val app = pendingIconApp
        pendingIconApp = null
        if (uri != null && app != null) lifecycleScope.launch {
            if (vm.repo.setOverride(app, uri)) {
                val cur = com.example.expressivelauncher.data.AppStyles.of(app.key)
                if (cur?.iconPackId != null || cur?.iconDrawable != null) {
                    com.example.expressivelauncher.data.AppStyles.set(this@MainActivity, app.key, cur.copy(iconPackId = null, iconDrawable = null))
                }
            } else {
                toast(R.string.icon_failed)
            }
        }
    }

    private val bindLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val p = vm.pendingWidget ?: return@registerForActivityResult
        if (result.resultCode == Activity.RESULT_OK) finishBinding(p) else cancelWidget(p)
    }

    /**
     * Запрос роли домашнего приложения. Запускать такой intent обязательно через startActivityForResult:
     * PermissionController определяет, кто просит роль, по getCallingPackage(), а при обычном startActivity
     * он пустой — диалог молча закрывается (в логах «Package name cannot be null or empty»).
     */
    private val roleRequest = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        defaultHomeSignal++
    }

    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        TabletPrefs.init(this)
        com.example.expressivelauncher.ui.motion.AdaptiveMotion.init(this)
        com.example.expressivelauncher.data.PluginPerf.init(this)
        com.example.expressivelauncher.ui.components.CustomWallpaper.active =
            vm.settings.value.customWallpaper && com.example.expressivelauncher.ui.components.CustomWallpaper.hasFile(this)
        applyTabletOrientation()
        val initialLockOn = usesLauncherLockScreen()
        setShowWhenLocked(initialLockOn)
        if (initialLockOn && displayPower.isInteractive && keyguard.isKeyguardLocked) {
            lockDeviceSecure = readLockDeviceSecure(this)
            showLockScreen = true
        }
        ContextCompat.registerReceiver(this, lockReceiver, IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }, ContextCompat.RECEIVER_NOT_EXPORTED)
        if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
        // Возврат на стол: окно приложения растворяется, а не уезжает системной анимацией в сторону —
        // сворачивание в значок рисует сам лаунчер (LaunchPortal), и две анимации не спорят друг с другом
        applyActivityTransitions(vm.settings.value.ignoreSystemAnimSpeed)
        requestMaxRefreshRate()
        watchWallpaperColors()
        if (Build.VERSION.SDK_INT >= 33) {
            lifecycleScope.launch(Dispatchers.Default) {
                kotlinx.coroutines.delay(350)
                com.example.expressivelauncher.ui.components.warmLiquidShader()
                com.example.expressivelauncher.ui.home.warmWidgetShader()
            }
        }
        if (reopenSettings) { reopenSettings = false; showSettings = true }
        if (intent?.action == Intent.ACTION_ASSIST) {
            closeSettings()
            assistSignal++
        }
        if (com.example.expressivelauncher.data.CrashLog.takeUnseen(this)) {
            com.example.expressivelauncher.ui.components.LauncherToast.show(uiString(R.string.crash_restarted))
        }
        receivePinnedWidget(intent)
        setContent {
            val raw by vm.settings.collectAsState()
            val powerSaveActive = isPowerSaveActive(raw)
            val effectiveRaw = if (powerSaveActive && raw.powerSaveAmoled) raw.copy(amoled = true) else raw
            val effectiveAnimatorsOn = animatorsOn || raw.ignoreSystemAnimSpeed
            // Тема перекрывает то, что противоречит её характеру; весь интерфейс читает уже итоговые настройки
            val spec = com.example.expressivelauncher.ui.theme.LauncherThemes.of(raw.style)
            val config = androidx.compose.ui.platform.LocalConfiguration.current
            val tablet = TabletPrefs.active(config.smallestScreenWidthDp)
            val phoneSide = com.example.expressivelauncher.data.glassPhoneSide(
                config.screenWidthDp, spec.glass, tablet, raw.glassReferenceLayout,
            )
            val settings = remember(effectiveRaw, spec, effectiveAnimatorsOn, phoneSide, tablet) {
                val themed = spec.effective(effectiveRaw, effectiveAnimatorsOn)
                themed.copy(
                    glassPhoneIconDp = phoneSide,
                    glassTablet = spec.glass && tablet,
                    tabletLayout = tablet,
                )
            }
            // Адаптивная плавность: при просадках кадров сначала отключается размытие, потом вся тяжёлая графика
            androidx.compose.runtime.LaunchedEffect(TabletPrefs.config.mode, TabletPrefs.config.rotate,
                androidx.compose.ui.platform.LocalConfiguration.current.smallestScreenWidthDp) {
                applyTabletOrientation()
            }
            androidx.compose.runtime.LaunchedEffect(
                powerSaveActive, raw.powerSaveCapRefresh, raw.powerSaveSimplifyGraphics,
            ) {
                requestMaxRefreshRate()
                applyBlur()
                if (powerSaveActive) com.example.expressivelauncher.ui.motion.AdaptiveMotion.detach()
                else if (!isPaused) com.example.expressivelauncher.ui.motion.AdaptiveMotion.attach(this@MainActivity)
            }
            val motionLevel = com.example.expressivelauncher.ui.motion.AdaptiveMotion.level
            val adaptiveOn = com.example.expressivelauncher.ui.motion.AdaptiveMotion.enabled
            val lite = spec.lite || (powerSaveActive && raw.powerSaveSimplifyGraphics) ||
                (adaptiveOn && motionLevel == com.example.expressivelauncher.ui.motion.MotionLevel.Minimal)
            val reducedBlur = adaptiveOn && motionLevel != com.example.expressivelauncher.ui.motion.MotionLevel.Full
            val animLevel = when {
                !effectiveAnimatorsOn -> com.example.expressivelauncher.data.PowerSaveMotion.MINIMAL
                powerSaveActive -> raw.powerSaveMotion
                adaptiveOn && motionLevel == com.example.expressivelauncher.ui.motion.MotionLevel.Minimal ->
                    com.example.expressivelauncher.data.PowerSaveMotion.LIGHT
                else -> com.example.expressivelauncher.data.PowerSaveMotion.FULL
            }
            val pauseBg = powerSaveActive && raw.powerSavePauseBackground
            val fx = remember(lite, reducedBlur, powerSaveActive, powerSave, animLevel, pauseBg, settings.animSpeed, settings.animBounce, settings.blurBackground, effectiveAnimatorsOn) {
                Fx(
                    lite = lite,
                    blur = settings.blurBackground && !lite && !reducedBlur,
                    // Облегчённый режим: честная скорость без отскока пружины; «Минимум» / «Убрать анимации» — ускоренно
                    speed = settings.animSpeed * when (animLevel) {
                        com.example.expressivelauncher.data.PowerSaveMotion.MINIMAL -> 1.5f
                        com.example.expressivelauncher.data.PowerSaveMotion.LIGHT -> 1f
                        com.example.expressivelauncher.data.PowerSaveMotion.FULL -> 1f
                    } * (if (effectiveAnimatorsOn) 1f else 4f),
                    bounce = if (animLevel != com.example.expressivelauncher.data.PowerSaveMotion.FULL) 0f else settings.animBounce,
                    powerSave = powerSaveActive,
                    systemPowerSave = powerSave,
                    animLevel = animLevel,
                    pauseBackground = pauseBg,
                )
            }
            val fade = com.example.expressivelauncher.ui.theme.rememberThemeFade()
            val onboarding = raw.onboardingVersion < com.example.expressivelauncher.ui.onboarding.ONBOARDING_VERSION
            // Состояние, а не карта: обновление уведомлений не должно рекомпозировать весь стол
            val badges = Badges.counts.collectAsState()
            val dark = isDarkFor(settings)
            SideEffect {
                darkTheme = dark
                applySystemBars()
                setShowWhenLocked(usesLauncherLockScreen(settings.lockScreen))
                applyActivityTransitions(raw.ignoreSystemAnimSpeed)
            }
            // Настройки и онбординг показывают обои без значков рабочего стола
            val overGlass = spec.glass && (showSettings || onboarding)
            // Свои обои лаунчера: рисуются в окне, системные обои за ним не нужны (живые ещё и тратят батарею)
            val context = androidx.compose.ui.platform.LocalContext.current
            val customOn = settings.customWallpaper && remember(settings.customWallpaper, com.example.expressivelauncher.ui.components.CustomWallpaper.version) {
                com.example.expressivelauncher.ui.components.CustomWallpaper.hasFile(context)
            }
            val customImage = com.example.expressivelauncher.ui.components.CustomWallpaper.image
            androidx.compose.runtime.LaunchedEffect(customOn) {
                if (com.example.expressivelauncher.ui.components.CustomWallpaper.active != customOn) {
                    com.example.expressivelauncher.ui.components.CustomWallpaper.active = customOn
                    WallpaperGlass.invalidate()
                }
            }
            val customReady = customOn && customImage != null
            com.example.expressivelauncher.ui.components.CustomWallpaper.parallaxOn = settings.wallpaperParallax && !lite
            androidx.compose.runtime.LaunchedEffect(settings.wallpaperBlur) {
                // Ползунок двигают — пересобираем картинку, когда он остановился
                kotlinx.coroutines.delay(250)
                com.example.expressivelauncher.ui.components.CustomWallpaper.setBlur(settings.wallpaperBlur)
            }
            val customLight = com.example.expressivelauncher.ui.components.CustomWallpaper.light
            SideEffect {
                // Флаг показа системных обоев не снимаем даже со своими обоями: по нему Android считает окно
                // рабочим столом и раскрывает приложения из значка. Без флага лаунчер для системы — обычное
                // приложение, и запуск шёл стандартным сдвигом вбок (это и был рывок). Свою картинку рисуем поверх
                val light = if (customReady) customLight else null
                if (light != customWallpaperLight) {
                    customWallpaperLight = light
                    applySystemBars()
                }
            }
            val homeAlphaState = if (lite) {
                androidx.compose.runtime.rememberUpdatedState(if (overGlass) 0f else 1f)
            } else {
                androidx.compose.animation.core.animateFloatAsState(
                    targetValue = if (overGlass) 0f else 1f,
                    animationSpec = when {
                        fx.minimalAnim -> androidx.compose.animation.core.tween(80)
                        fx.lightAnim -> androidx.compose.animation.core.tween(150)
                        else -> androidx.compose.animation.core.spring()
                    },
                    label = "homeUnderGlass",
                )
            }
            val blurOnboarding = spec.glass && onboarding && fx.blur
            androidx.compose.runtime.LaunchedEffect(blurOnboarding, settings.blurStrength) {
                overlayBlurDp = if (blurOnboarding) (48f * settings.blurStrength).toInt().coerceIn(8, 96) else 0
                applyBlur()
            }
            // LIQUID_AGSL читает CustomWallpaper.image / WallpaperBlur.frame напрямую без лишнего полноэкранного liquefiable-слоя.
            val glassScreen = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize
            if (spec.glass && !lite && settings.glassIconStyle == com.example.expressivelauncher.data.GlassIconStyle.CLEAR) {
                androidx.compose.runtime.LaunchedEffect(glassScreen, settings.blurStrength, WallpaperGlass.key, customOn) {
                    com.example.expressivelauncher.ui.components.WallpaperBlur.ensure(context, glassScreen, settings.blurStrength, needClear = true)
                }
            }
            LauncherTheme(settings, fx, spec, systemColorsKey = systemColorsTick) {
                CompositionLocalProvider(
                    com.example.expressivelauncher.ui.components.LocalWallLiquid provides null,
                    com.example.expressivelauncher.ui.components.LocalSharpWall provides null,
                    com.example.expressivelauncher.ui.components.LocalHomeLiquid provides null,
                    com.example.expressivelauncher.ui.theme.LocalThemeSpec provides spec,
                    com.example.expressivelauncher.ui.theme.LocalThemeFade provides fade,
                    LocalFx provides fx,
                    com.example.expressivelauncher.ui.LocalHaptics provides haptics,
                    LocalRepo provides vm.repo,
                    LocalSettings provides settings,
                    LocalBadges provides badges,
                    LocalHostView provides window.decorView,
                    LocalWallpaperLight provides (if (customReady) customLight else wallpaperLight),
                ) {
                    Box(Modifier.fillMaxSize().themeFadeSource(fade)) {
                        if (customOn) LiveWallpaper(blurred = { drawerBlurred })
                        // Под настройками — лёгкое затемнение чёткой картинки вместо размытия: заголовки читаются,
                        // а стекло панелей преломляет саму картинку (затемнение не входит в источник стекла)
                        if (customOn) HomeDimUnderGlass(homeAlphaState)
                        // HomeScreen leaves composition while locked. Remember the last
                        // displayed wave outside that branch, including swipe-only unlock.
                        val shownWake = androidx.compose.runtime.remember { mutableIntStateOf(0) }
                        if (showLockScreen) {
                            com.example.expressivelauncher.ui.home.LauncherLockScreen(
                                settings.lockScreen,
                                Modifier.fillMaxSize(),
                                deviceSecure = lockDeviceSecure,
                                isPreview = previewLock,
                                onUnlock = { unlockFromLauncher() },
                                onOpenWidget = if (previewLock) null else ::openWidgetAfterUnlock,
                                authenticating = unlockingKeyguard,
                                onUpdateOptions = { transform ->
                                    vm.updateSettings { it.copy(lockScreen = transform(it.lockScreen)) }
                                },
                                onEditingChange = {
                                    editingLockScreen = it
                                    if (it) autoAuthHandler.removeCallbacks(autoAuthRunnable)
                                },
                            )
                            com.example.expressivelauncher.ui.components.LauncherToastHost()
                        } else {
                        Box(
                            Modifier.fillMaxSize().graphicsLayer {
                                val a = homeAlphaState.value
                                alpha = a
                                compositingStrategy = if (a < 0.999f) {
                                    androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                                } else androidx.compose.ui.graphics.CompositingStrategy.Auto
                            },
                        ) {
                            HomeScreen(vm, this@MainActivity, shownWake, showDesktopPlugin = !showSettings && !onboarding)
                        }
                        AnimatedVisibility(
                            visible = showSettings,
                            enter = when {
                                fx.minimalAnim -> fadeIn(androidx.compose.animation.core.tween(90))
                                fx.lightAnim -> fadeIn(androidx.compose.animation.core.tween(150)) +
                                    scaleIn(
                                        androidx.compose.animation.core.tween(170, easing = com.example.expressivelauncher.ui.motion.Motion.EmphasizedDecelerate),
                                        initialScale = 0.95f,
                                    )
                                spec.glass -> {
                                    fadeIn(androidx.compose.animation.core.tween(210)) +
                                        scaleIn(androidx.compose.animation.core.spring(0.80f, 350f), initialScale = 0.92f) +
                                        slideInVertically(androidx.compose.animation.core.spring(0.80f, 350f)) { it / 8 }
                                }
                                else -> {
                                    fadeIn(MaterialTheme.motionScheme.fastEffectsSpec()) +
                                        scaleIn(MaterialTheme.motionScheme.defaultSpatialSpec(), initialScale = 0.9f) +
                                        slideInVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) { it / 10 }
                                }
                            },
                            exit = when {
                                fx.minimalAnim -> fadeOut(androidx.compose.animation.core.tween(70))
                                fx.lightAnim -> fadeOut(androidx.compose.animation.core.tween(115)) +
                                    scaleOut(
                                        androidx.compose.animation.core.tween(130, easing = com.example.expressivelauncher.ui.motion.Motion.EmphasizedAccelerate),
                                        targetScale = 0.97f,
                                    )
                                else -> fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()) +
                                    scaleOut(MaterialTheme.motionScheme.fastSpatialSpec(), targetScale = 0.94f)
                            },
                        ) {
                            val remoteRtl = LauncherUiPacks.activeTag?.let {
                                android.text.TextUtils.getLayoutDirectionFromLocale(Locale.forLanguageTag(it)) == android.view.View.LAYOUT_DIRECTION_RTL
                            } == true
                            androidx.compose.runtime.CompositionLocalProvider(
                                androidx.compose.ui.platform.LocalLayoutDirection provides (
                                    if (remoteRtl) androidx.compose.ui.unit.LayoutDirection.Rtl
                                    else androidx.compose.ui.platform.LocalLayoutDirection.current
                                )
                            ) {
                                SettingsScreen(vm, this@MainActivity, initialPage = initialSettingsPage) { closeSettings() }
                            }
                        }
                        com.example.expressivelauncher.ui.onboarding.OnboardingHost(
                            visible = onboarding,
                            vm = vm,
                            actions = this@MainActivity,
                            onFinished = { wakeSignal++ },
                        )
                        com.example.expressivelauncher.ui.components.LauncherToastHost()
                        pinWidget?.let { (request, info) ->
                            androidx.compose.material3.AlertDialog(
                                onDismissRequest = { pinWidget = null },
                                title = { androidx.compose.material3.Text(com.example.expressivelauncher.data.stringResource(R.string.widget_add_button)) },
                                text = {
                                    androidx.compose.material3.Text(runCatching {
                                        info.loadLabel(packageManager)
                                    }.getOrNull().orEmpty().ifBlank { info.provider.packageName })
                                },
                                confirmButton = {
                                    androidx.compose.material3.TextButton(onClick = {
                                        pinWidget = null
                                        acceptPinnedWidget(request, info)
                                    }) {
                                        androidx.compose.material3.Text(com.example.expressivelauncher.data.stringResource(R.string.widget_add_button))
                                    }
                                },
                                dismissButton = {
                                    androidx.compose.material3.TextButton(onClick = { pinWidget = null }) {
                                        androidx.compose.material3.Text(com.example.expressivelauncher.data.stringResource(R.string.cancel))
                                    }
                                },
                            )
                        }
                        com.example.expressivelauncher.ui.theme.ThemeFadeOverlay(fade)
                        }
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        val lockEnabled = usesLauncherLockScreen()
        setShowWhenLocked(lockEnabled)
        // Если экран проснулся заблокированным — всегда показываем наш экран блокировки
        if (lockEnabled && keyguard.isKeyguardLocked) {
            lockDeviceSecure = readLockDeviceSecure(this)
            previewLock = false
            showLockScreen = true
        }
        vm.widgets.startListening()
        if (com.example.expressivelauncher.ui.components.WallpaperBlur.consumeNeedsReensure()) {
            WallpaperGlass.invalidate()
        }
        readPowerSave()
        ContextCompat.registerReceiver(this, powerReceiver, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
        if (Build.VERSION.SDK_INT >= 31) {
            crossWindowBlur = windowManager.isCrossWindowBlurEnabled
            windowManager.addCrossWindowBlurEnabledListener(blurListener)
        }
    }

    override fun onResume() {
        super.onResume()
        readPowerSave()
        if (!isPowerSaveActive()) com.example.expressivelauncher.ui.motion.AdaptiveMotion.attach(this)
        else com.example.expressivelauncher.ui.motion.AdaptiveMotion.detach()
        applyTabletOrientation()
        homeWasVisible = true
        val lockEnabled = usesLauncherLockScreen()
        setShowWhenLocked(lockEnabled)
        if (lockEnabled && keyguard.isKeyguardLocked) {
            lockDeviceSecure = readLockDeviceSecure(this)
            previewLock = false
            showLockScreen = true
            if (displayPower.isInteractive) scheduleAutoAuth()
        } else if (displayPower.isInteractive && !keyguard.isKeyguardLocked && !previewLock) {
            closeLockScreen()
        }
        syncSystemColors()
        // Доступ к обоям и слушателю уведомлений мог обновиться или отвязаться после переустановки
        WallpaperGlass.refreshAccess()
        checkSystemWallpaper()
        com.example.expressivelauncher.data.BadgeListenerService.ensureBound(this)
        animatorsOn = android.animation.ValueAnimator.areAnimatorsEnabled()
        requestMaxRefreshRate()
        applyActivityTransitions(vm.settings.value.ignoreSystemAnimSpeed)
        if (isPaused) {
            isPaused = false
            // До первого кадра стол уже сворачивает окно: пропущенного кадра с «уехавшим» столом нет
            resumeHook?.invoke()
            resumeSignal++
        }
        tryFireUnlockAnim()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            if (displayPower.isInteractive && !keyguard.isKeyguardLocked && !previewLock) closeLockScreen()
            else if (showLockScreen && !previewLock && displayPower.isInteractive) scheduleAutoAuth(60L)
            applySystemBars()
            tryFireUnlockAnim()
        }
    }

    /**
     * Запускает анимацию разблокировки только когда лаунчер реально виден и получил фокус окна
     * (после ухода системного экрана блокировки), иначе большая часть волны успевала пройти за ним.
     */
    private fun tryFireUnlockAnim() {
        if (LockScreenActivity.takeHomeWave() && !unlockQueuedThisWake && !showSettings && !previewLock) {
            markUnlockPending()
        }
        if (!pendingUnlockAnim) return
        val age = android.os.SystemClock.uptimeMillis() - pendingUnlockAtMs
        if (pendingUnlockAtMs <= 0L || age > 1500L) {
            pendingUnlockAnim = false
            pendingUnlockAtMs = 0L
            return
        }
        if (isPaused || !hasWindowFocus() || !displayPower.isInteractive || keyguard.isKeyguardLocked || showLockScreen || showSettings) return
        pendingUnlockAnim = false
        pendingUnlockAtMs = 0L
        wakeSignal++
    }

    private var lastDisplayModeId = 0
    private var lastIgnoreSysAnim: Boolean? = null

    /** Запрашивает режим дисплея с тем же разрешением и максимальной частотой обновления (например, 120 Гц). */
    private fun requestMaxRefreshRate() {
        runCatching {
            val lp = window.attributes ?: return
            // В энергосбережении не форсируем 120 Гц, если включено ограничение частоты
            if (isPowerSaveActive() && vm.settings.value.powerSaveCapRefresh) {
                lastDisplayModeId = 0
                if (lp.preferredDisplayModeId != 0) {
                    lp.preferredDisplayModeId = 0
                    window.attributes = lp
                }
                return
            }
            if (lastDisplayModeId != 0 && lp.preferredDisplayModeId == lastDisplayModeId) return
            val disp = if (Build.VERSION.SDK_INT >= 30) display else {
                @Suppress("DEPRECATION")
                windowManager.defaultDisplay
            } ?: return
            val cur = disp.mode ?: return
            var best = cur
            for (m in disp.supportedModes) {
                if (m.physicalWidth == cur.physicalWidth && m.physicalHeight == cur.physicalHeight && m.refreshRate > best.refreshRate) {
                    best = m
                }
            }
            lastDisplayModeId = best.modeId
            if (lp.preferredDisplayModeId != best.modeId) {
                lp.preferredDisplayModeId = best.modeId
                window.attributes = lp
            }
        }
    }

    private fun applyActivityTransitions(ignoreSystemSpeed: Boolean) {
        if (Build.VERSION.SDK_INT < 34 || lastIgnoreSysAnim == ignoreSystemSpeed) return
        lastIgnoreSysAnim = ignoreSystemSpeed
        runCatching {
            if (ignoreSystemSpeed) {
                overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
                overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
            } else {
                overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, android.R.anim.fade_in, android.R.anim.fade_out)
                overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, android.R.anim.fade_in, android.R.anim.fade_out)
            }
        }
    }

    private var previewLock by mutableStateOf(false)
    private var editingLockScreen by mutableStateOf(false)
    private var unlockingKeyguard by mutableStateOf(false)
    private var keyguardFallback = false
    private val autoAuthHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private var autoAuthAttemptedThisWake = false
    private val autoAuthRunnable = Runnable {
        if (!isPaused && hasWindowFocus() && !isFinishing && !isDestroyed && showLockScreen && !previewLock &&
            !editingLockScreen && !unlockingKeyguard && !keyguardFallback && !autoAuthAttemptedThisWake &&
            vm.settings.value.lockScreen.autoAuthOnWake && lockDeviceSecure &&
            keyguard.isKeyguardLocked && displayPower.isInteractive
        ) {
            autoAuthAttemptedThisWake = true
            unlockFromLauncher()
        }
    }

    private fun scheduleAutoAuth(delayMs: Long = 160L) {
        autoAuthHandler.removeCallbacks(autoAuthRunnable)
        if (!showLockScreen || previewLock || editingLockScreen || unlockingKeyguard || keyguardFallback ||
            autoAuthAttemptedThisWake || !vm.settings.value.lockScreen.autoAuthOnWake || !lockDeviceSecure ||
            !keyguard.isKeyguardLocked || !displayPower.isInteractive
        ) return
        autoAuthHandler.postDelayed(autoAuthRunnable, delayMs)
    }

    private fun usesLauncherLockScreen(options: LockScreenOptions = vm.settings.value.lockScreen): Boolean =
        !keyguardFallback && GestureAccessibilityService.instance == null &&
            LockScreenActivity.canShow(this, options)

    private fun prepareLockScreen() {
        if (!usesLauncherLockScreen()) return
        lockDeviceSecure = readLockDeviceSecure(this)
        previewLock = false
        setShowWhenLocked(true)
        showLockScreen = true
    }

    override fun previewLockScreen() {
        previewLock = true
        showLockScreen = true
    }

    private fun markUnlockPending() {
        unlockQueuedThisWake = true
        pendingUnlockAnim = true
        pendingUnlockAtMs = android.os.SystemClock.uptimeMillis()
    }

    private fun queueUnlockWave() {
        if (showSettings || previewLock) return
        if (!unlockQueuedThisWake) markUnlockPending()
        tryFireUnlockAnim()
    }

    private fun closeLockScreen() {
        autoAuthHandler.removeCallbacks(autoAuthRunnable)
        autoAuthAttemptedThisWake = false
        editingLockScreen = false
        unlockingKeyguard = false
        keyguardFallback = false
        if (!showLockScreen) return
        val wasPreview = previewLock
        setShowWhenLocked(usesLauncherLockScreen())
        previewLock = false
        showLockScreen = false
        com.example.expressivelauncher.ui.components.LockWallpaper.releaseMemory()
        com.example.expressivelauncher.ui.components.LockVideoWallpaper.releaseMemory()
        com.example.expressivelauncher.ui.home.releaseLockScreenCaches()
        if (!wasPreview) queueUnlockWave()
    }

    private fun openWidgetAfterUnlock(info: android.appwidget.AppWidgetProviderInfo) {
        val pkg = info.provider.packageName
        val profile = info.profile
        val appCtx = applicationContext
        unlockFromLauncher {
            val launched = runCatching {
                val la = appCtx.getSystemService(android.content.pm.LauncherApps::class.java)
                val target = la?.getActivityList(pkg, profile)?.firstOrNull()
                if (target != null) {
                    la.startMainActivity(target.componentName, profile, null, null)
                    true
                } else false
            }.getOrDefault(false)
            if (!launched) {
                runCatching {
                    appCtx.packageManager.getLaunchIntentForPackage(pkg)
                        ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        ?.let(appCtx::startActivity)
                }
            }
        }
    }

    private fun unlockFromLauncher(afterUnlock: (() -> Unit)? = null) {
        autoAuthHandler.removeCallbacks(autoAuthRunnable)
        autoAuthAttemptedThisWake = true
        if (previewLock || !keyguard.isKeyguardLocked) {
            afterUnlock?.invoke()
            closeLockScreen()
            return
        }
        if (unlockingKeyguard || keyguardFallback) return
        unlockingKeyguard = true
        keyguard.requestDismissKeyguard(this, object : android.app.KeyguardManager.KeyguardDismissCallback() {
            override fun onDismissSucceeded() = runOnUiThread {
                afterUnlock?.invoke()
                closeLockScreen()
            }

            override fun onDismissCancelled() = runOnUiThread {
                unlockingKeyguard = false
            }

            override fun onDismissError() = runOnUiThread {
                unlockingKeyguard = false
                if (keyguard.isKeyguardLocked) {
                    keyguardFallback = true
                    setShowWhenLocked(false)
                } else {
                    closeLockScreen()
                }
            }
        })
    }

    override fun onPause() {
        autoAuthHandler.removeCallbacks(autoAuthRunnable)
        isPaused = true
        pauseCount++
        // Focus may briefly leave during system authentication. The pending
        // signal expires in tryFireUnlockAnim and is cleared on screen off.
        com.example.expressivelauncher.ui.motion.AdaptiveMotion.detach()
        super.onPause()
    }

    override fun onStop() {
        if (displayPower.isInteractive && !showLockScreen) homeWasVisible = false
        // Синхронно скрываем карточку запуска до кадра обзора — без гонки с onResume
        hiddenHook?.invoke()
        hiddenSignal++
        unregisterReceiver(powerReceiver)
        if (Build.VERSION.SDK_INT >= 31) windowManager.removeCrossWindowBlurEnabledListener(blurListener)
        vm.widgets.stopListening()
        vm.flushLayout()
        com.example.expressivelauncher.ui.components.IconBitmaps.trimToSize(4 * 1024 * 1024)
        vm.repo.trimMemory(3 * 1024 * 1024)
        if (com.example.expressivelauncher.ui.components.CustomWallpaper.active &&
            vm.settings.value.glassIconStyle != com.example.expressivelauncher.data.GlassIconStyle.CLEAR
        ) {
            com.example.expressivelauncher.ui.components.WallpaperBlur.releaseForBackground()
        }
        if (!showLockScreen && !LockScreenActivity.isVisible) {
            com.example.expressivelauncher.ui.components.LockWallpaper.releaseMemory()
            com.example.expressivelauncher.ui.components.LockVideoWallpaper.releaseMemory()
            com.example.expressivelauncher.ui.home.releaseLockScreenCaches()
        }
        super.onStop()
    }

    override fun onDestroy() {
        autoAuthHandler.removeCallbacks(autoAuthRunnable)
        sleepingLock.cancel()
        unregisterReceiver(lockReceiver)
        // Кэшированные view виджетов держат контекст этой активности
        vm.widgets.releaseViews(this)
        colorsListener?.let { runCatching { WallpaperManager.getInstance(this).removeOnColorsChangedListener(it) } }
        super.onDestroy()
    }

    // ---------- Обои и системные панели ----------

    private fun checkSystemWallpaper() {
        // A colour callback may be missed while we are away or when two images share a palette.
        wallpaperCheck?.cancel()
        if (com.example.expressivelauncher.ui.components.CustomWallpaper.active) return
        wallpaperCheck = lifecycleScope.launch {
            val id = withContext(Dispatchers.IO) {
                runCatching { WallpaperManager.getInstance(applicationContext).getWallpaperId(WallpaperManager.FLAG_SYSTEM) }
                    .getOrNull()
            }
            if (com.example.expressivelauncher.ui.components.CustomWallpaper.active) return@launch
            val previous = lastSystemWallpaperId
            if (id != null) lastSystemWallpaperId = id
            val changed = previous != null && id != null && id != previous
            if (changed || com.example.expressivelauncher.ui.components.WallpaperBlur.systemReadDue()) {
                WallpaperGlass.invalidate()
            }
        }
    }

    private fun watchWallpaperColors() {
        if (Build.VERSION.SDK_INT < 31) return
        val wm = WallpaperManager.getInstance(this)
        fun read(colors: WallpaperColors?) {
            wallpaperLight = colors != null && colors.colorHints and WallpaperColors.HINT_SUPPORTS_DARK_TEXT != 0
            // Обои могли сменить: матовое стекло должно подхватить новые, а не показывать старые
            WallpaperGlass.invalidate()
            WallpaperGlass.baseColor.value = colors?.primaryColor?.toArgb()?.let { androidx.compose.ui.graphics.Color(it) }
            applySystemBars()
        }
        lifecycleScope.launch {
            val colors = withContext(Dispatchers.IO) { runCatching { wm.getWallpaperColors(WallpaperManager.FLAG_SYSTEM) }.getOrNull() }
            read(colors)
        }
        val listener = WallpaperManager.OnColorsChangedListener { colors, which ->
            if (which and WallpaperManager.FLAG_SYSTEM != 0) runOnUiThread {
                read(colors)
                syncSystemColors(forceThemeTick = true)
            }
        }
        colorsListener = listener
        runCatching { wm.addOnColorsChangedListener(listener, Handler(Looper.getMainLooper())) }
    }

    /** На поверхности приложения цвет значков следует теме, на обоях — яркости самих обоев. */
    private fun applySystemBars() {
        if (showLockScreen) return // Экран блокировки сам учитывает свои обои и открытый редактор.
        val lightBars = when {
            showSettings -> !darkTheme
            overSurface -> !darkTheme
            else -> customWallpaperLight ?: wallpaperLight
        }
        val decor = window.decorView
        WindowCompat.getInsetsController(window, decor).apply {
            isAppearanceLightStatusBars = lightBars
            isAppearanceLightNavigationBars = lightBars
        }
    }

    private fun closeSettings() {
        showSettings = false
        initialSettingsPage = com.example.expressivelauncher.ui.settings.SettingsPage.HOME
        applySystemBars()
    }

    override fun setOverSurface(over: Boolean) {
        overSurface = over
        applySystemBars()
    }

    @Volatile private var wallpaperSteps = -1

    override fun setWallpaperScroll(position: Float, pages: Int) {
        val token = window.decorView.windowToken ?: return
        runCatching {
            val wm = WallpaperManager.getInstance(this)
            val steps = (pages - 1).coerceAtLeast(1)
            if (steps != wallpaperSteps) {
                wallpaperSteps = steps
                wm.setWallpaperOffsetSteps(1f / steps, 0f)
            }
            wm.setWallpaperOffsets(token, (position / steps).coerceIn(0f, 1f), 0.5f)
        }
    }

    override fun pickIconTheme() {
        runCatching { iconThemeLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream", "*/*")) }
    }

    override fun pickAppIcon(app: AppInfo) {
        pendingIconApp = app
        runCatching { appIconLauncher.launch(arrayOf("image/*")) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == LauncherApps.ACTION_CONFIRM_PIN_APPWIDGET) {
            setIntent(intent)
            receivePinnedWidget(intent)
            return
        }
        if (intent.action == Intent.ACTION_ASSIST) {
            closeSettings()
            assistSignal++
            return
        }
        if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)) {
            closeSettings()
            // Вернулись из приложения: стол остаётся на той странице, где значок, иначе анимация закрытия улетит мимо
            val fromForeground = !isPaused
            homeFromForeground = fromForeground
            homePressHook?.invoke(fromForeground)
            homePressSignal++
        }
    }

    // ---------- Виджеты ----------

    private fun receivePinnedWidget(intent: Intent) {
        if (intent.action != LauncherApps.ACTION_CONFIRM_PIN_APPWIDGET) return
        pinWidget = runCatching {
            val request = getSystemService(LauncherApps::class.java).getPinItemRequest(intent)
                ?: return@runCatching null
            if (request.requestType != LauncherApps.PinItemRequest.REQUEST_TYPE_APPWIDGET || !request.isValid)
                return@runCatching null
            request.getAppWidgetProviderInfo(this)?.let { request to it }
        }.getOrNull()
    }

    private fun acceptPinnedWidget(request: LauncherApps.PinItemRequest, info: AppWidgetProviderInfo) {
        if (!runCatching { request.isValid }.getOrDefault(false)) {
            com.example.expressivelauncher.ui.components.LauncherToast.show(uiString(R.string.backup_failed))
            return
        }
        val (width, height) = com.example.expressivelauncher.ui.home.widgetDefaultSpan(info, resources.displayMetrics.density)
        bindWidget(info, width, height, page = 0, pinRequest = request)
    }

    private fun finishBinding(p: LauncherViewModel.PendingWidgetState) {
        val request = p.pinRequest
        if (request == null) {
            configureOrFinish(p)
            return
        }
        val accepted = runCatching {
            vm.widgets.info(p.id) != null && request.isValid && request.accept(Bundle().apply {
                putInt(AppWidgetManager.EXTRA_APPWIDGET_ID, p.id)
            })
        }.getOrDefault(false)
        if (!accepted) {
            cancelWidget(p)
            com.example.expressivelauncher.ui.components.LauncherToast.show(uiString(R.string.backup_failed))
            return
        }
        vm.pendingWidget = null
        vm.addPinnedWidget(p.id, p.info, p.spanX, p.spanY)
        vm.flushLayout()
        closeSettings()
        homeFromForeground = false
        homePressSignal++
    }

    private fun widgetConfigureOptions(): Bundle? = if (Build.VERSION.SDK_INT >= 34) {
        android.app.ActivityOptions.makeBasic()
            .setPendingIntentBackgroundActivityStartMode(android.app.ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
            .toBundle()
    } else null

    override fun addWidget(info: AppWidgetProviderInfo, spanX: Int, spanY: Int, page: Int, floating: Boolean) {
        bindWidget(info, spanX, spanY, page, floating = floating)
    }

    private fun bindWidget(
        info: AppWidgetProviderInfo,
        spanX: Int,
        spanY: Int,
        page: Int,
        pinRequest: LauncherApps.PinItemRequest? = null,
        floating: Boolean = false,
    ) {
        if (vm.pendingWidget != null) return
        val id = runCatching { vm.widgets.allocateId() }.getOrElse {
            com.example.expressivelauncher.ui.components.LauncherToast.show(uiString(R.string.backup_failed))
            return
        }
        val p = LauncherViewModel.PendingWidgetState(id, info, spanX, spanY, page, pinRequest, floating)
        vm.pendingWidget = p
        val approxW = (spanX * 72).coerceAtLeast(72)
        val approxH = (spanY * 72).coerceAtLeast(72)
        val opts = Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, approxW)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, approxW)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, approxH)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, approxH)
        }
        val bound = runCatching {
            vm.widgets.manager.bindAppWidgetIdIfAllowed(id, info.profile, info.provider, opts)
        }.getOrDefault(false)
        if (bound) {
            finishBinding(p)
        } else {
            val intent = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, info.profile)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_OPTIONS, opts)
            runCatching { bindLauncher.launch(intent) }.onFailure { cancelWidget(p) }
        }
    }

    override fun reconfigureWidget(widgetId: Int) {
        runCatching {
            vm.widgets.host.startAppWidgetConfigureActivityForResult(this, widgetId, 0, REQ_RECONFIGURE, widgetConfigureOptions())
        }
    }

    private fun configureOrFinish(p: LauncherViewModel.PendingWidgetState) {
        if (p.info.configure == null) {
            finishWidget(p)
            return
        }
        runCatching {
            vm.widgets.host.startAppWidgetConfigureActivityForResult(this, p.id, 0, REQ_CONFIGURE, widgetConfigureOptions())
        }.onFailure { finishWidget(p) }
    }

    @Deprecated("Конфигурация виджета возвращает результат только через onActivityResult")
    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_RECONFIGURE) return
        if (requestCode != REQ_CONFIGURE) return
        val p = vm.pendingWidget ?: return
        val optional = Build.VERSION.SDK_INT >= 31 &&
            (p.info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL) != 0
        if (resultCode == Activity.RESULT_OK || (resultCode == Activity.RESULT_CANCELED && optional && data != null)) {
            finishWidget(p)
        } else {
            cancelWidget(p)
        }
    }

    private fun finishWidget(p: LauncherViewModel.PendingWidgetState) {
        if (p.floating) TabletPrefs.addFloating(p.id, vm.providerKey(p.info))
        else vm.addWidget(p.id, p.info, p.spanX, p.spanY, p.page)
        vm.pendingWidget = null
    }

    private fun cancelWidget(p: LauncherViewModel.PendingWidgetState) {
        vm.widgets.delete(p.id)
        vm.pendingWidget = null
    }

    // ---------- HomeActions ----------

    override fun openSettings() {
        initialSettingsPage = com.example.expressivelauncher.ui.settings.SettingsPage.HOME
        showSettings = true
        applySystemBars()
    }

    override fun openSettingsPage(page: com.example.expressivelauncher.ui.settings.SettingsPage) {
        initialSettingsPage = page
        showSettings = true
        applySystemBars()
    }

    override fun pickWallpaper() {
        runCatching {
            startActivity(Intent.createChooser(Intent(Intent.ACTION_SET_WALLPAPER), uiString(R.string.home_wallpaper)))
        }
    }

    override fun expandNotifications() {
        if (GestureAccessibilityService.openNotifications()) return
        val ok = runCatching {
            val bar = getSystemService("statusbar")
            Class.forName("android.app.StatusBarManager").getMethod("expandNotificationsPanel").invoke(bar)
        }.isSuccess
        if (!ok) toast(R.string.need_a11y)
    }

    override fun openRecents() {
        if (!GestureAccessibilityService.openRecents()) toast(R.string.need_a11y)
    }

    override fun lockScreen() {
        if (!GestureAccessibilityService.lockScreen()) {
            toast(R.string.need_a11y)
            openAccessibilitySettings()
        }
    }

    override fun openClock() {
        // На HyperOS ACTION_SHOW_ALARMS открывает HandleSetAlarmActivity, которой нужно разрешение
        // SET_ALARM (объявлено в манифесте). Раньше это падало с SecurityException прямо из обработчика
        // нажатия. Теперь любой сбой перехватывается, а если список будильников недоступен — пробуем
        // само приложение часов, чтобы нажатие никогда не роняло лаунчер
        val clockApps = listOf(
            "com.android.deskclock",       // AOSP, Xiaomi/HyperOS
            "com.google.android.deskclock", // Pixel и другие с Google Clock
            "com.miui.deskclock",
            "com.sec.android.app.clockpackage", // Samsung
        )
        val candidates = listOf(Intent(AlarmClock.ACTION_SHOW_ALARMS)) +
            clockApps.mapNotNull { pkg -> runCatching { packageManager.getLaunchIntentForPackage(pkg) }.getOrNull() }
        for (intent in candidates) {
            if (runCatching { startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) return
        }
    }

    override fun openUrl(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: ActivityNotFoundException) { toast(R.string.no_browser) }
    }

    override fun setBlur(radiusDp: Int) {
        homeBlurDp = radiusDp
        applyBlur()
    }

    private var lastAppliedWindowBlurPx = -1

    private fun applyBlur() {
        val powerLite = isPowerSaveActive() && vm.settings.value.powerSaveSimplifyGraphics
        val wanted = if (powerLite) 0 else maxOf(homeBlurDp, overlayBlurDp)
        behindBlurred = wanted > 0
        drawerBlurred = !powerLite && homeBlurDp > 0
        // Со своими обоями за окном ничего не видно: размывать системой то, что закрыто картинкой лаунчера,
        // — лишняя работа видеокарты на каждом кадре (свои обои размываются готовой копией, см. LauncherWallpaper)
        val radiusDp = if (com.example.expressivelauncher.ui.components.CustomWallpaper.active) 0 else wanted
        if (Build.VERSION.SDK_INT >= 31) {
            val radiusPx = (radiusDp * resources.displayMetrics.density).toInt().coerceAtLeast(0)
            if (radiusPx == lastAppliedWindowBlurPx) return
            lastAppliedWindowBlurPx = radiusPx
            // setBackgroundBlurRadius здесь не подходит: система применяет его только к полупрозрачным окнам,
            // а лаунчер таким быть не должен. Размытие «за окном» работает и так, а плавно включает его сама система
            runCatching {
                val params = window.attributes
                params.blurBehindRadius = radiusPx
                // Полностью прозрачный слой затемнения система не рисует, а вместе с ним пропадает и размытие
                params.dimAmount = 0.04f
                val flags = WindowManager.LayoutParams.FLAG_BLUR_BEHIND or WindowManager.LayoutParams.FLAG_DIM_BEHIND
                params.flags = if (radiusPx > 0) params.flags or flags else params.flags and flags.inv()
                window.attributes = params
            }
        }
    }

    override fun requestBadgeAccess() {
        if (com.example.expressivelauncher.data.Permissions.hasNotificationAccess(this)) return
        // Android 11+ открывает сразу страницу нужной службы; некоторые оболочки её не знают — тогда общий список
        val me = android.content.ComponentName(this, com.example.expressivelauncher.data.BadgeListenerService::class.java)
        val detail = if (Build.VERSION.SDK_INT >= 30) {
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, me.flattenToString())
        } else null
        val ok = detail != null && runCatching { startActivity(detail) }.isSuccess
        if (!ok) runCatching { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
    }

    override fun openDefaultLauncherSettings() {
        // Android 10+: системный диалог выбора роли. Обязательно через ActivityResultLauncher, иначе
        // PermissionController не знает, кто просит роль, и не показывает диалог вообще.
        if (Build.VERSION.SDK_INT >= 29) {
            val roles = runCatching { getSystemService(RoleManager::class.java) }.getOrNull()
            val requestable = roles != null && runCatching {
                roles.isRoleAvailable(RoleManager.ROLE_HOME) && !roles.isRoleHeld(RoleManager.ROLE_HOME)
            }.getOrDefault(false)
            if (requestable) {
                val ok = runCatching {
                    roleRequest.launch(roles!!.createRequestRoleIntent(RoleManager.ROLE_HOME))
                }.isSuccess
                if (ok) return
                defaultHomeSignal++ // диалог не открылся — пробуем системные настройки
            }
        }
        // Экраны выбора домашнего приложения у разных оболочек разные: без запасного пути кнопка могла
        // не делать ничего вовсе (runCatching молча глотал ActivityNotFoundException).
        val fallbacks = listOfNotNull(
            Intent(Settings.ACTION_HOME_SETTINGS),
            if (Build.VERSION.SDK_INT >= 31) Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS) else null,
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)),
        )
        for (intent in fallbacks) {
            if (runCatching { startActivity(intent) }.isSuccess) return
        }
        toast(R.string.default_unavailable)
    }

    override fun openAccessibilitySettings() {
        runCatching { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
    }

    override fun exportLayout() { exportLauncher.launch("expressive-launcher-layout.json") }
    override fun importLayout() { importLauncher.launch(arrayOf("application/json", "*/*")) }
    override fun pickFont() { fontLauncher.launch(arrayOf("font/*", "application/x-font-ttf", "application/octet-stream", "*/*")) }

    private fun toast(res: Int) = runOnUiThread { com.example.expressivelauncher.ui.components.LauncherToast.show(uiString(res)) }
}

/** Изолирует чтение drawerBlurred, чтобы открытие/закрытие шторки не перекомпоновывало MainActivity и HomeScreen. */
@androidx.compose.runtime.Composable
private fun LiveWallpaper(blurred: () -> Boolean) {
    com.example.expressivelauncher.ui.components.LauncherWallpaper(
        blurred = blurred(),
        modifier = Modifier.fillMaxSize(),
    )
}

/** Изолирует чтение homeAlpha под настройками, чтобы плавный fade не перекомпоновывал корневой setContent. */
@androidx.compose.runtime.Composable
private fun HomeDimUnderGlass(homeAlphaState: androidx.compose.runtime.State<Float>) {
    Box(
        Modifier.fillMaxSize().drawBehind {
            val dim = 1f - homeAlphaState.value
            if (dim > 0.001f) drawRect(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.32f * dim))
        },
    )
}
