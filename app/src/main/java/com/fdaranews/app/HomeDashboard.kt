package com.fdaranews.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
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
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeDashboard(
    listState: LazyListState,
    userName: String,
    items: List<NewsItem>,
    guidances: List<GuidanceItem>,
    upcomingEvents: List<CalendarEvent> = emptyList(),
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
    onOpenSearch: () -> Unit = {},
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
    onOpenChangeControl: () -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val sem = LocalRegColors.current
    var showCustomise by remember { mutableStateOf(false) }

    val nowIst = remember { ZonedDateTime.now(Feeds.IST) }
    val greeting = remember(nowIst) {
        when {
            nowIst.hour < 12 -> "Good morning"
            nowIst.hour < 17 -> "Good afternoon"
            else -> "Good evening"
        }
    }
    val todayFormatted = remember(nowIst) {
        nowIst.format(DateTimeFormatter.ofPattern("EEEE, dd MMM yyyy", Locale.US))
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
    val criticalAlerts = remember(items) {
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
    val calendarPreview = remember(upcomingEvents) { upcomingEvents.take(3) }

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
            // (2) Greeting + current date + Customise control
            item(key = "welcome", contentType = "welcome") {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            "$greeting, $displayName",
                            style = MaterialTheme.typography.headlineSmall,
                            color = colors.onBackground,
                        )
                        Text(
                            todayFormatted + if (status.isNotBlank()) " · " + status.substringAfter("· ").trim() else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    TextButton(onClick = { showCustomise = true }) {
                        Text("Customise", style = MaterialTheme.typography.labelLarge, color = sem.accent)
                    }
                }
            }

            // (3) Compact search bar on Home
            item(key = "home_search", contentType = "search") {
                Surface(
                    color = colors.surface,
                    shape = RoundedCornerShape(RegRadius.card),
                    border = regBorder(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = RegSpacing.minTouchTarget)
                        .clip(RoundedCornerShape(RegRadius.card))
                        .clickable(onClick = onOpenSearch),
                ) {
                    Row(
                        Modifier.padding(horizontal = RegSpacing.md, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(RegSpacing.sm),
                    ) {
                        Icon(Icons.Outlined.Search, contentDescription = "Search regulatory updates", tint = colors.onSurfaceVariant, modifier = Modifier.size(18.dp))
                        Text("Search FDA, EMA, MHRA, ICH, PMDA, topics…", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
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
                                Text("$pendingCount access request(s) pending", style = MaterialTheme.typography.titleSmall, color = sem.important)
                                Text("Tap to review in Admin console", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                            }
                            Text("Review", style = MaterialTheme.typography.labelLarge, color = sem.accent)
                        }
                    }
                }
            }

            // (4) Compact intelligence summary strip (single surface, hairline vertical dividers)
            item(key = "metrics", contentType = "metrics") {
                Surface(
                    color = colors.surface,
                    shape = RoundedCornerShape(RegRadius.card),
                    border = regBorder(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = RegSpacing.md),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SummaryStat("Today", todayCount.toString(), sem.accent, Modifier.weight(1f), onOpenFeed)
                        VerticalDivider(Modifier.height(28.dp), thickness = 1.dp, color = sem.border)
                        SummaryStat("Critical", criticalCount.toString(), sem.critical, Modifier.weight(1f), onOpenFeed)
                        VerticalDivider(Modifier.height(28.dp), thickness = 1.dp, color = sem.border)
                        SummaryStat("Important", importantCount.toString(), sem.important, Modifier.weight(1f), onOpenFeed)
                    }
                }
            }

            // Compact quick actions strip
            item(key = "quick_actions", contentType = "chips") {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(RegSpacing.sm),
                ) {
                    QuickChip("Saved ($savedCount)") { onOpenMoreSection("Saved") }
                    QuickChip("Watchlist ($watchlistCount)") { onOpenMoreSection("Watchlist") }
                    QuickChip("Warning Letters") { onOpenWarningLetters() }
                    QuickChip("Weekly PDF") { onOpenWeeklyReport() }
                    QuickChip("Checklists ($checklistCount)") { onOpenMoreSection("Checklists") }
                    QuickChip("Glossary") { onOpenMoreSection("Glossary") }
                }
            }

            if (loading && items.isEmpty()) {
                item(key = "home_skel") { RegSkeletonList(count = 4) }
            } else {
                for (pref in sectionPrefs) {
                    if (!pref.visible) continue
                    when (pref.section) {
                        DashboardSection.LATEST -> {
                            if (latest.isNotEmpty()) {
                                item(key = "hdr_latest", contentType = "section_header") {
                                    SectionHeader("Latest updates", actionLabel = "See all", onAction = onOpenFeed)
                                }
                                itemsIndexed(latest, key = { _, it -> "latest_${it.id}" }, contentType = { _, _ -> "editorial_row" }) { idx, item ->
                                    EditorialUpdateRow(item = item, showDivider = idx > 0, onClick = { onOpenItem(item) })
                                }
                            }
                        }

                        DashboardSection.PRIORITY_ALERTS -> {
                            if (criticalAlerts.isNotEmpty()) {
                                item(key = "hdr_alerts", contentType = "section_header") {
                                    SectionHeader("Critical alerts", actionLabel = "View feed", onAction = onOpenFeed)
                                }
                                itemsIndexed(criticalAlerts, key = { _, it -> "alert_${it.id}" }, contentType = { _, _ -> "editorial_row" }) { idx, item ->
                                    EditorialUpdateRow(item = item, showDivider = idx > 0, onClick = { onOpenItem(item) })
                                }
                            }
                        }

                        DashboardSection.AGENCY_UPDATES -> {
                            item(key = "hdr_agencies", contentType = "section_header") {
                                SectionHeader("Agency shortcuts", actionLabel = "All feeds", onAction = onOpenFeed)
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

                        DashboardSection.CALENDAR_PREVIEW -> {
                            run {
                                item(key = "hdr_calendar", contentType = "section_header") {
                                    SectionHeader("Regulatory calendar", actionLabel = "View calendar", onAction = onOpenCalendar)
                                }
                                if (calendarPreview.isEmpty()) {
                                    item(key = "calendar_empty", contentType = "calendar_preview") {
                                        Text(
                                            "No upcoming events loaded. Tap View calendar to open the full calendar or add a reminder.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.onSurfaceVariant,
                                            modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenCalendar).padding(vertical = RegSpacing.xs),
                                        )
                                    }
                                }
                                if (calendarPreview.isNotEmpty()) item(key = "calendar_box", contentType = "calendar_preview") {
                                    Surface(color = colors.surface, shape = RoundedCornerShape(RegRadius.card), border = regBorder(), modifier = Modifier.fillMaxWidth()) {
                                        Column(Modifier.padding(horizontal = RegSpacing.md, vertical = RegSpacing.xs)) {
                                            calendarPreview.forEachIndexed { idx, ev ->
                                                if (idx > 0) HorizontalDivider(thickness = 1.dp, color = sem.border)
                                                Row(
                                                    Modifier.fillMaxWidth().clickable(onClick = onOpenCalendar).padding(vertical = RegSpacing.sm),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(RegSpacing.sm),
                                                ) {
                                                    AgencyBadge(ev.agency)
                                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                        Text(ev.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                        Text("${ev.type} · ${Feeds.formatIst(ev.dateMillis)}", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        DashboardSection.ASSISTANT -> {
                            item(key = "sec_assistant", contentType = "assistant_card") {
                                Surface(
                                    color = colors.surface,
                                    shape = RoundedCornerShape(RegRadius.card),
                                    border = regBorder(),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(Modifier.padding(RegSpacing.md), verticalArrangement = Arrangement.spacedBy(RegSpacing.sm)) {
                                        Text("On-device Regulatory Tools", style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
                                        Text(
                                            "Extract key sentences from official text, search DOCX/TXT files, or compare document versions — no external AI key required.",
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
                                        OutlinedButton(
                                            onClick = onOpenChangeControl,
                                            shape = RoundedCornerShape(RegRadius.button),
                                            modifier = Modifier.fillMaxWidth().heightIn(min = RegSpacing.minTouchTarget),
                                        ) { Text("Change Control Assessment (US / EU / CA)", style = MaterialTheme.typography.labelLarge) }
                                    }
                                }
                            }
                        }

                        DashboardSection.IMPORTANT -> {
                            if (importantAnnouncements.isNotEmpty()) {
                                item(key = "hdr_important", contentType = "section_header") {
                                    SectionHeader("Important announcements", actionLabel = "View feed", onAction = onOpenFeed)
                                }
                                itemsIndexed(importantAnnouncements, key = { _, it -> "imp_${it.id}" }, contentType = { _, _ -> "editorial_row" }) { idx, item ->
                                    EditorialUpdateRow(item = item, showDivider = idx > 0, onClick = { onOpenItem(item) })
                                }
                            }
                        }

                        DashboardSection.GUIDELINES -> {
                            if (recentGuidances.isNotEmpty()) {
                                item(key = "hdr_guidances", contentType = "section_header") {
                                    SectionHeader("Recently published guidelines", actionLabel = "Library", onAction = onOpenGuidances)
                                }
                                itemsIndexed(recentGuidances, key = { _, g -> "guid_${g.id}" }, contentType = { _, _ -> "guidance_row" }) { idx, g ->
                                    Column(
                                        Modifier.fillMaxWidth().clickable { onOpenGuidanceUrl(g.url) }.padding(vertical = RegSpacing.xs)
                                    ) {
                                        if (idx > 0) {
                                            HorizontalDivider(thickness = 1.dp, color = sem.border)
                                            Spacer(Modifier.height(RegSpacing.sm))
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(RegSpacing.sm)) {
                                            AgencyBadge(g.agency)
                                            val (sBg, sFg) = when (g.status) {
                                                "Final" -> sem.positiveContainer to sem.positive
                                                "Draft" -> sem.importantContainer to sem.important
                                                else -> sem.accentContainer to sem.accent
                                            }
                                            Box(Modifier.clip(RoundedCornerShape(6.dp)).background(sBg).padding(horizontal = 6.dp, vertical = 2.dp)) {
                                                Text(g.status, style = MaterialTheme.typography.labelSmall, color = sFg)
                                            }
                                            Spacer(Modifier.weight(1f))
                                            Text(Feeds.formatIst(g.issueDateMillis), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                                        }
                                        Spacer(Modifier.height(4.dp))
                                        Text(g.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }

                        DashboardSection.BOOKMARKS -> {
                            if (bookmarkedPreview.isNotEmpty()) {
                                item(key = "hdr_bookmarks", contentType = "section_header") {
                                    SectionHeader("Bookmarked updates", actionLabel = "Saved", onAction = { onOpenMoreSection("Saved") })
                                }
                                itemsIndexed(bookmarkedPreview, key = { _, it -> "bm_${it.id}" }, contentType = { _, _ -> "editorial_row" }) { idx, item ->
                                    EditorialUpdateRow(item = item, showDivider = idx > 0, onClick = { onOpenItem(item) })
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
private fun SummaryStat(
    label: String,
    value: String,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Column(
        modifier = modifier.clickable(onClick = onClick).padding(horizontal = RegSpacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(value, style = MaterialTheme.typography.titleLarge, color = accent, fontWeight = FontWeight.SemiBold)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun SectionHeader(title: String, actionLabel: String? = null, onAction: (() -> Unit)? = null) {
    val colors = MaterialTheme.colorScheme
    val sem = LocalRegColors.current
    Row(Modifier.fillMaxWidth().padding(top = RegSpacing.sm), verticalAlignment = Alignment.CenterVertically) {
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
            style = MaterialTheme.typography.labelMedium,
            color = colors.onSurface,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
        )
    }
}

@Composable
private fun EditorialUpdateRow(item: NewsItem, showDivider: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val sem = LocalRegColors.current
    val readTime = remember(item.id) { estimatedReadingTime(item.title, item.summary, item.snippet) }
    Column(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
    ) {
        if (showDivider) {
            HorizontalDivider(thickness = 1.dp, color = sem.border)
        }
        Column(Modifier.padding(vertical = RegSpacing.sm), verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
                Text(
                    Feeds.formatIst(item.publishedMillis) + (if (readTime != null) " · $readTime" else ""),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                )
            }
            Text(
                item.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                color = colors.onSurface,
            )
        }
    }
}
