package com.example.expressivelauncher.data

internal fun uniquePluginName(raw: String, existing: List<String>): String {
    val base = raw.trim().take(110).ifBlank { "Plugin" }
    var name = base
    var index = 2
    while (existing.any { it.equals(name, ignoreCase = true) }) {
        name = "$base ($index)"
        index++
    }
    return name
}

internal fun validPluginPath(name: String, limit: Int = 120): Boolean =
    name.length in 1..limit && name.none { it.isISOControl() || it == ':' || it == '\\' } &&
        name.split('/').none { it.isBlank() || it == "." || it == ".." }

internal fun permissionAllowed(permission: String, requested: Set<String>, granted: Set<String>, blocked: Set<String>) =
    permission in requested && permission in granted && permission !in blocked
