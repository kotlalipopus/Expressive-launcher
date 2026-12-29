package com.example.expressivelauncher

import android.graphics.Bitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.graphics.asAndroidBitmap
import android.graphics.Color
import com.example.expressivelauncher.data.copyIconMask
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asAndroidColorFilter
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.example.expressivelauncher.data.IconShape
import com.example.expressivelauncher.ui.components.IosIconShape
import com.example.expressivelauncher.ui.home.ShapeMorphs
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.expressivelauncher.data.GlassArtwork
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

class LauncherBrandTest {
    @get:org.junit.Rule val compose = androidx.compose.ui.test.junit4.createComposeRule()

    @Test fun adaptiveLogoKeepsBothTipsInsideRoundAndSquareMasks() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val icon = ctx.getDrawable(R.mipmap.ic_launcher) as android.graphics.drawable.AdaptiveIconDrawable
        val size = 240
        val pad = size / 4
        fun layer(drawable: android.graphics.drawable.Drawable): Bitmap {
            val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            drawable.setBounds(-pad, -pad, size + pad, size + pad)
            drawable.draw(android.graphics.Canvas(bmp))
            return bmp
        }
        val mark = layer(icon.foreground)
        var top = size
        var bottom = 0
        var radius = 0.0
        for (y in 0 until size) for (x in 0 until size) {
            if (Color.alpha(mark.getPixel(x, y)) < 128) continue
            top = minOf(top, y)
            bottom = maxOf(bottom, y)
            radius = maxOf(radius, kotlin.math.hypot(x - 119.5, y - 119.5))
        }
        val center = (top + bottom + 1f) / (size * 2f)
        if (InstrumentationRegistry.getArguments().getString("saveLockShots") == "true") {
            val background = layer(icon.background)
            val original = layer(ctx.getDrawable(R.drawable.ic_launcher_foreground)!!)
            val preview = Bitmap.createBitmap(536, 536, Bitmap.Config.ARGB_8888)
            preview.eraseColor(Color.rgb(38, 39, 43))
            val canvas = android.graphics.Canvas(preview)
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            for ((row, round) in listOf(false, true).withIndex()) {
                for ((col, fg) in listOf(original, mark).withIndex()) {
                    canvas.save()
                    canvas.translate(18f + col * 260f, 18f + row * 260f)
                    val content = background.copy(Bitmap.Config.ARGB_8888, true)
                    android.graphics.Canvas(content).drawBitmap(fg, 0f, 0f, null)
                    paint.shader = android.graphics.BitmapShader(content, android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP)
                    val r = if (round) 120f else 42f
                    canvas.drawRoundRect(0f, 0f, 240f, 240f, r, r, paint)
                    canvas.restore()
                }
            }
            ctx.openFileOutput("balance69.png", 0).use { preview.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        assertTrue("Unexpected logo center $center ($top..$bottom)", center in 0.515f..0.55f)
        assertTrue("Tips too close to round edge: $radius", radius < size * 0.45f)
    }

    @Test fun launcherBrandUsesTheInstalledArtwork() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        compose.setContent {
            com.example.expressivelauncher.ui.components.LauncherBrandIcon(Modifier.size(104.dp))
        }
        val shot = compose.onRoot().captureToImage().asAndroidBitmap()
        val expected = ctx.packageManager.getApplicationIcon(ctx.packageName).toBitmap(256, 256)
        var compared = 0
        var mismatches = 0
        for (y in 5 until 250 step 5) for (x in 5 until 250 step 5) {
            val pixel = expected.getPixel(x, y)
            if (Color.alpha(pixel) != 255) continue
            val actual = shot.getPixel(x * shot.width / 256, y * shot.height / 256)
            compared++
            if (kotlin.math.abs(Color.red(pixel) - Color.red(actual)) > 12 ||
                kotlin.math.abs(Color.green(pixel) - Color.green(actual)) > 12 ||
                kotlin.math.abs(Color.blue(pixel) - Color.blue(actual)) > 12) mismatches++
        }
        assertTrue("Mismatch $mismatches / $compared", compared > 500 && mismatches < compared / 10)
        if (InstrumentationRegistry.getArguments().getString("saveLockShots") == "true") {
            ctx.openFileOutput("brand68.png", 0).use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

}

@RunWith(AndroidJUnit4::class)
class GlassArtworkTest {
    @Test fun calendarDoesNotStretchSampleDateOntoSubsampledIcons() {
        val resources = InstrumentationRegistry.getInstrumentation().targetContext.resources
        for (size in listOf(64, 96, 128, 192, 256, 512)) {
            val art = GlassArtwork.CALENDAR.bitmap(resources, size)
            val mask = GlassArtwork.CALENDAR.foreground(art)
            val gap = size * 17 / 50
            for (x in size / 4 until size * 3 / 4) {
                assertTrue("Calendar $size has stray ink at $x", Color.alpha(mask.getPixel(x, gap)) < 30)
            }
        }
    }

    @Test fun storeMaskKeepsTheSymbolButDropsAllFourCornerReflections() {
        val resources = InstrumentationRegistry.getInstrumentation().targetContext.resources
        for (size in listOf(64, 128, 256)) {
            val art = GlassArtwork.STORE
            val mark = art.foreground(art.bitmap(resources, size))
            val side = mark.width
            for (y in 0 until side) for (x in 0 until side) {
                if (minOf(x, side - 1 - x) < side * 0.15f && minOf(y, side - 1 - y) < side * 0.15f)
                    assertEquals(0, Color.alpha(mark.getPixel(x, y)))
            }
            assertTrue(Color.alpha(mark.getPixel(side / 2, (side * 0.62f).toInt())) > 150)
        }
    }

    @Test fun noteMaskStillHasAPageAndRulesBelowTheHeading() {
        val mark = GlassArtwork.NOTES.foreground(Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888))
        for (y in listOf(22, 40, 55, 66, 78)) assertTrue(Color.alpha(mark.getPixel(40, y)) > 200)
        for (y in listOf(5, 33, 48, 60, 72, 92)) assertEquals(0, Color.alpha(mark.getPixel(40, y)))
    }

    @Test fun tonalMarkSeparatesBothDarkAndLightBackgroundsFromTheLogo() {
        for (plate in listOf(Color.BLACK, Color.WHITE)) {
            val full = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
            full.eraseColor(plate)
            val canvas = android.graphics.Canvas(full)
            val brush = android.graphics.Paint().apply { color = if (plate == Color.BLACK) Color.WHITE else Color.BLACK }
            canvas.drawCircle(50f, 50f, 32f, brush)
            brush.color = plate
            canvas.drawCircle(50f, 50f, 12f, brush)
            val mask = requireNotNull(com.example.expressivelauncher.data.MonoSynth.tonalMark(full))
            val image = mask.copyIconMask()
            assertEquals(0, Color.alpha(image.getPixel(50, 50)))
            assertEquals(0, Color.alpha(image.getPixel(5, 5)))
            assertTrue(Color.alpha(image.getPixel(33, 50)) > 200)
        }
    }

    @Test fun cachedMaskKeepsItsBoundsAcrossDisplayDensities() {
        val mask = Bitmap.createBitmap(32, 32, Bitmap.Config.ALPHA_8)
        android.graphics.Canvas(mask).drawRect(6f, 8f, 26f, 24f, android.graphics.Paint())
        for (dpi in listOf(160, 420, 640)) {
            mask.density = dpi
            val copy = mask.copyIconMask()
            for (y in 0 until 32) for (x in 0 until 32) {
                val expected = if (x in 6..25 && y in 8..23) 255 else 0
                assertEquals(expected, Color.alpha(copy.getPixel(x, y)))
            }
        }
    }

    @Test fun iosOutlineMatches42MIconAndMorphs() {
        for (side in listOf(172f, 256f, 1024f)) {
            val outline = IosIconShape.createOutline(Size(side, side), LayoutDirection.Ltr, Density(1f)) as Outline.Generic
            val contour = android.graphics.PathMeasure(outline.path.asAndroidPath(), true)
            val position = FloatArray(2)
            for (i in 0..7) {
                assertTrue(contour.getPosTan(contour.length * i / 8f, position, null))
                val dx = kotlin.math.abs(position[0] / side - 0.5f)
                val dy = kotlin.math.abs(position[1] / side - 0.5f)
                assertEquals(if (i % 2 == 0) 0.5f else 0.5f - 19.3f / 256f, maxOf(dx, dy), 0.0001f)
            }
        }
        // The entire shoulder, not just its midpoint, must match the 256px alpha mask.
        val path = (IosIconShape.createOutline(Size(256f, 256f), LayoutDirection.Ltr, Density(1f)) as Outline.Generic).path
        val mask = android.graphics.Region()
        mask.setPath(path.asAndroidPath(), android.graphics.Region(0, 0, 256, 256))
        for ((y, x) in listOf(2 to 51, 4 to 44, 8 to 34, 12 to 28, 16 to 23, 19 to 19)) {
            val left = (0..128).first { mask.contains(it, y) }
            assertEquals("row $y", x.toFloat(), left.toFloat(), 1.5f)
        }
        assertNotNull(ShapeMorphs.window(IconShape.IOS))
        assertNotNull(ShapeMorphs.press(IconShape.IOS))
    }

    @Test fun everyPackIconSuppliesAReadableMarkWithoutItsOuterPlate() {
        val resources = InstrumentationRegistry.getInstrumentation().targetContext.resources
        for (artwork in GlassArtwork.entries) {
            val art = artwork.bitmap(resources, 128)
            val mark = artwork.foreground(art)
            val width = mark.width
            val height = mark.height
            val pixels = IntArray(width * height)
            mark.getPixels(pixels, 0, width, 0, 0, width, height)
            assertEquals(art.width, width)
            assertEquals(art.height, height)
            assertTrue(artwork.name, pixels.count { Color.alpha(it) >= 160 } >= pixels.size / 100)
            assertTrue(artwork.name, pixels.count { Color.alpha(it) <= 16 } >= pixels.size / 4)
            assertTrue(artwork.name, pixels.take(width).all { Color.alpha(it) == 0 })
            assertTrue(artwork.name, pixels.takeLast(width).all { Color.alpha(it) == 0 })
            val full = artwork.fullPlate(art)
            if (artwork == GlassArtwork.SETTINGS || artwork == GlassArtwork.STORE) {
                assertEquals(255, Color.alpha(full.getPixel(0, 0)))
                assertEquals(255, Color.alpha(full.getPixel(width - 1, height - 1)))
            }
        }
    }

    @Test fun clearFallbackConvertsArtworkToSingleInkAndKeepsContrast() {
        val filter = com.example.expressivelauncher.ui.components.clearMarkFilter(
            androidx.compose.ui.graphics.Color.White, lightPlate = true,
        )
        val input = android.graphics.Bitmap.createBitmap(
            intArrayOf(Color.RED, Color.GREEN, Color.WHITE, Color.BLACK, Color.TRANSPARENT),
            5, 1, android.graphics.Bitmap.Config.ARGB_8888,
        )
        val result = android.graphics.Bitmap.createBitmap(5, 1, android.graphics.Bitmap.Config.ARGB_8888)
        val paint = android.graphics.Paint().apply { colorFilter = filter.asAndroidColorFilter() }
        android.graphics.Canvas(result).drawBitmap(input, 0f, 0f, paint)
        for (x in 0..3) {
            val p = result.getPixel(x, 0)
            assertEquals(Color.red(p), Color.green(p))
            assertEquals(Color.red(p), Color.blue(p))
            assertTrue(Color.alpha(p) in 1..250)
        }
        assertTrue(Color.alpha(result.getPixel(3, 0)) > Color.alpha(result.getPixel(2, 0)))
        assertEquals(0, Color.alpha(result.getPixel(4, 0)))
    }

    @Test fun phonePlateLosesItsBakedEdgeWithoutScalingTheGlyph() {
        val resources = InstrumentationRegistry.getInstrumentation().targetContext.resources
        val phone = GlassArtwork.PHONE
        val raw = phone.bitmap(resources, 256)
        val plate = phone.fullPlate(raw)
        for (x in listOf(20, 128, 235)) {
            assertTrue(Color.red(plate.getPixel(x, 1)) < 110)
        }
        for (y in 36..219 step 6) for (x in 36..219 step 6) {
            assertEquals(raw.getPixel(x, y), plate.getPixel(x, y))
        }
    }
}
