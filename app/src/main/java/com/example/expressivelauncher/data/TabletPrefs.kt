package com.example.expressivelauncher.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

enum class TabletMode { AUTO, ON, OFF }

/** Настройки планшетного режима. Хранятся отдельно от остальных настроек лаунчера. */
data class TabletConfig(
    val mode: TabletMode = TabletMode.AUTO,
    val taskbar: Boolean = true,
    val buttons: TaskbarButtons = TaskbarButtons(),
    val taskbarSizeDp: Int = 0, // 0 follows both the theme and the shortest screen dimension.
    val magnify: Boolean = true,
    val showRunning: Boolean = true,
    val labels: Boolean = false,
    val autoHide: Boolean = false,
    /** Разделитель в панели задач после каждых N закреплённых приложений; 0 — без групп. */
    val groupSize: Int = 0,
    val sidebar: Boolean = true,
    val sidebarEnd: Boolean = true,
    val gestures: Boolean = true,
    val hotkeys: Boolean = true,
    val rotate: Boolean = true,
)

/** Плавающий виджет: окно с виджетом поверх рабочего стола. Размеры и позиция в dp. */
data class FloatingWidget(val widgetId: Int, val provider: String, val x: Float, val y: Float, val w: Float, val h: Float)

internal fun TabletConfig.barHeightDp(shortSideDp: Int, glass: Boolean, lite: Boolean, reference: Boolean = false): Int {
    if (taskbarSizeDp > 0) return taskbarSizeDp.coerceIn(40, 112)
    return when {
        glass && reference -> (shortSideDp * 101f / 834f + 0.5f).toInt().coerceIn(64, 112)
        glass -> (shortSideDp * 0.13f).toInt().coerceIn(64, 112)
        lite -> (shortSideDp * 0.085f).toInt().coerceIn(56, 76)
        else -> (shortSideDp * 0.10f).toInt().coerceIn(60, 88)
    }
}

object TabletPrefs {
    private var prefs: SharedPreferences? = null

    var config by mutableStateOf(TabletConfig())
        private set

    val floating = mutableStateListOf<FloatingWidget>()

    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences("tablet", Context.MODE_PRIVATE)
        prefs = p
        config = TabletConfig(
            mode = TabletMode.entries.firstOrNull { it.name == p.getString("mode", null) } ?: TabletMode.AUTO,
            taskbar = p.getBoolean("taskbar", true),
            buttons = TaskbarButtons.decode(p.getString("buttons", null)),
            taskbarSizeDp = p.getInt("taskbarSize", 0).let { if (it == 0) 0 else it.coerceIn(40, 112) },
            magnify = p.getBoolean("magnify", true),
            showRunning = p.getBoolean("running", true),
            labels = p.getBoolean("labels", false),
            autoHide = p.getBoolean("autoHide", false),
            groupSize = p.getInt("groupSize", 0).coerceIn(0, 8),
            sidebar = p.getBoolean("sidebar", true),
            sidebarEnd = p.getBoolean("sidebarEnd", true),
            gestures = p.getBoolean("gestures", true),
            hotkeys = p.getBoolean("hotkeys", true),
            rotate = p.getBoolean("rotate", true),
        )
        runCatching {
            val array = JSONArray(p.getString("floating", "[]"))
            for (i in 0 until array.length()) {
                val o = array.getJSONObject(i)
                floating += FloatingWidget(
                    o.getInt("id"), o.optString("provider"),
                    o.optDouble("x", 40.0).toFloat(), o.optDouble("y", 80.0).toFloat(),
                    o.optDouble("w", 260.0).toFloat().coerceIn(120f, 900f), o.optDouble("h", 200.0).toFloat().coerceIn(96f, 900f),
                )
            }
        }
    }

    fun update(block: (TabletConfig) -> TabletConfig) {
        val c = block(config)
        config = c
        prefs?.edit()
            ?.putString("mode", c.mode.name)?.putBoolean("taskbar", c.taskbar)?.putInt("taskbarSize", c.taskbarSizeDp)
            ?.putString("buttons", c.buttons.encode())
            ?.putBoolean("magnify", c.magnify)?.putBoolean("running", c.showRunning)?.putBoolean("labels", c.labels)
            ?.putBoolean("autoHide", c.autoHide)?.putInt("groupSize", c.groupSize)?.putBoolean("sidebar", c.sidebar)
            ?.putBoolean("sidebarEnd", c.sidebarEnd)?.putBoolean("gestures", c.gestures)?.putBoolean("hotkeys", c.hotkeys)
            ?.putBoolean("rotate", c.rotate)?.apply()
    }

    fun addFloating(widgetId: Int, provider: String) {
        val offset = floating.size * 28f
        floating += FloatingWidget(widgetId, provider, 60f + offset, 90f + offset, 280f, 210f)
        saveFloating()
    }

    fun setFloating(index: Int, value: FloatingWidget) {
        if (index in floating.indices) {
            floating[index] = value
            saveFloating()
        }
    }

    /** Окно под пальцем поднимается поверх остальных. */
    fun bringToFront(widgetId: Int) {
        val index = floating.indexOfFirst { it.widgetId == widgetId }
        if (index >= 0 && index != floating.lastIndex) {
            val item = floating.removeAt(index)
            floating.add(item)
            saveFloating()
        }
    }

    fun removeFloating(widgetId: Int) {
        floating.removeAll { it.widgetId == widgetId }
        saveFloating()
    }

    private fun saveFloating() {
        val array = JSONArray()
        for (w in floating) {
            array.put(
                JSONObject().put("id", w.widgetId).put("provider", w.provider)
                    .put("x", w.x.toDouble()).put("y", w.y.toDouble()).put("w", w.w.toDouble()).put("h", w.h.toDouble()),
            )
        }
        prefs?.edit()?.putString("floating", array.toString())?.apply()
    }

    /** Включён ли планшетный режим на этом экране ([smallestWidthDp] — `Configuration.smallestScreenWidthDp`). */
    fun active(smallestWidthDp: Int): Boolean = when (config.mode) {
        TabletMode.ON -> true
        TabletMode.OFF -> false
        TabletMode.AUTO -> smallestWidthDp >= 600
    }
}
