package com.fdaranews.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

private sealed class SmartUi {
    data object Hidden : SmartUi()
    data object Checking : SmartUi()
    data object OfferDownload : SmartUi()
    data class Downloading(val progress: DownloadProgress?) : SmartUi()
    data object Ready : SmartUi()
    data object Generating : SmartUi()
    data class Shown(val summary: String, val truncated: Boolean) : SmartUi()
    data class Fallback(val message: String, val canRetry: Boolean) : SmartUi()
}

/**
 * Optional "Smart summary" block. Renders nothing at all when the device does not support
 * on-device Gemini Nano summarization, or until the fetched article text is available.
 * Every model call is started by a user tap while the app is in the foreground.
 */
@Composable
fun SmartSummarySection(
    articleId: String,
    title: String,
    paragraphs: List<String>,
    sourceUrl: String,
    modifier: Modifier = Modifier,
) {
    if (paragraphs.isEmpty()) return
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val sem = LocalRegColors.current
    val dark = LocalIsDarkTheme.current
    val scope = rememberCoroutineScope()

    val summarizer = remember { MlKitNanoSummarizer(context) }
    DisposableEffect(summarizer) { onDispose { summarizer.close() } }
    val engine = remember(summarizer) {
        SmartSummaryEngine(summarizer, FileSmartSummaryCache.forContext(context), ::isAppInForeground)
    }

    var status by remember { mutableStateOf<NanoStatus?>(null) }
    LaunchedEffect(Unit) { status = engine.status() }
    val st = status ?: return
    if (!SmartSummaryLogic.isSupported(st)) return

    var ui by remember(articleId) {
        mutableStateOf<SmartUi>(
            when (st) {
                NanoStatus.DOWNLOADABLE -> SmartUi.OfferDownload
                NanoStatus.DOWNLOADING -> SmartUi.Downloading(null)
                else -> SmartUi.Ready
            }
        )
    }
    // Show a cached summary straight away (no model call).
    LaunchedEffect(articleId, paragraphs, st) {
        if (st == NanoStatus.AVAILABLE && ui is SmartUi.Ready) {
            val input = SmartSummaryLogic.prepareInput(title, paragraphs)
            if (input.problem == null) {
                val cached = withContext(Dispatchers.IO) {
                    try { FileSmartSummaryCache.forContext(context).get(articleId, SmartSummaryLogic.hash(input.text)) } catch (_: Exception) { null }
                }
                if (!cached.isNullOrBlank() && ui is SmartUi.Ready) ui = SmartUi.Shown(cached, input.truncated)
            }
        }
    }

    fun generate() {
        ui = SmartUi.Generating
        scope.launch {
            ui = when (val r = engine.summarize(articleId, title, paragraphs)) {
                is SmartSummaryResult.Success -> SmartUi.Shown(r.summary, r.inputTruncated)
                is SmartSummaryResult.Fallback -> SmartUi.Fallback(r.message, canRetry = true)
            }
        }
    }

    fun startDownload() {
        ui = SmartUi.Downloading(null)
        scope.launch {
            val err = engine.download { p ->
                scope.launch { if (ui is SmartUi.Downloading) ui = SmartUi.Downloading(p) }
            }
            if (err != null) {
                ui = SmartUi.Fallback(err, canRetry = true)
            } else {
                val now = engine.status()
                status = now
                ui = if (now == NanoStatus.AVAILABLE) SmartUi.Ready else SmartUi.Downloading(null)
                if (now == NanoStatus.AVAILABLE) generate()
            }
        }
    }

    // While the system reports DOWNLOADING, re-check when the user taps "Check again" only.
    if (ui is SmartUi.Hidden) return

    Surface(
        color = colors.surface,
        shape = RoundedCornerShape(RegRadius.card),
        border = regBorder(),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(RegSpacing.md), verticalArrangement = Arrangement.spacedBy(RegSpacing.sm)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(RegSpacing.sm)) {
                Text("Smart summary", style = MaterialTheme.typography.titleSmall, color = colors.onSurface)
                OriginBadge("On-device AI", sem.accentContainer, sem.accent)
            }
            when (val s = ui) {
                SmartUi.Hidden, SmartUi.Checking -> {}
                SmartUi.OfferDownload -> {
                    Text(
                        "Your phone supports summaries written by Gemini Nano, processed on this device. The model downloads once.",
                        style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
                    )
                    Button(
                        onClick = { startDownload() },
                        shape = RoundedCornerShape(RegRadius.button),
                        modifier = Modifier.defaultMinSize(minHeight = RegSpacing.minTouchTarget),
                    ) { Text("Download AI model") }
                }
                is SmartUi.Downloading -> {
                    val p = s.progress
                    val frac = p?.fraction
                    if (frac != null) {
                        LinearProgressIndicator(progress = { frac }, modifier = Modifier.fillMaxWidth())
                        Text(
                            "Downloading AI model: " + formatBytes(p.bytesDownloaded) + " of " + formatBytes(p.totalBytes) +
                                " (" + (frac * 100).toInt() + "%)",
                            style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
                        )
                    } else {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                        Text(
                            if (p != null && p.bytesDownloaded > 0) "Downloading AI model: " + formatBytes(p.bytesDownloaded) + " so far"
                            else "The AI model is downloading. This can take a while on first use.",
                            style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
                        )
                    }
                    if (p == null) {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    val now = engine.status()
                                    status = now
                                    ui = when (now) {
                                        NanoStatus.AVAILABLE -> SmartUi.Ready
                                        NanoStatus.DOWNLOADABLE -> SmartUi.OfferDownload
                                        NanoStatus.DOWNLOADING -> SmartUi.Downloading(null)
                                        NanoStatus.UNAVAILABLE -> SmartUi.Hidden
                                    }
                                }
                            },
                            shape = RoundedCornerShape(RegRadius.button),
                            modifier = Modifier.defaultMinSize(minHeight = RegSpacing.minTouchTarget),
                        ) { Text("Check again") }
                    }
                }
                SmartUi.Ready -> {
                    Text(
                        "Generate a short AI summary of the official text on this phone. Always check the official source.",
                        style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
                    )
                    OutlinedButton(
                        onClick = { generate() },
                        shape = RoundedCornerShape(RegRadius.button),
                        modifier = Modifier.defaultMinSize(minHeight = RegSpacing.minTouchTarget),
                    ) { Text("Generate Smart summary") }
                }
                SmartUi.Generating -> {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(RegSpacing.sm)) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text("Generating on-device summary…", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                }
                is SmartUi.Shown -> {
                    Text(SmartSummaryLogic.AI_LABEL, style = MaterialTheme.typography.labelSmall, color = sem.important)
                    for (line in s.summary.lines().map { it.trim() }.filter { it.isNotEmpty() }) {
                        Text(line, style = MaterialTheme.typography.bodyMedium, color = colors.onSurface)
                    }
                    if (s.truncated) {
                        Text("Only the first part of this long document was summarised.", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                    }
                    Text("Not agency guidance or an official interpretation.", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                    if (SafeUrls.isSafeExternalUrl(sourceUrl)) {
                        TextButton(
                            onClick = { openInCustomTab(context, sourceUrl, dark) },
                            modifier = Modifier.defaultMinSize(minHeight = RegSpacing.minTouchTarget),
                        ) { Text("Check the official source") }
                    }
                }
                is SmartUi.Fallback -> {
                    Text(s.message, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    if (s.canRetry) {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    val now = engine.status()
                                    status = now
                                    when (now) {
                                        NanoStatus.AVAILABLE -> generate()
                                        NanoStatus.DOWNLOADABLE -> ui = SmartUi.OfferDownload
                                        NanoStatus.DOWNLOADING -> ui = SmartUi.Downloading(null)
                                        NanoStatus.UNAVAILABLE -> ui = SmartUi.Hidden
                                    }
                                }
                            },
                            shape = RoundedCornerShape(RegRadius.button),
                            modifier = Modifier.defaultMinSize(minHeight = RegSpacing.minTouchTarget),
                        ) { Text("Try again") }
                    }
                }
            }
        }
    }
}

private fun formatBytes(b: Long): String = when {
    b < 1024L -> "$b B"
    b < 1024L * 1024L -> String.format(Locale.US, "%.0f KB", b / 1024.0)
    else -> String.format(Locale.US, "%.1f MB", b / (1024.0 * 1024.0))
}
