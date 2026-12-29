package com.example.expressivelauncher.ui.assistant

import kotlin.math.PI
import kotlin.math.sin

/** Pure geometry for the launcher's Kumo animation, shared with the host-side regression tests. */
internal object KumoMotion {
    private const val DegreesPerTurn = 360f
    private val RadiansPerDegree = (PI / 180).toFloat()

    // The animation clock resets after one turn. Integral harmonics match value and velocity at that seam.
    fun thinkingGaze(phase: Float): Float = sin(phase) * 0.31f + sin(2f * phase) * 0.08f

    fun thinkingTilt(phase: Float): Float = sin(phase) * 6f + sin(2f * phase) * 1.3f

    fun speakingTilt(phase: Float): Float = sin(2f * phase) * 2.8f

    fun sparklePulse(phase: Float, index: Int): Float = 0.55f + 0.45f * sin(3f * phase + index * 2.1f)

    // Echoes follow the body through a full spin, without wrapping at a fractional rotation.
    fun echoGestureTilt(angle: Float): Float = sin(angle * RadiansPerDegree) * 12f

    fun neutralTurn(angle: Float): Float = (angle + 180f).mod(DegreesPerTurn) - 180f

    data class HeroTarget(val centerY: Float, val scale: Float)

    fun heroTarget(height: Float, width: Float, topInset: Float, reservedBelow: Float, nominalSize: Float): HeroTarget {
        val top = topInset.coerceIn(0f, height)
        val bottom = (height - reservedBelow).coerceIn(top, height)
        val size = minOf(nominalSize, width.coerceAtLeast(0f), bottom - top)
        return HeroTarget(centerY = bottom - size / 2f, scale = size / nominalSize)
    }
}
