package com.example.expressivelauncher.data

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Environment
import android.os.StatFs
import org.json.JSONObject

/** Состояние системы для встроенных виджетов стола и для JS-плагинов. Всё читается без разрешений. */
internal object SystemInfo {

    data class Battery(val level: Int, val charging: Boolean, val tempC: Float, val plugged: Boolean)

    data class Usage(val used: Long, val total: Long) {
        val percent: Int get() = if (total <= 0) 0 else ((used * 100) / total).toInt().coerceIn(0, 100)
        val fraction: Float get() = if (total <= 0) 0f else (used.toFloat() / total).coerceIn(0f, 1f)
    }

    enum class Net { WIFI, CELLULAR, ETHERNET, OFFLINE }

    fun battery(context: Context): Battery {
        val i = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            ?: return Battery(0, false, 0f, false)
        val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        val status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        val temp = i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f
        val plugged = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
        return Battery(if (level < 0) 0 else level * 100 / scale, charging, temp, plugged)
    }

    fun memory(context: Context): Usage {
        val info = ActivityManager.MemoryInfo()
        context.getSystemService(ActivityManager::class.java)?.getMemoryInfo(info)
        return Usage((info.totalMem - info.availMem).coerceAtLeast(0), info.totalMem)
    }

    fun storage(): Usage = runCatching {
        val stat = StatFs(Environment.getDataDirectory().path)
        val total = stat.blockCountLong * stat.blockSizeLong
        Usage(total - stat.availableBlocksLong * stat.blockSizeLong, total)
    }.getOrDefault(Usage(0, 0))

    fun network(context: Context): Net {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return Net.OFFLINE
        val caps = runCatching { cm.getNetworkCapabilities(cm.activeNetwork) }.getOrNull() ?: return Net.OFFLINE
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> Net.WIFI
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> Net.ETHERNET
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> Net.CELLULAR
            else -> Net.OFFLINE
        }
    }

    /** Снимок для плагинов: событие `launchersystem` и свойство `canvas.launcherState`. */
    fun toJson(context: Context, dark: Boolean): String {
        val b = battery(context)
        val m = memory(context)
        val s = storage()
        return JSONObject()
            .put("battery", JSONObject().put("level", b.level).put("charging", b.charging).put("temperature", b.tempC.toDouble()))
            .put("memory", JSONObject().put("used", m.used).put("total", m.total).put("percent", m.percent))
            .put("storage", JSONObject().put("used", s.used).put("total", s.total).put("percent", s.percent))
            .put("network", network(context).name.lowercase())
            .put("theme", JSONObject().put("dark", dark))
            .toString()
    }
}
