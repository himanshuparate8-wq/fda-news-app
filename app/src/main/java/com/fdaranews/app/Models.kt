package com.fdaranews.app

import androidx.compose.runtime.Immutable

/** Keyword-based priority level assigned in Categories.classifyPriority. */
@Immutable
enum class Priority(val label: String, val rank: Int) {
    CRITICAL("Critical", 3),
    IMPORTANT("Important", 2),
    INFO("Info", 1);

    companion object {
        fun fromName(name: String?): Priority =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: INFO
    }
}

@Immutable
data class NewsItem(
    val id: String,
    val title: String,
    val url: String,
    val source: String,
    val publishedMillis: Long,
    val snippet: String,
    val category: String,
    val summary: String = "",
    val impact: String = "",
    val agency: String = "FDA",
    val tags: List<String> = emptyList(),
    val isWarningLetter: Boolean = false,
    val warningThemes: List<String> = emptyList(),
    val priority: Priority = Priority.INFO,
)

@Immutable
data class FeedSource(
    val name: String,
    val url: String,
    val requireDrugFilter: Boolean,
    val defaultCategory: String,
    val agency: String = "FDA",
)

@Immutable
data class GuidanceItem(
    val id: String,
    val title: String,
    val url: String,
    val agency: String,
    val status: String, // "Draft", "Final", or "Update"
    val issueDateMillis: Long,
    val commentDeadlineMillis: Long = 0L,
    val topic: String = "",
)

@Immutable
data class CalendarEvent(
    val id: String,
    val title: String,
    val dateMillis: Long,
    val agency: String,
    val type: String, // "Advisory Committee", "EMA Event", "Comment Deadline", "Reminder"
    val url: String = "",
    val isReminder: Boolean = false,
)

@Immutable
data class ImpactChecklist(
    val itemId: String,
    val title: String,
    val agency: String,
    val url: String,
    val appliesToUs: String = "Unreviewed", // "Yes", "No", "Unreviewed"
    val changeControlNeeded: Boolean = false,
    val submissionNeeded: Boolean = false,
    val notes: String = "",
    val updatedAtMillis: Long = 0L,
)

@Immutable
data class GlossaryTerm(
    val term: String,
    val fullName: String,
    val definition: String,
    val category: String,
)

@Immutable
data class ArticleSection(
    val heading: String,
    val paragraphs: List<String>,
)

@Immutable
data class ArticleContent(
    val title: String,
    val paragraphs: List<String>,
    val sourceUrl: String,
    val sections: List<ArticleSection> = emptyList(),
)

@Immutable
data class FetchResult(
    val items: List<NewsItem>,
    val errors: List<String>,
    val fromCache: Boolean = false,
    val fetchedAtMillis: Long = 0L,
    val usedDigest: Boolean = false,
    val guidances: List<GuidanceItem> = emptyList(),
    val calendarEvents: List<CalendarEvent> = emptyList(),
)
