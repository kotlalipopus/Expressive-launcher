package com.example.expressivelauncher

import com.example.expressivelauncher.data.PowerSaveMotion
import com.example.expressivelauncher.data.PowerSaveTrigger
import com.example.expressivelauncher.data.Settings
import com.example.expressivelauncher.ui.Fx
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PowerSaveTest {
    @Test fun liteHonoursAnimationPreferencesWithoutEnablingBlur() {
        val theme = com.example.expressivelauncher.ui.theme.LauncherThemes.Lite
        val s = Settings(style = theme.style, launchAnimation = true, animBounce = 0.8f,
            pageTransition = com.example.expressivelauncher.data.PageTransition.CUBE,
            homeOpenAnim = com.example.expressivelauncher.data.HomeOpenAnim.CASCADE)
        val active = theme.effective(s, animatorsOn = true)
        assertTrue(theme.portalLaunch && active.launchAnimation)
        assertFalse(active.blurBackground)
        assertEquals(s.homeOpenAnim, active.homeOpenAnim)
        assertEquals(s.pageTransition, active.pageTransition)
        assertEquals(s.animBounce, active.animBounce)
        assertFalse(theme.effective(s.copy(launchAnimation = false), true).launchAnimation)
        val off = theme.effective(s, animatorsOn = false)
        assertFalse(off.launchAnimation)
        assertEquals(com.example.expressivelauncher.data.HomeOpenAnim.OFF, off.homeOpenAnim)
        assertEquals(com.example.expressivelauncher.data.PageTransition.SLIDE, off.pageTransition)
    }

    @Test
    fun defaultPowerSaveSettingsAreBalanced() {
        val s = Settings()
        assertEquals(PowerSaveTrigger.SYSTEM, s.powerSaveTrigger)
        assertEquals(PowerSaveMotion.LIGHT, s.powerSaveMotion)
        assertTrue(s.powerSaveSimplifyGraphics)
        assertTrue(s.powerSaveCapRefresh)
        assertTrue(s.powerSavePauseBackground)
        assertFalse(s.powerSaveAmoled)
    }

    @Test
    fun fxAnimationFlagsReflectMotionLevel() {
        val full = Fx(animLevel = PowerSaveMotion.FULL)
        assertFalse(full.lightAnim)
        assertFalse(full.minimalAnim)
        assertFalse(full.reducedAnim)

        val light = Fx(lite = true, powerSave = true, animLevel = PowerSaveMotion.LIGHT)
        assertTrue(light.lightAnim)
        assertFalse(light.minimalAnim)
        assertTrue(light.reducedAnim)

        val minimal = Fx(lite = true, powerSave = true, animLevel = PowerSaveMotion.MINIMAL)
        assertFalse(minimal.lightAnim)
        assertTrue(minimal.minimalAnim)
        assertTrue(minimal.reducedAnim)
    }

    @Test
    fun graphicsSimplificationIsIndependentOfAnimationLevel() {
        val lightWithGraphics = Fx(lite = false, powerSave = true, animLevel = PowerSaveMotion.LIGHT)
        assertFalse(lightWithGraphics.lite)
        assertTrue(lightWithGraphics.lightAnim)

        val liteWithFullAnim = Fx(lite = true, powerSave = true, animLevel = PowerSaveMotion.FULL)
        assertTrue(liteWithFullAnim.lite)
        assertFalse(liteWithFullAnim.reducedAnim)
    }

    @Test
    fun lightLaunchSpecsStayVisiblySmooth() {
        val specs = com.example.expressivelauncher.ui.home.launchSpecs(
            expressive = true,
            fx = Fx(lite = true, powerSave = true, animLevel = PowerSaveMotion.LIGHT),
            closeScale = 1f,
            slow = false,
        )
        val open = specs.open as androidx.compose.animation.core.TweenSpec<Float>
        val close = specs.close as androidx.compose.animation.core.TweenSpec<Float>
        assertTrue("openMs=${open.durationMillis}", open.durationMillis >= 240)
        assertTrue("closeMs=${close.durationMillis}", close.durationMillis >= 250)
        // LAUNCH_AT = 0.94 should NOT fire on frame 2 (< 0.5 of duration)
        assertTrue(open.easing.transform(0.25f) < 0.75f)
    }
}
