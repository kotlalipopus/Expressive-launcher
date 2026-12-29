package com.example.expressivelauncher.ui.home

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.unit.IntSize
import com.example.expressivelauncher.data.WallpaperCrop
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

internal object WallpaperPhoto {
    fun preview(resolver: ContentResolver, uri: Uri): Bitmap? =
        runCatching { decode(resolver, uri, 1440, 2_000_000) }.getOrNull()

    fun render(resolver: ContentResolver, uri: Uri, screen: IntSize, crop: WallpaperCrop): Bitmap? =
        runCatching {
            val photo = decode(resolver, uri, 6144, 12_000_000) ?: return null
            try {
                cropBitmap(photo, screen, crop)
            } finally {
                photo.recycle()
            }
        }.getOrNull()

    // Decode the original again for Apply; the preview-sized bitmap is never saved as wallpaper.
    private fun decode(resolver: ContentResolver, uri: Uri, edge: Int, pixels: Int): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            return decodeModern(resolver, uri, edge, pixels)
        }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth < 1 || bounds.outHeight < 1) return null
        val (w, h) = dimensions(bounds.outWidth, bounds.outHeight, edge, pixels)
        var sample = 1
        while (bounds.outWidth / sample > w || bounds.outHeight / sample > h) sample *= 2
        val bitmap = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return null
        val orientation = runCatching {
            resolver.openInputStream(uri)?.use {
                ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            }
        }.getOrNull()
        val orient = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> orient.setScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> orient.setRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> orient.setScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { orient.setRotate(90f); orient.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_90 -> orient.setRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> { orient.setRotate(-90f); orient.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_270 -> orient.setRotate(-90f)
        }
        if (orient.isIdentity) return bitmap
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, orient, true)
            .also { if (it !== bitmap) bitmap.recycle() }
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun decodeModern(resolver: ContentResolver, uri: Uri, edge: Int, pixels: Int): Bitmap {
        return ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
            val (w, h) = dimensions(info.size.width, info.size.height, edge, pixels)
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.setTargetColorSpace(android.graphics.ColorSpace.get(android.graphics.ColorSpace.Named.SRGB))
            if (w != info.size.width || h != info.size.height) decoder.setTargetSize(w, h)
        }
    }

    private fun dimensions(w: Int, h: Int, edge: Int, pixels: Int): Pair<Int, Int> {
        val scale = min(1.0, min(edge.toDouble() / maxOf(w, h), sqrt(pixels / (w.toDouble() * h))))
        return (w * scale).roundToInt().coerceAtLeast(1) to (h * scale).roundToInt().coerceAtLeast(1)
    }

    private fun cropBitmap(source: Bitmap, screen: IntSize, crop: WallpaperCrop): Bitmap {
        val frameW = screen.width.coerceAtLeast(1)
        val frameH = screen.height.coerceAtLeast(1)
        val area = crop.area(source.width.toFloat() / source.height, frameW.toFloat() / frameH)
        val resolution = min(
            1f,
            min(
                3072f / maxOf(frameW, frameH),
                min(source.width * area.width / frameW, source.height * area.height / frameH),
            ),
        )
        val outW = (frameW * resolution).roundToInt().coerceAtLeast(1)
        val outH = (frameH * resolution).roundToInt().coerceAtLeast(1)
        val result = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val fullWidth = outW / area.width
        val fullHeight = outH / area.height
        val left = -area.left * fullWidth
        val top = -area.top * fullHeight
        Canvas(result).drawBitmap(source, null, RectF(left, top, left + fullWidth, top + fullHeight),
            Paint(Paint.FILTER_BITMAP_FLAG))
        return result
    }
}
