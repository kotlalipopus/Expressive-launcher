package com.example.expressivelauncher

import com.example.expressivelauncher.data.WallpaperCrop
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WallpaperCropTest {
    private val delta = 0.00001f

    @Test
    fun baseCropCoversPortraitWithoutStretchingLandscapePhoto() {
        val area = WallpaperCrop().area(imageAspect = 2f, frameAspect = 0.5f)
        assertEquals(0.375f, area.left, delta)
        assertEquals(0f, area.top, delta)
        assertEquals(0.25f, area.width, delta)
        assertEquals(1f, area.height, delta)
    }

    @Test
    fun panClampsToImageEdgesWithoutBlankSpace() {
        val crop = WallpaperCrop().move(1f, 1f, newZoom = 2f, panX = 10f, panY = -10f)
        val area = crop.area(1f, 1f)
        assertEquals(0f, area.left, delta)
        assertEquals(1f, area.top + area.height, delta)
    }

    @Test
    fun pinchKeepsTheImagePointUnderFingersWhenNotClamped() {
        val crop = WallpaperCrop().move(2f, 0.5f, newZoom = 2f, focusX = 0.8f, focusY = 0.2f)
        val before = WallpaperCrop().area(2f, 0.5f)
        val after = crop.area(2f, 0.5f)
        assertEquals(before.left + 0.8f * before.width, after.left + 0.8f * after.width, delta)
        assertEquals(before.top + 0.2f * before.height, after.top + 0.2f * after.height, delta)
    }

    @Test
    fun cropMaintainsFrameAspectOnDifferentDisplaySizes() {
        val area = WallpaperCrop().move(0.6f, 1.8f, newZoom = 4f, panY = -0.5f).area(0.6f, 1.8f)
        assertEquals(1.8f, 0.6f * area.width / area.height, delta)
        assertTrue(area.left >= 0f && area.top + area.height <= 1f + delta)
    }

    @Test
    fun zoomIsBoundedAndResetReproducesCenterCrop() {
        val crop = WallpaperCrop().move(1f, 1f, newZoom = 200f)
        assertEquals(WallpaperCrop.MAX_ZOOM, crop.zoom, delta)
        assertEquals(WallpaperCrop().area(1f,1f), crop.move(1f,1f, newZoom = 0f).area(1f,1f))
    }
}
