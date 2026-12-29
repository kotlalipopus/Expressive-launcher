package com.example.expressivelauncher.data

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Версия SDK плагинов. Плагин может потребовать минимальную в `@requires sdk>=3`. */
internal object PluginSdk {
    const val VERSION = 3
}

private val mainHandler = Handler(Looper.getMainLooper())

// ---------- Шина событий между плагинами ----------

/** Шина событий: плагины подписываются на темы и общаются друг с другом в реальном времени. */
internal object PluginBus {
    class Message(val from: String, val topic: String, val data: String)

    private val mutableFlow = MutableSharedFlow<Message>(extraBufferCapacity = 128, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val flow: SharedFlow<Message> = mutableFlow.asSharedFlow()
    private val topicPattern = Regex("^[a-zA-Z0-9_.:-]{1,48}$")

    /** Сообщение до 8 КБ; тема из латинских букв, цифр и `_ . : -`. Лаунчер публикует темы `launcher.*`. */
    fun emit(from: String, topic: String, data: String): Boolean {
        if (!topicPattern.matches(topic) || data.length > 8 * 1024) return false
        return mutableFlow.tryEmit(Message(from, topic, data))
    }
}

// ---------- Журнал, метрики, состояния ----------

internal object PluginLogs {
    class Line(val time: Long, val level: Int, val text: String)

    private val buffers = HashMap<String, ArrayDeque<Line>>()
    var version by mutableIntStateOf(0)
        private set

    @Synchronized
    fun add(id: String, level: Int, text: String) {
        val buffer = buffers.getOrPut(id) { ArrayDeque() }
        buffer.addLast(Line(System.currentTimeMillis(), level, text.take(600)))
        while (buffer.size > 200) buffer.removeFirst()
        version++
    }

    @Synchronized
    fun lines(id: String): List<Line> = buffers[id]?.toList().orEmpty()

    @Synchronized
    fun clear(id: String) {
        buffers.remove(id)
        version++
    }
}

internal object PluginMetrics {
    /** Раз в секунду от самого плагина: кадры, доля занятого времени, куча JS, самый долгий кадр, вызовы моста. */
    class Sample(val fps: Int, val cpu: Int, val heapKb: Int, val maxFrameMs: Int, val calls: Int, val at: Long)

    val latest = mutableStateMapOf<String, Sample>()

    fun report(id: String, sample: Sample) {
        mainHandler.post { latest[id] = sample }
    }

    fun forget(id: String) {
        mainHandler.post { latest.remove(id) }
    }
}

internal enum class PluginState { Stopped, Starting, Running, Paused, Suspended, Crashed, Blocked }

internal object PluginStates {
    val map = mutableStateMapOf<String, PluginState>()
    val restarts = mutableStateMapOf<String, Int>()

    fun set(id: String, state: PluginState) {
        if (map[id] != state) map[id] = state
    }
}

enum class PluginPerfMode { AUTO, PERFORMANCE, SAVER }

/** Общая политика производительности плагинов: режим выбирает пользователь, предел кадров считается из него и из нагрузки. */
internal object PluginPerf {
    var mode by androidx.compose.runtime.mutableStateOf(PluginPerfMode.AUTO)
        private set
    private var prefs: android.content.SharedPreferences? = null

    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences("plugin_perf", Context.MODE_PRIVATE)
        prefs = p
        mode = PluginPerfMode.entries.firstOrNull { it.name == p.getString("mode", null) } ?: PluginPerfMode.AUTO
    }

    fun updateMode(value: PluginPerfMode) {
        mode = value
        prefs?.edit()?.putString("mode", value.name)?.apply()
    }

    /** Предел кадров для плагина: настройка плагина, режим, энергосбережение, уровень адаптивной плавности и реальная нагрузка. */
    fun fpsCap(pluginLimit: Int, powerSave: Boolean, motionLevel: Int, cpuPercent: Int): Int {
        var cap = if (mode == PluginPerfMode.SAVER) 24 else 60
        if (pluginLimit > 0) cap = minOf(cap, pluginLimit)
        if (powerSave) cap = minOf(cap, 12)
        if (mode == PluginPerfMode.AUTO) {
            if (motionLevel >= 1) cap = minOf(cap, 45)
            if (motionLevel >= 2) cap = minOf(cap, 30)
            if (cpuPercent > 40) cap = minOf(cap, 30)
            if (cpuPercent > 65) cap = minOf(cap, 15)
        }
        return cap.coerceAtLeast(5)
    }
}

/** Живой плагин для отладчика: выполнить код в его контексте и перезапустить. */
internal interface PluginHandle {
    fun eval(code: String, callback: (String) -> Unit)
}

internal object PluginRuntime {
    val handles = HashMap<String, PluginHandle>()
    val reloadTicks = mutableStateMapOf<String, Int>()

    fun reload(id: String) {
        reloadTicks[id] = (reloadTicks[id] ?: 0) + 1
    }
}

// ---------- Запросы плагинов к интерфейсу ----------

/** Окна, меню, диалоги и запросы прав, которые плагины открывают поверх рабочего стола. */
internal object PluginUi {
    class Window(val id: String, val pluginId: String, val title: String, val html: String, val widthDp: Int, val heightDp: Int, val dock: String)
    class Menu(val id: String, val pluginId: String, val items: List<Pair<String, String>>, val x: Float, val y: Float)
    class Dialog(val id: String, val pluginId: String, val title: String, val message: String, val buttons: List<String>)
    class Ask(val pluginId: String, val pluginName: String, val permission: String)
    class Reply(val pluginId: String, val kind: String, val id: String, val value: String)
    class WindowMessage(val pluginId: String, val windowId: String, val json: String)

    val windows = mutableStateListOf<Window>()
    val menus = mutableStateListOf<Menu>()
    val dialogs = mutableStateListOf<Dialog>()
    val asks = mutableStateListOf<Ask>()

    val replies = MutableSharedFlow<Reply>(extraBufferCapacity = 32)
    val toWindow = MutableSharedFlow<WindowMessage>(extraBufferCapacity = 32)

    fun openWindow(window: Window) = mainHandler.post {
        if (windows.none { it.pluginId == window.pluginId && it.id == window.id } &&
            windows.count { it.pluginId == window.pluginId } < 2 && windows.size < 5) windows += window
    }

    fun closeWindow(pluginId: String, id: String) = mainHandler.post { windows.removeAll { it.pluginId == pluginId && it.id == id } }

    fun closePluginWindows(pluginId: String) = mainHandler.post {
        windows.removeAll { it.pluginId == pluginId }
        menus.removeAll { it.pluginId == pluginId }
        dialogs.removeAll { it.pluginId == pluginId }
        asks.removeAll { it.pluginId == pluginId }
    }

    fun openMenu(menu: Menu) = mainHandler.post {
        menus.clear()
        menus += menu
    }

    fun openDialog(dialog: Dialog) = mainHandler.post { if (dialogs.size < 3) dialogs += dialog }

    fun ask(pluginId: String, pluginName: String, permission: String) = mainHandler.post {
        if (asks.none { it.pluginId == pluginId && it.permission == permission }) asks += Ask(pluginId, pluginName, permission)
    }
}

// ---------- Менеджер зависимостей ----------

internal object PluginDeps {
    class Lib(val name: String, val version: String, val source: String)

    /** `kind`: sdk, lib, libver, plugin, pluginver. */
    class Issue(val kind: String, val subject: String)

    private var cache: Map<String, Lib>? = null
    private val libHeader = Regex("""^\s*//\s*@lib\s+(\S+)\s+(\S+)""")

    /** Встроенные библиотеки лежат в assets/libs; первая строка файла: `// @lib имя версия`. */
    fun libs(context: Context): Map<String, Lib> = cache ?: load(context).also { cache = it }

    private fun load(context: Context): Map<String, Lib> {
        val result = LinkedHashMap<String, Lib>()
        val names = runCatching { context.assets.list("libs")?.toList().orEmpty() }.getOrDefault(emptyList())
        for (file in names.filter { it.endsWith(".js") }) {
            runCatching {
                val text = context.assets.open("libs/$file").use { it.readBytes().toString(Charsets.UTF_8) }
                val m = libHeader.find(text.lineSequence().firstOrNull().orEmpty()) ?: return@runCatching
                result[m.groupValues[1].lowercase()] = Lib(m.groupValues[1].lowercase(), m.groupValues[2], text)
            }
        }
        return result
    }

    /** Сравнение версий вида 1.2.3: меньше нуля — [a] старее [b]. */
    fun compareVersions(a: String, b: String): Int {
        val x = a.split('.').map { it.toIntOrNull() ?: 0 }
        val y = b.split('.').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(x.size, y.size)) {
            val d = x.getOrElse(i) { 0 } - y.getOrElse(i) { 0 }
            if (d != 0) return d
        }
        return 0
    }

    private fun split(entry: String): Pair<String, String> {
        val at = entry.indexOf('@')
        return if (at < 0) entry.trim().lowercase() to "" else entry.substring(0, at).trim().lowercase() to entry.substring(at + 1).trim()
    }

    fun check(context: Context, plugin: DesktopPlugin, all: List<DesktopPlugin>): List<Issue> {
        val issues = ArrayList<Issue>()
        Regex("""sdk\s*>=\s*(\d+)""").find(plugin.requires)?.let { m ->
            if ((m.groupValues[1].toIntOrNull() ?: 0) > PluginSdk.VERSION) issues += Issue("sdk", m.groupValues[1])
        }
        val available = libs(context)
        for (entry in plugin.libs) {
            val (name, version) = split(entry)
            val lib = available[name]
            if (lib == null) issues += Issue("lib", name)
            else if (version.isNotEmpty() && compareVersions(lib.version, version) < 0) issues += Issue("libver", "$name@$version")
        }
        for (entry in plugin.depends) {
            val (name, version) = split(entry)
            val other = all.firstOrNull { it.id != plugin.id && it.name.equals(name, ignoreCase = true) }
            if (other == null) issues += Issue("plugin", name)
            else if (version.isNotEmpty() && compareVersions(other.version.ifBlank { "0" }, version) < 0) issues += Issue("pluginver", "$name@$version")
        }
        return issues
    }

    /** Исходники подключённых библиотек: подставляются перед скриптом плагина. */
    fun bundle(context: Context, plugin: DesktopPlugin): String {
        val available = libs(context)
        return plugin.libs.map { split(it).first }.distinct().mapNotNull { available[it]?.source }.joinToString("\n")
    }
}

// ---------- Форматы плагинов и модов: .js, .json, .zip ----------

internal class ParsedPlugin(
    val fileName: String,
    val script: String,
    val manifest: PluginManifest,
    val assets: Map<String, ByteArray> = emptyMap(),
    val spec: String = "",
)

internal class ParsedMod(val name: String, val version: String, val settings: JSONObject)

internal class ParsedPackage(val plugins: List<ParsedPlugin>, val mod: ParsedMod?)

internal object PluginPackage {
    const val MAX_SCRIPT = 64 * 1024
    const val MAX_PACKAGE = 10 * 1024 * 1024
    private const val MAX_ASSET = 2 * 1024 * 1024
    private val assetExt = setOf("png", "jpg", "jpeg", "webp", "gif", "svg", "woff", "woff2", "ttf", "json", "txt", "mp3", "ogg", "wav")

    fun parse(fileName: String, bytes: ByteArray): ParsedPackage {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return when (ext) {
            "js" -> {
                require(bytes.size in 1..MAX_SCRIPT)
                ParsedPackage(listOf(fromScript(fileName, String(bytes, Charsets.UTF_8))), null)
            }
            "json" -> parseJson(fileName, String(bytes, Charsets.UTF_8))
            "zip" -> parseZip(fileName, bytes)
            else -> throw IllegalArgumentException("unsupported format")
        }
    }

    private fun fromScript(fileName: String, text: String): ParsedPlugin {
        val source = text.removePrefix("\uFEFF")
        require(source.isNotBlank() && source.length <= MAX_SCRIPT)
        return ParsedPlugin(fileName, source, PluginManifest.parse(source))
    }

    private fun parseJson(fileName: String, text: String): ParsedPackage {
        val o = JSONObject(text.removePrefix("\uFEFF"))
        return when (o.optString("format", "expressive-plugin")) {
            "expressive-mod", "expressive-bundle" -> {
                val list = o.optJSONArray("plugins")
                require((list?.length() ?: 0) <= DesktopPlugins.LIMIT)
                val plugins = if (list == null) emptyList() else List(list.length()) { pluginFromJson(fileName, list.getJSONObject(it), null, emptyMap()) }
                ParsedPackage(plugins.take(DesktopPlugins.LIMIT), modFromJson(o))
            }
            else -> ParsedPackage(listOf(pluginFromJson(fileName, o, null, emptyMap())), null)
        }
    }

    private fun modFromJson(o: JSONObject): ParsedMod? {
        val settings = o.optJSONObject("settings") ?: return null
        return ParsedMod(o.optString("name", "Мод").take(60), o.optString("version").take(16), settings)
    }

    fun manifestFromJson(o: JSONObject): PluginManifest {
        fun strings(key: String): List<String> {
            val value = o.opt(key)
            return when (value) {
                is JSONArray -> List(value.length()) { value.optString(it) }
                is String -> value.split(',', ' ').filter { it.isNotBlank() }
                else -> emptyList()
            }.map { it.trim() }.filter { it.isNotEmpty() }
        }
        val settingsArray = o.optJSONArray("settings")
        return PluginManifest(
            name = o.optString("name").takeIf { it.isNotBlank() }?.take(60),
            description = o.optString("description").take(160),
            version = o.optString("version").take(16),
            author = o.optString("author").take(40),
            size = if (o.has("size")) o.optInt("size").coerceIn(DesktopPlugins.MIN_SIZE, DesktopPlugins.MAX_SIZE) else null,
            anchor = PluginAnchor.entries.firstOrNull { it.name.equals(o.optString("anchor").replace('-', '_'), ignoreCase = true) },
            permissions = strings("permissions").map { it.lowercase() }.filter { it in PluginPermission.ALL }.toSet(),
            interactive = o.optBoolean("interactive", false),
            settings = if (settingsArray == null) emptyList() else
                List(minOf(settingsArray.length(), DesktopPlugins.MAX_SETTINGS)) { PluginManifest.settingFromJson(settingsArray.getJSONObject(it)) }.filterNotNull().take(DesktopPlugins.MAX_SETTINGS),
            libs = strings("libs"),
            depends = strings("depends"),
            requires = o.optString("requires").take(40),
        )
    }

    private fun pluginFromJson(fileName: String, o: JSONObject, mainScript: String?, assets: Map<String, ByteArray>): ParsedPlugin {
        val spec = o.optJSONObject("spec")
        require(spec == null || (!o.has("script") && (spec.optJSONArray("layers")?.length() ?: 0) <= 12))
        val script = when {
            o.has("script") -> o.getString("script")
            spec != null -> DeclarativeRuntime.script(spec.toString())
            mainScript != null -> mainScript
            else -> throw IllegalArgumentException("no script")
        }
        require(script.isNotBlank() && script.length <= MAX_SCRIPT)
        var manifest = manifestFromJson(o)
        if (spec != null && manifest.permissions.isEmpty()) manifest = manifest.copy(permissions = DeclarativeRuntime.neededPermissions(spec))
        return ParsedPlugin(fileName, script, manifest, assets, spec?.toString().orEmpty())
    }

    private fun safePath(name: String): String? {
        val n = name.replace('\\', '/')
        if (!validPluginPath(n)) return null
        return n
    }

    private fun parseZip(fileName: String, bytes: ByteArray): ParsedPackage {
        require(bytes.size <= MAX_PACKAGE)
        var manifestText: String? = null
        var modText: String? = null
        val texts = HashMap<String, String>()
        val libs = ArrayList<Pair<String, String>>()
        val assets = LinkedHashMap<String, ByteArray>()
        var total = 0L
        var count = 0
        val paths = mutableSetOf<String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                count++
                require(count <= 96)
                val name = requireNotNull(safePath(entry.name.removeSuffix("/")))
                require(paths.add(name))
                if (entry.isDirectory) require(zip.read() == -1) else {
                    val data = readLimited(zip, MAX_ASSET)
                    total += data.size
                    require(total <= MAX_PACKAGE)
                    when {
                        name == "manifest.json" -> manifestText = String(data, Charsets.UTF_8)
                        name == "mod.json" -> modText = String(data, Charsets.UTF_8)
                        name.startsWith("libs/") && name.endsWith(".js") -> libs += name to String(data, Charsets.UTF_8)
                        name.startsWith("assets/") && name.substringAfterLast('.', "").lowercase() in assetExt ->
                            assets[name.removePrefix("assets/")] = data
                        name.endsWith(".js") -> texts[name] = String(data, Charsets.UTF_8)
                    }
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        val manifestJson = manifestText?.let { JSONObject(it.removePrefix("\uFEFF")) }
        val mainName = manifestJson?.optString("main")?.takeIf { it.isNotBlank() } ?: "main.js"
        val main = texts[safePath(mainName) ?: "main.js"]
        val bundled = libs.sortedBy { it.first }.joinToString("\n") { it.second }
        val plugin = when {
            manifestJson != null -> pluginFromJson(fileName, manifestJson, main?.let { bundled + "\n" + it }, assets)
            main != null -> fromScript(fileName, bundled + (if (bundled.isEmpty()) "" else "\n") + main).let { ParsedPlugin(it.fileName, it.script, it.manifest, assets) }
            else -> null
        }
        val mod = modText?.let { modFromJson(JSONObject(it.removePrefix("\uFEFF"))) }
        require(plugin != null || mod != null)
        return ParsedPackage(listOfNotNull(plugin), mod)
    }

    private fun readLimited(input: InputStream, limit: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            out.write(buffer, 0, n)
            require(out.size() <= limit)
        }
        return out.toByteArray()
    }

    /** Манифест установленного плагина для экспорта в .json и .zip. */
    fun manifestJson(plugin: DesktopPlugin, withScript: Boolean): JSONObject {
        val o = JSONObject()
            .put("format", "expressive-plugin")
            .put("name", plugin.name).put("description", plugin.description).put("version", plugin.version).put("author", plugin.author)
            .put("size", plugin.sizeDp).put("anchor", plugin.anchor.name.lowercase().replace('_', '-'))
            .put("permissions", JSONArray(plugin.requested.toList())).put("interactive", plugin.interactive)
            .put("libs", JSONArray(plugin.libs)).put("depends", JSONArray(plugin.depends)).put("requires", plugin.requires)
            .put("settings", JSONArray().also { list ->
                for (s in plugin.settings) list.put(
                    JSONObject().put("key", s.key).put("type", s.type).put("default", s.default).put("label", s.label)
                        .put("min", s.min.toDouble()).put("max", s.max.toDouble()).put("options", JSONArray(s.options)),
                )
            })
        if (plugin.spec.isNotBlank()) o.put("spec", JSONObject(plugin.spec))
        else if (withScript) o.put("script", plugin.script)
        else o.put("main", "main.js")
        return o
    }

    fun exportJson(plugin: DesktopPlugin): ByteArray = manifestJson(plugin, true).toString(2).toByteArray(Charsets.UTF_8)

    fun exportZip(context: Context, plugin: DesktopPlugin): ByteArray {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { zip ->
            zip.putNextEntry(ZipEntry("manifest.json"))
            zip.write(manifestJson(plugin, false).toString(2).toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            if (plugin.spec.isBlank()) {
                zip.putNextEntry(ZipEntry("main.js"))
                zip.write(plugin.script.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            for ((rel, data) in PluginAssets.all(context, plugin.id)) {
                zip.putNextEntry(ZipEntry("assets/$rel"))
                zip.write(data)
                zip.closeEntry()
            }
        }
        return bytes.toByteArray()
    }
}

/** Файлы пакета плагина (картинки, шрифты). Отдаются песочнице только по адресу `https://plugin.local/assets/…`. */
internal object PluginAssets {
    private fun dir(context: Context, id: String): File {
        require(id.matches(Regex("[a-zA-Z0-9-]{1,64}")))
        return File(context.filesDir, "plugin_assets/$id")
    }

    fun write(context: Context, id: String, assets: Map<String, ByteArray>) {
        require(assets.keys.all { validPluginPath(it) })
        require(assets.values.sumOf { it.size.toLong() } <= PluginPackage.MAX_PACKAGE)
        val dir = dir(context, id)
        dir.deleteRecursively()
        if (assets.isEmpty()) return
        for ((rel, data) in assets) {
            val file = File(dir, rel)
            if (!file.canonicalPath.startsWith(dir.canonicalPath + File.separator)) continue
            file.parentFile?.mkdirs()
            file.writeBytes(data)
        }
    }

    fun read(context: Context, id: String, rel: String): ByteArray? {
        val dir = dir(context, id)
        if (!validPluginPath(rel)) return null
        val file = File(dir, rel)
        return runCatching {
            if (file.canonicalPath.startsWith(dir.canonicalPath + File.separator) && file.isFile) file.readBytes() else null
        }.getOrNull()
    }

    fun all(context: Context, id: String): Map<String, ByteArray> {
        val dir = dir(context, id)
        if (!dir.isDirectory) return emptyMap()
        return dir.walkTopDown().filter { it.isFile }.associate { it.relativeTo(dir).path.replace('\\', '/') to it.readBytes() }
    }

    fun clear(context: Context, id: String) {
        dir(context, id).deleteRecursively()
    }
}

// ---------- Моды ----------

/** Применяет `settings` мода к настройкам лаунчера. Разрешены только безопасные визуальные параметры. */
internal fun Settings.withMod(o: JSONObject): Settings {
    var s = this
    fun number(key: String): Float? = if (o.has(key)) o.optDouble(key, Double.NaN).takeIf { it.isFinite() }?.toFloat() else null
    number("cornerScale")?.let { s = s.copy(cornerScale = it.coerceIn(0.5f, 1.5f)) }
    number("animSpeed")?.let { s = s.copy(animSpeed = it.coerceIn(0.5f, 2f)) }
    number("animBounce")?.let { s = s.copy(animBounce = it.coerceIn(0f, 2f)) }
    number("glassOpacity")?.let { s = s.copy(glassOpacity = it.coerceIn(0f, 1f)) }
    number("glassHighlightStrength")?.let { s = s.copy(glassHighlightStrength = it.coerceIn(0f, 1f)) }
    number("glassFluidity")?.let { s = s.copy(glassFluidity = it.coerceIn(0f, 3f)) }
    number("blurStrength")?.let { s = s.copy(blurStrength = it.coerceIn(0f, 2f)) }
    IconShape.entries.firstOrNull { it.name.equals(o.optString("iconShape"), ignoreCase = true) }?.let { s = s.copy(iconShape = it) }
    return s
}

// ---------- Резервные копии ----------

internal object PluginBackup {
    /** Все плагины, их данные и файлы пакетов одним .zip. */
    fun export(context: Context, store: DesktopPlugins, out: OutputStream) {
        ZipOutputStream(out).use { zip ->
            val plugins = store.current()
            val ids = plugins.map { it.id }.toSet()
            val storage = context.getSharedPreferences("plugin_storage", Context.MODE_PRIVATE).all
            val data = JSONObject()
            for ((k, v) in storage) if (v is String && k.substringBefore('/') in ids) data.put(k, v)
            val records = JSONArray(store.preferences.getString("plugins", "[]"))
            for (i in 0 until records.length()) {
                val record = records.getJSONObject(i)
                for (field in listOf("sourceUri", "sourceStamp", "hotReload", "granted", "system", "previous")) {
                    record.remove(field)
                }
            }
            val backup = JSONObject()
                .put("format", "expressive-plugin-backup").put("version", 1)
                .put("plugins", records.toString())
                .put("storage", data)
            zip.putNextEntry(ZipEntry("backup.json"))
            zip.write(backup.toString().toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            for (plugin in plugins) {
                for ((rel, bytes) in PluginAssets.all(context, plugin.id)) {
                    zip.putNextEntry(ZipEntry("assets/${plugin.id}/$rel"))
                    zip.write(bytes)
                    zip.closeEntry()
                }
            }
        }
    }

    /** Добавляет отключённые копии без переноса разрешений и ссылок на файлы. */
    fun restore(context: Context, store: DesktopPlugins, input: InputStream): Int {
        var backup: JSONObject? = null
        val assets = HashMap<String, MutableMap<String, ByteArray>>()
        var total = 0L
        val seen = mutableSetOf<String>()
        ZipInputStream(input).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                val name = entry.name.replace('\\', '/')
                require(seen.size < 800 && seen.add(name) && validPluginPath(name.removeSuffix("/"), 200))
                if (entry.isDirectory) require(zip.read() == -1) else {
                    val out = ByteArrayOutputStream()
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val n = zip.read(buffer)
                        if (n < 0) break
                        out.write(buffer, 0, n)
                        total += n
                        require(total <= PluginPackage.MAX_PACKAGE * 3L)
                        require(out.size() <= if (name == "backup.json") 4 * 1024 * 1024 else 2 * 1024 * 1024)
                    }
                    val bytes = out.toByteArray()
                    when {
                        name == "backup.json" -> backup = JSONObject(String(bytes, Charsets.UTF_8))
                        name.startsWith("assets/") -> {
                            val rest = name.removePrefix("assets/")
                            val id = rest.substringBefore('/')
                            val rel = rest.substringAfter('/', "")
                            if (id.isNotEmpty() && rel.isNotEmpty()) assets.getOrPut(id) { LinkedHashMap() }[rel] = bytes
                        }
                    }
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        val data = requireNotNull(backup)
        require(data.optString("format") == "expressive-plugin-backup")
        val plugins = JSONArray(data.getString("plugins"))
        require(data.getInt("version") == 1)
        return store.restoreCopies(plugins, data.optJSONObject("storage") ?: JSONObject(), assets)
    }
}

// ---------- Визуальный конструктор: исполнитель декларативных плагинов ----------

/**
 * Декларативный плагин — это описание (spec) слоёв: текст, фигуры, кольца, полосы, кнопки. Исполнитель ниже рисует
 * его на canvas и обновляет раз в секунду. Конструктор в настройках создаёт именно такие плагины, но spec можно
 * писать и руками в .json.
 */
internal object DeclarativeRuntime {
    fun script(specJson: String): String {
        val request = if (PluginPermission.SYSTEM in neededPermissions(JSONObject(specJson))) {
            "canvas.launcher.request('system');"
        } else ""
        return "// @name declarative\nconst SPEC = " + specJson + ";\n" + request + RUNTIME
    }

    /** Права, которые нужны источникам данных и действиям из spec. */
    fun neededPermissions(spec: JSONObject): Set<String> {
        val result = HashSet<String>()
        val layers = spec.optJSONArray("layers") ?: return result
        for (i in 0 until layers.length()) {
            val layer = layers.optJSONObject(i) ?: continue
            if (layer.optString("source") in setOf("battery", "memory", "storage", "network")) result += PluginPermission.SYSTEM
            if (layer.optString("text").let { t -> listOf("{battery}", "{memory}", "{storage}", "{network}").any { t.contains(it) } }) result += PluginPermission.SYSTEM
            val action = layer.optString("action")
            if (action.startsWith("launchApp:")) result += PluginPermission.LAUNCH
            if (action == "torch") result += PluginPermission.TORCH
        }
        return result
    }

    private const val RUNTIME = """
const ctx = canvas.getContext('2d');
const L = canvas.launcher;
const T = () => canvas.launcherTheme || { dark: true, accent: '#0A84FF' };
let sys = null, visible = true, counter = Number(L.storage.get('counter', 0)) || 0;
const pad = n => String(n).padStart(2, '0');
const S = () => 240;
function ink() { return T().dark ? '255,255,255' : '20,20,24'; }
function rgba(c, a) {
  if (c === 'auto' || !c) return 'rgba(' + ink() + ',' + a + ')';
  if (c === 'accent') c = T().accent;
  if (c[0] === '#' && c.length === 7) {
    const r = parseInt(c.slice(1, 3), 16), g = parseInt(c.slice(3, 5), 16), b = parseInt(c.slice(5, 7), 16);
    return 'rgba(' + r + ',' + g + ',' + b + ',' + a + ')';
  }
  return c;
}
function value(source) {
  const d = new Date();
  switch (source) {
    case 'battery': return sys ? sys.battery.level / 100 : 0;
    case 'memory': return sys ? sys.memory.percent / 100 : 0;
    case 'storage': return sys ? sys.storage.percent / 100 : 0;
    case 'day': return (d.getHours() * 60 + d.getMinutes()) / 1440;
    case 'minute': return (d.getSeconds() + d.getMilliseconds() / 1000) / 60;
    case 'counter': return (counter % 100) / 100;
    default: return 0;
  }
}
function text(t) {
  const d = new Date();
  return String(t || '').replace(/\{(\w+)\}/g, (m, k) => {
    switch (k) {
      case 'time': return pad(d.getHours()) + ':' + pad(d.getMinutes());
      case 'timeSec': return pad(d.getHours()) + ':' + pad(d.getMinutes()) + ':' + pad(d.getSeconds());
      case 'hour': return pad(d.getHours());
      case 'minute': return pad(d.getMinutes());
      case 'date': return d.toLocaleDateString(undefined, { day: 'numeric', month: 'long' });
      case 'weekday': return d.toLocaleDateString(undefined, { weekday: 'long' });
      case 'day': return String(d.getDate());
      case 'month': return d.toLocaleDateString(undefined, { month: 'long' });
      case 'battery': return sys ? sys.battery.level + '%' : '–';
      case 'memory': return sys ? sys.memory.percent + '%' : '–';
      case 'storage': return sys ? sys.storage.percent + '%' : '–';
      case 'network': return sys ? sys.network : '–';
      case 'counter': return String(counter);
      default: return m;
    }
  });
}
function rr(x, y, w, h, r) { ctx.beginPath(); ctx.roundRect(x, y, w, h, r); }
function draw() {
  if (!visible) return;
  sys = L.has('system') ? L.system() : null;
  ctx.clearRect(0, 0, 240, 240);
  const bg = SPEC.background;
  if (bg && bg.type && bg.type !== 'none') {
    ctx.fillStyle = rgba(bg.color || 'auto', bg.alpha == null ? 0.16 : bg.alpha);
    if (bg.type === 'circle') { ctx.beginPath(); ctx.arc(120, 120, 118, 0, 7); ctx.fill(); }
    else { rr(2, 2, 236, 236, (bg.radius == null ? 0.25 : bg.radius) * 236); ctx.fill(); }
  }
  for (const layer of SPEC.layers || []) {
    const x = (layer.x == null ? 0.5 : layer.x) * 240, y = (layer.y == null ? 0.5 : layer.y) * 240;
    const a = layer.alpha == null ? 1 : layer.alpha;
    if (layer.type === 'text') {
      ctx.fillStyle = rgba(layer.color || 'auto', a);
      ctx.font = (layer.weight || 500) + ' ' + Math.round((layer.size || 0.2) * 240) + 'px sans-serif';
      ctx.textAlign = layer.align || 'center'; ctx.textBaseline = 'middle';
      ctx.fillText(text(layer.text), x, y);
    } else if (layer.type === 'shape') {
      const w = (layer.w == null ? 0.4 : layer.w) * 240, h = (layer.h == null ? 0.4 : layer.h) * 240;
      ctx.fillStyle = rgba(layer.color || 'accent', a);
      if (layer.shape === 'circle') { ctx.beginPath(); ctx.ellipse(x, y, w / 2, h / 2, 0, 0, 7); ctx.fill(); }
      else { rr(x - w / 2, y - h / 2, w, h, (layer.radius == null ? 0.15 : layer.radius) * Math.min(w, h)); ctx.fill(); }
    } else if (layer.type === 'ring') {
      const r = (layer.r == null ? 0.35 : layer.r) * 240, lw = (layer.width == null ? 0.09 : layer.width) * 240, v = value(layer.source);
      ctx.lineWidth = lw; ctx.lineCap = 'round';
      ctx.strokeStyle = rgba('auto', 0.16 * a); ctx.beginPath(); ctx.arc(x, y, r, 0, 7); ctx.stroke();
      ctx.strokeStyle = rgba(layer.color || 'accent', a); ctx.beginPath(); ctx.arc(x, y, r, -Math.PI / 2, -Math.PI / 2 + Math.PI * 2 * v); ctx.stroke();
    } else if (layer.type === 'bar') {
      const w = (layer.w == null ? 0.7 : layer.w) * 240, h = (layer.h == null ? 0.1 : layer.h) * 240, v = value(layer.source);
      ctx.fillStyle = rgba('auto', 0.16 * a); rr(x - w / 2, y - h / 2, w, h, h / 2); ctx.fill();
      ctx.fillStyle = rgba(layer.color || 'accent', a); rr(x - w / 2, y - h / 2, Math.max(h, w * v), h, h / 2); ctx.fill();
    } else if (layer.type === 'button') {
      const w = (layer.w == null ? 0.5 : layer.w) * 240, h = (layer.h == null ? 0.2 : layer.h) * 240;
      ctx.fillStyle = rgba(layer.color || 'accent', a); rr(x - w / 2, y - h / 2, w, h, h / 2); ctx.fill();
      ctx.fillStyle = '#fff'; ctx.font = '600 ' + Math.round(h * 0.42) + 'px sans-serif'; ctx.textAlign = 'center'; ctx.textBaseline = 'middle';
      ctx.fillText(text(layer.label || ''), x, y);
    }
  }
}
function act(action) {
  if (!action) return;
  if (action === 'counter+') { counter++; L.storage.set('counter', counter); L.haptic('click'); }
  else if (action === 'counter0') { counter = 0; L.storage.set('counter', 0); L.haptic('heavy'); }
  else if (action === 'haptic') L.haptic('click');
  else if (action === 'torch') { L.torch(!(window.__torch)); window.__torch = !window.__torch; }
  else if (action.indexOf('launchApp:') === 0) L.launchApp(action.slice(10));
  else if (action.indexOf('event:') === 0) L.events.emit(action.slice(6), {});
}
canvas.addEventListener('launchertap', e => {
  const p = e.detail || {};
  for (const layer of (SPEC.layers || []).slice().reverse()) {
    if (layer.type !== 'button' && !layer.action) continue;
    const w = (layer.w == null ? 0.5 : layer.w) * 240, h = (layer.h == null ? 0.2 : layer.h) * 240;
    const x = (layer.x == null ? 0.5 : layer.x) * 240, y = (layer.y == null ? 0.5 : layer.y) * 240;
    if (Math.abs(p.x - x) <= w / 2 && Math.abs(p.y - y) <= h / 2) { act(layer.action); break; }
  }
  draw();
});
canvas.addEventListener('launchertheme', draw);
canvas.addEventListener('launchervisibilitychange', e => { visible = e.detail.visible; draw(); });
setInterval(draw, Math.min(60000, Math.max(250, Number(SPEC.tick) || 1000)));
draw();
"""
}
