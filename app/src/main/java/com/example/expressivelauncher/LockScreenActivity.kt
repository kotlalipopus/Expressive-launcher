package com.example.expressivelauncher

import com.example.expressivelauncher.data.LauncherUiPacks

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.hardware.display.DisplayManager
import android.view.Display
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import com.example.expressivelauncher.data.LockScreenOptions
import com.example.expressivelauncher.data.LockUnlockStyle
import com.example.expressivelauncher.data.Permissions
import com.example.expressivelauncher.data.readLockDeviceSecure
import com.example.expressivelauncher.ui.Fx
import com.example.expressivelauncher.ui.LocalFx
import com.example.expressivelauncher.ui.LocalHaptics
import com.example.expressivelauncher.ui.LocalHostView
import com.example.expressivelauncher.ui.LocalSettings
import com.example.expressivelauncher.ui.components.Haptics
import com.example.expressivelauncher.ui.components.LauncherToastHost
import com.example.expressivelauncher.ui.home.LauncherLockScreen
import com.example.expressivelauncher.ui.theme.LauncherTheme
import com.example.expressivelauncher.ui.theme.LauncherThemes
import com.example.expressivelauncher.ui.theme.LocalThemeSpec

/** Separate task so dismissing the lock screen reveals the app that was open. */
internal class LockScreenActivity : ComponentActivity() {
    private val store get() = (application as LauncherApp).settings
    private val keyguard by lazy { getSystemService(KeyguardManager::class.java) }
    private val haptics by lazy { Haptics(this) { store.state.value } }
    private var authenticating by mutableStateOf(false)
    private var lockDeviceSecure by mutableStateOf(true)
    private var editingMode by mutableStateOf(false)
    private var observingUnlock = false
    private var powerSave by mutableStateOf(false)
    private val autoAuthHandler = Handler(Looper.getMainLooper())
    private var autoAuthAttemptedThisWake = false
    private val autoAuthRunnable = Runnable {
        if (isVisible && hasWindowFocus() && !isFinishing && !isDestroyed && !editingMode && !authenticating &&
            !autoAuthAttemptedThisWake && store.state.value.lockScreen.autoAuthOnWake &&
            lockDeviceSecure && keyguard.isKeyguardLocked &&
            getSystemService(PowerManager::class.java).isInteractive
        ) {
            autoAuthAttemptedThisWake = true
            authenticate()
        }
    }
    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    autoAuthHandler.removeCallbacks(autoAuthRunnable)
                    autoAuthAttemptedThisWake = false
                }
                Intent.ACTION_SCREEN_ON -> {
                    autoAuthAttemptedThisWake = false
                    scheduleAutoAuth()
                }
            }
        }
    }
    private val powerReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            powerSave = getSystemService(PowerManager::class.java).isPowerSaveMode
        }
    }
    private val unlocked = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            // Если пользователь в редакторе экрана блокировки открыл галерею (и ради неё разблокировал телефон),
            // НЕ закрываем экран блокировки, чтобы выбор фото успешно применился.
            if (!editingMode) finishAfterUnlock()
        }
    }

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(LauncherUiPacks.configuredContext(base))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (android.os.Build.VERSION.SDK_INT >= 34) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
        val preparing = intent.getBooleanExtra(EXTRA_PREPARE, false)
        if (!canShow(this, store.state.value.lockScreen) || !keyguard.isKeyguardLocked ||
            (preparing && !displayHasSettled(this) && !getSystemService(PowerManager::class.java).isInteractive)
        ) {
            finishAndRemoveTask()
            return
        }
        homeWaveAt = 0L
        lockDeviceSecure = readLockDeviceSecure(this)
        setShowWhenLocked(true)
        isVisible = true
        com.example.expressivelauncher.data.BadgeListenerService.ensureBound(this)
        val bars = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        ContextCompat.registerReceiver(
            this, unlocked, IntentFilter(Intent.ACTION_USER_PRESENT), ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        powerSave = getSystemService(PowerManager::class.java).isPowerSaveMode
        ContextCompat.registerReceiver(
            this, powerReceiver, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        ContextCompat.registerReceiver(
            this,
            screenReceiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_SCREEN_OFF)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        observingUnlock = true
        setContent {
            val raw by store.state.collectAsState()
            val spec = LauncherThemes.of(raw.style)
            val powerSaveActive = when (raw.powerSaveTrigger) {
                com.example.expressivelauncher.data.PowerSaveTrigger.ALWAYS -> true
                com.example.expressivelauncher.data.PowerSaveTrigger.SYSTEM -> powerSave
                com.example.expressivelauncher.data.PowerSaveTrigger.OFF -> false
            }
            val effectiveRaw = if (powerSaveActive && raw.powerSaveAmoled) raw.copy(amoled = true) else raw
            val settings = spec.effective(effectiveRaw, android.animation.ValueAnimator.areAnimatorsEnabled())
            val lite = spec.lite || (powerSaveActive && raw.powerSaveSimplifyGraphics)
            val animLevel = when {
                powerSaveActive -> raw.powerSaveMotion
                spec.lite -> com.example.expressivelauncher.data.PowerSaveMotion.LIGHT
                else -> com.example.expressivelauncher.data.PowerSaveMotion.FULL
            }
            val fx = Fx(
                lite = lite,
                blur = settings.blurBackground && !lite,
                powerSave = powerSaveActive,
                systemPowerSave = powerSave,
                animLevel = animLevel,
                pauseBackground = powerSaveActive && raw.powerSavePauseBackground,
            )
            LaunchedEffect(raw.lockScreen.enabled, raw.lockScreen.unlockStyle) {
                if (!canShow(this@LockScreenActivity, raw.lockScreen)) finishAndRemoveTask()
            }
            LauncherTheme(settings, fx, spec) {
                CompositionLocalProvider(
                    LocalSettings provides settings,
                    LocalThemeSpec provides spec,
                    LocalFx provides fx,
                    LocalHostView provides window.decorView,
                    LocalHaptics provides haptics,
                ) {
                    LauncherLockScreen(
                        settings.lockScreen,
                        Modifier.fillMaxSize(),
                        deviceSecure = lockDeviceSecure,
                        onUnlock = { authenticate() },
                        onOpenWidget = ::openWidgetAfterUnlock,
                        authenticating = authenticating,
                        onUpdateOptions = { transform ->
                            store.update { it.copy(lockScreen = transform(it.lockScreen)) }
                        },
                        onEditingChange = {
                            editingMode = it
                            if (it) autoAuthHandler.removeCallbacks(autoAuthRunnable)
                        },
                    )
                    LauncherToastHost()
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        lockDeviceSecure = readLockDeviceSecure(this)
        setShowWhenLocked(true)
        com.example.expressivelauncher.data.BadgeListenerService.ensureBound(this)
    }

    override fun onStart() {
        super.onStart()
        (application as LauncherApp).widgets.startListening()
    }

    override fun onStop() {
        (application as LauncherApp).widgets.stopListening()
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        lockDeviceSecure = readLockDeviceSecure(this)
        isVisible = true
        com.example.expressivelauncher.data.BadgeListenerService.ensureBound(this)
        val interactive = getSystemService(PowerManager::class.java).isInteractive
        if (!editingMode && interactive && !keyguard.isKeyguardLocked) {
            finishAfterUnlock()
        } else if (interactive && keyguard.isKeyguardLocked) {
            scheduleAutoAuth()
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) scheduleAutoAuth(60L)
    }

    override fun onPause() {
        autoAuthHandler.removeCallbacks(autoAuthRunnable)
        isVisible = false
        super.onPause()
    }

    override fun onDestroy() {
        autoAuthHandler.removeCallbacks(autoAuthRunnable)
        isVisible = false
        if (observingUnlock) {
            unregisterReceiver(unlocked)
            unregisterReceiver(powerReceiver)
            unregisterReceiver(screenReceiver)
        }
        (application as LauncherApp).widgets.releaseViews(this)
        com.example.expressivelauncher.ui.components.LockWallpaper.releaseMemory()
        com.example.expressivelauncher.ui.components.LockVideoWallpaper.releaseMemory()
        com.example.expressivelauncher.ui.home.releaseLockScreenCaches()
        super.onDestroy()
    }

    private fun scheduleAutoAuth(delayMs: Long = 160L) {
        autoAuthHandler.removeCallbacks(autoAuthRunnable)
        if (!store.state.value.lockScreen.autoAuthOnWake || editingMode || authenticating ||
            autoAuthAttemptedThisWake || !lockDeviceSecure || !keyguard.isKeyguardLocked ||
            !getSystemService(PowerManager::class.java).isInteractive
        ) return
        autoAuthHandler.postDelayed(autoAuthRunnable, delayMs)
    }

    private fun finishAfterUnlock() {
        // Only a presentation hint. Never use this to authorize access or dismiss keyguard.
        if (!isFinishing && !editingMode) homeWaveAt = android.os.SystemClock.uptimeMillis()
        finishAndRemoveTask()
    }

    private fun openWidgetAfterUnlock(info: android.appwidget.AppWidgetProviderInfo) {
        val pkg = info.provider.packageName
        val profile = info.profile
        val appCtx = applicationContext
        authenticate {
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

    private fun authenticate(afterUnlock: (() -> Unit)? = null) {
        autoAuthHandler.removeCallbacks(autoAuthRunnable)
        autoAuthAttemptedThisWake = true
        if (authenticating) return
        if (!keyguard.isKeyguardLocked) {
            if (afterUnlock != null) {
                afterUnlock()
                finishAndRemoveTask()
            } else {
                finishAfterUnlock()
            }
            return
        }
        authenticating = true
        keyguard.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
            override fun onDismissSucceeded() {
                if (afterUnlock != null) {
                    afterUnlock()
                    finishAndRemoveTask()
                } else {
                    finishAfterUnlock()
                }
            }
            override fun onDismissCancelled() { authenticating = false }
            override fun onDismissError() {
                setShowWhenLocked(false)
                finishAndRemoveTask()
            }
        })
    }

    companion object {
        // The lock and home activities share the main thread, but not a task.
        // Keep this short-lived so returning from another app never replays an old wave.
        private var homeWaveAt = 0L

        internal fun takeHomeWave(): Boolean {
            val at = homeWaveAt
            homeWaveAt = 0L
            return at > 0L && android.os.SystemClock.uptimeMillis() - at in 0L..1500L
        }

        const val EXTRA_PREPARE = "prepare_after_sleep"

        fun displayHasSettled(context: Context): Boolean {
            if (context.getSystemService(PowerManager::class.java).isInteractive) return false
            val state = context.getSystemService(DisplayManager::class.java)
                .getDisplay(Display.DEFAULT_DISPLAY)?.state
            return state == Display.STATE_OFF ||
                state == Display.STATE_DOZE ||
                state == Display.STATE_DOZE_SUSPEND ||
                state == Display.STATE_ON_SUSPEND
        }

        @Volatile
        var isVisible: Boolean = false

        fun canShow(context: Context, options: LockScreenOptions): Boolean =
            options.enabled && options.unlockStyle != LockUnlockStyle.SYSTEM && Permissions.isDefaultHome(context)
    }
}


// The off broadcast may precede the end of the screen-off animation.
internal class LockDisplayPreparation(
    private val context: Context,
    private val onReady: () -> Unit,
) : DisplayManager.DisplayListener {
    private val handler = Handler(Looper.getMainLooper())
    private val displays by lazy { context.getSystemService(DisplayManager::class.java) }
    private var listening = false
    private val expire = Runnable { cancel() }
    private val begin = Runnable {
        if (Build.VERSION.SDK_INT >= 36) {
            displays.registerDisplayListener(context.mainExecutor, DisplayManager.EVENT_TYPE_DISPLAY_STATE, this)
        } else {
            displays.registerDisplayListener(this, handler)
        }
        listening = true
        handler.postDelayed(expire, 2_000L)
        prepareIfSettled()
    }

    fun schedule() {
        cancel()
        handler.postDelayed(begin, 480L)
    }

    fun cancel() {
        handler.removeCallbacks(begin)
        handler.removeCallbacks(expire)
        if (listening) {
            displays.unregisterDisplayListener(this)
            listening = false
        }
    }

    override fun onDisplayAdded(displayId: Int) = Unit
    override fun onDisplayRemoved(displayId: Int) = Unit

    override fun onDisplayChanged(displayId: Int) {
        if (displayId == Display.DEFAULT_DISPLAY) prepareIfSettled()
    }

    private fun prepareIfSettled() {
        if (!listening || !LockScreenActivity.displayHasSettled(context)) return
        cancel()
        onReady()
    }
}
