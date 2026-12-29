package com.example.expressivelauncher.data

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.Typeface
import androidx.annotation.DrawableRes
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import com.example.expressivelauncher.R

/** Catalog artwork, including the two higher-resolution replacements documented in docs/icon-sources.md. The launcher applies the user-selected mask when drawing. */
internal enum class GlassArtwork(@get:DrawableRes val resource: Int, vararg val packages: String) {
    PHONE(R.drawable.ios26_mobilephone, "com.example.expressivephone", "com.android.dialer", "com.google.android.dialer", "com.samsung.android.dialer"),
    MAIL(R.drawable.ios26_mobilemail, "com.google.android.gm", "com.android.email", "com.samsung.android.email.provider"),
    CAMERA(R.drawable.ios26_camera, "com.android.camera2", "com.android.camera", "com.google.android.GoogleCamera", "com.sec.android.app.camera"),
    MUSIC(R.drawable.ios26_music, "com.google.android.apps.youtube.music", "com.android.music", "com.sec.android.app.music"),
    PHOTOS(R.drawable.ios26_mobileslideshow, "com.google.android.apps.photos", "com.android.gallery3d", "com.sec.android.gallery3d"),
    MESSAGES(R.drawable.ios26_mobilesms, "com.google.android.apps.messaging", "com.android.mms", "com.samsung.android.messaging"),
    VIDEO(R.drawable.ios26_facetime, "com.google.android.apps.tachyon", "com.google.android.apps.meetings"),
    BROWSER(R.drawable.ios26_mobilesafari, "com.android.chrome", "com.android.browser", "com.sec.android.app.sbrowser"),
    CLOCK(R.drawable.ios26_mobiletimer, "com.android.deskclock", "com.google.android.deskclock", "com.sec.android.app.clockpackage"),
    SETTINGS(R.drawable.ios26_settings, "com.android.settings"),
    STORE(R.drawable.ios26_appstore, "com.android.vending"),
    FILES(R.drawable.ios26_documentsapp, "com.android.documentsui", "com.google.android.documentsui", "com.google.android.apps.nbu.files", "com.sec.android.app.myfiles"),
    CONTACTS(R.drawable.ios26_mobileaddressbook, "com.android.contacts", "com.google.android.contacts", "com.samsung.android.app.contacts"),
    CALENDAR(R.drawable.ios26_mobilecal, "com.android.calendar", "com.google.android.calendar", "com.samsung.android.calendar"),
    MAPS(R.drawable.ios26_maps, "com.google.android.apps.maps"),
    WEATHER(R.drawable.ios26_weather, "com.google.android.apps.weather", "com.android.weather"),
    NOTES(R.drawable.ios26_mobilenotes, "com.google.android.keep", "com.samsung.android.app.notes"),
    CALCULATOR(R.drawable.ios26_calculator, "com.google.android.calculator", "com.android.calculator2", "com.sec.android.app.popupcalculator"),
    RECORDER(R.drawable.ios26_voicememos, "com.google.android.apps.recorder", "com.android.soundrecorder", "com.sec.android.app.voicenote");

    companion object {
        private val byPackage = entries.flatMap { art -> art.packages.map { it to art } }.toMap()
        fun forPackage(pkg: String): GlassArtwork? = byPackage[pkg]
    }

    fun bitmap(resources: Resources, side: Int): Bitmap {
        val target = side.coerceAtLeast(1)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeResource(resources, resource, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= target && bounds.outHeight / (sample * 2) >= target) sample *= 2
        val src = BitmapFactory.decodeResource(resources, resource, BitmapFactory.Options().apply { inSampleSize = sample })
        // The Settings plate has a baked white bevel. Sample the inner plate before
        // applying the launcher's own mask and specular light, including in the picker.
        if (this == SETTINGS) {
            val inset = (src.width * 0.029f).toInt().coerceAtLeast(1)
            val inner = Bitmap.createBitmap(src, inset, inset, src.width - inset * 2, src.height - inset * 2)
            src.recycle()
            if (inner.width <= target) return inner
            val scaled = Bitmap.createScaledBitmap(inner, target, target, true)
            if (scaled !== inner) inner.recycle()
            return scaled
        }
        if (this == CALENDAR) {
            return datedCalendar(src, target, resources.configuration.locales[0]).also { src.recycle() }
        }
        if (src.width <= target) return src
        val scaled = Bitmap.createScaledBitmap(src, target, target, true)
        if (scaled !== src) src.recycle()
        return scaled
    }

    /**
     * Extract the mark from the flattened pack image using its contrast against the
     * original plate. The inward fade removes the baked outer rim.
     */
    fun foreground(art: Bitmap): Bitmap {
        val width = art.width
        val height = art.height
        if (this == NOTES) return noteMark(width, height)
        val pixels = IntArray(width * height)
        art.getPixels(pixels, 0, width, 0, 0, width, height)
        val reference = if (this == MAPS) pixels.copyOf() else pixels
        fun ramp(x: Float, low: Float, high: Float): Float {
            val t = ((x - low) / (high - low)).coerceIn(0f, 1f)
            return t * t * (3f - 2f * t)
        }
        for (y in 0 until height) {
            val dy = (y + 0.5f) / height - 0.5f
            for (x in 0 until width) {
                val dx = (x + 0.5f) / width - 0.5f
                val i = y * width + x
                val color = if (this == MAPS) {
                    // Center the navigation badge, which is offset in the full app icon.
                    val sx = x - (width * 0.125f).toInt()
                    val sy = y + (height * 0.11f).toInt()
                    if (sx in 0 until width && sy in 0 until height) reference[sy * width + sx] else Color.TRANSPARENT
                } else pixels[i]
                val r = Color.red(color) / 255f
                val g = Color.green(color) / 255f
                val b = Color.blue(color) / 255f
                val light = r * 0.2126f + g * 0.7152f + b * 0.0722f
                val chroma = maxOf(r, g, b) - minOf(r, g, b)
                val center = maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy))
                val content = 1f - ramp(center, 0.405f, 0.447f)
                val mark = when (this) {
                    PHONE, MESSAGES, VIDEO, MAIL -> ramp(minOf(r, g, b), 0.49f, 0.88f)
                    // The logo ends well inside the plate. Exclude both baked corner arcs.
                    STORE -> ramp(r, 0.29f, 0.74f) * (1f - ramp(center, 0.365f, 0.40f)) *
                        (1f - ramp(dx * dx + dy * dy, 0.157f, 0.180f))
                    SETTINGS -> ramp(light, 0.68f, 0.89f)
                    PHOTOS -> ramp(chroma, 0.09f, 0.34f) * (0.50f + light * 0.5f)
                    FILES -> ramp(chroma, 0.09f, 0.34f) * (0.42f + (1f - light) * 0.95f)
                    BROWSER -> {
                        val dial = 1f - ramp(dx * dx + dy * dy, 0.152f, 0.164f)
                        val needle = maxOf(ramp(r - b, 0.20f, 0.70f), ramp(r, 0.35f, 0.90f))
                        val ticks = ramp(g - r, 0.62f, 0.91f) * ramp(g, 0.76f, 0.96f)
                        dial * maxOf(0.25f, needle, ticks * 0.72f)
                    }
                    CAMERA -> {
                        val radius2 = dx * dx + dy * dy
                        val glass = ramp(light, 0.09f, 0.58f)
                        val rim = ramp(radius2, 0.112f, 0.141f) * (1f - ramp(radius2, 0.150f, 0.162f))
                        maxOf(rim * 0.86f, (0.18f + glass * 0.82f) * (1f - ramp(radius2, 0.122f, 0.141f)))
                    }
                    NOTES -> error("Notes use a dedicated mask")
                    CALENDAR -> maxOf(ramp(chroma, 0.16f, 0.52f), 1f - ramp(light, 0.40f, 0.72f))
                    CLOCK -> 1f - ramp(light, 0.52f, 0.83f)
                    CALCULATOR -> maxOf(1f - ramp(light, 0.34f, 0.67f), ramp(chroma, 0.1f, 0.55f) * 0.65f)
                    MUSIC -> 1f - ramp(light, 0.34f, 0.67f)
                    RECORDER -> maxOf(ramp(light, 0.38f, 0.85f), ramp(chroma, 0.16f, 0.52f))
                    CONTACTS -> ramp(light, 0.80f, 0.965f) *
                        (1f - ramp(dx * dx + dy * dy, 0.088f, 0.116f))
                    WEATHER -> ramp(r, 0.23f, 0.70f) *
                        (1f - ramp(dx * dx + dy * dy, 0.135f, 0.17f))
                    MAPS -> {
                        val circle = 1f - ramp(dx * dx + dy * dy, 0.046f, 0.052f)
                        circle * maxOf(ramp(b - r, 0.14f, 0.44f) * 0.45f, ramp(minOf(r, g, b), 0.65f, 0.94f))
                    }
                }
                val alpha = (Color.alpha(color) * content * mark).toInt().coerceIn(0, 255)
                pixels[i] = Color.argb(alpha, 255, 255, 255)
            }
        }
        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
    }

    // The white page and its pale rules disappear if treated as a single background.
    private fun noteMark(width: Int, height: Int): Bitmap {
        val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.scale(width / 100f, height / 100f)
        val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        canvas.drawRoundRect(16f, 15f, 84f, 85f, 11f, 11f, pen)
        pen.xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR)
        canvas.drawRect(15f, 32f, 85f, 36f, pen)
        for (y in listOf(46f, 58f, 70f)) {
            canvas.drawRoundRect(26f, y, if (y == 70f) 56f else 74f, y + 4f, 2f, 2f, pen)
        }
        return out
    }

    /** Remove the baked rim before masking. The foreground stays at its original scale.
     * The catalog rim is wider at the corners, even on fully opaque square bitmaps.
     * Sample just inside that contour and extend the plate colour to the edges.
     */
    fun fullPlate(art: Bitmap): Bitmap {
        val w = art.width
        val h = art.height
        if (w < 8 || h < 8) return art
        val pixels = IntArray(w * h)
        art.getPixels(pixels, 0, w, 0, 0, w, h)
        val output = pixels.copyOf()
        // End of the highlight at the middle of a side and at the diagonal.
        val inset = if (this == SETTINGS) 0.012f else 0.032f
        val diagonal = if (this == SETTINGS) 0.081f else 0.104f
        val radius = (diagonal - inset) / (1f - 0.707107f)
        val center = inset + radius
        for (y in 0 until h) {
            val dy = (minOf(y, h - 1 - y) + 0.5f) / h
            val v = (center - dy).coerceAtLeast(0f)
            for (x in 0 until w) {
                val dx = (minOf(x, w - 1 - x) + 0.5f) / w
                val u = (center - dx).coerceAtLeast(0f)
                val d2 = u * u + v * v
                if (d2 <= radius * radius) continue
                val inward = 1f - radius / kotlin.math.sqrt(d2)
                val sx = ((dx + u * inward) * w).toInt().coerceAtMost(w / 2)
                val sy = ((dy + v * inward) * h).toInt().coerceAtMost(h / 2)
                val col = if (x < w / 2) sx else w - 1 - sx
                val row = if (y < h / 2) sy else h - 1 - sy
                output[y * w + x] = pixels[row * w + col] or 0xff000000.toInt()
            }
        }
        return Bitmap.createBitmap(output, w, h, Bitmap.Config.ARGB_8888)
    }

    /** Keep the original 512 px plate and replace the catalog's fixed sample date. */
    private fun datedCalendar(src: Bitmap, side: Int, locale: Locale): Bitmap {
        val today = LocalDate.now()
        val out = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.scale(side / 512f, side / 512f)
        canvas.drawBitmap(src, null, Rect(0, 0, 512, 512), paint)
        // The source is subsampled for small icons. Pull a clean strip in source pixels,
        // keeping the destination in the 512-unit artwork coordinate system.
        val strip = Rect(src.width / 4, src.height / 8, maxOf(src.width / 4 + 1, src.width * 3 / 10),
            maxOf(src.height / 8 + 1, src.height * 465 / 512))
        canvas.drawBitmap(src, strip, Rect(155, 64, 368, 465), paint)
        paint.textAlign = Paint.Align.CENTER
        paint.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        paint.color = Color.rgb(255, 58, 65)
        val day = today.dayOfWeek.getDisplayName(TextStyle.SHORT, locale).trimEnd('.')
            .replaceFirstChar { it.titlecase(locale) }
        paint.textSize = 100f
        paint.textSize *= minOf(1f, 340f / paint.measureText(day).coerceAtLeast(1f))
        canvas.drawText(day, 256f, 150f, paint)
        val number = today.dayOfMonth.toString()
        paint.typeface = Typeface.DEFAULT
        paint.shader = LinearGradient(0f, 200f, 0f, 423f, Color.BLACK, 0xFF353537.toInt(), Shader.TileMode.CLAMP)
        paint.textSize = 310f
        paint.setShadowLayer(10f, 3f, 7f, 0x25000000)
        canvas.drawText(number, 256f, 422f, paint)
        return out
    }
}
