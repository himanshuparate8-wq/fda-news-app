
package com.fdaranews.app

import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class AgencyFeedsTest {
    private fun fixture(name: String) = javaClass.classLoader!!.getResource("fixture_$name.xml")!!.readText()

    @Test fun healthCanadaRss() {
        val src = Feeds.SOURCES.first { it.agency == "Health Canada" && it.name.startsWith("Health products") }
        val items = Feeds.relevantItems(fixture("hc_recall"), src)
        assertEquals(3, items.size)
        assertTrue(items.all { it.agency == "Health Canada" && it.url.startsWith("https://recalls-rappels.canada.ca/") })
        assertEquals("Nitrogen NF: Affected lot was released to market without adequate testing.", items[0].title)
        assertEquals(LocalDateTime.parse("2026-12-24T12:00:00").atZone(ZoneId.of("America/Toronto")).toInstant().toEpochMilli(), items[0].publishedMillis)
        assertEquals(Categories.SAFETY, items[0].category)
    }

    @Test fun healthCanadaAtom() {
        val src = Feeds.SOURCES.first { it.name == "Drug products" }
        val items = Feeds.relevantItems(fixture("hc_prod"), src)
        assertEquals(15, items.size)
        assertTrue(items.all { it.agency == "Health Canada" && it.publishedMillis > 0 && (it.url.startsWith("https://www.canada.ca/") || it.url.startsWith("https://dhpp.hpfb-dgpsa.ca/")) })
        assertEquals("Monthly update to the submissions under review lists", items[0].title)
        assertTrue(items[0].snippet.contains("drug submissions"))
        assertEquals(Feeds.parseDate("2025-09-10T08:19:00-04:00"), Feeds.parseDate("2025-09-10T8:19:00-04:00"))
        assertTrue(Feeds.parseDate("2025-09-10T8:19:00-04:00") > 0)
    }

    @Test fun emaRssAndFiltering() {
        val src = Feeds.SOURCES.first { it.agency == "EMA" }
        val all = Feeds.parseRss(fixture("ema_news"), src)
        val kept = Feeds.relevantItems(fixture("ema_news"), src)
        assertEquals(13, all.size)
        assertTrue(all.all { it.agency == "EMA" && it.publishedMillis > 0 && it.url.startsWith("https://www.ema.europa.eu/") })
        assertTrue(kept.isNotEmpty())
        assertFalse(kept.any { it.title == "EMA recommends first veterinary therapeutic vaccine for EU-wide authorisation" })
        assertFalse(Categories.isAgencyMedicineRelated(all[0].copy(title = "Medical device recall")))
        assertTrue(Categories.isAgencyMedicineRelated(all[0].copy(title = "Type II variation for a medicine")))
    }

    @Test fun agencyClassificationAndCache() {
        assertEquals(Categories.LIFECYCLE, Categories.classify("Type II variation", "", Categories.OTHER))
        assertEquals(Categories.SAFETY, Categories.classify("PRAC", "", Categories.OTHER))
        assertEquals(Categories.ANDA, Categories.classify("ARTG DIN CHMP", "", Categories.OTHER))
        assertEquals(Categories.APPROVALS, Categories.classify("NOC", "", Categories.OTHER))
        val src = Feeds.SOURCES.first { it.agency == "EMA" }
        val item = Feeds.parseRss(fixture("ema_news"), src)[0]
        assertEquals(item, Store.fromJson(Store.toJson(item)))
        val old = Store.toJson(item)
        old.remove("agency")
        assertEquals("FDA", Store.fromJson(old).agency)
    }

    @Test fun liveAllAgencyFeeds() {
        assumeTrue(System.getenv("LIVE_FDA") == "1")
        for (src in Feeds.SOURCES) {
            try {
                val xml = Feeds.httpGet(src.url)
                val all = Feeds.parseRss(xml, src)
                val kept = Feeds.relevantItems(xml, src)
                println("LIVE FEED | ${src.agency} | ${src.name} | raw=${all.size} kept=${kept.size} undated=${kept.count { it.publishedMillis == 0L }}")
            } catch (e: Exception) {
                println("LIVE FEED FAILED | ${src.agency} | ${src.name} | ${e.message}")
            }
        }
        val result = Feeds.fetchAll()
        for (agency in Feeds.AGENCIES) println("LIVE AGENCY | $agency | ${result.items.count { it.agency == agency }}")
        println("LIVE ERRORS | ${result.errors}")
        assertTrue("Feed errors: ${result.errors}", result.errors.isEmpty())
        for (agency in Feeds.SOURCES.map { it.agency }.distinct()) {
            assertTrue("No items for $agency", result.items.any { it.agency == agency })
        }
    }
}
