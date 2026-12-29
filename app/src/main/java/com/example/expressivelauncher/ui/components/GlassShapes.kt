package com.example.expressivelauncher.ui.components

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.expressivelauncher.data.Settings

// Two tangent cubic segments per corner, in units of the shorter side.
// Long straight edges flatten smoothly before the turn, including on a wide dock.
internal class GlassContour(private val span: Float, private val diagonal: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val w = size.width
        val h = size.height
        val extent = size.minDimension * span
        val mid = size.minDimension * diagonal
        val tangent = mid * 0.79f
        val edge = extent * 0.61f
        val path = Path().apply {
            moveTo(extent, 0f)
            lineTo(w - extent, 0f)
            cubicTo(w - edge, 0f, w - mid - tangent, mid - tangent, w - mid, mid)
            cubicTo(w - mid + tangent, mid + tangent, w, edge, w, extent)
            lineTo(w, h - extent)
            cubicTo(w, h - edge, w - mid + tangent, h - mid - tangent, w - mid, h - mid)
            cubicTo(w - mid - tangent, h - mid + tangent, w - edge, h, w - extent, h)
            lineTo(extent, h)
            cubicTo(edge, h, mid + tangent, h - mid + tangent, mid, h - mid)
            cubicTo(mid - tangent, h - mid - tangent, 0f, h - edge, 0f, h - extent)
            lineTo(0f, extent)
            cubicTo(0f, edge, mid - tangent, mid + tangent, mid, mid)
            cubicTo(mid + tangent, mid - tangent, edge, 0f, extent, 0f)
            close()
        }
        return Outline.Generic(path)
    }
}

/** Четверть маски 42M по границе 50% альфа-канала (экспорт 4×).
 * Диагональ проходит в 19.3 px от угла при размере 256. Те же точки у морфинга.
 */
internal object IosIconShape : Shape {
    private val quarter = floatArrayOf(
        256f, 128f, 256f, 151f, 255.94f, 167f, 255.7f, 179f,
        255.2f, 190f, 254.4f, 198.5f, 253.3f, 205f, 251.9f, 211f,
        250f, 216.5f, 247.8f, 221.5f, 245.1f, 226f, 242f, 230.2f,
        236.7f, 236.7f, 230.2f, 242f, 226f, 245.1f, 221.5f, 247.8f,
        216.5f, 250f, 211f, 251.9f, 205f, 253.3f, 198.5f, 254.4f,
        190f, 255.2f, 179f, 255.7f, 167f, 255.94f, 151f, 256f,
    )
    private val vertices = FloatArray(quarter.size * 4).apply {
        for (i in quarter.indices step 2) {
            var x = quarter[i] / 256f
            var y = quarter[i + 1] / 256f
            repeat(4) { quadrant ->
                val start = quadrant * quarter.size + i
                this[start] = x
                this[start + 1] = y
                val nextX = 1f - y
                y = x
                x = nextX
            }
        }
    }

    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Generic(Path().apply {
            moveTo(size.width, size.height * 0.5f)
            for (i in 2 until vertices.size step 2) {
                lineTo(vertices[i] * size.width, vertices[i + 1] * size.height)
            }
            close()
        })

    // Для анимации оставляем каждую вторую вершину, в том числе диагональную.
    fun morphVertices() = FloatArray(vertices.size / 2) { i -> vertices[(i / 2) * 4 + i % 2] }
}

internal val IosDockShape: Shape = GlassContour(0.46f, 0.099f)

// В макете радиус 38 при высоте 103 на телефоне и 101 на планшете.
internal const val PHONE_DOCK_RADIUS = 38f / 103f
internal const val TABLET_DOCK_RADIUS = 38f / 101f
private class DockCorner(private val fraction: Float) : androidx.compose.foundation.shape.CornerSize {
    override fun toPx(shapeSize: Size, density: Density) = shapeSize.minDimension * fraction
}

private val PhoneDockShape = RoundedCornerShape(DockCorner(PHONE_DOCK_RADIUS))
private val TabletDockShape = RoundedCornerShape(DockCorner(TABLET_DOCK_RADIUS))

internal fun Settings.glassDockShape(): Shape = when {
    !glassDockAuto -> RoundedCornerShape(dockRadius.coerceAtLeast(32).dp)
    !glassReferenceLayout -> IosDockShape
    glassTablet -> TabletDockShape
    else -> PhoneDockShape
}
