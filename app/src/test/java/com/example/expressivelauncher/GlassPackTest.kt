package com.example.expressivelauncher

import com.example.expressivelauncher.data.*
import org.junit.Assert.*
import org.junit.Test

class GlassPackTest {
    @Test fun onlyGlassStartsWithBuiltInIcons() {
        val s = Settings()
        assertEquals("", s.activeIconTheme)
        assertEquals("", s.copy(style = LauncherStyle.LITE).activeIconTheme)
        val glass = s.copy(style = LauncherStyle.LIQUID_GLASS)
        assertEquals(GLASS_ICON_PACK, glass.activeIconTheme)
        assertEquals(IconShape.IOS, glass.glassIconShape)
        assertTrue(glass.glassDockAuto)
    }

    @Test fun tabletDockUsesScreenAndThemeUntilUserSetsSize() {
        val auto = TabletConfig()
        assertEquals(104, auto.barHeightDp(800, glass = true, lite = false))
        assertEquals(80, auto.barHeightDp(800, glass = false, lite = false))
        assertEquals(68, auto.barHeightDp(800, glass = false, lite = true))
        assertEquals(112, auto.barHeightDp(1600, glass = true, lite = false))
        assertEquals(64, auto.barHeightDp(360, glass = true, lite = false))
        val manual = auto.copy(taskbarSizeDp = 56)
        assertEquals(56, manual.barHeightDp(800, glass = true, lite = false))
        assertEquals(56, manual.barHeightDp(600, glass = false, lite = true))
    }

    @Test fun oldPackAndIndependentSelectionsSurviveThemeSwitches() {
        val glass = Settings(style = LauncherStyle.LIQUID_GLASS, iconTheme = "pack:old")
        assertEquals("pack:old", glass.activeIconTheme)
        val material = glass.withIconTheme(GLASS_ICON_PACK).copy(style = LauncherStyle.EXPRESSIVE)
        assertEquals("pack:old", material.activeIconTheme)
        val back = material.withIconTheme("pack:other").copy(style = LauncherStyle.LIQUID_GLASS)
        assertEquals(GLASS_ICON_PACK, back.activeIconTheme)
        assertEquals("", back.withIconTheme("").activeIconTheme)
        assertEquals("pack:other", back.withIconTheme("").copy(style = LauncherStyle.LITE).activeIconTheme)
    }

    @Test fun everyGlassAppearanceRetainsSelectedArtwork() {
        val s = Settings(style = LauncherStyle.LIQUID_GLASS)
        assertEquals(GLASS_ICON_PACK, s.renderedIconTheme)
        assertEquals(GLASS_ICON_PACK, s.copy(themedIcons = true).renderedIconTheme)
        val clear = s.copy(glassIconStyle = GlassIconStyle.CLEAR)
        assertEquals(GLASS_ICON_PACK, clear.renderedIconTheme)
        assertEquals(GLASS_ICON_PACK, s.copy(glassIconStyle = GlassIconStyle.TINTED).renderedIconTheme)
        assertEquals(GLASS_ICON_PACK, clear.activeIconTheme)
        assertEquals(GLASS_ICON_PACK, clear.copy(glassIconStyle = GlassIconStyle.NORMAL).renderedIconTheme)
    }

    @Test fun matchesOnlyExplicitPackages() {
        for (art in GlassArtwork.entries) {
            assertTrue(art.packages.isNotEmpty())
            for (pkg in art.packages) assertSame(art, GlassArtwork.forPackage(pkg))
        }
        assertEquals(GlassArtwork.CAMERA, GlassArtwork.forPackage("com.android.camera2"))
        assertNull(GlassArtwork.forPackage("org.example.camera"))
    }
}
