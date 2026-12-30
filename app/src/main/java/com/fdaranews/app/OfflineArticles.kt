package com.fdaranews.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class OfflineCacheStats(val count: Int, val totalBytes: Long) {
    fun formattedSize(): String = when {
        totalBytes < 1024L -> totalBytes.toString() + " B"
        totalBytes < 1024L * 1024L -> String.format(java.util.Locale.US, "%.1f KB", totalBytes / 1024.0)
        else -> String.format(java.util.Locale.US, "%.2f MB", totalBytes / (1024.0 * 1024.0))
    }
}

/**
 * Local LRU cache for saved offline articles (default 50 articles / 20 MB).
 */
class OfflineArticleCache(
    private val dir: File,
    private val maxArticles: Int = 50,
    private val maxBytes: Long = 20L * 1024L * 1024L,
) {
    private data class Entry(val id: String, val fileName: String, val bytes: Long, val lastAccess: Long)

    private val indexFile = File(dir, "index.json")

    private fun safeFileName(id: String): String =
        id.replace(Regex("[^A-Za-z0-9_-]"), "_").take(64) + ".json"

    @Synchronized
    private fun loadIndex(): MutableList<Entry> {
        if (!indexFile.exists()) return mutableListOf()
        return try {
            val arr = JSONArray(indexFile.readText())
            val list = ArrayList<Entry>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val fn = o.getString("fileName")
                val f = File(dir, fn)
                if (f.exists()) {
                    list.add(Entry(o.getString("id"), fn, f.length(), o.optLong("lastAccess", 0L)))
                }
            }
            list
        } catch (_: Exception) {
            mutableListOf()
        }
    }

    @Synchronized
    private fun saveIndex(entries: List<Entry>) {
        dir.mkdirs()
        val arr = JSONArray()
        for (e in entries) {
            arr.put(JSONObject()
                .put("id", e.id)
                .put("fileName", e.fileName)
                .put("bytes", e.bytes)
                .put("lastAccess", e.lastAccess))
        }
        indexFile.writeText(arr.toString())
    }

    @Synchronized
    fun put(itemId: String, article: ArticleContent, nowMillis: Long = System.currentTimeMillis()) {
        if (itemId.isBlank()) return
        dir.mkdirs()
        val fn = safeFileName(itemId)
        val obj = JSONObject()
            .put("title", article.title)
            .put("sourceUrl", article.sourceUrl)
            .put("paragraphs", JSONArray(article.paragraphs))
        val secArr = JSONArray()
        for (s in article.sections) {
            secArr.put(JSONObject()
                .put("heading", s.heading)
                .put("paragraphs", JSONArray(s.paragraphs)))
        }
        obj.put("sections", secArr)
        val file = File(dir, fn)
        file.writeText(obj.toString())
        val size = file.length()

        val entries = loadIndex().filterNot { it.id == itemId }.toMutableList()
        entries.add(Entry(itemId, fn, size, nowMillis))

        // LRU eviction: oldest lastAccess first until within both limits
        entries.sortBy { it.lastAccess }
        var total = entries.sumOf { it.bytes }
        while (entries.size > maxArticles || (total > maxBytes && entries.size > 1)) {
            val victim = entries.removeAt(0)
            total -= victim.bytes
            try { File(dir, victim.fileName).delete() } catch (_: Exception) {}
        }
        saveIndex(entries)
    }

    @Synchronized
    fun get(itemId: String, nowMillis: Long = System.currentTimeMillis()): ArticleContent? {
        val entries = loadIndex()
        val idx = entries.indexOfFirst { it.id == itemId }
        if (idx < 0) return null
        val e = entries[idx]
        val file = File(dir, e.fileName)
        if (!file.exists()) return null
        return try {
            val o = JSONObject(file.readText())
            val pArr = o.optJSONArray("paragraphs") ?: JSONArray()
            val paras = List(pArr.length()) { pArr.optString(it) }
            val sArr = o.optJSONArray("sections") ?: JSONArray()
            val secs = ArrayList<ArticleSection>(sArr.length())
            for (i in 0 until sArr.length()) {
                val so = sArr.getJSONObject(i)
                val sp = so.optJSONArray("paragraphs") ?: JSONArray()
                secs.add(ArticleSection(so.optString("heading"), List(sp.length()) { sp.optString(it) }))
            }
            entries[idx] = e.copy(lastAccess = nowMillis)
            saveIndex(entries)
            ArticleContent(o.optString("title"), paras, o.optString("sourceUrl"), secs)
        } catch (_: Exception) {
            null
        }
    }

    @Synchronized
    fun has(itemId: String): Boolean = loadIndex().any { it.id == itemId }

    @Synchronized
    fun remove(itemId: String) {
        val entries = loadIndex()
        val target = entries.firstOrNull { it.id == itemId } ?: return
        try { File(dir, target.fileName).delete() } catch (_: Exception) {}
        saveIndex(entries.filterNot { it.id == itemId })
    }

    @Synchronized
    fun stats(): OfflineCacheStats {
        val entries = loadIndex()
        return OfflineCacheStats(entries.size, entries.sumOf { it.bytes })
    }

    @Synchronized
    fun clear() {
        dir.listFiles()?.forEach { try { it.delete() } catch (_: Exception) {} }
    }

    companion object {
        fun forContext(context: Context): OfflineArticleCache =
            OfflineArticleCache(File(context.applicationContext.filesDir, "offline_articles"))
    }
}
