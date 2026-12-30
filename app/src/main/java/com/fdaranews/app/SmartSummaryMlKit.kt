package com.fdaranews.app

import android.app.ActivityManager
import android.content.Context
import com.google.common.util.concurrent.ListenableFuture
import com.google.mlkit.genai.common.DownloadCallback
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.common.GenAiException
import com.google.mlkit.genai.summarization.Summarization
import com.google.mlkit.genai.summarization.SummarizationRequest
import com.google.mlkit.genai.summarization.Summarizer
import com.google.mlkit.genai.summarization.SummarizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ExecutionException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** ML Kit GenAI Summarization (Gemini Nano via AICore). Created lazily, only from foreground UI. */
class MlKitNanoSummarizer(context: Context) : OnDeviceSummarizer {
    private val appContext = context.applicationContext
    private var client: Summarizer? = null

    private fun summarizer(): Summarizer = client ?: Summarization.getClient(
        SummarizerOptions.builder(appContext)
            .setInputType(SummarizerOptions.InputType.ARTICLE)
            .setOutputType(SummarizerOptions.OutputType.THREE_BULLETS)
            .setLanguage(SummarizerOptions.Language.ENGLISH)
            .setLongInputAutoTruncationEnabled(true)
            .build()
    ).also { client = it }

    override suspend fun checkStatus(): NanoStatus = wrap {
        when (summarizer().checkFeatureStatus().awaitValue()) {
            FeatureStatus.AVAILABLE -> NanoStatus.AVAILABLE
            FeatureStatus.DOWNLOADABLE -> NanoStatus.DOWNLOADABLE
            FeatureStatus.DOWNLOADING -> NanoStatus.DOWNLOADING
            else -> NanoStatus.UNAVAILABLE
        }
    }

    override suspend fun download(onProgress: (DownloadProgress) -> Unit) = wrap {
        var total = 0L
        summarizer().downloadFeature(object : DownloadCallback {
            override fun onDownloadStarted(bytesToDownload: Long) {
                total = bytesToDownload
                onProgress(DownloadProgress(0L, total))
            }
            override fun onDownloadProgress(totalBytesDownloaded: Long) {
                onProgress(DownloadProgress(totalBytesDownloaded, total))
            }
            override fun onDownloadCompleted() {
                onProgress(DownloadProgress(if (total > 0) total else 0L, total))
            }
            override fun onDownloadFailed(e: GenAiException) {
                // Failure is also delivered through the returned future.
            }
        }).awaitValue()
        Unit
    }

    override suspend fun summarize(text: String): String = wrap {
        summarizer().runInference(SummarizationRequest.builder(text).build()).awaitValue().summary.orEmpty()
    }

    override fun close() {
        try { client?.close() } catch (_: Exception) {}
        client = null
    }

    private suspend fun <T> wrap(block: suspend () -> T): T = try {
        block()
    } catch (e: NanoException) {
        throw e
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        throw NanoException(findGenAiCode(e), e.javaClass.simpleName, e)
    }

    private fun findGenAiCode(t: Throwable?): Int {
        var c = t
        var depth = 0
        while (c != null && depth < 8) {
            if (c is GenAiException) return c.errorCode
            c = c.cause
            depth++
        }
        return NanoErrorCodes.UNKNOWN
    }
}

private suspend fun <T> ListenableFuture<T>.awaitValue(): T = suspendCancellableCoroutine { cont ->
    addListener({
        try {
            cont.resume(get())
        } catch (e: ExecutionException) {
            cont.resumeWithException(e.cause ?: e)
        } catch (e: Exception) {
            cont.resumeWithException(e)
        }
    }, Runnable::run)
    cont.invokeOnCancellation { cancel(false) }
}

/** True when this app's process is in the foreground (visible / interacting). */
fun isAppInForeground(): Boolean {
    val info = ActivityManager.RunningAppProcessInfo()
    ActivityManager.getMyMemoryState(info)
    return info.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
}

/** File-backed cache of smart summaries, one JSON file per article id. */
class FileSmartSummaryCache(private val dir: File, private val maxEntries: Int = 200) : SmartSummaryCache {
    private fun fileFor(id: String) = File(dir, id.replace(Regex("[^A-Za-z0-9_-]"), "_").take(80) + ".json")

    @Synchronized
    override fun get(articleId: String, inputHash: String): String? {
        val f = fileFor(articleId)
        if (!f.exists()) return null
        val o = JSONObject(f.readText())
        if (o.optString("hash") != inputHash) return null
        f.setLastModified(System.currentTimeMillis())
        return o.optString("summary").ifBlank { null }
    }

    @Synchronized
    override fun put(articleId: String, inputHash: String, summary: String) {
        if (!dir.exists()) dir.mkdirs()
        val f = fileFor(articleId)
        val tmp = File(dir, f.name + ".tmp")
        tmp.writeText(JSONObject().put("hash", inputHash).put("summary", summary).put("savedAt", System.currentTimeMillis()).toString())
        if (!tmp.renameTo(f)) { f.writeText(tmp.readText()); tmp.delete() }
        val files = dir.listFiles { x -> x.name.endsWith(".json") } ?: return
        if (files.size > maxEntries) {
            files.sortedBy { it.lastModified() }.take(files.size - maxEntries).forEach { it.delete() }
        }
    }

    @Synchronized
    fun clear() {
        dir.listFiles()?.forEach { it.delete() }
    }

    companion object {
        fun forContext(context: Context) = FileSmartSummaryCache(File(context.applicationContext.filesDir, "smart_summaries"))
    }
}
