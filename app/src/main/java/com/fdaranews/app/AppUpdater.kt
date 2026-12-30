package com.fdaranews.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.json.JSONObject

@Immutable
data class RemoteVersion(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val notes: String,
    val minSupported: Int,
)

object AppUpdater {
    const val VERSION_JSON_URL = "https://regpulse-app.web.app/app/version.json"
    private const val PREFS = "regpulse_updater"
    private const val KEY_LAST_CHECK = "last_check_ms"
    private const val TWELVE_HOURS_MS = 12L * 60L * 60L * 1000L

    fun parseVersionJson(jsonText: String): RemoteVersion? = try {
        val o = JSONObject(jsonText.trim())
        val code = o.optInt("versionCode", 0)
        val name = o.optString("versionName", "").trim()
        val url = o.optString("apkUrl", "").trim()
        if (code <= 0 || name.isEmpty() || !SafeUrls.isSafeUpdateUrl(url)) null
        else RemoteVersion(
            versionCode = code,
            versionName = name,
            apkUrl = url,
            notes = o.optString("notes", "").trim(),
            minSupported = o.optInt("minSupported", 1),
        )
    } catch (_: Exception) {
        null
    }

    fun isUpdateAvailable(currentVersionCode: Int, remote: RemoteVersion): Boolean =
        remote.versionCode > currentVersionCode

    fun isBelowMinSupported(currentVersionCode: Int, remote: RemoteVersion): Boolean =
        remote.minSupported > currentVersionCode

    fun shouldAutoCheck(lastCheckedMillis: Long, nowMillis: Long): Boolean =
        nowMillis - lastCheckedMillis >= TWELVE_HOURS_MS

    fun currentVersionCode(context: Context): Int = try {
        val pInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) pInfo.longVersionCode.toInt()
        else @Suppress("DEPRECATION") pInfo.versionCode
    } catch (_: Exception) {
        11
    }

    fun currentVersionName(context: Context): String = try {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "3.3.0"
    } catch (_: Exception) {
        "3.3.0"
    }

    /** Returns RemoteVersion if an update is available, else null. */
    fun check(context: Context, force: Boolean = false): RemoteVersion? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        if (!force && !shouldAutoCheck(prefs.getLong(KEY_LAST_CHECK, 0L), now)) return null
        val body = Feeds.httpGet(VERSION_JSON_URL)
        prefs.edit().putLong(KEY_LAST_CHECK, now).apply()
        val remote = parseVersionJson(body) ?: return null
        return if (isUpdateAvailable(currentVersionCode(context), remote)) remote else null
    }

    fun openDownload(context: Context, apkUrl: String) {
        if (!SafeUrls.isSafeUpdateUrl(apkUrl)) return
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(apkUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            SafeLog.recordNonFatal("AppUpdater.openDownload", e)
        }
    }
}

@Composable
fun UpdateAvailableDialog(
    remote: RemoteVersion,
    currentVersionName: String,
    required: Boolean,
    onDownload: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = { if (!required) onDismiss() },
        title = { Text("Update available · v" + remote.versionName) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Installed: v" + currentVersionName + " → Latest: v" + remote.versionName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (remote.notes.isNotBlank()) {
                    Text(remote.notes, style = MaterialTheme.typography.bodyMedium)
                }
                if (required) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "This update is required to keep using RegPulse.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDownload) { Text("Download") }
        },
        dismissButton = if (!required) {
            { TextButton(onClick = onDismiss) { Text("Later") } }
        } else null
    )
}
