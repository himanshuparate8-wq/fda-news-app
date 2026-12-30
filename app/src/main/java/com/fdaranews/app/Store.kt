package com.fdaranews.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Local storage: offline cache, saved/read state, onboarding/topic preferences,
 * watchlist, impact checklists, reminders, and reader settings.
 */
class Store(context: Context) {
    private val prefs = context.getSharedPreferences("fda_news_prefs", Context.MODE_PRIVATE)
    private val cacheFile = File(context.filesDir, "news_cache.json")
    private val checklistsFile = File(context.filesDir, "checklists.json")
    private val remindersFile = File(context.filesDir, "reminders.json")

    var digestUrl: String
        get() = prefs.getString("digest_url", "") ?: ""
        set(v) { prefs.edit().putString("digest_url", v.trim()).apply() }

    var onboardingDone: Boolean
        get() = prefs.getBoolean("onboarding_done", false)
        set(v) { prefs.edit().putBoolean("onboarding_done", v).apply() }

    var themeMode: ThemeMode
        get() = try { ThemeMode.valueOf(prefs.getString("theme_mode", ThemeMode.SYSTEM.name) ?: ThemeMode.SYSTEM.name) } catch (_: Exception) { ThemeMode.SYSTEM }
        set(v) { prefs.edit().putString("theme_mode", v.name).apply() }

    var readerFontSp: Int
        get() = prefs.getInt("reader_font_sp", 16).coerceIn(13, 24)
        set(v) { prefs.edit().putInt("reader_font_sp", v.coerceIn(13, 24)).apply() }

    var preferredAgencies: Set<String>
        get() {
            val saved = prefs.getStringSet("preferred_agencies", null)?.toSet() ?: return Feeds.AGENCIES.toSet()
            // Migrate v3.3 default selection to include newly added ICH/PMDA/TGA automatically
            if (!prefs.getBoolean("migrated_v4_agencies", false)) {
                val upgraded = saved + setOf("ICH", "PMDA", "TGA")
                prefs.edit().putStringSet("preferred_agencies", upgraded).putBoolean("migrated_v4_agencies", true).apply()
                return upgraded
            }
            return saved
        }
        set(v) { prefs.edit().putStringSet("preferred_agencies", v).putBoolean("migrated_v4_agencies", true).apply() }

    var dashboardConfig: List<DashboardSectionPref>
        get() = DashboardConfigCodec.decode(prefs.getString("dashboard_sections", null))
        set(v) { prefs.edit().putString("dashboard_sections", DashboardConfigCodec.encode(v)).apply() }

    var searchHistory: List<String>
        get() = (prefs.getString("search_history", "") ?: "")
            .split("\n")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .take(10)
        set(v) {
            val cleaned = v.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(10)
            prefs.edit().putString("search_history", cleaned.joinToString("\n")).apply()
        }

    fun addSearchHistory(query: String): List<String> {
        val q = query.trim()
        if (q.length < 2) return searchHistory
        val updated = (listOf(q) + searchHistory.filterNot { it.equals(q, ignoreCase = true) }).take(10)
        searchHistory = updated
        return updated
    }

    fun clearSearchHistory() {
        prefs.edit().remove("search_history").apply()
    }

    var followedTopics: Set<String>
        get() = prefs.getStringSet("followed_topics", emptySet())?.toSet() ?: emptySet()
        set(v) { prefs.edit().putStringSet("followed_topics", v).apply() }

    var savedIds: Set<String>
        get() = prefs.getStringSet("saved_ids", emptySet())?.toSet() ?: emptySet()
        set(v) { prefs.edit().putStringSet("saved_ids", v).apply() }

    var readIds: Set<String>
        get() = prefs.getStringSet("read_ids", emptySet())?.toSet() ?: emptySet()
        set(v) { prefs.edit().putStringSet("read_ids", v).apply() }

    var watchlist: List<String>
        get() = (prefs.getString("watchlist_csv", "") ?: "").split("\n").map { it.trim() }.filter { it.isNotEmpty() }
        set(v) { prefs.edit().putString("watchlist_csv", v.map { it.trim() }.filter { it.isNotEmpty() }.distinct().joinToString("\n")).apply() }

    var notifiedIds: Set<String>
        get() = prefs.getStringSet("notified_ids", emptySet())?.toSet() ?: emptySet()
        set(v) { prefs.edit().putStringSet("notified_ids", v).apply() }

    fun previouslyKnownIds(): Set<String>? =
        if (!prefs.contains("known_ids")) null else prefs.getStringSet("known_ids", emptySet())?.toSet() ?: emptySet()

    fun saveKnownIds(ids: Set<String>) {
        prefs.edit().putStringSet("known_ids", ids).apply()
    }

    private fun atomicWrite(file: File, text: String) {
        try {
            val tmp = File(file.path + ".tmp")
            tmp.writeText(text)
            if (!tmp.renameTo(file)) { file.writeText(text); tmp.delete() }
        } catch (_: Exception) {}
    }

    fun saveCache(result: FetchResult) {
        try {
            val arr = JSONArray()
            for (i in result.items) arr.put(toJson(i))
            val gArr = JSONArray()
            for (g in result.guidances) gArr.put(guidanceToJson(g))
            val eArr = JSONArray()
            for (e in result.calendarEvents) eArr.put(eventToJson(e))
            val root = JSONObject()
                .put("fetchedAt", result.fetchedAtMillis)
                .put("usedDigest", result.usedDigest)
                .put("items", arr)
                .put("guidances", gArr)
                .put("calendarEvents", eArr)
            atomicWrite(cacheFile, root.toString())
        } catch (_: Exception) {}
    }

    fun loadCache(): FetchResult? {
        if (!cacheFile.exists()) return null
        return try {
            val root = JSONObject(cacheFile.readText())
            val arr = root.getJSONArray("items")
            val items = (0 until arr.length()).map { fromJson(arr.getJSONObject(it)) }
            val gArr = root.optJSONArray("guidances")
            val guidances = if (gArr != null) (0 until gArr.length()).map { guidanceFromJson(gArr.getJSONObject(it)) } else emptyList()
            val eArr = root.optJSONArray("calendarEvents")
            val events = if (eArr != null) (0 until eArr.length()).map { eventFromJson(eArr.getJSONObject(it)) } else emptyList()
            FetchResult(items, emptyList(), fromCache = true, fetchedAtMillis = root.optLong("fetchedAt"), usedDigest = root.optBoolean("usedDigest"), guidances = guidances, calendarEvents = events)
        } catch (_: Exception) { null }
    }

    fun loadChecklists(): Map<String, ImpactChecklist> {
        if (!checklistsFile.exists()) return emptyMap()
        return try {
            val arr = JSONArray(checklistsFile.readText())
            (0 until arr.length()).map { checklistFromJson(arr.getJSONObject(it)) }.associateBy { it.itemId }
        } catch (_: Exception) { emptyMap() }
    }

    fun saveChecklist(checklist: ImpactChecklist): Map<String, ImpactChecklist> {
        val map = loadChecklists().toMutableMap()
        map[checklist.itemId] = checklist.copy(updatedAtMillis = System.currentTimeMillis())
        val arr = JSONArray()
        for (c in map.values) arr.put(checklistToJson(c))
        atomicWrite(checklistsFile, arr.toString())
        return map
    }

    fun loadReminders(): List<CalendarEvent> {
        if (!remindersFile.exists()) return emptyList()
        return try {
            val arr = JSONArray(remindersFile.readText())
            (0 until arr.length()).map { eventFromJson(arr.getJSONObject(it)) }.sortedBy { it.dateMillis }
        } catch (_: Exception) { emptyList() }
    }

    fun saveReminders(list: List<CalendarEvent>) {
        val arr = JSONArray()
        for (e in list) arr.put(eventToJson(e))
        atomicWrite(remindersFile, arr.toString())
    }

    /** Clears user-specific local state on sign-out or account switch. */
    fun clearUserLocalData(context: Context) {
        try {
            prefs.edit()
                .remove("saved_ids")
                .remove("read_ids")
                .remove("watchlist_csv")
                .remove("followed_topics")
                .remove("notified_ids")
                .remove("known_ids")
                .remove("digest_url")
                .remove("search_history")
                .remove("dashboard_sections")
                .apply()
            if (checklistsFile.exists()) checklistsFile.delete()
            if (remindersFile.exists()) remindersFile.delete()
            OfflineArticleCache.forContext(context).clear()
            UploadedDocsStore.forContext(context).clear()
            FileSmartSummaryCache.forContext(context).clear()
            ChangeControlStore.clearAll(context)
        } catch (e: Exception) {
            SafeLog.recordNonFatal("Store.clearUserLocalData", e)
        }
    }

    companion object {
        fun toJson(i: NewsItem): JSONObject = JSONObject()
            .put("id", i.id).put("title", i.title).put("url", i.url).put("source", i.source)
            .put("published", i.publishedMillis).put("snippet", i.snippet).put("category", i.category)
            .put("summary", i.summary).put("impact", i.impact).put("agency", i.agency)
            .put("tags", JSONArray(i.tags))
            .put("isWarningLetter", i.isWarningLetter)
            .put("warningThemes", JSONArray(i.warningThemes))
            .put("priority", i.priority.name)

        fun fromJson(o: JSONObject): NewsItem {
            val tagsArr = o.optJSONArray("tags")
            val tags = if (tagsArr != null) (0 until tagsArr.length()).map { tagsArr.optString(it) }.filter { it.isNotEmpty() } else emptyList()
            val thArr = o.optJSONArray("warningThemes")
            val themes = if (thArr != null) (0 until thArr.length()).map { thArr.optString(it) }.filter { it.isNotEmpty() } else emptyList()
            val raw = NewsItem(
                o.optString("id"), o.optString("title"), o.optString("url"), o.optString("source"),
                o.optLong("published"), o.optString("snippet"), o.optString("category", Categories.OTHER),
                o.optString("summary"), o.optString("impact"), o.optString("agency", "FDA"),
                tags, o.optBoolean("isWarningLetter", false), themes,
                priority = if (o.has("priority")) Priority.fromName(o.optString("priority")) else Categories.classifyPriority(o.optString("title"), o.optString("snippet"), o.optString("category", Categories.OTHER), o.optBoolean("isWarningLetter", false))
            )
            return if (tagsArr == null) Feeds.enrich(raw) else raw
        }

        fun guidanceToJson(g: GuidanceItem): JSONObject = JSONObject()
            .put("id", g.id).put("title", g.title).put("url", g.url).put("agency", g.agency)
            .put("status", g.status).put("issueDate", g.issueDateMillis)
            .put("commentDeadline", g.commentDeadlineMillis).put("topic", g.topic)

        fun guidanceFromJson(o: JSONObject): GuidanceItem = GuidanceItem(
            o.optString("id"), o.optString("title"), o.optString("url"), o.optString("agency", "FDA"),
            o.optString("status", "Update"), o.optLong("issueDate"), o.optLong("commentDeadline"), o.optString("topic")
        )

        fun eventToJson(e: CalendarEvent): JSONObject = JSONObject()
            .put("id", e.id).put("title", e.title).put("date", e.dateMillis).put("agency", e.agency)
            .put("type", e.type).put("url", e.url).put("isReminder", e.isReminder)

        fun eventFromJson(o: JSONObject): CalendarEvent = CalendarEvent(
            o.optString("id"), o.optString("title"), o.optLong("date"), o.optString("agency", "FDA"),
            o.optString("type", "Reminder"), o.optString("url"), o.optBoolean("isReminder", false)
        )

        fun checklistToJson(c: ImpactChecklist): JSONObject = JSONObject()
            .put("itemId", c.itemId).put("title", c.title).put("agency", c.agency).put("url", c.url)
            .put("appliesToUs", c.appliesToUs).put("changeControlNeeded", c.changeControlNeeded)
            .put("submissionNeeded", c.submissionNeeded).put("notes", c.notes).put("updatedAt", c.updatedAtMillis)

        fun checklistFromJson(o: JSONObject): ImpactChecklist = ImpactChecklist(
            o.optString("itemId"), o.optString("title"), o.optString("agency"), o.optString("url"),
            o.optString("appliesToUs", "Unreviewed"), o.optBoolean("changeControlNeeded", false),
            o.optBoolean("submissionNeeded", false), o.optString("notes"), o.optLong("updatedAt")
        )

        fun parseDigestJson(text: String): List<NewsItem> {
            val t = text.trim()
            val arr = if (t.startsWith("[")) JSONArray(t) else {
                val o = JSONObject(t)
                o.optJSONArray("items") ?: o.optJSONArray("updates") ?: JSONArray()
            }
            val out = ArrayList<NewsItem>()
            for (k in 0 until arr.length()) {
                val o = arr.optJSONObject(k) ?: continue
                val title = Feeds.cleanHtml(o.optString("title").ifBlank { o.optString("headline") })
                val rawUrl = o.optString("url").ifBlank { o.optString("link") }.trim()
                val url = if (SafeUrls.isSafeExternalUrl(rawUrl)) rawUrl else ""
                if (title.isEmpty()) continue
                val summary = Feeds.cleanHtml(o.optString("summary"))
                val catRaw = o.optString("category")
                val cat = if (catRaw.isBlank()) Categories.classify(title, summary, Categories.OTHER) else Categories.normalize(catRaw)
                out.add(Feeds.enrich(NewsItem(
                    Feeds.itemId(url, title), title, url,
                    o.optString("source").ifBlank { "Daily digest" },
                    Feeds.parseDate(o.optString("date").ifBlank { o.optString("published") }),
                    summary, cat, summary, Feeds.cleanHtml(o.optString("impact").ifBlank { o.optString("regulatory_impact") }),
                    agency = o.optString("agency").ifBlank { if ("canada.ca" in url) "Health Canada" else if ("tga.gov.au" in url) "TGA" else if ("ema.europa.eu" in url) "EMA" else "FDA" }
                )))
            }
            return Feeds.sortNewest(out)
        }
    }
}
