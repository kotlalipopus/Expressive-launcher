package com.example.expressivelauncher.data

internal class AppSearchTerms(name: String, packageName: String) {
    val words = name.split(' ', '-', '_', '.').filter { it.isNotEmpty() }
    val initials = buildString(words.size) { for (word in words) append(word[0]) }
    val packageKey = packageName.lowercase()
}

/** Нечёткий поиск по приложениям: префикс > начало слова > подстрока > инициалы. */
object SearchLogic {
    private const val EXACT = 0
    private const val PREFIX = 1
    private const val WORD_PREFIX = 2
    private const val SUBSTRING = 3
    private const val INITIALS = 4
    private const val PACKAGE = 5
    private const val NO_MATCH = -1
    private val byRankAndName = compareBy<Pair<AppInfo, Int>> { it.second }.thenBy { it.first.sortKey }

    fun searchApps(apps: List<AppInfo>, query: String): List<AppInfo> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return emptyList()
        val matches = ArrayList<Pair<AppInfo, Int>>()
        for (app in apps) {
            val rank = rank(app, q)
            if (rank != NO_MATCH) matches.add(app to rank)
        }
        matches.sortWith(byRankAndName)
        return matches.map { it.first }
    }

    /** Stable name ordering is paid once per visible corpus, not once per query. */
    internal fun buildIndex(apps: List<AppInfo>): Index {
        val byName = apps.sortedBy { it.sortKey }
        for (app in byName) app.searchTerms
        return Index(byName)
    }

    internal class Index internal constructor(private val byName: List<AppInfo>) {
        fun search(query: String): List<AppInfo> {
            val q = query.trim().lowercase()
            if (q.isEmpty()) return emptyList()
            val buckets = arrayOfNulls<ArrayList<AppInfo>>(PACKAGE + 1)
            var count = 0
            for (app in byName) {
                val rank = rank(app, q)
                if (rank == NO_MATCH) continue
                val bucket = buckets[rank] ?: ArrayList<AppInfo>().also { buckets[rank] = it }
                bucket.add(app)
                count++
            }
            if (count == 0) return emptyList()
            return buildList(count) { for (bucket in buckets) if (bucket != null) addAll(bucket) }
        }
    }

    private fun rank(app: AppInfo, q: String): Int {
        val name = app.sortKey
        if (name == q) return EXACT
        if (name.startsWith(q)) return PREFIX
        val terms = app.searchTerms
        if (terms.words.any { it.startsWith(q) }) return WORD_PREFIX
        if (name.contains(q)) return SUBSTRING
        if (q.length >= 2 && terms.initials.startsWith(q)) return INITIALS
        if (q.length >= 3 && terms.packageKey.contains(q)) return PACKAGE
        return NO_MATCH
    }
}
