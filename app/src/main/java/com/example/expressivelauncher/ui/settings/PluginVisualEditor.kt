package com.example.expressivelauncher.ui.settings

import com.example.expressivelauncher.data.uiString

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhotoSizeSelectLarge
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Tune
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import com.example.expressivelauncher.data.stringResource
import androidx.compose.ui.unit.dp
import com.example.expressivelauncher.R
import com.example.expressivelauncher.data.DeclarativeRuntime
import com.example.expressivelauncher.data.DesktopPlugin
import com.example.expressivelauncher.data.DesktopPlugins
import com.example.expressivelauncher.ui.components.LauncherToast
import com.example.expressivelauncher.ui.home.PluginPreview
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject

/** Слой плагина в конструкторе. Координаты и размеры — доли от стороны плагина (0…1). */
private data class EdLayer(
    /** Стабильный ключ слоя: состояние ползунков не «переезжает» при перестановке. */
    val id: Long = System.nanoTime(),
    val type: String,
    val text: String = "{time}",
    val source: String = "battery",
    val x: Float = 0.5f,
    val y: Float = 0.5f,
    val size: Float = 0.2f,
    val w: Float = 0.5f,
    val h: Float = 0.2f,
    val color: String = "auto",
    val shape: String = "rect",
    val action: String = "",
    val arg: String = "",
)

private fun defaultLayer(type: String) = when (type) {
    "text" -> EdLayer(type = "text", text = "{time}", size = 0.26f, color = "auto")
    "shape" -> EdLayer(type = "shape", w = 0.5f, h = 0.5f, color = "accent")
    "ring" -> EdLayer(type = "ring", source = "battery", size = 0.36f, color = "accent")
    "bar" -> EdLayer(type = "bar", source = "memory", y = 0.8f, w = 0.7f, h = 0.1f, color = "accent")
    else -> EdLayer(type = "button", text = "OK", y = 0.75f, w = 0.5f, h = 0.2f, color = "accent", action = "counter+")
}

private fun EdLayer.toJson(): JSONObject {
    val o = JSONObject().put("type", type).put("x", x.toDouble()).put("y", y.toDouble()).put("color", color)
    when (type) {
        "text" -> o.put("text", text).put("size", size.toDouble())
        "shape" -> o.put("shape", shape).put("w", w.toDouble()).put("h", h.toDouble())
        "ring" -> o.put("source", source).put("r", size.toDouble()).put("width", 0.09)
        "bar" -> o.put("source", source).put("w", w.toDouble()).put("h", h.toDouble())
        "button" -> {
            o.put("label", text).put("w", w.toDouble()).put("h", h.toDouble())
            val act = when (action) {
                "launchApp" -> "launchApp:$arg"
                "event" -> "event:$arg"
                else -> action
            }
            if (act.isNotBlank()) o.put("action", act)
        }
    }
    return o
}

private fun layerFromJson(o: JSONObject): EdLayer? {
    val type = o.optString("type")
    if (type !in setOf("text", "shape", "ring", "bar", "button")) return null
    val act = o.optString("action")
    return EdLayer(
        type = type,
        text = if (type == "button") o.optString("label", "OK") else o.optString("text", "{time}"),
        source = o.optString("source", "battery"),
        x = o.optDouble("x", 0.5).toFloat(), y = o.optDouble("y", 0.5).toFloat(),
        size = (if (type == "ring") o.optDouble("r", 0.36) else o.optDouble("size", 0.2)).toFloat(),
        w = o.optDouble("w", 0.5).toFloat(), h = o.optDouble("h", 0.2).toFloat(),
        color = o.optString("color", "auto"), shape = o.optString("shape", "rect"),
        action = when {
            act.startsWith("launchApp:") -> "launchApp"
            act.startsWith("event:") -> "event"
            else -> act
        },
        arg = act.substringAfter(':', ""),
    )
}

private val colorTokens = listOf("auto", "accent", "#FFFFFF", "#000000", "#FF453A", "#30D158", "#0A84FF", "#FF9F0A", "#FF375F")

@Composable
private fun colorOptions(): List<Pair<String, String>> = listOf(
    "auto" to stringResource(R.string.color_auto), "accent" to stringResource(R.string.color_accent),
    "#FFFFFF" to stringResource(R.string.color_white), "#000000" to stringResource(R.string.color_black),
    "#FF453A" to stringResource(R.string.color_red), "#30D158" to stringResource(R.string.color_green),
    "#0A84FF" to stringResource(R.string.color_blue), "#FF9F0A" to stringResource(R.string.color_orange),
    "#FF375F" to stringResource(R.string.color_pink),
)

/** Визуальный конструктор: плагин собирается из слоёв без единой строки кода и сохраняется как декларативный `.json`-плагин. */
@Composable
internal fun PluginVisualEditorPage(store: DesktopPlugins, existing: DesktopPlugin?, onBack: () -> Unit) {
    val context = LocalContext.current
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var sizeDp by remember { mutableStateOf((existing?.sizeDp ?: 116).toFloat()) }
    val spec = remember(existing?.id) { existing?.spec?.takeIf { it.isNotBlank() }?.let { runCatching { JSONObject(it) }.getOrNull() } }
    var bgType by remember { mutableStateOf(spec?.optJSONObject("background")?.optString("type", "rounded") ?: "rounded") }
    val layers = remember(existing?.id) {
        mutableStateListOf<EdLayer>().also { list ->
            val array = spec?.optJSONArray("layers")
            if (array != null) for (i in 0 until minOf(array.length(), 12)) array.optJSONObject(i)?.let(::layerFromJson)?.let { list += it }
            else list += defaultLayer("text")
        }
    }

    fun buildSpec(): JSONObject = JSONObject()
        .put("background", JSONObject().put("type", bgType).put("color", "auto").put("alpha", 0.16))
        .put("layers", JSONArray().also { a -> layers.forEach { a.put(it.toJson()) } })

    // Предпросмотр обновляется с небольшой задержкой, чтобы не пересоздаваться на каждом движении ползунка
    val specText = buildSpec().toString()
    var shown by remember { mutableStateOf(specText) }
    LaunchedEffect(specText) {
        delay(350)
        shown = specText
    }

    SettingsSection(null) {
        ActionItem(Icons.Rounded.ArrowBack, stringResource(R.string.dev_back), stringResource(R.string.editor_title), onClick = onBack)
    }

    SettingsSection(stringResource(R.string.editor_title)) {
        GroupItem {
            OutlinedTextField(
                value = name, onValueChange = { name = it.take(40) }, singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                placeholder = { Text(stringResource(R.string.editor_name)) },
            )
        }
        SliderItem(Icons.Rounded.PhotoSizeSelectLarge, stringResource(R.string.plugin_size), sizeDp, DesktopPlugins.MIN_SIZE.toFloat()..DesktopPlugins.MAX_SIZE.toFloat(), { "${it.toInt()} dp" }) { sizeDp = it }
        ChoiceItem(
            Icons.Rounded.Palette, stringResource(R.string.editor_bg), null,
            listOf("none" to stringResource(R.string.editor_bg_none), "rounded" to stringResource(R.string.editor_bg_rounded), "circle" to stringResource(R.string.editor_bg_circle)),
            bgType,
        ) { bgType = it }
        GroupItem {
            Box(Modifier.fillMaxWidth().padding(14.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(176.dp).clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
                    PluginPreview(DeclarativeRuntime.script(shown), Modifier.size(176.dp))
                }
            }
        }
    }

    SettingsSection(stringResource(R.string.editor_layers)) {
        for (type in listOf("text", "shape", "ring", "bar", "button")) {
            ActionItem(
                Icons.Rounded.AddCircle,
                stringResource(
                    when (type) {
                        "text" -> R.string.editor_add_text
                        "shape" -> R.string.editor_add_shape
                        "ring" -> R.string.editor_add_ring
                        "bar" -> R.string.editor_add_bar
                        else -> R.string.editor_add_button
                    },
                ),
                null,
                onClick = { if (layers.size < 12) layers += defaultLayer(type) },
            )
        }
    }

    layers.forEachIndexed { index, layer ->
      androidx.compose.runtime.key(layer.id) {
        val update: (EdLayer) -> Unit = { layers[index] = it }
        SettingsSection(
            stringResource(
                R.string.editor_layer, index + 1,
                stringResource(
                    when (layer.type) {
                        "text" -> R.string.editor_type_text
                        "shape" -> R.string.editor_type_shape
                        "ring" -> R.string.editor_type_ring
                        "bar" -> R.string.editor_type_bar
                        else -> R.string.editor_type_button
                    },
                ),
            ),
        ) {
            if (layer.type == "text" || layer.type == "button") {
                GroupItem {
                    OutlinedTextField(
                        value = layer.text, onValueChange = { update(layer.copy(text = it.take(60))) },
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        label = { Text(stringResource(R.string.editor_text)) },
                    )
                }
            }
            if (layer.type == "ring" || layer.type == "bar") {
                ChoiceItem(
                    Icons.Rounded.Tune, stringResource(R.string.editor_source), null,
                    listOf(
                        "battery" to stringResource(R.string.editor_source_battery), "memory" to stringResource(R.string.editor_source_memory),
                        "storage" to stringResource(R.string.editor_source_storage), "day" to stringResource(R.string.editor_source_day),
                        "counter" to stringResource(R.string.editor_source_counter),
                    ),
                    layer.source,
                ) { update(layer.copy(source = it)) }
            }
            if (layer.type == "shape") {
                ChoiceItem(
                    Icons.Rounded.Tune, stringResource(R.string.editor_shape), null,
                    listOf("rect" to stringResource(R.string.editor_shape_rect), "circle" to stringResource(R.string.editor_shape_circle)),
                    layer.shape,
                ) { update(layer.copy(shape = it)) }
            }
            if (layer.type == "button") {
                ChoiceItem(
                    Icons.Rounded.Tune, stringResource(R.string.editor_action), null,
                    listOf(
                        "" to stringResource(R.string.editor_action_none), "counter+" to stringResource(R.string.editor_action_counter),
                        "counter0" to stringResource(R.string.editor_action_reset), "haptic" to stringResource(R.string.editor_action_haptic),
                        "torch" to stringResource(R.string.editor_action_torch), "launchApp" to stringResource(R.string.editor_action_app),
                        "event" to stringResource(R.string.editor_action_event),
                    ),
                    layer.action,
                ) { update(layer.copy(action = it)) }
                if (layer.action == "launchApp" || layer.action == "event") {
                    GroupItem {
                        OutlinedTextField(
                            value = layer.arg, onValueChange = { update(layer.copy(arg = it.take(80))) }, singleLine = true,
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            label = { Text(stringResource(R.string.editor_arg)) },
                        )
                    }
                }
            }
            val percent: (Float) -> String = { "${(it * 100).toInt()}%" }
            SliderItem(Icons.Rounded.Tune, stringResource(R.string.editor_x), layer.x, 0f..1f, percent) { update(layer.copy(x = it)) }
            SliderItem(Icons.Rounded.Tune, stringResource(R.string.editor_y), layer.y, 0f..1f, percent) { update(layer.copy(y = it)) }
            if (layer.type == "text" || layer.type == "ring") {
                SliderItem(Icons.Rounded.TextFields, stringResource(R.string.editor_size), layer.size, 0.05f..0.6f, percent) { update(layer.copy(size = it)) }
            }
            if (layer.type == "shape" || layer.type == "bar" || layer.type == "button") {
                SliderItem(Icons.Rounded.Tune, stringResource(R.string.editor_w), layer.w, 0.05f..1f, percent) { update(layer.copy(w = it)) }
                SliderItem(Icons.Rounded.Tune, stringResource(R.string.editor_h), layer.h, 0.03f..1f, percent) { update(layer.copy(h = it)) }
            }
            ChoiceItem(Icons.Rounded.Palette, stringResource(R.string.editor_color), null, colorOptions(), layer.color.takeIf { it in colorTokens } ?: "auto") { update(layer.copy(color = it)) }
            if (index > 0) ActionItem(Icons.Rounded.ArrowUpward, stringResource(R.string.editor_up), null, onClick = {
                val moved = layers.removeAt(index)
                layers.add(index - 1, moved)
            })
            if (index < layers.lastIndex) ActionItem(Icons.Rounded.ArrowDownward, stringResource(R.string.editor_down), null, onClick = {
                val moved = layers.removeAt(index)
                layers.add(index + 1, moved)
            })
            ActionItem(Icons.Rounded.Delete, stringResource(R.string.editor_delete), null, onClick = { layers.removeAt(index) })
        }
      }
    }

    SettingsSection(null) {
        ActionItem(Icons.Rounded.Check, stringResource(R.string.editor_save), null, onClick = {
            val title = name.trim().ifBlank { context.uiString(R.string.plugin_create) }
            runCatching { store.saveDeclarative(title, buildSpec().toString(), sizeDp.toInt(), existing?.id) }
                .onSuccess {
                    LauncherToast.show(context.uiString(R.string.editor_saved))
                    onBack()
                }
                .onFailure { LauncherToast.show(context.uiString(R.string.editor_limit)) }
        })
    }
}
