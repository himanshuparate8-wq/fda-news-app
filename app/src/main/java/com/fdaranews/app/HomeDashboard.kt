package com.fdaranews.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.ZonedDateTime

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeDashboard(
    listState: LazyListState,
    userName: String,
    items: List<NewsItem>,
    guidances: List<GuidanceItem>,
    savedItems: List<NewsItem> = emptyList(),
    errors: List<String> = emptyList(),
    newIds: Set<String>,
    savedCount: Int,
    watchlistCount: Int,
    checklistCount: Int,
    isAdmin: Boolean,
    pendingCount: Int,
    loading: Boolean,
    status: String,
    sectionPrefs: List<DashboardSectionPref> = DashboardConfigCodec.defaultPrefs(),
    onSaveSectionPrefs: (List<DashboardSectionPref>) -> Unit = {},
    onRefresh: () -> Unit,
    onOpenItem: (NewsItem) -> Unit,
    onOpenGuidanceUrl: (String) -> Unit,
    onOpenFeed: () -> Unit,
    onOpenFeedWithAgency: (String) -> Unit,
    onOpenWarningLetters: () -> Unit,
    onOpenGuidances: () -> Unit,
    onOpenCalendar: () -> Unit,
    onOpenMoreSection: (String) -> Unit,
    onOpenAdmin: () -> Unit,
    onOpenWeeklyReport: () -> Unit = {},
    onOpenAssistant: () -> Unit = {},
    onOpenCompare: () -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val sem = LocalRegColors.current
    var showCustomise by remember { mutableStateOf(false) }

    val greeting = remember {
        val h = ZonedDateTime.now(Feeds.IST).hour
        when {
            h < 12 -> "Good morning"
            h < 17 -> "Good afternoon"
            else -> "Good evening"
        }
    }
    val displayName = remember(userName) {
        userName.trim().substringBefore(" ").ifBlank { "there" }
    }

    val today = remember { LocalDate.now(Feeds.IST) }
    val todayCount = remember(items, today) {
        items.count { it.publishedMillis > 0L && Instant.ofEpochMilli(it.publishedMillis).atZone(Feeds.IST).toLocalDate() == today }
    }
    val criticalCount = remember(items) { items.count { it.priority == Priority.CRITICAL } }
    val importantCount = remember(items) { items.count { it.priority == Priority.IMPORTANT } }
    val agencyCounts = remember(items) {
        Feeds.AGENCIES.map { ag -> ag to items.count { it.agency == ag } }
    }
    val tgaUnavailable = remember(items, errors) {
        items.none { it.agency == "TGA" } && errors.any { it.startsWith("TGA", ignoreCase = true) }
    }
    val priorityAlerts = remember(items) {
        val crit = items.filter { it.priority == Priority.CRITICAL }.take(4)
        if (crit.isNotEmpty()) crit
        else items.filter { it.priority == Priority.IMPORTANT }.take(4)
    }
    val importantAnnouncements = remember(items) {
        items.filter { it.priority == Priority.IMPORTANT }.take(4)
    }
    val latest = remember(items) { items.take(5) }
    val recentGuidances = remember(guidances) { guidances.take(5) }
    val bookmarkedPreview = remember(savedItems) { savedItems.take(4) }

    if (showCustomise) {
        DashboardCustomiseDialog(
            current = sectionPrefs,
            onSave = { updated ->
                onSaveSectionPrefs(updated)
                showCustomise = false
            },
            onDismiss = { showCustomise = false },
        )
    }

    PullToRefreshBox(isRefreshing = loading, onRefresh = onRefresh, modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = RegSpacing.lg, vertical = RegSpacing.md),
            verticalArrangement = Arrangement.spacedBy(RegSpacing.md),
        ) {
            // 1. Compact welcome + Customise button
            item(key = "welcome", contentType = "welcome") {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            "$greeting, $displayName",
                            style = MaterialTheme.typography.headlineSmall,
                            color = colors.onBackground,
                        )
                        if (status.isNotBlank()) {
                            Text(status, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                        }
                    }
                    OutlinedButton(
                        onClick = { showCustomise = true },
                        shape = RoundedCornerShape(RegRadius.button),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    ) { Text("Customise", style = MaterialTheme.typography.labelMedium) }
                }
            }

            if (isAdmin && pendingCount > 0) {
                item(key = "admin_banner", contentType = "banner") {
                    Surface(
                        color = sem.importantContainer,
                        shape = RoundedCornerShape(RegRadius.card),
                        border = regBorder(),
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(RegRadius.card)).clickable(onClick = onOpenAdmin),
                    ) {
                        Row(
                            Modifier.padding(RegSpacing.md),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "$pendingCount access request(s) pending",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = sem.important,
                                )
                                Text("Tap to review in Admin console", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                            }
                            Text("Review", style = MaterialTheme.typography.labelLarge, color = sem.accent)
                        }
                    }
                }
            }

            // 2. Summary metrics
            item(key = "metrics", contentType = "metrics") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(RegSpacing.sm)) {
                    MetricTile("Today", todayCount.toString(), sem.accent, Modifier.weight(1f), onOpenFeed)
                    MetricTile("Critical", criticalCount.toString(), sem.critical, Modifier.weight(1f), onOpenFeed)
                    MetricTile("Important", importantCount.toString(), sem.important, Modifier.weight(1f), onOpenFeed)
                }
            }

            // 3. Quick actions row
            item(key = "quick_actions", contentType = "chips") {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(RegSpacing.sm),
                ) {
                    QuickChip("Saved ($savedCount)") { onOpenMoreSection("Saved") }
                    QuickChip("Watchlist ($watchlistCount)") { onOpenMoreSection("Watchlist") }
                    QuickChip("Warning Letters") { onOpenWarningLetters() }
                    QuickChip("Weekly PDF") { onOpenWeeklyReport() }
                    QuickChip("Glossary") { onOpenMoreSection("Glossary") }
                    QuickChip("Checklists ($checklistCount)") { onOpenMoreSection("Checklists") }
                    QuickChip("Calendar") { onOpenCalendar() }
                }
            }

            if (loading && items.isEmpty()) {
                items(3, key = { "home_skel_$it" }, contentType = { "skeleton" }) {
                    SkeletonCard()
                }
            } else {
                for (pref in sectionPrefs) {
                    if (!pref.visible) continue
                    when (pref.section) {
                        DashboardSection.ASSISTANT -> {
                            item(key = "sec_assistant", contentType = "assistant_card") {
                                Surface(
                                    color = colors.surface,
                                    shape = RoundedCornerShape(RegRadius.card),
                                    border = regBorder(),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(Modifier.padding(RegSpacing.md), verticalArrangement = Arrangement.spacedBy(RegSpacing.sm)) {
                                        Text("Regulatory Intelligence Tools", style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
                                        Text(
                                            "On-device tools — no external AI key required. Summaries extract directly from official text; templates are clearly labelled.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.onSurfaceVariant,
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(RegSpacing.sm)) {
                                            Button(
                                                onClick = onOpenAssistant,
                                                shape = RoundedCornerShape(RegRadius.button),
                                                modifier = Modifier.weight(1f),
                                            ) { Text("Assistant", style = MaterialTheme.typography.labelLarge) }
                                            OutlinedButton(
                                                onClick = onOpenCompare,
                                                shape = RoundedCornerShape(RegRadius.button),
                                                modifier = Modifier.weight(1f),
                                            ) { Text("Compare docs", style = MaterialTheme.typography.labelLarge) }
                                        }
                                    }
                                }
                            }
                        }

                        DashboardSection.AGENCY_UPDATES -> {
                            item(key = "hdr_agencies", contentType = "section_header") {
                                SectionHeader("Agency-wise updates", actionLabel = "All feeds", onAction = onOpenFeed)
                            }
                            item(key = "agency_row", contentType = "chips") {
                                Row(
                                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(RegSpacing.sm),
                                ) {
                                    for ((ag, cnt) in agencyCounts) {
                                        val label = if (ag == "TGA" && tgaUnavailable) "TGA · Unavailable" else "$ag ($cnt)"
                                        QuickChip(label) { onOpenFeedWithAgency(ag) }
                                    }
                                }
                            }
                        }

                        DashboardSection.PRIORITY_ALERTS -> {
                            if (priorityAlerts.isNotEmpty()) {
                                item(key = "hdr_alerts", contentType = "section_header") {
                                    SectionHeader("Priority alerts", actionLabel = "View feed", onAction = onOpenFeed)
                                }
                                items(priorityAlerts, key = { "alert_${it.id}" }, contentType = { "compact_item" }) { item ->
                                    CompactUpdateRow(item = item, onClick = { onOpenItem(item) })
                                }
                            }
                        }

                        DashboardSection.IMPORTANT -> {
                            if (importantAnnouncements.isNotEmpty()) {
                                item(key = "hdr_important", contentType = "section_header") {
                                    SectionHeader("Important announcements", actionLabel = "View feed", onAction = onOpenFeed)
                                }
                                items(importantAnnouncements, key = { "imp_${it.id}" }, contentType = { "compact_item" }) { item ->
                                    CompactUpdateRow(item = item, onClick = { onOpenItem(item) })
                                }
                            }
                        }

                        DashboardSection.LATEST -> {
                            if (latest.isNotEmpty()) {
                                item(key = "hdr_latest", contentType = "section_header") {
                                    SectionHeader("Latest regulatory intelligence", actionLabel = "See all", onAction = onOpenFeed)
                                }
                                items(latest, key = { "latest_${it.id}" }, contentType = { "compact_item" }) { item ->
                                    CompactUpdateRow(item = item, onClick = { onOpenItem(item) })
                                }
                            }
                        }

                        DashboardSection.GUIDELINES -> {
                            if (recentGuidances.isNotEmpty()) {
                                item(key = "hdr_guidances", contentType = "section_header") {
                                    SectionHeader("Recently published guidelines", actionLabel = "Library", onAction = onOpenGuidances)
                                }
                                items(recentGuidances, key = { "guid_${it.id}" }, contentType = { "guidance_row" }) { g ->
                                    Surface(
                                        color = colors.surface,
                                        shape = RoundedCornerShape(RegRadius.card),
                                        border = regBorder(),
                                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(RegRadius.card)).clickable { onOpenGuidanceUrl(g.url) },
                                    ) {
                                        Column(Modifier.padding(RegSpacing.md), verticalArrangement = Arrangement.spacedBy(RegSpacing.xs)) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(RegSpacing.sm)) {
                                                AgencyBadge(g.agency)
                                                val (sBg, sFg) = when (g.status) {
                                                    "Final" -> sem.positiveContainer to sem.positive
                                                    "Draft" -> sem.importantContainer to sem.important
                                                    else -> sem.infoContainer to sem.info
                                                }
                                                Box(Modifier.clip(RoundedCornerShape(RegRadius.chip)).background(sBg).padding(horizontal = 6.dp, vertical = 2.dp)) {
                                                    Text(g.status, style = MaterialTheme.typography.labelSmall, color = sFg)
                                                }
                                                Spacer(Modifier.weight(1f))
                                                Text(Feeds.formatIst(g.issueDateMillis), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                                            }
                                            Text(g.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                            }
                        }

                        DashboardSection.BOOKMARKS -> {
                            if (bookmarkedPreview.isNotEmpty()) {
                                item(key = "hdr_bookmarks", contentType = "section_header") {
                                    SectionHeader("Bookmarked updates", actionLabel = "Saved", onAction = { onOpenMoreSection("Saved") })
                                }
                                items(bookmarkedPreview, key = { "bm_${it.id}" }, contentType = { "compact_item" }) { item ->
                                    CompactUpdateRow(item = item, onClick = { onOpenItem(item) })
                                }
                            }
                        }
                    }
                }
            }

            item(key = "home_footer", contentType = "footer") {
                Spacer(Modifier.height(RegSpacing.lg))
            }
        }
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        color = colors.surface,
        shape = RoundedCornerShape(RegRadius.card),
        border = regBorder(),
        modifier = modifier.clip(RoundedCornerShape(RegRadius.card)).clickable(onClick = onClick),
    ) {
        Column(Modifier.padding(RegSpacing.md), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(value, style = MaterialTheme.typography.headlineSmall, color = accent, fontWeight = FontWeight.SemiBold)
            Text(label, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun SectionHeader(title: String, actionLabel: String? = null, onAction: (() -> Unit)? = null) {
    val colors = MaterialTheme.colorScheme
    val sem = LocalRegColors.current
    Row(Modifier.fillMaxWidth().padding(top = RegSpacing.xs), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleLarge, color = colors.onBackground, modifier = Modifier.weight(1f))
        if (actionLabel != null && onAction != null) {
            Text(
                actionLabel,
                style = MaterialTheme.typography.labelLarge,
                color = sem.accent,
                modifier = Modifier
                    .clip(RoundedCornerShape(RegRadius.chip))
                    .clickable(onClick = onAction)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun QuickChip(label: String, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        color = colors.surface,
        shape = RoundedCornerShape(RegRadius.chip),
        border = regBorder(),
        modifier = Modifier.clip(RoundedCornerShape(RegRadius.chip)).clickable(onClick = onClick),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = colors.onSurface,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        )
    }
}

@Composable
private fun CompactUpdateRow(item: NewsItem, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        color = colors.surface,
        shape = RoundedCornerShape(RegRadius.card),
        border = regBorder(),
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(RegRadius.card)).clickable(onClick = onClick),
    ) {
        Column(Modifier.padding(RegSpacing.md), verticalArrangement = Arrangement.spacedBy(RegSpacing.xs)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AgencyBadge(item.agency)
                PriorityBadge(item.priority)
                Text(
                    item.source.ifBlank { item.category },
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(Feeds.formatIst(item.publishedMillis), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
            }
            Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis, color = colors.onSurface)
        }
    }
}
