package com.fdaranews.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.TimeUnit

class FeaturesV31Test {
    private fun res(name: String): String =
        javaClass.classLoader!!.getResourceAsStream(name)!!.bufferedReader().use { it.readText() }

    @Test fun parsesCdscoPublicNoticesFixture() {
        val html = res("fixture_cdsco_notices.html")
        val items = Feeds.parseCdscoTable(html, Feeds.CDSCO_PUBLIC_NOTICES_URL, "CDSCO Public Notices", Categories.GUIDANCE)
        assertTrue("Expected CDSCO items", items.isNotEmpty())
        assertTrue(items.all { it.agency == "CDSCO" })
        assertTrue(items.any { it.publishedMillis > 0L })
    }

    @Test fun parsesWhoNewsApiFixture() {
        val json = res("fixture_who_news.json")
        val items = Feeds.parseWhoNewsApi(json)
        assertTrue("Expected WHO news items", items.isNotEmpty())
        assertTrue(items.all { it.agency == "WHO" && it.url.startsWith("https://www.who.int/") })
        assertTrue(items.any { it.publishedMillis > 0L })
    }

    @Test fun parsesWhoMedicalProductAlertsFixture() {
        val html = res("fixture_who_alerts.html")
        val items = Feeds.parseWhoAlertsPage(html)
        assertTrue("Expected WHO alert items", items.isNotEmpty())
        assertTrue(items.all { it.agency == "WHO" && it.category == Categories.SAFETY })
    }

    @Test fun weeklyReportBuilds7DaySummary() {
        val now = System.currentTimeMillis()
        val recent1 = NewsItem("1", "FDA Safety Communication", "https://fda.gov/1", "MedWatch", now - TimeUnit.DAYS.toMillis(1), "", Categories.SAFETY, agency = "FDA", priority = Priority.CRITICAL)
        val recent2 = NewsItem("2", "MHRA Guidance", "https://gov.uk/2", "MHRA", now - TimeUnit.DAYS.toMillis(3), "", Categories.GUIDANCE, agency = "MHRA", priority = Priority.IMPORTANT)
        val old = NewsItem("3", "Old item", "https://fda.gov/3", "CDER", now - TimeUnit.DAYS.toMillis(14), "", Categories.OTHER, agency = "FDA", priority = Priority.INFO)
        val rep = WeeklyReport.build(listOf(recent1, recent2, old), now)
        assertEquals(2, rep.totalCount)
        assertEquals(1, rep.criticalCount)
        assertEquals(1, rep.importantCount)
        assertEquals(2, rep.topItems.size)
        assertEquals("1", rep.topItems.first().id)
    }

    @Test fun inviteCodeFormat() {
        val code = AccessRepo.generateCode()
        assertTrue(code.startsWith("RP-") && code.length == 9)
    }
}
