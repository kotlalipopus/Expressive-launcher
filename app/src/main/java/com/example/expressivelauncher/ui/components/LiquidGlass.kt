package com.example.expressivelauncher.ui.components

import io.github.fletchmckee.liquid.liquid

import androidx.compose.ui.graphics.graphicsLayer

import androidx.compose.foundation.gestures.awaitFirstDown

import androidx.compose.foundation.gestures.awaitEachGesture

import android.app.WallpaperManager
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSimple
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChangedIgnoreConsumed
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.expressivelauncher.ui.LocalSettings
import com.example.expressivelauncher.ui.theme.LocalThemeSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Размытые обои для стекла. Размываются ОДИН раз в фоновом потоке (при смене обоев, размера экрана или силы
 * размытия) и кэшируются аппаратным растром. Каждая стеклянная панель рисует свой кусок этого растра со смещением
 * по своей позиции на экране: на кадре нет ни одного прохода размытия и ни одной записи слоя.
 *
 * Раньше каждая панель размывала RenderEffect'ом и обои, и снимок всего стола, который ради этого каждый кадр
 * записывался в отдельный слой: в трассе ~4000 проходов размытия за 16 секунд листания.
 */
object WallpaperBlur {
    /** Готовый размытый растр и его геометрия; null — ещё не готов или стекло не используется. */
    class Frame(
        val image: ImageBitmap,
        /** Сколько пикселей растра на пиксель экрана. */
        val scale: Float,
        /** Ширина обоев в пикселях экрана: шире экрана, если обои листаются вместе со страницами. */
        val wallWidth: Float,
    ) {
        // Draws are recorded serially on the UI thread, with uniforms copied into the display list.
        internal val iconLens by lazy(LazyThreadSafetyMode.NONE) {
            if (Build.VERSION.SDK_INT >= 33) IconLens(this) else null
        }
    }

    var frame by mutableStateOf<Frame?>(null)
        private set

    /**
     * Почти чёткие обои в половинном разрешении — то, что видно сквозь жидкое стекло (Liquid Glass).
     * null — картинки обоев нет (живые обои или нет доступа): стекло тогда прозрачное, без подделки
     * из цветов обоев, а толщину стекла выдают кромка и блики.
     */
    var clear by mutableStateOf<Frame?>(null)
        private set

    /** Положение обоев при листании страниц, 0..1: стекло сдвигает свой кусок так же, как система сдвигает обои. */
    var parallax by mutableFloatStateOf(0f)

    /** Ключ сборки, которая идёт сейчас или уже готова: повторный запрос того же ничего не запускает. */
    private var wantedFor: String? = null
    private var retrySystemAt = Long.MAX_VALUE

    internal fun systemReadDue(): Boolean =
        android.os.SystemClock.elapsedRealtime() >= retrySystemAt
    private var job: kotlinx.coroutines.Job? = null

    /**
     * Сборка живёт в своей области, а не в эффекте Compose. Раньше её отменял перезапуск эффекта (смена обоев
     * перезапускает все эффекты стекла разом), а новый запрос в этот момент отбрасывался как «уже собирается»:
     * стекло и фон под меню навсегда оставались со старыми обоями.
     */
    private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.Main.immediate)

    private var hasClearBuilt = false
    @Volatile private var needsReensure = false

    /** Во сколько раз обои уменьшаются перед размытием: 6x достаточно для гладкого блюра и вдвое легче по ОЗУ. */
    private const val DOWNSCALE = 6

    fun ensure(context: Context, screen: IntSize, strength: Float, needClear: Boolean = false) {
        if (screen.width < 2 || screen.height < 2) return
        val key = "${WallpaperGlass.key}|${CustomWallpaper.active}|${CustomWallpaper.version}|${screen.width}x${screen.height}|${(strength * 4).roundToInt()}"
        if (key == wantedFor && (!needClear || hasClearBuilt)) return
        val wantClear = needClear || (key == wantedFor && hasClearBuilt)
        // Новые параметры важнее: прежняя сборка отменяется, собирается по последним
        wantedFor = key
        hasClearBuilt = wantClear
        needsReensure = false
        job?.cancel()
        val app = context.applicationContext
        retrySystemAt = Long.MAX_VALUE
        job = scope.launch {
            var missedImage = false
            val built = withContext(Dispatchers.Default) {
                runCatching { build(app, screen, strength, wantClear) { missedImage = true } }
                    .onFailure { android.util.Log.w("LiquidGlass", "wallpaper blur failed", it) }
                    .getOrNull()
            }
            if (wantedFor != key) return@launch
            // No polling. Recheck a failed read only on a later return to the launcher.
            if (missedImage || built == null) retrySystemAt = android.os.SystemClock.elapsedRealtime() + 30_000L
            if (built != null) {
                frame = built.first
                clear = built.second
            } else {
                wantedFor = null
                hasClearBuilt = false
            }
        }
    }

    private suspend fun build(
        context: Context, screen: IntSize, strength: Float, needClear: Boolean, onMiss: () -> Unit,
    ): Pair<Frame, Frame?> {
        val wm = WallpaperManager.getInstance(context)
        // Картинку обоев система отдаёт только с доступом ко всем файлам и только у статичных обоев.
        // У живых обоев её нет: тогда стекло видит размытый градиент из цветов обоев
        // Свои обои лаунчера важнее системных: именно их видно под стеклом
        val decodeDiv = if (needClear) CLEAR_DOWNSCALE else DOWNSCALE
        val customBitmap = if (CustomWallpaper.active) {
            CustomWallpaper.decode(
                CustomWallpaper.file(context),
                IntSize(max(1, screen.width / decodeDiv), max(1, screen.height / decodeDiv)),
            )
        } else null
        val custom = customBitmap?.let { android.graphics.drawable.BitmapDrawable(context.resources, it) }
        val drawable = custom ?: if (WallpaperGlass.hasAccess()) {
            readStaticWallpaper(
                isLive = { wm.wallpaperInfo != null },
                onMiss = onMiss,
                read = { wm.drawable?.takeIf { it.intrinsicWidth > 0 && it.intrinsicHeight > 0 } },
            )
        } else null
        val sw: Int
        val sh: Int
        val wallWidth: Float
        val small: Bitmap
        var sharp: Frame? = null
        try {
            if (drawable != null && drawable.intrinsicWidth > 0 && drawable.intrinsicHeight > 0) {
                // Система вписывает обои по высоте экрана; если они уже экрана — по ширине
                var dh = screen.height.toFloat()
                var dw = drawable.intrinsicWidth * dh / drawable.intrinsicHeight
                if (dw < screen.width) {
                    dw = screen.width.toFloat()
                    dh = drawable.intrinsicHeight * dw / drawable.intrinsicWidth
                }
                sw = max(1, (dw / DOWNSCALE).roundToInt())
                sh = max(1, (dh / DOWNSCALE).roundToInt())
                wallWidth = dw
                small = Bitmap.createBitmap(sw, sh, Bitmap.Config.ARGB_8888)
                if (custom != null && !custom.bitmap.hasAlpha()) small.setHasAlpha(false)
                drawable.setBounds(0, 0, sw, sh)
                drawable.draw(Canvas(small))
                if (needClear) {
                    // Для жидкого стекла: половинное разрешение и едва заметное смягчение — сквозь стекло всё видно чётко
                    val cw = max(1, (dw / CLEAR_DOWNSCALE).roundToInt())
                    val ch = max(1, (dh / CLEAR_DOWNSCALE).roundToInt())
                    val clearBitmap = Bitmap.createBitmap(cw, ch, Bitmap.Config.ARGB_8888)
                    if (custom != null && !custom.bitmap.hasAlpha()) clearBitmap.setHasAlpha(false)
                    drawable.setBounds(0, 0, cw, ch)
                    drawable.draw(Canvas(clearBitmap))
                    val soft = (strength * 1.5f).roundToInt().coerceIn(0, 4)
                    if (soft > 0) BoxBlur.blur(clearBitmap, soft)
                    val clearReady = clearBitmap.copy(Bitmap.Config.HARDWARE, false) ?: clearBitmap
                    if (clearReady !== clearBitmap) clearBitmap.recycle()
                    sharp = Frame(clearReady.asImageBitmap(), scale = cw / dw, wallWidth = dw)
                }
            } else {
                sw = max(1, screen.width / DOWNSCALE)
                sh = max(1, screen.height / DOWNSCALE)
                wallWidth = screen.width.toFloat()
                small = Bitmap.createBitmap(sw, sh, Bitmap.Config.ARGB_8888)
                val colors = runCatching { wm.getWallpaperColors(WallpaperManager.FLAG_SYSTEM) }.getOrNull()
                val a = colors?.primaryColor?.toArgb() ?: 0xFF3A4A5A.toInt()
                val b = colors?.secondaryColor?.toArgb() ?: a
                val c = colors?.tertiaryColor?.toArgb() ?: b
                Canvas(small).drawPaint(Paint().apply {
                    shader = LinearGradient(0f, 0f, sw * 0.4f, sh.toFloat(), intArrayOf(b, a, c), null, Shader.TileMode.CLAMP)
                })
            }
        } finally {
            customBitmap?.recycle()
        }
        val radius = (8f * strength).roundToInt().coerceIn(1, 20)
        if (radius > 0) BoxBlur.blur(small, radius)
        val ready = small.copy(Bitmap.Config.HARDWARE, false) ?: small
        if (ready !== small) small.recycle()
        android.util.Log.i("LiquidGlass", "wallpaper blurred: ${sw}x$sh r=$radius clear=$needClear source=${if (drawable != null) "image" else "colors"}")
        return Frame(ready.asImageBitmap(), scale = sw / wallWidth, wallWidth = wallWidth) to sharp
    }

    /** Разрешение обоев под жидким стеклом: половина экрана — чётко, а памяти вчетверо меньше. */
    private const val CLEAR_DOWNSCALE = 2

    fun releaseForBackground() {
        val hadContent = frame != null || clear != null || wantedFor != null
        job?.cancel()
        wantedFor = null
        hasClearBuilt = false
        frame = null
        clear = null
        if (hadContent) needsReensure = true
    }

    internal fun consumeNeedsReensure(): Boolean {
        if (!needsReensure) return false
        needsReensure = false
        return true
    }

    fun invalidate() {
        job?.cancel()
        wantedFor = null
        hasClearBuilt = false
        needsReensure = false
        retrySystemAt = Long.MAX_VALUE
        frame = null
        clear = null
    }
}

// Android may temporarily return no drawable during a wallpaper change or after an update.
// Only retry a missing static image. Never substitute a live wallpaper's preview or default image.
internal suspend fun <T> readStaticWallpaper(
    isLive: () -> Boolean,
    read: () -> T?,
    wait: suspend (Long) -> Unit = { kotlinx.coroutines.delay(it) },
    onMiss: () -> Unit = {},
): T? {
    for (delayMs in longArrayOf(0L, 300L, 1200L)) {
        if (delayMs > 0) wait(delayMs)
        try {
            if (isLive()) return null
            read()?.let { return it }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: SecurityException) {
            return null
        } catch (_: RuntimeException) {
            // The wallpaper service can be restarting. Fall back to the palette after the last try.
        }
    }
    onMiss()
    return null
}

/** Тройное box-размытие (по виду близко к гауссову) в фоновом потоке, на маленьком растре — миллисекунды. */
internal object BoxBlur {
    fun blur(bitmap: Bitmap, radius: Int) {
        val width = bitmap.width
        val height = bitmap.height
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        blurPixels(pixels, width, height, radius)
        bitmap.setPixels(pixels, 0, width, 0, 0, width, height)
    }

    internal fun blurPixels(pixels: IntArray, width: Int, height: Int, radius: Int) {
        val count = 2 * radius + 1
        val average = IntArray(255 * count + 1) { it / count }
        // Pad one scanline with repeated edge pixels, then write averages directly into the image.
        val line = IntArray(max(width, height) + 2 * radius)
        repeat(3) {
            for (row in 0 until height) {
                pixels.copyInto(line, radius, row * width, (row + 1) * width)
                blurLine(line, pixels, row * width, 1, width, radius, average)
            }
            for (column in 0 until width) {
                for (y in 0 until height) line[radius + y] = pixels[column + y * width]
                blurLine(line, pixels, column, width, height, radius, average)
            }
        }
    }

    private fun blurLine(
        line: IntArray, pixels: IntArray, start: Int, stride: Int,
        length: Int, radius: Int, average: IntArray,
    ) {
        line.fill(line[radius], 0, radius)
        line.fill(line[radius + length - 1], radius + length, 2 * radius + length)
        var alpha = 0
        var red = 0
        var green = 0
        var blue = 0
        val diameter = radius * 2
        for (i in 0 until diameter) {
            val color = line[i]
            alpha += color ushr 24
            red += (color ushr 16) and 255
            green += (color ushr 8) and 255
            blue += color and 255
        }
        for (i in 0 until length) {
            val incoming = line[i + diameter]
            alpha += incoming ushr 24
            red += (incoming ushr 16) and 255
            green += (incoming ushr 8) and 255
            blue += incoming and 255
            pixels[start + i * stride] = (average[alpha] shl 24) or (average[red] shl 16) or
                (average[green] shl 8) or average[blue]
            val outgoing = line[i]
            alpha -= outgoing ushr 24
            red -= (outgoing ushr 16) and 255
            green -= (outgoing ushr 8) and 255
            blue -= outgoing and 255
        }
    }
}

@androidx.annotation.RequiresApi(33)
internal fun warmLiquidShader() {
    runCatching { RuntimeShader(LIQUID_AGSL) }
}

@androidx.annotation.RequiresApi(33)
internal fun androidx.compose.ui.draw.CacheDrawScope.panelShader(
    top: Shader?, under: Shader?, rounded: androidx.compose.ui.geometry.RoundRect?, radius: Float,
    fluidity: Float, strength: Float, fill: Color, calm: Boolean = false,
    contextMenu: Boolean = false, overlay: Boolean = false,
    depth: GlassDepth = GlassDepth.STANDARD,
): RuntimeShader {
    val empty = if (top == null || under == null)
        LinearGradient(0f, 0f, 1f, 0f, 0, 0, Shader.TileMode.CLAMP) else null
    return RuntimeShader(LIQUID_AGSL).apply {
        setInputShader("image", top ?: checkNotNull(empty))
        setInputShader("under", under ?: checkNotNull(empty))
        setFloatUniform("size", size.width, size.height)
        setFloatUniform(
            "radii", radius, rounded?.topRightCornerRadius?.x ?: radius,
            rounded?.bottomRightCornerRadius?.x ?: radius, rounded?.bottomLeftCornerRadius?.x ?: radius,
        )
        val half = min(size.width, size.height) / 2f
        // Ползунок текучести хранит 1.5 при 100 %. В центре и на кромке
        // одна сила линзы, с ограничением сдвига по длинной оси.
        val amount = (fluidity / 1.5f).coerceIn(0f, 2f)
        val power = when {
            calm -> 0.17f
            else -> 0.32f
        } * amount
        val reach = min(half * 0.65f, 48.dp.toPx()) * amount
        setFloatUniform("lensStrength",
            min(power, reach / max(1f, size.width * 0.5f)),
            min(power, reach / max(1f, size.height * 0.5f)))
        val band = (if (calm) 22 else 36).dp.toPx()
        setFloatUniform("band", min(band, half * 0.82f).coerceAtLeast(1f))
        val edgeShift = min((if (calm) 8 else 18).dp.toPx(), half * 0.38f)
        setFloatUniform("bendPx", edgeShift * amount)
        // Dock and large folders retain the specular rim without a shaded inner bevel.
        setFloatUniform("edgeShading", if (depth == GlassDepth.HOME_TILE) 0f else 1f)
        setFloatUniform("chroma", if (calm || contextMenu) 0f else 0.04f)
        setFloatUniform("spec", if (contextMenu) 0f else (strength * if (calm) 1.1f else 1f).coerceIn(0f, 1.5f))
        setFloatUniform("overlay", if (overlay) 1f else 0f)
        setFloatUniform("sheen", if (calm) strength else 0f)
        setFloatUniform("useImage", if (top != null) 1f else 0f)
        setFloatUniform("useUnder", if (under != null) 1f else 0f)
        setFloatUniform("tint", fill.red, fill.green, fill.blue, fill.alpha)
    }
}

/**
 * Жидкое стекло (Android 13+, AGSL), как в iOS 26. Сквозь стекло обои видны ЧЁТКО — это не матовая панель.
 *  - выпуклая середина увеличивает фон, плавно возвращаясь к исходному масштабу у граней;
 *  - у кромки фон загибается внутрь по круговому профилю толстого стекла;
 *  - преломление разлагает свет: красный, зелёный и синий сдвинуты по-разному — радужная кромка;
 *  - мягкий свет внутри линзы. Тонкую кромку поверх неё рисует [panelEdge].
 * Без картинки обоев (живые обои) стекло прозрачное: системные обои видны сквозь окно лаунчера как есть,
 * а толщину выдают кромка, лёгкая тень с дальней от света стороны и блики.
 */
private const val LIQUID_AGSL = """
uniform shader image;
uniform float2 size;
uniform float4 radii;
uniform float band;
uniform float bendPx;
uniform float edgeShading;
uniform float2 lensStrength;
uniform float chroma;
uniform float spec;
uniform float useImage;
uniform float4 tint;
uniform shader under;
uniform float useUnder;
uniform float sheen;
uniform float overlay;

// Что под стеклом в точке x: снимок стола поверх обоев (оба премультиплицированные)
half4 back(float2 x) {
    half4 c = image.eval(x);
    if (useUnder > 0.5) c = c + under.eval(x) * (1.0 - c.a);
    return c;
}

half4 main(float2 fc) {
    float2 hb = size * 0.5;
    float2 p = fc - hb;
    float r = p.y < 0.0 ? (p.x < 0.0 ? radii.x : radii.y) : (p.x < 0.0 ? radii.w : radii.z);
    float2 q = abs(p) - hb + r;
    float2 qm = max(q, 0.0);
    float d = min(max(q.x, q.y), 0.0) + length(qm) - r;
    // У прямоугольной линзы спад по каждой оси свой. В центре меняется масштаб,
    // а на границе и смещение, и его производная равны нулю.
    float2 uv = p / max(hb, float2(1.0));
    float2 dome = max(1.0 - uv * uv, float2(0.0));
    float weight = dome.x * dome.y;
    float2 base = fc - p * lensStrength * (weight * weight);
    // В середине нужна только одна выборка уже преломлённого фона.
    if (d <= -band) {
        float top0 = clamp(0.5 - p.y / max(size.y, 1.0), 0.0, 1.0);
        float lift = sheen * 0.07 * top0 * top0;
        // Слой поверх своей подложки (карточки, пункты): внутри только мягкий свет, подложка и текст видны
        if (overlay > 0.5) return half4(half3(lift), half(lift));
        if (useImage > 0.5) {
            half4 c = back(base);
            float3 cRgb = float3(c.rgb);
            float cLuma = dot(cRgb, float3(0.2126, 0.7152, 0.0722));
            cRgb = clamp(mix(float3(cLuma), cRgb, 1.10), 0.0, 1.0);
            float ca = float(c.a) * (1.0 - tint.a) + tint.a;
            float oa = clamp(ca + lift, 0.0, 1.0);
            return half4(half3(min(cRgb * (1.0 - tint.a) + tint.rgb * tint.a + lift, float3(oa))), half(oa));
        }
        float oa = clamp(tint.a + lift, 0.0, 1.0);
        return half4(half3(min(tint.rgb * tint.a + lift, float3(oa))), half(oa));
    }
    // Нормаль к кромке — формулой, а не четырьмя лишними расчётами расстояния
    float2 sg = float2(p.x >= 0.0 ? 1.0 : -1.0, p.y >= 0.0 ? 1.0 : -1.0);
    float2 n;
    if (qm.x + qm.y > 0.0) n = normalize(qm) * sg;
    else n = q.x > q.y ? float2(sg.x, 0.0) : float2(0.0, sg.y);
    float t = clamp(1.0 + d / band, 0.0, 1.0);
    float bend = 1.0 - sqrt(max(1.0 - t * t, 0.0));
    float facing = dot(n, float2(-0.7071, -0.7071));
    float3 col;
    float a;
    if (overlay > 0.5) {
        a = bend * max(-facing, 0.0) * 0.25;
        col = float3(0.0);
    } else if (useImage > 0.5) {
        float2 off = -n * bend * bendPx;
        half4 mid = back(base + off);
        float3 img = float3(mid.rgb);
        if (chroma > 0.0 && bend * bendPx > 0.5) {
            img.r = back(base + off * (1.0 + chroma)).r;
            img.b = back(base + off * (1.0 - chroma)).b;
        }
        float luma = dot(img, float3(0.2126, 0.7152, 0.0722));
        img = clamp(mix(float3(luma), img, 1.10 + 0.04 * bend), 0.0, 1.0);
        img *= 1.0 + edgeShading * 0.14 * bend * facing;
        // Картинка в премультиплицированном виде: под стеклом могут быть прозрачные места (живые обои)
        float ia = mid.a;
        a = ia * (1.0 - tint.a) + tint.a;
        col = (img * (1.0 - tint.a) + tint.rgb * tint.a) / max(a, 0.0001);
    } else if (edgeShading < 0.5) {
        a = tint.a;
        col = tint.rgb;
    } else {
        // Light glass without a readable wallpaper needs a translucent edge, not a black bevel.
        float pale = smoothstep(0.65, 0.96, min(tint.r, min(tint.g, tint.b)));
        float shade = bend * max(-facing, 0.0) * (1.0 - 0.92 * pale);
        a = clamp(tint.a + bend * 0.10 + shade * 0.10, 0.0, 1.0);
        col = mix(tint.rgb, float3(0.0), clamp(shade * 0.7, 0.0, 1.0));
    }
    float glow = spec * bend * (0.23 * pow(max(facing, 0.0), 3.0)
        + 0.10 * pow(max(-facing, 0.0), 3.0));
    // Мягкий свет сверху у матовых панелей: стекло «ловит» свет верхней частью
    float top = clamp(0.5 - p.y / max(size.y, 1.0), 0.0, 1.0);
    glow += sheen * 0.07 * top * top;
    if (overlay > 0.5) glow += spec * bend * 0.06 * (0.6 + 0.4 * facing);
    float outA = clamp(a + glow, 0.0, 1.0);
    float3 outC = min(col * a + float3(glow), float3(outA));
    return half4(half3(outC), half(outA));
}
"""

/** Позиция панели в окне: меняется редко, читается при рисовании. */
@Stable
private class GlassPosition {
    var offset by mutableStateOf(Offset.Zero)
    var scale by mutableStateOf(Offset(1f, 1f))
}

/**
 * Поверхность в стиле текущей темы — единая для дока, папок, меню, поиска, виджетов, настроек.
 *  - Liquid Glass: прозрачное жидкое стекло ([LIQUID_AGSL]): чёткие обои с увеличением, преломлением
 *    и градиентной кромкой. Тонировка — едва заметная, только для читаемости.
 *  - Material 3 Expressive: матовая тональная панель на сильно размытых обоях, без бликов.
 *  - Material You Lite: сплошная непрозрачная поверхность, без размытия и полупрозрачности.
 * [overBlur] — под панелью уже размытый слой (открытая папка, меню приложений, настройки) или другое стекло:
 *  обои не подкладываются, видно то, что под панелью.
 * [color] — базовый цвет панели в темах Expressive и Lite; [alpha] — его плотность в Expressive.
 */
enum class GlassDepth { STANDARD, MENU, CONTEXT_MENU, HOME_TILE }

@Composable
fun LiquidSurface(
    shape: Shape,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    alpha: Float = 0.78f,
    overBlur: Boolean = false,
    shadow: Boolean = true,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    /** Касания не проходят сквозь панель к тому, что под ней (как у Surface). */
    blockTouches: Boolean = true,
    /**
     * Матовое стекло для панелей с текстом (меню, плитки, всплывающие окна), как меню в iOS 26: под ним
     * размытые обои и плотнее тонировка, иначе сквозь прозрачное стекло текст сливается со значками под ним.
     */
    frosted: Boolean = false,
    tintAlphaOverride: Float? = null,
    clearTint: Color? = null,
    depth: GlassDepth = GlassDepth.STANDARD,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier
            .liquidGlass(shape, color, alpha, overBlur, shadow, frosted, tintAlphaOverride = tintAlphaOverride, clearTint = clearTint, depth = depth)
            // Содержимое не обрезается: вложенная жидкая кнопка (строка поиска в доке), когда её тянут,
            // выходит за край панели поверх интерфейса. Нажатие обрезается по форме внутри кнопки
            .then(if (blockTouches) Modifier.pointerInput(Unit) { } else Modifier),
        // Как у Surface: содержимое растягивается до размеров панели. Без этого строка поиска прилипала к верху
        // своей «таблетки», а плитки меню выравнивались каждая по-своему
        propagateMinConstraints = true,
    ) {
        CompositionLocalProvider(LocalContentColor provides contentColor) { content() }
    }
}

/**
 * Фон поверхности в стиле темы — то же стекло, что у [LiquidSurface], но модификатором: им становятся
 * секции и карточки настроек, строка поиска меню приложений, карточки онбординга (через [glassEdge]).
 * Содержимое не обрезается — это делает тот, кто вызывает.
 */
@SuppressLint("NewApi") // RuntimeShader используется только под проверкой Build.VERSION.SDK_INT >= 33
@Composable
fun Modifier.liquidGlass(
    shape: Shape,
    color: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    alpha: Float = 0.78f,
    overBlur: Boolean = false,
    shadow: Boolean = true,
    frosted: Boolean = false,
    /** Стекло поверх своей подложки элемента: кромка, преломление у края и блики, а середина прозрачна. */
    overlay: Boolean = false,
    /** Явная плотность тонировки для всплывающих меню iOS 26 поверх стола (чтобы текст всегда читался). */
    tintAlphaOverride: Float? = null,
    clearTint: Color? = null,
    depth: GlassDepth = GlassDepth.STANDARD,
): Modifier {
    val spec = LocalThemeSpec.current
    val fx = com.example.expressivelauncher.ui.LocalFx.current
    val settings = LocalSettings.current
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val glass = spec.glass
    val contextMenu = glass && depth == GlassDepth.CONTEXT_MENU
    val flatMenu = glass && dark && depth == GlassDepth.MENU
    // A flat panel still catches light along the outline. Keep the rim separate from the lens.
    val menuRim = if (flatMenu || contextMenu) Modifier.menuEdge(shape, settings.glassHighlightStrength) else Modifier
    if (flatMenu && LocalBackdrop.current == null) {
        val surface = if (frosted) color else clearTint ?: color
        return then(menuRim).background(surface.copy(alpha = if (fx.lite) 0.96f else tintAlphaOverride ?: 0.84f), shape)
    }
    if (spec.lite || fx.lite) {
        if (overlay) return this
        val fillColor = when {
            spec.lite -> color
            glass -> {
                val baseColor = if (frosted) color else clearTint ?: if (dark) Color(0xFF14161D) else Color(0xFFF6F7FB)
                val baseAlpha = when {
                    frosted -> (tintAlphaOverride ?: 0.96f).coerceAtLeast(0.96f)
                    tintAlphaOverride != null -> tintAlphaOverride.coerceAtLeast(0.44f)
                    else -> (0.46f + settings.glassOpacity * 0.24f).coerceIn(0.46f, 0.68f)
                }
                baseColor.copy(alpha = baseAlpha)
            }
            else -> color.copy(alpha = alpha.coerceAtLeast(0.92f))
        }
        val borderColor = if (glass) {
            val useLightRim = dark
            (if (useLightRim) Color.White else Color.Black).copy(
                alpha = ((if (useLightRim) 0.16f else 0.10f) * settings.glassHighlightStrength).coerceIn(0f, 1f),
            )
        } else Color.Transparent
        return then(menuRim).drawWithCache {
            if (size.width <= 0f || size.height <= 0f) return@drawWithCache onDrawWithContent { drawContent() }
            val outline = shape.createOutline(size, layoutDirection, this)
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = fillColor.toArgb() }
            val strokePx = if (glass) 1.dp.toPx() else 0f
            val rimPaint = if (glass && !flatMenu && !contextMenu) Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = strokePx
                this.color = borderColor.toArgb()
            } else null
            val rounded = (outline as? Outline.Rounded)?.roundRect?.takeIf { it.isSimple }
            val radius = rounded?.topLeftCornerRadius?.x ?: 0f
            val path = if (rounded == null && outline !is Outline.Rectangle) {
                Path().apply { addOutline(outline) }.asAndroidPath()
            } else null
            val inset = strokePx * 0.5f
            val rect = RectF(inset, inset, size.width - inset, size.height - inset)
            val innerRadius = (radius - inset).coerceAtLeast(0f)
            val sx = if (size.width > strokePx) (size.width - strokePx) / size.width else 1f
            val sy = if (size.height > strokePx) (size.height - strokePx) / size.height else 1f
            val cx = size.width * 0.5f
            val cy = size.height * 0.5f
            onDrawWithContent {
                drawIntoCanvas { cv ->
                    val c = cv.nativeCanvas
                    when {
                        path != null -> {
                            c.drawPath(path, fillPaint)
                            rimPaint?.let { p ->
                                val save = c.save()
                                c.scale(sx, sy, cx, cy)
                                c.drawPath(path, p)
                                c.restoreToCount(save)
                            }
                        }
                        rounded != null -> {
                            c.drawRoundRect(0f, 0f, size.width, size.height, radius, radius, fillPaint)
                            rimPaint?.let { c.drawRoundRect(rect, innerRadius, innerRadius, it) }
                        }
                        else -> {
                            c.drawRect(0f, 0f, size.width, size.height, fillPaint)
                            rimPaint?.let { c.drawRect(rect, it) }
                        }
                    }
                }
                drawContent()
            }
        }
    }
    val overHome = LocalBackdrop.current != null
    // Свои статичные обои читаем напрямую с полным профилем линзы. У экрана блокировки,
    // библиотеки приложений и размытого меню собственные источники — оставляем их живой слой.
    val wall = if (glass && !contextMenu && !overlay && !overHome && Build.VERSION.SDK_INT >= 33) LocalWallLiquid.current else null
    val libState = if (wall === LocalSharpWall.current) null else wall
    if (libState != null) return libraryGlass(
        libState, shape, color, frosted, overBlur, dark,
        settings.glassOpacity, settings.glassHighlightStrength, settings.glassFluidity, tintAlphaOverride, clearTint,
    )
    val lockWall = if (glass && !overlay) LocalLockGlassWall.current else null
    if (lockWall != null && Build.VERSION.SDK_INT >= 33) {
        val plate = if (frosted) color else clearTint ?: transparentIconPlate(dark)
        val fill = plate.copy(alpha = tintAlphaOverride ?: transparentIconPlate(dark).alpha)
        return lockIconGlass(lockWall, shape, fill, settings.glassFluidity)
    }
    val needsBlurredFrame = !spec.lite && !overlay && (
        (!glass && !overBlur) || ((overHome || contextMenu) && frosted)
    )
    val needsClearFrame = !spec.lite && !overlay && glass && !CustomWallpaper.active && !(frosted && overBlur && wall == null)
    if (needsBlurredFrame || needsClearFrame) {
        val context = LocalContext.current
        val screen = LocalWindowInfo.current.containerSize
        LaunchedEffect(screen, settings.blurStrength, WallpaperGlass.key, needsClearFrame) {
            WallpaperBlur.ensure(context, screen, settings.blurStrength, needClear = needsClearFrame)
        }
    }
    val position = remember { GlassPosition() }
    val screenWidth = LocalWindowInfo.current.containerSize.width.toFloat()
    val customImage = if (glass && !overlay && CustomWallpaper.active) CustomWallpaper.image else null
    val clearFrame = if (customImage != null) {
        val win = LocalWindowInfo.current.containerSize
        remember(customImage, win) {
            val (dw, _) = CustomWallpaper.fit(
                customImage.width.toFloat(), customImage.height.toFloat(), win.width.toFloat(), win.height.toFloat(),
            )
            WallpaperBlur.Frame(customImage, scale = customImage.width / dw.coerceAtLeast(1f), wallWidth = dw)
        }
    } else if (glass && !overlay) WallpaperBlur.clear else null
    val realWallpaper = clearFrame != null
    val liquid = glass && Build.VERSION.SDK_INT >= 33
    // Над столом (меню, папка, меню обоев): стекло преломляет сам стол — его снимок делается один раз при
    // открытии панели и дальше рисуется как обычная картинка. Раньше каждая панель на каждом кадре заново
    // рисовала весь стол в свой слой и пропускала через эффект — медиана кадра в меню доходила до 15 мс
    // Без растра обоев прозрачный снимок оставлял за преломлёнными значками их исходные копии.
    val homeBackdrop = if (!spec.lite && !overlay && (liquid && realWallpaper || (!glass && !overBlur))) LocalBackdrop.current else null
    if (homeBackdrop != null) {
        androidx.compose.runtime.DisposableEffect(homeBackdrop) {
            homeBackdrop.attach()
            onDispose { homeBackdrop.detach() }
        }
        LaunchedEffect(homeBackdrop, homeBackdrop.recorded) { homeBackdrop.captureIfNeeded() }
    }
    val rawSnapshot = homeBackdrop?.snapshot
    // Для матовых всплывающих плашек поверх стола (меню «+», меню приложения) берём мягко размытый снимок стола
    // + размытые обои, чтобы плашка размывала И обои, И значки/виджеты прямо под собой!
    val blurredSnap = if ((frosted || !glass) && homeBackdrop != null) homeBackdrop.blurredSnapshot else null
    val snapshot = if (!glass) blurredSnap else (blurredSnap ?: rawSnapshot)
    val srcW = homeBackdrop?.sourceWidth?.takeIf { it > 0 }?.toFloat() ?: rawSnapshot?.width?.toFloat() ?: 0f
    val srcH = homeBackdrop?.sourceHeight?.takeIf { it > 0 }?.toFloat() ?: rawSnapshot?.height?.toFloat() ?: 0f
    val snapScaleX = if (snapshot != null && snapshot.width > 0 && srcW > 0f) srcW / snapshot.width.toFloat() else 1f
    val snapScaleY = if (snapshot != null && snapshot.height > 0 && srcH > 0f) srcH / snapshot.height.toFloat() else 1f
    // Тонировка стекла: у прозрачных панелей — только для читаемости; у матовых — плотнее, а без картинки
    // обоев (живые обои) ещё плотнее: под панелью тогда видно значки и виджеты стола
    val tintAlpha = tintAlphaOverride ?: when {
        // Без картинки обоев (живые обои) линзе нечего преломлять — панели с текстом плотные
        frosted && !realWallpaper -> (0.74f + settings.glassOpacity * 0.24f).coerceIn(0.74f, 0.94f)
        // Меню над столом: прозрачное стекло, значки и виджеты под ним видны и изгибаются линзой;
        // тонировки ровно столько, чтобы читался текст
        frosted -> textPanelTint(settings.glassOpacity)
        homeBackdrop != null -> (settings.glassOpacity * 0.3f).coerceIn(0.05f, 0.45f)
        overBlur -> (settings.glassOpacity * 0.55f).coerceIn(0.03f, 0.5f)
        else -> (settings.glassOpacity * 0.3f).coerceIn(0.03f, 0.5f)
    }
    // Матовые панели тонируются цветом поверхности темы (глубокий тональный оттенок, а не серая муть);
    // прозрачное стекло — почти бесцветным
    // Матовые панели тонируются цветом своего контейнера: цвета текста на них рассчитаны именно на него
    val glassTint = (if (frosted) color else clearTint ?: if (dark) Color(0xFF0C0D10) else Color.White).copy(alpha = tintAlpha)
    val fill: Color = when {
        spec.lite -> color
        glass -> glassTint
        else -> color.copy(alpha = alpha)
    }
    val strength = settings.glassHighlightStrength
    val fluidity = settings.glassFluidity
    // Обои под панелью:
    //  - стекло над столом — чёткие обои под снимком стола;
    //  - матовое стекло поверх размытого фона (настройки, меню приложений, выбор виджетов) — готовая размытая копия;
    //  - вложенное прозрачное стекло (строка поиска в доке) и док — чёткие обои;
    //  - Expressive — размытые обои, кроме вложенных панелей
    val frame: WallpaperBlur.Frame? = when {
        spec.lite || overlay -> null
        !glass -> if (overBlur) null else WallpaperBlur.frame
        overHome || contextMenu -> if (frosted) (WallpaperBlur.frame ?: clearFrame) else clearFrame
        frosted && overBlur && wall == null -> null
        else -> clearFrame
    }
    val calm = frosted && homeBackdrop == null
    return this
        .then(if (glass && !flatMenu && !contextMenu) Modifier.panelEdge(shape, strength) else menuRim)
        .then(if (frame != null || homeBackdrop != null) Modifier.onGloballyPositioned {
            position.offset = it.localToWindow(Offset.Zero)
            // При нажатии панель тянется за пальцем. Фон остаётся в координатах окна.
            if (liquid && it.size.width > 0 && it.size.height > 0) {
                val w = it.size.width.toFloat()
                val h = it.size.height.toFloat()
                val span = it.localToWindow(Offset(w, h)) - position.offset
                position.scale = Offset((span.x / w).coerceAtLeast(0.01f), (span.y / h).coerceAtLeast(0.01f))
            }
        } else Modifier)
        .drawWithCache {
            // Читаем актуальный кадр размытия внутри drawWithCache, чтобы смена «Силы размытия» мгновенно обновляла шейдер
            val liveFrame = if (!spec.lite && !overlay && !glass && !overBlur) WallpaperBlur.frame else frame
            if (size.width <= 0f || size.height <= 0f) return@drawWithCache onDrawWithContent { drawContent() }
            val outline = shape.createOutline(size, layoutDirection, this)
            val rounded = (outline as? Outline.Rounded)?.roundRect
            // A generic outline has no RoundRect. Give the optical lens an equivalent
            // radius so the highlights and refraction follow the continuous dock corners.
            val radius = rounded?.topLeftCornerRadius?.x ?: when (shape) {
                IosDockShape -> size.minDimension * 0.338f
                IosIconShape -> size.minDimension * 0.221f
                else -> 0f
            }
            val path = Path().apply { addOutline(outline) }.asAndroidPath()
            fun android.graphics.Canvas.shape(paint: Paint) {
                drawPath(path, paint)
            }
            // Эллиптическая тень плавно сходит на нет и по бокам, и снизу.
            val shadowH = min(12.dp.toPx(), size.height * 0.2f)
            val shadowRect = RectF(0f, size.height - shadowH, size.width, size.height + shadowH)
            val shadowPaint = if (glass && shadow && !overBlur) Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(0f, 0f, 1f,
                    android.graphics.Color.argb(if (dark) 44 else 26, 0, 0, 0), 0, Shader.TileMode.CLAMP).apply {
                    setLocalMatrix(Matrix().apply {
                        setScale(size.width * 0.5f, shadowH)
                        postTranslate(size.width * 0.5f, size.height)
                    })
                }
            } else null
            val wallMatrix = Matrix()
            val wallShader = liveFrame?.let { BitmapShader(it.image.asAndroidBitmap(), Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
            val snapMatrix = Matrix()
            val snapShader = snapshot?.let { BitmapShader(it.asAndroidBitmap(), Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
            // Верхняя картинка — снимок стола, нижняя — обои; без снимка стола обои становятся верхней
            val top: Shader? = snapShader ?: wallShader
            val under: Shader? = if (snapShader != null) wallShader else null
            val liquidShader = if (liquid && !flatMenu && Build.VERSION.SDK_INT >= 33) {
                wallShader?.setFilterMode(BitmapShader.FILTER_MODE_LINEAR)
                snapShader?.setFilterMode(BitmapShader.FILTER_MODE_LINEAR)
                panelShader(
                    top, under, rounded, radius, fluidity, strength, fill, calm, contextMenu, overlay, depth,
                )
            } else null
            val liquidPaint = liquidShader?.let { Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = it } }
            // Без AGSL (Android 12 и ниже) и в Expressive: размытые обои (+ размытый снимок стола под меню) и тональная заливка
            val imagePaint = if (liquidPaint == null) wallShader?.let { s -> Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { shader = s } } else null
            val snapImagePaint = if (liquidPaint == null) snapShader?.let { s -> Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { shader = s } } else null
            val fillPaint = if (liquidPaint == null && !overlay) Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = fill.toArgb() } else null
            val glossPaint = if (glass && !flatMenu && !contextMenu && liquidPaint == null) Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = Specular.innerGloss(size.width, size.height, strength) } else null
            var lastX = Float.NaN
            var lastY = Float.NaN
            var lastShift = Float.NaN
            var lastScale = Offset.Zero
            var lastOrigX = Float.NaN
            var lastOrigY = Float.NaN
            onDrawWithContent {
                drawIntoCanvas { cv ->
                    val c = cv.nativeCanvas
                    shadowPaint?.let { c.drawOval(shadowRect, it) }
                    val pos = position.offset
                    val scale = position.scale
                    val orig = homeBackdrop?.origin ?: Offset.Zero
                    val shift = liveFrame?.let { WallpaperBlur.parallax * (it.wallWidth - screenWidth).coerceAtLeast(0f) } ?: 0f
                    // Матрицы обновляются только при сдвиге: на неподвижном столе кадр ничего не пересчитывает
                    val matrixChanged = pos.x != lastX || pos.y != lastY || shift != lastShift ||
                        scale != lastScale || orig.x != lastOrigX || orig.y != lastOrigY
                    if (matrixChanged) {
                        lastX = pos.x
                        lastY = pos.y
                        lastShift = shift
                        lastOrigX = orig.x
                        lastOrigY = orig.y
                        lastScale = scale
                        if (wallShader != null) {
                            wallMatrix.setScale(1f / (liveFrame.scale * scale.x), 1f / (liveFrame.scale * scale.y))
                            wallMatrix.postTranslate(-(pos.x + shift) / scale.x, -pos.y / scale.y)
                            wallShader.setLocalMatrix(wallMatrix)
                        }
                        if (snapShader != null) {
                            snapMatrix.setScale(snapScaleX / scale.x, snapScaleY / scale.y)
                            snapMatrix.postTranslate((orig.x - pos.x) / scale.x, (orig.y - pos.y) / scale.y)
                            snapShader.setLocalMatrix(snapMatrix)
                        }
                    }
                    if (Build.VERSION.SDK_INT >= 33) {
                        if (liquidShader != null && matrixChanged) {
                            top?.let { liquidShader.setInputShader("image", it) }
                            under?.let { liquidShader.setInputShader("under", it) }
                        }
                    }
                    if (liquidPaint != null) {
                        // Слой поверх своей подложки рисуется после содержимого (ниже) — над контейнером кнопки
                        if (!overlay) c.shape(liquidPaint)
                    } else {
                        imagePaint?.let { c.shape(it) }
                        snapImagePaint?.let { c.shape(it) }
                        fillPaint?.let { c.shape(it) }
                        glossPaint?.let { c.shape(it) }
                    }
                }
                drawContent()
                if (overlay && liquidPaint != null) drawIntoCanvas { cv -> cv.nativeCanvas.shape(liquidPaint) }
            }
        }
}

/** Снимок слоя своих обоев лаунчера: его преломляет стекло поверх них (настройки, меню приложений). */
val LocalWallpaperBackdrop = androidx.compose.runtime.compositionLocalOf<Backdrop?> { null }

/**
 * Поверхность меню, плиток, поиска, диалогов: в Liquid Glass — жидкое стекло, в остальных темах — обычный
 * Surface Material 3 (тень — только если тема её допускает). Одна точка, где решается вид поверхности.
 */
@Composable
fun ThemedSurface(
    shape: Shape,
    color: Color,
    modifier: Modifier = Modifier,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    shadowElevation: androidx.compose.ui.unit.Dp = 0.dp,
    overBlur: Boolean = false,
    /** Тень под стеклом; у вложенных элементов (строка поиска в доке) её быть не должно. */
    shadow: Boolean = true,
    /** Матовое стекло (меню, плитки, окна с текстом); прозрачное — у строки поиска в доке. */
    frosted: Boolean = true,
    /** Expressive: панель матовая — на размытых обоях, а не просто полупрозрачная. Нужно размытие в настройках. */
    blurPanel: Boolean = false,
    onClick: (() -> Unit)? = null,
    interactionSource: androidx.compose.foundation.interaction.MutableInteractionSource? = null,
    content: @Composable () -> Unit,
) {
    val spec = LocalThemeSpec.current
    val fx = com.example.expressivelauncher.ui.LocalFx.current
    val panelBlur = !fx.lite && blurPanel && spec.accentChrome && glassEnabled()
    if (!fx.lite && (spec.glass || panelBlur)) {
        val click = if (onClick != null) Modifier.clickable(
            interactionSource = interactionSource,
            indication = androidx.compose.material3.ripple(),
            onClick = onClick,
        ) else Modifier
        LiquidSurface(
            shape, if (onClick != null && spec.glass) modifier.liquidPress() else modifier,
            color = color, alpha = if (panelBlur) 0.66f else 0.86f, overBlur = overBlur, shadow = !spec.glass && shadow && spec.shadows,
            contentColor = contentColor, frosted = frosted && spec.glass,
        ) {
            Box(Modifier.clip(shape).then(click), propagateMinConstraints = true) { content() }
        }
        return
    }
    val elevation = if (spec.shadows && !fx.lite) shadowElevation else 0.dp
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val border = if (spec.glass && fx.lite) {
        androidx.compose.foundation.BorderStroke(
            0.75.dp,
            (if (dark) Color.White else Color.Black).copy(alpha = if (dark) 0.14f else 0.08f),
        )
    } else null
    val resolvedColor = if (spec.glass && fx.lite) color.copy(alpha = if (frosted) 0.92f else 0.72f) else color
    if (onClick != null) {
        androidx.compose.material3.Surface(
            onClick = onClick, shape = shape, color = resolvedColor, contentColor = contentColor,
            shadowElevation = elevation, border = border, interactionSource = interactionSource, modifier = modifier,
        ) { content() }
    } else {
        androidx.compose.material3.Surface(
            shape = shape, color = resolvedColor, contentColor = contentColor,
            shadowElevation = elevation, border = border, modifier = modifier,
        ) { content() }
    }
}


/**
 * Жидкое нажатие, как у стекла iOS 26: зажатая кнопка чуть раздувается, тянется за пальцем с сопротивлением
 * и вытягивается в сторону движения, а после отпускания пружинит на место с покачиванием.
 * Касания не перехватываются — нажатие и прокрутка работают как обычно.
 */
@Composable
fun Modifier.liquidPress(enabled: Boolean = true, subtle: Boolean = false, draggablePanel: Boolean = false): Modifier {
    if (!enabled || com.example.expressivelauncher.ui.LocalFx.current.lite) return this
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val fluidity = if (LocalThemeSpec.current.glass) LocalSettings.current.glassFluidity.coerceAtMost(1.7f) else 1f
    val maxShift = with(density) { (if (draggablePanel) 22.dp else if (subtle) 3.dp else 7.dp).toPx() } * fluidity
    val stretchRange = with(density) { (if (subtle) 120.dp else 96.dp).toPx() }
    val pressScale = (if (subtle || draggablePanel) 0.009f else 0.02f) * fluidity
    val stretchScale = (if (subtle || draggablePanel) 0.018f else 0.045f) * fluidity
    val crossScale = (if (subtle || draggablePanel) 0.015f else 0.035f) * fluidity
    val state = remember(maxShift, stretchRange, draggablePanel) { LiquidPressState() }
    return this
        .pointerInput(state) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                var dragging = false
                state.release?.cancel()
                state.delta = Offset.Zero
                state.returnFraction = 1f
                scope.launch { state.press.animateTo(1f, androidx.compose.animation.core.spring(0.9f, 520f)) }
                try {
                    while (true) {
                        val ev = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                        val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                        val delta = c.position - down.position
                        // Только у всплывающих меню. При перетягивании отменяем нажатие строки до Main.
                        if (draggablePanel && !c.isConsumed && delta.getDistance() > viewConfiguration.touchSlop) dragging = true
                        if (dragging) c.consume()
                        if (!c.pressed) break
                        if (dragging) {
                            state.delta = delta
                            continue
                        }
                        // Если родитель начал прокрутку, прекращаем тянуть кнопку за пальцем.
                        val handled = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Final)
                            .changes.firstOrNull { it.id == down.id }
                        if (handled == null || (handled.isConsumed && handled.positionChangedIgnoreConsumed())) break
                        state.delta = delta
                    }
                } finally {
                    val back = androidx.compose.animation.core.spring<Float>(0.92f, 440f)
                    scope.launch { state.press.animateTo(0f, back) }
                    if (state.delta != Offset.Zero) {
                        state.release = scope.launch {
                            androidx.compose.animation.core.animate(1f, 0f, animationSpec = back) { value, _ ->
                                state.returnFraction = value
                            }
                            state.delta = Offset.Zero
                        }
                    }
                }
            }
        }
        .graphicsLayer {
            val p = state.press.value
            val delta = state.delta
            if (delta == Offset.Zero || maxShift <= 0f) {
                translationX = 0f
                translationY = 0f
                scaleX = 1f + pressScale * p
                scaleY = scaleX
                return@graphicsLayer
            }
            val resistance = if (draggablePanel) 2.6f else 4.5f
            val fraction = state.returnFraction
            val sx = kotlin.math.tanh(kotlin.math.abs(delta.x) / stretchRange) * fraction
            val sy = kotlin.math.tanh(kotlin.math.abs(delta.y) / stretchRange) * fraction
            translationX = maxShift * kotlin.math.tanh(delta.x / (maxShift * resistance)) * fraction
            translationY = maxShift * kotlin.math.tanh(delta.y / (maxShift * resistance)) * fraction
            scaleX = 1f + pressScale * p + stretchScale * sx - crossScale * sy
            scaleY = 1f + pressScale * p + stretchScale * sy - crossScale * sx
        }
}

@Stable
private class LiquidPressState {
    val press = androidx.compose.animation.core.Animatable(0f)
    var delta by mutableStateOf(Offset.Zero)
    var returnFraction by mutableFloatStateOf(1f)
    var release: kotlinx.coroutines.Job? = null
}

/**
 * Кнопка Material в теме Liquid Glass: стеклянная грань с бликами поверх полупрозрачного контейнера и жидкое
 * нажатие. В остальных темах ничего не меняет. Контейнер делается прозрачнее через [glassContainer].
 */
@Composable
fun Modifier.glassControl(shape: Shape = androidx.compose.foundation.shape.CircleShape): Modifier {
    if (!LocalThemeSpec.current.glass || com.example.expressivelauncher.ui.LocalFx.current.lite || Build.VERSION.SDK_INT < 33) return this
    return this.liquidPress().liquidGlass(shape, overBlur = true, shadow = false, frosted = true, overlay = true)
}

/** Цвет контейнера кнопки: в Liquid Glass — полупрозрачный, сквозь него виден фон. */
@Composable
fun glassContainer(color: Color): Color =
    if (LocalThemeSpec.current.glass && !com.example.expressivelauncher.ui.LocalFx.current.lite && Build.VERSION.SDK_INT >= 33) color.copy(alpha = 0.38f) else color

/** Стеклянный вид кнопок Material в Liquid Glass: `with(GlassControls) { Modifier.control() }`. */
object GlassControls {
    @Composable
    fun Modifier.control(shape: Shape = androidx.compose.foundation.shape.CircleShape): Modifier = this.glassControl(shape)
}


/** Источник пикселей для стекла: обои лаунчера. null — своих обоев нет (живые обои), стекло на своём шейдере. */
val LocalWallLiquid = androidx.compose.runtime.compositionLocalOf<io.github.fletchmckee.liquid.LiquidState?> { null }

/** Совпадает с LocalWallLiquid только там, где виден исходный растр обоев лаунчера. */
internal val LocalSharpWall = androidx.compose.runtime.compositionLocalOf<io.github.fletchmckee.liquid.LiquidState?> { null }

/** Источник для стекла поверх стола (меню, папки, панели): обои и сам стол. */
val LocalHomeLiquid = androidx.compose.runtime.compositionLocalOf<io.github.fletchmckee.liquid.LiquidState?> { null }

/**
 * Жидкое стекло библиотеки liquid. Прозрачное стекло (док, поиск, часы, папки) — сильная линза с изгибом,
 * радужным разложением и светлой кромкой. Матовое (настройки, меню, плитки) — то же стекло с размытием
 * и тонировкой цветом контейнера, чтобы читался текст.
 */
@Composable
private fun Modifier.libraryGlass(
    state: io.github.fletchmckee.liquid.LiquidState,
    shape: Shape,
    color: Color,
    frosted: Boolean,
    nested: Boolean,
    dark: Boolean,
    opacity: Float,
    highlight: Float,
    fluidity: Float,
    tintAlphaOverride: Float?,
    clearTint: Color?,
): Modifier {
    // Параметры шейдера библиотеки заданы в долях меньшей стороны панели. Одинаковые доли давали у высокого дока
    // сдвиг ~90 dp у кромки (странное сжатие), а у тонкой строки поиска — почти ничего. Поэтому линзу задаём
    // в dp и пересчитываем под размер каждой панели: везде одинаковое, как в iOS, преломление у края
    val density = androidx.compose.ui.platform.LocalDensity.current
    var minDim by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val shift = with(density) { (if (frosted) 8.dp else if (nested) 9.dp else 12.dp).toPx() }
    val rim = with(density) { (if (frosted) 3.dp else 3.5.dp).toPx() }
    return this
        .onSizeChanged { minDim = kotlin.math.min(it.width, it.height).toFloat() }
        .liquid(state) {
            this.shape = shape
            frost = 0.dp
            val m = minDim.coerceAtLeast(1f)
            refraction = 0.5f
            curve = (shift * fluidity / m).coerceIn(0.005f, 0.45f)
            edge = (rim / m * highlight.coerceIn(0f, 1.4f)).coerceIn(0.005f, 0.22f)
            dispersion = (if (frosted) 0.04f else 0.09f) * fluidity
            saturation = if (frosted) 1.04f else 1.10f
            contrast = 1.06f
            tint = if (frosted) color.copy(alpha = tintAlphaOverride ?: textPanelTint(opacity))
            else (clearTint ?: if (dark) Color.Black else Color.White).copy(alpha = tintAlphaOverride ?: (opacity * 0.25f).coerceIn(0.03f, 0.25f))
        }
        .panelEdge(shape, highlight, gloss = true)
}

/** Единая внутренняя кромка у стекла библиотеки, AGSL и панелей на старых версиях Android. */
internal fun Modifier.menuEdge(shape: Shape, strength: Float): Modifier =
    panelEdge(shape, strength * 0.60f, gloss = false)

internal fun Modifier.panelEdge(shape: Shape, strength: Float, gloss: Boolean = false): Modifier = drawWithCache {
    if (size.minDimension <= 0f || strength <= 0f) return@drawWithCache onDrawWithContent { drawContent() }
    val outline = shape.createOutline(size, layoutDirection, this)
    val rounded = (outline as? Outline.Rounded)?.roundRect?.takeIf { it.isSimple }
    val radius = rounded?.topLeftCornerRadius?.x ?: 0f
    val path = if (rounded == null && outline !is Outline.Rectangle)
        Path().apply { addOutline(outline) }.asAndroidPath() else null
    val stroke = min(Specular.edgeDp.dp.toPx(), size.minDimension * 0.5f)
    val inset = stroke * 0.5f
    val rect = RectF(inset, inset, size.width - inset, size.height - inset)
    val innerRadius = (radius - inset).coerceAtLeast(0f)
    val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = if (path == null) stroke else stroke * 2f
        shader = Specular.panelRim(size.width, size.height, strength)
    }
    val light = if (gloss) Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = Specular.innerGloss(size.width, size.height, strength * 0.7f)
    } else null
    onDrawWithContent {
        drawContent()
        drawIntoCanvas {
            val c = it.nativeCanvas
            if (path == null) {
                if (light != null) c.drawRoundRect(0f, 0f, size.width, size.height, radius, radius, light)
                c.drawRoundRect(rect, innerRadius, innerRadius, rim)
            } else {
                // У асимметричных форм оставляем только внутреннюю половину обводки.
                if (light != null) c.drawPath(path, light)
                val save = c.save()
                c.clipPath(path)
                c.drawPath(path, rim)
                c.restoreToCount(save)
            }
        }
    }
}

private fun textPanelTint(opacity: Float): Float = (0.41f + opacity * 0.4f).coerceIn(0.5f, 0.82f)

/**
 * Блики на углах, как у значков: тонкая кромка, яркая у верхнего-левого угла и слабее у нижнего-правого,
 * к серединам сторон гаснет. Поддерживает любые формы — как скруглённые прямоугольники, так и произвольные
 * контуры (цветок, печенье, клевер, ContinuousSquircle и др.).
 */
@Composable
fun Modifier.cornerGlints(shape: Shape, strength: Float = 0.85f, baseRim: Float = 0f): Modifier {
    // Callers supply the relative emphasis (e.g. pressed vs resting).
    val gain = LocalSettings.current.glassHighlightStrength
    return drawCornerGlints(shape, strength * gain, baseRim)
}

private fun Modifier.drawCornerGlints(shape: Shape, strength: Float, baseRim: Float): Modifier = drawWithCache {
    if (size.width <= 0f || size.height <= 0f) return@drawWithCache onDrawWithContent { drawContent() }
    val outline = shape.createOutline(size, layoutDirection, this)
    val rounded = (outline as? Outline.Rounded)?.roundRect
    val corner = rounded?.topLeftCornerRadius
    val radius = corner?.x ?: 0f
    val uniform = corner != null && corner.x == corner.y && corner == rounded.topRightCornerRadius &&
        corner == rounded.bottomRightCornerRadius && corner == rounded.bottomLeftCornerRadius
    val path = if (uniform) null else Path().apply { addOutline(outline) }.asAndroidPath()
    val stroke = 1.4.dp.toPx()
    val rect = RectF(stroke / 2f, stroke / 2f, size.width - stroke / 2f, size.height - stroke / 2f)
    val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = stroke
        shader = Specular.cornerRim(size.width, size.height, (strength * 1.25f).coerceIn(0f, 1.5f), rim = baseRim)
    }
    val gloss = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = Specular.innerGloss(size.width, size.height, strength * 0.65f) }
    val fill = RectF(0f, 0f, size.width, size.height)
    val k = (1f - stroke / size.minDimension.coerceAtLeast(1f)).coerceIn(0.85f, 1f)
    val cx = size.width / 2f
    val cy = size.height / 2f
    onDrawWithContent {
        drawIntoCanvas {
            val c = it.nativeCanvas
            if (path != null) c.drawPath(path, gloss) else c.drawRoundRect(fill, radius, radius, gloss)
        }
        drawContent()
        drawIntoCanvas {
            val c = it.nativeCanvas
            if (path != null) {
                c.save()
                c.scale(k, k, cx, cy)
                c.drawPath(path, rim)
                c.restore()
            } else {
                val insetRadius = (radius - stroke / 2f).coerceAtLeast(0f)
                c.drawRoundRect(rect, insetRadius, insetRadius, rim)
            }
        }
    }
}
