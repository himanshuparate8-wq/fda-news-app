package com.fdaranews.app

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.time.ZonedDateTime

class ParserClassifierTest {
    private fun fixture(name: String) = javaClass.classLoader!!.getResource(name)!!.readText()
    private val cder = Feeds.SOURCES[0]

    @Test fun parsesDrugsFixture() {
        val items = Feeds.parseRss(fixture("drugs_sample.xml"), cder)
        assertTrue("expected items, got ${items.size}", items.size >= 10)
        for (i in items) {
            assertTrue(i.title.isNotBlank())
            assertTrue("https link: ${i.url}", i.url.startsWith("https://www.fda.gov"))
            assertTrue("date parsed: ${i.title}", i.publishedMillis > 0)
            assertTrue(i.category in Categories.ALL)
        }
        println("CDER items: ${items.size}")
        items.take(8).forEach { println("  [${it.category}] ${Feeds.formatIst(it.publishedMillis)} ${it.title}") }
    }

    @Test fun parsesRecallsAndPressWithDrugFilter() {
        for ((file, src) in listOf("feed_recalls.xml" to Feeds.SOURCES[4], "feed_press-releases.xml" to Feeds.SOURCES[3])) {
            val all = Feeds.parseRss(fixture(file), src)
            val kept = all.filter { Categories.isDrugRelated(it.title, it.snippet, it.url) }
            assertTrue(all.isNotEmpty())
            println("$file: ${all.size} items, ${kept.size} drug-related")
            kept.forEach { println("   + [${it.category}] ${it.title}") }
            all.filter { it !in kept }.forEach { println("   - ${it.title}") }
        }
    }

    @Test fun malformedXmlThrows() {
        try { Feeds.parseRss("<rss><channel><item><title>x", cder); fail("should throw") } catch (e: Exception) { }
        assertTrue(Feeds.parseRss("<rss><channel></channel></rss>", cder).isEmpty())
    }

    @Test fun datesAndFormatting() {
        val ms = Feeds.parseDate("Tue, 29 Dec 2026 14:13:47 EST")
        val ist = ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(ms), Feeds.IST)
        assertEquals(30, ist.dayOfMonth) // 14:13 EST = 00:43 IST next day
        assertEquals("30-Dec-2026", Feeds.formatIst(ms))
        assertEquals(Feeds.parseDate("Tue, 29 Dec 2026 19:13:47 GMT"), ms)
        assertTrue(Feeds.parseDate("12/16/2026") > 0)
        assertEquals(0L, Feeds.parseDate("garbage"))
    }

    @Test fun classification() {
        assertEquals(Categories.GUIDANCE, Categories.classify("FDA issues draft guidance on stability testing", "", Categories.OTHER))
        assertEquals(Categories.APPROVALS, Categories.classify("FDA approves new treatment", "", Categories.OTHER))
        assertEquals(Categories.SAFETY, Categories.classify("Recall of tablets", "", Categories.OTHER))
        assertEquals(Categories.OTHER, Categories.classify("Registered Outsourcing Facilities", "", Categories.OTHER))
        assertEquals(Categories.SAFETY, Categories.classify("Registered Outsourcing Facilities", "", Categories.SAFETY))
        // word boundary: "nda" must not match inside "agenda"/"calendar"
        assertNotEquals(Categories.ANDA, Categories.classify("Advisory calendar and agenda", "", Categories.OTHER))
        assertEquals(Categories.CMC, Categories.normalize("CMC and manufacturing"))
        assertEquals(Categories.ECTD, Categories.normalize("eCTD & SUBMISSION REQUIREMENTS"))
    }

    @Test fun relevanceFilter() {
        assertFalse(Categories.isDrugRelated("Cookies recalled for Listeria", "", "https://www.fda.gov/x"))
        assertTrue(Categories.isDrugRelated("Company recalls tablets due to contamination", "", "https://www.fda.gov/x"))
        assertFalse(Categories.isDrugRelated("RAWR Recalls Cat Food", "contaminated with Salmonella, based on a test result from the U.S. Food and Drug Administration", ""))
        assertTrue(Categories.isDrugRelated("FDA Approves First Treatment for Primary Pyruvate Dehydrogenase Complex Deficiency", "", ""))
    }

    @Test fun dedupeIdsStable() {
        assertEquals(Feeds.itemId("http://www.fda.gov/a/b/", ""), Feeds.itemId("https://www.fda.gov/a/b?x=1", ""))
    }

    @Test fun digestJsonParsing() {
        val json = """[{"title":"T1","summary":"S","impact":"I","category":"Labeling updates","url":"https://www.fda.gov/t1","date":"2026-12-29"},
                       {"title":"T2","summary":"S2","category":"","url":"https://www.fda.gov/t2","date":"Tue, 22 Dec 2026 10:00:00 EST"}]"""
        val items = Store.parseDigestJson(json)
        assertEquals(2, items.size)
        assertEquals(Categories.LABELING, items[0].category)
        assertEquals("I", items[0].impact)
        val wrapped = Store.parseDigestJson("""{"items":[{"title":"T3","url":"https://www.fda.gov/t3"}]}""")
        assertEquals(1, wrapped.size)
    }

    @Test fun liveFetchOneFeed() {
        if (System.getenv("LIVE_FDA") != "1") { println("live test skipped (set LIVE_FDA=1)"); return }
        val xml = Feeds.httpGet(cder.url)
        val items = Feeds.parseRss(xml, cder)
        println("LIVE CDER: ${items.size} items; newest: ${items.maxByOrNull { it.publishedMillis }?.title}")
        assertTrue(items.isNotEmpty())
        val all = Feeds.fetchAll()
        println("LIVE all feeds: ${all.items.size} items, errors=${all.errors}")
        all.items.groupBy { it.category }.forEach { (c, l) -> println("  $c: ${l.size}") }
        assertTrue(all.items.isNotEmpty())
    }
}
