package com.example.expressivelauncher.ui.settings

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.PhotoSizeSelectLarge
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Swipe
import androidx.compose.material.icons.rounded.TabletAndroid
import androidx.compose.material.icons.rounded.ViewSidebar
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material.icons.rounded.ZoomOutMap
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.example.expressivelauncher.data.stringResource
import androidx.compose.ui.unit.dp
import com.example.expressivelauncher.LauncherViewModel
import com.example.expressivelauncher.R
import com.example.expressivelauncher.data.TabletMode
import com.example.expressivelauncher.data.TabletPrefs
import com.example.expressivelauncher.ui.motion.AdaptiveMotion
import com.example.expressivelauncher.ui.tablet.RunningApps
import com.example.expressivelauncher.data.barHeightDp

@Composable
fun TabletPage(vm: LauncherViewModel) {
    val context = LocalContext.current
    val c = TabletPrefs.config
    var usage by remember { mutableStateOf(RunningApps.hasUsageAccess(context)) }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    androidx.compose.runtime.DisposableEffect(lifecycle, context) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) usage = RunningApps.hasUsageAccess(context)
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    SettingsSection(null) {
        ChoiceItem(
            Icons.Rounded.TabletAndroid, stringResource(R.string.tablet_mode), stringResource(R.string.tablet_mode_hint),
            listOf(
                TabletMode.AUTO to stringResource(R.string.tablet_mode_auto),
                TabletMode.ON to stringResource(R.string.tablet_mode_on),
                TabletMode.OFF to stringResource(R.string.tablet_mode_off),
            ),
            c.mode,
        ) { m -> TabletPrefs.update { it.copy(mode = m) } }
        ToggleItem(Icons.Rounded.ScreenRotation, stringResource(R.string.tablet_rotate), stringResource(R.string.tablet_rotate_hint), c.rotate) { v ->
            TabletPrefs.update { it.copy(rotate = v) }
        }
    }

    SettingsSection(stringResource(R.string.tablet_taskbar)) {
        ToggleItem(Icons.Rounded.Apps, stringResource(R.string.tablet_taskbar), stringResource(R.string.tablet_taskbar_hint), c.taskbar) { v ->
            TabletPrefs.update { it.copy(taskbar = v) }
        }
        if (c.taskbar) {
            val theme = com.example.expressivelauncher.ui.theme.LocalThemeSpec.current
            val shortSide = androidx.compose.ui.platform.LocalConfiguration.current.smallestScreenWidthDp
            val height = c.barHeightDp(shortSide, theme.glass, theme.lite, com.example.expressivelauncher.ui.LocalSettings.current.glassReferenceLayout)
            ToggleItem(Icons.Rounded.PhotoSizeSelectLarge, stringResource(R.string.tablet_auto_size), null, c.taskbarSizeDp == 0) { auto ->
                TabletPrefs.update { it.copy(taskbarSizeDp = if (auto) 0 else height) }
            }
            if (c.taskbarSizeDp > 0) SliderItem(Icons.Rounded.PhotoSizeSelectLarge, stringResource(R.string.tablet_taskbar_size), height.toFloat(), 40f..112f, { "${it.toInt()} dp" }) { v ->
                TabletPrefs.update { it.copy(taskbarSizeDp = v.toInt()) }
            }
            ToggleItem(Icons.Rounded.ZoomOutMap, stringResource(R.string.tablet_magnify), stringResource(R.string.tablet_magnify_hint), c.magnify) { v ->
                TabletPrefs.update { it.copy(magnify = v) }
            }
            ToggleItem(Icons.Rounded.History, stringResource(R.string.tablet_running), stringResource(R.string.tablet_running_hint), c.showRunning) { v ->
                TabletPrefs.update { it.copy(showRunning = v) }
            }
            if (c.showRunning) {
                ActionItem(
                    Icons.Rounded.History,
                    stringResource(R.string.tablet_usage_access),
                    stringResource(if (usage) R.string.tablet_usage_access_on else R.string.tablet_usage_access_hint),
                    onClick = {
                        runCatching { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    },
                )
            }
            ToggleItem(Icons.Rounded.Apps, stringResource(R.string.tablet_autohide), stringResource(R.string.tablet_autohide_hint), c.autoHide) { v ->
                TabletPrefs.update { it.copy(autoHide = v) }
            }
            ChoiceItem(
                Icons.Rounded.Apps, stringResource(R.string.tablet_group), null,
                listOf(0 to stringResource(R.string.tablet_group_off), 3 to stringResource(R.string.tablet_group_every, 3), 4 to stringResource(R.string.tablet_group_every, 4), 5 to stringResource(R.string.tablet_group_every, 5)),
                c.groupSize,
            ) { v -> TabletPrefs.update { it.copy(groupSize = v) } }
        }
    }

    if (c.taskbar) TaskbarButtonEditor(c)

    SettingsSection(stringResource(R.string.tablet_sidebar_toggle)) {
        ToggleItem(Icons.Rounded.ViewSidebar, stringResource(R.string.tablet_sidebar_toggle), stringResource(R.string.tablet_sidebar_hint), c.sidebar) { v ->
            TabletPrefs.update { it.copy(sidebar = v) }
        }
        if (c.sidebar) {
            ChoiceItem(
                Icons.Rounded.ViewSidebar, stringResource(R.string.tablet_sidebar_side), null,
                listOf(true to stringResource(R.string.tablet_side_end), false to stringResource(R.string.tablet_side_start)),
                c.sidebarEnd,
            ) { v -> TabletPrefs.update { it.copy(sidebarEnd = v) } }
        }
    }

    SettingsSection(stringResource(R.string.tablet_floating)) {
        GroupItem {
            Text(
                stringResource(R.string.tablet_floating_count, TabletPrefs.floating.size),
                Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (TabletPrefs.floating.isNotEmpty()) {
            ActionItem(Icons.Rounded.Close, stringResource(R.string.tablet_floating_clear), null, onClick = {
                TabletPrefs.floating.toList().forEach {
                    TabletPrefs.removeFloating(it.widgetId)
                    vm.widgets.delete(it.widgetId)
                }
            })
        }
    }

    SettingsSection(stringResource(R.string.tablet_hotkeys)) {
        ToggleItem(Icons.Rounded.Swipe, stringResource(R.string.tablet_gestures), stringResource(R.string.tablet_gestures_hint), c.gestures) { v ->
            TabletPrefs.update { it.copy(gestures = v) }
        }
        ToggleItem(Icons.Rounded.Keyboard, stringResource(R.string.tablet_hotkeys), stringResource(R.string.tablet_hotkeys_hint), c.hotkeys) { v ->
            TabletPrefs.update { it.copy(hotkeys = v) }
        }
    }

    SettingsSection(stringResource(R.string.tablet_motion)) {
        ToggleItem(Icons.Rounded.Widgets, stringResource(R.string.plugin_adaptive), stringResource(R.string.plugin_adaptive_hint), AdaptiveMotion.enabled) { v ->
            AdaptiveMotion.setEnabled(context, v)
        }
    }
}
