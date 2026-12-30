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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
    newIds: Set<String>,
    savedCount: Int,
    watchlistCount: Int,
    checklistCount: Int,
    isAdmin: Boolean,
    pendingCount: Int,
    loading: Boolean,
    status: String,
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
) {
    val colors = MaterialTheme.colorScheme
    val sem = LocalRegColors.current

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
        Feeds.AGENCIES.map { ag -> ag to items.count { it.agency == ag } }.filter { it.second > 0 }
    }
    val alerts = remember(items) {
        items.filter { it.priority == Priority.CRITICAL || it.priority == Priority.IMPORTANT }
            .sortedWith(compareByDescending<NewsItem> { it.priority.rank }.thenByDescending { it.publishedMillis })
            .take(4)
    }
    val latest = remember(items) { items.take(5) }
    val recentGuidances = remember(guidances) { guidances.take(5) }

    PullToRefreshBox(isRefreshing = loading, onRefresh = onRefresh, modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = RegSpacing.lg, vertical = RegSpacing.md),
            verticalArrangement = Arrangement.spacedBy(RegSpacing.md),
        ) {
            // 1. Compact welcome
            item(key = "welcome", contentType = "welcome") {
                Column(verticalArrangement = Arrangement.spacedBy(RegSpacing.xs)) {
                    Text(
                        "$greeting, $displayName",
                        style = MaterialTheme.typography.headlineSmall,
                        color = colors.onBackground
                    )
                    Text(
                        status.ifBlank { "Global pharmaceutical regulatory intelligence" },
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // 2. Global summary metrics
            item(key = "summary", contentType = "summary") {
                Column(verticalArrangement = Arrangement.spacedBy(RegSpacing.sm)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(RegSpacing.sm)) {
                        MetricTile(
                            label = "New today",
                            value = todayCount.toString(),
                            accent = sem.accent,
                            modifier = Modifier.weight(1f),
                            onClick = onOpenFeed
                        )
                        MetricTile(
                            label = "Critical",
                            value = criticalCount.toString(),
                            accent = sem.critical,
                            modifier = Modifier.weight(1f),
                            onClick = onOpenFeed
                        )
                        MetricTile(
                            label = "Important",
                            value = importantCount.toString(),
                            accent = sem.important,
                            modifier = Modifier.weight(1f),
                            onClick = onOpenFeed
                        )
                    }
                    if (agencyCounts.isNotEmpty()) {
                        Row(
                            Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(RegSpacing.sm)
                        ) {
                            for ((ag, cnt) in agencyCounts) {
                                Surface(
                                    color = colors.surface,
                                    shape = RoundedCornerShape(RegRadius.chip),
                                    border = regBorder(),
                                    modifier = Modifier.clip(RoundedCornerShape(RegRadius.chip)).clickable { onOpenFeedWithAgency(ag) }
                                ) {
                                    Row(
                                        Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(ag, style = MaterialTheme.typography.labelMedium, color = colors.onSurface)
                                        Text("$cnt", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = sem.accent)
                                    }
                                }
                            }
                            if (newIds.isNotEmpty()) {
                                Surface(
                                    color = sem.positiveContainer,
                                    shape = RoundedCornerShape(RegRadius.chip),
                                ) {
                                    Text(
                                        "+${newIds.size} new",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = sem.positive,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 3. Quick access modules
            item(key = "quick_access", contentType = "quick_access") {
                Column(verticalArrangement = Arrangement.spacedBy(RegSpacing.sm)) {
                    SectionHeader("Quick access")
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(RegSpacing.sm)
                    ) {
                        QuickChip("Weekly report", onOpenWeeklyReport)
                        QuickChip("Saved ($savedCount)") { onOpenMoreSection("Saved") }
                        QuickChip("Watchlist ($watchlistCount)") { onOpenMoreSection("Watchlist") }
                        QuickChip("Warning Letters", onOpenWarningLetters)
                        QuickChip("Guidances (${guidances.size})", onOpenGuidances)
                        QuickChip("Calendar", onOpenCalendar)
                        QuickChip("Glossary") { onOpenMoreSection("Glossary") }
                        QuickChip("Checklists ($checklistCount)") { onOpenMoreSection("Checklists") }
                        if (isAdmin) {
                            QuickChip(if (pendingCount > 0) "Admin ($pendingCount pending)" else "Admin", onOpenAdmin)
                        }
                    }
                }
            }

            if (loading && items.isEmpty()) {
                items(3, key = { "home_skel_$it" }, contentType = { "skeleton" }) {
                    SkeletonCard()
                }
            } else {
                // 4. Important regulatory alerts
                if (alerts.isNotEmpty()) {
                    item(key = "hdr_alerts", contentType = "section_header") {
                        SectionHeader("Important alerts", actionLabel = "View feed", onAction = onOpenFeed)
                    }
                    items(alerts, key = { "alert_${it.id}" }, contentType = { "compact_item" }) { item ->
                        CompactUpdateRow(item = item, onClick = { onOpenItem(item) })
                    }
                }

                // 5. Latest updates (5)
                if (latest.isNotEmpty()) {
                    item(key = "hdr_latest", contentType = "section_header") {
                        SectionHeader("Latest updates", actionLabel = "See all", onAction = onOpenFeed)
                    }
                    items(latest, key = { "latest_${it.id}" }, contentType = { "compact_item" }) { item ->
                        CompactUpdateRow(item = item, onClick = { onOpenItem(item) })
                    }
                }

                // 6. Recently published guidelines (5)
                if (recentGuidances.isNotEmpty()) {
                    item(key = "hdr_guidances", contentType = "section_header") {
                        SectionHeader("Recently published guidelines", actionLabel = "Library", onAction = onOpenGuidances)
                    }
                    items(recentGuidances, key = { "guid_${it.id}" }, contentType = { "guidance_row" }) { g ->
                        Surface(
                            color = colors.surface,
                            shape = RoundedCornerShape(RegRadius.card),
                            border = regBorder(),
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(RegRadius.card)).clickable { onOpenGuidanceUrl(g.url) }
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
        modifier = modifier.clip(RoundedCornerShape(RegRadius.card)).clickable(onClick = onClick)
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
                    .padding(horizontal = 8.dp, vertical = 6.dp)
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
        modifier = Modifier.clip(RoundedCornerShape(RegRadius.chip)).clickable(onClick = onClick)
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = colors.onSurface,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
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
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(RegRadius.card)).clickable(onClick = onClick)
    ) {
        Column(Modifier.padding(RegSpacing.md), verticalArrangement = Arrangement.spacedBy(RegSpacing.xs)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AgencyBadge(item.agency)
                PriorityBadge(item.priority)
                Text(
                    item.category,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(Feeds.formatIst(item.publishedMillis), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
            }
            Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis, color = colors.onSurface)
        }
    }
}
