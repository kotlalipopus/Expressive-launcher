package com.example.expressivelauncher.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.asAndroidColorFilter
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.graphics.shapes.toPath
import com.example.expressivelauncher.data.AppIcon
import com.example.expressivelauncher.data.Settings
import com.example.expressivelauncher.ui.home.ShapeMorphs
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.expressivelauncher.data.AppInfo
import com.example.expressivelauncher.data.copyIconMask
import com.example.expressivelauncher.data.AppStyle
import com.example.expressivelauncher.data.AppStyles
import com.example.expressivelauncher.data.IconShape
import com.example.expressivelauncher.data.GlassIconStyle
import com.example.expressivelauncher.data.IconHighlight
import android.os.Build
import io.github.fletchmckee.liquid.liquid
import com.example.expressivelauncher.ui.LocalBadges
import com.example.expressivelauncher.ui.LocalRepo
import com.example.expressivelauncher.ui.LocalSettings
import com.example.expressivelauncher.ui.LocalWallpaperLight

/**
 * Готовые формы значка: `MaterialShapes.*.toShape()` создаёт объект заново, а значок запрашивает форму
 * при каждой композиции — при прокрутке меню приложений это сотни объектов в секунду. Форма неизменна,
 * поэтому строим её один раз на [IconShape].
 */
private val composeShapes = HashMap<IconShape, Shape>()

/** Цвет рисунка тематических значков «Авто»: контрастный к выбранному фону. */
private const val THEMED_FG_AUTO = -1

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun IconShape.toComposeShape(): Shape {
    composeShapes[this]?.let { return it }
    val shape = when (this) {
        IconShape.CIRCLE -> CircleShape
        IconShape.SQUIRCLE -> RoundedCornerShape(percent = 34)
        IconShape.ROUNDED -> RoundedCornerShape(percent = 22)
        IconShape.COOKIE_9 -> MaterialShapes.Cookie9Sided.toShape()
        IconShape.COOKIE_12 -> MaterialShapes.Cookie12Sided.toShape()
        IconShape.CLOVER_4 -> MaterialShapes.Clover4Leaf.toShape()
        IconShape.FLOWER -> MaterialShapes.Flower.toShape()
        IconShape.SUNNY -> MaterialShapes.Sunny.toShape()
        IconShape.PENTAGON -> MaterialShapes.Pentagon.toShape()
        IconShape.GEM -> MaterialShapes.Gem.toShape()
        IconShape.PILL -> MaterialShapes.Pill.toShape()
        IconShape.PUFFY -> MaterialShapes.Puffy.toShape()
        IconShape.IOS -> IosIconShape
        IconShape.CONTINUOUS -> com.example.expressivelauncher.ui.home.ContinuousSquircle.toShape()
    }
    composeShapes[this] = shape
    return shape
}

/** Как именно выглядит значок при текущих настройках; один расчёт на стол и на анимацию запуска. */
@Immutable
class IconLook(
    val image: ImageBitmap,
    val background: Color,
    val filter: ColorFilter?,
    val clip: Boolean,
    val accent: Int,
    /** Доля стороны, на которую рисунок отступает от края подложки (логотип на стеклянной плашке). */
    val inset: Float = 0f,
    /** Блики по кромке (тема Liquid Glass). */
    val highlight: IconHighlight = IconHighlight.OFF,
    val highlightStrength: Float = 0f,
    /** Ключ готового растра в [IconBitmaps]: одинаковый вид — один растр на всё приложение. */
    val cacheKey: String,
    val themedForeground: Color? = null,
    val tileBackground: Color = background,
    val tileImage: ImageBitmap? = null,
)

/** Кэш расчёта внешнего вида значков: ограниченный размер, чтобы не удерживать вытесненные растры в памяти. */
private val iconLookCache = android.util.LruCache<String, IconLook>(24)

/** Кэш общих шейдеров бликов по размеру и силе: все значки одного размера делят один Shader. */
private val iconSpecularCache = android.util.LruCache<Long, android.graphics.Shader>(24)

/** Кэш контуров фигур значков по (форма, размер, плотность): исключает повторные Bezier-расчёты на UI-потоке при скролле. */
private val iconPathCache = android.util.LruCache<Long, android.graphics.Path>(32)

private fun cachedIconPath(
    iconShape: IconShape,
    shape: Shape,
    pixels: Int,
    density: androidx.compose.ui.unit.Density,
): android.graphics.Path {
    val key = (iconShape.ordinal.toLong() shl 40) or
        (pixels.coerceIn(1, 4095).toLong() shl 20) or
        ((density.density * 100f).toInt().coerceIn(1, 1048575).toLong())
    iconPathCache.get(key)?.let { return android.graphics.Path(it) }
    val px = pixels.toFloat()
    val outline = shape.createOutline(androidx.compose.ui.geometry.Size(px, px), androidx.compose.ui.unit.LayoutDirection.Ltr, density)
    val built = Path().apply { addOutline(outline) }.asAndroidPath()
    iconPathCache.put(key, built)
    return android.graphics.Path(built)
}

private enum class IconLight { CLEAR_EDGE, COLOR_EDGE, GLOSS, BEVEL }

private fun iconLight(kind: IconLight, w: Float, h: Float, strength: Float): android.graphics.Shader {
    val wi = w.toInt().coerceIn(1, 2047)
    val hi = h.toInt().coerceIn(1, 2047)
    val sq = (strength * 100f).toInt().coerceIn(0, 255)
    val key = (kind.ordinal.toLong() shl 48) or (wi.toLong() shl 32) or (hi.toLong() shl 16) or sq.toLong()
    return iconSpecularCache.get(key) ?: when (kind) {
        IconLight.CLEAR_EDGE -> Specular.cornerRim(w, h, strength, rim = 0f)
        IconLight.COLOR_EDGE -> Specular.colorEdge(w, h, strength)
        IconLight.GLOSS -> Specular.innerGloss(w, h, strength)
        IconLight.BEVEL -> Specular.bevel(w, h, strength)
    }.also { iconSpecularCache.put(key, it) }
}

/**
 * [glass] — тема Liquid Glass: стиль и блики берутся из её настроек. Значки из icon pack
 * получают те же блики и стили поверх своей картинки.
 */
fun iconLook(
    icon: AppIcon?,
    settings: Settings,
    colors: ColorScheme,
    glass: Boolean = false,
    appStyle: AppStyle? = null,
    forceMask: Boolean = false,
): IconLook? {
    icon ?: return null
    val id = System.identityHashCode(icon)
    val highlight = if (glass) settings.glassIconHighlight else IconHighlight.OFF
    val strength = settings.glassHighlightStrength
    val dark = colors.surface.luminance() < 0.5f
    val lookupKey = "$id|$glass|${settings.glassIconStyle.ordinal}|${highlight.ordinal}|${(strength * 100).toInt()}|" +
        "$dark|${colors.primary.toArgb()}|${colors.primaryFixed.toArgb()}|${colors.surface.toArgb()}|" +
        "${settings.themedIcons}|${settings.themedIconColors}|${settings.themedIconFgColors}|${settings.iconThemeMask}|" +
        "$forceMask|${appStyle?.shape}|${appStyle?.themedBackground}|${appStyle?.themedForeground}"
    iconLookCache.get(lookupKey)?.let { return it }
    val masked = forceMask || appStyle?.shape != null || !(icon.custom && !settings.iconThemeMask)
    val hl = "$highlight|$strength"
    if (glass && settings.glassIconStyle != GlassIconStyle.NORMAL) {
        val clear = settings.glassIconStyle == GlassIconStyle.CLEAR
        // Transparent icons keep their logo in one ink even without an Android monochrome layer.
        val plate = when {
            clear -> transparentIconPlate(dark)
            dark -> androidx.compose.ui.graphics.lerp(Color.Black, colors.primary, 0.22f).copy(alpha = 0.9f)
            else -> colors.primaryContainer.copy(alpha = 0.92f)
        }
        val mono = icon.mono
        val glyph = if (dark) colors.primary else colors.onPrimaryContainer
        val image: ImageBitmap
        val filter: ColorFilter?
        val inset: Float
        when {
            clear && mono != null -> {
                image = mono
                filter = ColorFilter.tint(if (dark) Color(0xFFF9FAFF) else Color(0xFF20222A))
                inset = 0.045f
            }
            clear -> {
                image = icon.fg ?: icon.image
                val ink = if (dark) Color(0xFFF9FAFF) else Color(0xFF20222A)
                filter = clearMarkFilter(ink, Color(icon.backgroundColor ?: icon.accent).luminance() > 0.42f)
                inset = if (icon.fg != null) 0.045f else 0.14f
            }
            mono != null -> { image = mono; filter = ColorFilter.tint(glyph); inset = 0f }
            else -> { image = icon.image; filter = duotoneFilter(plate.copy(alpha = 1f), glyph); inset = 0.12f }
        }
        return IconLook(
            image = image, background = plate, filter = filter, clip = true, accent = plate.copy(alpha = 1f).toArgb(),
            inset = inset, highlight = highlight, highlightStrength = strength,
            cacheKey = "g$id|${settings.glassIconStyle}|${plate.toArgb()}|${glyph.toArgb()}|$hl",
        ).also { iconLookCache.put(lookupKey, it) }
    }
    // Без собственного монохромного слоя перекрашиваем исходный значок в два цвета.
    val themed = settings.themedIcons && icon.mono != null
    val duotone = settings.themedIcons && !themed
    // Цвета тематических значков — по «фиксированным» тонам палитры (одинаковым в светлой и тёмной теме), как у Pixel:
    // в тёмной теме — тёмная акцентная плашка (тон 30) и светлый рисунок (тон 90), в светлой — наоборот.
    // Контраст тонов 30 и 90 высокий: рисунок хорошо виден. Раньше плашка и рисунок были близких тонов
    // Свой тёмный акцент: плашки тёмные и в светлой теме — иначе тёмно-красный превращался в розовые значки
    val darkPlate = dark || com.example.expressivelauncher.ui.theme.prefersDarkPlates(settings)
    // Цвета на выбор (Expressive): фон и рисунок настраиваются отдельно. Каждый вариант — это цвет фона
    // из первого списка: выбрав «Как док» для рисунка, получаешь ровно цвет плашки дока.
    fun colorFor(mode: Int): Color = when (mode) {
        0 -> if (darkPlate) colors.onPrimaryFixedVariant else colors.primaryFixed
        // Второстепенный цвет: фиксированные тона роли secondary — та же логика, что у «Палитры», но другой оттенок
        3 -> if (darkPlate) colors.onSecondaryFixedVariant else colors.secondaryFixed
        else -> com.example.expressivelauncher.ui.theme.themedIconColor(colors.primary, dark, mode)
    }
    val customBg = appStyle?.themedBackground?.let { Color(it).copy(alpha = 1f) }
    val themedBg = customBg ?: colorFor(settings.themedIconColors)
    // «Авто» — контрастный к фону рисунок, как раньше: иначе он может слиться с плашкой
    val autoFg = when (settings.themedIconColors) {
        0 -> if (darkPlate) colors.primaryFixed else colors.onPrimaryFixedVariant
        3 -> if (darkPlate) colors.secondaryFixed else colors.onSecondaryFixedVariant
        else -> com.example.expressivelauncher.ui.theme.themedIconPair(colors.primary, dark, settings.themedIconColors).second
    }
    val fgMode = settings.themedIconFgColors
    val defaultFg = if (fgMode == THEMED_FG_AUTO) autoFg else colorFor(fgMode)
    val themedFg = appStyle?.themedForeground?.let { Color(it).copy(alpha = 1f) }
        ?: if (customBg != null || defaultFg == themedBg) {
            if (themedBg.luminance() > 0.179f) Color.Black else Color.White
        } else defaultFg
    // Перекраска значка без тематической версии — в те же два цвета, что у тематических. Фон значка (то, чего в нём
    // больше, — по среднему цвету) становится плашкой, рисунок — цветом рисунка. Раньше светлый фон значка уходил в
    // цвет рисунка, и такие значки выглядели «вывернутыми» и другого цвета, чем остальные
    val iconLight = icon.accent != 0 && Color(icon.accent).luminance() > 0.45f
    val duoBase = if (icon.legacy || icon.custom) lerp(themedBg, themedFg, 0.45f) else themedBg
    val duoDarkTo = if (iconLight) themedFg else duoBase
    val duoLightTo = if (iconLight) duoBase else themedFg
    val bg = when {
        themed -> themedBg
        duotone -> themedBg
        icon.legacy -> colors.surfaceContainerHighest
        else -> colors.surfaceVariant
    }
    val tileBackground = if (settings.themedIcons || icon.legacy) bg else
        (icon.backgroundColor ?: icon.accent.takeIf { it != 0 })?.let { Color(it) } ?: bg
    return IconLook(
        image = if (themed) icon.mono!! else icon.image,
        background = bg,
        filter = when {
            themed -> ColorFilter.tint(themedFg)
            duotone -> duotoneFilter(duoDarkTo, duoLightTo)
            else -> null
        },
        clip = themed || duotone || masked,
        accent = if (themed || duotone) bg.toArgb() else icon.accent,
        highlight = highlight,
        highlightStrength = strength,
        cacheKey = "n$id|$themed|$duotone|${bg.toArgb()}|${themedFg.toArgb()}|$iconLight|$masked|$hl",
        themedForeground = themedFg.takeIf { settings.themedIcons },
        tileBackground = tileBackground,
        tileImage = icon.fg.takeIf { !themed && !duotone },
    ).also { iconLookCache.put(lookupKey, it) }
}

/** Переводит значок в два цвета темы: тёмные места — в [dark], светлые — в [light]. */
// Preserve detail on illustrations by mapping luminance to opacity. Alpha bounds
// the result, so even fully opaque legacy artwork lets the glass show through.
internal fun clearMarkFilter(ink: Color, lightPlate: Boolean): ColorFilter {
    val gain = if (lightPlate) -0.78f else 0.78f
    return ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(
        0f, 0f, 0f, 0f, ink.red * 255f,
        0f, 0f, 0f, 0f, ink.green * 255f,
        0f, 0f, 0f, 0f, ink.blue * 255f,
        gain * 0.30f, gain * 0.59f, gain * 0.11f, if (lightPlate) 0.94f else 0.16f, 0f,
    )))
}

private fun duotoneFilter(dark: Color, light: Color): ColorFilter {
    val dr = light.red - dark.red
    val dg = light.green - dark.green
    val db = light.blue - dark.blue
    val m = floatArrayOf(
        dr * 0.30f, dr * 0.59f, dr * 0.11f, 0f, dark.red * 255f,
        dg * 0.30f, dg * 0.59f, dg * 0.11f, 0f, dark.green * 255f,
        db * 0.30f, db * 0.59f, db * 0.11f, 0f, dark.blue * 255f,
        0f, 0f, 0f, 1f, 0f,
    )
    return ColorFilter.colorMatrix(ColorMatrix(m))
}

/**
 * Готовые растры значков: один на вид и размер, на всё приложение. Значок каждый кадр рисуется одной
 * картинкой. Раньше он рисовался сложным контуром с шейдером, и Skia на каждом кадре растеризовала маску
 * на процессоре и заново грузила её в видеопамять: в трассе ~1200 загрузок текстур в секунду.
 * Растры аппаратные (Bitmap.createBitmap(Picture)) и Java-кучу не занимают.
 */
object IconBitmaps {
    private val cache = object : android.util.LruCache<String, ImageBitmap>(6 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap): Int = value.width * value.height * 4
    }

    /** Два фоновых потока для рендера значков: ускоряет первичную прорисовку меню приложений без нагрузки на UI. */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val renderDispatcher = kotlinx.coroutines.Dispatchers.Default.limitedParallelism(2)

    fun get(key: String): ImageBitmap? = cache.get(key)
    fun put(key: String, bitmap: ImageBitmap) { cache.put(key, bitmap) }
    fun trimToSize(maxBytes: Int) {
        if (maxBytes <= 0) cache.evictAll() else cache.trimToSize(maxBytes)
        iconLookCache.evictAll()
        iconSpecularCache.evictAll()
    }
    fun clear() {
        cache.evictAll()
        iconLookCache.evictAll()
        iconSpecularCache.evictAll()
        iconPathCache.evictAll()
    }

    /**
     * Рисует [draw] в программный растр на фоновом потоке, затем переносит в аппаратную текстуру
     * (без Picture/ImageReader и лишних Vulkan scratch-буферов) и сразу освобождает временный растр.
     */
    fun render(w: Int, h: Int, draw: (android.graphics.Canvas) -> Unit): ImageBitmap? {
        if (w <= 0 || h <= 0) return null
        val soft = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        return try {
            draw(android.graphics.Canvas(soft))
            if (Build.VERSION.SDK_INT >= 28) {
                val hw = soft.copy(Bitmap.Config.HARDWARE, false)
                if (hw != null) {
                    soft.recycle()
                    hw.asImageBitmap()
                } else {
                    soft.asImageBitmap()
                }
            } else {
                soft.asImageBitmap()
            }
        } catch (_: Throwable) {
            soft.recycle()
            null
        }
    }
}

/** Кисти одного значка заданного размера: создаются в кэше отрисовки, а не на каждом кадре. */
internal class IconPainter(
    private val look: IconLook,
    private val w: Float,
    private val h: Float,
    private val stroke: Float,
    private val drawBackground: Boolean = true,
    private val softwareTarget: Boolean = false,
) {
    // В кэше храним одноканальные маски. Для фильтра BitmapShader нужен цветной растр с альфа-каналом.
    // Если рендерим в программный Canvas, аппаратный растр (если вдруг попался) копируем в ARGB_8888 и потом освобождаем.
    private val rawBitmap = (if (drawBackground) look.image else look.tileImage ?: look.image).asAndroidBitmap()
    private val ownsBitmap: Boolean
    private val bitmap: Bitmap = when {
        rawBitmap.config == Bitmap.Config.ALPHA_8 -> {
            ownsBitmap = true
            rawBitmap.copyIconMask()
        }
        softwareTarget && Build.VERSION.SDK_INT >= 26 && rawBitmap.config == Bitmap.Config.HARDWARE -> {
            val copied = rawBitmap.copy(Bitmap.Config.ARGB_8888, false)
            ownsBitmap = copied != null
            copied ?: rawBitmap
        }
        else -> {
            ownsBitmap = false
            rawBitmap
        }
    }

    fun dispose() {
        if (ownsBitmap) bitmap.recycle()
    }
    private val bg = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = look.background.toArgb() }
    private val image = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG).apply {
        if (look.clip) {
            shader = android.graphics.BitmapShader(bitmap, android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP).apply {
                setLocalMatrix(android.graphics.Matrix().apply { setScale(w / bitmap.width, h / bitmap.height) })
            }
        }
        colorFilter = look.filter?.asAndroidColorFilter()
    }
    private val transparent = look.background.alpha < 0.5f
    private val rim: android.graphics.Paint? = when (look.highlight) {
        IconHighlight.OFF -> null
        IconHighlight.CORNERS -> android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            style = android.graphics.Paint.Style.STROKE
            strokeWidth = stroke
            // Только углы: общий кэшированный Shader для всех иконок одного размера
            shader = iconLight(if (transparent) IconLight.CLEAR_EDGE else IconLight.COLOR_EDGE, w, h, look.highlightStrength)
        }
        IconHighlight.FULL -> android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            style = android.graphics.Paint.Style.STROKE
            strokeWidth = stroke
            color = android.graphics.Color.argb((0.6f * look.highlightStrength * 255f).toInt().coerceIn(0, 255), 255, 255, 255)
        }
    }
    private val gloss: android.graphics.Paint? = if (look.highlight == IconHighlight.CORNERS) {
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            shader = iconLight(IconLight.GLOSS, w, h, look.highlightStrength)
            alpha = if (transparent) 255 else 36
        }
    } else null
    // The shallow inner bevel is baked once with the artwork, even for opaque icons.
    private val bevel = if (gloss != null && drawBackground && look.highlightStrength > 0f) {
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            style = android.graphics.Paint.Style.STROKE
            shader = iconLight(IconLight.BEVEL, w, h, look.highlightStrength)
            // Overlay retains the hue of the plate along the soft shoulder.
            if (!transparent) xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.OVERLAY)
        }
    } else null
    private val dst = android.graphics.RectF(0f, 0f, w, h)

    fun draw(c: android.graphics.Canvas, outline: android.graphics.Path) {
        if (!look.clip) {
            // Значок из icon pack без маски: своя форма, блики всё равно по маске темы
            c.drawBitmap(bitmap, null, dst, image)
        } else {
            if (drawBackground) c.drawPath(outline, bg)
            if (look.inset > 0f) {
                val k = 1f - 2f * look.inset
                c.save()
                c.scale(k, k, w / 2f, h / 2f)
                c.drawPath(outline, image)
                c.restore()
            } else {
                c.drawPath(outline, image)
            }
            // На растянутой ячейке плашку и её кромку рисует сама ячейка: вторая обводка вокруг
            // рисунка выглядела как «обводка приложения» внутри контура
            if (drawBackground) gloss?.let { c.drawPath(outline, it) }
        }
        bevel?.let {
            // Overlapping bands decay inwards. Both stay inside the silhouette.
            for (i in 2 downTo 1) {
                val width = minOf(stroke * (1f + 0.55f * i), w * 0.12f)
                val k = 1f - width / w
                it.strokeWidth = width / k
                it.alpha = if (transparent) {
                    if (i == 2) 14 else 32
                } else if (i == 2) 10 else 22
                c.save()
                c.scale(k, k, w / 2f, h / 2f)
                c.drawPath(outline, it)
                c.restore()
            }
        }
        if (drawBackground) rim?.let {
            // Обводка целиком внутри значка: контур чуть уменьшается на толщину линии
            val k = 1f - stroke / w
            c.save()
            c.scale(k, k, w / 2f, h / 2f)
            c.drawPath(outline, it)
            c.restore()
        }
    }
}

/**
 * Иконка приложения: растр + выбранная форма + тематические цвета или стиль Liquid Glass.
 * В обычном состоянии рисуется одной готовой картинкой из [IconBitmaps]. Контур рисуется вживую
 * только пока фигура морфится под пальцем.
 * [morph] — прогресс морфинга фигуры под пальцем; читается только при рисовании.
 */
@Composable
internal fun rememberAppIconLook(
    app: AppInfo,
    appStyle: AppStyle? = AppStyles.of(app.key),
    forceMask: Boolean = false,
    needFg: Boolean = false,
): IconLook? {
    val settings = LocalSettings.current
    val repo = LocalRepo.current
    val epoch = repo.iconEpoch
    val colors = MaterialTheme.colorScheme
    val spec = com.example.expressivelauncher.ui.theme.LocalThemeSpec.current
    val needMono = settings.themedIcons || (spec.glass && settings.glassIconStyle != GlassIconStyle.NORMAL)
    val wantFg = needFg || (spec.glass && settings.glassIconStyle == GlassIconStyle.CLEAR)
    // Состояние привязано к ключу приложения; при смене темы старый значок остаётся, пока не готов новый
    var loaded by remember(app.key) { mutableStateOf(repo.cachedIcon(app, needMono = needMono, needFg = wantFg)) }
    LaunchedEffect(app.key, epoch, needMono, wantFg) {
        loaded = repo.cachedIcon(app, needMono = needMono, needFg = wantFg)
            ?: repo.icon(app, needMono = needMono, needFg = wantFg)
            ?: loaded
    }
    val icon = loaded
    return remember(
        icon, settings.themedIcons, settings.themedIconColors, settings.themedIconFgColors, settings.iconThemeMask, colors, spec.glass,
        settings.glassIconStyle, settings.glassIconHighlight, settings.glassHighlightStrength,
        settings.colorSource, settings.seedColor, appStyle?.themedBackground, appStyle?.themedForeground, appStyle?.shape, forceMask,
    ) { iconLook(icon, settings, colors, spec.glass, appStyle, forceMask) }
}

internal fun transparentIconPlate(dark: Boolean) =
    if (dark) Color(0xFF111827).copy(alpha = 0.12f) else Color.White.copy(alpha = 0.30f)

private class IconRefraction(
    val lens: IconLens, val screenWidth: Float, val power: Float,
) {
    private var bounds by mutableStateOf(Rect.Zero)
    val location = Modifier.onGloballyPositioned {
        val end = Offset(it.size.width.toFloat(), it.size.height.toFloat())
        bounds = Rect(it.localToWindow(Offset.Zero), it.localToWindow(end))
    }

    fun draw(canvas: android.graphics.Canvas, mask: android.graphics.Path, size: androidx.compose.ui.geometry.Size) {
        if (Build.VERSION.SDK_INT >= 33) lens.draw(canvas, mask, bounds, size, screenWidth, power, 0.90f)
    }
}

@Composable
private fun rememberIconRefraction(): IconRefraction? {
    val settings = LocalSettings.current
    if (Build.VERSION.SDK_INT < 33 || settings.glassIconStyle != GlassIconStyle.CLEAR ||
        !com.example.expressivelauncher.ui.theme.LocalThemeSpec.current.glass ||
        com.example.expressivelauncher.ui.LocalFx.current.lite || settings.glassFluidity <= 0f
    ) return null
    // Identical softened wallpaper on home, in the dock and on tiles.
    val frame = WallpaperBlur.clear ?: return null
    val width = LocalWindowInfo.current.containerSize.width.toFloat()
    return remember(frame, width, settings.glassFluidity) {
        frame.iconLens?.let {
            IconRefraction(it, width, (settings.glassFluidity / 1.5f).coerceIn(0f, 1.7f))
        }
    }
}

@Composable
internal fun Modifier.appTileSurface(shape: Shape, color: Color): Modifier {
    val lens = rememberIconRefraction()
    val base = if (lens == null) this else then(lens.location).drawWithCache {
        val mask = Path().apply {
            addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache))
        }.asAndroidPath()
        onDrawBehind { drawIntoCanvas { lens.draw(it.nativeCanvas, mask, size) } }
    }
    return base.background(color, shape).glassIconEdge(shape)
}

@Composable
fun AppIconImage(
    app: AppInfo,
    size: Dp,
    modifier: Modifier = Modifier,
    showBadge: Boolean = true,
    morph: (() -> Float)? = null,
    look: IconLook? = null,
    onTile: Boolean = false,
    useGlobalStyle: Boolean = false,
    // Grid callers resolve and constrain the personal size before measuring the cell.
    applyAppScale: Boolean = true,
) {
    val settings = LocalSettings.current
    val fx = com.example.expressivelauncher.ui.LocalFx.current
    val colors = MaterialTheme.colorScheme
    val spec = com.example.expressivelauncher.ui.theme.LocalThemeSpec.current
    val appStyle = if (useGlobalStyle) null else AppStyles.of(app.key)
    val forceMask = useGlobalStyle && settings.activeIconTheme.isEmpty()
    val effectiveLook = look ?: rememberAppIconLook(app, appStyle, forceMask, needFg = onTile)
    val styleScale = if (applyAppScale) appStyle?.scale ?: 1f else 1f
    val pressMorph = if (spec.morph && !fx.lite && !fx.reducedAnim) morph else null
    val iconShape = appStyle?.shape ?: settings.iconShape
    val shape = iconShape.toComposeShape()
    val badge = if (showBadge && settings.showBadges) LocalBadges.current.value[app.packageName] ?: 0 else 0
    val density = androidx.compose.ui.platform.LocalDensity.current
    // Плашка, полупрозрачная заливка, рисунок и кромка кэшируются вместе.
    // Обои и единственная линза дока остаются под растром и двигаются независимо.
    val pixels = with(density) { size.roundToPx() }.coerceAtLeast(1)
    val px = pixels.toFloat()
    val drawBackground = !onTile
    val stroke = with(density) { Specular.edgeDp.dp.toPx() }
    val key = effectiveLook?.let { "${it.cacheKey}|$iconShape|$pixels|$drawBackground|$stroke" }
    // Готовый растр рендерится в фоне: при прокрутке меню приложений главный поток
    // не ждёт видеокарту ради каждого нового значка. Пока растра нет, значок рисуется контуром, как раньше
    // Растр хранится вместе со своим ключом вида. Состояние produceState переживает смену ключа, и раньше
    // после смены темы значок на сетке стола видел «растр уже есть» и навсегда оставался в старом стиле
    var renderFailed by androidx.compose.runtime.remember(key) { androidx.compose.runtime.mutableStateOf(false) }
    val rendered by androidx.compose.runtime.produceState(key?.let { k -> IconBitmaps.get(k)?.let { k to it } }, key) {
        val k = key ?: return@produceState
        if (value?.first == k) return@produceState
        IconBitmaps.get(k)?.let { value = k to it; return@produceState }
        val l = effectiveLook ?: return@produceState
        // Берём готовый снимок контура из кэша (без повторной генерации кривых на UI-потоке).
        val path = cachedIconPath(iconShape, shape, pixels, density)
        val bitmap = kotlinx.coroutines.withContext(IconBitmaps.renderDispatcher) {
            IconBitmaps.get(k) ?: run {
                val painter = IconPainter(l, px, px, stroke, drawBackground, softwareTarget = true)
                try {
                    IconBitmaps.render(pixels, pixels) { painter.draw(it, path) }?.also { IconBitmaps.put(k, it) }
                } finally {
                    painter.dispose()
                }
            }
        }
        if (bitmap != null) value = k to bitmap else renderFailed = true
    }
    // Растр от прошлого вида не показывается: пока новый не готов, ждём 1 кадр фонового рендера без двойной загрузки в GPU
    val ready = rendered?.takeIf { it.first == key }?.second

    // Library icons sit on an already frosted card. Never punch through it to wallpaper.
    val lens = if (drawBackground && !useGlobalStyle) rememberIconRefraction() else null
    val located = lens?.location ?: Modifier
    val iconDrawMod = located.drawWithCache {
        if (ready != null && pressMorph == null && lens == null) {
            return@drawWithCache onDrawBehind { drawImage(ready) }
        }
        val path = if (ready != null && lens == null) null else {
            val side = this@drawWithCache.size.width.toInt().coerceAtLeast(1)
            if (kotlin.math.abs(this@drawWithCache.size.width - this@drawWithCache.size.height) < 1f) {
                cachedIconPath(iconShape, shape, side, this@drawWithCache)
            } else {
                Path().apply {
                    addOutline(shape.createOutline(this@drawWithCache.size, layoutDirection, this@drawWithCache))
                }.asAndroidPath()
            }
        }
        val w = this.size.width
        val h = this.size.height
        val l = effectiveLook
        val painter by lazy(LazyThreadSafetyMode.NONE) {
            l?.let { IconPainter(it, w, h, stroke, drawBackground) }
        }
        val bitmap = ready
        val failed = renderFailed
        val morphPath by lazy(LazyThreadSafetyMode.NONE) { android.graphics.Path() }
        val morphMatrix by lazy(LazyThreadSafetyMode.NONE) { android.graphics.Matrix().apply { setScale(w, h) } }
        onDrawBehind {
            if (l == null) return@onDrawBehind
            val m = pressMorph?.invoke() ?: 0f
            if (m <= 0.001f && bitmap != null && lens == null) {
                drawImage(bitmap)
                return@onDrawBehind
            }
            val outline = if (m > 0.001f) {
                morphPath.rewind()
                ShapeMorphs.press(iconShape).toPath(m.coerceIn(0f, 1f), morphPath)
                morphPath.transform(morphMatrix)
                morphPath
            } else path ?: return@onDrawBehind
            if (lens != null) drawIntoCanvas { lens.draw(it.nativeCanvas, outline, this.size) }
            if (m <= 0.001f && bitmap != null) drawImage(bitmap)
            else if (m > 0.001f || failed) drawIntoCanvas { painter?.draw(it.nativeCanvas, outline) }
        }
    }

    Box(
        modifier.size(size)
            .then(if (styleScale != 1f) Modifier.graphicsLayer { scaleX = styleScale; scaleY = styleScale } else Modifier)
            .then(iconDrawMod),
    ) {
        if (app.isWork) {
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .size(size * 0.34f)
                    .clip(CircleShape)
                    .background(colors.tertiary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Work, null, tint = colors.onTertiary, modifier = Modifier.size(size * 0.22f))
            }
        }
        if (badge > 0) {
            // Expressive: счётчик цветом акцента с каймой; Liquid Glass: стеклянная рубиновая капля с бликами
            val accentBadge = spec.accentChrome
            val glassBadge = spec.glass
            val ac = com.example.expressivelauncher.ui.theme.accentColors()
            val badgeMod = if (glassBadge && settings.glassReferenceLayout) {
                Modifier.align(Alignment.TopEnd)
                    .offset(size * (13f / 64f), -size * (12f / 64f))
                    .size(size * (24f / 64f))
                    .background(Color(0xFFFF383C), CircleShape)
            } else if (glassBadge) {
                if (fx.lite) {
                    Modifier
                        .align(Alignment.TopEnd)
                        .offset(size * 0.06f, -size * 0.06f)
                        .size(size * 0.34f)
                        .clip(CircleShape)
                        .background(Color(0xFFE53935))
                } else {
                    Modifier
                        .align(Alignment.TopEnd)
                        .offset(size * 0.06f, -size * 0.06f)
                        .size(size * 0.34f)
                        .clip(CircleShape)
                        .background(
                            androidx.compose.ui.graphics.Brush.verticalGradient(
                                listOf(
                                    Color(0xFFFF5A52).copy(alpha = 0.86f),
                                    Color(0xFFD92B24).copy(alpha = 0.78f),
                                ),
                            ),
                        )
                        .cornerGlints(CircleShape, strength = 0.95f, baseRim = 0.34f)
                }
            } else {
                Modifier
                    .align(Alignment.TopEnd)
                    // Счётчик выступает за угол, как значок M3, но лишь настолько, чтобы его не срезали
                    // границы списков: целиком внутри плитки он сидел слишком близко к значку
                    .offset(size * 0.05f, -size * 0.05f)
                    .size(size * if (accentBadge) 0.36f else 0.3f)
                    .clip(CircleShape)
                    .background(if (accentBadge) ac.field else colors.error)
                    .padding(if (accentBadge) size * 0.03f else 0.dp)
                    .clip(CircleShape)
                    .background(if (accentBadge) ac.pill else colors.error)
            }
            Box(badgeMod, contentAlignment = Alignment.Center) {
                // Высота строки = размер шрифта и центрирование по ней: иначе цифра наследовала высоту строки
                // bodyLarge (24 sp) и сидела в кружке заметно ниже центра
                val fs = (size.value * if (glassBadge && settings.glassReferenceLayout && badge < 10) 0.24f else 0.16f).sp
                Text(
                    if (badge > 9) "9+" else badge.toString(),
                    color = when {
                        glassBadge -> Color.White
                        accentBadge -> ac.onPill
                        else -> colors.onError
                    },
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = fs,
                        lineHeight = fs,
                        shadow = if (glassBadge && !fx.lite) Shadow(Color.Black.copy(alpha = 0.42f), offset = androidx.compose.ui.geometry.Offset(0f, 1f), blurRadius = 0f) else null,
                        lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(
                            androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center,
                            androidx.compose.ui.text.style.LineHeightStyle.Trim.Both,
                        ),
                    ),
                    maxLines = 1,
                    // Цифры визуально «тяжелее» снизу: чуть выше геометрического центра кружок читается ровнее
                    modifier = Modifier.offset(y = -size * 0.02f),
                )
            }
        }
    }
}

// Тень без гауссова размытия рисуется прямо из глиф-атласа без десятков Skia Vulkan scratch-текстур
private val labelShadow = Shadow(Color.Black.copy(alpha = 0.65f), offset = androidx.compose.ui.geometry.Offset(0f, 1.5f), blurRadius = 0f)
private val liteLabelShadow = Shadow(Color.Black.copy(alpha = 0.72f), offset = androidx.compose.ui.geometry.Offset(0f, 1.5f), blurRadius = 0f)

@Composable
fun AppLabel(text: String, modifier: Modifier = Modifier, onWallpaper: Boolean = false, lines: Int = 1, color: Color = Color.Unspecified) {
    val settings = LocalSettings.current
    val reference = onWallpaper && settings.glassReferenceLayout && settings.glassPhoneIconDp != null
    val lightWallpaper = LocalWallpaperLight.current && !reference
    val lite = com.example.expressivelauncher.ui.LocalFx.current.lite
    Text(
        text = text,
        modifier = modifier.padding(horizontal = 2.dp),
        style = MaterialTheme.typography.labelMedium.let {
            val scaled = if (reference) it.copy(
                fontSize = 12.sp * settings.labelScale, lineHeight = 14.sp * settings.labelScale,
                letterSpacing = 0.sp,
            ) else it.copy(fontSize = it.fontSize * settings.labelScale)
            if (onWallpaper && !lightWallpaper) scaled.copy(shadow = if (lite) liteLabelShadow else labelShadow) else scaled
        },
        color = when {
            color != Color.Unspecified -> color
            !onWallpaper -> MaterialTheme.colorScheme.onSurface
            lightWallpaper -> Color(0xFF1B1B1F)
            else -> Color.White
        },
        maxLines = lines,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
    )
}

/** The installed application icon, including the adaptive background and foreground. */
@Composable
internal fun LauncherBrandIcon(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val icon = remember(context) {
        context.applicationInfo.loadIcon(context.packageManager).toBitmap(256, 256).asImageBitmap()
    }
    Image(icon, contentDescription = null, modifier = modifier)
}
