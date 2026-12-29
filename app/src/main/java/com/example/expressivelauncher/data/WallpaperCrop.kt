package com.example.expressivelauncher.data

import kotlin.math.max
import kotlin.math.min

/** The crop is stored in image coordinates, independent of preview size and display density. */
internal data class WallpaperCrop(
    val zoom: Float = 1f,
    val centerX: Float = 0.5f,
    val centerY: Float = 0.5f,
) {
    fun area(imageAspect: Float, frameAspect: Float): WallpaperCropArea {
        val aspectRatio = imageAspect / frameAspect
        val w = min(1f, 1f / aspectRatio) / zoom
        val h = min(1f, aspectRatio) / zoom
        return WallpaperCropArea(
            (centerX - w / 2f).coerceIn(0f, 1f - w),
            (centerY - h / 2f).coerceIn(0f, 1f - h),
            w,
            h,
        )
    }

    /**
     * A pinch anchors the image point under the fingers. A pan is expressed as a fraction of
     * the frame, so preview gestures and the saved crop share the same coordinates.
     */
    fun move(
        imageAspect: Float,
        frameAspect: Float,
        newZoom: Float,
        panX: Float = 0f,
        panY: Float = 0f,
        focusX: Float = 0.5f,
        focusY: Float = 0.5f,
    ): WallpaperCrop {
        if (!newZoom.isFinite()) return this
        val nextZoom = newZoom.coerceIn(1f, MAX_ZOOM)
        val old = area(imageAspect, frameAspect)
        val sizeRatio = zoom / nextZoom
        val w = old.width * sizeRatio
        val h = old.height * sizeRatio
        val x = old.left + focusX * (old.width - w) - panX * w
        val y = old.top + focusY * (old.height - h) - panY * h
        return WallpaperCrop(
            nextZoom,
            x.coerceIn(0f, max(0f, 1f - w)) + w / 2f,
            y.coerceIn(0f, max(0f, 1f - h)) + h / 2f,
        )
    }

    companion object {
        const val MAX_ZOOM = 4f
    }
}

internal data class WallpaperCropArea(val left: Float, val top: Float, val width: Float, val height: Float)
