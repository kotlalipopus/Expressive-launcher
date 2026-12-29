package com.example.expressivelauncher.ui.home

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import com.example.expressivelauncher.data.GridLogic
import com.example.expressivelauncher.data.HomeItem
import com.example.expressivelauncher.data.ItemType
import com.example.expressivelauncher.data.Settings
import kotlin.math.floor

enum class DragAction { REMOVE, APP_INFO, UNINSTALL }

sealed interface DropTarget {
    /** Ячейка сетки или дока. [rect] — область подсветки в координатах окна. */
    data class Cell(val page: Int, val x: Int, val y: Int, val merge: Boolean, val rect: Rect) : DropTarget
    data class Action(val action: DragAction, val rect: Rect) : DropTarget
}

/**
 * Геометрия главного экрана в координатах окна. Обновляется при каждой композиции, а не хранится как State:
 * жесты читают актуальные значения в момент события, не вызывая лишних рекомпозиций.
 */
class HomeGeometry {
    internal lateinit var free: FreeLayout
    var items: List<HomeItem> = emptyList()
    var settings: Settings = Settings()
    var grid: Rect = Rect.Zero
    var dock: Rect = Rect.Zero
    var page: Int = 0
    val controls = HashMap<String, Rect>()
    var zones: List<Pair<DragAction, Rect>> = emptyList()
    /** Высота содержимого ячейки (значок и подпись) по факту измерения: подпись может занимать две строки. */
    val contentHeights = HashMap<String, Int>()

    val cellW: Float get() = grid.width / settings.columns
    val cellH: Float get() = grid.height / settings.rows

    /** Точка на кнопке поверх стола (строка поиска): такие касания не считаются касанием пустого места. */
    fun isOnControl(p: Offset): Boolean = controls.values.any { it.contains(p) }

    fun hitTest(p: Offset): HomeItem? {
        if (::free.isInitialized) {
            if (settings.showDock && free.changed(FREE_DOCK)) {
                val base = free.anchors[FREE_DOCK]
                if (base != null && free[FREE_DOCK].contains(p, base, free.viewport)) {
                    val local = free[FREE_DOCK].inverse(p, base, free.viewport)
                    val idx = floor((local.x - base.left) * settings.dockCount / base.width).toInt()
                    return items.firstOrNull { it.inDock && it.x == idx }
                }
            }
            if (free.hasTransforms) items.asReversed().firstOrNull {
                !it.inDock && it.page == page && free.changed(it.id) &&
                    free[it.id].contains(p, gridBounds(it), free.viewport)
            }?.let { return it }
        }
        if (settings.showDock && dock.contains(p) && (!::free.isInitialized || !free.changed(FREE_DOCK))) {
            val idx = floor((p.x - dock.left) / (dock.width / settings.dockCount)).toInt()
            return items.firstOrNull { it.inDock && it.x == idx }
        }
        if (grid.contains(p)) {
            val cx = ((p.x - grid.left) / cellW).toInt()
            val cy = ((p.y - grid.top) / cellH).toInt()
            return GridLogic.itemAt(items, page, cx, cy)?.takeUnless { ::free.isInitialized && free.changed(it.id) }
        }
        return null
    }

    fun itemBounds(item: HomeItem): Rect {
        val base = gridBounds(item)
        return if (!item.inDock && ::free.isInitialized && free.changed(item.id))
            free[item.id].bounds(base, free.viewport) else base
    }

    internal fun poseFor(item: HomeItem): FreePose =
        if (!::free.isInitialized || item.inDock) FreePose() else free[item.id]

    internal fun gridBounds(item: HomeItem): Rect = if (item.inDock) {
        val sw = dock.width / settings.dockCount
        Rect(dock.left + item.x * sw, dock.top, dock.left + (item.x + 1) * sw, dock.bottom)
    } else {
        Rect(
            Offset(grid.left + item.x * cellW, grid.top + item.y * cellH),
            Size(item.w * cellW, item.h * cellH),
        )
    }

    /** Прямоугольник самого значка внутри ячейки: из него вырастает окно приложения. */
    fun iconBounds(item: HomeItem, iconPx: Float, labelPx: Float): Rect {
        val cell = gridBounds(item)
        val cx = cell.center.x
        val content = contentHeights[item.id]?.toFloat() ?: (iconPx + labelPx)
        val top = if (item.inDock) cell.center.y - iconPx / 2f else cell.center.y - content / 2f
        val icon = Rect(cx - iconPx / 2f, top, cx + iconPx / 2f, top + iconPx)
        if (!::free.isInitialized || item.inDock || !free.changed(item.id)) return icon
        val pose = free[item.id]
        return pose.bounds(icon, free.viewport).translate(pose.transformOffset(icon.center - cell.center))
    }

    fun dropTarget(p: Offset, item: HomeItem): DropTarget? {
        zones.firstOrNull { (action, r) ->
            r.contains(p) && (action == DragAction.REMOVE || item.type == ItemType.APP)
        }?.let { return DropTarget.Action(it.first, it.second) }

        // В доке рисуются только приложения и папки: виджет 1×1 там бы просто исчез
        if (settings.showDock && (item.type == ItemType.APP || item.type == ItemType.FOLDER) && dock.contains(p)) {
            val sw = dock.width / settings.dockCount
            val fx = (p.x - dock.left) / sw
            val idx = floor(fx).toInt().coerceIn(0, settings.dockCount - 1)
            val inX = fx - idx
            // Широкая естественная зона значка (20%..80%) создаёт папку, а узкие края между значками — сдвигают соседей
            val occupant = items.firstOrNull { it.inDock && it.x == idx && it.id != item.id }
            val centerMerge = item.type == ItemType.APP && inX in 0.20f..0.80f &&
                occupant != null && (occupant.type == ItemType.APP || occupant.type == ItemType.FOLDER)
            return DropTarget.Cell(
                HomeItem.DOCK, idx, 0, centerMerge,
                if (centerMerge) itemBounds(occupant) else Rect(dock.left + idx * sw, dock.top, dock.left + (idx + 1) * sw, dock.bottom),
            )
        }
        if (grid.contains(p)) {
            val pointerX = (p.x - grid.left) / cellW
            val pointerY = (p.y - grid.top) / cellH
            val fx = pointerX - (item.w - 1) / 2f
            val fy = pointerY - (item.h - 1) / 2f
            val cx = floor(fx).toInt().coerceIn(0, settings.columns - item.w)
            val cy = floor(fy).toInt().coerceIn(0, settings.rows - item.h)
            val inX = pointerX - floor(pointerX)
            val inY = pointerY - floor(pointerY)
            // Для значка 1×1: вся площадь самого значка (18%..82%) — уверенное создание папки,
            // а коридор между значками (<18% или >82%) — перестановка со сдвигом соседей.
            if (item.type == ItemType.APP && item.w == 1 && item.h == 1) {
                val occupant = GridLogic.itemAt(items, page, cx, cy, item.id)
                val inCore = inX in 0.18f..0.82f && inY in 0.18f..0.82f
                if (inCore && occupant != null && (occupant.type == ItemType.APP || occupant.type == ItemType.FOLDER)) {
                    return DropTarget.Cell(page, occupant.x, occupant.y, true, itemBounds(occupant))
                }
            }
            if (item.type == ItemType.APP && (item.w > 1 || item.h > 1)) {
                val occupant = GridLogic.itemAt(items, page, pointerX.toInt(), pointerY.toInt(), item.id)
                if (occupant != null && (occupant.type == ItemType.APP || occupant.type == ItemType.FOLDER)) {
                    val rect = itemBounds(occupant)
                    if (kotlin.math.abs(p.x - rect.center.x) <= rect.width * 0.36f &&
                        kotlin.math.abs(p.y - rect.center.y) <= rect.height * 0.36f
                    ) return DropTarget.Cell(page, occupant.x, occupant.y, true, rect)
                }
            }
            return DropTarget.Cell(
                page, cx, cy, false,
                Rect(Offset(grid.left + cx * cellW, grid.top + cy * cellH), Size(item.w * cellW, item.h * cellH)),
            )
        }
        return null
    }
}
