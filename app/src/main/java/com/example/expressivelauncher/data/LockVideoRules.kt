package com.example.expressivelauncher.data

import java.io.InputStream
import java.io.OutputStream
import kotlin.math.max

internal const val LOCK_VIDEO_MAX_BYTES = 64L * 1024 * 1024

internal fun isSupportedLockVideo(durationMs: Long?, width: Int?, height: Int?): Boolean =
    durationMs != null && durationMs in 250L..60_000L &&
        width != null && height != null && width in 1..2560 && height in 1..2560 &&
        width.toLong() * height <= 5_000_000L

/** Never write beyond the cap, even when a document provider omits or misreports size. */
internal fun copyLockVideo(
    input: InputStream,
    output: OutputStream,
    limit: Long = LOCK_VIDEO_MAX_BYTES,
    beforeRead: () -> Unit = {},
): Boolean {
    val buffer = ByteArray(32 * 1024)
    var copied = 0L
    while (true) {
        beforeRead()
        val n = input.read(buffer)
        if (n < 0) return copied > 0L
        if (n == 0 || n > limit - copied) return false
        output.write(buffer, 0, n)
        copied += n
    }
}

internal fun lockVideoCoverScale(videoWidth: Int, videoHeight: Int, width: Int, height: Int): Pair<Float, Float> {
    if (videoWidth <= 0 || videoHeight <= 0 || width <= 0 || height <= 0) return 1f to 1f
    val ratio = (videoWidth.toFloat() / videoHeight) / (width.toFloat() / height)
    return max(1f, ratio) to max(1f, 1f / ratio)
}
