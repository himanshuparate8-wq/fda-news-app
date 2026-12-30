package com.fdaranews.app

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.glance.appwidget.updateAll
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.time.Duration
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

object BackgroundSync {
    const val CHANNEL_ID = "regpulse_alerts"
    private const val WORK_NAME = "regpulse_daily_8am_ist"

    /** Schedule a daily refresh near 8:00 AM IST. */
    fun scheduleDaily(context: Context) {
        val now = ZonedDateTime.now(Feeds.IST)
        var next8Am = now.withHour(8).withMinute(0).withSecond(0).withNano(0)
        if (!next8Am.isAfter(now)) next8Am = next8Am.plusDays(1)
        val initialDelayMin = Duration.between(now, next8Am).toMinutes().coerceAtLeast(15)

        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val req = PeriodicWorkRequestBuilder<DailySyncWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(initialDelayMin, TimeUnit.MINUTES)
            .setConstraints(constraints)
            .build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            req
        )
    }

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(CHANNEL_ID, "RegPulse Alerts", NotificationManager.IMPORTANCE_DEFAULT)
            ch.description = "Watchlist matches and regulatory deadline reminders"
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(ch)
        }
    }

    fun hasNotificationPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun notify(context: Context, id: Int, title: String, body: String, itemId: String? = null) {
        if (!hasNotificationPermission(context)) return
        ensureChannel(context)
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (!itemId.isNullOrBlank()) {
                putExtra(DeepLinks.EXTRA_ITEM_ID, itemId)
                data = DeepLinks.itemUri(itemId)
            }
        }
        val pi = PendingIntent.getActivity(context, id, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val publicNotif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_fg)
            .setContentTitle("RegPulse")
            .setContentText("New regulatory update available")
            .build()
        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_fg)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicNotif)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(id, notif)
        } catch (_: SecurityException) {}
    }

    fun checkWatchlistAndReminders(context: Context, store: Store, items: List<NewsItem>) {
        val notified = store.notifiedIds.toMutableSet()
        val watchlist = store.watchlist
        if (watchlist.isNotEmpty()) {
            val hits = items.filter { it.id !in notified && TopicsAndWatch.matchingWatchTerms(it, watchlist).isNotEmpty() }
            if (hits.isNotEmpty()) {
                val first = hits.first()
                val terms = TopicsAndWatch.matchingWatchTerms(first, watchlist).joinToString(", ")
                val body = if (hits.size == 1) "${first.agency}: ${first.title}"
                else "${hits.size} new watchlist matches (e.g. ${first.title})"
                notify(context, 1001, "Watchlist match ($terms)", body)
                notified.addAll(hits.map { it.id })
            }
        }
        val now = System.currentTimeMillis()
        val threeDays = TimeUnit.DAYS.toMillis(3)
        val dueReminders = store.loadReminders().filter {
            it.id !in notified && it.dateMillis in (now - TimeUnit.DAYS.toMillis(1))..(now + threeDays)
        }
        for ((idx, rem) in dueReminders.take(3).withIndex()) {
            notify(context, 2000 + idx, "Regulatory reminder · ${Feeds.formatIst(rem.dateMillis)}", rem.title)
            notified.add(rem.id)
        }
        store.notifiedIds = notified
    }
}

class DailySyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        if (!AccessPrefs.isGranted(applicationContext)) return Result.success()
        val store = Store(applicationContext)
        val res = Feeds.fetchAll()
        if (res.items.isNotEmpty()) {
            store.saveCache(res)
            BackgroundSync.checkWatchlistAndReminders(applicationContext, store, res.items)
            try { RegPulseWidget().updateAll(applicationContext) } catch (_: Exception) {}
            try {
                val nowIst = java.time.ZonedDateTime.now(Feeds.IST)
                if (CriticalAlertPrefs.isWeeklyReportNotifEnabled(applicationContext) && nowIst.dayOfWeek == java.time.DayOfWeek.MONDAY && nowIst.hour >= 8) {
                    val weekKey = "${nowIst.year}-W${nowIst.get(java.time.temporal.IsoFields.WEEK_OF_WEEK_BASED_YEAR)}"
                    val prefs = applicationContext.getSharedPreferences("regpulse_weekly", android.content.Context.MODE_PRIVATE)
                    if (prefs.getString("weekly_notified_week", "") != weekKey) {
                        val rep = WeeklyReport.build(res.items)
                        if (rep.totalCount > 0) {
                            BackgroundSync.notify(applicationContext, 3001, "RegPulse Weekly Intelligence Report", rep.takeaway)
                            prefs.edit().putString("weekly_notified_week", weekKey).apply()
                        }
                    }
                }
            } catch (_: Exception) {}
        }
        // Download missing offline articles for bookmarked items when on Wi-Fi / unmetered network
        try {
            val cm = applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
            val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
            val onWifi = caps?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) == true ||
                caps?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_NOT_METERED) == true
            if (onWifi) {
                Feeds.init(applicationContext)
                val cache = OfflineArticleCache.forContext(applicationContext)
                val savedIds = store.savedIds
                val byId = res.items.associateBy { it.id }
                var downloaded = 0
                for (id in savedIds) {
                    if (downloaded >= 10) break
                    if (cache.has(id)) continue
                    val item = byId[id] ?: continue
                    try {
                        val art = Reader.extractArticle(Feeds.httpGet(item.url), item.url, item.title)
                        if (art.paragraphs.isNotEmpty()) {
                            cache.put(id, art)
                            downloaded++
                        }
                    } catch (_: Exception) {}
                }
            }
        } catch (_: Exception) {}
        return Result.success()
    }
}
