package com.example.expressivelauncher.ui.motion

import android.app.Activity
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.FrameMetrics
import android.view.Window
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animate
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.example.expressivelauncher.ui.Fx
import com.example.expressivelauncher.ui.theme.tunedDamping
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Насколько богатыми сейчас можно делать эффекты. Решает [AdaptiveMotion] по реальной нагрузке кадров. */
enum class MotionLevel { Full, Reduced, Minimal }

/**
 * Адаптивная плавность. Слушает метрики настоящих кадров окна (только когда что-то рисуется, лишних
 * кадров не просит) и считает долю кадров, не уложившихся в период обновления экрана. При просадках
 * упрощает эффекты (сначала размытие, потом всю графику), при стабильной работе возвращает всё обратно.
 */
object AdaptiveMotion {
    private const val WINDOW = 90
    private val handler = Handler(Looper.getMainLooper())
    private val recent = BooleanArray(WINDOW)
    private var cursor = 0
    private var filled = 0
    private var calmFrames = 0
    private var lastChangeMs = 0L
    private var attached: Window? = null

    /** Пользователь включает адаптивную плавность в настройках. */
    var enabled by mutableStateOf(false)

    var level by mutableStateOf(MotionLevel.Full)
        private set

    /** Частота обновления активного экрана, Гц (60, 90, 120, 144…). */
    var refreshHz by mutableFloatStateOf(60f)
        private set

    private var periodNs = 16_666_667L

    private val listener = Window.OnFrameMetricsAvailableListener { _, metrics, _ ->
        val total = metrics.getMetric(FrameMetrics.TOTAL_DURATION)
        val deadline = if (Build.VERSION.SDK_INT >= 31) metrics.getMetric(FrameMetrics.DEADLINE) else periodNs
        val budget = if (deadline > 0) deadline else periodNs
        if (enabled && total > 0 && metrics.getMetric(FrameMetrics.FIRST_DRAW_FRAME) == 0L) record(total > budget + budget / 20)
    }

    fun init(context: Context) {
        enabled = context.getSharedPreferences("motion", Context.MODE_PRIVATE).getBoolean("adaptive", false)
    }

    private var listenerAttached = false

    fun setEnabled(context: Context, value: Boolean) {
        enabled = value
        context.getSharedPreferences("motion", Context.MODE_PRIVATE).edit().putBoolean("adaptive", value).apply()
        if (!value) {
            level = MotionLevel.Full
            reset()
            attached?.let {
                if (listenerAttached) {
                    runCatching { it.removeOnFrameMetricsAvailableListener(listener) }
                    listenerAttached = false
                }
            }
        } else {
            attached?.let {
                if (!listenerAttached) {
                    runCatching {
                        it.addOnFrameMetricsAvailableListener(listener, handler)
                        listenerAttached = true
                    }
                }
            }
        }
    }

    fun attach(activity: Activity) {
        val window = activity.window
        if (attached === window) {
            if (enabled && !listenerAttached) {
                runCatching {
                    window.addOnFrameMetricsAvailableListener(listener, handler)
                    listenerAttached = true
                }
            }
            return
        }
        detach()
        runCatching {
            val display = if (Build.VERSION.SDK_INT >= 30) activity.display else {
                @Suppress("DEPRECATION")
                activity.windowManager.defaultDisplay
            }
            val hz = display?.refreshRate ?: 60f
            if (hz >= 30f) {
                refreshHz = hz
                periodNs = (1_000_000_000L / hz).toLong()
            }
            attached = window
            if (enabled) {
                window.addOnFrameMetricsAvailableListener(listener, handler)
                listenerAttached = true
            }
        }
    }

    fun detach() {
        if (listenerAttached) {
            attached?.let { runCatching { it.removeOnFrameMetricsAvailableListener(listener) } }
            listenerAttached = false
        }
        attached = null
        reset()
        level = MotionLevel.Full
    }

    private fun reset() {
        cursor = 0
        filled = 0
        calmFrames = 0
        recent.fill(false)
    }

    private fun record(janky: Boolean) {
        recent[cursor] = janky
        cursor = (cursor + 1) % WINDOW
        if (filled < WINDOW) filled++
        if (!enabled || filled < 45) return
        var bad = 0
        for (i in 0 until filled) if (recent[i]) bad++
        val ratio = bad.toFloat() / filled
        val now = android.os.SystemClock.uptimeMillis()
        val target = when {
            ratio >= 0.34f -> MotionLevel.Minimal
            ratio >= 0.16f -> MotionLevel.Reduced
            else -> MotionLevel.Full
        }
        if (target.ordinal > level.ordinal) {
            // Ухудшаем быстро, но не чаще раза в 2 секунды
            if (now - lastChangeMs > 2_000) {
                level = target
                lastChangeMs = now
                calmFrames = 0
            }
        } else if (target.ordinal < level.ordinal) {
            // Улучшаем осторожно: нужна долгая спокойная серия, иначе эффекты будут мигать
            calmFrames++
            if (calmFrames > 240 && now - lastChangeMs > 12_000) {
                level = MotionLevel.entries[level.ordinal - 1]
                lastChangeMs = now
                calmFrames = 0
                reset()
            }
        } else {
            calmFrames = 0
        }
    }
}

/**
 * Единая физика и кривые для всех компонентов. Пружины и кривые берутся отсюда, поэтому один и тот же
 * ползунок «Скорость/Упругость» и один и тот же уровень адаптации действуют и на запуск приложений,
 * и на панель задач, и на боковую панель, и на плавающие виджеты.
 */
object Motion {
    val EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    val EmphasizedAccelerate = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)
    val Standard = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    enum class Role { Press, Spatial, Expressive, Effects }

    fun spring(fx: Fx, role: Role = Role.Spatial): SpringSpec<Float> {
        val (stiffness, damping) = when (role) {
            Role.Press -> 900f to 0.72f
            Role.Spatial -> 420f to 0.82f
            Role.Expressive -> 260f to 0.64f
            Role.Effects -> 1500f to 1f
        }
        return SpringSpec(
            dampingRatio = if (role == Role.Effects) 1f else tunedDamping(damping, fx.bounce),
            stiffness = stiffness * fx.speed.coerceIn(0.5f, 4f),
            visibilityThreshold = 0.001f,
        )
    }

    /** Длительность «лёгких» анимаций с учётом скорости и уровня адаптации. */
    fun durationMs(fx: Fx, baseMs: Int): Int {
        val level = if (AdaptiveMotion.enabled) AdaptiveMotion.level else MotionLevel.Full
        val k = when (level) {
            MotionLevel.Full -> 1f
            MotionLevel.Reduced -> 0.8f
            MotionLevel.Minimal -> 0.55f
        }
        return (baseMs * k / fx.speed.coerceIn(0.5f, 4f)).toInt().coerceAtLeast(60)
    }

    /** Нужны ли сложные эффекты (размытие, морфинг теней, блики) прямо сейчас. */
    fun richEffects(fx: Fx): Boolean =
        !fx.lite && (!AdaptiveMotion.enabled || AdaptiveMotion.level == MotionLevel.Full)
}

/**
 * Прогресс перехода, который ведёт палец и потом сам доезжает пружиной. Прерывается в любой момент
 * (новое касание останавливает пружину ровно там, где она была, без скачка) и продолжается с учётом
 * скорости пальца.
 */
class GestureDriver internal constructor(private val scope: CoroutineScope, initial: Float) {
    var progress by mutableFloatStateOf(initial)
        private set
    private var job: Job? = null

    /** Палец лёг на экран: останавливаем доводку и берём управление с текущего значения. */
    fun begin() {
        job?.cancel()
    }

    fun dragTo(value: Float) {
        progress = value.coerceIn(0f, 1f)
    }

    fun dragBy(delta: Float) = dragTo(progress + delta)

    /** Палец отпущен: [velocity] в долях прогресса за секунду. Конечная точка выбирается по порогу и скорости. */
    fun release(velocity: Float, spec: SpringSpec<Float>, threshold: Float = 0.5f, flingVelocity: Float = 1.6f) {
        val target = when {
            velocity > flingVelocity -> 1f
            velocity < -flingVelocity -> 0f
            progress >= threshold -> 1f
            else -> 0f
        }
        animateTo(target, spec, velocity)
    }

    fun animateTo(target: Float, spec: SpringSpec<Float>, velocity: Float = 0f) {
        job?.cancel()
        job = scope.launch {
            animate(progress, target, velocity, spec) { value, _ -> progress = value.coerceIn(-0.04f, 1.04f) }
            progress = target
        }
    }

    fun snapTo(value: Float) {
        job?.cancel()
        progress = value
    }
}

@Composable
fun rememberGestureDriver(initial: Float = 0f): GestureDriver {
    val scope = rememberCoroutineScope()
    return remember(scope) { GestureDriver(scope, initial) }
}
