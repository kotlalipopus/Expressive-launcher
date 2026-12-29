package com.example.expressivelauncher

import android.app.Application
import android.content.ComponentCallbacks2
import com.example.expressivelauncher.data.AppRepository
import com.example.expressivelauncher.data.GlassIconStyle
import com.example.expressivelauncher.data.IconThemeManager
import com.example.expressivelauncher.data.LayoutStore
import com.example.expressivelauncher.data.SettingsStore
import com.example.expressivelauncher.data.WidgetHolder
import com.example.expressivelauncher.ui.components.CustomWallpaper
import com.example.expressivelauncher.ui.components.IconBitmaps
import com.example.expressivelauncher.ui.components.LockVideoWallpaper
import com.example.expressivelauncher.ui.components.LockWallpaper
import com.example.expressivelauncher.ui.components.WallpaperBlur
import com.example.expressivelauncher.ui.home.ShapeMorphs
import com.example.expressivelauncher.ui.home.releaseLockScreenCaches
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class LauncherApp : Application() {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val settings by lazy { SettingsStore(this) }
    val layout by lazy { LayoutStore(this, appScope) }
    @Volatile private var repoInitialized = false
    val repo by lazy {
        repoInitialized = true
        AppRepository(this, appScope, IconThemeManager(this), settings.state.value.renderedIconTheme)
    }
    val widgets by lazy { WidgetHolder(this) }

    override fun onCreate() {
        super.onCreate()
        com.example.expressivelauncher.data.CrashLog.install(this)
        com.example.expressivelauncher.data.AppStyles.load(this)
        com.example.expressivelauncher.data.BadgeListenerService.ensureBound(this)
    }

    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        when {
            level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND -> {
                IconBitmaps.clear()
                if (repoInitialized) repo.trimMemory(0, dropMetadata = true)
                WallpaperBlur.releaseForBackground()
                ShapeMorphs.clear()
                if (!LockScreenActivity.isVisible) {
                    LockWallpaper.releaseMemory()
                    LockVideoWallpaper.releaseMemory()
                    releaseLockScreenCaches()
                }
            }
            level == ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN -> {
                IconBitmaps.trimToSize(3 * 1024 * 1024)
                if (repoInitialized) repo.trimMemory(2 * 1024 * 1024)
                if (CustomWallpaper.active && settings.state.value.glassIconStyle != GlassIconStyle.CLEAR) {
                    WallpaperBlur.releaseForBackground()
                }
                if (!LockScreenActivity.isVisible) {
                    LockWallpaper.releaseMemory()
                    LockVideoWallpaper.releaseMemory()
                    releaseLockScreenCaches()
                }
            }
            level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW -> {
                IconBitmaps.trimToSize(2 * 1024 * 1024)
                if (repoInitialized) repo.trimMemory(1 * 1024 * 1024)
                ShapeMorphs.clear()
            }
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        IconBitmaps.clear()
        if (repoInitialized) repo.trimMemory(0, dropMetadata = true)
        WallpaperBlur.releaseForBackground()
        ShapeMorphs.clear()
        if (!LockScreenActivity.isVisible) {
            LockWallpaper.releaseMemory()
            LockVideoWallpaper.releaseMemory()
            releaseLockScreenCaches()
        }
    }
}
