package com.example.expressivelauncher.ui.settings

import com.example.expressivelauncher.data.uiString

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.example.expressivelauncher.data.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.expressivelauncher.R
import com.example.expressivelauncher.data.DesktopPlugin
import com.example.expressivelauncher.data.DesktopPlugins
import com.example.expressivelauncher.data.PluginDeps
import com.example.expressivelauncher.data.PluginLogs
import com.example.expressivelauncher.data.PluginMetrics
import com.example.expressivelauncher.data.PluginRuntime
import com.example.expressivelauncher.data.PluginSdk
import com.example.expressivelauncher.data.PluginStates
import com.example.expressivelauncher.ui.components.LauncherToast
import com.example.expressivelauncher.ui.motion.AdaptiveMotion
import kotlinx.coroutines.delay
import org.json.JSONArray
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Инструменты разработчика плагина: состояние, консоль, отладчик (REPL), профилировщик и диагностика. */
@Composable
internal fun PluginDevToolsPage(store: DesktopPlugins, plugin: DesktopPlugin, onBack: () -> Unit) {
    val context = LocalContext.current
    val sample = PluginMetrics.latest[plugin.id]
    val state = PluginStates.map[plugin.id]
    // Чтение номера версии подписывает страницу на новые строки консоли
    val logVersion = PluginLogs.version
    val lines = remember(logVersion, plugin.id) { PluginLogs.lines(plugin.id).takeLast(80).reversed() }
    val fmt = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    SettingsSection(null) {
        ActionItem(Icons.Rounded.ArrowBack, stringResource(R.string.dev_back), plugin.name, onClick = onBack)
    }

    SettingsSection(stringResource(R.string.dev_status)) {
        GroupItem {
            Text(
                buildString {
                    append(stringResource(R.string.plugin_state, state?.name ?: "—"))
                    append("\nSDK ${PluginSdk.VERSION}")
                    PluginStates.restarts[plugin.id]?.let { append(" · перезапусков: $it") }
                    if (sample != null) append("\n" + stringResource(R.string.plugin_metrics, sample.fps, sample.cpu, "${sample.heapKb} KB") + " · вызовов моста: ${sample.calls}/с · кадр до ${sample.maxFrameMs} мс")
                },
                Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
            )
        }
    }

    SettingsSection(stringResource(R.string.dev_console)) {
        if (lines.isEmpty()) {
            GroupItem { Text(stringResource(R.string.dev_console_empty), Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else {
            GroupItem {
                Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (line in lines) {
                        Text(
                            fmt.format(Date(line.time)) + "  " + line.text,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = when (line.level) {
                                2 -> MaterialTheme.colorScheme.error
                                1 -> MaterialTheme.colorScheme.tertiary
                                else -> MaterialTheme.colorScheme.onSurface
                            },
                        )
                    }
                }
            }
        }
        ActionItem(Icons.Rounded.DeleteSweep, stringResource(R.string.dev_clear), null, onClick = { PluginLogs.clear(plugin.id) })
        ActionItem(Icons.Rounded.ContentCopy, stringResource(R.string.dev_copy), null, onClick = {
            copy(context, lines.reversed().joinToString("\n") { fmt.format(Date(it.time)) + " " + it.text })
        })
    }

    // ---- отладчик ----
    val history = remember(plugin.id) { mutableStateListOf<String>() }
    var code by remember(plugin.id) { mutableStateOf("") }
    SettingsSection(stringResource(R.string.dev_repl)) {
        GroupItem {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = code, onValueChange = { code = it.take(2000) },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(stringResource(R.string.dev_repl_hint)) },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                )
                Button(onClick = {
                    val expression = code.trim()
                    if (expression.isNotEmpty()) {
                        val handle = PluginRuntime.handles[plugin.id]
                        if (handle == null) history.add(0, "> $expression\n" + context.uiString(R.string.dev_repl_none))
                        else handle.eval(expression) { raw ->
                            val text = if (raw.startsWith("\"")) runCatching { JSONArray("[$raw]").optString(0) }.getOrDefault(raw) else raw
                            history.add(0, "> $expression\n${if (text == "null") "Ошибка выполнения (проверьте синтаксис)" else text}")
                            while (history.size > 12) history.removeAt(history.size - 1)
                        }
                    }
                }) {
                    Icon(Icons.Rounded.PlayArrow, null)
                    Text(stringResource(R.string.dev_repl_run), Modifier.padding(start = 6.dp))
                }
                for (entry in history) {
                    Text(entry, fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }

    // ---- профилировщик ----
    var recording by remember(plugin.id) { mutableStateOf(false) }
    var secondsLeft by remember(plugin.id) { mutableStateOf(0) }
    val samples = remember(plugin.id) { mutableStateListOf<PluginMetrics.Sample>() }
    LaunchedEffect(recording) {
        if (!recording) return@LaunchedEffect
        samples.clear()
        for (i in 10 downTo 1) {
            secondsLeft = i
            delay(1000)
            PluginMetrics.latest[plugin.id]?.let { samples += it }
        }
        recording = false
    }
    SettingsSection(stringResource(R.string.dev_profile)) {
        ActionItem(
            Icons.Rounded.Timeline,
            if (recording) stringResource(R.string.dev_profile_running, secondsLeft) else stringResource(R.string.dev_profile_start),
            null,
            onClick = { if (!recording) recording = true },
        )
        if (samples.isNotEmpty()) {
            GroupItem {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        stringResource(
                            R.string.dev_profile_result,
                            samples.map { it.fps }.average().toInt(), samples.minOf { it.fps },
                            samples.map { it.cpu }.average().toInt(), samples.maxOf { it.cpu },
                            samples.maxOf { it.heapKb }, samples.maxOf { it.maxFrameMs },
                        ),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    // Столбики кадровой частоты по секундам
                    Row(Modifier.fillMaxWidth().height(56.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Bottom) {
                        for (s in samples) {
                            Box(
                                Modifier.width(18.dp).height((s.fps.coerceIn(1, 60) / 60f * 56f).dp)
                                    .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(4.dp)),
                            )
                        }
                    }
                }
            }
        }
    }

    // ---- диагностика ----
    SettingsSection(stringResource(R.string.dev_diag)) {
        val report = {
            buildReport(context, plugin, store.current(), state?.name.orEmpty(), sample, PluginLogs.lines(plugin.id).takeLast(40))
        }
        ActionItem(Icons.Rounded.BugReport, stringResource(R.string.dev_diag_copy), null, onClick = { copy(context, report()) })
        ActionItem(Icons.Rounded.IosShare, stringResource(R.string.dev_diag_share), null, onClick = {
            val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, report())
            runCatching { context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        })
    }
}

@Composable
private fun Icon(icon: androidx.compose.ui.graphics.vector.ImageVector, description: String?) {
    androidx.compose.material3.Icon(icon, description, Modifier.size(18.dp))
}

private fun copy(context: android.content.Context, text: String) {
    runCatching {
        context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("plugin", text.take(100_000)))
        LauncherToast.show(context.uiString(R.string.dev_copied))
    }
}

private fun buildReport(
    context: android.content.Context,
    plugin: DesktopPlugin,
    all: List<DesktopPlugin>,
    state: String,
    sample: PluginMetrics.Sample?,
    log: List<PluginLogs.Line>,
): String = buildString {
    appendLine("Expressive Launcher · отчёт плагина")
    appendLine("Плагин: ${plugin.name} ${plugin.version} (${plugin.id})")
    appendLine("SDK: ${PluginSdk.VERSION} · Android ${Build.VERSION.SDK_INT} · ${Build.MANUFACTURER} ${Build.MODEL}")
    appendLine("Экран: ${AdaptiveMotion.refreshHz.toInt()} Гц · плавность: ${AdaptiveMotion.level}")
    appendLine("Состояние: $state · включён: ${plugin.enabled} · размер: ${plugin.sizeDp} dp · прозрачность: ${plugin.opacity}%")
    appendLine("Права: выданы ${plugin.granted}, запрещены ${plugin.blocked}, запрошены ${plugin.requested}")
    appendLine("Библиотеки: ${plugin.libs} · зависимости: ${plugin.depends} · требует: ${plugin.requires.ifBlank { "—" }}")
    val issues = PluginDeps.check(context, plugin, all)
    appendLine("Проблемы зависимостей: ${if (issues.isEmpty()) "нет" else issues.joinToString { it.kind + ":" + it.subject }}")
    if (sample != null) appendLine("Метрики: ${sample.fps} fps, ЦП ${sample.cpu}%, куча ${sample.heapKb} КБ, кадр до ${sample.maxFrameMs} мс, вызовов моста ${sample.calls}/с")
    appendLine("Размер скрипта: ${plugin.script.length} символов")
    appendLine("--- журнал ---")
    val fmt = SimpleDateFormat("HH:mm:ss", Locale.US)
    for (l in log) appendLine(fmt.format(Date(l.time)) + " [" + l.level + "] " + l.text)
}
