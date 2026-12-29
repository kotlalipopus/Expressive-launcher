package com.example.expressivelauncher.ui.components

import android.graphics.BitmapShader
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.expressivelauncher.data.Settings

@Composable
internal fun DockSurface(
    shape: Shape,
    modifier: Modifier,
    glass: Boolean = true,
    // Панель планшета сохраняет Surface с её обрезкой и обработкой касаний.
    surfaceColor: Color? = null,
    elevation: Dp = 0.dp,
    content: @Composable () -> Unit,
) {
    // The dock and a large folder use the same material. Only the clipping shape differs.
    val background = if (glass) modifier.liquidGlass(shape, shadow = false, depth = GlassDepth.HOME_TILE) else modifier
    if (surfaceColor != null) {
        Surface(modifier = background, shape = shape, color = surfaceColor, shadowElevation = elevation, content = content)
    } else {
        Box(background, propagateMinConstraints = true) { content() }
    }
}

/** Миниатюра в настройках. Кадрируем как Image с ContentScale.Crop в карточке, независимо от окна. */
@Composable
internal fun Modifier.previewGlassDock(
    settings: Settings,
    shape: Shape,
    wallpaper: ImageBitmap?,
    card: IntSize,
    bottom: Dp,
): Modifier {
    val dark = androidx.compose.material3.MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val fill = (if (dark) Color(0xFF0C0D10) else Color.White)
        .copy(alpha = (settings.glassOpacity * 0.3f).coerceIn(0.03f, 0.5f))
    val rim = panelEdge(shape, settings.glassHighlightStrength)
    if (Build.VERSION.SDK_INT < 33 || wallpaper == null || card.width < 1 || card.height < 1) {
        return rim.background(fill, shape)
    }
    return rim.drawWithCache {
        val scale = maxOf(card.width.toFloat() / wallpaper.width, card.height.toFloat() / wallpaper.height)
        val left = (size.width - wallpaper.width * scale) / 2f
        val top = (card.height - wallpaper.height * scale) / 2f - (card.height - bottom.toPx() - size.height)
        val source = BitmapShader(wallpaper.asAndroidBitmap(), Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
            setFilterMode(BitmapShader.FILTER_MODE_LINEAR)
            setLocalMatrix(Matrix().apply {
                setScale(scale, scale)
                postTranslate(left, top)
            })
        }
        val outline = shape.createOutline(size, layoutDirection, this)
        val rounded = (outline as? androidx.compose.ui.graphics.Outline.Rounded)?.roundRect
        val radius = rounded?.topLeftCornerRadius?.x ?: size.minDimension * 0.338f
        val effect = panelShader(source, null, rounded, radius, settings.glassFluidity, settings.glassHighlightStrength, fill, depth = GlassDepth.HOME_TILE)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = effect }
        onDrawBehind {
            drawIntoCanvas { it.nativeCanvas.drawRect(0f, 0f, size.width, size.height, paint) }
        }
    }
}

/** Shares a single softened, center-cropped wallpaper across lock controls. */
internal class LockGlassWall(val image: ImageBitmap?, val layout: State<LayoutCoordinates?>) {
    val frame = image?.let { WallpaperBlur.Frame(it, scale = 1f, wallWidth = 0f) }
}

internal val LocalLockGlassWall = compositionLocalOf<LockGlassWall?> { null }

internal fun lockPhotoBounds(photo: ImageBitmap, wall: IntSize, rect: Rect): Rect {
    val scale = maxOf(wall.width.toFloat() / photo.width, wall.height.toFloat() / photo.height).coerceAtLeast(0.001f)
    val offset = Offset((wall.width - photo.width * scale) / 2f, (wall.height - photo.height * scale) / 2f)
    return Rect((rect.topLeft - offset) / scale, (rect.bottomRight - offset) / scale)
}

@Composable
@RequiresApi(33)
internal fun Modifier.lockIconGlass(source: LockGlassWall, shape: Shape, fill: Color, fluidity: Float): Modifier {
    val bounds = remember(source) { mutableStateOf(Rect.Zero) }
    val photo = source.image
    val lens = source.frame?.iconLens
    val surface = if (photo == null || lens == null || fluidity <= 0f) this else onGloballyPositioned { panel ->
        val wall = source.layout.value
        if (wall != null && wall.isAttached && panel.isAttached) {
            val end = Offset(panel.size.width.toFloat(), panel.size.height.toFloat())
            val rect = Rect(wall.localPositionOf(panel, Offset.Zero), wall.localPositionOf(panel, end))
            bounds.value = lockPhotoBounds(photo, wall.size, rect)
        }
    }.drawWithCache {
        val mask = androidx.compose.ui.graphics.Path().apply {
            addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache))
        }.asAndroidPath()
        val power = (fluidity / 1.5f).coerceIn(0f, 1.7f)
        onDrawBehind {
            drawIntoCanvas { lens.draw(it.nativeCanvas, mask, bounds.value, size, size.width, power, 0.90f, size.minDimension) }
        }
    }
    return surface.background(fill, shape).glassIconEdge(shape)
}

// One wallpaper lookup per pixel, clipped to the actual icon or lock-screen silhouette.
private const val ICON_LENS_AGSL = """
uniform shader wall;
uniform float4 window;
uniform float4 lens;
uniform float2 spanPx;

half4 main(float2 xy) {
    float2 p = xy / window.zw - 0.5;
    float2 u = p * 2.0;
    float2 u2 = u * u;
    float edge = smoothstep(0.22, 1.0, dot(u2, u2));
    // Limit the bend independently of the wallpaper mapping. Stretching a
    // notification must not pull the scenery sideways across the text.
    float2 ray = p * spanPx * (0.18 + edge * 0.32) * lens.z;
    float2 at = window.xy + (xy - ray) * lens.xy;
    return wall.eval(at) * half(lens.w);
}
"""

@RequiresApi(33)
internal class IconLens(private val frame: WallpaperBlur.Frame) {
    private val effect = RuntimeShader(ICON_LENS_AGSL).apply {
        setInputShader("wall", BitmapShader(frame.image.asAndroidBitmap(), Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
            setFilterMode(BitmapShader.FILTER_MODE_LINEAR)
        })
    }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = effect }

    fun draw(
        canvas: android.graphics.Canvas, mask: android.graphics.Path, bounds: Rect,
        size: androidx.compose.ui.geometry.Size, screenWidth: Float, power: Float, alpha: Float,
        maxSpan: Float = Float.POSITIVE_INFINITY,
    ) {
        if (bounds.isEmpty || !canvas.isHardwareAccelerated) return
        val extra = frame.wallWidth - screenWidth
        val shift = if (extra > 0f) WallpaperBlur.parallax * extra else 0f
        val s = frame.scale
        effect.setFloatUniform("window", (bounds.left + shift) * s, bounds.top * s, size.width, size.height)
        effect.setFloatUniform("spanPx", minOf(size.width, maxSpan), minOf(size.height, maxSpan))
        effect.setFloatUniform("lens", bounds.width * s / size.width, bounds.height * s / size.height, power, alpha)
        canvas.drawPath(mask, paint)
    }
}
