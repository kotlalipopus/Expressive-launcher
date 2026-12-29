package com.example.expressivelauncher.ui.home

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.RectF
import androidx.annotation.RequiresApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isFinite
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.LayoutCoordinates
import com.example.expressivelauncher.data.IconHighlight
import com.example.expressivelauncher.ui.components.Specular
import com.example.expressivelauncher.ui.components.WallpaperBlur
import com.example.expressivelauncher.ui.components.lockPhotoBounds

/** Separate the digits and colon dots once per geometry change. Keep enclosed
 * contours with their outer path so counters in 0, 6, 8 and 9 stay transparent. */
private fun clockGlassMasks(path: Path): List<Path> {
    val contours = mutableListOf<Pair<RectF, Path>>()
    val measure = PathMeasure(path, false)
    do {
        val part = Path().apply { fillType = path.fillType }
        if (!measure.getSegment(0f, measure.length, part, true)) continue
        if (measure.isClosed) part.close()
        val bounds = RectF()
        part.computeBounds(bounds, true)
        if (!bounds.isEmpty) contours.add(bounds to part)
    } while (measure.nextContour())
    val groups = mutableListOf<Pair<RectF, Path>>()
    for ((bounds, part) in contours.sortedByDescending { it.first.width() * it.first.height() }) {
        val outer = groups.firstOrNull { it.first.contains(bounds) }
        if (outer == null) groups.add(bounds to part) else outer.second.addPath(part)
    }
    return groups.map { it.second }
}

/** Draw the clear icon material independently inside each glyph. */
@RequiresApi(33)
internal class LockClockGlass(private val wallpaper: ImageBitmap) {
    private val lens = WallpaperBlur.Frame(wallpaper, 1f, 0f).iconLens
    private class Glyph(val mask: Path) {
        val bounds = RectF().also { mask.computeBounds(it, true) }
        val size = Size(bounds.width(), bounds.height())
        val gloss = Paint(Paint.ANTI_ALIAS_FLAG)
        val bevel = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = android.graphics.Color.WHITE
        }

        init { mask.offset(-bounds.left, -bounds.top) }

        fun updateLight(highlight: Float, mode: IconHighlight, stroke: Float) {
            gloss.shader = Specular.innerGloss(size.width, size.height, highlight)
            bevel.shader = Specular.bevel(size.width, size.height, highlight)
            rim.shader = if (mode == IconHighlight.FULL) null else Specular.cornerRim(size.width, size.height, highlight, 0f)
            rim.strokeWidth = stroke * 2f
        }

        fun drawLight(canvas: Canvas, alpha: Float, gain: Float) {
            gloss.alpha = (255f * alpha).toInt()
            canvas.drawPath(mask, gloss)
            canvas.clipPath(mask)
            // As on clear app icons, fade two thin bands inwards. Clip the
            // strokes instead of scaling a tall glyph around its centre.
            for (i in 2 downTo 1) {
                bevel.strokeWidth = minOf(rim.strokeWidth * (1f + 0.55f * i), size.minDimension * 0.24f)
                bevel.alpha = (alpha * if (i == 2) 14 else 32).toInt()
                canvas.drawPath(mask, bevel)
            }
            rim.alpha = (255f * alpha * gain).toInt()
            canvas.drawPath(mask, rim)
        }
    }

    private var glyphs = emptyList<Glyph>()
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private var power = 0f
    private var opacity = 0f
    private var lastHighlight = -1f
    private var light = IconHighlight.OFF
    private var density = 1f

    fun updateGeometry(path: Path, dp: Float, masks: List<Path>? = null) {
        // Keep the original conic curves of the sculpted digits. Font-based
        // clocks only provide a combined outline, so split that path here.
        glyphs = (masks ?: clockGlassMasks(path)).map(::Glyph)
        density = dp
        lastHighlight = -1f
    }

    fun setMaterial(tint: Color, opacity: Float, fluidity: Float, highlight: Float, mode: IconHighlight) {
        this.opacity = opacity.coerceIn(0f, 1f)
        power = (fluidity / 1.5f).coerceIn(0f, 1.7f)
        fill.color = tint.toArgb()
        if (lastHighlight == highlight && mode == light) return
        lastHighlight = highlight
        light = mode
        if (light != IconHighlight.OFF && highlight > 0f) {
            glyphs.forEach { it.updateLight(highlight, mode, Specular.edgeDp * density) }
        }
    }

    fun draw(
        canvas: Canvas,
        clock: LayoutCoordinates?,
        wall: LayoutCoordinates?,
        tilt: Offset,
        scaleX: Float = 1f,
        scaleY: Float = 1f,
        offsetX: Float = 0f,
        offsetY: Float = 0f,
        alpha: Float = 1f,
    ): Boolean {
        if (lens == null || glyphs.isEmpty() || !canvas.isHardwareAccelerated ||
            clock == null || wall == null || !clock.isAttached || !wall.isAttached) return false
        val shift = tilt * (4f * density * power)
        val start = wall.localPositionOf(clock, Offset(offsetX, offsetY)) + shift
        val end = wall.localPositionOf(clock, Offset(offsetX + clock.size.width * scaleX, offsetY + clock.size.height * scaleY)) + shift
        val source = lockPhotoBounds(wallpaper, wall.size, Rect(start, end))
        if (source.isEmpty || !source.topLeft.isFinite || !source.bottomRight.isFinite ||
            clock.size.width <= 0 || clock.size.height <= 0) return false
        val sx = source.width / clock.size.width
        val sy = source.height / clock.size.height
        val gain = if (light == IconHighlight.FULL) (0.6f * lastHighlight).coerceAtMost(1f) else 1f
        fill.alpha = (255f * alpha * opacity).toInt()
        for (glyph in glyphs) {
            val b = glyph.bounds
            val save = canvas.save()
            canvas.translate(b.left, b.top)
            if (power > 0f) {
                val area = Rect(source.left + b.left * sx, source.top + b.top * sy,
                    source.left + b.right * sx, source.top + b.bottom * sy)
                lens.draw(canvas, glyph.mask, area, glyph.size, b.width(), power, 0.90f * alpha, glyph.size.minDimension)
            }
            canvas.drawPath(glyph.mask, fill)
            if (light != IconHighlight.OFF && lastHighlight > 0f) glyph.drawLight(canvas, alpha, gain)
            canvas.restoreToCount(save)
        }
        return true
    }
}
