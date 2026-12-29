package com.example.expressivelauncher.ai

import android.content.Context
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class SupportQuotaBucket(
    val used: Int = 0,
    val limit: Int = 0,
)

data class SupportProModel(
    val id: String,
    val name: String,
    val nameEn: String = name,
    val subtitleRu: String = "",
    val subtitleEn: String = "",
    val icon: String = "auto",
)

data class SupportOfferConfig(
    val priceRub: Int = 150,
    val starsRatePrice: Int = 150,
    val minStars: Int = 150,
    val packCredits: Int = 2_000,
    val whisperMinutes: Int = 60,
    val freeDailyText: Int = 15,
    val freeDailyAssistant: Int = 5,
    val freeDailyLauncher: Int = 10,
    val freeDailyWhisperMin: Int = 3,
    val maxFreeChars: Int = 1_500,
    val maxProChars: Int = 8_000,
)

data class LauncherSupportStatus(
    val loaded: Boolean = false,
    val isSupporter: Boolean = false,
    val tgLinked: Boolean = false,
    val displayName: String = "",
    val username: String = "",
    val botUsername: String = "ExpressiveSupportBot",
    val backupUpdatedAt: String = "",
    val keyCode: String = "",
    val packCredits: Int = 0,
    val whisperSeconds: Int = 0,
    val kbText: SupportQuotaBucket = SupportQuotaBucket(0, 15),
    val kbAssistant: SupportQuotaBucket = SupportQuotaBucket(0, 5),
    val launcherAi: SupportQuotaBucket = SupportQuotaBucket(0, 10),
    val whisperSec: SupportQuotaBucket = SupportQuotaBucket(0, 180),
    val proModels: List<SupportProModel> = emptyList(),
    val offer: SupportOfferConfig = SupportOfferConfig(),
)

data class LauncherTgAuthSession(
    val token: String,
    val botUsername: String,
    val deepLink: String,
    val expiresInSec: Int,
)

/**
 * Общий облачный клиент поддержки Expressive (единый аккаунт Telegram, несгораемый Pro-баланс
 * и облачный бэкап настроек/раскладки для Expressive Launcher и Expressive Keyboard).
 */
object ExpressiveSupportClient {
    const val DEFAULT_CLOUD_URL = "https://ai.expressivelauncher.dpdns.org"
    private const val APP_ID = "launcher"
    private const val APP_CLIENT_HEADER = "expressive-launcher"
    private const val CACHE_PREFS = "expressive_support_cache"

    private val _status = MutableStateFlow(LauncherSupportStatus())
    val status: StateFlow<LauncherSupportStatus> = _status.asStateFlow()

    fun resolveBaseUrl(customWorkerUrl: String): String {
        val custom = customWorkerUrl.trim()
        val effective = when {
            custom.contains("expressive-ai-worker", ignoreCase = true) && custom.endsWith(".workers.dev", ignoreCase = true) -> ""
            custom.isNotBlank() -> custom
            CloudAiClient.DEFAULT_WORKER_URL.isNotBlank() -> CloudAiClient.DEFAULT_WORKER_URL
            else -> DEFAULT_CLOUD_URL
        }.trimEnd('/')
        return if (effective.startsWith("http://") || effective.startsWith("https://")) effective else "https://$effective"
    }

    fun hydrateFromCache(context: Context) {
        val p = context.applicationContext.getSharedPreferences(CACHE_PREFS, Context.MODE_PRIVATE)
        val isSup = p.getBoolean("is_sup", false)
        val tg = p.getBoolean("tg_linked", false)
        val credits = p.getInt("pack_credits", 0)
        val whisper = p.getInt("whisper_sec", 0)
        val uname = p.getString("username", "").orEmpty()
        val dname = p.getString("display_name", "").orEmpty()
        val botUname = p.getString("bot_username", "").orEmpty().ifBlank { _status.value.botUsername }
        val backupAt = p.getString("backup_at", "").orEmpty()
        val keyCode = p.getString("supporter_key", "").orEmpty()
        val cachedModels = runCatching {
            val raw = p.getString("pro_models_json", "").orEmpty()
            if (raw.isNotBlank()) parseProModels(JSONArray(raw)) else emptyList()
        }.getOrDefault(emptyList())
        val cachedOffer = runCatching {
            val raw = p.getString("support_offer_json", "").orEmpty()
            if (raw.isNotBlank()) parseOffer(JSONObject(raw)) else null
        }.getOrNull()
        val cur = _status.value
        val nextModels = if (cur.proModels.isEmpty() && cachedModels.isNotEmpty()) cachedModels else cur.proModels
        val nextOffer = cachedOffer ?: cur.offer
        if (isSup || tg || credits > 0) {
            _status.value = cur.copy(
                loaded = true,
                isSupporter = isSup,
                tgLinked = tg,
                packCredits = credits,
                whisperSeconds = whisper,
                username = uname,
                displayName = dname,
                botUsername = botUname,
                backupUpdatedAt = backupAt,
                keyCode = keyCode,
                proModels = nextModels,
                offer = nextOffer,
            )
        } else if (nextModels != cur.proModels || nextOffer != cur.offer || botUname != cur.botUsername) {
            _status.value = cur.copy(
                botUsername = botUname,
                proModels = nextModels,
                offer = nextOffer,
            )
        }
    }

    private fun saveCache(context: Context, st: LauncherSupportStatus) {
        val modelsJson = JSONArray().apply {
            st.proModels.forEach { m ->
                put(
                    JSONObject()
                        .put("id", m.id)
                        .put("name", m.name)
                        .put("nameEn", m.nameEn)
                        .put("subtitleRu", m.subtitleRu)
                        .put("subtitleEn", m.subtitleEn)
                        .put("icon", m.icon),
                )
            }
        }.toString()
        val offerJson = JSONObject()
            .put("priceRub", st.offer.priceRub)
            .put("starsRatePrice", st.offer.starsRatePrice)
            .put("minStars", st.offer.minStars)
            .put("packCredits", st.offer.packCredits)
            .put("whisperMinutes", st.offer.whisperMinutes)
            .put("freeDailyText", st.offer.freeDailyText)
            .put("freeDailyAssistant", st.offer.freeDailyAssistant)
            .put("freeDailyLauncher", st.offer.freeDailyLauncher)
            .put("freeDailyWhisperMin", st.offer.freeDailyWhisperMin)
            .put("maxFreeChars", st.offer.maxFreeChars)
            .put("maxProChars", st.offer.maxProChars)
            .toString()
        context.applicationContext.getSharedPreferences(CACHE_PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean("is_sup", st.isSupporter)
            .putBoolean("tg_linked", st.tgLinked)
            .putInt("pack_credits", st.packCredits)
            .putInt("whisper_sec", st.whisperSeconds)
            .putString("username", st.username)
            .putString("display_name", st.displayName)
            .putString("bot_username", st.botUsername)
            .putString("backup_at", st.backupUpdatedAt)
            .putString("supporter_key", st.keyCode)
            .putString("pro_models_json", modelsJson)
            .putString("support_offer_json", offerJson)
            .apply()
    }

    fun supporterKey(context: Context): String =
        context.applicationContext.getSharedPreferences(CACHE_PREFS, Context.MODE_PRIVATE)
            .getString("supporter_key", "").orEmpty()

    private fun normalizeKey(raw: String): String? {
        val clean = raw.uppercase().filter { it in 'A'..'Z' || it in '0'..'9' }
        val body = if (clean.startsWith("EXPR")) clean.drop(4) else clean
        if (body.length != 8) return null
        return "EXPR-${body.substring(0, 4)}-${body.substring(4, 8)}"
    }

    suspend fun activateSupporter(
        context: Context,
        rawKey: String,
        customWorkerUrl: String = "",
    ): Result<LauncherSupportStatus> = withContext(Dispatchers.IO) {
        runCatching {
            val norm = normalizeKey(rawKey)
                ?: throw IllegalArgumentException("Неверный формат ключа. Нужен вид EXPR-XXXX-XXXX")
            val base = resolveBaseUrl(customWorkerUrl)
            val devId = CloudAiClient.getDeviceId(context)
            val label = "${Build.MANUFACTURER} ${Build.MODEL}".trim()
            val body = JSONObject()
                .put("keyCode", norm)
                .put("deviceId", devId)
                .put("app", APP_ID)
                .put("deviceLabel", label)
            val root = postJson("$base/v1/supporter/activate", body, devId)
            val parsed = parseStatus(root.optJSONObject("status") ?: JSONObject()).let {
                if (it.keyCode.isBlank()) it.copy(keyCode = norm) else it
            }
            saveCache(context, parsed)
            _status.value = parsed
            parsed
        }
    }

    suspend fun refreshStatus(context: Context, customWorkerUrl: String = ""): Result<LauncherSupportStatus> =
        withContext(Dispatchers.IO) {
            runCatching {
                hydrateFromCache(context)
                val base = resolveBaseUrl(customWorkerUrl)
                val devId = CloudAiClient.getDeviceId(context)
                val supKey = supporterKey(context)
                val q = "deviceId=${URLEncoder.encode(devId, "UTF-8")}&app=$APP_ID" +
                    if (supKey.isNotBlank()) "&key=${URLEncoder.encode(supKey, "UTF-8")}" else ""
                val root = getJson("$base/v1/supporter/status?$q", devId)
                val parsed = parseStatus(root.optJSONObject("status") ?: JSONObject()).let {
                    if (it.keyCode.isBlank() && supKey.isNotBlank()) it.copy(keyCode = supKey) else it
                }
                saveCache(context, parsed)
                _status.value = parsed
                parsed
            }
        }

    suspend fun startTelegramAuth(context: Context, customWorkerUrl: String = ""): Result<LauncherTgAuthSession> =
        withContext(Dispatchers.IO) {
            runCatching {
                val base = resolveBaseUrl(customWorkerUrl)
                val devId = CloudAiClient.getDeviceId(context)
                val label = "${Build.MANUFACTURER} ${Build.MODEL}".trim()
                val body = JSONObject()
                    .put("deviceId", devId)
                    .put("app", APP_ID)
                    .put("deviceLabel", label)
                val root = postJson("$base/v1/auth/start", body, devId)
                LauncherTgAuthSession(
                    token = root.optString("token", ""),
                    botUsername = root.optString("botUsername", "ExpressiveSupportBot"),
                    deepLink = root.optString("deepLink", ""),
                    expiresInSec = root.optInt("expiresInSec", 600),
                )
            }
        }

    suspend fun pollTelegramAuth(
        context: Context,
        token: String,
        customWorkerUrl: String = "",
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val base = resolveBaseUrl(customWorkerUrl)
            val devId = CloudAiClient.getDeviceId(context)
            val q = "token=${URLEncoder.encode(token, "UTF-8")}&deviceId=${URLEncoder.encode(devId, "UTF-8")}&app=$APP_ID"
            val root = getJson("$base/v1/auth/poll?$q", devId)
            val authStatus = root.optString("authStatus", "pending")
            if (authStatus == "approved") {
                root.optJSONObject("status")?.let { stObj ->
                    val parsed = parseStatus(stObj)
                    saveCache(context, parsed)
                    _status.value = parsed
                }
            }
            authStatus
        }
    }

    suspend fun uploadBackup(
        context: Context,
        payloadJson: String,
        customWorkerUrl: String = "",
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val base = resolveBaseUrl(customWorkerUrl)
            val devId = CloudAiClient.getDeviceId(context)
            val body = JSONObject()
                .put("deviceId", devId)
                .put("app", APP_ID)
                .put("payload", payloadJson)
            val root = postJson("$base/v1/supporter/backup", body, devId)
            val updatedAt = root.optString("updatedAt", "")
            if (updatedAt.isNotBlank()) {
                val next = _status.value.copy(backupUpdatedAt = updatedAt)
                saveCache(context, next)
                _status.value = next
            }
            updatedAt
        }
    }

    suspend fun downloadBackup(
        context: Context,
        customWorkerUrl: String = "",
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val base = resolveBaseUrl(customWorkerUrl)
            val devId = CloudAiClient.getDeviceId(context)
            val q = "deviceId=${URLEncoder.encode(devId, "UTF-8")}&app=$APP_ID"
            val root = getJson("$base/v1/supporter/backup?$q", devId)
            val payload = root.optString("payload", "")
            if (payload.isBlank()) throw IllegalStateException("В облаке пока нет сохранённой копии")
            payload
        }
    }

    private fun parseProModels(modelsArr: JSONArray?): List<SupportProModel> = buildList {
        if (modelsArr == null) return@buildList
        for (i in 0 until modelsArr.length()) {
            val m = modelsArr.optJSONObject(i) ?: continue
            val id = m.optString("id", "").trim()
            val name = m.optString("name", "").trim()
            if (id.isNotEmpty() && name.isNotEmpty()) {
                add(
                    SupportProModel(
                        id = id,
                        name = name,
                        nameEn = m.optString("nameEn", name).ifBlank { name },
                        subtitleRu = m.optString("subtitleRu", ""),
                        subtitleEn = m.optString("subtitleEn", ""),
                        icon = m.optString("icon", "auto"),
                    ),
                )
            }
        }
    }

    private fun parseOffer(o: JSONObject?): SupportOfferConfig {
        val d = SupportOfferConfig()
        if (o == null) return d
        return SupportOfferConfig(
            priceRub = o.optInt("priceRub", d.priceRub).coerceAtLeast(1),
            starsRatePrice = o.optInt("starsRatePrice", d.starsRatePrice).coerceAtLeast(1),
            minStars = o.optInt("minStars", d.minStars).coerceAtLeast(1),
            packCredits = o.optInt("packCredits", d.packCredits).coerceAtLeast(1),
            whisperMinutes = o.optInt("whisperMinutes", d.whisperMinutes).coerceAtLeast(1),
            freeDailyText = o.optInt("freeDailyText", d.freeDailyText).coerceAtLeast(1),
            freeDailyAssistant = o.optInt("freeDailyAssistant", d.freeDailyAssistant).coerceAtLeast(1),
            freeDailyLauncher = o.optInt("freeDailyLauncher", d.freeDailyLauncher).coerceAtLeast(1),
            freeDailyWhisperMin = o.optInt("freeDailyWhisperMin", d.freeDailyWhisperMin).coerceAtLeast(1),
            maxFreeChars = o.optInt("maxFreeChars", d.maxFreeChars).coerceAtLeast(200),
            maxProChars = o.optInt("maxProChars", d.maxProChars).coerceAtLeast(500),
        )
    }

    private fun parseStatus(s: JSONObject): LauncherSupportStatus {
        val offer = parseOffer(s.optJSONObject("supportOffer"))
        val daily = s.optJSONObject("daily")
        fun bucket(key: String, defLimit: Int): SupportQuotaBucket {
            val o = daily?.optJSONObject(key)
            return SupportQuotaBucket(
                used = o?.optInt("used", 0) ?: 0,
                limit = o?.optInt("limit", defLimit) ?: defLimit,
            )
        }
        val proModels = parseProModels(s.optJSONArray("proModels"))
        return LauncherSupportStatus(
            loaded = true,
            isSupporter = s.optBoolean("isSupporter", false),
            tgLinked = s.optBoolean("tgLinked", false),
            displayName = s.optString("displayName", ""),
            username = s.optString("username", ""),
            botUsername = s.optString("botUsername", "ExpressiveSupportBot").ifBlank { "ExpressiveSupportBot" },
            backupUpdatedAt = s.optString("backupUpdatedAt", ""),
            keyCode = s.optString("keyCode", ""),
            packCredits = s.optInt("packCredits", 0),
            whisperSeconds = s.optInt("whisperSeconds", 0),
            kbText = bucket("kbText", offer.freeDailyText),
            kbAssistant = bucket("kbAssistant", offer.freeDailyAssistant),
            launcherAi = bucket("launcherAi", offer.freeDailyLauncher),
            whisperSec = bucket("whisperSec", offer.freeDailyWhisperMin * 60),
            proModels = proModels,
            offer = offer,
        )
    }

    private val cloudSecretKeyBytes: ByteArray by lazy {
        val blob = com.example.expressivelauncher.BuildConfig.CLOUD_AUTH_BLOB.trim()
        if (blob.length < 2 || blob.length % 2 != 0) return@lazy ByteArray(0)
        val mask = java.security.MessageDigest.getInstance("SHA-256")
            .digest("expressive.cloud.mask.v1:com.example.expressivelauncher".toByteArray(Charsets.UTF_8))
        val out = ByteArray(blob.length / 2)
        for (i in out.indices) {
            val v = blob.substring(i * 2, i * 2 + 2).toIntOrNull(16) ?: return@lazy ByteArray(0)
            out[i] = (v xor (mask[i % mask.size].toInt() and 0xFF)).toByte()
        }
        out
    }

    /** Подписывает каждый запрос к Expressive Cloud с помощью HMAC-SHA256 + timestamp + nonce. */
    internal fun applyCloudAuthHeaders(
        conn: HttpURLConnection,
        method: String,
        fullUrl: String,
        deviceId: String,
    ) {
        val ts = (System.currentTimeMillis() / 1000L).toString()
        val nonce = java.util.UUID.randomUUID().toString().replace("-", "").take(16)
        val path = runCatching { URL(fullUrl).path }.getOrDefault("/").trimEnd('/').ifEmpty { "/" }
        val cleanDev = deviceId.trim()
        conn.setRequestProperty("X-App-Client", APP_CLIENT_HEADER)
        conn.setRequestProperty("X-App-Ts", ts)
        conn.setRequestProperty("X-App-Nonce", nonce)
        val secret = cloudSecretKeyBytes
        if (secret.isNotEmpty()) {
            val canonical = "v1\n$APP_CLIENT_HEADER\n$ts\n$nonce\n${method.uppercase()}\n$path\n$cleanDev"
            val mac = javax.crypto.Mac.getInstance("HmacSHA256")
            mac.init(javax.crypto.spec.SecretKeySpec(secret, "HmacSHA256"))
            val sig = mac.doFinal(canonical.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it.toInt() and 0xFF) }
            conn.setRequestProperty("X-App-Sig", sig)
        }
    }

    private fun getJson(url: String, deviceId: String, timeoutMs: Int = 12_000): JSONObject {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8_000
            readTimeout = timeoutMs
            setRequestProperty("X-Device-Id", deviceId)
            applyCloudAuthHeaders(this, "GET", url, deviceId)
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "ExpressiveLauncher/${com.example.expressivelauncher.BuildConfig.VERSION_NAME} (Android)")
        }
        try {
            val code = conn.responseCode
            val raw = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            val root = runCatching { JSONObject(raw) }.getOrNull()
            if (code !in 200..299 || root?.optBoolean("ok", false) != true) {
                val err = root?.optString("error").orEmpty().ifBlank { "HTTP $code" }
                throw IllegalStateException(err)
            }
            return root
        } finally {
            conn.disconnect()
        }
    }

    private fun postJson(url: String, body: JSONObject, deviceId: String, timeoutMs: Int = 15_000): JSONObject {
        val bytes = body.toString().toByteArray(Charsets.UTF_8)
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 8_000
            readTimeout = timeoutMs
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "ExpressiveLauncher/${com.example.expressivelauncher.BuildConfig.VERSION_NAME} (Android)")
            setRequestProperty("X-Device-Id", deviceId)
            applyCloudAuthHeaders(this, "POST", url, deviceId)
            setFixedLengthStreamingMode(bytes.size)
        }
        try {
            conn.outputStream.use { it.write(bytes) }
            val code = conn.responseCode
            val raw = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            val root = runCatching { JSONObject(raw) }.getOrNull()
            if (code !in 200..299 || root?.optBoolean("ok", false) != true) {
                val err = root?.optString("error").orEmpty().ifBlank { "HTTP $code" }
                throw IllegalStateException(err)
            }
            return root
        } finally {
            conn.disconnect()
        }
    }
}
