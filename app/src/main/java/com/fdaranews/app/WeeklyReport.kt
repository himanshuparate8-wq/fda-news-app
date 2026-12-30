package com.fdaranews.app

import android.content.Context
import android.content.Intent
import android.graphics.Color as AColor
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

@Immutable
data class WeeklyReportData(
    val fromMillis: Long,
    val toMillis: Long,
    val totalCount: Int,
    val criticalCount: Int,
    val importantCount: Int,
    val byAgency: List<Pair<String, Int>>,
    val byCategory: List<Pair<String, Int>>,
    val topItems: List<NewsItem>,
    val takeaway: String,
)

object WeeklyReport {
    fun build(items: List<NewsItem>, nowMillis: Long = System.currentTimeMillis()): WeeklyReportData {
        val cutoff = nowMillis - TimeUnit.DAYS.toMillis(7)
        val recent = items.filter { it.publishedMillis >= cutoff }
        val byAgency = recent.groupBy { it.agency }.mapValues { it.value.size }.entries
            .sortedByDescending { it.value }.map { it.key to it.value }
        val byCategory = recent.groupBy { it.category }.mapValues { it.value.size }.entries
            .sortedByDescending { it.value }.map { it.key to it.value }
        val critical = recent.count { it.priority == Priority.CRITICAL }
        val important = recent.count { it.priority == Priority.IMPORTANT }
        val top = recent.filter { it.priority == Priority.CRITICAL || it.priority == Priority.IMPORTANT }
            .sortedWith(compareByDescending<NewsItem> { it.priority.rank }.thenByDescending { it.publishedMillis })
            .take(12)
        val topAgency = byAgency.firstOrNull()?.let { "${it.first} (${it.second})" } ?: "none"
        val topCat = byCategory.firstOrNull()?.let { "${it.first} (${it.second})" } ?: "none"
        val takeaway = if (recent.isEmpty()) {
            "No updates published in the last 7 days."
        } else {
            "${recent.size} regulatory updates in the last 7 days ($critical critical, $important important). Most active agency: $topAgency. Top category: $topCat."
        }
        return WeeklyReportData(cutoff, nowMillis, recent.size, critical, important, byAgency, byCategory, top, takeaway)
    }

    fun exportPdf(context: Context, report: WeeklyReportData) {
        try {
            val doc = PdfDocument()
            val pageW = 595
            val pageH = 842
            val margin = 40f
            var pageNum = 1
            var pageInfo = PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create()
            var page = doc.startPage(pageInfo)
            var canvas = page.canvas
            var y = 48f

            val titlePaint = Paint().apply { color = AColor.rgb(20, 36, 58); textSize = 18f; typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD); isAntiAlias = true }
            val h2Paint = Paint().apply { color = AColor.rgb(20, 36, 58); textSize = 13f; typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD); isAntiAlias = true }
            val bodyPaint = Paint().apply { color = AColor.rgb(23, 32, 51); textSize = 10.5f; isAntiAlias = true }
            val mutedPaint = Paint().apply { color = AColor.rgb(100, 116, 139); textSize = 9.5f; isAntiAlias = true }

            fun newPageIfNeeded(needed: Float) {
                if (y + needed > pageH - margin) {
                    doc.finishPage(page)
                    pageNum++
                    pageInfo = PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create()
                    page = doc.startPage(pageInfo)
                    canvas = page.canvas
                    y = 48f
                }
            }

            fun drawWrapped(text: String, paint: Paint, maxW: Float, lineH: Float) {
                val words = text.split(Regex("\\s+"))
                var line = StringBuilder()
                for (w in words) {
                    val cand = if (line.isEmpty()) w else "$line $w"
                    if (paint.measureText(cand) > maxW && line.isNotEmpty()) {
                        newPageIfNeeded(lineH)
                        canvas.drawText(line.toString(), margin, y, paint)
                        y += lineH
                        line = StringBuilder(w)
                    } else {
                        line = StringBuilder(cand)
                    }
                }
                if (line.isNotEmpty()) {
                    newPageIfNeeded(lineH)
                    canvas.drawText(line.toString(), margin, y, paint)
                    y += lineH
                }
            }

            canvas.drawText("RegPulse — Weekly Regulatory Intelligence Report", margin, y, titlePaint)
            y += 18f
            canvas.drawText("Period: ${Feeds.formatIst(report.fromMillis)} to ${Feeds.formatIst(report.toMillis)}", margin, y, mutedPaint)
            y += 22f
            drawWrapped(report.takeaway, bodyPaint, pageW - 2 * margin, 15f)
            y += 10f

            canvas.drawText("Updates by Agency", margin, y, h2Paint); y += 16f
            drawWrapped(report.byAgency.joinToString("   ·   ") { "${it.first}: ${it.second}" }.ifEmpty { "None" }, bodyPaint, pageW - 2 * margin, 15f)
            y += 10f

            canvas.drawText("Updates by Category", margin, y, h2Paint); y += 16f
            for ((cat, cnt) in report.byCategory) {
                newPageIfNeeded(14f)
                canvas.drawText("• $cat: $cnt", margin + 6f, y, bodyPaint)
                y += 14f
            }
            y += 10f

            newPageIfNeeded(24f)
            canvas.drawText("Top Critical & Important Updates", margin, y, h2Paint); y += 18f
            for (item in report.topItems) {
                newPageIfNeeded(44f)
                drawWrapped("[${item.priority.label.uppercase()}] ${item.agency} · ${Feeds.formatIst(item.publishedMillis)} — ${item.title}", bodyPaint, pageW - 2 * margin, 14f)
                drawWrapped(item.url, mutedPaint, pageW - 2 * margin, 12f)
                y += 6f
            }

            doc.finishPage(page)
            val file = File(context.cacheDir, "regpulse_weekly_report.pdf")
            FileOutputStream(file).use { doc.writeTo(it) }
            doc.close()

            val uri = FileProvider.getUriForFile(context, "com.fdaranews.app.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "RegPulse Weekly Regulatory Intelligence Report")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Share Weekly Report PDF"))
        } catch (e: Exception) {
            Toast.makeText(context, "PDF export failed: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeeklyReportScreen(
    items: List<NewsItem>,
    onOpenItem: (NewsItem) -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val sem = LocalRegColors.current
    val report = remember(items) { WeeklyReport.build(items) }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            Column {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.background),
                    navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.Default.ArrowBack, contentDescription = "Back") } },
                    title = { Text("Weekly report", style = MaterialTheme.typography.titleLarge) },
                    actions = {
                        TextButton(onClick = { WeeklyReport.exportPdf(context, report) }) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Export PDF")
                        }
                    }
                )
                HorizontalDivider(thickness = 1.dp, color = sem.border)
            }
        }
    ) { pad ->
        LazyColumn(
            Modifier.padding(pad).fillMaxSize(),
            contentPadding = PaddingValues(RegSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(RegSpacing.md)
        ) {
            item(key = "wk_summary") {
                Surface(color = colors.surface, shape = RoundedCornerShape(RegRadius.card), border = regBorder(), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(RegSpacing.md), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Last 7 days (${Feeds.formatIst(report.fromMillis)} – ${Feeds.formatIst(report.toMillis)})", style = MaterialTheme.typography.labelMedium, color = sem.accent)
                        Text(report.takeaway, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            if (report.byAgency.isNotEmpty()) {
                item(key = "wk_agencies") {
                    Surface(color = colors.surface, shape = RoundedCornerShape(RegRadius.card), border = regBorder(), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(RegSpacing.md), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("By agency", style = MaterialTheme.typography.titleMedium)
                            for ((ag, cnt) in report.byAgency) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text(ag, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                    Text("$cnt", style = MaterialTheme.typography.titleSmall, color = sem.accent)
                                }
                            }
                        }
                    }
                }
            }
            if (report.byCategory.isNotEmpty()) {
                item(key = "wk_cats") {
                    Surface(color = colors.surface, shape = RoundedCornerShape(RegRadius.card), border = regBorder(), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(RegSpacing.md), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("By category", style = MaterialTheme.typography.titleMedium)
                            for ((cat, cnt) in report.byCategory) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text(cat, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                    Text("$cnt", style = MaterialTheme.typography.titleSmall, color = colors.onSurface)
                                }
                            }
                        }
                    }
                }
            }
            if (report.topItems.isNotEmpty()) {
                item(key = "wk_top_hdr") {
                    Text("Top Critical & Important updates", style = MaterialTheme.typography.titleLarge)
                }
                items(report.topItems, key = { "wk_${it.id}" }) { item ->
                    Surface(
                        color = colors.surface, shape = RoundedCornerShape(RegRadius.card), border = regBorder(),
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(RegRadius.card)).clickable { onOpenItem(item) }
                    ) {
                        Column(Modifier.padding(RegSpacing.md), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                AgencyBadge(item.agency)
                                PriorityBadge(item.priority)
                                Spacer(Modifier.weight(1f))
                                Text(Feeds.formatIst(item.publishedMillis), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                            }
                            Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}
