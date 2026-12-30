package com.fdaranews.app

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.file.Files

class FeaturesV33Test {
    @Test fun marketLibraryJsonValidAndHasOfficialLinks() {
        val f = File("src/main/assets/market_library.json")
        val file = if (f.exists()) f else File("app/src/main/assets/market_library.json")
        assertTrue("market_library.json should exist", file.exists())
        val data = MarketLibrary.parse(file.readText())
        assertEquals("30-Dec-2026", data.lastVerified)
        assertTrue(data.disclaimer.contains("Reference only"))
        assertTrue(data.markets.size >= 7)
        val ids = data.markets.map { it.id }.toSet()
        for (req in listOf("us-fda", "eu-ema", "uk-mhra", "ca-hc", "au-tga", "in-cdsco", "who-pq")) {
            assertTrue("Missing market " + req, req in ids)
        }
        for (m in data.markets) {
            assertTrue(m.market.isNotBlank())
            assertTrue(m.postApprovalFramework.isNotBlank())
            assertTrue("Links required for " + m.id, m.links.isNotEmpty())
            for (l in m.links) {
                assertTrue("URL must be https: " + l.url, l.url.startsWith("https://"))
            }
        }
        assertTrue(MarketLibrary.filter(data.markets, "CBE-30").any { it.id == "us-fda" })
        assertTrue(MarketLibrary.filter(data.markets, "Type IB").any { it.id == "eu-ema" })
    }

    @Test fun criticalAlertDedupeFiltersOnlyUnseenCritical() {
        val c1 = NewsItem("id1", "Class I Recall", "https://fda.gov/1", "FDA Recalls", 1000L, "s", Categories.SAFETY, agency = "FDA", priority = Priority.CRITICAL)
        val c2 = NewsItem("id2", "Drug Safety Alert", "https://fda.gov/2", "MedWatch", 2000L, "s", Categories.SAFETY, agency = "FDA", priority = Priority.CRITICAL)
        val dup = c2.copy(title = "Duplicate")
        val info = NewsItem("id3", "Routine Update", "https://fda.gov/3", "CDER", 3000L, "s", Categories.OTHER, agency = "FDA", priority = Priority.INFO)
        val res = CriticalAlertLogic.filterNewCritical(listOf(c1, c2, dup, info), setOf("id1"))
        assertEquals(listOf("id2"), res.map { it.id })
    }

    @Test fun quietHoursWrapAroundAndDisabled() {
        assertFalse(CriticalAlertLogic.isInQuietHours(23, enabled = false, startHour = 22, endHour = 7))
        assertTrue(CriticalAlertLogic.isInQuietHours(22, enabled = true, startHour = 22, endHour = 7))
        assertTrue(CriticalAlertLogic.isInQuietHours(0, enabled = true, startHour = 22, endHour = 7))
        assertTrue(CriticalAlertLogic.isInQuietHours(6, enabled = true, startHour = 22, endHour = 7))
        assertFalse(CriticalAlertLogic.isInQuietHours(7, enabled = true, startHour = 22, endHour = 7))
        assertFalse(CriticalAlertLogic.isInQuietHours(15, enabled = true, startHour = 22, endHour = 7))
        // Daytime range
        assertTrue(CriticalAlertLogic.isInQuietHours(13, enabled = true, startHour = 12, endHour = 14))
        assertFalse(CriticalAlertLogic.isInQuietHours(14, enabled = true, startHour = 12, endHour = 14))
    }

    @Test fun versionJsonParseAndCompare() {
        val json = """{"versionCode":12,"versionName":"3.4.0","apkUrl":"https://regpulse-app.web.app/app/RegPulse-3.4.0-release.apk","notes":"New features","minSupported":10}"""
        val r = AppUpdater.parseVersionJson(json)
        assertNotNull(r)
        assertEquals(12, r!!.versionCode)
        assertTrue(AppUpdater.isUpdateAvailable(11, r))
        assertFalse(AppUpdater.isUpdateAvailable(12, r))
        assertFalse(AppUpdater.isBelowMinSupported(11, r))
        assertTrue(AppUpdater.isBelowMinSupported(9, r))
        assertTrue(AppUpdater.shouldAutoCheck(0L, 12L * 60 * 60 * 1000))
        assertFalse(AppUpdater.shouldAutoCheck(1000L, 1000L + 60 * 60 * 1000))
    }

    @Test fun offlineArticleCacheLruEvictsByCountAndBytes() {
        val dir = Files.createTempDirectory("rp_offline_test").toFile()
        try {
            val cache = OfflineArticleCache(dir, maxArticles = 2, maxBytes = 1024L * 1024L)
            val a1 = ArticleContent("One", listOf("Alpha"), "https://example.com/1")
            val a2 = ArticleContent("Two", listOf("Beta"), "https://example.com/2")
            val a3 = ArticleContent("Three", listOf("Gamma"), "https://example.com/3")
            cache.put("a1", a1, nowMillis = 100L)
            cache.put("a2", a2, nowMillis = 200L)
            // Touch a1 so a2 becomes least recently used
            assertNotNull(cache.get("a1", nowMillis = 300L))
            cache.put("a3", a3, nowMillis = 400L)
            assertTrue(cache.has("a1"))
            assertFalse(cache.has("a2"))
            assertTrue(cache.has("a3"))
            assertEquals(2, cache.stats().count)

            // Byte-cap eviction test
            val dir2 = Files.createTempDirectory("rp_offline_bytes").toFile()
            val smallCache = OfflineArticleCache(dir2, maxArticles = 50, maxBytes = 500L)
            val bigText = "X".repeat(320)
            smallCache.put("b1", ArticleContent("B1", listOf(bigText), "https://example.com/b1"), nowMillis = 100L)
            smallCache.put("b2", ArticleContent("B2", listOf(bigText), "https://example.com/b2"), nowMillis = 200L)
            assertFalse(smallCache.has("b1"))
            assertTrue(smallCache.has("b2"))
            dir2.deleteRecursively()
        } finally {
            dir.deleteRecursively()
        }
    }
}
