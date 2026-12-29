package com.example.expressivelauncher.ui.components

import android.graphics.LinearGradient
import android.graphics.RadialGradient
import android.graphics.Shader
import kotlin.math.min

/**
 * Кромка и блики жидкого стекла (как в iOS 26). Шейдеры зависят только от размера и силы,
 * поэтому создаются один раз в кэше отрисовки, а не на каждом кадре.
 */
object Specular {
    private fun white(alpha: Float): Int = android.graphics.Color.argb((alpha.coerceIn(0f, 1f) * 255f).toInt(), 255, 255, 255)

    // 42M: двухпиксельный внутренний край при экспорте 2.5×.
    const val edgeDp = 0.8f

    /** Направленный свет от верхнего левого угла и более слабое встречное отражение.
     * Градиент зависит от нормированных координат: у широкой панели свет не уходит в центр.
     */
    fun panelRim(w: Float, h: Float, strength: Float): Shader =
        cornerRim(w, h, strength, rim = 0.06f)

    fun cornerRim(w: Float, h: Float, strength: Float, rim: Float): Shader {
        val x = 0.5f / w.coerceAtLeast(1f)
        val y = 0.5f / h.coerceAtLeast(1f)
        val lengthSquared = x * x + y * y
        val gain = strength.coerceIn(0f, 1.5f)
        val levels = floatArrayOf(1f, 0.79f, maxOf(0.48f, rim), rim, rim, maxOf(0.28f, rim), 0.56f, 0.85f)
        return LinearGradient(
            0f, 0f, x / lengthSquared, y / lengthSquared,
            IntArray(levels.size) { white(levels[it] * gain) },
            floatArrayOf(0f, 0.12f, 0.32f, 0.46f, 0.54f, 0.68f, 0.88f, 1f),
            Shader.TileMode.CLAMP,
        )
    }

    // Keep a faint return light on the far edge. The two opposite corners
    // catch the brightest reflections, regardless of the underlying artwork.
    fun colorEdge(w: Float, h: Float, strength: Float): Shader = LinearGradient(
        0f, 0f, w, h,
        intArrayOf(white(0.94f * strength), white(0.52f * strength), white(0.27f * strength),
            white(0.11f * strength), white(0.17f * strength), white(0.40f * strength), white(0.72f * strength)),
        floatArrayOf(0f, 0.13f, 0.31f, 0.5f, 0.69f, 0.88f, 1f), Shader.TileMode.CLAMP,
    )

    fun bevel(w: Float, h: Float, strength: Float): Shader {
        val shade = android.graphics.Color.argb((strength * 104f).toInt().coerceIn(0, 255), 20, 32, 58)
        return LinearGradient(
            0f, 0f, w * 0.44f, h * 1.19f,
            intArrayOf(white(strength), white(strength * 0.52f), shade, shade, white(strength * 0.64f)),
            floatArrayOf(0f, 0.25f, 0.46f, 0.72f, 1f), Shader.TileMode.CLAMP,
        )
    }

    /** Едва заметное внутреннее свечение у верхнего-левого угла: стекло «ловит» свет, а не просто обведено. */
    fun innerGloss(w: Float, h: Float, strength: Float): Shader =
        RadialGradient(
            0f, 0f, min(w, h) * 1.1f,
            intArrayOf(white(0.16f * strength), white(0.04f * strength), white(0f)),
            floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP,
        )
}
