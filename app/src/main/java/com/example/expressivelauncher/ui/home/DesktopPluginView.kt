package com.example.expressivelauncher.ui.home

import com.example.expressivelauncher.data.uiString

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.provider.DocumentsContract
import android.util.Base64
import android.view.GestureDetector
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.drawable.toBitmap
import com.example.expressivelauncher.R
import com.example.expressivelauncher.data.DesktopPlugin
import com.example.expressivelauncher.data.DesktopPlugins
import com.example.expressivelauncher.data.PluginAnchor
import com.example.expressivelauncher.data.PluginAssets
import com.example.expressivelauncher.data.PluginBus
import com.example.expressivelauncher.data.PluginDeps
import com.example.expressivelauncher.data.PluginHandle
import com.example.expressivelauncher.data.PluginLogs
import com.example.expressivelauncher.data.PluginMetrics
import com.example.expressivelauncher.data.PluginPerf
import com.example.expressivelauncher.data.permissionAllowed
import com.example.expressivelauncher.data.PluginPermission
import com.example.expressivelauncher.data.PluginRuntime
import com.example.expressivelauncher.data.PluginState
import com.example.expressivelauncher.data.PluginStates
import com.example.expressivelauncher.data.PluginStorage
import com.example.expressivelauncher.data.PluginUi
import com.example.expressivelauncher.data.SystemInfo
import com.example.expressivelauncher.data.TabletPrefs
import com.example.expressivelauncher.data.desktopPlugins
import com.example.expressivelauncher.ui.components.LauncherToast
import com.example.expressivelauncher.ui.motion.AdaptiveMotion
import com.example.expressivelauncher.ui.motion.MotionLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

// ===================================================================================================
//  Хост плагинов рабочего стола
// ===================================================================================================

@Composable
internal fun DesktopPluginView(visible: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val store = remember(context) { DesktopPlugins(context) }
    val plugins by desktopPlugins(store)
    val enabled = plugins.filter { it.enabled }
    LaunchedEffect(Unit) { PluginPerf.init(context) }
    // Горячая перезагрузка: пока у какого-то плагина она включена, раз в 1,5 с смотрим, изменился ли файл-источник
    val hot = plugins.any { it.enabled && it.hotReload && it.sourceUri.isNotBlank() }
    val powerSave = com.example.expressivelauncher.ui.LocalFx.current.pauseBackground
    LaunchedEffect(hot, visible, powerSave) {
        if (!visible || !hot) return@LaunchedEffect
        while (isActive) {
            withContext(Dispatchers.IO) { pollSources(context, store) }
            delay(if (powerSave) 5000 else 1500)
        }
    }
    // Плагины раскладываются по четырём углам; пустое место касания не перехватывает
    Box(modifier.fillMaxSize()) {
        for (anchor in PluginAnchor.entries) {
            val group = enabled.filter { it.anchor == anchor }
            if (group.isEmpty()) continue
            val atTop = anchor == PluginAnchor.TOP_END || anchor == PluginAnchor.TOP_START
            val atEnd = anchor == PluginAnchor.TOP_END || anchor == PluginAnchor.BOTTOM_END
            Column(
                Modifier
                    .align(
                        when (anchor) {
                            PluginAnchor.TOP_END -> Alignment.TopEnd
                            PluginAnchor.TOP_START -> Alignment.TopStart
                            PluginAnchor.BOTTOM_END -> Alignment.BottomEnd
                            PluginAnchor.BOTTOM_START -> Alignment.BottomStart
                        },
                    )
                    .then(if (atTop) Modifier else Modifier.navigationBarsPadding())
                    .padding(
                        top = if (atTop) 96.dp else 0.dp,
                        bottom = if (atTop) 0.dp else 150.dp,
                        start = if (atEnd) 0.dp else 12.dp,
                        end = if (atEnd) 12.dp else 0.dp,
                    ),
                horizontalAlignment = if (atEnd) Alignment.End else Alignment.Start,
            ) {
                for (plugin in group) {
                    val issues = remember(plugin, plugins) { PluginDeps.check(context, plugin, plugins) }
                    key(plugin.id, plugin.script, plugin.libs, plugin.systemAccess, PluginRuntime.reloadTicks[plugin.id] ?: 0) {
                        PluginSlot(plugin, visible, issues.isNotEmpty())
                    }
                }
            }
        }
        PluginUiHost(store, visible)
    }
}

/** Смотрит файлы-источники плагинов с горячей перезагрузкой и ставит изменившиеся поверх старых. */
private fun pollSources(context: Context, store: DesktopPlugins) {
    for (plugin in store.current()) {
        if (!plugin.enabled || !plugin.hotReload || plugin.sourceUri.isBlank()) continue
        runCatching {
            val uri = Uri.parse(plugin.sourceUri)
            if (uri.scheme != "content") return@runCatching
            var name = plugin.name + ".js"
            var stamp = 0L
            context.contentResolver.query(
                uri,
                arrayOf(DocumentsContract.Document.COLUMN_LAST_MODIFIED, DocumentsContract.Document.COLUMN_SIZE, DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null, null, null,
            )?.use { c ->
                if (c.moveToFirst()) {
                    stamp = c.getLong(0) * 31 + c.getLong(1)
                    name = c.getString(2) ?: name
                }
            }
            if (stamp != 0L && stamp != plugin.sourceStamp) {
                val installed = context.contentResolver.openInputStream(uri)?.use { store.installPackage(name, it, targetId = plugin.id) }
                if (installed != null) {
                    store.linkSource(plugin.id, plugin.sourceUri, stamp)
                    PluginLogs.add(plugin.id, 0, "Горячая перезагрузка: файл изменён")
                }
            }
        }.onFailure { PluginLogs.add(plugin.id, 2, "Горячая перезагрузка: ${it.message}") }
    }
}

// ===================================================================================================
//  JS: прелюдия (частота кадров, метрики) и SDK `canvas.launcher`
// ===================================================================================================

/** Выполняется перед скриптом: ограничитель кадров, замер нагрузки, перехват ошибок. */
private const val PLUGIN_PRELUDE_JS = """
(function () {
  const raf = window.requestAnimationFrame.bind(window);
  const st = { fps: 60, lastRun: 0, frames: 0, busy: 0, maxFrame: 0, start: performance.now() };
  let nextId = 1, scheduled = false;
  const queue = new Map();
  function loop(ts) {
    scheduled = false;
    if (ts - st.lastRun < 1000 / st.fps - 1.5) { schedule(); return; }
    st.lastRun = ts;
    const cbs = Array.from(queue.values());
    queue.clear();
    const t0 = performance.now();
    for (const cb of cbs) { try { cb(ts); } catch (e) { console.error(e && e.stack ? e.stack : String(e)); } }
    const dt = performance.now() - t0;
    st.busy += dt; st.frames++; if (dt > st.maxFrame) st.maxFrame = dt;
    if (queue.size) schedule();
  }
  function schedule() { if (!scheduled) { scheduled = true; raf(loop); } }
  window.requestAnimationFrame = function (cb) { const id = nextId++; queue.set(id, cb); schedule(); return id; };
  window.cancelAnimationFrame = function (id) { queue.delete(id); };
  window.__lp = { setFps: function (n) { st.fps = Math.max(5, Math.min(120, +n || 60)); } };
  setInterval(function () {
    const now = performance.now(), el = Math.max(1, now - st.start);
    const heap = (performance.memory && performance.memory.usedJSHeapSize) ? Math.round(performance.memory.usedJSHeapSize / 1024) : 0;
    LauncherNative.perf(st.frames, Math.min(100, Math.round(st.busy / el * 100)), heap, Math.round(st.maxFrame));
    st.frames = 0; st.busy = 0; st.maxFrame = 0; st.start = now;
  }, 1000);
  window.addEventListener('error', function (e) { console.error(String(e.message) + ' (' + e.lineno + ')'); });
  window.addEventListener('unhandledrejection', function (e) { console.error('Unhandled: ' + (e.reason && e.reason.message ? e.reason.message : String(e.reason))); });
})();
"""

/**
 * `canvas.launcher` для скриптов плагина. Все вызовы идут через [PluginBridge], который сам проверяет права
 * и лимиты, поэтому обойти разрешение, обратившись к `LauncherNative` напрямую, нельзя.
 */
private const val PLUGIN_API_JS = """
(function () {
  const N = LauncherNative;
  const parse = function (v) { try { return JSON.parse(v); } catch (e) { return null; } };
  const listeners = {}, pending = {}, windowHandlers = [], lifeHandlers = [], permHandlers = [];
  let uid = 1;
  const L = {
    version: 3,
    has: function (p) { return N.has(String(p)); },
    request: function (p) { return N.request(String(p)); },
    storage: {
      get: function (k, d) { const v = N.storageGet(String(k)); return v == null ? (d === undefined ? null : d) : v; },
      set: function (k, v) { return N.storageSet(String(k), String(v)); },
      remove: function (k) { N.storageRemove(String(k)); },
      keys: function () { return parse(N.storageKeys()) || []; },
      getJSON: function (k, d) { const v = N.storageGet(String(k)); if (v == null) return d; const r = parse(v); return r === null ? d : r; },
      setJSON: function (k, v) { return N.storageSet(String(k), JSON.stringify(v)); }
    },
    haptic: function (kind) { N.haptic(String(kind || 'tick')); },
    toast: function (text) { N.toast(String(text)); },
    launchApp: function (pkg) { return N.launchApp(String(pkg)); },
    torch: function (on) { return N.torch(!!on); },
    system: function () { return parse(N.system()); },
    clipboard: { write: function (t) { return N.clipboardWrite(String(t)); } },
    audio: { volume: function () { return N.volume(); }, setVolume: function (v) { return N.setVolume(+v); } },
    apps: {
      list: function () { return parse(N.apps()) || []; },
      icon: function (pkg, size) { return N.appIcon(String(pkg), size | 0 || 96); }
    },
    env: function () { return parse(N.env()) || {}; },
    theme: function () { return parse(N.theme()) || {}; },
    events: {
      emit: function (topic, data) { return N.eventsEmit(String(topic), JSON.stringify(data === undefined ? null : data)); },
      on: function (topic, fn) {
        topic = String(topic);
        (listeners[topic] = listeners[topic] || []).push(fn);
        N.eventsSubscribe(topic);
        return function () { L.events.off(topic, fn); };
      },
      off: function (topic, fn) {
        const a = listeners[topic]; if (!a) return;
        const i = a.indexOf(fn); if (i >= 0) a.splice(i, 1);
        if (!a.length) { delete listeners[topic]; N.eventsUnsubscribe(topic); }
      }
    },
    ui: {
      window: function (o) { const id = 'w' + (uid++); N.uiWindow(id, JSON.stringify(o || {})); return id; },
      closeWindow: function (id) { N.uiCloseWindow(String(id)); },
      post: function (id, data) { N.uiPost(String(id), JSON.stringify(data === undefined ? null : data)); },
      onMessage: function (fn) { windowHandlers.push(fn); },
      menu: function (items, x, y) { return new Promise(function (res) { const id = 'm' + (uid++); pending[id] = res; N.uiMenu(id, JSON.stringify(items || []), x == null ? -1 : +x, y == null ? -1 : +y); }); },
      dialog: function (o) { return new Promise(function (res) { const id = 'd' + (uid++); pending[id] = res; N.uiDialog(id, JSON.stringify(o || {})); }); }
    },
    lifecycle: { on: function (fn) { lifeHandlers.push(fn); } },
    onPermission: function (fn) { permHandlers.push(fn); }
  };
  const safe = function (fn, a, b) { try { fn(a, b); } catch (err) { console.error(String(err && err.message ? err.message : err)); } };
  target.addEventListener('launcherevent', function (e) {
    const d = e.detail || {};
    Object.keys(listeners).forEach(function (t) {
      const match = t === d.topic || (t.charAt(t.length - 1) === '*' && d.topic.indexOf(t.slice(0, -1)) === 0);
      if (match) listeners[t].slice().forEach(function (fn) { safe(fn, d.data, d.topic); });
    });
  });
  target.addEventListener('launcherui', function (e) {
    const d = e.detail || {};
    if (d.kind === 'window') windowHandlers.slice().forEach(function (fn) { safe(fn, d.id, parse(d.value)); });
    else { const r = pending[d.id]; if (r) { delete pending[d.id]; r(parse(d.value)); } }
  });
  target.addEventListener('launcherlifecycle', function (e) { lifeHandlers.slice().forEach(function (fn) { safe(fn, e.detail && e.detail.state); }); });
  target.addEventListener('launcherpermission', function (e) { permHandlers.slice().forEach(function (fn) { safe(fn, e.detail); }); });
  target.launcher = Object.freeze(L);
})();
"""

// ===================================================================================================
//  Мост между скриптом и лаунчером
// ===================================================================================================

/**
 * Единственная точка, через которую скрипт плагина попадает в Android. Каждый вызов проходит три проверки:
 * лимит частоты (защита от зацикленного плагина), право (разрешено, запрещено или спросить пользователя) и
 * разумные размеры данных.
 */
private class PluginBridge(private val context: Context, private val pluginId: String, private val pluginName: String) {
    private val storage = PluginStorage(context)
    private val pm = context.packageManager
    lateinit var host: View
    @Volatile var active = false
    @Volatile var requested: Set<String> = emptySet()
    @Volatile var granted: Set<String> = emptySet()
    @Volatile var blocked: Set<String> = emptySet()
    @Volatile var dark: Boolean = true
    @Volatile var themeJson: String = "{}"
    /** Сколько раз плагин превысил лимит вызовов; наблюдатель приостанавливает слишком шумные плагины. */
    @Volatile var violations: Int = 0
    val topics: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private var lastHaptic = 0L
    private var windowStart = 0L
    private var windowCalls = 0
    @Volatile private var totalCalls = 0
    private val askedAt = ConcurrentHashMap<String, Long>()
    private var toastAt = 0L
    private var appsCache: String? = null
    private var appsAt = 0L

    private fun tick(): Boolean {
        if (!active) return false
        val now = SystemClock.uptimeMillis()
        if (now - windowStart > 1000) {
            windowStart = now
            windowCalls = 0
        }
        windowCalls++
        totalCalls++
        if (windowCalls > 400) {
            violations++
            return false
        }
        return true
    }

    /** Звонки с прошлого замера: попадает в метрики. */
    fun takeCalls(): Int = totalCalls.also { totalCalls = 0 }

    private fun allowed(permission: String): Boolean {
        if (!active || permission !in requested) return false
        if (permissionAllowed(permission, requested, granted, blocked)) return true
        if (permission in blocked || pluginId == "preview") return false
        val now = SystemClock.uptimeMillis()
        val last = askedAt[permission]
        if (last == null || now - last > 60_000) {
            askedAt[permission] = now
            PluginUi.ask(pluginId, pluginName, permission)
        }
        return false
    }

    @JavascriptInterface
    fun perf(frames: Int, cpu: Int, heapKb: Int, maxFrameMs: Int) {
        if (!tick()) return
        PluginMetrics.report(pluginId, PluginMetrics.Sample(frames.coerceIn(0, 240), cpu.coerceIn(0, 100), heapKb.coerceAtLeast(0), maxFrameMs.coerceAtLeast(0), takeCalls(), System.currentTimeMillis()))
    }

    @JavascriptInterface
    fun has(permission: String): Boolean = tick() && permissionAllowed(permission, requested, granted, blocked)

    /** Просит пользователя выдать право; ответ приходит событием `launcherpermission`. */
    @JavascriptInterface
    fun request(permission: String): Boolean {
        if (!tick() || permission !in PluginPermission.ALL) return false
        return allowed(permission)
    }

    @JavascriptInterface
    fun storageGet(key: String): String? = if (tick()) storage.get(pluginId, key.take(40)) else null

    @JavascriptInterface
    fun storageSet(key: String, value: String): Boolean = tick() && pluginId != "preview" && storage.set(pluginId, key, value)

    @JavascriptInterface
    fun storageRemove(key: String) {
        if (tick()) storage.remove(pluginId, key.take(40))
    }

    @JavascriptInterface
    fun storageKeys(): String = if (tick()) JSONArray(storage.keys(pluginId)).toString() else "[]"

    @JavascriptInterface
    fun haptic(kind: String) {
        if (!tick()) return
        val now = SystemClock.uptimeMillis()
        if (now - lastHaptic < 60) return
        lastHaptic = now
        val type = when (kind) {
            "click" -> HapticFeedbackConstants.VIRTUAL_KEY
            "heavy" -> HapticFeedbackConstants.LONG_PRESS
            "success" -> if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY
            else -> HapticFeedbackConstants.CLOCK_TICK
        }
        host.post { host.performHapticFeedback(type) }
    }

    @JavascriptInterface
    fun toast(text: String) {
        if (!tick()) return
        val now = SystemClock.uptimeMillis()
        if (now - toastAt < 1500) return
        toastAt = now
        host.post { LauncherToast.show(text.take(120)) }
    }

    @JavascriptInterface
    fun launchApp(packageName: String): Boolean {
        if (!tick() || !allowed(PluginPermission.LAUNCH)) return false
        val intent = pm.getLaunchIntentForPackage(packageName.take(200)) ?: return false
        host.post { if (active && PluginPermission.LAUNCH in granted) runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
        return true
    }

    @JavascriptInterface
    fun torch(on: Boolean): Boolean {
        if (!tick() || !allowed(PluginPermission.TORCH)) return false
        val manager = context.getSystemService(android.hardware.camera2.CameraManager::class.java) ?: return false
        return runCatching {
            val id = manager.cameraIdList.firstOrNull {
                manager.getCameraCharacteristics(it).get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return false
            manager.setTorchMode(id, on)
            true
        }.getOrDefault(false)
    }

    @JavascriptInterface
    fun system(): String? = if (tick() && allowed(PluginPermission.SYSTEM)) SystemInfo.toJson(context, dark) else null

    @JavascriptInterface
    fun clipboardWrite(text: String): Boolean {
        if (!tick() || !allowed(PluginPermission.CLIPBOARD)) return false
        host.post {
            if (!active || PluginPermission.CLIPBOARD !in granted) return@post
            runCatching {
                context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("plugin", text.take(10_000)))
            }
        }
        return true
    }

    @JavascriptInterface
    fun volume(): Double {
        if (!tick() || !allowed(PluginPermission.AUDIO)) return -1.0
        val audio = context.getSystemService(AudioManager::class.java) ?: return -1.0
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        return audio.getStreamVolume(AudioManager.STREAM_MUSIC).toDouble() / max
    }

    @JavascriptInterface
    fun setVolume(fraction: Double): Boolean {
        if (!tick() || !allowed(PluginPermission.AUDIO) || !fraction.isFinite()) return false
        val audio = context.getSystemService(AudioManager::class.java) ?: return false
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        return runCatching { audio.setStreamVolume(AudioManager.STREAM_MUSIC, Math.round(fraction.coerceIn(0.0, 1.0) * max).toInt(), 0); true }.getOrDefault(false)
    }

    @JavascriptInterface
    fun apps(): String {
        if (!tick() || !allowed(PluginPermission.APPS)) return "[]"
        val now = SystemClock.uptimeMillis()
        appsCache?.let { if (now - appsAt < 30_000) return it }
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val array = JSONArray()
        runCatching {
            for (info in pm.queryIntentActivities(intent, 0).take(500)) {
                array.put(JSONObject().put("pkg", info.activityInfo.packageName).put("label", info.loadLabel(pm).toString()))
            }
        }
        return array.toString().also {
            appsCache = it
            appsAt = now
        }
    }

    @JavascriptInterface
    fun appIcon(packageName: String, size: Int): String? {
        if (!tick() || !allowed(PluginPermission.APPS)) return null
        val px = size.coerceIn(24, 192)
        return runCatching {
            val bitmap = pm.getApplicationIcon(packageName.take(200)).toBitmap(px, px)
            try {
                val out = java.io.ByteArrayOutputStream()
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                "data:image/png;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
            } finally {
                bitmap.recycle()
            }
        }.getOrNull()
    }

    @JavascriptInterface
    fun env(): String {
        if (!tick()) return "{}"
        val cfg = context.resources.configuration
        val dm = context.resources.displayMetrics
        val power = context.getSystemService(PowerManager::class.java)
        return JSONObject()
            .put("sdkVersion", com.example.expressivelauncher.data.PluginSdk.VERSION)
            .put("android", Build.VERSION.SDK_INT)
            .put("tablet", TabletPrefs.active(cfg.smallestScreenWidthDp))
            .put("landscape", cfg.orientation == Configuration.ORIENTATION_LANDSCAPE)
            .put("widthDp", cfg.screenWidthDp).put("heightDp", cfg.screenHeightDp)
            .put("density", dm.density.toDouble())
            .put("refreshRate", AdaptiveMotion.refreshHz.toDouble())
            .put("powerSave", power?.isPowerSaveMode == true)
            .put("motion", AdaptiveMotion.level.name.lowercase())
            .put("locale", Locale.getDefault().toLanguageTag())
            .put("dark", dark)
            .toString()
    }

    @JavascriptInterface
    fun theme(): String = if (tick()) themeJson else "{}"

    @JavascriptInterface
    fun eventsEmit(topic: String, json: String): Boolean {
        if (!tick() || pluginId == "preview" || topic.startsWith("launcher.")) return false
        return PluginBus.emit(pluginId, topic, json)
    }

    @JavascriptInterface
    fun eventsSubscribe(topic: String) {
        if (tick() && topic.length in 1..49 && topics.size < 32) topics += topic
    }

    @JavascriptInterface
    fun eventsUnsubscribe(topic: String) {
        if (tick()) topics -= topic
    }

    fun wants(topic: String): Boolean = topics.any { it == topic || (it.endsWith("*") && topic.startsWith(it.dropLast(1))) }

    @JavascriptInterface
    fun uiWindow(id: String, optionsJson: String) {
        if (!tick()) return
        runCatching {
            val o = JSONObject(optionsJson)
            val html = o.optString("html").take(200 * 1024)
            if (html.isBlank()) return
            PluginUi.openWindow(
                PluginUi.Window(
                    id, pluginId, o.optString("title", pluginName).take(60), html,
                    o.optInt("width", 320).coerceIn(160, 900), o.optInt("height", 360).coerceIn(120, 900),
                    o.optString("dock", "float").takeIf { it in setOf("float", "left", "right", "bottom") } ?: "float",
                ),
            )
        }
    }

    @JavascriptInterface
    fun uiCloseWindow(id: String) {
        if (tick()) PluginUi.closeWindow(pluginId, id)
    }

    @JavascriptInterface
    fun uiPost(id: String, json: String) {
        if (tick() && json.length <= 64 * 1024) PluginUi.toWindow.tryEmit(PluginUi.WindowMessage(pluginId, id, json))
    }

    @JavascriptInterface
    fun uiMenu(id: String, itemsJson: String, x: Double, y: Double) {
        if (!tick()) return
        runCatching {
            val array = JSONArray(itemsJson)
            val items = List(minOf(array.length(), 12)) {
                val o = array.get(it)
                if (o is JSONObject) o.optString("id", it.toString()) to o.optString("label").take(40) else it.toString() to o.toString().take(40)
            }
            if (items.isNotEmpty()) PluginUi.openMenu(PluginUi.Menu(id, pluginId, items, x.toFloat(), y.toFloat()))
        }
    }

    @JavascriptInterface
    fun uiDialog(id: String, optionsJson: String) {
        if (!tick()) return
        runCatching {
            val o = JSONObject(optionsJson)
            val buttons = o.optJSONArray("buttons")?.let { a -> List(minOf(a.length(), 3)) { a.optString(it).take(24) } }.orEmpty().ifEmpty { listOf("OK") }
            PluginUi.openDialog(PluginUi.Dialog(id, pluginId, o.optString("title", pluginName).take(60), o.optString("message").take(400), buttons))
        }
    }
}

// ===================================================================================================
//  Ячейка плагина: жизненный цикл, производительность, события
// ===================================================================================================

/** Последняя ошибка скрипта каждого плагина: её видно на странице плагинов в настройках. */
internal object PluginLog {
    val errors = androidx.compose.runtime.mutableStateMapOf<String, String>()
}

private fun hex(color: Color) = String.format("#%06X", color.toArgb() and 0xFFFFFF)

@Composable
private fun PluginSlot(plugin: DesktopPlugin, visible: Boolean, blockedByDeps: Boolean) {
    val context = LocalContext.current
    var failed by remember { mutableStateOf(false) }
    var mounted by remember { mutableStateOf(false) }
    var restarts by remember { mutableIntStateOf(0) }
    var restartTick by remember { mutableIntStateOf(0) }
    var suspendedUntil by remember { mutableLongStateOf(0L) }
    var web by remember { mutableStateOf<PluginWebView?>(null) }
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val bridge = remember(plugin.id, restartTick) { PluginBridge(context, plugin.id, plugin.name) }
    SideEffect {
        bridge.active = visible && !blockedByDeps && !failed && suspendedUntil == 0L
        bridge.requested = plugin.requested
        bridge.granted = plugin.granted.intersect(plugin.requested) - plugin.blocked
        bridge.blocked = plugin.blocked
        bridge.dark = dark
    }
    val cs = MaterialTheme.colorScheme
    val settingsJson = remember(plugin.settings, plugin.values) { plugin.settingsJson() }
    val themeJson = remember(cs, dark) {
        JSONObject().put("dark", dark).put("accent", hex(cs.primary))
            .put(
                "colors",
                JSONObject()
                    .put("primary", hex(cs.primary)).put("onPrimary", hex(cs.onPrimary))
                    .put("primaryContainer", hex(cs.primaryContainer)).put("onPrimaryContainer", hex(cs.onPrimaryContainer))
                    .put("secondary", hex(cs.secondary)).put("tertiary", hex(cs.tertiary))
                    .put("surface", hex(cs.surface)).put("onSurface", hex(cs.onSurface))
                    .put("surfaceVariant", hex(cs.surfaceVariant)).put("onSurfaceVariant", hex(cs.onSurfaceVariant))
                    .put("surfaceContainer", hex(cs.surfaceContainer)).put("surfaceContainerHigh", hex(cs.surfaceContainerHigh))
                    .put("outline", hex(cs.outline)).put("error", hex(cs.error)),
            )
            .put("shapes", JSONObject().put("small", 12).put("medium", 16).put("large", 28).put("extraLarge", 36))
            .put("motion", JSONObject().put("stiffness", 380).put("damping", 0.82))
            .toString()
    }
    SideEffect { bridge.themeJson = themeJson }

    val state = when {
        blockedByDeps -> PluginState.Blocked
        failed -> PluginState.Crashed
        System.currentTimeMillis() < suspendedUntil -> PluginState.Suspended
        !mounted -> PluginState.Stopped
        !visible -> PluginState.Paused
        web == null -> PluginState.Starting
        else -> PluginState.Running
    }
    SideEffect { PluginStates.set(plugin.id, state) }
    androidx.compose.runtime.DisposableEffect(plugin.id, bridge) {
        onDispose {
            bridge.active = false
            PluginStates.map.remove(plugin.id)
            PluginUi.closePluginWindows(plugin.id)
        }
    }

    val powerSave = com.example.expressivelauncher.ui.LocalFx.current.pauseBackground
    // Жизненный цикл: показан — создаём, скрыт — выгружаем быстрее (3 с в энергосбережении, 10 с обычно) и отдаём память WebView
    LaunchedEffect(visible, powerSave) {
        if (visible) mounted = true else {
            delay(if (powerSave) 3_000 else 10_000)
            mounted = false
        }
    }
    // Сбой: перезапускаем с нарастающей паузой, не больше трёх раз подряд
    LaunchedEffect(failed, restartTick) {
        if (!failed) return@LaunchedEffect
        if (restarts < 3) {
            restarts++
            PluginStates.restarts[plugin.id] = restarts
            PluginLogs.add(plugin.id, 1, "Плагин остановился, перезапуск $restarts из 3")
            delay(1000L shl restarts)
            failed = false
            restartTick++
        }
    }
    LaunchedEffect(web) {
        if (web != null) {
            delay(60_000)
            restarts = 0
        }
    }
    LaunchedEffect(suspendedUntil) {
        val wait = suspendedUntil - System.currentTimeMillis()
        if (suspendedUntil != 0L) {
            delay(wait.coerceAtLeast(0L))
            suspendedUntil = 0L
            restartTick++
        }
    }

    // Тема и настройки доходят до работающего плагина событиями launchertheme и launchersettings
    LaunchedEffect(web, settingsJson) { web?.pushSettings(settingsJson) }
    LaunchedEffect(web, themeJson) { web?.pushTheme(themeJson) }

    // Данные системы раз в секунду (в энергосбережении — раз в 5 с): только пока плагин виден и право выдано
    LaunchedEffect(web, dark, plugin.systemAccess, visible, powerSave) {
        val view = web ?: return@LaunchedEffect
        if (!plugin.systemAccess || PluginPermission.SYSTEM !in plugin.requested || !visible) return@LaunchedEffect
        while (isActive) {
            view.pushSystem(withContext(Dispatchers.Default) { SystemInfo.toJson(context, dark) })
            delay(if (powerSave) 5000 else 1000)
        }
    }

    // События других плагинов и самого лаунчера
    LaunchedEffect(web) {
        val view = web ?: return@LaunchedEffect
        PluginBus.flow.collect { m ->
            if (!bridge.active) return@collect
            if (m.from != plugin.id && bridge.wants(m.topic)) {
                view.dispatch("launcherevent", JSONObject().put("topic", m.topic).put("from", m.from).put("data", runCatching { JSONTokener(m.data).nextValue() }.getOrDefault(m.data)).toString())
            }
        }
    }
    // Ответы меню, диалогов, окон и прав
    LaunchedEffect(web) {
        val view = web ?: return@LaunchedEffect
        PluginUi.replies.collect { r ->
            if (r.pluginId != plugin.id) return@collect
            if (r.kind == "permission") {
                view.dispatch("launcherpermission", JSONObject().put("permission", r.id).put("granted", r.value == "allow").toString())
            } else {
                view.dispatch("launcherui", JSONObject().put("kind", r.kind).put("id", r.id).put("value", r.value).toString())
            }
        }
    }

    // Менеджер производительности: предел кадров по режиму, энергосбережению, адаптивной плавности и нагрузке;
    // шумные и зависшие плагины приостанавливаются
    LaunchedEffect(web, plugin.fpsLimit, powerSave) {
        val view = web ?: return@LaunchedEffect
        var hot = 0
        var lastViolations = 0
        while (isActive) {
            val sample = PluginMetrics.latest[plugin.id]?.takeIf { System.currentTimeMillis() - it.at < 3500 }
            val level = if (AdaptiveMotion.enabled) AdaptiveMotion.level.ordinal else 0
            view.setFps(PluginPerf.fpsCap(plugin.fpsLimit, powerSave, level, sample?.cpu ?: 0))
            hot = if ((sample?.cpu ?: 0) >= 90) hot + 1 else 0
            val noisy = bridge.violations - lastViolations > 40
            lastViolations = bridge.violations
            if (hot >= 5 || noisy) {
                bridge.active = false
                PluginUi.closePluginWindows(plugin.id)
                PluginLogs.add(plugin.id, 2, if (noisy) "Слишком много вызовов моста: плагин приостановлен на 30 с" else "Постоянная нагрузка на процессор: плагин приостановлен на 20 с")
                suspendedUntil = System.currentTimeMillis() + if (noisy) 30_000L else 20_000L
                break
            }
            delay(if (powerSave) 5000 else 2000)
        }
    }

    if (!blockedByDeps && !failed && mounted && System.currentTimeMillis() >= suspendedUntil) {
        key(restartTick) {
            val libs = remember(plugin.libs) { PluginDeps.bundle(context, plugin) }
            AndroidView(
                modifier = Modifier.size(plugin.sizeDp.dp).alpha(plugin.opacity / 100f),
                factory = {
                    PluginWebView(
                        it, plugin.id,
                        libs + "\n" + plugin.script,
                        PLUGIN_PRELUDE_JS + PLUGIN_API_JS + "target.settings = $settingsJson; target.launcherTheme = $themeJson;",
                        bridge,
                    ) { failed = true }
                },
                update = {
                    if (web !== it) web = it
                    it.interactive = plugin.interactive
                    val targetVis = if (visible) WebView.VISIBLE else WebView.INVISIBLE
                    if (it.visibility != targetVis) {
                        it.visibility = targetVis
                        // Ставим Chromium/JS-таймеры на паузу, когда плагин скрыт за шторкой/папкой/другим приложением
                        if (visible) it.onResume() else it.onPause()
                    }
                },
                onRelease = {
                    bridge.active = false
                    if (web === it) web = null
                    if (PluginRuntime.handles[plugin.id] === it) PluginRuntime.handles.remove(plugin.id)
                    it.removeJavascriptInterface("LauncherNative")
                    it.destroy()
                },
            )
        }
    }
}

private class JSONTokener(text: String) {
    private val tokener = org.json.JSONTokener(text)
    fun nextValue(): Any = tokener.nextValue()
}

private const val CSP = "default-src 'none'; style-src 'unsafe-inline'; script-src 'unsafe-inline'; " +
    "img-src 'self' data: blob:; font-src 'self' data:; media-src 'self' data: blob:; " +
    "connect-src 'self'; worker-src 'none'; base-uri 'none'; form-action 'none'; frame-src 'none'; object-src 'none'"

private fun mime(path: String): String = when (path.substringAfterLast('.', "").lowercase()) {
    "png" -> "image/png"
    "jpg", "jpeg" -> "image/jpeg"
    "webp" -> "image/webp"
    "gif" -> "image/gif"
    "svg" -> "image/svg+xml"
    "woff" -> "font/woff"
    "woff2" -> "font/woff2"
    "ttf" -> "font/ttf"
    "json" -> "application/json"
    "mp3" -> "audio/mpeg"
    "ogg" -> "audio/ogg"
    "wav" -> "audio/wav"
    else -> "text/plain"
}

/**
 * Песочница: отдаём только файлы самого плагина по адресу `/assets/…`. Любой другой адрес,
 * сеть, файловая система и навигация закрыты.
 */
private fun sandboxResponse(context: Context, pluginId: String, request: WebResourceRequest): WebResourceResponse? {
    val url = request.url
    // loadDataWithBaseURL supplies an in-memory main document. Intercepting it with a
    // 403 replaces the canvas with the WebView error page on current Android.
    if (request.isForMainFrame && url.scheme == "data") return null
    if (!request.isForMainFrame && url.scheme == "https" && url.host == "$pluginId.plugin.invalid" && url.path?.startsWith("/assets/") == true) {
        val rel = url.path.orEmpty().removePrefix("/assets/")
        val bytes = PluginAssets.read(context, pluginId, rel)
        if (bytes != null) {
            return WebResourceResponse(mime(rel), null, 200, "OK", mapOf("Cache-Control" to "no-store"), ByteArrayInputStream(bytes))
        }
    }
    return WebResourceResponse("text/plain", "UTF-8", 403, "Forbidden", emptyMap(), ByteArrayInputStream(ByteArray(0)))
}

@SuppressLint("SetJavaScriptEnabled")
private class PluginWebView(
    context: Context,
    private val pluginId: String,
    script: String,
    initialState: String,
    private val bridge: PluginBridge,
    onRendererGone: () -> Unit,
) : WebView(context), PluginHandle {
    var interactive = false
    private val detector = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(event: MotionEvent) = true

        override fun onSingleTapUp(event: MotionEvent): Boolean {
            if (width == 0 || height == 0) return false
            val x = (event.x * 240f / width).coerceIn(0f, 240f)
            val y = (event.y * 240f / height).coerceIn(0f, 240f)
            evaluateJavascript(
                """
                (() => {
                    const canvas = document.getElementById('desktop');
                    if (!canvas) return false;
                    let requested = false;
                    canvas.dispatchEvent(new CustomEvent('launchertap', {detail: {
                        x: $x, y: $y,
                        requestHappToggle() { requested = true; }
                    }}));
                    return requested;
                })();
                """.trimIndent(),
            ) { requested ->
                if (requested == "true" && interactive && bridge.request(PluginPermission.LAUNCH) && isAttachedToWindow && isShown &&
                    windowVisibility == VISIBLE && hasWindowFocus()
                ) {
                    val status = if (toggleHapp()) "sent" else "unavailable"
                    evaluateJavascript(
                        "document.getElementById('desktop')?.dispatchEvent(new CustomEvent(" +
                            "'launcherhappresult', {detail:{status:'$status'}}));",
                        null,
                    )
                }
            }
            performClick()
            return true
        }
    })

    init {
        PluginLog.errors.remove(pluginId)
        PluginRuntime.handles[pluginId] = this
        bridge.host = this
        addJavascriptInterface(bridge, "LauncherNative")
        setBackgroundColor(android.graphics.Color.TRANSPARENT)
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        isFocusable = false
        isVerticalScrollBarEnabled = false
        isHorizontalScrollBarEnabled = false
        settings.apply {
            javaScriptEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            blockNetworkLoads = true
            domStorageEnabled = false
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(false)
            setGeolocationEnabled(false)
            mediaPlaybackRequiresUserGesture = true
        }
        webChromeClient = object : WebChromeClient() {
            override fun onConsoleMessage(message: ConsoleMessage): Boolean {
                val level = when (message.messageLevel()) {
                    ConsoleMessage.MessageLevel.ERROR -> 2
                    ConsoleMessage.MessageLevel.WARNING -> 1
                    else -> 0
                }
                PluginLogs.add(pluginId, level, message.message())
                if (level == 2) {
                    android.util.Log.w("DesktopPlugin", message.message())
                    PluginLog.errors[pluginId] = "${message.message()} (:${message.lineNumber()})".take(200)
                }
                return true
            }
        }
        webViewClient = object : WebViewClient() {
            private var started = false

            override fun onPageFinished(view: WebView, url: String) {
                if (started) return
                started = true
                view.evaluateJavascript(
                    """
                    (() => {
                        const target = document.getElementById('desktop');
                        if (!target) return false;
                        $initialState
                        (function (canvas) { 'use strict';
                        $script
                        })(target);
                        return true;
                    })();
                    """.trimIndent(),
                ) { result ->
                    if (result != "true") {
                        PluginLogs.add(pluginId, 2, "Не удалось запустить плагин")
                        android.util.Log.w("DesktopPlugin", "Script did not initialize")
                        onRendererGone()
                    }
                    view.invalidate()
                }
            }

            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true

            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
                sandboxResponse(context, pluginId, request)

            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (request.isForMainFrame) {
                    android.util.Log.w("DesktopPlugin", "Canvas load failed with code ${error.errorCode}")
                    onRendererGone()
                }
            }

            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                PluginLogs.add(pluginId, 2, "Процесс отрисовки завершился")
                onRendererGone()
                return true
            }
        }
        val page = context.assets.open("desktop-canvas.html").use { it.readBytes().toString(Charsets.UTF_8) }
            .replace(Regex("""<meta http-equiv="Content-Security-Policy"[^>]*>"""), "<meta http-equiv=\"Content-Security-Policy\" content=\"$CSP\">")
        loadDataWithBaseURL("https://$pluginId.plugin.invalid/", page, "text/html", "UTF-8", null)
    }

    override fun dispatchTouchEvent(event: MotionEvent) = interactive && detector.onTouchEvent(event)

    private fun toggleHapp(): Boolean {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("happ://toggle_without_ui"))
            .setPackage("com.happproxy")
        return try {
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    /** Событие в canvas плагина: `CustomEvent(name, {detail})`. [detailJson] — готовый JSON-литерал. */
    fun dispatch(name: String, detailJson: String) {
        evaluateJavascript(
            "(() => { const c = document.getElementById('desktop'); if (c) c.dispatchEvent(new CustomEvent('$name', {detail: $detailJson})); })();",
            null,
        )
    }

    override fun eval(code: String, callback: (String) -> Unit) {
        // Страница закрыта политикой без eval, поэтому выражение подставляется прямо в выполняемый скрипт
        post {
            evaluateJavascript(
                "(function(){var canvas=document.getElementById('desktop');try{var r=(" + code + ");" +
                    "return r===undefined?'undefined':(typeof r==='object'?JSON.stringify(r):String(r));}catch(e){return 'Error: '+e.message;}})()",
            ) { callback(it ?: "null") }
        }
    }

    /** Предел кадров в секунду для ограничителя в прелюдии. */
    fun setFps(fps: Int) {
        evaluateJavascript("window.__lp && window.__lp.setFps($fps);", null)
    }

    /** Снимок системы: свойство `canvas.launcherState` и событие `launchersystem` с тем же объектом в detail. */
    fun pushSystem(json: String) {
        evaluateJavascript(
            "(() => { const c = document.getElementById('desktop'); if (!c) return; c.launcherState = $json; " +
                "c.dispatchEvent(new CustomEvent('launchersystem', {detail: c.launcherState})); })();",
            null,
        )
    }

    /** Новые значения настроек: `canvas.settings` и событие `launchersettings`. */
    fun pushSettings(json: String) {
        evaluateJavascript(
            "(() => { const c = document.getElementById('desktop'); if (!c) return; c.settings = $json; " +
                "c.dispatchEvent(new CustomEvent('launchersettings', {detail: c.settings})); })();",
            null,
        )
    }

    /** Тема лаунчера: `canvas.launcherTheme` и событие `launchertheme` ({dark, accent, colors, shapes, motion}). */
    fun pushTheme(json: String) {
        evaluateJavascript(
            "(() => { const c = document.getElementById('desktop'); if (!c) return; c.launcherTheme = $json; " +
                "c.dispatchEvent(new CustomEvent('launchertheme', {detail: c.launcherTheme})); })();",
            null,
        )
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        if (isVisible) onResume() else onPause()
        dispatch("launchervisibilitychange", "{visible:$isVisible}")
        dispatch("launcherlifecycle", "{state:'${if (isVisible) "resume" else "pause"}'}")
    }
}

/** Предпросмотр плагина в визуальном конструкторе: тот же исполнитель без системных прав и записи данных. */
@Composable
internal fun PluginPreview(script: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val dark = cs.surface.luminance() < 0.5f
    val bridge = remember(script) { PluginBridge(context, "preview", "preview").also { it.active = true } }
    val theme = remember(dark, cs) { JSONObject().put("dark", dark).put("accent", hex(cs.primary)).toString() }
    key(script) {
        AndroidView(
            modifier = modifier,
            factory = { PluginWebView(it, "preview", script, PLUGIN_PRELUDE_JS + PLUGIN_API_JS + "target.settings = {}; target.launcherTheme = $theme;", bridge) {} .also { v -> v.interactive = true } },
            onRelease = {
                bridge.active = false
                if (PluginRuntime.handles["preview"] === it) PluginRuntime.handles.remove("preview")
                it.destroy()
            },
        )
    }
}

// ===================================================================================================
//  Окна, меню, диалоги и запросы прав плагинов
// ===================================================================================================

@Composable
private fun PluginUiHost(store: DesktopPlugins, visible: Boolean) {
    val context = LocalContext.current
    val windows = PluginUi.windows
    val menu = PluginUi.menus.firstOrNull()
    val dialog = PluginUi.dialogs.firstOrNull()
    val ask = PluginUi.asks.firstOrNull()
    if (visible) {
        for (window in windows) key(window.pluginId, window.id) { PluginWindowFrame(window) }
        if (menu != null) key(menu.id) { PluginMenuPopup(menu) }
    }
    if (visible && dialog != null && ask == null) {
        AlertDialog(
            onDismissRequest = {
                PluginUi.dialogs.remove(dialog)
                PluginUi.replies.tryEmit(PluginUi.Reply(dialog.pluginId, "dialog", dialog.id, "null"))
            },
            title = { Text(dialog.title) },
            text = { if (dialog.message.isNotBlank()) Text(dialog.message) },
            confirmButton = {
                Row {
                    dialog.buttons.forEachIndexed { index, label ->
                        TextButton(onClick = {
                            PluginUi.dialogs.remove(dialog)
                            PluginUi.replies.tryEmit(PluginUi.Reply(dialog.pluginId, "dialog", dialog.id, index.toString()))
                        }) { Text(label) }
                    }
                }
            },
        )
    }
    if (visible && ask != null) {
        val title = permissionLabel(ask.permission)
        AlertDialog(
            onDismissRequest = { PluginUi.asks.remove(ask) },
            title = { Text(stringResourceCompat(context, R.string.plugin_ask_title, ask.pluginName)) },
            text = { Text(stringResourceCompat(context, R.string.plugin_ask_text, title)) },
            confirmButton = {
                TextButton(onClick = {
                    store.setPermissionMode(ask.pluginId, ask.permission, "allow")
                    PluginUi.asks.remove(ask)
                    PluginUi.replies.tryEmit(PluginUi.Reply(ask.pluginId, "permission", ask.permission, "allow"))
                }) { Text(stringResourceCompat(context, R.string.plugin_ask_allow)) }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { PluginUi.asks.remove(ask) }) { Text(stringResourceCompat(context, R.string.plugin_ask_later)) }
                    TextButton(onClick = {
                        store.setPermissionMode(ask.pluginId, ask.permission, "deny")
                        PluginUi.asks.remove(ask)
                        PluginUi.replies.tryEmit(PluginUi.Reply(ask.pluginId, "permission", ask.permission, "deny"))
                    }) { Text(stringResourceCompat(context, R.string.plugin_ask_deny)) }
                }
            },
        )
    }
}

private fun stringResourceCompat(context: Context, id: Int, vararg args: Any): String = context.uiString(id, *args)

@Composable
internal fun permissionLabel(permission: String): String = com.example.expressivelauncher.data.stringResource(
    when (permission) {
        PluginPermission.LAUNCH -> R.string.plugin_perm_launch
        PluginPermission.TORCH -> R.string.plugin_perm_torch
        PluginPermission.APPS -> R.string.plugin_perm_apps
        PluginPermission.CLIPBOARD -> R.string.plugin_perm_clipboard
        PluginPermission.AUDIO -> R.string.plugin_perm_audio
        else -> R.string.plugin_system
    },
)

@Composable
private fun PluginMenuPopup(menu: PluginUi.Menu) {
    val density = LocalDensity.current
    val cfg = LocalConfiguration.current
    fun close(value: String) {
        PluginUi.menus.remove(menu)
        PluginUi.replies.tryEmit(PluginUi.Reply(menu.pluginId, "menu", menu.id, value))
    }
    Box(Modifier.fillMaxSize().clickable(indication = null, interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }) { close("null") }) {
        val x = if (menu.x >= 0f) menu.x.coerceIn(8f, (cfg.screenWidthDp - 232).coerceAtLeast(8).toFloat()) else (cfg.screenWidthDp - 220) / 2f
        val y = if (menu.y >= 0f) menu.y.coerceIn(8f, (cfg.screenHeightDp - 60).coerceAtLeast(8).toFloat()) else cfg.screenHeightDp / 3f
        AnimatedVisibility(
            visibleState = remember { androidx.compose.animation.core.MutableTransitionState(false).apply { targetState = true } },
            enter = fadeIn(spring()) + scaleIn(spring(dampingRatio = 0.7f, stiffness = 500f), initialScale = 0.85f),
            exit = fadeOut() + scaleOut(),
            modifier = Modifier.offset { IntOffset(with(density) { x.dp.roundToPx() }, with(density) { y.dp.roundToPx() }) },
        ) {
            val glass = com.example.expressivelauncher.ui.theme.LocalThemeSpec.current.glass
            val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
            val glassBg = if (dark) LiquidDarkMenuColor else Color(0xFFF6F7FB)
            val glassInk = if (dark) Color.White else Color(0xFF1C1C1E)
            val menuBody: @Composable () -> Unit = {
                Column(Modifier.padding(vertical = 8.dp)) {
                    menu.items.forEachIndexed { idx, (id, label) ->
                        if (glass && idx > 0) {
                            Box(
                                Modifier.fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                                    .height(0.5.dp)
                                    .background(glassInk.copy(alpha = 0.12f)),
                            )
                        }
                        Text(
                            label, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            color = if (glass) glassInk else Color.Unspecified,
                            modifier = Modifier.fillMaxWidth().clickable { close(JSONObject.quote(id)) }.padding(horizontal = 18.dp, vertical = 12.dp),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                }
            }
            if (glass) {
                com.example.expressivelauncher.ui.components.LiquidSurface(
                    depth = com.example.expressivelauncher.ui.components.GlassDepth.CONTEXT_MENU,
                    shape = RoundedCornerShape(24.dp),
                    color = glassBg,
                    alpha = 0.66f,
                    frosted = true,
                    tintAlphaOverride = if (dark) 0.56f else 0.64f,
                    shadow = true,
                    contentColor = glassInk,
                    modifier = Modifier.widthIn(min = 180.dp, max = 260.dp),
                ) { menuBody() }
            } else {
                Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, shadowElevation = 8.dp, modifier = Modifier.widthIn(min = 180.dp, max = 260.dp), content = menuBody)
            }
        }
    }
}

@Composable
private fun PluginWindowFrame(window: PluginUi.Window) {
    val density = LocalDensity.current
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    val float = window.dock == "float"
    val align = when (window.dock) {
        "left" -> Alignment.CenterStart
        "right" -> Alignment.CenterEnd
        "bottom" -> Alignment.BottomCenter
        else -> Alignment.Center
    }
    Box(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(8.dp), contentAlignment = align) {
        AnimatedVisibility(
            visibleState = remember { androidx.compose.animation.core.MutableTransitionState(false).apply { targetState = true } },
            enter = fadeIn(spring()) + scaleIn(spring(dampingRatio = 0.75f, stiffness = 380f), initialScale = 0.9f),
            exit = fadeOut() + scaleOut(),
        ) {
            val sizeModifier = when (window.dock) {
                "left", "right" -> Modifier.fillMaxHeight().widthIn(min = window.widthDp.dp, max = window.widthDp.dp)
                "bottom" -> Modifier.fillMaxWidth().height(window.heightDp.dp)
                else -> Modifier.size(window.widthDp.dp, window.heightDp.dp)
            }
            Surface(
                modifier = sizeModifier.offset { IntOffset(offsetX.toInt(), offsetY.toInt()) },
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shadowElevation = 12.dp,
            ) {
                Column(Modifier.fillMaxSize()) {
                    Row(
                        Modifier.fillMaxWidth().height(44.dp)
                            .then(if (float) Modifier.pointerInput(Unit) { detectDragGestures { change, drag -> change.consume(); offsetX += drag.x; offsetY += drag.y } } else Modifier)
                            .padding(start = 18.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(window.title, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleSmall)
                        IconButton(onClick = { PluginUi.windows.remove(window) }) { Icon(Icons.Rounded.Close, null) }
                    }
                    Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))) {
                        PluginWindowContent(window)
                    }
                }
            }
        }
    }
}

/** Содержимое окна плагина: свой WebView в той же песочнице. Окно общается с плагином через `launcherWindow`. */
@SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
@Composable
private fun PluginWindowContent(window: PluginUi.Window) {
    val context = LocalContext.current
    var view by remember { mutableStateOf<WebView?>(null) }
    LaunchedEffect(view) {
        val v = view ?: return@LaunchedEffect
        PluginUi.toWindow.collect { m -> if (m.pluginId == window.pluginId && m.windowId == window.id) v.evaluateJavascript("window.__lwReceive && window.__lwReceive(JSON.parse(${JSONObject.quote(m.json)}));", null) }
    }
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            WebView(ctx).apply {
                setBackgroundColor(android.graphics.Color.TRANSPARENT)
                settings.apply {
                    javaScriptEnabled = true
                    allowFileAccess = false
                    allowContentAccess = false
                    blockNetworkLoads = true
                    domStorageEnabled = false
                    javaScriptCanOpenWindowsAutomatically = false
                    setSupportMultipleWindows(false)
                }
                addJavascriptInterface(object {
                    @JavascriptInterface
                    fun send(json: String) {
                        if (json.length <= 64 * 1024) PluginUi.replies.tryEmit(PluginUi.Reply(window.pluginId, "window", window.id, json))
                    }

                    @JavascriptInterface
                    fun close() {
                        PluginUi.closeWindow(window.pluginId, window.id)
                    }
                }, "WindowNative")
                webChromeClient = object : WebChromeClient() {
                    override fun onConsoleMessage(message: ConsoleMessage): Boolean {
                        PluginLogs.add(window.pluginId, if (message.messageLevel() == ConsoleMessage.MessageLevel.ERROR) 2 else 0, "[окно] " + message.message())
                        return true
                    }
                }
                webViewClient = object : WebViewClient() {
                    override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                        PluginUi.closeWindow(window.pluginId, window.id)
                        return true
                    }

                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true
                    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
                        sandboxResponse(context, window.pluginId, request)
                }
                val bridgeJs = "<script>(function(){var h=[];window.launcherWindow={send:function(d){WindowNative.send(JSON.stringify(d))}," +
                    "close:function(){WindowNative.close()},onMessage:function(f){h.push(f)}};" +
                    "window.__lwReceive=function(d){h.slice().forEach(function(f){try{f(d)}catch(e){console.error(e.message)}})}})();</script>"
                val html = "<!doctype html><meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">" +
                    "<meta http-equiv=\"Content-Security-Policy\" content=\"$CSP\">" +
                    "<style>html,body{margin:0;font-family:sans-serif;color-scheme:light dark}</style>" + bridgeJs + window.html
                loadDataWithBaseURL("https://${window.pluginId}.plugin.invalid/", html, "text/html", "UTF-8", null)
                view = this
            }
        },
        onRelease = { it.destroy() },
    )
}
