package com.fdaranews.app

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Immutable
data class ItemStat(
    val id: String,
    val title: String,
    val agency: String,
    val reads: Long,
    val saves: Long,
    val comments: Long,
    val lastAtMillis: Long,
)

@Immutable
data class DailyActiveStat(
    val day: String,
    val activeUsers: Long,
)

object UsageTracker {
    private const val PREFS = "regpulse_usage_tracker"
    private const val KEY_READS = "tracked_reads"
    private const val KEY_SAVES = "tracked_saves"
    private const val KEY_LAST_DAU = "last_dau_day"

    private fun safeDocId(raw: String): String =
        raw.replace(Regex("[^A-Za-z0-9_-]"), "_").take(80).ifEmpty { "item" }

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    suspend fun recordRead(context: Context, item: NewsItem) {
        if (AccessRepo.currentUser() == null) return
        val p = prefs(context)
        val seen = p.getStringSet(KEY_READS, emptySet())?.toMutableSet() ?: mutableSetOf()
        if (!seen.add(item.id)) return
        try {
            val data = hashMapOf<String, Any>(
                "title" to item.title.take(200),
                "agency" to item.agency.take(40),
                "reads" to FieldValue.increment(1L),
                "lastAt" to FieldValue.serverTimestamp(),
            )
            FirebaseFirestore.getInstance()
                .collection("stats")
                .document(safeDocId(item.id))
                .set(data, SetOptions.merge())
                .await()
            p.edit().putStringSet(KEY_READS, seen.toList().takeLast(500).toSet()).apply()
        } catch (_: Exception) {}
    }

    suspend fun recordSave(context: Context, item: NewsItem) {
        if (AccessRepo.currentUser() == null) return
        val p = prefs(context)
        val seen = p.getStringSet(KEY_SAVES, emptySet())?.toMutableSet() ?: mutableSetOf()
        if (!seen.add(item.id)) return
        try {
            val data = hashMapOf<String, Any>(
                "title" to item.title.take(200),
                "agency" to item.agency.take(40),
                "saves" to FieldValue.increment(1L),
                "lastAt" to FieldValue.serverTimestamp(),
            )
            FirebaseFirestore.getInstance()
                .collection("stats")
                .document(safeDocId(item.id))
                .set(data, SetOptions.merge())
                .await()
            p.edit().putStringSet(KEY_SAVES, seen.toList().takeLast(500).toSet()).apply()
        } catch (_: Exception) {}
    }

    suspend fun recordComment(item: NewsItem) {
        if (AccessRepo.currentUser() == null) return
        try {
            val data = hashMapOf<String, Any>(
                "title" to item.title.take(200),
                "agency" to item.agency.take(40),
                "comments" to FieldValue.increment(1L),
                "lastAt" to FieldValue.serverTimestamp(),
            )
            FirebaseFirestore.getInstance()
                .collection("stats")
                .document(safeDocId(item.id))
                .set(data, SetOptions.merge())
                .await()
        } catch (_: Exception) {}
    }

    suspend fun recordDailyActive(context: Context) {
        if (AccessRepo.currentUser() == null) return
        val today = LocalDate.now(Feeds.IST).format(DateTimeFormatter.ISO_LOCAL_DATE)
        val p = prefs(context)
        if (p.getString(KEY_LAST_DAU, "") == today) return
        try {
            val data = hashMapOf<String, Any>(
                "day" to today,
                "activeUsers" to FieldValue.increment(1L),
                "lastAt" to FieldValue.serverTimestamp(),
            )
            FirebaseFirestore.getInstance()
                .collection("stats_daily")
                .document(today)
                .set(data, SetOptions.merge())
                .await()
            p.edit().putString(KEY_LAST_DAU, today).apply()
        } catch (_: Exception) {}
    }

    suspend fun fetchStats(): Pair<List<ItemStat>, List<DailyActiveStat>> {
        val db = FirebaseFirestore.getInstance()
        val itemsSnap = db.collection("stats").get().await()
        val items = itemsSnap.documents.map { d ->
            ItemStat(
                id = d.id,
                title = d.getString("title") ?: d.id,
                agency = d.getString("agency") ?: "",
                reads = d.getLong("reads") ?: 0L,
                saves = d.getLong("saves") ?: 0L,
                comments = d.getLong("comments") ?: 0L,
                lastAtMillis = (d.get("lastAt") as? Timestamp)?.toDate()?.time ?: 0L,
            )
        }
        val dailySnap = db.collection("stats_daily").get().await()
        val daily = dailySnap.documents.map { d ->
            DailyActiveStat(
                day = d.getString("day") ?: d.id,
                activeUsers = d.getLong("activeUsers") ?: 0L,
            )
        }.sortedByDescending { it.day }
        return items to daily
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UsageInsightsScreen(onClose: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val sem = LocalRegColors.current
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var itemStats by remember { mutableStateOf<List<ItemStat>>(emptyList()) }
    var dailyStats by remember { mutableStateOf<List<DailyActiveStat>>(emptyList()) }
    var sevenDaysOnly by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        try {
            val (itms, days) = UsageTracker.fetchStats()
            itemStats = itms
            dailyStats = days
            error = null
        } catch (e: Exception) {
            error = AccessRepo.friendlyError(e)
        } finally {
            loading = false
        }
    }

    val cutoffMs = System.currentTimeMillis() - 7L * 24L * 60L * 60L * 1000L
    val cutoffDay = LocalDate.now(Feeds.IST).minusDays(6).format(DateTimeFormatter.ISO_LOCAL_DATE)
    val visibleItems = remember(itemStats, sevenDaysOnly) {
        if (sevenDaysOnly) itemStats.filter { it.lastAtMillis >= cutoffMs } else itemStats
    }
    val visibleDays = remember(dailyStats, sevenDaysOnly) {
        if (sevenDaysOnly) dailyStats.filter { it.day >= cutoffDay } else dailyStats
    }
    val topRead = remember(visibleItems) { visibleItems.filter { it.reads > 0 }.sortedByDescending { it.reads }.take(5) }
    val topSaved = remember(visibleItems) { visibleItems.filter { it.saves > 0 }.sortedByDescending { it.saves }.take(5) }
    val topDiscussed = remember(visibleItems) { visibleItems.filter { it.comments > 0 }.sortedByDescending { it.comments }.take(5) }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            Column {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.background),
                    navigationIcon = {
                        IconButton(onClick = onClose) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                    title = { Text("Usage insights", style = MaterialTheme.typography.titleLarge) }
                )
                HorizontalDivider(thickness = 1.dp, color = sem.border)
            }
        }
    ) { pad ->
        if (loading) {
            Box(Modifier.padding(pad).fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(strokeWidth = 2.5.dp)
            }
        } else {
            LazyColumn(
                modifier = Modifier.padding(pad).fillMaxSize(),
                contentPadding = PaddingValues(RegSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(RegSpacing.md)
            ) {
                item(key = "range") {
                    Row(horizontalArrangement = Arrangement.spacedBy(RegSpacing.sm)) {
                        FilterChip(
                            selected = sevenDaysOnly,
                            onClick = { sevenDaysOnly = true },
                            label = { Text("Last 7 days") },
                            shape = RoundedCornerShape(RegRadius.chip)
                        )
                        FilterChip(
                            selected = !sevenDaysOnly,
                            onClick = { sevenDaysOnly = false },
                            label = { Text("All time") },
                            shape = RoundedCornerShape(RegRadius.chip)
                        )
                    }
                }
                error?.let { err ->
                    item(key = "err") {
                        Text(err, style = MaterialTheme.typography.bodySmall, color = colors.error)
                    }
                }
                item(key = "summary") {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(RegSpacing.sm)) {
                        InsightMetricCard("Active user-days", visibleDays.sumOf { it.activeUsers }.toString(), Modifier.weight(1f))
                        InsightMetricCard("Reads", visibleItems.sumOf { it.reads }.toString(), Modifier.weight(1f))
                        InsightMetricCard("Saves", visibleItems.sumOf { it.saves }.toString(), Modifier.weight(1f))
                        InsightMetricCard("Comments", visibleItems.sumOf { it.comments }.toString(), Modifier.weight(1f))
                    }
                }
                if (visibleDays.isNotEmpty()) {
                    item(key = "dau_hdr") {
                        Text("Daily active users", style = MaterialTheme.typography.titleSmall, color = colors.onSurfaceVariant)
                    }
                    item(key = "dau_card") {
                        Surface(color = colors.surface, shape = RoundedCornerShape(RegRadius.card), border = regBorder(), modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(RegSpacing.md), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                for (d in visibleDays.take(7)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(d.day, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                                        Text(d.activeUsers.toString() + " active", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                    }
                                }
                            }
                        }
                    }
                }
                item(key = "top_read") {
                    RankedStatCard("Top read items", topRead) { it.reads.toString() + " reads" }
                }
                item(key = "top_saved") {
                    RankedStatCard("Top saved items", topSaved) { it.saves.toString() + " saves" }
                }
                item(key = "top_discussed") {
                    RankedStatCard("Top discussed items", topDiscussed) { it.comments.toString() + " comments" }
                }
                item(key = "privacy_note") {
                    Text(
                        "Aggregate counts only — RegPulse tracks item reads, saves, comments, and daily active user counts without personal reading history.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun InsightMetricCard(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(RegRadius.card), border = regBorder(), modifier = modifier) {
        Column(Modifier.padding(RegSpacing.sm), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(value, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun RankedStatCard(heading: String, rows: List<ItemStat>, metric: (ItemStat) -> String) {
    val colors = MaterialTheme.colorScheme
    val sem = LocalRegColors.current
    Surface(color = colors.surface, shape = RoundedCornerShape(RegRadius.card), border = regBorder(), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(RegSpacing.md), verticalArrangement = Arrangement.spacedBy(RegSpacing.sm)) {
            Text(heading, style = MaterialTheme.typography.titleMedium)
            if (rows.isEmpty()) {
                Text("No activity recorded in this window yet.", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            } else {
                rows.forEachIndexed { idx, row ->
                    if (idx > 0) HorizontalDivider(thickness = 1.dp, color = sem.border)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(RegSpacing.sm)) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(row.title, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            if (row.agency.isNotBlank()) {
                                Text(row.agency, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                            }
                        }
                        Text(metric(row), style = MaterialTheme.typography.labelMedium, color = colors.primary)
                    }
                }
            }
        }
    }
}
