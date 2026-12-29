package com.example.expressivelauncher.ai

import androidx.compose.runtime.Immutable

/**
 * 15 эмоциональных состояний персонажа Kumo.
 * Каждое состояние имеет уникальную геометрию корпуса, мимику глаз, век и характер движения.
 */
enum class MascotEmotion(val wireName: String) {
    NEUTRAL("neutral"),
    HAPPY("happy"),
    EXCITED("excited"),
    SAD("sad"),
    ANGRY("angry"),
    ANNOYED("annoyed"),
    SURPRISED("surprised"),
    CONFUSED("confused"),
    EMBARRASSED("embarrassed"),
    CURIOUS("curious"),
    BORED("bored"),
    SLEEPY("sleepy"),
    FOCUSED("focused"),
    IRONIC("ironic"),
    SCARED("scared"),
    LOVE("love"),
    PROUD("proud"),
    PLAYFUL("playful"),
    CALM("calm"),
    ;

    companion object {
        fun fromWire(value: String?): MascotEmotion =
            entries.firstOrNull { it.wireName.equals(value?.trim(), ignoreCase = true) } ?: NEUTRAL
    }
}

enum class MascotGaze(val wireName: String) {
    CENTER("center"),
    UP("up"),
    DOWN("down"),
    LEFT("left"),
    RIGHT("right"),
    INPUT("input"),
    USER("user"),
    AWAY("away"),
    ;

    companion object {
        fun fromWire(value: String?): MascotGaze =
            entries.firstOrNull { it.wireName.equals(value?.trim(), ignoreCase = true) } ?: USER
    }
}

enum class MascotGesture(val wireName: String) {
    NONE("none"),
    NOD("nod"),
    SHAKE("shake"),
    BOUNCE("bounce"),
    SPIN("spin"),
    SHIVER("shiver"),
    YAWN("yawn"),
    TILT("tilt"),
    WINK("wink"),
    CELEBRATE("celebrate"),
    ;

    companion object {
        fun fromWire(value: String?): MascotGesture =
            entries.firstOrNull { it.wireName.equals(value?.trim(), ignoreCase = true) } ?: NONE
    }
}

enum class MascotActivity {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING,
    SUCCESS,
    ERROR,
}

/** Структурированная эмоциональная команда от модели (или локальной реакции). */
@Immutable
data class MascotExpression(
    val emotion: MascotEmotion = MascotEmotion.NEUTRAL,
    val intensity: Float = 0.6f,
    val gaze: MascotGaze = MascotGaze.USER,
    val gesture: MascotGesture = MascotGesture.NONE,
    val seq: Int = 0,
)

/**
 * Полная процедурная поза персонажа для плавной spring-интерполяции между эмоциями.
 */
@Immutable
data class EmotionPose(
    /** Выбор целевой формы морфинга корпуса: 0 = 12-зубчатое печенье, 1 = острая звезда, 2 = мягкий пухлый круг, 3 = 8-лепестковый цветок. */
    val morphShape: Int = 0,
    val morphWeight: Float = 0f,
    val scaleX: Float = 1f,
    val scaleY: Float = 1f,
    val bodyTiltDeg: Float = 0f,
    val leftEyeScaleX: Float = 1f,
    val leftEyeScaleY: Float = 1f,
    val rightEyeScaleX: Float = 1f,
    val rightEyeScaleY: Float = 1f,
    /** Наклон глаз в градусах (как в Rectangle 7/8.svg — 8°). */
    val leftEyeTiltDeg: Float = 8f,
    val rightEyeTiltDeg: Float = 8f,
    /** Верхние веки (0 — открыты, 0.85 — почти закрыты). */
    val leftUpperLid: Float = 0f,
    val rightUpperLid: Float = 0f,
    /** Угол верхнего века: >0 — игровая злость (\ /), <0 — грусть/тревога (/ \). */
    val upperLidAngleDeg: Float = 0f,
    /** Румянец (для смущения, влюблённости и радости). */
    val blushAlpha: Float = 0f,
    /** Искры восторга вокруг корпуса. */
    val sparkleAlpha: Float = 0f,
    /** Сердечки вокруг корпуса (для влюблённости). */
    val heartAlpha: Float = 0f,
    /** Лёгкий сдвиг оттенка корпуса в градусах HCT для эмоциональной окраски. */
    val hueShiftDeg: Float = 0f,
    /** Коэффициент дрожи/вибрации (для игривой злости или испуга). */
    val tremor: Float = 0f,
    /** Амплитуда дыхания. */
    val breathAmp: Float = 0.024f,
)

fun poseFor(emotion: MascotEmotion, rawIntensity: Float): EmotionPose {
    val k = rawIntensity.coerceIn(0.15f, 1f)
    fun mix(neutral: Float, full: Float): Float = neutral + (full - neutral) * k
    return when (emotion) {
        MascotEmotion.NEUTRAL -> EmotionPose(
            morphShape = 0, morphWeight = 0f,
            scaleX = 1f, scaleY = 1f, bodyTiltDeg = 0f,
            leftEyeTiltDeg = 8f, rightEyeTiltDeg = 8f,
            breathAmp = 0.024f,
        )
        // Чистые фирменные глаза-капсулы без полукругов: живая мимика размером, наклоном, формой корпуса и блеском!
        MascotEmotion.HAPPY -> EmotionPose(
            morphShape = 3, morphWeight = mix(0.08f, 0.34f),
            scaleX = mix(1f, 1.07f), scaleY = mix(1f, 0.94f),
            bodyTiltDeg = mix(0f, -5.5f),
            leftEyeScaleX = mix(1f, 1.12f), leftEyeScaleY = mix(1f, 1.06f),
            rightEyeScaleX = mix(1f, 1.12f), rightEyeScaleY = mix(1f, 1.06f),
            leftEyeTiltDeg = 5f, rightEyeTiltDeg = 5f,
            blushAlpha = mix(0.16f, 0.42f),
            sparkleAlpha = mix(0.12f, 0.36f),
            hueShiftDeg = mix(0f, 12f),
            breathAmp = 0.036f,
        )
        MascotEmotion.EXCITED -> EmotionPose(
            morphShape = 1, morphWeight = mix(0.18f, 0.56f),
            scaleX = mix(1f, 1.09f), scaleY = mix(1f, 1.07f),
            bodyTiltDeg = mix(0f, -7.5f),
            leftEyeScaleX = mix(1f, 1.22f), leftEyeScaleY = mix(1f, 1.20f),
            rightEyeScaleX = mix(1f, 1.22f), rightEyeScaleY = mix(1f, 1.20f),
            leftEyeTiltDeg = 4f, rightEyeTiltDeg = 4f,
            blushAlpha = mix(0.18f, 0.46f),
            sparkleAlpha = mix(0.38f, 1.0f),
            hueShiftDeg = mix(0f, 22f),
            breathAmp = 0.044f,
        )
        MascotEmotion.SAD -> EmotionPose(
            morphShape = 2, morphWeight = mix(0.18f, 0.55f),
            scaleX = mix(1f, 1.06f), scaleY = mix(1f, 0.91f),
            bodyTiltDeg = mix(0f, 6f),
            leftEyeScaleX = 0.96f, leftEyeScaleY = mix(1f, 0.86f),
            rightEyeScaleX = 0.96f, rightEyeScaleY = mix(1f, 0.86f),
            leftEyeTiltDeg = 4f, rightEyeTiltDeg = 12f,
            leftUpperLid = mix(0.16f, 0.42f), rightUpperLid = mix(0.16f, 0.42f),
            upperLidAngleDeg = mix(-10f, -24f),
            hueShiftDeg = mix(0f, -18f),
            breathAmp = 0.016f,
        )
        MascotEmotion.ANGRY -> EmotionPose(
            morphShape = 1, morphWeight = mix(0.32f, 0.82f),
            scaleX = mix(1f, 1.07f), scaleY = mix(1f, 0.94f),
            bodyTiltDeg = mix(0f, -4f),
            leftEyeScaleX = 1.04f, leftEyeScaleY = mix(1f, 0.82f),
            rightEyeScaleX = 1.04f, rightEyeScaleY = mix(1f, 0.82f),
            leftEyeTiltDeg = 12f, rightEyeTiltDeg = 2f,
            leftUpperLid = mix(0.26f, 0.52f), rightUpperLid = mix(0.26f, 0.52f),
            upperLidAngleDeg = mix(14f, 28f),
            hueShiftDeg = mix(0f, -32f),
            tremor = mix(0.16f, 0.50f),
            breathAmp = 0.038f,
        )
        MascotEmotion.ANNOYED -> EmotionPose(
            morphShape = 1, morphWeight = mix(0.15f, 0.44f),
            scaleX = 1.03f, scaleY = 0.96f,
            bodyTiltDeg = mix(0f, 5f),
            leftEyeScaleX = 1.02f, leftEyeScaleY = mix(1f, 0.76f),
            rightEyeScaleX = 1.02f, rightEyeScaleY = mix(1f, 0.82f),
            leftEyeTiltDeg = 9f, rightEyeTiltDeg = 6f,
            leftUpperLid = mix(0.26f, 0.50f), rightUpperLid = mix(0.20f, 0.40f),
            upperLidAngleDeg = mix(7f, 16f),
            hueShiftDeg = mix(0f, -16f),
            breathAmp = 0.019f,
        )
        MascotEmotion.SURPRISED -> EmotionPose(
            morphShape = 2, morphWeight = mix(0.22f, 0.65f),
            scaleX = mix(1f, 0.94f), scaleY = mix(1f, 1.13f),
            bodyTiltDeg = 0f,
            leftEyeScaleX = mix(1f, 1.26f), leftEyeScaleY = mix(1f, 1.28f),
            rightEyeScaleX = mix(1f, 1.26f), rightEyeScaleY = mix(1f, 1.28f),
            leftEyeTiltDeg = 4f, rightEyeTiltDeg = 4f,
            sparkleAlpha = mix(0.15f, 0.52f),
            breathAmp = 0.028f,
        )
        MascotEmotion.CONFUSED -> EmotionPose(
            morphShape = 3, morphWeight = mix(0.16f, 0.46f),
            scaleX = 1f, scaleY = 1f,
            bodyTiltDeg = mix(5f, 13f),
            leftEyeScaleX = 1.14f, leftEyeScaleY = 1.14f,
            rightEyeScaleX = 0.88f, rightEyeScaleY = 0.78f,
            leftEyeTiltDeg = 4f, rightEyeTiltDeg = 13f,
            leftUpperLid = 0f, rightUpperLid = mix(0.16f, 0.34f),
            upperLidAngleDeg = -8f,
            breathAmp = 0.022f,
        )
        // Чистое смущение без артефактов на краях глаз
        MascotEmotion.EMBARRASSED -> EmotionPose(
            morphShape = 2, morphWeight = mix(0.18f, 0.48f),
            scaleX = mix(1f, 1.05f), scaleY = mix(1f, 0.93f),
            bodyTiltDeg = mix(4f, 9.5f),
            leftEyeScaleX = 0.92f, leftEyeScaleY = mix(0.92f, 0.78f),
            rightEyeScaleX = 0.92f, rightEyeScaleY = mix(0.92f, 0.78f),
            leftEyeTiltDeg = 6f, rightEyeTiltDeg = 10f,
            blushAlpha = mix(0.45f, 0.85f),
            hueShiftDeg = mix(0f, 16f),
            breathAmp = 0.030f,
        )
        MascotEmotion.CURIOUS -> EmotionPose(
            morphShape = 3, morphWeight = mix(0.12f, 0.38f),
            scaleX = 0.97f, scaleY = 1.06f,
            bodyTiltDeg = mix(-6f, -13.5f),
            leftEyeScaleX = 1.14f, leftEyeScaleY = 1.18f,
            rightEyeScaleX = 0.96f, rightEyeScaleY = 1.00f,
            leftEyeTiltDeg = 5f, rightEyeTiltDeg = 10f,
            breathAmp = 0.028f,
        )
        MascotEmotion.BORED -> EmotionPose(
            morphShape = 2, morphWeight = mix(0.16f, 0.42f),
            scaleX = mix(1f, 1.06f), scaleY = mix(1f, 0.93f),
            bodyTiltDeg = mix(2.5f, 6f),
            leftEyeScaleX = 1f, leftEyeScaleY = 0.92f,
            rightEyeScaleX = 1f, rightEyeScaleY = 0.92f,
            leftUpperLid = mix(0.32f, 0.56f), rightUpperLid = mix(0.32f, 0.56f),
            upperLidAngleDeg = 0f,
            breathAmp = 0.015f,
        )
        MascotEmotion.SLEEPY -> EmotionPose(
            morphShape = 2, morphWeight = mix(0.24f, 0.62f),
            scaleX = mix(1f, 1.07f), scaleY = mix(1f, 0.91f),
            bodyTiltDeg = mix(3.5f, 8f),
            leftEyeScaleX = 1f, leftEyeScaleY = 0.82f,
            rightEyeScaleX = 1f, rightEyeScaleY = 0.82f,
            leftUpperLid = mix(0.48f, 0.74f), rightUpperLid = mix(0.48f, 0.74f),
            upperLidAngleDeg = -4f,
            hueShiftDeg = mix(0f, -14f),
            breathAmp = 0.038f,
        )
        MascotEmotion.FOCUSED -> EmotionPose(
            morphShape = 3, morphWeight = mix(0.18f, 0.48f),
            scaleX = 0.98f, scaleY = 1.03f,
            bodyTiltDeg = -2.5f,
            leftEyeScaleX = 0.96f, leftEyeScaleY = 0.88f,
            rightEyeScaleX = 0.96f, rightEyeScaleY = 0.88f,
            leftUpperLid = mix(0.14f, 0.28f), rightUpperLid = mix(0.14f, 0.28f),
            upperLidAngleDeg = 6f,
            breathAmp = 0.019f,
        )
        MascotEmotion.IRONIC -> EmotionPose(
            morphShape = 0, morphWeight = 0f,
            scaleX = 1.03f, scaleY = 0.98f,
            bodyTiltDeg = mix(-4f, -9.5f),
            leftEyeScaleX = 1.06f, leftEyeScaleY = 0.78f,
            rightEyeScaleX = 1.06f, rightEyeScaleY = 1.08f,
            leftEyeTiltDeg = 10f, rightEyeTiltDeg = 6f,
            leftUpperLid = mix(0.28f, 0.48f), rightUpperLid = 0f,
            breathAmp = 0.022f,
        )
        MascotEmotion.SCARED -> EmotionPose(
            morphShape = 2, morphWeight = mix(0.20f, 0.54f),
            scaleX = mix(1f, 0.92f), scaleY = mix(1f, 1.10f),
            bodyTiltDeg = 0f,
            leftEyeScaleX = mix(1f, 0.86f), leftEyeScaleY = mix(1f, 1.24f),
            rightEyeScaleX = mix(1f, 0.86f), rightEyeScaleY = mix(1f, 1.24f),
            leftEyeTiltDeg = 3f, rightEyeTiltDeg = 12f,
            leftUpperLid = mix(0.08f, 0.20f), rightUpperLid = mix(0.08f, 0.20f),
            upperLidAngleDeg = mix(-10f, -22f),
            tremor = mix(0.22f, 0.65f),
            breathAmp = 0.034f,
        )
        MascotEmotion.LOVE -> EmotionPose(
            morphShape = 2, morphWeight = mix(0.22f, 0.52f),
            scaleX = mix(1f, 1.07f), scaleY = mix(1f, 0.95f),
            bodyTiltDeg = mix(-3f, -7.5f),
            leftEyeScaleX = mix(1f, 1.18f), leftEyeScaleY = mix(1f, 1.14f),
            rightEyeScaleX = mix(1f, 1.18f), rightEyeScaleY = mix(1f, 1.14f),
            leftEyeTiltDeg = 5f, rightEyeTiltDeg = 5f,
            blushAlpha = mix(0.42f, 0.78f),
            sparkleAlpha = mix(0.18f, 0.45f),
            heartAlpha = mix(0.45f, 1.0f),
            hueShiftDeg = mix(0f, 18f),
            breathAmp = 0.034f,
        )
        MascotEmotion.PROUD -> EmotionPose(
            morphShape = 1, morphWeight = mix(0.10f, 0.30f),
            scaleX = mix(1f, 1.05f), scaleY = mix(1f, 1.08f),
            bodyTiltDeg = mix(-3f, -6.5f),
            leftEyeScaleX = 1.08f, leftEyeScaleY = 1.04f,
            rightEyeScaleX = 1.08f, rightEyeScaleY = 1.04f,
            leftEyeTiltDeg = 5f, rightEyeTiltDeg = 5f,
            sparkleAlpha = mix(0.32f, 0.82f),
            hueShiftDeg = mix(0f, 14f),
            breathAmp = 0.032f,
        )
        MascotEmotion.PLAYFUL -> EmotionPose(
            morphShape = 3, morphWeight = mix(0.14f, 0.36f),
            scaleX = mix(1f, 1.05f), scaleY = mix(1f, 1.03f),
            bodyTiltDeg = mix(-5f, -10.5f),
            leftEyeScaleX = 1.14f, leftEyeScaleY = 1.14f,
            rightEyeScaleX = 1.16f, rightEyeScaleY = 0.24f,
            leftEyeTiltDeg = 5f, rightEyeTiltDeg = 6f,
            blushAlpha = mix(0.16f, 0.36f),
            sparkleAlpha = mix(0.12f, 0.32f),
            hueShiftDeg = mix(0f, 10f),
            breathAmp = 0.034f,
        )
        MascotEmotion.CALM -> EmotionPose(
            morphShape = 2, morphWeight = mix(0.22f, 0.50f),
            scaleX = mix(1f, 1.05f), scaleY = mix(1f, 0.95f),
            bodyTiltDeg = mix(0f, 3.5f),
            leftEyeScaleX = 1.04f, leftEyeScaleY = mix(0.84f, 0.56f),
            rightEyeScaleX = 1.04f, rightEyeScaleY = mix(0.84f, 0.56f),
            leftEyeTiltDeg = 7f, rightEyeTiltDeg = 7f,
            hueShiftDeg = mix(0f, 6f),
            breathAmp = 0.034f,
        )
    }
}
