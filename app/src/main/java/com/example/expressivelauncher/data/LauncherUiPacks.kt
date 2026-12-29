package com.example.expressivelauncher.data

import android.content.Context
import android.content.res.Configuration
import android.icu.text.PluralRules
import android.util.AtomicFile
import android.util.JsonReader
import android.util.JsonToken
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.StringReader
import java.net.URL
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.security.MessageDigest
import java.util.Locale
import javax.net.ssl.HttpsURLConnection

/**
 * Data-only optional interface translations. Draft for isolated Android QA, not deployed.
 * Catalog generated against native EN/RU resource XML; no remote code or dynamic host.
 */
internal object LauncherUiPacks {
    private const val BASE = "https://locales.expressivelauncher.dpdns.org/launcher-ui-locales/v1"
    private const val INDEX_LIMIT = 64 * 1024
    private const val PACK_LIMIT = 2 * 1024 * 1024
    private const val CONTRACT_LIMIT = 256 * 1024
    private val tagPattern = Regex("[a-z]{2,3}(?:-[A-Z][a-z]{3})?(?:-[A-Z]{2}|-[0-9]{3})?")
    private val shaPattern = Regex("[a-f0-9]{64}")
    private val quantities = setOf("zero", "one", "two", "few", "many", "other")
    private val reserved = setOf("en", "ru", "und")
    private val formatter = Regex("""%(?:(\d+)\$)?([-#+0,(<]*)(?:\d+)?(?:\.\d+)?([tT])?([a-zA-Z%])""")
    private data class Contract(val fingerprint: String, val entries: Map<String, Any>)
    private data class Active(val tag: String, val entries: Map<String, Any>)
    private data class State(val directory: File, val contract: Contract)
    @Volatile private var state: State? = null
    @Volatile private var active: Active? = null
    @Volatile private var index: Map<String, String> = emptyMap()
    @Volatile private var installed: Set<String> = emptySet()
    private val lock = Any()

    fun canonical(tag: String): String? =
        tag.takeIf { tagPattern.matches(it) && it !in reserved && Locale.forLanguageTag(it).toLanguageTag() == it }

    val activeTag: String? get() = active?.tag
    fun availableTags(): Set<String> = index.keys + installed
    fun isCached(tag: String): Boolean = canonical(tag) != null && tag in installed

    private fun sha(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256")
        .digest(bytes).joinToString("") { "%02x".format(Locale.ROOT, it.toInt() and 255) }

    private fun utf8(bytes: ByteArray): String = Charsets.UTF_8.newDecoder()
        .onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
        .decode(ByteBuffer.wrap(bytes)).toString()

    // Strict object parser: duplicate names, numbers as strings and unsupported nested values fail.
    private fun readObject(reader: JsonReader, depth: Int = 0): Map<String, Any> {
        require(depth <= 2)
        reader.beginObject()
        val out = LinkedHashMap<String, Any>()
        while (reader.hasNext()) {
            require(out.size < 2000)
            val key = reader.nextName()
            require(key.length <= 160 && key !in out)
            val value: Any = when (reader.peek()) {
                JsonToken.STRING -> reader.nextString()
                JsonToken.NUMBER -> {
                    require(depth == 0 && key == "schema_version")
                    reader.nextInt()
                }
                JsonToken.BEGIN_OBJECT -> readObject(reader, depth + 1)
                else -> error("Invalid JSON value")
            }
            out[key] = value
        }
        reader.endObject()
        return out
    }

    private fun objectFrom(bytes: ByteArray): Map<String, Any> = JsonReader(StringReader(utf8(bytes))).use { r ->
        r.isLenient = false
        readObject(r).also { require(r.peek() == JsonToken.END_DOCUMENT) }
    }

    internal fun signature(text: String): String {
        var next = 1
        var prev: Int? = null
        val args = mutableListOf<Pair<Int, String>>()
        for (m in formatter.findAll(text)) {
            val (number, flags, date, conversion) = m.destructured
            if (date.isEmpty() && conversion in setOf("%", "n")) continue
            val i = when {
                '<' in flags -> requireNotNull(prev)
                number.isNotEmpty() -> number.toInt()
                else -> next++
            }
            prev = i
            args += i to (date + conversion)
        }
        val ordered = args.sortedWith(compareBy<Pair<Int,String>> { it.first }.thenBy { it.second })
        if (ordered.isNotEmpty()) {
            val covered = formatter.findAll(text).flatMap { it.range.asSequence() }.toSet()
            require(text.indices.all { text[it] != '%' || it in covered })
        }
        val percent = if (ordered.isEmpty()) 0 else Regex("%%").findAll(text).count()
        val newline = if (ordered.isEmpty()) 0 else Regex("%n").findAll(text).count()
        return ordered.joinToString(",") { "${it.first}:${it.second}" } + "|${percent}|${newline}"
    }

    internal fun safeString(value: Any?): String {
        val text = value as? String ?: error("Expected string")
        require(text.isNotBlank() && text.length <= 8000)
        // Iterate Unicode code points so valid supplementary glyphs (emoji) survive.
        val points = text.codePoints().iterator()
        while (points.hasNext()) {
            val cp = points.nextInt()
            val type = Character.getType(cp)
            require(cp == 10 || cp == 9 || cp == 0x200C || type !in setOf(
                Character.CONTROL.toInt(), Character.FORMAT.toInt(), Character.SURROGATE.toInt()
            ))
        }
        return text
    }

    @Suppress("UNCHECKED_CAST")
    private fun decodeContract(bytes: ByteArray): Contract {
        val root = objectFrom(bytes)
        require(root.keys == setOf("schema_version", "catalog_sha256", "entries") && root["schema_version"] == 1)
        val fingerprint = root["catalog_sha256"] as? String ?: error("Bad fingerprint")
        require(shaPattern.matches(fingerprint))
        val entries = root["entries"] as? Map<String, Any> ?: error("Bad entries")
        require(entries.isNotEmpty() && entries.size <= 2000)
        entries.forEach { (k, v) ->
            require(Regex("(string|plurals)/[a-z][a-z0-9_]*").matches(k))
            if (k.startsWith("string/")) require(v is String)
            else require(v is Map<*, *> && v.containsKey("other") && v.keys.all { it in quantities } && v.values.all { it is String })
        }
        return Contract(fingerprint, entries)
    }

    private fun decodeIndex(bytes: ByteArray, contract: Contract): Map<String, String> {
        val root = objectFrom(bytes)
        require(root.keys == setOf("schema_version", "catalog_sha256", "packs") && root["schema_version"] == 1)
        require(root["catalog_sha256"] == contract.fingerprint)
        val values = root["packs"] as? Map<*, *> ?: error("Invalid packs")
        require(values.size in 1..160)
        return values.entries.associate { (k, v) ->
            val tag = k as? String ?: error("Invalid tag")
            val digest = v as? String ?: error("Invalid digest")
            require(canonical(tag) == tag && shaPattern.matches(digest))
            tag to digest
        }
    }

    private fun decodePack(expected: String, bytes: ByteArray, contract: Contract): Map<String, Any> {
        require(shaPattern.matches(expected) && sha(bytes) == expected)
        val values = objectFrom(bytes)
        require(values.keys == contract.entries.keys)
        for ((key, rule) in contract.entries) {
            val v = values[key]
            if (rule is String) require(signature(safeString(v)) == rule)
            else {
                val r = rule as? Map<*, *> ?: error("Invalid schema")
                val map = v as? Map<*, *> ?: error("Invalid plurals")
                require(map.containsKey("other") && map.keys.all { it in quantities })
                map.forEach { (q, text) -> require(signature(safeString(text)) == (r[q] ?: r["other"])) }
            }
        }
        return values
    }

    fun initialize(context: Context): Boolean = synchronized(lock) {
        if (state != null) return true
        runCatching {
            val contract = context.assets.open("launcher_ui_catalog_contract.json").use { bounded(it, CONTRACT_LIMIT) }.let(::decodeContract)
            val directory = File(context.noBackupFilesDir, "launcher-ui-locales/v1/${contract.fingerprint}")
            state = State(directory, contract)
            installed = directory.list().orEmpty().mapNotNull { name ->
                val base = name.removeSuffix(".bak")
                if (!base.endsWith(".pack")) null else canonical(base.removeSuffix(".pack"))
            }.toSet()
            index = runCatching { decodeIndex(readAtomic(File(directory, "index.json"), INDEX_LIMIT), contract) }.getOrDefault(emptyMap())
        }.isSuccess
    }

    private fun readAtomic(file: File, limit: Int): ByteArray = AtomicFile(file).openRead().use { bounded(it, limit) }
    private fun writeAtomic(file: File, bytes: ByteArray) {
        require(file.parentFile!!.isDirectory || file.parentFile!!.mkdirs())
        val atom = AtomicFile(file)
        val stream = atom.startWrite()
        try {
            stream.write(bytes)
            atom.finishWrite(stream)
        } catch (e: Throwable) {
            atom.failWrite(stream)
            throw e
        }
    }

    private fun bounded(stream: InputStream, limit: Int, deadline: Long? = null): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            require(deadline == null || System.nanoTime() < deadline)
            val n = stream.read(buffer)
            if (n < 0) break
            require(out.size() + n <= limit)
            out.write(buffer,0,n)
        }
        return out.toByteArray()
    }

    private fun fetch(s: State, name: String, limit: Int): ByteArray {
        require(name == "index.json" || name.endsWith(".json") && canonical(name.removeSuffix(".json")) != null)
        val deadline = System.nanoTime() + 30_000_000_000L
        val conn = URL("$BASE/${s.contract.fingerprint}/$name").openConnection() as HttpsURLConnection
        try {
            conn.instanceFollowRedirects = false
            conn.connectTimeout = 8_000
            conn.readTimeout = 10_000
            conn.useCaches = false
            conn.setRequestProperty("Accept", "application/json")
            conn.setRequestProperty("Accept-Encoding", "identity")
            require(conn.responseCode == 200)
            require(conn.contentLengthLong in -1L..limit.toLong())
            return conn.inputStream.use { bounded(it, limit, deadline) }
        } finally { conn.disconnect() }
    }

    // Only from explicit picker.
    fun refresh(): Boolean {
        val s = state ?: return false
        return runCatching {
            val bytes = fetch(s,"index.json",INDEX_LIMIT)
            val newIndex = decodeIndex(bytes,s.contract)
            synchronized(lock) {
                writeAtomic(File(s.directory,"index.json"),bytes)
                index = newIndex
            }
        }.isSuccess
    }
    private fun load(tag: String): Map<String, Any>? = synchronized(lock) {
        val s = state ?: return@synchronized null
        if (canonical(tag) != tag || tag !in installed) return@synchronized null
        val result = runCatching {
            val record = readAtomic(File(s.directory,"$tag.pack"), PACK_LIMIT + 65)
            require(record.size > 65 && record[64] == '\n'.code.toByte())
            decodePack(record.copyOfRange(0,64).toString(Charsets.US_ASCII),
                record.copyOfRange(65,record.size),s.contract)
        }.getOrNull()
        if (result == null) installed = installed - tag
        result
    }
    fun install(tag: String): Boolean {
        val s = state ?: return false
        if (canonical(tag) != tag) return false
        if (load(tag) != null) return true
        val digest = index[tag] ?: return false
        return runCatching {
            val bytes = fetch(s,"$tag.json",PACK_LIMIT)
            decodePack(digest,bytes,s.contract)
            synchronized(lock) {
                require(index[tag] == digest)
                writeAtomic(File(s.directory,"$tag.pack"),(digest+"\n").toByteArray(Charsets.US_ASCII)+bytes)
                installed = installed + tag
            }
        }.isSuccess
    }
    /** Refresh active verified data only from the caller owning confirmed selection. No network. */
    fun activate(context: Context, tag: String?): Boolean {
        initialize(context)
        val verified = tag?.let { t -> load(t)?.let { Active(t,it) } }
        active = verified
        return tag == null || verified != null
    }

    private fun key(context: Context, id: Int): String? = runCatching {
        val pkg = context.resources.getResourcePackageName(id)
        require(pkg == context.packageName || pkg == "com.example.expressivelauncher")
        "${context.resources.getResourceTypeName(id)}/${context.resources.getResourceEntryName(id)}"
    }.getOrNull()

    fun lookup(context: Context, id: Int, quantity: Int?, args: Array<out Any>): String? {
        val a = active ?: return null
        val value = a.entries[key(context,id)] ?: return null
        val locale = Locale.forLanguageTag(a.tag)
        val text = if (quantity == null) value as? String else {
            val values = value as? Map<*, *> ?: return null
            val category = PluralRules.forLocale(locale).select(quantity.toDouble())
            (values[category] ?: values["other"]) as? String
        } ?: return null
        return runCatching { if (args.isEmpty()) text else String.format(locale,text,*args) }.getOrNull()
    }

    fun configuredContext(base: Context): Context {
        val prefs = base.getSharedPreferences("settings",Context.MODE_PRIVATE)
        val nativeName = runCatching { prefs.getString("language",null) }.getOrNull()
        val remote = runCatching { prefs.getString("remoteUiLanguageTag",null) }.getOrNull()?.let(::canonical)
        activate(base,remote)
        val tag = activeTag ?: AppLanguage.entries.firstOrNull { it.name == nativeName }?.tag
        return if (tag == null) base else base.createConfigurationContext(Configuration().apply {
            val locale = Locale.forLanguageTag(tag)
            setLocale(locale)
            // Existing persisted Home coordinates remain physical LTR. Settings opts into RTL.
            if (activeTag != null && android.text.TextUtils.getLayoutDirectionFromLocale(locale) == android.view.View.LAYOUT_DIRECTION_RTL) {
                setLayoutDirection(Locale.ENGLISH)
            }
        })
    }
}

@Composable
internal fun stringResource(@StringRes id: Int): String {
    LocalConfiguration.current
    return LauncherUiPacks.lookup(LocalContext.current,id,null,emptyArray())
        ?: androidx.compose.ui.res.stringResource(id)
}
@Composable
internal fun stringResource(@StringRes id: Int,vararg formatArgs: Any): String {
    LocalConfiguration.current
    return LauncherUiPacks.lookup(LocalContext.current,id,null,formatArgs)
        ?: androidx.compose.ui.res.stringResource(id,*formatArgs)
}
@Composable
internal fun pluralStringResource(@PluralsRes id: Int,count: Int,vararg formatArgs: Any): String {
    LocalConfiguration.current
    return LauncherUiPacks.lookup(LocalContext.current,id,count,formatArgs)
        ?: androidx.compose.ui.res.pluralStringResource(id,count,*formatArgs)
}
internal fun Context.uiString(@StringRes id: Int,vararg args: Any): String =
    LauncherUiPacks.lookup(this,id,null,args) ?: if (args.isEmpty()) getString(id) else getString(id,*args)
