package com.example.expressivelauncher.ui.components

import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.asAndroidPath
import android.app.WallpaperManager
import android.content.Context
import android.os.Build
import android.os.Environment
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.GraphicsContext
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.platform.LocalGraphicsContext
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.example.expressivelauncher.ui.LocalFx
import com.example.expressivelauncher.ui.LocalSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Обои, уменьшенные до размера окна: из них собирается «матовое стекло».
 * Картинку обоев Android отдаёт только приложению с доступом ко всем файлам; без него стекло размывает
 * лишь то, что нарисовал сам лаунчер (значки, виджеты, списки).
 */
object WallpaperGlass {
    internal val image = mutableStateOf<ImageBitmap?>(null)
    /** Растёт, когда стоит попробовать загрузить обои ещё раз: сменились обои или выдали доступ. */
    private val generation = mutableIntStateOf(0)
    private var loading = false

    fun invalidate() {
        image.value = null
        WallpaperBlur.invalidate()
        generation.intValue++
    }

    /** Без доступа ко всем файлам система не отдаёт картинку обоев. */
    fun hasAccess(): Boolean = Build.VERSION.SDK_INT < 30 || Environment.isExternalStorageManager()

    /** Есть ли доступ сейчас; обновляется при возвращении в лаунчер, например из экрана разрешений. */
    val access = mutableStateOf(hasAccess())

    fun refreshAccess() {
        val now = hasAccess()
        if (now != access.value) {
            access.value = now
            invalidate()
        }
    }

    /** Экран системных настроек, где лаунчеру выдают доступ ко всем файлам. */
    fun requestAccess(context: Context) {
        if (Build.VERSION.SDK_INT < 30) return
        val specific = android.content.Intent(
            android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
            android.net.Uri.parse("package:" + context.packageName),
        )
        runCatching { context.startActivity(specific) }.onFailure {
            runCatching { context.startActivity(android.content.Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) }
        }
    }

    internal val key: Int get() = generation.intValue

    /** Основной цвет обоев: его система отдаёт без разрешений, он подкладывается под стекло вместо картинки. */
    val baseColor = mutableStateOf<Color?>(null)

    suspend fun load(context: Context, size: IntSize) {
        if (image.value != null || loading || size.width < 2 || size.height < 2 || !hasAccess()) return
        loading = true
        try {
            // Под размытием детали не видны, а обои рисуются под каждой стеклянной панелью на каждом кадре:
            // половина разрешения экономит и память, и пропускную способность видеопамяти
            val w = (size.width * RESOLUTION_SCALE).toInt().coerceAtLeast(1)
            val h = (size.height * RESOLUTION_SCALE).toInt().coerceAtLeast(1)
            val bitmap = withContext(Dispatchers.IO) {
                runCatching { WallpaperManager.getInstance(context).getDrawable()?.toBitmap(w, h) }.getOrNull()
            }
            if (bitmap != null) image.value = bitmap.asImageBitmap()
        } finally {
            loading = false
        }
    }

    private const val RESOLUTION_SCALE = 0.5f
}

/**
 * Снимок того, что лежит под стеклом: источник записывает себя в слой, стекло рисует этот слой размытым.
 * Слой — ссылка на список отрисовки, поэтому стекло видит изменения источника без лишней работы.
 * Запись включается только пока снимок кому-то нужен: у стекла есть счётчик читателей.
 */
@Stable
class Backdrop internal constructor(private val graphicsContext: GraphicsContext) {
    private var activeLayer: GraphicsLayer? = null
    internal var origin by mutableStateOf(Offset.Zero)
    internal var sourceWidth = 0
    internal var sourceHeight = 0
    internal var recorded by mutableStateOf(false)
    internal var captureVersion by mutableIntStateOf(0)

    /** Сколько стеклянных панелей сейчас читают снимок. 0 — источник рисуется напрямую, без лишней текстуры. */
    private var readers by mutableIntStateOf(0)
    private var captureHold by mutableIntStateOf(0)
    internal val needed: Boolean get() = readers > 0 || captureHold > 0

    internal fun obtainLayer(): GraphicsLayer =
        activeLayer ?: graphicsContext.createGraphicsLayer().also { activeLayer = it }

    internal fun releaseLayer() {
        activeLayer?.let {
            activeLayer = null
            graphicsContext.releaseGraphicsLayer(it)
        }
    }

    internal fun attach() { readers++ }

    /**
     * Снимок стола для стекла над ним: делается один раз, когда открылась первая панель, и рисуется как обычная
     * картинка. Сбрасывается, когда панелей не осталось — следующая сделает свежий.
     */
    internal var snapshot by mutableStateOf<ImageBitmap?>(null)
        private set
    /** Мягко размытая копия снимка стола (1 раз на открытие меню): для плашек с blur + Liquid Glass. */
    internal var blurredSnapshot by mutableStateOf<ImageBitmap?>(null)
        private set
    private val captureMutex = Mutex()

    /**
     * Делает свежий снимок стола ДО показа панели или при смене страницы, не сбрасывая старый снимок в null
     * (стекло ни на один кадр не остаётся без фона).
     */
    internal suspend fun captureFresh() = captureMutex.withLock {
        captureHold++
        try {
            recorded = false
            captureVersion++
            androidx.compose.runtime.withFrameNanos { }
            if (!recorded) androidx.compose.runtime.withFrameNanos { }
            if (recorded) {
                val bmp = readLayer()
                if (bmp != null) {
                    val (ready, blurred) = withContext(Dispatchers.Default) { prepareBackdropSnapshots(bmp) }
                    snapshot = ready
                    blurredSnapshot = blurred
                }
            }
        } finally {
            captureHold--
            if (!needed) releaseLayer()
        }
    }

    internal suspend fun captureIfNeeded() = captureMutex.withLock {
        if (!recorded || snapshot != null || !needed) return@withLock
        val bmp = readLayer()
        if (recorded && readers > 0 && bmp != null) {
            val (ready, blurred) = withContext(Dispatchers.Default) { prepareBackdropSnapshots(bmp) }
            if (recorded && readers > 0) {
                snapshot = ready
                blurredSnapshot = blurred
            }
        }
    }

    private suspend fun readLayer(): ImageBitmap? = try {
        activeLayer?.toImageBitmap()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (failure: Exception) {
        android.util.Log.w("LiquidGlass", "desktop capture failed", failure)
        null
    }

    internal fun detach() {
        if (readers > 0) {
            readers--
            if (readers == 0) {
                recorded = false
                snapshot = null
                blurredSnapshot = null
                if (captureHold == 0) releaseLayer()
            }
        }
    }
}

/** Готовит аппаратный снимок (без медленной загрузки на UI-потоке) и его размытую копию в фоне. */
private fun prepareBackdropSnapshots(src: ImageBitmap): Pair<ImageBitmap, ImageBitmap?> {
    val blurred = fastBlurSnapshot(src)
    val orig = src.asAndroidBitmap()
    val hw = if (Build.VERSION.SDK_INT >= 28 && orig.config != android.graphics.Bitmap.Config.HARDWARE) {
        runCatching { orig.copy(android.graphics.Bitmap.Config.HARDWARE, false) }.getOrNull()
    } else null
    val ready = if (hw != null) {
        orig.recycle()
        hw.asImageBitmap()
    } else src
    return ready to blurred
}

/** Быстрое мягкое размытие снимка стола (уменьшение до ~180px по ширине + 2 прохода box blur): <1 мс в фоне. */
private fun fastBlurSnapshot(src: ImageBitmap): ImageBitmap? = runCatching {
    val orig = src.asAndroidBitmap()
    val div = if (orig.width <= 640) 3 else 5
    val sw = (orig.width / div).coerceAtLeast(16)
    val sh = (orig.height / div).coerceAtLeast(16)
    val copiedSoft = orig.config == android.graphics.Bitmap.Config.HARDWARE
    val soft = if (copiedSoft) {
        orig.copy(android.graphics.Bitmap.Config.ARGB_8888, false)
    } else orig
    val small = try {
        val scaled = android.graphics.Bitmap.createScaledBitmap(soft, sw, sh, true)
        if (scaled.isMutable) scaled else {
            val mut = scaled.copy(android.graphics.Bitmap.Config.ARGB_8888, true)
            if (scaled !== soft) scaled.recycle()
            mut
        }
    } finally {
        if (copiedSoft) soft.recycle()
    }
    val px = IntArray(sw * sh)
    small.getPixels(px, 0, sw, 0, 0, sw, sh)
    val r = if (div == 3) 4 else 5
    val tmp = IntArray(maxOf(sw, sh))
    repeat(2) {
        // Горизонтальный проход
        for (y in 0 until sh) {
            val row = y * sw
            var a = 0; var rd = 0; var g = 0; var b = 0
            for (i in -r..r) {
                val c = px[row + i.coerceIn(0, sw - 1)]
                a += (c ushr 24) and 0xFF; rd += (c ushr 16) and 0xFF; g += (c ushr 8) and 0xFF; b += c and 0xFF
            }
            val div = 2 * r + 1
            for (x in 0 until sw) {
                tmp[x] = ((a / div) shl 24) or ((rd / div) shl 16) or ((g / div) shl 8) or (b / div)
                val outC = px[row + (x - r).coerceIn(0, sw - 1)]
                val inC = px[row + (x + r + 1).coerceIn(0, sw - 1)]
                a += ((inC ushr 24) and 0xFF) - ((outC ushr 24) and 0xFF)
                rd += ((inC ushr 16) and 0xFF) - ((outC ushr 16) and 0xFF)
                g += ((inC ushr 8) and 0xFF) - ((outC ushr 8) and 0xFF)
                b += (inC and 0xFF) - (outC and 0xFF)
            }
            System.arraycopy(tmp, 0, px, row, sw)
        }
        // Вертикальный проход
        for (x in 0 until sw) {
            var a = 0; var rd = 0; var g = 0; var b = 0
            for (i in -r..r) {
                val c = px[i.coerceIn(0, sh - 1) * sw + x]
                a += (c ushr 24) and 0xFF; rd += (c ushr 16) and 0xFF; g += (c ushr 8) and 0xFF; b += c and 0xFF
            }
            val div = 2 * r + 1
            for (y in 0 until sh) {
                tmp[y] = ((a / div) shl 24) or ((rd / div) shl 16) or ((g / div) shl 8) or (b / div)
                val outC = px[(y - r).coerceIn(0, sh - 1) * sw + x]
                val inC = px[(y + r + 1).coerceIn(0, sh - 1) * sw + x]
                a += ((inC ushr 24) and 0xFF) - ((outC ushr 24) and 0xFF)
                rd += ((inC ushr 16) and 0xFF) - ((outC ushr 16) and 0xFF)
                g += ((inC ushr 8) and 0xFF) - ((outC ushr 8) and 0xFF)
                b += (inC and 0xFF) - (outC and 0xFF)
            }
            for (y in 0 until sh) px[y * sw + x] = tmp[y]
        }
    }
    small.setPixels(px, 0, sw, 0, 0, sw, sh)
    val hw = if (Build.VERSION.SDK_INT >= 28) small.copy(android.graphics.Bitmap.Config.HARDWARE, false) else null
    if (hw != null) {
        small.recycle()
        hw.asImageBitmap()
    } else small.asImageBitmap()
}.getOrNull()

@Composable
fun rememberBackdrop(): Backdrop {
    val graphicsContext = LocalGraphicsContext.current
    val backdrop = remember(graphicsContext) { Backdrop(graphicsContext) }
    DisposableEffect(backdrop) { onDispose { backdrop.releaseLayer() } }
    return backdrop
}

/**
 * Помечает содержимое, которое должно быть видно размытым под стеклом сверху.
 * Стекло, лежащее внутри источника, этот же [Backdrop] брать не должно: слой рисовал бы сам себя.
 */
fun Modifier.backdropSource(backdrop: Backdrop): Modifier = this
    .onGloballyPositioned { backdrop.origin = it.localToWindow(Offset.Zero) }
    .drawWithContent {
        // Читаем captureVersion, чтобы captureFresh() гарантированно вызывал перерисовку даже на неподвижном столе
        @Suppress("UNUSED_VARIABLE")
        val ver = backdrop.captureVersion
        // Стекло закрыто или снимок уже записан: не гоняем весь экран через дополнительный слой на каждом кадре
        if (!backdrop.needed || backdrop.recorded) {
            drawContent()
            return@drawWithContent
        }
        // Пишем снимок в половинном разрешении (4× меньше пикселей при readback и в 4× меньше ОЗУ),
        // а сам рабочий стол рисуем напрямую в полном качестве.
        val captureScale = 0.5f
        val srcW = size.width.roundToInt().coerceAtLeast(1)
        val srcH = size.height.roundToInt().coerceAtLeast(1)
        backdrop.sourceWidth = srcW
        backdrop.sourceHeight = srcH
        val targetSize = IntSize(
            (srcW * captureScale).roundToInt().coerceAtLeast(1),
            (srcH * captureScale).roundToInt().coerceAtLeast(1),
        )
        val layer = backdrop.obtainLayer()
        layer.record(targetSize) {
            scale(captureScale, captureScale, Offset.Zero) {
                this@drawWithContent.drawContent()
            }
        }
        backdrop.recorded = true
        drawContent()
    }

/** Источник для стекла, лежащего поверх; null — под стеклом только обои. */
val LocalBackdrop = compositionLocalOf<Backdrop?> { null }

/**
 * Стеклянная панель дока и индикатора страниц. Раньше размывала RenderEffect'ом обои и снимок стола
 * на каждом кадре; теперь — [LiquidSurface]: кусок общего размытого растра обоев, без размытия на кадре.
 * [blurRadius] оставлен для совместимости вызовов: силу размытия задают настройки темы.
 */
@Composable
fun FrostedGlass(
    shape: Shape,
    tint: Color,
    @Suppress("UNUSED_PARAMETER") blurRadius: Dp,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    LiquidSurface(shape, modifier, color = tint.copy(alpha = 1f), alpha = tint.alpha, blockTouches = false, content = content)
}

/**
 * Градиентная кромка жидкого стекла для пунктов настроек и карточек онбординга.
 * В остальных темах ничего не делает. Шейдеры создаются один раз на размер.
 */
@Composable
fun Modifier.glassEdge(shape: Shape, colored: Boolean = false): Modifier {
    val spec = com.example.expressivelauncher.ui.theme.LocalThemeSpec.current
    if (!spec.glass || LocalFx.current.lite) return this
    // Android 13+ со своими обоями: панель — прозрачное жидкое стекло библиотеки, как в видео (подложка под ней
    // прозрачная, см. panelColor). Цветные карточки ([colored]) сохраняют свой цвет — на нём тёмные подписи —
    // и получают стекло слоем поверх: кромку и блики
    if (Build.VERSION.SDK_INT >= 33) {
        val hasWall = LocalWallLiquid.current != null || (CustomWallpaper.active && CustomWallpaper.image != null)
        return if (!colored && hasWall) this.liquidGlass(shape, shadow = false, frosted = true)
        else this.liquidGlass(shape, overBlur = true, shadow = false, frosted = true, overlay = true)
    }
    return panelEdge(shape, LocalSettings.current.glassHighlightStrength, gloss = true)
}

/**
 * Стеклянная кромка растянутой плитки приложения (2×1 и т. п.): те же блики, что у значков, —
 * ярче у верхнего-левого и нижнего-правого углов, к серединам сторон гаснут. В отличие от [glassEdge]
 * не рисует жидкое стекло слоем по всему периметру: у 2×1 были видны «грани везде»,
 * хотя обычные значки и виджеты подсвечены только на углах.
 */
@Composable
fun Modifier.glassIconEdge(shape: Shape): Modifier {
    val spec = com.example.expressivelauncher.ui.theme.LocalThemeSpec.current
    if (!spec.glass || LocalFx.current.lite) return this
    val s = LocalSettings.current
    val highlight = s.glassIconHighlight
    if (highlight == com.example.expressivelauncher.data.IconHighlight.OFF) return this
    val strength = s.glassHighlightStrength
    return this.drawWithCache {
        val path = androidx.compose.ui.graphics.Path().apply {
            addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache))
        }.asAndroidPath()
        val stroke = Specular.edgeDp.dp.toPx()
        val rim = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            style = android.graphics.Paint.Style.STROKE
            strokeWidth = stroke
            if (highlight == com.example.expressivelauncher.data.IconHighlight.FULL) {
                color = android.graphics.Color.argb(
                    (0.6f * strength * 255f).toInt().coerceIn(0, 255), 255, 255, 255,
                )
            } else {
                shader = Specular.cornerRim(size.width, size.height, strength, rim = 0f)
            }
        }
        val gloss = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            shader = Specular.innerGloss(size.width, size.height, strength)
        }
        val k = 1f - stroke / size.width.coerceAtLeast(1f)
        val cx = size.width / 2f
        val cy = size.height / 2f
        onDrawWithContent {
            drawContent()
            drawIntoCanvas { c ->
                val canvas = c.nativeCanvas
                canvas.drawPath(path, gloss)
                // Обводка целиком внутри плитки: снаружи не появляется «рамки» вокруг неё
                canvas.save()
                canvas.scale(k, k, cx, cy)
                canvas.drawPath(path, rim)
                canvas.restore()
            }
        }
    }
}

/** Размытие разрешено настройками, режимом энергосбережения и версии Android. */
@Composable
fun glassEnabled(): Boolean {
    val s = LocalSettings.current
    return s.blurBackground && LocalFx.current.blur && s.blurStrength > 0f && Build.VERSION.SDK_INT >= 31
}
/**
 * Панель в стиле темы (меню, папка, панели режима редактирования): Liquid Glass — жидкое стекло,
 * Expressive — тональная матовая панель, Lite — сплошная поверхность. [overBlur] — под панелью уже размытый
 * слой (открытая папка поверх размытого стола): обои не подкладываются, видно размытое содержимое.
 */
@Composable
fun GlassPanel(
    shape: Shape,
    color: Color,
    modifier: Modifier = Modifier,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    glassAlpha: Float = 0.7f,
    solidAlpha: Float = 0.96f,
    elevation: Dp = 0.dp,
    @Suppress("UNUSED_PARAMETER") blurRadius: Dp = 26.dp,
    overBlur: Boolean = false,
    content: @Composable () -> Unit,
) {
    val spec = com.example.expressivelauncher.ui.theme.LocalThemeSpec.current
    val fx = LocalFx.current
    val s = LocalSettings.current
    val useBlur = !fx.lite && (spec.glass || (spec.accentChrome && s.blurEverywhere && glassEnabled()))
    if (!useBlur) {
        val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
        val border = if (spec.glass && !dark) {
            androidx.compose.foundation.BorderStroke(0.75.dp, Color.Black.copy(alpha = 0.10f * s.glassHighlightStrength))
        } else null
        Surface(
            shape = shape,
            color = color.copy(alpha = (if (spec.glass) 0.96f else solidAlpha).coerceIn(0f, 1f)),
            contentColor = contentColor,
            shadowElevation = if (fx.lite) 0.dp else elevation,
            border = border,
            modifier = if (spec.glass && dark) modifier.menuEdge(shape, s.glassHighlightStrength) else modifier,
        ) { content() }
        return
    }
    LiquidSurface(
        shape, modifier,
        color = color.copy(alpha = 1f),
        alpha = glassAlpha.coerceAtLeast(if (spec.glass) 0.82f else 0.72f),
        depth = GlassDepth.MENU,
        overBlur = overBlur,
        contentColor = contentColor,
        // Меню, папки, панели с текстом: матовое стекло, чтобы текст не сливался с тем, что под ним
        frosted = true,
    ) { content() }
}
