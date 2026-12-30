package com.fdaranews.app

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.*
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.compose.ui.graphics.Color
import androidx.glance.color.ColorProvider
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale

class RegPulseWidget : GlanceAppWidget() {
    companion object {
        private val COMPACT = DpSize(160.dp, 100.dp)
        private val MEDIUM = DpSize(250.dp, 130.dp)
        private val EXPANDED = DpSize(300.dp, 220.dp)
        private val ITEM_ID_KEY = ActionParameters.Key<String>(DeepLinks.EXTRA_ITEM_ID)
    }

    override val sizeMode: SizeMode = SizeMode.Responsive(setOf(COMPACT, MEDIUM, EXPANDED))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val granted = AccessPrefs.isGranted(context)
        val cache = if (granted) Store(context).loadCache() else null
        val allItems = cache?.items ?: emptyList()
        val fetchedAt = cache?.fetchedAtMillis ?: 0L
        provideContent { WidgetContent(allItems, fetchedAt, granted) }
    }

    @Composable
    private fun WidgetContent(items: List<NewsItem>, fetchedAtMillis: Long, granted: Boolean) {
        val size = LocalSize.current
        val isCompact = size.width < 220.dp && size.height < 130.dp
        val isExpanded = size.height >= 200.dp
        val maxRows = when {
            isCompact -> 2
            isExpanded -> 5
            else -> 3
        }

        val bg = ColorProvider(day = Color(0xFFFFFFFF), night = Color(0xFF1A1D21))
        val surface = ColorProvider(day = Color(0xFFF1F5F9), night = Color(0xFF23272E))
        val header = ColorProvider(day = Color(0xFF14243A), night = Color(0xFFE6ECF2))
        val ink = ColorProvider(day = Color(0xFF172033), night = Color(0xFFECEFF4))
        val muted = ColorProvider(day = Color(0xFF5B6678), night = Color(0xFF9AA4B2))
        val accent = ColorProvider(day = Color(0xFF0F766E), night = Color(0xFF2DD4BF))
        val divider = ColorProvider(day = Color(0xFFE2E8F0), night = Color(0xFF2C313A))
        val critical = ColorProvider(day = Color(0xFFB91C1C), night = Color(0xFFF87171))
        val criticalBg = ColorProvider(day = Color(0xFFFEE2E2), night = Color(0xFF3B181A))
        val important = ColorProvider(day = Color(0xFFB45309), night = Color(0xFFFBBF24))

        val critCount = items.count { it.priority == Priority.CRITICAL }
        val impCount = items.count { it.priority == Priority.IMPORTANT }
        val updatedText = if (fetchedAtMillis > 0L) {
            Instant.ofEpochMilli(fetchedAtMillis).atZone(Feeds.IST)
                .format(DateTimeFormatter.ofPattern("HH:mm", Locale.US)) + " IST"
        } else ""

        // Prioritise critical alerts at top of widget, followed by latest
        val display = (items.filter { it.priority == Priority.CRITICAL }.take(2) + items)
            .distinctBy { it.id }
            .take(maxRows)

        Column(
            modifier = GlanceModifier.fillMaxSize().background(bg).padding(12.dp)
        ) {
            Row(
                modifier = GlanceModifier.fillMaxWidth().clickable(actionStartActivity<MainActivity>()),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "RegPulse",
                    style = TextStyle(color = header, fontSize = 13.sp, fontWeight = FontWeight.Bold),
                )
                if (critCount > 0) {
                    Spacer(GlanceModifier.width(6.dp))
                    Box(GlanceModifier.background(criticalBg).padding(horizontal = 5.dp, vertical = 1.dp)) {
                        Text(
                            "$critCount critical",
                            style = TextStyle(color = critical, fontSize = 10.sp, fontWeight = FontWeight.Bold),
                        )
                    }
                }
                Spacer(GlanceModifier.defaultWeight())
                if (!isCompact && updatedText.isNotEmpty()) {
                    Text(updatedText, style = TextStyle(color = muted, fontSize = 10.sp))
                }
            }

            if (isExpanded && granted && items.isNotEmpty()) {
                Spacer(GlanceModifier.height(6.dp))
                Row(
                    modifier = GlanceModifier.fillMaxWidth().background(surface).padding(horizontal = 8.dp, vertical = 5.dp)
                        .clickable(actionStartActivity<MainActivity>()),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Critical: $critCount", style = TextStyle(color = critical, fontSize = 11.sp, fontWeight = FontWeight.Medium))
                    Spacer(GlanceModifier.width(12.dp))
                    Text("Important: $impCount", style = TextStyle(color = important, fontSize = 11.sp, fontWeight = FontWeight.Medium))
                    Spacer(GlanceModifier.defaultWeight())
                    Text("Open feed", style = TextStyle(color = accent, fontSize = 11.sp, fontWeight = FontWeight.Medium))
                }
            }

            Spacer(GlanceModifier.height(6.dp))

            if (display.isEmpty()) {
                Text(
                    if (granted) "Open RegPulse to load the latest regulatory updates."
                    else "Sign in to RegPulse to view regulatory updates.",
                    style = TextStyle(color = muted, fontSize = 12.sp),
                    modifier = GlanceModifier.clickable(actionStartActivity<MainActivity>()),
                )
            } else {
                for ((idx, item) in display.withIndex()) {
                    if (idx > 0) Spacer(GlanceModifier.fillMaxWidth().height(1.dp).background(divider))
                    val rowAction = actionStartActivity<MainActivity>(actionParametersOf(ITEM_ID_KEY to item.id))
                    Column(
                        GlanceModifier.fillMaxWidth().clickable(rowAction).padding(vertical = 4.dp)
                    ) {
                        Text(
                            item.title,
                            maxLines = if (isCompact) 1 else 2,
                            style = TextStyle(color = ink, fontSize = 12.sp, fontWeight = FontWeight.Medium),
                        )
                        val prioColor = when (item.priority) {
                            Priority.CRITICAL -> critical
                            Priority.IMPORTANT -> important
                            Priority.INFO -> muted
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(item.agency, style = TextStyle(color = accent, fontSize = 10.sp, fontWeight = FontWeight.Medium))
                            Text(" · ", style = TextStyle(color = muted, fontSize = 10.sp))
                            Text(item.priority.label, style = TextStyle(color = prioColor, fontSize = 10.sp, fontWeight = FontWeight.Medium))
                            if (!isCompact) {
                                Text(" · " + Feeds.formatIst(item.publishedMillis), maxLines = 1, style = TextStyle(color = muted, fontSize = 10.sp))
                            }
                        }
                    }
                }
            }
        }
    }
}

class RegPulseWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = RegPulseWidget()
}
