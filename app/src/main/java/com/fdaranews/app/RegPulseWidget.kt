package com.fdaranews.app

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Column
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider

class RegPulseWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val granted = AccessPrefs.isGranted(context)
        val cached = if (granted) Store(context).loadCache()?.items?.take(3) ?: emptyList() else emptyList()
        provideContent { WidgetContent(cached, granted) }
    }

    @Composable
    private fun WidgetContent(items: List<NewsItem>, granted: Boolean) {
        val bg = ColorProvider(Color(0xFFFFFFFF))
        val navy = ColorProvider(Color(0xFF14243A))
        val ink = ColorProvider(Color(0xFF172033))
        val muted = ColorProvider(Color(0xFF64748B))
        val divider = ColorProvider(Color(0xFFE2E8F0))

        Column(
            modifier = GlanceModifier.fillMaxSize().background(bg)
                .clickable(actionStartActivity<MainActivity>())
                .padding(12.dp)
        ) {
            Text("RegPulse · Latest", style = TextStyle(color = navy, fontSize = 13.sp, fontWeight = FontWeight.Bold))
            Spacer(GlanceModifier.height(6.dp))
            if (items.isEmpty()) {
                Text(
                    if (granted) "Open RegPulse to load the latest regulatory news."
                    else "Sign in to RegPulse to see the latest updates.",
                    style = TextStyle(color = muted, fontSize = 12.sp)
                )
            } else {
                for ((idx, item) in items.withIndex()) {
                    if (idx > 0) Spacer(GlanceModifier.fillMaxWidth().height(1.dp).background(divider))
                    Column(GlanceModifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Text(item.title, maxLines = 1, style = TextStyle(color = ink, fontSize = 12.sp, fontWeight = FontWeight.Medium))
                        Text("${item.agency} · ${item.priority.label} · ${Feeds.formatIst(item.publishedMillis)}", maxLines = 1, style = TextStyle(color = muted, fontSize = 10.sp))
                    }
                }
            }
        }
    }
}

class RegPulseWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = RegPulseWidget()
}
