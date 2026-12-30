package com.fdaranews.app

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Auto-tagging, warning-letter CMC theme detection, watchlist matching,
 * calendar date extraction, and CSV export.
 */
object TopicsAndWatch {
    val ALL_TOPICS = listOf(
        "Nitrosamines",
        "Data Integrity",
        "Biosimilars",
        "Pediatric",
        "REMS",
        "PSUR/PBRER",
        "Variations",
        "Drug Shortages",
        "Cell & Gene Therapy",
        "eCTD",
        "Labeling",
        "Quality/CMC",
    )

    private val TOPIC_RULES: List<Pair<String, List<String>>> = listOf(
        "Nitrosamines" to listOf("nitrosamine", "nitrosamines", "ndsr", "ndsri", "ndma", "ndea"),
        "Data Integrity" to listOf("data integrity", "alcoa", "audit trail", "21 cfr part 11", "part 11", "falsification", "electronic records"),
        "Biosimilars" to listOf("biosimilar", "biosimilars", "interchangeable", "bsufa", "purple book"),
        "Pediatric" to listOf("pediatric", "paediatric", "pip", "prea", "bpca", "children", "neonatal", "adolescent"),
        "REMS" to listOf("rems", "risk evaluation and mitigation", "rmp", "risk management plan"),
        "PSUR/PBRER" to listOf("psur", "pbrer", "psusa", "pader", "eurd", "periodic safety", "periodic benefit-risk"),
        "Variations" to listOf("variation", "variations", "type ia", "type ib", "type ii", "supplement", "cbe-30", "cbe-0", "pas", "post-approval", "post-authorisation", "post-noc"),
        "Drug Shortages" to listOf("shortage", "shortages", "mssg", "supply disruption", "discontinuation"),
        "Cell & Gene Therapy" to listOf("gene therapy", "cell therapy", "car-t", "atmp", "plasmid dna", "oligonucleotide", "regenerative medicine", "rmat"),
        "eCTD" to listOf("ectd", "electronic submission", "electronic submissions", "esg", "cesg", "xml pm", "spl", "epi", "electronic product information", "cdisc", "sdtm"),
        "Labeling" to listOf("labeling", "labelling", "boxed warning", "prescribing information", "product monograph", "smpc", "package insert", "medication guide", "safety labeling"),
        "Quality/CMC" to listOf("cmc", "cgmp", "gmp", "quality", "stability", "sterile", "aseptic", "impurity", "validation", "dissolution", "inspection", "form 483", "outsourcing", "compounding"),
    )

    private val WARNING_THEMES: List<Pair<String, List<String>>> = listOf(
        "Cleaning validation" to listOf("cleaning validation", "cleaning", "cross-contamination", "residue"),
        "OOS" to listOf("oos", "out-of-specification", "out of specification", "oot", "investigation", "testing"),
        "Data integrity" to listOf("data integrity", "audit trail", "electronic records", "part 11", "backdating", "falsif"),
        "Sterility/Aseptic" to listOf("sterile", "sterility", "aseptic", "media fill", "endotoxin", "microbial", "smoke study"),
        "Contamination" to listOf("contamination", "contaminated", "burkholderia", "particulate", "impurity", "nitrosamine", "adulterated"),
        "CGMP" to listOf("cgmp", "gmp", "current good manufacturing", "quality unit", "211.", "21 cfr 211", "manufacturing practice"),
    )

    fun extractTopics(title: String, snippet: String, category: String = ""): List<String> {
        val text = "$title $snippet $category".lowercase()
        val found = ArrayList<String>()
        for ((topic, kws) in TOPIC_RULES) {
            if (kws.any { Categories.matches(it, text) }) found.add(topic)
        }
        return found
    }

    fun isWarningLetter(title: String, url: String, source: String = ""): Boolean {
        val u = url.lowercase()
        val t = title.lowercase()
        val s = source.lowercase()
        return "/warning-letters/" in u || "warning letter" in t || "warning letters" in s || "form 483" in t
    }

    /** Keyword-based CMC observation themes from title & description only. */
    fun extractWarningThemes(title: String, snippet: String): List<String> {
        val text = "$title $snippet".lowercase()
        val found = ArrayList<String>()
        for ((theme, kws) in WARNING_THEMES) {
            if (kws.any { Categories.matches(it, text) || (it.endsWith(".") && it in text) }) {
                found.add(theme)
            }
        }
        return found
    }

    /** Returns matching watchlist terms (case-insensitive) for an item. */
    fun matchingWatchTerms(item: NewsItem, watchlist: List<String>): List<String> {
        if (watchlist.isEmpty()) return emptyList()
        val hay = "${item.title} ${item.snippet} ${item.summary}".lowercase()
        return watchlist.map { it.trim() }.filter { it.isNotEmpty() }.filter { term ->
            val low = term.lowercase()
            if (low.length <= 4) Categories.matches(low, hay) else low in hay
        }
    }

    /** Parse Draft vs Final status from status column or title. */
    fun parseGuidanceStatus(statusCol: String, title: String): String {
        val s = statusCol.trim().lowercase()
        val t = title.lowercase()
        return when {
            "draft" in s || "draft guidance" in t || "(step 2)" in t || "consultation" in t -> "Draft"
            "final" in s || "final guidance" in t || "finalizes" in t -> "Final"
            else -> "Update"
        }
    }

    private val FDA_ADCOM_DASH = Regex("""-\s*(\d{1,2}/\d{1,2}/\d{4})\s*$""")
    private val LEADING_MONTH_DATE = Regex("""^([A-Z][a-z]+\s+\d{1,2},\s+\d{4})\s*\|""")
    private val EMA_DAY_MONTH_YEAR = Regex("""\b(\d{1,2}\s+(?:January|February|March|April|May|June|July|August|September|October|November|December)\s+\d{4})\b""")
    private val EMA_RANGE_MONTH_YEAR = Regex("""\b(\d{1,2})-\d{1,2}\s+(January|February|March|April|May|June|July|August|September|October|November|December)\s+(\d{4})\b""")

    /** Extract meeting date millis from an FDA Advisory Committee title or EMA event title (0 if none). */
    fun extractEventDateMillis(title: String): Long {
        FDA_ADCOM_DASH.find(title)?.let { m ->
            val ms = Feeds.parseDate(m.groupValues[1])
            if (ms > 0L) return ms
        }
        LEADING_MONTH_DATE.find(title)?.let { m ->
            val ms = Feeds.parseDate(m.groupValues[1])
            if (ms > 0L) return ms
        }
        EMA_RANGE_MONTH_YEAR.find(title)?.let { m ->
            try {
                val str = "${m.groupValues[1]} ${m.groupValues[2]} ${m.groupValues[3]}"
                val d = LocalDate.parse(str, DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.US))
                return d.atStartOfDay(Feeds.IST).toInstant().toEpochMilli()
            } catch (_: Exception) {}
        }
        EMA_DAY_MONTH_YEAR.find(title)?.let { m ->
            try {
                val d = LocalDate.parse(m.groupValues[1], DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.US))
                return d.atStartOfDay(Feeds.IST).toInstant().toEpochMilli()
            } catch (_: Exception) {}
        }
        return 0L
    }

    /** Export impact checklists as RFC 4180 CSV. */
    fun exportChecklistsCsv(checklists: List<ImpactChecklist>): String {
        val sb = StringBuilder()
        sb.append("Title,Agency,Applies To Us,Change Control Needed,Submission Needed,Notes,Source URL,Updated (IST)\n")
        for (c in checklists.sortedByDescending { it.updatedAtMillis }) {
            sb.append(csvCell(c.title)).append(',')
            sb.append(csvCell(c.agency)).append(',')
            sb.append(csvCell(c.appliesToUs)).append(',')
            sb.append(if (c.changeControlNeeded) "Yes" else "No").append(',')
            sb.append(if (c.submissionNeeded) "Yes" else "No").append(',')
            sb.append(csvCell(c.notes)).append(',')
            sb.append(csvCell(c.url)).append(',')
            sb.append(csvCell(if (c.updatedAtMillis > 0L) Feeds.formatIst(c.updatedAtMillis) else ""))
            sb.append('\n')
        }
        return sb.toString()
    }

    private fun csvCell(raw: String): String {
        val needsQuotes = raw.contains(',') || raw.contains('"') || raw.contains('\n') || raw.contains('\r')
        return if (needsQuotes) "\"" + raw.replace("\"", "\"\"") + "\"" else raw
    }
}
