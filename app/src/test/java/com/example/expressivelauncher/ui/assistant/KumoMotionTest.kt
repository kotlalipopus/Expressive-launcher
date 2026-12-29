package com.example.expressivelauncher.ui.assistant

import kotlin.math.PI
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KumoMotionTest {
    @Test
    fun orbitEndsWithTheSamePoseAndVelocity() {
        val end = (2 * PI).toFloat()
        val step = 0.001f
        val channels = listOf<(Float) -> Float>(
            KumoMotion::thinkingGaze,
            KumoMotion::thinkingTilt,
            KumoMotion::speakingTilt,
            { KumoMotion.sparklePulse(it, 0) },
            { KumoMotion.sparklePulse(it, 1) },
            { KumoMotion.sparklePulse(it, 2) },
        )
        for (sample in channels) {
            assertEquals(sample(0f), sample(end), 0.0001f)
            val velocityBefore = (sample(end) - sample(end - step)) / step
            val velocityAfter = (sample(step) - sample(0f)) / step
            assertEquals(velocityBefore, velocityAfter, 0.02f)
            assertTrue(abs(sample(0.73f) - sample(0f)) > 0.02f)
        }
    }

    @Test
    fun spinCanWrapWithoutTeleportingEchoes() {
        assertEquals(-10f, KumoMotion.neutralTurn(350f), 0.001f)
        assertEquals(0f, KumoMotion.neutralTurn(360f), 0.001f)
        assertEquals(KumoMotion.echoGestureTilt(-10f), KumoMotion.echoGestureTilt(350f), 0.0001f)
        assertEquals(KumoMotion.echoGestureTilt(0f), KumoMotion.echoGestureTilt(360f), 0.0001f)
    }

    @Test
    fun normalViewportKeepsTheOriginalSizeAndGap() {
        val target = KumoMotion.heroTarget(800f, 400f, 24f, 155f, 106f)
        assertEquals(592f, target.centerY, 0.001f)
        assertEquals(1f, target.scale, 0.001f)
    }

    @Test
    fun shortViewportDoesNotHideTheMascotUnderTheKeyboardOrStatusBar() {
        val target = KumoMotion.heroTarget(360f, 600f, 24f, 280f, 106f)
        val halfHeight = 53f * target.scale
        assertEquals(24f, target.centerY - halfHeight, 0.001f)
        assertEquals(80f, target.centerY + halfHeight, 0.001f)
        val fullyObscured = KumoMotion.heroTarget(360f, 600f, 24f, 350f, 106f)
        assertEquals(24f, fullyObscured.centerY, 0.001f)
        assertEquals(0f, fullyObscured.scale, 0.001f)
    }
}
