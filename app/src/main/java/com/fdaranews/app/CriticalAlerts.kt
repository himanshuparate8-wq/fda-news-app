package com.fdaranews.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.glance.appwidget.updateAll
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

object CriticalAlertLogic {
    fun isInQuietHours(hourOfDay: Int, enabled: Boolean, startHour: Int = 22, endHour: Int = 7): Boolean {
        if (!enabled) return false
        val h = ((hourOfDay % 24) + 24) % 24
        val s = ((startHour % 24) + 24) % 24
        val e = ((endHour % 24) + 24) % 24
        if (s == e) return false
        return if (s < e) h in s until e else (h >= s || h < e)
    }

    fun filterNewCritical(items: List<NewsItem>, seenIds: Set<String>): List<NewsItem> {
        val out = ArrayList<NewsItem>()
        val local = HashSet<String>(seenIds)
        for (item in items) {
            if (item.priority == Priority.CRITICAL && item.id.isNotBlank() && local.add(item.id)) {
                out.add(item)
            }
        }
        return out
    }
}

object CriticalAlertPrefs {
    private const val PREFS = "regpulse_critical_prefs"
    private const val KEY_CRITICAL_ENABLED = "critical_enabled"
    private const val KEY_QUIET_ENABLED = "quiet_enabled"
    private const val KEY_QUIET_START = "quiet_start"
    private const val KEY_QUIET_END = "quiet_end"
    private const val KEY_ADMIN_SIGNUP = "admin_signup_alerts"
    private const val KEY_WEEKLY_REPORT = "weekly_report_notif"
    private const val KEY_SEEN_IDS = "seen_critical_ids"
    private const val KEY_SEEN_SEEDED = "seen_critical_seeded"
    private const val KEY_LAST_PENDING_CHECK = "last_pending_check_ms"

    private fun p(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isCriticalEnabled(c: Context): Boolean = p(c).getBoolean(KEY_CRITICAL_ENABLED, true)
    fun setCriticalEnabled(c: Context, v: Boolean) { p(c).edit().putBoolean(KEY_CRITICAL_ENABLED, v).apply() }

    fun isQuietHoursEnabled(c: Context): Boolean = p(c).getBoolean(KEY_QUIET_ENABLED, false)
    fun setQuietHoursEnabled(c: Context, v: Boolean) { p(c).edit().putBoolean(KEY_QUIET_ENABLED, v).apply() }

    fun quietStartHour(c: Context): Int = p(c).getInt(KEY_QUIET_START, 22)
    fun quietEndHour(c: Context): Int = p(c).getInt(KEY_QUIET_END, 7)
    fun setQuietHours(c: Context, start: Int, end: Int) {
        p(c).edit().putInt(KEY_QUIET_START, start.coerceIn(0, 23)).putInt(KEY_QUIET_END, end.coerceIn(0, 23)).apply()
    }

    fun isAdminSignupAlertsEnabled(c: Context): Boolean = p(c).getBoolean(KEY_ADMIN_SIGNUP, true)
    fun setAdminSignupAlertsEnabled(c: Context, v: Boolean) { p(c).edit().putBoolean(KEY_ADMIN_SIGNUP, v).apply() }

    fun isWeeklyReportNotifEnabled(c: Context): Boolean = p(c).getBoolean(KEY_WEEKLY_REPORT, true)
    fun setWeeklyReportNotifEnabled(c: Context, v: Boolean) { p(c).edit().putBoolean(KEY_WEEKLY_REPORT, v).apply() }

    fun isSeeded(c: Context): Boolean = p(c).getBoolean(KEY_SEEN_SEEDED, false)
    fun markSeeded(c: Context) { p(c).edit().putBoolean(KEY_SEEN_SEEDED, true).apply() }

    fun seenIds(c: Context): Set<String> = p(c).getStringSet(KEY_SEEN_IDS, emptySet())?.toSet() ?: emptySet()
    fun saveSeenIds(c: Context, ids: Set<String>) {
        p(c).edit().putStringSet(KEY_SEEN_IDS, ids.toList().takeLast(500).toSet()).apply()
    }

    fun lastPendingCheckMillis(c: Context): Long = p(c).getLong(KEY_LAST_PENDING_CHECK, 0L)
    fun setLastPendingCheckMillis(c: Context, ms: Long) { p(c).edit().putLong(KEY_LAST_PENDING_CHECK, ms).apply() }
}

object CriticalAlertScheduler {
    const val CRITICAL_CHANNEL_ID = "regpulse_critical_alerts"
    const val EXTRA_OPEN_ADMIN = "open_admin"
    private const val WORK_NAME = "regpulse_critical_15m"

    fun schedule(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val req = PeriodicWorkRequestBuilder<CriticalAlertsWorker>(15, TimeUnit.MINUTES)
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
            val ch = NotificationChannel(CRITICAL_CHANNEL_ID, "Critical Safety Alerts", NotificationManager.IMPORTANCE_HIGH)
            ch.description = "Urgent recalls, safety communications, and admin sign-up alerts"
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(ch)
        }
    }

    fun notifyHigh(context: Context, id: Int, title: String, body: String, openAdmin: Boolean = false, itemId: String? = null) {
        if (!BackgroundSync.hasNotificationPermission(context)) return
        ensureChannel(context)
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (openAdmin) putExtra(EXTRA_OPEN_ADMIN, true)
            if (!itemId.isNullOrBlank()) {
                putExtra(DeepLinks.EXTRA_ITEM_ID, itemId)
                data = DeepLinks.itemUri(itemId)
            }
        }
        val pi = PendingIntent.getActivity(context, id, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val publicNotif = NotificationCompat.Builder(context, CRITICAL_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_fg)
            .setContentTitle("RegPulse")
            .setContentText(if (openAdmin) "New notification" else "New regulatory safety alert")
            .build()
        val notif = NotificationCompat.Builder(context, CRITICAL_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_fg)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicNotif)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(id, notif)
        } catch (_: SecurityException) {}
    }
}

class CriticalAlertsWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        if (!AccessPrefs.isGranted(applicationContext)) return Result.success()
        val nowIst = ZonedDateTime.now(Feeds.IST)
        val quiet = CriticalAlertLogic.isInQuietHours(
            hourOfDay = nowIst.hour,
            enabled = CriticalAlertPrefs.isQuietHoursEnabled(applicationContext),
            startHour = CriticalAlertPrefs.quietStartHour(applicationContext),
            endHour = CriticalAlertPrefs.quietEndHour(applicationContext),
        )
        if (quiet) return Result.success()

        // 1) Critical safety feeds check
        if (CriticalAlertPrefs.isCriticalEnabled(applicationContext)) {
            try {
                Feeds.init(applicationContext)
                val items = Feeds.fetchCriticalFeeds(applicationContext)
                if (items.isNotEmpty()) {
                    val seen = CriticalAlertPrefs.seenIds(applicationContext).toMutableSet()
                    if (!CriticalAlertPrefs.isSeeded(applicationContext)) {
                        seen.addAll(items.map { it.id })
                        CriticalAlertPrefs.saveSeenIds(applicationContext, seen)
                        CriticalAlertPrefs.markSeeded(applicationContext)
                    } else {
                        val fresh = CriticalAlertLogic.filterNewCritical(items, seen)
                        if (fresh.isNotEmpty()) {
                            val first = fresh.first()
                            val title = if (fresh.size == 1) "Critical · " + first.agency
                            else fresh.size.toString() + " critical safety alerts"
                            val body = if (fresh.size == 1) first.title
                            else first.agency + ": " + first.title + " (+" + (fresh.size - 1) + " more)"
                            // Merge fresh critical items into local cache so deep link & widget show them immediately
                            val store = Store(applicationContext)
                            val cached = store.loadCache()
                            if (cached != null) {
                                val merged = Feeds.sortNewest(Feeds.deduplicateItems(fresh + cached.items))
                                store.saveCache(cached.copy(items = merged, fetchedAtMillis = System.currentTimeMillis()))
                            }
                            CriticalAlertScheduler.notifyHigh(applicationContext, 4001, title, body, openAdmin = false, itemId = first.id)
                            seen.addAll(fresh.map { it.id })
                            CriticalAlertPrefs.saveSeenIds(applicationContext, seen)
                            try { RegPulseWidget().updateAll(applicationContext) } catch (_: Exception) {}
                        }
                    }
                }
            } catch (_: Exception) {}
        }

        // 2) Admin-only new pending sign-up alert
        val user = AccessRepo.currentUser()
        val isAdmin = user != null && AccessGate.isAdmin(user.email, user.isEmailVerified)
        if (isAdmin && CriticalAlertPrefs.isAdminSignupAlertsEnabled(applicationContext)) {
            try {
                val nowMs = System.currentTimeMillis()
                val lastCheck = CriticalAlertPrefs.lastPendingCheckMillis(applicationContext)
                val snap = FirebaseFirestore.getInstance()
                    .collection("users")
                    .whereEqualTo("status", AccessGate.PENDING)
                    .get()
                    .await()
                if (lastCheck == 0L) {
                    CriticalAlertPrefs.setLastPendingCheckMillis(applicationContext, nowMs)
                } else {
                    val newCount = snap.documents.count { d ->
                        val created = (d.get("createdAt") as? Timestamp)?.toDate()?.time ?: 0L
                        created > lastCheck
                    }
                    CriticalAlertPrefs.setLastPendingCheckMillis(applicationContext, nowMs)
                    if (newCount > 0) {
                        val label = if (newCount == 1) "1 new sign-up awaiting approval"
                        else newCount.toString() + " new sign-ups awaiting approval"
                        CriticalAlertScheduler.notifyHigh(
                            applicationContext,
                            4002,
                            "Admin · User access",
                            label,
                            openAdmin = true
                        )
                    }
                }
            } catch (_: Exception) {}
        }

        return Result.success()
    }
}
