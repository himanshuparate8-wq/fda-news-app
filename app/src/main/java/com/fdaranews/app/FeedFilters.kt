package com.fdaranews.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

enum class DateRangeFilter(val label: String, val days: Int?) {
    ANY("Any date", null),
    DAY_1("Last 24h", 1),
    DAYS_7("Last 7 days", 7),
    DAYS_30("Last 30 days", 30),
    DAYS_90("Last 90 days", 90),
}

@Immutable
data class FeedFilterState(
    val agency: String? = null,
    val country: String? = null,
    val dateRange: DateRangeFilter = DateRangeFilter.ANY,
    val topic: String? = null,
    val category: String? = null,
    val priority: Priority? = null,
) {
    fun activeCount(): Int =
        (if (agency != null) 1 else 0) +
            (if (country != null) 1 else 0) +
            (if (dateRange != DateRangeFilter.ANY) 1 else 0) +
            (if (topic != null) 1 else 0) +
            (if (category != null) 1 else 0) +
            (if (priority != null) 1 else 0)

    fun matches(item: NewsItem, nowMillis: Long = System.currentTimeMillis()): Boolean {
        if (agency != null && item.agency != agency) return false
        if (country != null && Feeds.countryForAgency(item.agency) != country) return false
        if (category != null && item.category != category) return false
        if (topic != null && topic !in item.tags) return false
        if (priority != null && item.priority != priority) return false
        val days = dateRange.days
        if (days != null) {
            if (item.publishedMillis <= 0L) return false
            val cutoff = nowMillis - days.toLong() * 24L * 60L * 60L * 1000L
            if (item.publishedMillis < cutoff) return false
        }
        return true
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FeedFilterDialog(
    initial: FeedFilterState,
    onApply: (FeedFilterState) -> Unit,
    onDismiss: () -> Unit,
) {
    var draft by remember(initial) { mutableStateOf(initial) }
    val countries = remember { Feeds.AGENCY_COUNTRIES.values.distinct() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Filter regulatory updates") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(RegSpacing.md),
            ) {
                FilterSection("Agency") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        FilterChip(
                            selected = draft.agency == null,
                            onClick = { draft = draft.copy(agency = null) },
                            label = { Text("All") },
                            shape = RoundedCornerShape(RegRadius.chip),
                        )
                        for (ag in Feeds.AGENCIES) {
                            FilterChip(
                                selected = draft.agency == ag,
                                onClick = { draft = draft.copy(agency = if (draft.agency == ag) null else ag) },
                                label = { Text(ag) },
                                shape = RoundedCornerShape(RegRadius.chip),
                            )
                        }
                    }
                }

                FilterSection("Country / Region") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        FilterChip(
                            selected = draft.country == null,
                            onClick = { draft = draft.copy(country = null) },
                            label = { Text("All") },
                            shape = RoundedCornerShape(RegRadius.chip),
                        )
                        for (c in countries) {
                            FilterChip(
                                selected = draft.country == c,
                                onClick = { draft = draft.copy(country = if (draft.country == c) null else c) },
                                label = { Text(c) },
                                shape = RoundedCornerShape(RegRadius.chip),
                            )
                        }
                    }
                }

                FilterSection("Publication date") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (dr in DateRangeFilter.entries) {
                            FilterChip(
                                selected = draft.dateRange == dr,
                                onClick = { draft = draft.copy(dateRange = dr) },
                                label = { Text(dr.label) },
                                shape = RoundedCornerShape(RegRadius.chip),
                            )
                        }
                    }
                }

                FilterSection("Priority") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        FilterChip(
                            selected = draft.priority == null,
                            onClick = { draft = draft.copy(priority = null) },
                            label = { Text("All") },
                            shape = RoundedCornerShape(RegRadius.chip),
                        )
                        for (p in Priority.entries) {
                            FilterChip(
                                selected = draft.priority == p,
                                onClick = { draft = draft.copy(priority = if (draft.priority == p) null else p) },
                                label = { Text(p.label) },
                                shape = RoundedCornerShape(RegRadius.chip),
                            )
                        }
                    }
                }

                FilterSection("Document category") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        FilterChip(
                            selected = draft.category == null,
                            onClick = { draft = draft.copy(category = null) },
                            label = { Text("All") },
                            shape = RoundedCornerShape(RegRadius.chip),
                        )
                        for (cat in Categories.ALL) {
                            FilterChip(
                                selected = draft.category == cat,
                                onClick = { draft = draft.copy(category = if (draft.category == cat) null else cat) },
                                label = { Text(cat) },
                                shape = RoundedCornerShape(RegRadius.chip),
                            )
                        }
                    }
                }

                FilterSection("Regulatory topic") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        FilterChip(
                            selected = draft.topic == null,
                            onClick = { draft = draft.copy(topic = null) },
                            label = { Text("All") },
                            shape = RoundedCornerShape(RegRadius.chip),
                        )
                        for (t in TopicsAndWatch.ALL_TOPICS) {
                            FilterChip(
                                selected = draft.topic == t,
                                onClick = { draft = draft.copy(topic = if (draft.topic == t) null else t) },
                                label = { Text(t) },
                                shape = RoundedCornerShape(RegRadius.chip),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onApply(draft) },
                shape = RoundedCornerShape(RegRadius.button),
            ) { Text("Apply") }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = { draft = FeedFilterState() }) { Text("Clear all") }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

@Composable
private fun FilterSection(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
        content()
    }
}
