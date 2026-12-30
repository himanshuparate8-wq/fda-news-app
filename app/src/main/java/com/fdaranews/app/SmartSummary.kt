package com.fdaranews.app

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import java.security.MessageDigest

/** Runtime availability of the on-device Gemini Nano summarization feature. */
enum class NanoStatus { UNAVAILABLE, DOWNLOADABLE, DOWNLOADING, AVAILABLE }

/** Progress of the one-time on-device model download. totalBytes <= 0 means the total is unknown. */
data class DownloadProgress(val bytesDownloaded: Long, val totalBytes: Long) {
    /** Fraction in 0..1, or null when the total size is unknown (show indeterminate progress). */
    val fraction: Float?
        get() = if (totalBytes > 0L) (bytesDownloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else null
}

/** Error raised by the on-device summarizer, carrying the ML Kit GenAiException error code when known. */
class NanoException(val errorCode: Int, message: String? = null, cause: Throwable? = null) : Exception(message, cause)

/** ML Kit GenAiException error codes (com.google.mlkit.genai.common.GenAiException.ErrorCode). */
object NanoErrorCodes {
    const val UNKNOWN = 0
    const val CANCELLED = 7
    const val NOT_AVAILABLE = 8
    const val BUSY = 9
    const val REQUEST_TOO_LARGE = 12
    const val NOT_SUPPORTED = 16
    // Added after genai-common 1.0.0-beta1, so matched by value for compatibility.
    const val PER_APP_BATTERY_USE_QUOTA_EXCEEDED = 27
    const val BACKGROUND_USE_BLOCKED = 30
    const val NOT_ENOUGH_DISK_SPACE = 501
    const val FEATURE_NOT_FOUND = 606
    const val AICORE_INCOMPATIBLE = -101
}

/**
 * Abstraction over the ML Kit GenAI summarizer so the logic can be unit-tested with a fake.
 * All calls must be made while the app is in the foreground and after a user action.
 */
interface OnDeviceSummarizer {
    suspend fun checkStatus(): NanoStatus
    /** Downloads the feature; reports progress; returns when the download finished or throws. */
    suspend fun download(onProgress: (DownloadProgress) -> Unit)
    suspend fun summarize(text: String): String
    fun close() {}
}

/** Local cache of generated smart summaries, keyed by article id. */
interface SmartSummaryCache {
    fun get(articleId: String, inputHash: String): String?
    fun put(articleId: String, inputHash: String, summary: String)
}

sealed class SmartSummaryResult {
    data class Success(val summary: String, val fromCache: Boolean, val inputTruncated: Boolean) : SmartSummaryResult()
    /** Smart summary not produced; the existing extractive summary stays on screen, plus [message]. */
    data class Fallback(val message: String, val reason: String) : SmartSummaryResult()
}

/** Pure helpers: input preparation, language check, UI visibility and error mapping. */
object SmartSummaryLogic {
    const val AI_LABEL = "AI summary (on-device, Gemini Nano) — may be inaccurate; check the official source"
    const val MIN_INPUT_CHARS = 400
    /** Conservative character cap for the API's ~4000-token input limit (API auto-truncation is also enabled). */
    const val MAX_INPUT_CHARS = 12_000

    const val MSG_BUSY = "The on-device AI is busy right now. Showing the extracted summary — try Smart summary again shortly."
    const val MSG_QUOTA = "The on-device AI paused to save battery. Showing the extracted summary — try again later."
    const val MSG_BACKGROUND = "Smart summary only runs while RegPulse is open on screen. Showing the extracted summary."
    const val MSG_TOO_SHORT = "This update has too little text for an on-device AI summary. Showing the extracted summary."
    const val MSG_NOT_ENGLISH = "Smart summary supports English text only. Showing the extracted summary."
    const val MSG_GENERIC = "Smart summary couldn't be generated. Showing the extracted summary."
    const val MSG_DOWNLOAD_FAILED = "The on-device AI model couldn't be downloaded. Showing the extracted summary — try again later."
    const val MSG_NO_SPACE = "Not enough free storage to download the on-device AI model. Showing the extracted summary."

    /** The Smart summary option is shown only when the device supports the feature. */
    fun isSupported(status: NanoStatus): Boolean = status != NanoStatus.UNAVAILABLE

    fun needsDownload(status: NanoStatus): Boolean = status == NanoStatus.DOWNLOADABLE

    /** Rough English check: English-only feature; skip text that is mostly non-Latin letters. */
    fun isProbablyEnglish(text: String): Boolean {
        var latin = 0
        var other = 0
        for (ch in text) {
            if (!ch.isLetter()) continue
            if (ch.code < 0x0250) latin++ else other++
        }
        val total = latin + other
        return total == 0 || latin.toDouble() / total >= 0.85
    }

    data class PreparedInput(val text: String, val truncated: Boolean, val problem: String?)

    /** Builds the model input from the fetched article text (title + paragraphs). */
    fun prepareInput(title: String, paragraphs: List<String>): PreparedInput {
        val body = (listOf(title.trim()) + paragraphs.map { it.trim().removePrefix("• ").trim() })
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString("\n")
        if (!isProbablyEnglish(body)) return PreparedInput(body, false, MSG_NOT_ENGLISH)
        if (body.length < MIN_INPUT_CHARS) return PreparedInput(body, false, MSG_TOO_SHORT)
        if (body.length <= MAX_INPUT_CHARS) return PreparedInput(body, false, null)
        var cut = body.substring(0, MAX_INPUT_CHARS)
        val lastBreak = maxOf(cut.lastIndexOf('\n'), cut.lastIndexOf(". "))
        if (lastBreak > MAX_INPUT_CHARS / 2) cut = cut.substring(0, lastBreak + 1)
        return PreparedInput(cut.trim(), true, null)
    }

    fun hash(text: String): String {
        val d = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
        return d.take(12).joinToString("") { "%02x".format(it) }
    }

    /** User-facing fallback message for an error code. */
    fun fallbackMessage(code: Int): String = when (code) {
        NanoErrorCodes.BUSY -> MSG_BUSY
        NanoErrorCodes.PER_APP_BATTERY_USE_QUOTA_EXCEEDED -> MSG_QUOTA
        NanoErrorCodes.BACKGROUND_USE_BLOCKED -> MSG_BACKGROUND
        NanoErrorCodes.REQUEST_TOO_LARGE -> MSG_GENERIC
        else -> MSG_GENERIC
    }

    /** Expected fallbacks are not reported; anything else is logged non-fatally. */
    fun shouldReport(code: Int): Boolean = code !in setOf(
        NanoErrorCodes.BUSY,
        NanoErrorCodes.PER_APP_BATTERY_USE_QUOTA_EXCEEDED,
        NanoErrorCodes.BACKGROUND_USE_BLOCKED,
        NanoErrorCodes.CANCELLED,
    )

    fun downloadFailureMessage(code: Int): String =
        if (code == NanoErrorCodes.NOT_ENOUGH_DISK_SPACE) MSG_NO_SPACE else MSG_DOWNLOAD_FAILED
}

/**
 * Orchestrates cache lookup, foreground check, BUSY backoff and fallback for Smart summary.
 * Never throws for model errors; returns a [SmartSummaryResult].
 */
class SmartSummaryEngine(
    private val summarizer: OnDeviceSummarizer,
    private val cache: SmartSummaryCache,
    private val isForeground: () -> Boolean,
    private val report: (String, Throwable) -> Unit = { tag, e -> SafeLog.recordNonFatal(tag, e) },
    private val busyRetries: Int = 2,
    private val busyBackoffMs: Long = 1_500L,
    private val sleeper: suspend (Long) -> Unit = { delay(it) },
) {
    suspend fun status(): NanoStatus = try {
        summarizer.checkStatus()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        val code = (e as? NanoException)?.errorCode ?: NanoErrorCodes.UNKNOWN
        // Unsupported devices commonly fail the status check (no AICore); that is expected.
        val expectedUnsupported = code in setOf(
            NanoErrorCodes.NOT_AVAILABLE, NanoErrorCodes.NOT_SUPPORTED,
            NanoErrorCodes.FEATURE_NOT_FOUND, NanoErrorCodes.AICORE_INCOMPATIBLE,
        )
        if (!expectedUnsupported) report("SmartSummary.status", SanitizedNanoError(code, e))
        NanoStatus.UNAVAILABLE
    }

    /** @return null on success, otherwise a fallback message. */
    suspend fun download(onProgress: (DownloadProgress) -> Unit): String? {
        if (!isForeground()) return SmartSummaryLogic.MSG_BACKGROUND
        return try {
            summarizer.download(onProgress)
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val code = (e as? NanoException)?.errorCode ?: NanoErrorCodes.UNKNOWN
            if (SmartSummaryLogic.shouldReport(code)) report("SmartSummary.download", SanitizedNanoError(code, e))
            SmartSummaryLogic.downloadFailureMessage(code)
        }
    }

    suspend fun summarize(articleId: String, title: String, paragraphs: List<String>): SmartSummaryResult {
        val input = SmartSummaryLogic.prepareInput(title, paragraphs)
        if (input.problem != null) return SmartSummaryResult.Fallback(input.problem, "input")
        val h = SmartSummaryLogic.hash(input.text)
        val cached = try { cache.get(articleId, h) } catch (e: Exception) {
            report("SmartSummary.cacheRead", e); null
        }
        if (!cached.isNullOrBlank()) return SmartSummaryResult.Success(cached, fromCache = true, inputTruncated = input.truncated)

        if (!isForeground()) return SmartSummaryResult.Fallback(SmartSummaryLogic.MSG_BACKGROUND, "background")

        var attempt = 0
        while (true) {
            try {
                val out = summarizer.summarize(input.text).trim()
                if (out.isBlank()) return SmartSummaryResult.Fallback(SmartSummaryLogic.MSG_GENERIC, "empty")
                try { cache.put(articleId, h, out) } catch (e: Exception) { report("SmartSummary.cacheWrite", e) }
                return SmartSummaryResult.Success(out, fromCache = false, inputTruncated = input.truncated)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val code = (e as? NanoException)?.errorCode ?: NanoErrorCodes.UNKNOWN
                if (code == NanoErrorCodes.BUSY && attempt < busyRetries) {
                    attempt++
                    sleeper(busyBackoffMs * attempt)
                    if (!isForeground()) return SmartSummaryResult.Fallback(SmartSummaryLogic.MSG_BACKGROUND, "background")
                    continue
                }
                if (SmartSummaryLogic.shouldReport(code)) report("SmartSummary.summarize", SanitizedNanoError(code, e))
                return SmartSummaryResult.Fallback(SmartSummaryLogic.fallbackMessage(code), "error_" + code)
            }
        }
    }
}

/**
 * Crashlytics-safe wrapper: keeps the error code and stack trace but drops the original
 * exception message, which could echo request content.
 */
class SanitizedNanoError(code: Int, original: Throwable) :
    Exception("On-device summarizer error (code " + code + ", " + original.javaClass.simpleName + ")") {
    init {
        stackTrace = original.stackTrace
    }
}
