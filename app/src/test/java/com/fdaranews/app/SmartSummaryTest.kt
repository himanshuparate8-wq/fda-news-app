package com.fdaranews.app

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SmartSummaryTest {
    @get:Rule val tmp = TemporaryFolder()

    private val englishParas = listOf(
        "The agency published a draft guidance on stability testing for generic products and invited comments within 60 days.",
        "Applicants should submit comments through the official portal before the stated deadline to be considered.",
        "The draft describes recommended storage conditions, testing intervals and reporting of out-of-specification results.",
        "Sponsors are encouraged to review the document and assess whether current stability protocols need revision.",
    )

    private class Fake(
        var status: NanoStatus = NanoStatus.AVAILABLE,
        var statusError: Exception? = null,
        val results: ArrayDeque<Any> = ArrayDeque(),
        var downloadError: Exception? = null,
    ) : OnDeviceSummarizer {
        var summarizeCalls = 0
        var lastInput: String? = null
        override suspend fun checkStatus(): NanoStatus { statusError?.let { throw it }; return status }
        override suspend fun download(onProgress: (DownloadProgress) -> Unit) {
            onProgress(DownloadProgress(50, 100)); downloadError?.let { throw it }; onProgress(DownloadProgress(100, 100))
        }
        override suspend fun summarize(text: String): String {
            summarizeCalls++; lastInput = text
            val r = if (results.isEmpty()) "• Summary bullet" else results.removeFirst()
            if (r is Exception) throw r
            return r as String
        }
    }

    private class MemCache : SmartSummaryCache {
        val map = HashMap<String, Pair<String, String>>()
        override fun get(articleId: String, inputHash: String) = map[articleId]?.takeIf { it.first == inputHash }?.second
        override fun put(articleId: String, inputHash: String, summary: String) { map[articleId] = inputHash to summary }
    }

    private val reported = ArrayList<Pair<String, Throwable>>()
    private fun engine(f: Fake, cache: SmartSummaryCache = MemCache(), fg: Boolean = true) =
        SmartSummaryEngine(f, cache, { fg }, { tag, e -> reported.add(tag to e) }, busyRetries = 2, busyBackoffMs = 1, sleeper = {})

    // ---- availability-state UI logic ----
    @Test fun optionHiddenOnlyWhenUnavailable() {
        assertFalse(SmartSummaryLogic.isSupported(NanoStatus.UNAVAILABLE))
        assertTrue(SmartSummaryLogic.isSupported(NanoStatus.DOWNLOADABLE))
        assertTrue(SmartSummaryLogic.isSupported(NanoStatus.DOWNLOADING))
        assertTrue(SmartSummaryLogic.isSupported(NanoStatus.AVAILABLE))
        assertTrue(SmartSummaryLogic.needsDownload(NanoStatus.DOWNLOADABLE))
        assertFalse(SmartSummaryLogic.needsDownload(NanoStatus.AVAILABLE))
    }

    @Test fun statusCheckFailureHidesOption() = runBlocking {
        val f = Fake(statusError = NanoException(NanoErrorCodes.NOT_AVAILABLE))
        assertEquals(NanoStatus.UNAVAILABLE, engine(f).status())
        assertTrue("unsupported device must not spam Crashlytics", reported.isEmpty())
    }

    @Test fun unexpectedStatusErrorIsReportedAndHidesOption() = runBlocking {
        val f = Fake(statusError = NanoException(NanoErrorCodes.UNKNOWN))
        assertEquals(NanoStatus.UNAVAILABLE, engine(f).status())
        assertEquals(1, reported.size)
    }

    @Test fun downloadProgressIsHonest() {
        assertEquals(0.5f, DownloadProgress(50, 100).fraction!!, 0.001f)
        assertNull("unknown total must not invent a percentage", DownloadProgress(50, 0).fraction)
        assertEquals(1f, DownloadProgress(150, 100).fraction!!, 0.001f)
    }

    @Test fun downloadFailureFallsBackWithMessage() = runBlocking {
        val f = Fake(downloadError = NanoException(NanoErrorCodes.NOT_ENOUGH_DISK_SPACE))
        assertEquals(SmartSummaryLogic.MSG_NO_SPACE, engine(f).download {})
        val g = Fake(downloadError = NanoException(NanoErrorCodes.UNKNOWN))
        assertEquals(SmartSummaryLogic.MSG_DOWNLOAD_FAILED, engine(g).download {})
        assertEquals("both download failures are unexpected, so both are reported", 2, reported.size)
    }

    // ---- input handling ----
    @Test fun shortAndNonEnglishInputFallBackWithoutCallingModel() = runBlocking {
        val f = Fake()
        val short = engine(f).summarize("a", "Short title", listOf("Tiny."))
        assertEquals(SmartSummaryLogic.MSG_TOO_SHORT, (short as SmartSummaryResult.Fallback).message)
        val jp = engine(f).summarize("b", "ガイダンス", List(10) { "厚生労働省は医薬品の承認審査に関する新しい通知を発表しました。詳細は公式サイトをご覧ください。" })
        assertEquals(SmartSummaryLogic.MSG_NOT_ENGLISH, (jp as SmartSummaryResult.Fallback).message)
        assertEquals(0, f.summarizeCalls)
    }

    @Test fun longInputIsTruncated() {
        val paras = List(400) { "Paragraph $it describes a regulatory requirement for applicants in detail and at length." }
        val p = SmartSummaryLogic.prepareInput("Long guidance", paras)
        assertTrue(p.truncated)
        assertTrue(p.text.length <= SmartSummaryLogic.MAX_INPUT_CHARS)
        assertNull(p.problem)
    }

    // ---- fallback paths ----
    @Test fun successIsCachedPerArticle() = runBlocking {
        val f = Fake()
        val cache = MemCache()
        val r1 = engine(f, cache).summarize("id1", "Draft guidance", englishParas) as SmartSummaryResult.Success
        assertFalse(r1.fromCache)
        val r2 = engine(f, cache).summarize("id1", "Draft guidance", englishParas) as SmartSummaryResult.Success
        assertTrue(r2.fromCache)
        assertEquals(r1.summary, r2.summary)
        assertEquals(1, f.summarizeCalls)
    }

    @Test fun busyRetriesWithBackoffThenSucceeds() = runBlocking {
        val f = Fake(results = ArrayDeque(listOf(NanoException(NanoErrorCodes.BUSY), "• ok")))
        val r = engine(f).summarize("id", "Draft guidance", englishParas)
        assertTrue(r is SmartSummaryResult.Success)
        assertEquals(2, f.summarizeCalls)
        assertTrue(reported.isEmpty())
    }

    @Test fun busyGivesUpAndFallsBack() = runBlocking {
        val f = Fake(results = ArrayDeque(listOf(NanoException(9), NanoException(9), NanoException(9), NanoException(9))))
        val r = engine(f).summarize("id", "Draft guidance", englishParas) as SmartSummaryResult.Fallback
        assertEquals(SmartSummaryLogic.MSG_BUSY, r.message)
        assertEquals(3, f.summarizeCalls)
        assertTrue(reported.isEmpty())
    }

    @Test fun batteryQuotaFallsBack() = runBlocking {
        val f = Fake(results = ArrayDeque(listOf(NanoException(NanoErrorCodes.PER_APP_BATTERY_USE_QUOTA_EXCEEDED))))
        val r = engine(f).summarize("id", "Draft guidance", englishParas) as SmartSummaryResult.Fallback
        assertEquals(SmartSummaryLogic.MSG_QUOTA, r.message)
        assertEquals(1, f.summarizeCalls)
        assertTrue(reported.isEmpty())
    }

    @Test fun backgroundBlockedFallsBack() = runBlocking {
        val f = Fake(results = ArrayDeque(listOf(NanoException(NanoErrorCodes.BACKGROUND_USE_BLOCKED))))
        val r = engine(f).summarize("id", "Draft guidance", englishParas) as SmartSummaryResult.Fallback
        assertEquals(SmartSummaryLogic.MSG_BACKGROUND, r.message)
    }

    @Test fun notInForegroundSkipsModelCall() = runBlocking {
        val f = Fake()
        val r = engine(f, fg = false).summarize("id", "Draft guidance", englishParas) as SmartSummaryResult.Fallback
        assertEquals(SmartSummaryLogic.MSG_BACKGROUND, r.message)
        assertEquals(0, f.summarizeCalls)
    }

    @Test fun otherErrorsFallBackAndAreReportedWithoutContent() = runBlocking {
        val f = Fake(results = ArrayDeque(listOf(NanoException(NanoErrorCodes.UNKNOWN, "secret article text"))))
        val r = engine(f).summarize("id", "Draft guidance", englishParas) as SmartSummaryResult.Fallback
        assertEquals(SmartSummaryLogic.MSG_GENERIC, r.message)
        assertEquals(1, reported.size)
        assertFalse(reported[0].second.message!!.contains("secret"))
    }

    @Test fun fileCacheRoundTripAndInvalidation() {
        val c = FileSmartSummaryCache(tmp.newFolder("smart"))
        assertNull(c.get("x/1", "h1"))
        c.put("x/1", "h1", "• cached")
        assertEquals("• cached", c.get("x/1", "h1"))
        assertNull("changed article text must not reuse an old summary", c.get("x/1", "h2"))
        c.clear()
        assertNull(c.get("x/1", "h1"))
    }

    @Test fun labelIsExplicitlyAiAndNotGuidance() {
        assertTrue(SmartSummaryLogic.AI_LABEL.startsWith("AI summary (on-device, Gemini Nano)"))
        assertTrue(SmartSummaryLogic.AI_LABEL.contains("may be inaccurate"))
        assertTrue(SmartSummaryLogic.AI_LABEL.contains("check the official source"))
    }
}
