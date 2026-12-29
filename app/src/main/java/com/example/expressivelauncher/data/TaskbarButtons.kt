package com.example.expressivelauncher.data

enum class BarSlot { DRAWER, SEARCH, APPS, SIDEBAR, SPLIT }
enum class BarStyle { THEME, ICONS, CIRCLES, GROUP }

data class TaskbarButtons(
    val order: List<BarSlot> = emptyList(),
    val hidden: Set<BarSlot> = emptySet(),
    val style: BarStyle = BarStyle.THEME,
) {
    fun slots(glass: Boolean): List<BarSlot> = when {
        order.size == BarSlot.entries.size && order.toSet().size == order.size -> order
        glass -> listOf(BarSlot.APPS, BarSlot.DRAWER, BarSlot.SEARCH, BarSlot.SPLIT, BarSlot.SIDEBAR)
        else -> BarSlot.entries
    }

    fun move(glass: Boolean, slot: BarSlot, index: Int): TaskbarButtons {
        val list = slots(glass).toMutableList()
        if (list.indexOf(slot) == index) return this
        list.remove(slot)
        list.add(index.coerceIn(0, list.size), slot)
        return copy(order = list)
    }

    fun visibility(slot: BarSlot, show: Boolean): TaskbarButtons =
        if (slot == BarSlot.APPS) this else copy(hidden = if (show) hidden - slot else hidden + slot)

    fun visible(glass: Boolean, sidebar: Boolean): List<BarSlot> = slots(glass).filter {
        it == BarSlot.APPS || (it !in hidden && (sidebar || it != BarSlot.SIDEBAR))
    }

    fun grouped(glass: Boolean) = style == BarStyle.GROUP || (style == BarStyle.THEME && glass)

    fun encode(): String = listOf(style.name, order.joinToString(","), hidden.joinToString(",")).joinToString("|")

    companion object {
        fun decode(raw: String?): TaskbarButtons {
            val parts = raw.orEmpty().split('|')
            fun parse(i: Int) = parts.getOrNull(i).orEmpty().split(',').mapNotNull { name ->
                BarSlot.entries.firstOrNull { it.name == name }
            }
            return TaskbarButtons(
                order = parse(1).takeIf { it.size == BarSlot.entries.size && it.distinct().size == it.size }.orEmpty(),
                hidden = parse(2).toSet() - BarSlot.APPS,
                style = BarStyle.entries.firstOrNull { it.name == parts.firstOrNull() } ?: BarStyle.THEME,
            )
        }
    }
}
