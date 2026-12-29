package com.example.expressivelauncher.ui.settings

import com.example.expressivelauncher.data.uiString

import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Opacity
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.PhotoSizeSelectLarge
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.example.expressivelauncher.data.stringResource
import androidx.compose.ui.unit.dp
import com.example.expressivelauncher.LauncherViewModel
import com.example.expressivelauncher.R
import com.example.expressivelauncher.data.DesktopPlugin
import com.example.expressivelauncher.data.DesktopPlugins
import com.example.expressivelauncher.data.PluginAnchor
import com.example.expressivelauncher.data.PluginBackup
import com.example.expressivelauncher.data.PluginDeps
import com.example.expressivelauncher.data.PluginMetrics
import com.example.expressivelauncher.data.PluginPackage
import com.example.expressivelauncher.data.PluginPerf
import com.example.expressivelauncher.data.PluginPerfMode
import com.example.expressivelauncher.data.PluginPermission
import com.example.expressivelauncher.data.PluginRuntime
import com.example.expressivelauncher.data.PluginState
import com.example.expressivelauncher.data.PluginStates
import com.example.expressivelauncher.data.desktopPlugins
import com.example.expressivelauncher.data.withMod
import com.example.expressivelauncher.ui.components.LauncherToast
import com.example.expressivelauncher.ui.home.PluginLog
import com.example.expressivelauncher.ui.home.permissionLabel
import com.example.expressivelauncher.ui.motion.AdaptiveMotion
import com.example.expressivelauncher.ui.motion.MotionLevel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private sealed class PluginRoute {
    data object Main : PluginRoute()
    class Dev(val id: String) : PluginRoute()
    class Editor(val id: String?) : PluginRoute()
}

@Composable
fun PluginsPage(vm: LauncherViewModel) {
    val context = LocalContext.current
    val store = remember(context) { DesktopPlugins(context) }
    val plugins by desktopPlugins(store)
    var busy by remember { mutableStateOf(false) }
    var route by remember { mutableStateOf<PluginRoute>(PluginRoute.Main) }
    val scope = rememberCoroutineScope()
    val resolver = context.contentResolver

    BackHandler(enabled = route !is PluginRoute.Main) { route = PluginRoute.Main }

    when (val r = route) {
        is PluginRoute.Dev -> {
            val plugin = plugins.firstOrNull { it.id == r.id }
            if (plugin == null) route = PluginRoute.Main else PluginDevToolsPage(store, plugin) { route = PluginRoute.Main }
            return
        }
        is PluginRoute.Editor -> {
            PluginVisualEditorPage(store, plugins.firstOrNull { it.id == r.id }) { route = PluginRoute.Main }
            return
        }
        PluginRoute.Main -> Unit
    }

    /** Общий путь установки: чтение, разбор, установка плагинов и применение мода, сообщение пользователю. */
    fun install(fileName: String, read: () -> java.io.InputStream?, uri: Uri? = null) {
        busy = true
        scope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    val installed = requireNotNull(read()).use { store.installPackage(fileName, it) }
                    if (uri?.scheme == "content" && installed.plugins.size == 1) {
                        runCatching { resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                        store.linkSource(installed.plugins.first().id, uri.toString(), sourceStamp(context, uri))
                    }
                    installed
                }
                result.mod?.let { mod ->
                    vm.updateSettings { it.withMod(mod.settings) }
                    LauncherToast.show(context.uiString(R.string.plugin_mod_applied, mod.name))
                }
                if (result.plugins.isNotEmpty()) LauncherToast.show(context.uiString(R.string.plugin_installed_n, result.plugins.size))
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
                LauncherToast.show(context.uiString(R.string.plugin_install_failed))
            } finally {
                busy = false
            }
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val name = withContext(Dispatchers.IO) {
                    runCatching {
                        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                            ?.use { if (it.moveToFirst()) it.getString(0) else null }
                    }.getOrNull() ?: uri.lastPathSegment.orEmpty()
                }
                install(name, { resolver.openInputStream(uri) }, uri = uri)
            }
        }
    }
    var exportId by remember { mutableStateOf<String?>(null) }
    fun writeDocument(uri: Uri, success: Int, block: (java.io.OutputStream) -> Unit) {
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { requireNotNull(resolver.openOutputStream(uri)).use(block) }.isSuccess
            }
            LauncherToast.show(context.uiString(if (ok) success else R.string.plugin_write_failed))
        }
    }
    val exportZip = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        val plugin = plugins.firstOrNull { it.id == exportId }
        if (uri != null && plugin != null) writeDocument(uri, R.string.plugin_export_done) {
            it.write(PluginPackage.exportZip(context, plugin))
        }
    }
    val exportJson = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val plugin = plugins.firstOrNull { it.id == exportId }
        if (uri != null && plugin != null) writeDocument(uri, R.string.plugin_export_done) {
            it.write(PluginPackage.exportJson(plugin))
        }
    }
    val backupMake = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) writeDocument(uri, R.string.plugin_backup_done) { PluginBackup.export(context, store, it) }
    }
    val backupRestore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val count = withContext(Dispatchers.IO) { runCatching { resolver.openInputStream(uri)?.use { PluginBackup.restore(context, store, it) } }.getOrNull() }
            LauncherToast.show(if (count != null) context.uiString(R.string.plugin_restore_done, count) else context.uiString(R.string.plugin_install_failed))
        }
    }

    SettingsSection(null) {
        GroupItem {
            Text(
                stringResource(R.string.desktop_plugins_description),
                Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    if (busy) {
        SettingsSection(null) { GroupItem { Text(stringResource(R.string.plugins_loading), Modifier.padding(16.dp)) } }
        return
    }

    // ---- создание и установка ----
    val full = plugins.size >= DesktopPlugins.LIMIT
    SettingsSection(stringResource(R.string.desktop_plugin_import)) {
        if (!full) {
            ActionItem(Icons.Rounded.AddCircle, stringResource(R.string.plugin_create), stringResource(R.string.plugin_create_hint), onClick = { route = PluginRoute.Editor(null) })
            ActionItem(Icons.Rounded.FileOpen, stringResource(R.string.plugin_import_formats), stringResource(R.string.plugin_import_formats_hint), onClick = { picker.launch(arrayOf("*/*")) })
            ActionItem(
                Icons.Rounded.ContentPaste,
                stringResource(R.string.plugin_paste),
                stringResource(R.string.plugin_paste_hint),
                onClick = {
                    val text = context.getSystemService(android.content.ClipboardManager::class.java)
                        ?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                    if (text.isBlank()) LauncherToast.show(context.uiString(R.string.plugin_install_failed))
                    else install(if (text.trimStart().startsWith("{")) "clipboard.json" else "clipboard.js", { text.byteInputStream() })
                },
            )
        } else {
            GroupItem {
                Text(stringResource(R.string.desktop_plugin_limit, DesktopPlugins.LIMIT), Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }

    // ---- производительность ----
    SettingsSection(stringResource(R.string.plugin_perf)) {
        ChoiceItem(
            Icons.Rounded.Speed,
            stringResource(R.string.plugin_perf_mode),
            stringResource(R.string.plugin_perf_hint),
            listOf(
                PluginPerfMode.AUTO to stringResource(R.string.plugin_perf_auto),
                PluginPerfMode.PERFORMANCE to stringResource(R.string.plugin_perf_high),
                PluginPerfMode.SAVER to stringResource(R.string.plugin_perf_saver),
            ),
            PluginPerf.mode,
        ) { PluginPerf.updateMode(it) }
        ToggleItem(
            Icons.Rounded.GraphicEq,
            stringResource(R.string.plugin_adaptive),
            stringResource(R.string.plugin_adaptive_hint),
            AdaptiveMotion.enabled,
        ) { AdaptiveMotion.setEnabled(context, it) }
        GroupItem {
            Text(
                stringResource(
                    R.string.plugin_motion_now,
                    stringResource(
                        when (AdaptiveMotion.level) {
                            MotionLevel.Full -> R.string.plugin_motion_full
                            MotionLevel.Reduced -> R.string.plugin_motion_reduced
                            MotionLevel.Minimal -> R.string.plugin_motion_minimal
                        },
                    ),
                    AdaptiveMotion.refreshHz.toInt(),
                ),
                Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    // ---- резервные копии ----
    SettingsSection(stringResource(R.string.plugin_backup)) {
        ActionItem(Icons.Rounded.Backup, stringResource(R.string.plugin_backup_make), stringResource(R.string.plugin_backup_make_hint), onClick = { backupMake.launch("expressive-plugins.zip") })
        ActionItem(Icons.Rounded.Restore, stringResource(R.string.plugin_backup_restore), stringResource(R.string.plugin_backup_restore_hint), onClick = { backupRestore.launch(arrayOf("application/zip", "*/*")) })
    }

    // ---- установленные плагины ----
    for (plugin in plugins) key(plugin.id) {
        PluginSection(
            store, plugin, plugins,
            onDev = { route = PluginRoute.Dev(plugin.id) },
            onEdit = { route = PluginRoute.Editor(plugin.id) },
            onExportZip = { exportId = plugin.id; exportZip.launch(plugin.name.replace(' ', '_') + ".zip") },
            onExportJson = { exportId = plugin.id; exportJson.launch(plugin.name.replace(' ', '_') + ".json") },
        )
    }
}

/** Отметка изменения файла-источника для горячей перезагрузки. */
private fun sourceStamp(context: android.content.Context, uri: Uri): Long = runCatching {
    context.contentResolver.query(
        uri,
        arrayOf(DocumentsContract.Document.COLUMN_LAST_MODIFIED, DocumentsContract.Document.COLUMN_SIZE),
        null, null, null,
    )?.use { if (it.moveToFirst()) it.getLong(0) * 31 + it.getLong(1) else 0L } ?: 0L
}.getOrDefault(0L)

@Composable
private fun stateLabel(state: PluginState?): String = stringResource(
    when (state) {
        PluginState.Starting -> R.string.plugin_state_starting
        PluginState.Running -> R.string.plugin_state_running
        PluginState.Paused -> R.string.plugin_state_paused
        PluginState.Suspended -> R.string.plugin_state_suspended
        PluginState.Crashed -> R.string.plugin_state_crashed
        PluginState.Blocked -> R.string.plugin_state_blocked
        else -> R.string.plugin_state_stopped
    },
)

@Composable
private fun PluginSection(
    store: DesktopPlugins,
    plugin: DesktopPlugin,
    all: List<DesktopPlugin>,
    onDev: () -> Unit,
    onEdit: () -> Unit,
    onExportZip: () -> Unit,
    onExportJson: () -> Unit,
) {
    val context = LocalContext.current
    val about = listOf(plugin.version.takeIf { it.isNotBlank() }?.let { "v$it" }, plugin.author.takeIf { it.isNotBlank() })
        .filterNotNull().joinToString(" · ")
    val issues = remember(plugin, all) { PluginDeps.check(context, plugin, all) }
    SettingsSection(plugin.name) {
        if (about.isNotEmpty() || plugin.description.isNotBlank()) GroupItem {
            Text(
                listOf(about, plugin.description).filter { it.isNotBlank() }.joinToString("\n"),
                Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (issues.isNotEmpty()) GroupItem {
            Text(
                stringResource(R.string.plugin_issues_title) + "\n" + issues.map { issueText(it) }.joinToString("\n"),
                Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        if (plugin.enabled) {
            val sample = PluginMetrics.latest[plugin.id]
            GroupItem {
                Text(
                    stringResource(R.string.plugin_state, stateLabel(PluginStates.map[plugin.id])) +
                        if (sample != null) "\n" + stringResource(R.string.plugin_metrics, sample.fps, sample.cpu, "${sample.heapKb / 1024} MB".takeIf { sample.heapKb > 0 } ?: "—") else "",
                    Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        ToggleItem(Icons.Rounded.Extension, stringResource(R.string.plugin_show), null, plugin.enabled) { store.setEnabled(plugin.id, it) }
        if (plugin.enabled) {
            SliderItem(
                Icons.Rounded.PhotoSizeSelectLarge, stringResource(R.string.plugin_size), plugin.sizeDp.toFloat(),
                DesktopPlugins.MIN_SIZE.toFloat()..DesktopPlugins.MAX_SIZE.toFloat(), { "${it.toInt()} dp" },
            ) { store.setSize(plugin.id, it.toInt()) }
            SliderItem(
                Icons.Rounded.Opacity, stringResource(R.string.plugin_opacity), plugin.opacity.toFloat(),
                DesktopPlugins.MIN_OPACITY.toFloat()..100f, { "${it.toInt()}%" },
            ) { store.setOpacity(plugin.id, it.toInt()) }
            ChoiceItem(
                Icons.Rounded.Place, stringResource(R.string.plugin_position), null,
                listOf(
                    PluginAnchor.TOP_START to stringResource(R.string.plugin_pos_tl),
                    PluginAnchor.TOP_END to stringResource(R.string.plugin_pos_tr),
                    PluginAnchor.BOTTOM_START to stringResource(R.string.plugin_pos_bl),
                    PluginAnchor.BOTTOM_END to stringResource(R.string.plugin_pos_br),
                ),
                plugin.anchor,
            ) { store.setAnchor(plugin.id, it) }
            ChoiceItem(
                Icons.Rounded.Speed, stringResource(R.string.plugin_fps_limit), null,
                listOf(0 to stringResource(R.string.plugin_fps_auto), 15 to "15", 30 to "30", 60 to "60"),
                plugin.fpsLimit,
            ) { store.setFpsLimit(plugin.id, it) }
        }
        ToggleItem(
            Icons.Rounded.TouchApp, stringResource(R.string.desktop_plugin_touch), stringResource(R.string.desktop_plugin_touch_hint),
            plugin.interactive, enabled = plugin.enabled,
        ) { store.setInteractive(plugin.id, it) }
        PluginSettingsItems(store, plugin)

        // Права: для каждого запрошенного — «спрашивать», «разрешить» или «запретить»
        for (permission in PluginPermission.ORDER) {
            if (permission !in plugin.requested && permission !in plugin.granted && permission !in plugin.blocked) continue
            val mode = when {
                permission in plugin.granted -> "allow"
                permission in plugin.blocked -> "deny"
                else -> "ask"
            }
            ChoiceItem(
                permissionIcon(permission), permissionLabel(permission), permissionHint(permission),
                listOf(
                    "ask" to stringResource(R.string.plugin_mode_ask),
                    "allow" to stringResource(R.string.plugin_mode_allow),
                    "deny" to stringResource(R.string.plugin_mode_deny),
                ),
                mode,
            ) { store.setPermissionMode(plugin.id, permission, it) }
        }

        var clearedTick by remember { mutableIntStateOf(0) }
        val stored = remember(plugin.id, clearedTick) { store.storedKeys(plugin.id) }
        if (stored > 0) {
            ActionItem(
                Icons.Rounded.DeleteSweep, stringResource(R.string.plugin_clear_data), stringResource(R.string.plugin_clear_hint, stored),
                onClick = { store.clearStorage(plugin.id); clearedTick++ },
            )
        }
        PluginLog.errors[plugin.id]?.let { error ->
            GroupItem {
                Text(
                    stringResource(R.string.plugin_error_prefix, error),
                    Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
        if (plugin.sourceUri.isNotBlank()) {
            ToggleItem(Icons.Rounded.Refresh, stringResource(R.string.plugin_hot), stringResource(R.string.plugin_hot_hint), plugin.hotReload) {
                store.setHotReload(plugin.id, it)
            }
        }
        ActionItem(Icons.Rounded.RestartAlt, stringResource(R.string.plugin_reload), null, onClick = { PluginRuntime.reload(plugin.id) })
        if (plugin.previousScript.isNotBlank()) {
            ActionItem(Icons.Rounded.Undo, stringResource(R.string.plugin_rollback), null, onClick = { store.rollback(plugin.id) })
        }
        if (plugin.spec.isNotBlank()) {
            ActionItem(Icons.Rounded.Edit, stringResource(R.string.plugin_edit_visual), null, onClick = onEdit)
        }
        ActionItem(Icons.Rounded.BugReport, stringResource(R.string.plugin_devtools), stringResource(R.string.plugin_devtools_hint), onClick = onDev)
        if (plugin.settings.isNotEmpty()) {
            ActionItem(Icons.Rounded.RestartAlt, stringResource(R.string.plugin_reset), null, onClick = { store.resetValues(plugin.id) })
        }
        ActionItem(Icons.Rounded.IosShare, stringResource(R.string.plugin_export_zip), null, onClick = onExportZip)
        ActionItem(Icons.Rounded.IosShare, stringResource(R.string.plugin_export_json), null, onClick = onExportJson)
        ActionItem(Icons.Rounded.Share, stringResource(R.string.plugin_share), plugin.name, onClick = {
            val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_SUBJECT, plugin.name)
                .putExtra(Intent.EXTRA_TEXT, plugin.script)
            runCatching { context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        })
        ActionItem(Icons.Rounded.Delete, stringResource(R.string.desktop_plugin_remove), plugin.name, onClick = { store.remove(plugin.id) })
    }
}

@Composable
private fun issueText(issue: PluginDeps.Issue): String = stringResource(
    when (issue.kind) {
        "sdk" -> R.string.plugin_issue_sdk
        "lib" -> R.string.plugin_issue_lib
        "libver" -> R.string.plugin_issue_libver
        "plugin" -> R.string.plugin_issue_plugin
        else -> R.string.plugin_issue_pluginver
    },
    issue.subject,
)

/** Настройки, объявленные самим плагином (@setting): переключатель, ползунок или выбор из вариантов. */
@Composable
private fun PluginSettingsItems(store: DesktopPlugins, plugin: DesktopPlugin) {
    for (setting in plugin.settings) key(plugin.id, setting.key) {
        val current = plugin.valueOf(setting)
        when (setting.type) {
            "toggle" -> ToggleItem(Icons.Rounded.Tune, setting.label, null, current.equals("true", true), enabled = plugin.enabled) {
                store.setValue(plugin.id, setting.key, it.toString())
            }
            "number" -> SliderItem(
                Icons.Rounded.Tune, setting.label, current.toFloatOrNull() ?: setting.min, setting.min..setting.max,
                { String.format(java.util.Locale.getDefault(), "%.2f", it).trimEnd('0').trimEnd('.', ',') },
            ) { store.setValue(plugin.id, setting.key, it.toString()) }
            else -> ChoiceItem(Icons.Rounded.Tune, setting.label, null, setting.options.map { it to it }, current) {
                store.setValue(plugin.id, setting.key, it)
            }
        }
    }
}

@Composable
private fun permissionHint(permission: String): String = stringResource(
    when (permission) {
        PluginPermission.LAUNCH -> R.string.plugin_perm_launch_hint
        PluginPermission.TORCH -> R.string.plugin_perm_torch_hint
        PluginPermission.APPS -> R.string.plugin_perm_apps_hint
        PluginPermission.CLIPBOARD -> R.string.plugin_perm_clipboard_hint
        PluginPermission.AUDIO -> R.string.plugin_perm_audio_hint
        else -> R.string.plugin_system_hint
    },
)

private fun permissionIcon(permission: String) = when (permission) {
    PluginPermission.LAUNCH -> Icons.Rounded.RocketLaunch
    PluginPermission.TORCH -> Icons.Rounded.FlashlightOn
    PluginPermission.APPS -> Icons.Rounded.Apps
    PluginPermission.CLIPBOARD -> Icons.Rounded.ContentCopy
    PluginPermission.AUDIO -> Icons.Rounded.GraphicEq
    else -> Icons.Rounded.Memory
}
