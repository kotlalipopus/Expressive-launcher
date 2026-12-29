package com.example.expressivelauncher.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import kotlinx.coroutines.awaitCancellation
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.util.UUID

/** Права, которые плагин может запросить в `@permissions`; каждое включает пользователь. */
internal object PluginPermission {
    /** Данные системы: заряд, память, хранилище, сеть. */
    const val SYSTEM = "system"
    /** Запуск установленных приложений по имени пакета. */
    const val LAUNCH = "launch"
    /** Включение и выключение фонарика. */
    const val TORCH = "torch"
    /** Список установленных приложений и их значки. */
    const val APPS = "apps"
    /** Запись текста в буфер обмена. */
    const val CLIPBOARD = "clipboard"
    /** Чтение и изменение громкости мультимедиа. */
    const val AUDIO = "audio"
    val ALL = setOf(SYSTEM, LAUNCH, TORCH, APPS, CLIPBOARD, AUDIO)
    /** Порядок в настройках. */
    val ORDER = listOf(SYSTEM, APPS, LAUNCH, TORCH, AUDIO, CLIPBOARD)
}

/**
 * Хранилище данных плагина (`canvas.launcher.storage`): ключ-значение, у каждого плагина своё.
 * Не больше 64 ключей и 32 КБ на плагин.
 */
internal class PluginStorage(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("plugin_storage", Context.MODE_PRIVATE)

    private fun prefix(id: String) = "$id/"

    fun keys(id: String): List<String> = prefs.all.keys.filter { it.startsWith(prefix(id)) }.map { it.removePrefix(prefix(id)) }

    fun get(id: String, key: String): String? = prefs.getString(prefix(id) + key, null)

    @Synchronized
    fun set(id: String, key: String, value: String): Boolean {
        if (key.isEmpty() || key.length > 40) return false
        val existing = prefs.all.filterKeys { it.startsWith(prefix(id)) }
        val others = existing.filterKeys { it != prefix(id) + key }
        if (!existing.containsKey(prefix(id) + key) && existing.size >= 64) return false
        val total = others.values.sumOf { (it as? String)?.length ?: 0 } + value.length
        if (total > 32 * 1024) return false
        prefs.edit().putString(prefix(id) + key, value).apply()
        return true
    }

    fun remove(id: String, key: String) {
        prefs.edit().remove(prefix(id) + key).apply()
    }

    fun clear(id: String) {
        val edit = prefs.edit()
        for (key in prefs.all.keys) if (key.startsWith(prefix(id))) edit.remove(key)
        edit.apply()
    }
}

/** Угол экрана, к которому прижат плагин. */
internal enum class PluginAnchor { TOP_END, TOP_START, BOTTOM_END, BOTTOM_START }

/**
 * Настройка, которую плагин объявляет сам: `// @setting <ключ> <toggle|number|choice> <по умолчанию> [диапазон|варианты] <подпись>`.
 * Примеры: `@setting seconds toggle true Показывать секунды`, `@setting speed number 1 0.2..3 Скорость`,
 * `@setting color choice blue blue|green|pink Цвет`.
 */
internal data class PluginSetting(
    val key: String,
    val type: String,
    val default: String,
    val label: String,
    val min: Float = 0f,
    val max: Float = 1f,
    val options: List<String> = emptyList(),
)

/**
 * Описание плагина из комментариев в начале скрипта:
 * `// @name Кольцо батареи`, `@description`, `@version`, `@author`, `@size 96` (dp, 64–200),
 * `@anchor top-start`, `@permissions system` (доступ к данным системы просит сам плагин, включает пользователь).
 */
internal data class PluginManifest(
    val name: String? = null,
    val description: String = "",
    val version: String = "",
    val author: String = "",
    val size: Int? = null,
    val anchor: PluginAnchor? = null,
    /** Что плагин просит в `@permissions`: system, launch, torch. Включает каждое пользователь. */
    val permissions: Set<String> = emptySet(),
    /** `@interactive true`: плагину нужны нажатия (пользователь включает их вручную). */
    val interactive: Boolean = false,
    val settings: List<PluginSetting> = emptyList(),
    /** `@lib motion, color`: встроенные библиотеки, которые подставляются перед скриптом. */
    val libs: List<String> = emptyList(),
    /** `@depends имя-плагина@1.0`: другие плагины, без которых этот не запустится. */
    val depends: List<String> = emptyList(),
    /** `@requires sdk>=3`. */
    val requires: String = "",
) {
    companion object {
        fun settingFromJson(o: JSONObject): PluginSetting? {
            val key = o.optString("key").take(24).takeIf { it.isNotBlank() && it.all { c -> c.isLetterOrDigit() || c == '_' } } ?: return null
            val type = o.optString("type").takeIf { it == "toggle" || it == "number" || it == "choice" } ?: return null
            val label = o.optString("label").ifBlank { key }.take(40)
            return when (type) {
                "toggle" -> PluginSetting(key, type, if (o.optString("default").equals("true", true) || o.optBoolean("default", false)) "true" else "false", label)
                "number" -> {
                    val lo = o.optDouble("min", 0.0).toFloat()
                    val hi = o.optDouble("max", 1.0).toFloat().coerceAtLeast(lo + 0.0001f)
                    if (!lo.isFinite() || !hi.isFinite() || hi <= lo) return null
                    PluginSetting(key, type, o.optDouble("default", lo.toDouble()).toFloat().coerceIn(lo, hi).toString(), label, lo, hi)
                }
                else -> {
                    val options = o.optJSONArray("options")?.let { a -> List(a.length()) { a.optString(it) } }.orEmpty().filter { it.isNotBlank() }.take(8)
                    if (options.size < 2) null else PluginSetting(key, type, o.optString("default").takeIf { it in options } ?: options.first(), label, options = options)
                }
            }
        }

        private fun list(value: String?): List<String> =
            value.orEmpty().split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }.take(12)

        private val line = Regex("""^\s*(?://+|/\*+|\*)\s*@(\w+)[ \t]+(.+?)\s*(?:\*/)?\s*$""")

        private val settingLine =
            Regex("""^\s*(?://+|/\*+|\*)\s*@setting[ \t]+(\w+)[ \t]+(toggle|number|choice)[ \t]+(\S+)[ \t]*(.*?)\s*(?:\*/)?\s*$""")
        private val rangeText = Regex("""^(-?\d+(?:\.\d+)?)\.\.(-?\d+(?:\.\d+)?)\s*(.*)$""")

        private fun parseSettings(source: String): List<PluginSetting> {
            val found = LinkedHashMap<String, PluginSetting>()
            for (raw in source.lineSequence().take(40)) {
                val m = settingLine.matchEntire(raw) ?: continue
                val key = m.groupValues[1].take(24)
                val type = m.groupValues[2]
                val default = m.groupValues[3]
                val rest = m.groupValues[4]
                val setting = when (type) {
                    "toggle" -> PluginSetting(key, type, if (default.equals("true", true)) "true" else "false", rest.ifBlank { key }.take(40))
                    "number" -> {
                        val r = rangeText.matchEntire(rest)
                        val lo = r?.groupValues?.get(1)?.toFloatOrNull() ?: 0f
                        val hi = (r?.groupValues?.get(2)?.toFloatOrNull() ?: 1f).coerceAtLeast(lo + 0.0001f)
                        val label = (r?.groupValues?.get(3) ?: rest).ifBlank { key }.take(40)
                        if (!lo.isFinite() || !hi.isFinite() || hi <= lo) continue
                        val d = (default.toFloatOrNull()?.takeIf { it.isFinite() } ?: lo).coerceIn(lo, hi)
                        PluginSetting(key, type, d.toString(), label, lo, hi)
                    }
                    else -> {
                        val parts = rest.split(Regex("\\s+"), limit = 2)
                        val options = parts[0].split('|').filter { it.isNotBlank() }.take(8)
                        if (options.size < 2) continue
                        PluginSetting(key, type, default.takeIf { it in options } ?: options.first(), parts.getOrElse(1) { key }.ifBlank { key }.take(40), options = options)
                    }
                }
                if (found.size < DesktopPlugins.MAX_SETTINGS) found.putIfAbsent(key, setting)
            }
            return found.values.toList()
        }

        fun parse(source: String): PluginManifest {
            val values = HashMap<String, String>()
            for (raw in source.lineSequence().take(40)) {
                val match = line.matchEntire(raw) ?: continue
                values.putIfAbsent(match.groupValues[1].lowercase(), match.groupValues[2].trim())
            }
            return PluginManifest(
                name = values["name"]?.take(60)?.takeIf { it.isNotBlank() },
                description = values["description"].orEmpty().take(160),
                version = values["version"].orEmpty().take(16),
                author = values["author"].orEmpty().take(40),
                size = values["size"]?.toIntOrNull()?.coerceIn(DesktopPlugins.MIN_SIZE, DesktopPlugins.MAX_SIZE),
                anchor = values["anchor"]?.let { text ->
                    PluginAnchor.entries.firstOrNull { it.name.equals(text.replace('-', '_'), ignoreCase = true) }
                },
                permissions = values["permissions"].orEmpty().split(',', ' ', ';').map { it.trim().lowercase() }
                    .filter { it in PluginPermission.ALL }.toSet(),
                interactive = values["interactive"].equals("true", ignoreCase = true),
                settings = parseSettings(source),
                libs = list(values["lib"]),
                depends = list(values["depends"]),
                requires = values["requires"].orEmpty().take(40),
            )
        }
    }
}

internal data class DesktopPlugin(
    val id: String,
    val name: String,
    val script: String,
    val enabled: Boolean = true,
    val interactive: Boolean = false,
    val description: String = "",
    val version: String = "",
    val author: String = "",
    /** Сторона квадратной области плагина, dp. */
    val sizeDp: Int = DesktopPlugins.DEFAULT_SIZE,
    val anchor: PluginAnchor = PluginAnchor.TOP_END,
    /** Что плагин просит в @permissions. */
    val requested: Set<String> = emptySet(),
    /** Что пользователь разрешил из запрошенного (или разрешал раньше). */
    val granted: Set<String> = emptySet(),
    /** Непрозрачность плагина на столе, %. */
    val opacity: Int = 100,
    /** Запрещённые пользователем права: плагин даже не спросит снова. Остальные запрошенные — «спрашивать». */
    val blocked: Set<String> = emptySet(),
    val libs: List<String> = emptyList(),
    val depends: List<String> = emptyList(),
    val requires: String = "",
    /** Описание декларативного плагина из визуального конструктора (JSON); пусто у плагинов со своим кодом. */
    val spec: String = "",
    /** Предыдущая версия скрипта для отката после обновления. */
    val previousScript: String = "",
    /** Файл-источник для горячей перезагрузки (адрес документа) и его последняя отметка изменения. */
    val sourceUri: String = "",
    val hotReload: Boolean = false,
    val sourceStamp: Long = 0L,
    /** Предел кадров в секунду: 0 — автоматически. */
    val fpsLimit: Int = 0,
    val settings: List<PluginSetting> = emptyList(),
    /** Значения, которые пользователь изменил; остальное берётся из значений по умолчанию. */
    val values: Map<String, String> = emptyMap(),
) {
    val systemAccess: Boolean get() = PluginPermission.SYSTEM in granted
    val wantsSystem: Boolean get() = PluginPermission.SYSTEM in requested

    fun valueOf(setting: PluginSetting): String = values[setting.key] ?: setting.default

    /** Настройки для скрипта: `canvas.settings` и событие `launchersettings`. */
    fun settingsJson(): String {
        val json = JSONObject()
        for (setting in settings) {
            val raw = valueOf(setting)
            when (setting.type) {
                "toggle" -> json.put(setting.key, raw.equals("true", true))
                "number" -> json.put(
                    setting.key,
                    (raw.toDoubleOrNull() ?: setting.default.toDoubleOrNull() ?: 0.0).takeIf { it.isFinite() } ?: 0.0,
                )
                else -> json.put(setting.key, raw)
            }
        }
        return json.toString()
    }
}

internal class DesktopPlugins(context: Context) {
    private val appContext: Context = context.applicationContext
    val preferences: SharedPreferences = context.getSharedPreferences("desktop_plugin", Context.MODE_PRIVATE)
    private val storage = PluginStorage(context)

    fun current(): List<DesktopPlugin> {
        val saved = preferences.getString("plugins", null)
        if (saved != null) return runCatching { decode(JSONArray(saved)) }.getOrDefault(emptyList())
        return legacy()
    }

    private fun decode(array: JSONArray): List<DesktopPlugin> {
        require(array.length() <= LIMIT)
        return run {
            List(array.length()) { index ->
                val value = array.getJSONObject(index)
                DesktopPlugin(
                    id = value.getString("id"),
                    name = value.getString("name"),
                    script = value.getString("script"),
                    enabled = value.optBoolean("enabled", true),
                    interactive = value.optBoolean("interactive", false),
                    description = value.optString("description"),
                    version = value.optString("version"),
                    author = value.optString("author"),
                    sizeDp = value.optInt("size", DEFAULT_SIZE).coerceIn(MIN_SIZE, MAX_SIZE),
                    anchor = PluginAnchor.entries.firstOrNull { it.name == value.optString("anchor") } ?: PluginAnchor.TOP_END,
                    requested = readSet(value.optJSONArray("requested")) +
                        (if (value.optBoolean("wantsSystem", false)) setOf(PluginPermission.SYSTEM) else emptySet()),
                    granted = readSet(value.optJSONArray("granted")) +
                        (if (value.optBoolean("system", false)) setOf(PluginPermission.SYSTEM) else emptySet()),
                    opacity = value.optInt("opacity", 100).coerceIn(MIN_OPACITY, 100),
                    blocked = readSet(value.optJSONArray("blocked")),
                    libs = readStrings(value.optJSONArray("libs")),
                    depends = readStrings(value.optJSONArray("depends")),
                    requires = value.optString("requires"),
                    spec = value.optString("spec"),
                    previousScript = value.optString("previous"),
                    sourceUri = value.optString("sourceUri"),
                    hotReload = value.optBoolean("hotReload", false),
                    sourceStamp = value.optLong("sourceStamp", 0L),
                    fpsLimit = value.optInt("fpsLimit", 0),
                    settings = readSettings(value.optJSONArray("settings")),
                    values = value.optJSONObject("values")?.let { o -> o.keys().asSequence().associateWith { k -> o.optString(k) } }.orEmpty(),
                )
            }
        }
    }

    private fun legacy(): List<DesktopPlugin> {
        val script = preferences.getString("script", null) ?: return emptyList()
        val name = preferences.getString("name", null).orEmpty()
        val previousExample = name == "desktop-pet.js" &&
            MessageDigest.getInstance("SHA-256").digest(script.toByteArray()).contentEquals(exampleDigest)
        return if (previousExample) emptyList() else listOf(DesktopPlugin("legacy", name, script))
    }

    class InstallResult(val plugins: List<DesktopPlugin>, val mod: ParsedMod?)

    /** Обновление допускается только по идентификатору привязанного файла. */
    fun installPackage(fileName: String, input: java.io.InputStream, targetId: String? = null): InstallResult {
        val buffer = java.io.ByteArrayOutputStream()
        val chunk = ByteArray(16 * 1024)
        while (true) {
            val count = input.read(chunk)
            if (count < 0) break
            buffer.write(chunk, 0, count)
            require(buffer.size() <= PluginPackage.MAX_PACKAGE)
        }
        val parsed = PluginPackage.parse(fileName, buffer.toByteArray())
        return synchronized(writeLock) {
            val current = current()
            if (targetId != null) {
                require(parsed.plugins.size == 1 && parsed.mod == null)
                require(current.any { it.id == targetId && it.enabled && it.hotReload })
            } else require(current.size + parsed.plugins.size <= LIMIT)
            InstallResult(parsed.plugins.map { installParsed(it, targetId) }, parsed.mod)
        }
    }

    /** Совместимый вызов для одного плагина. */
    fun install(fileName: String, input: java.io.InputStream): DesktopPlugin =
        installPackage(fileName, input).plugins.first()

    private fun installParsed(p: ParsedPlugin, targetId: String? = null): DesktopPlugin {
        val manifest = p.manifest
        val name = (manifest.name ?: p.fileName.substringBeforeLast('.')).take(120)
        synchronized(writeLock) {
            val plugins = current()
            val existing = plugins.firstOrNull { it.id == targetId }
            val uniqueName = uniquePluginName(name, plugins.filterNot { it.id == targetId }.map { it.name })
            val installed = if (existing != null) {
                existing.copy(
                    name = uniqueName,
                    script = p.script, description = manifest.description, version = manifest.version,
                    author = manifest.author, requested = manifest.permissions,
                    granted = emptySet(),
                    blocked = existing.blocked.filter { it in manifest.permissions }.toSet(),
                    settings = manifest.settings,
                    values = existing.values.filterKeys { key -> manifest.settings.any { it.key == key } },
                    libs = manifest.libs, depends = manifest.depends, requires = manifest.requires, spec = p.spec,
                    previousScript = if (existing.script != p.script) existing.script.take(PluginPackage.MAX_SCRIPT) else existing.previousScript,
                )
            } else {
                check(plugins.size < LIMIT)
                DesktopPlugin(
                    id = UUID.randomUUID().toString(), name = uniqueName, script = p.script, enabled = false,
                    description = manifest.description, version = manifest.version, author = manifest.author,
                    sizeDp = manifest.size ?: DEFAULT_SIZE, anchor = manifest.anchor ?: PluginAnchor.TOP_END,
                    requested = manifest.permissions, settings = manifest.settings,
                    interactive = false,
                    granted = emptySet(),
                    libs = manifest.libs, depends = manifest.depends, requires = manifest.requires, spec = p.spec,
                )
            }
            if (p.assets.isNotEmpty() || existing != null) PluginAssets.write(appContext, installed.id, p.assets)
            save(if (existing != null) plugins.map { if (it.id == existing.id) installed else it } else plugins + installed)
            return installed
        }
    }

    /** Плагин из визуального конструктора: сохраняет описание и собирает из него скрипт. */
    fun saveDeclarative(name: String, specJson: String, sizeDp: Int, existingId: String?): DesktopPlugin {
        val spec = JSONObject(specJson)
        val needed = DeclarativeRuntime.neededPermissions(spec)
        require((spec.optJSONArray("layers")?.length() ?: 0) <= 12)
        synchronized(writeLock) {
            val plugins = current()
            val existing = plugins.firstOrNull { it.id == existingId }
            val script = DeclarativeRuntime.script(spec.toString())
            val saved = if (existing != null) {
                existing.copy(
                    name = name.take(120), script = script, spec = spec.toString(), sizeDp = sizeDp.coerceIn(MIN_SIZE, MAX_SIZE),
                    requested = needed, granted = existing.granted.intersect(needed), blocked = existing.blocked.intersect(needed),
                    previousScript = existing.script.takeIf { it != script }?.take(PluginPackage.MAX_SCRIPT) ?: existing.previousScript,
                )
            } else {
                check(plugins.size < LIMIT)
                DesktopPlugin(
                    id = UUID.randomUUID().toString(), name = name.take(120), script = script, spec = spec.toString(),
                    sizeDp = sizeDp.coerceIn(MIN_SIZE, MAX_SIZE), interactive = true, requested = needed,
                    description = "", version = "1.0", author = "",
                )
            }
            save(if (existing != null) plugins.map { if (it.id == existing.id) saved else it } else plugins + saved)
            return saved
        }
    }

    fun isInstalled(name: String): Boolean = current().any { it.name.equals(name, ignoreCase = true) }

    fun setEnabled(id: String, enabled: Boolean) = update(id) { it.copy(enabled = enabled) }

    fun setInteractive(id: String, interactive: Boolean) = update(id) { it.copy(interactive = interactive) }

    fun setSize(id: String, sizeDp: Int) = update(id) { it.copy(sizeDp = sizeDp.coerceIn(MIN_SIZE, MAX_SIZE)) }

    fun setAnchor(id: String, anchor: PluginAnchor) = update(id) { it.copy(anchor = anchor) }

    /** Режим права: `allow`, `deny` или `ask` (спросить при первом использовании). */
    fun setPermissionMode(id: String, permission: String, mode: String) = update(id) {
        if (permission !in it.requested || permission !in PluginPermission.ALL) return@update it
        when (mode) {
            "allow" -> it.copy(granted = it.granted + permission, blocked = it.blocked - permission)
            "deny" -> it.copy(granted = it.granted - permission, blocked = it.blocked + permission)
            else -> it.copy(granted = it.granted - permission, blocked = it.blocked - permission)
        }
    }

    fun setFpsLimit(id: String, fps: Int) = update(id) { it.copy(fpsLimit = fps) }

    fun setHotReload(id: String, enabled: Boolean) = update(id) { it.copy(hotReload = enabled) }

    fun linkSource(id: String, uri: String, stamp: Long) = update(id) { it.copy(sourceUri = uri, sourceStamp = stamp) }

    /** Возвращает предыдущую версию скрипта; текущая становится «предыдущей», так что откат можно отменить. */
    fun rollback(id: String) = update(id) {
        if (it.previousScript.isBlank()) it
        else it.copy(script = it.previousScript, previousScript = it.script, spec = "", granted = emptySet(), hotReload = false)
    }

    fun setOpacity(id: String, percent: Int) = update(id) { it.copy(opacity = percent.coerceIn(MIN_OPACITY, 100)) }

    fun setValue(id: String, key: String, value: String) = update(id) { it.copy(values = it.values + (key to value)) }

    fun resetValues(id: String) = update(id) { it.copy(values = emptyMap()) }

    fun remove(id: String) = synchronized(writeLock) {
        save(current().filterNot { it.id == id })
        storage.clear(id)
        PluginAssets.clear(appContext, id)
        PluginMetrics.forget(id)
        PluginLogs.clear(id)
    }

    /** Есть ли у плагина сохранённые данные (хранилище `canvas.launcher.storage`). */
    fun storedKeys(id: String): Int = storage.keys(id).size

    fun clearStorage(id: String) = storage.clear(id)

    private fun update(id: String, transform: (DesktopPlugin) -> DesktopPlugin) = synchronized(writeLock) {
        save(current().map { if (it.id == id) transform(it) else it })
    }

    // A backup is untrusted. Fresh IDs isolate copies from current plugins and grants.
    fun restoreCopies(array: JSONArray, state: JSONObject, assets: Map<String, Map<String, ByteArray>>): Int =
        synchronized(writeLock) {
            val old = current()
            val records = decode(array)
            require(records.isNotEmpty() && records.size + old.size <= LIMIT)
            val ids = records.map { it.id }.toSet()
            require(ids.size == records.size && ids.containsAll(assets.keys))
            val copies = mutableListOf<DesktopPlugin>()
            try {
                for (p in records) {
                    require(p.id.matches(Regex("[a-zA-Z0-9-]{1,64}")))
                    require(p.script.isNotBlank() && p.script.length <= PluginPackage.MAX_SCRIPT)
                    require(p.settings.size <= MAX_SETTINGS && p.libs.size <= 12 && p.depends.size <= 12)
                    require(p.settings.all { it.min.isFinite() && it.max.isFinite() && it.max > it.min &&
                        (it.type != "choice" || it.options.size in 2..8) })
                    val copy = p.copy(
                        id = UUID.randomUUID().toString(),
                        name = uniquePluginName(p.name, (old + copies).map { it.name }),
                        enabled = false, interactive = false, granted = emptySet(), previousScript = "",
                        sourceUri = "", sourceStamp = 0, hotReload = false, fpsLimit = p.fpsLimit.coerceIn(0, 60),
                    )
                    copies += copy
                    PluginAssets.write(appContext, copy.id, assets[p.id].orEmpty())
                    for (key in state.keys()) if (key.startsWith(p.id + "/")) {
                        require(storage.set(copy.id, key.substringAfter('/'), state.getString(key)))
                    }
                }
                save(old + copies)
                copies.size
            } catch (e: Exception) {
                copies.forEach { PluginAssets.clear(appContext, it.id); storage.clear(it.id) }
                throw e
            }
        }

    private fun save(plugins: List<DesktopPlugin>) {
        val array = JSONArray()
        for (plugin in plugins) array.put(JSONObject().apply {
            put("id", plugin.id)
            put("name", plugin.name)
            put("script", plugin.script)
            put("enabled", plugin.enabled)
            put("interactive", plugin.interactive)
            put("description", plugin.description)
            put("version", plugin.version)
            put("author", plugin.author)
            put("size", plugin.sizeDp)
            put("anchor", plugin.anchor.name)
            put("requested", JSONArray(plugin.requested.toList()))
            put("granted", JSONArray(plugin.granted.toList()))
            put("opacity", plugin.opacity)
            put("blocked", JSONArray(plugin.blocked.toList()))
            put("libs", JSONArray(plugin.libs))
            put("depends", JSONArray(plugin.depends))
            put("requires", plugin.requires)
            put("spec", plugin.spec)
            put("previous", plugin.previousScript)
            put("sourceUri", plugin.sourceUri)
            put("hotReload", plugin.hotReload)
            put("sourceStamp", plugin.sourceStamp)
            put("fpsLimit", plugin.fpsLimit)
            put("settings", JSONArray().also { list ->
                for (st in plugin.settings) list.put(JSONObject().put("key", st.key).put("type", st.type).put("default", st.default)
                    .put("label", st.label).put("min", st.min.toDouble()).put("max", st.max.toDouble())
                    .put("options", JSONArray(st.options)))
            })
            put("values", JSONObject(plugin.values))
        })
        preferences.edit().putString("plugins", array.toString()).remove("name").remove("script").apply()
    }

    private fun readStrings(array: JSONArray?): List<String> =
        if (array == null) emptyList() else List(array.length()) { array.optString(it) }.filter { it.isNotBlank() }

    private fun readSet(array: JSONArray?): Set<String> =
        if (array == null) emptySet() else List(array.length()) { array.optString(it) }.filter { it in PluginPermission.ALL }.toSet()

    private fun readSettings(array: JSONArray?): List<PluginSetting> {
        if (array == null) return emptyList()
        return List(array.length()) { i ->
            val o = array.getJSONObject(i)
            val options = o.optJSONArray("options")
            PluginSetting(
                key = o.getString("key"), type = o.getString("type"), default = o.optString("default"),
                label = o.optString("label"), min = o.optDouble("min", 0.0).toFloat(), max = o.optDouble("max", 1.0).toFloat(),
                options = if (options == null) emptyList() else List(options.length()) { options.getString(it) },
            )
        }
    }

    companion object {
        const val MAX_SETTINGS = 8
        const val LIMIT = 8
        const val MIN_OPACITY = 20
        const val MIN_SIZE = 64
        const val MAX_SIZE = 200
        const val DEFAULT_SIZE = 116
        private val writeLock = Any()
        private val exampleDigest = "8466eb0c76492a347a279c8dcb4611bdbae6000fca6919d16e8a55e90a7a3fe4"
            .chunked(2).map { it.toInt(16).toByte() }.toByteArray()
    }
}

@Composable
internal fun desktopPlugins(store: DesktopPlugins): State<List<DesktopPlugin>> =
    produceState(androidx.compose.runtime.remember(store) { store.current() }, store) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            value = store.current()
        }
        store.preferences.registerOnSharedPreferenceChangeListener(listener)
        value = store.current()
        try {
            awaitCancellation()
        } finally {
            store.preferences.unregisterOnSharedPreferenceChangeListener(listener)
        }
    }
