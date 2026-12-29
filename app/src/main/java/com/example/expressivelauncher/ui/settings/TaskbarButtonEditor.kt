package com.example.expressivelauncher.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalLayoutDirection
import com.example.expressivelauncher.data.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.example.expressivelauncher.R
import com.example.expressivelauncher.data.*
import com.example.expressivelauncher.ui.tablet.glyph
import com.example.expressivelauncher.ui.tablet.title
import com.example.expressivelauncher.ui.theme.LocalThemeSpec
import kotlin.math.roundToInt

@Composable
internal fun TaskbarButtonEditor(config: TabletConfig) {
    val b = config.buttons
    val glass = LocalThemeSpec.current.glass
    val slots = remember(b, glass) { b.slots(glass) }
    fun update(f: (TaskbarButtons) -> TaskbarButtons) = TabletPrefs.update { it.copy(buttons = f(it.buttons)) }
    SettingsSection(stringResource(R.string.tablet_buttons)) {
        GroupItem {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.tablet_move_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                val cs = MaterialTheme.colorScheme
                val direction = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
                val earlier = stringResource(R.string.tablet_earlier)
                val later = stringResource(R.string.tablet_later)
                var step by remember { mutableFloatStateOf(1f) }
                var dragging by remember(slots) { mutableStateOf<BarSlot?>(null) }
                var shift by remember(slots) { mutableFloatStateOf(0f) }
                val from = slots.indexOf(dragging)
                val to = (from + (shift * direction / step).roundToInt()).coerceIn(slots.indices)
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Row(
                        Modifier.widthIn(max = 440.dp).fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp)).background(cs.surfaceContainerHighest)
                            .padding(horizontal = 4.dp, vertical = 10.dp)
                            .onSizeChanged { step = (it.width.toFloat() / slots.size).coerceAtLeast(1f) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        slots.forEachIndexed { index, slot ->
                            val apps = slot == BarSlot.APPS
                            val moving = dragging == slot
                            val enabled = slot !in b.hidden && (slot != BarSlot.SIDEBAR || config.sidebar)
                            val label = stringResource(slot.title)
                            val offset = when {
                                from < 0 -> 0f
                                moving -> shift
                                index > from && index <= to -> -step * direction
                                index < from && index >= to -> step * direction
                                else -> 0f
                            }
                            Box(
                                Modifier.weight(1f).height(52.dp).zIndex(if (moving) 1f else 0f)
                                    .graphicsLayer {
                                        translationX = offset
                                        scaleX = if (moving) 1.12f else 1f
                                        scaleY = scaleX
                                        alpha = if (enabled || moving) 1f else 0.32f
                                    }
                                    .semantics {
                                        contentDescription = label
                                        customActions = buildList {
                                            if (index > 0) add(CustomAccessibilityAction(earlier) {
                                                update { it.move(glass, slot, index - 1) }; true
                                            })
                                            if (index < slots.lastIndex) add(CustomAccessibilityAction(later) {
                                                update { it.move(glass, slot, index + 1) }; true
                                            })
                                        }
                                    }
                                    .pointerInput(slots, direction, slot) {
                                        detectHorizontalDragGestures(
                                            onDragStart = { dragging = slot; shift = 0f },
                                            onDragCancel = { dragging = null; shift = 0f },
                                            onDragEnd = {
                                                val target = (index + (shift * direction / step).roundToInt()).coerceIn(slots.indices)
                                                if (target != index) update { it.move(glass, slot, target) }
                                                dragging = null
                                                shift = 0f
                                            },
                                        ) { change, dx ->
                                            change.consume()
                                            shift = (shift + dx).coerceIn(
                                                -(if (direction > 0) index else slots.lastIndex - index) * step,
                                                (if (direction > 0) slots.lastIndex - index else index) * step,
                                            )
                                        }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                val bg = when {
                                    moving -> cs.primary
                                    apps -> cs.surface
                                    b.style == BarStyle.ICONS -> androidx.compose.ui.graphics.Color.Transparent
                                    else -> cs.secondaryContainer
                                }
                                val ink = if (moving) cs.onPrimary else if (apps || b.style == BarStyle.ICONS) cs.onSurface else cs.onSecondaryContainer
                                val shape = if (apps || b.grouped(glass)) RoundedCornerShape(14.dp) else CircleShape
                                Box(Modifier.size(46.dp).clip(shape).background(bg), contentAlignment = Alignment.Center) {
                                    if (apps) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                            repeat(3) { Box(Modifier.size(9.dp).background(ink, RoundedCornerShape(3.dp))) }
                                        }
                                    } else Icon(slot.glyph, null, tint = ink)
                                }
                            }
                        }
                    }
                }
            }
        }
        ChoiceItem(
            Icons.Rounded.Palette, stringResource(R.string.tablet_button_style), null,
            listOf(
                BarStyle.THEME to stringResource(R.string.tablet_as_theme),
                BarStyle.ICONS to stringResource(R.string.tablet_plain),
                BarStyle.CIRCLES to stringResource(R.string.tablet_circles),
                BarStyle.GROUP to stringResource(R.string.tablet_grouped),
            ), b.style,
        ) { style -> update { it.copy(style = style) } }
        for (slot in BarSlot.entries) {
            if (slot == BarSlot.APPS) continue
            val available = slot != BarSlot.SIDEBAR || config.sidebar
            ToggleItem(slot.glyph, stringResource(slot.title),
                if (!available) stringResource(R.string.tablet_enable_side) else null,
                available && slot !in b.hidden, enabled = available,
            ) { show -> update { it.visibility(slot, show) } }
        }
        ActionItem(Icons.Rounded.Refresh, stringResource(R.string.tablet_reset_buttons), null, onClick = {
            update { TaskbarButtons() }
        })
    }
}
