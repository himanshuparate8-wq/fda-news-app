package com.fdaranews.app

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class FeaturesV40Test {

    @Test
    fun safeUrlsRejectsUnsafeSchemesAndPrivateHosts() {
        assertTrue(SafeUrls.isSafeExternalUrl("https://www.fda.gov/drugs/news"))
        assertTrue(SafeUrls.isSafeExternalUrl("https://ich.org/feed/"))
        assertFalse(SafeUrls.isSafeExternalUrl("http://www.fda.gov/drugs"))
        assertFalse(SafeUrls.isSafeExternalUrl("javascript:alert(1)"))
        assertFalse(SafeUrls.isSafeExternalUrl("file:///etc/passwd"))
        assertFalse(SafeUrls.isSafeExternalUrl("content://com.example/secret"))
        assertFalse(SafeUrls.isSafeExternalUrl("intent://scan/#Intent;end"))
        assertFalse(SafeUrls.isSafeExternalUrl("https://localhost/admin"))
        assertFalse(SafeUrls.isSafeExternalUrl("https://127.0.0.1/test"))
        assertFalse(SafeUrls.isSafeExternalUrl("https://192.168.1.5/test"))
        assertFalse(SafeUrls.isSafeExternalUrl("https://10.0.0.1/test"))
        assertFalse(SafeUrls.isSafeExternalUrl(""))

        assertTrue(SafeUrls.isSafeUpdateUrl("https://github.com/himanshuparate8-wq/regpulse-releases/releases/download/v4.0.0/RegPulse-4.0.0.apk"))
        assertTrue(SafeUrls.isSafeUpdateUrl("https://regpulse-app.web.app/app/version.json"))
        assertFalse(SafeUrls.isSafeUpdateUrl("https://evil.example.com/RegPulse.apk"))

        assertTrue(SafeUrls.isSafeDigestUrl(""))
        assertTrue(SafeUrls.isSafeDigestUrl("https://example.org/digest.json"))
        assertFalse(SafeUrls.isSafeDigestUrl("http://example.org/digest.json"))
    }

    @Test
    fun deduplicateItemsMergesDuplicateTitlesAndKeepsRicherItem() {
        val a = NewsItem(
            id = "id1", title = "FDA Issues Final Guidance on Nitrosamine Impurities",
            url = "https://www.fda.gov/a", source = "CDER", publishedMillis = 0L,
            snippet = "Short", category = Categories.CMC, agency = "FDA",
        )
        val b = NewsItem(
            id = "id2", title = "FDA Issues Final Guidance on Nitrosamine Impurities!",
            url = "https://www.fda.gov/b", source = "CDER", publishedMillis = 1700000000000L,
            snippet = "Much more detailed summary about nitrosamine impurity limits and testing.",
            category = Categories.CMC, agency = "FDA",
        )
        val deduped = Feeds.deduplicateItems(listOf(a, b))
        assertEquals(1, deduped.size)
        assertEquals("id2", deduped.first().id)
    }

    @Test
    fun parseIchPmdaTgaFixtures() {
        val ichXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0"><channel><title>ICH</title>
            <item>
              <title>ICH Releases Draft Q1 Stability Guideline for Public Consultation</title>
              <link>https://ich.org/news/q1-draft</link>
              <pubDate>Tue, 15 Dec 2026 10:00:00 +0000</pubDate>
              <description>Public consultation open for ICH Q1 stability testing.</description>
            </item></channel></rss>
        """.trimIndent()
        val ichSrc = FeedSource("ICH News & Guidelines", "https://ich.org/feed/", false, Categories.GUIDANCE, "ICH")
        val ichItems = Feeds.relevantItems(ichXml, ichSrc)
        assertEquals(1, ichItems.size)
        assertEquals("ICH", ichItems[0].agency)
        assertTrue(ichItems[0].publishedMillis > 0L)

        val pmdaRdf = """
            <?xml version="1.0" encoding="UTF-8"?>
            <rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#" xmlns:dc="http://purl.org/dc/elements/1.1/">
              <item>
                <title>List of Approved New Drugs (December 2026)</title>
                <link>https://www.pmda.go.jp/english/review-services/reviews/approved-information/drugs/0001.html</link>
                <dc:date>2026-12-20T09:00:00+09:00</dc:date>
                <description>Updated list of approved pharmaceutical drugs in Japan.</description>
              </item>
            </rdf:RDF>
        """.trimIndent()
        val pmdaSrc = FeedSource("PMDA Reviews", "https://www.pmda.go.jp/rss_011.xml", true, Categories.APPROVALS, "PMDA")
        val pmdaItems = Feeds.relevantItems(pmdaRdf, pmdaSrc)
        assertEquals(1, pmdaItems.size)
        assertEquals("PMDA", pmdaItems[0].agency)
        assertTrue(pmdaItems[0].publishedMillis > 0L)

        val tgaXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0"><channel><title>TGA Alerts</title>
            <item>
              <title>Medicine recall: Paracetamol tablets batch defect</title>
              <link>https://www.tga.gov.au/safety/recalls/paracetamol-batch</link>
              <pubDate>Tue, 22 Dec 2026 08:00:00 +0000</pubDate>
              <description>Class I recall for prescription medicine tablets.</description>
            </item></channel></rss>
        """.trimIndent()
        val tgaSrc = FeedSource("TGA Safety Alerts", "https://www.tga.gov.au/feeds/alert.xml", true, Categories.SAFETY, "TGA")
        val tgaItems = Feeds.relevantItems(tgaXml, tgaSrc)
        assertEquals(1, tgaItems.size)
        assertEquals("TGA", tgaItems[0].agency)
        assertEquals("Australia", Feeds.countryForAgency("TGA"))
        assertEquals(9, Feeds.AGENCIES.size)
    }

    @Test
    fun feedFilterStateMatchesAllDimensions() {
        val now = 1767090000000L
        val item = NewsItem(
            id = "x1", title = "EMA Type II Variation CMC Stability Update",
            url = "https://www.ema.europa.eu/x1", source = "EMA",
            publishedMillis = now - 2L * 24 * 60 * 60 * 1000,
            snippet = "Stability data requirements", category = Categories.CMC,
            agency = "EMA", tags = listOf("Stability", "CMC / Quality"),
            priority = Priority.IMPORTANT,
        )
        val f = FeedFilterState(
            agency = "EMA",
            country = "European Union",
            dateRange = DateRangeFilter.DAYS_7,
            topic = "Stability",
            category = Categories.CMC,
            priority = Priority.IMPORTANT,
        )
        assertEquals(6, f.activeCount())
        assertTrue(f.matches(item, now))
        assertFalse(f.copy(dateRange = DateRangeFilter.DAY_1).matches(item, now))
        assertFalse(f.copy(country = "Japan").matches(item, now))
    }

    @Test
    fun dashboardConfigRoundTrip() {
        val custom = listOf(
            DashboardSectionPref(DashboardSection.PRIORITY_ALERTS, true),
            DashboardSectionPref(DashboardSection.LATEST, false),
        )
        val decoded = DashboardConfigCodec.decode(DashboardConfigCodec.encode(custom))
        assertEquals(DashboardSection.PRIORITY_ALERTS, decoded[0].section)
        assertTrue(decoded[0].visible)
        assertEquals(DashboardSection.LATEST, decoded[1].section)
        assertFalse(decoded[1].visible)
        assertEquals(DashboardSection.entries.size, decoded.size)
    }

    @Test
    fun docParserExtractsTxtAndDocxAndBlocksXxe() {
        val txtParas = DocParser.extractParagraphsFromTxt("First paragraph text.\n\nSecond paragraph text.")
        assertEquals(2, txtParas.size)

        // Build an in-memory valid DOCX ZIP
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("word/document.xml"))
            val xml = """
                <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
                  <w:body>
                    <w:p><w:r><w:t>Sponsors shall submit stability data in Module 3.</w:t></w:r></w:p>
                    <w:p><w:r><w:t>Effective date is 15 January 2027.</w:t></w:r></w:p>
                  </w:body>
                </w:document>
            """.trimIndent()
            zos.write(xml.toByteArray(Charsets.UTF_8))
            zos.closeEntry()
        }
        val docxParas = DocParser.extractParagraphsFromDocx(baos.toByteArray().inputStream())
        assertEquals(2, docxParas.size)
        assertTrue(docxParas[0].contains("Module 3"))

        // XXE must be rejected
        var threw = false
        try {
            DocParser.parseWordDocumentXml("""<!DOCTYPE foo [<!ENTITY xxe SYSTEM "file:///etc/passwd">]><w:document/>""")
        } catch (_: Exception) {
            threw = true
        }
        assertTrue(threw)
    }

    @Test
    fun assistantSummarizesAndSearchesUploadedDocs() {
        val paras = listOf(
            "The agency issued final guidance on nitrosamine impurities in drug products.",
            "Manufacturers must complete risk assessments and submit PAS or CBE-30 supplements where required.",
            "This update takes effect within 90 days of publication.",
        )
        val sum = RegulatoryAssistant.summarizeText("Final Guidance on Nitrosamines", paras, maxSentences = 2)
        assertEquals(2, sum.sentences.size)
        assertEquals("Extracted from official source", sum.originLabel)
        assertTrue(sum.matchedTerms.any { it.term == "PAS" || it.term == "CBE-30" })
        assertTrue(sum.impactHints.isNotEmpty())

        val doc = UploadedDoc("d1", "ICH_Q12.docx", "DOCX", 1000L, paras)
        val hits = RegulatoryAssistant.searchDocuments("nitrosamine risk assessment", listOf(doc))
        assertTrue(hits.isNotEmpty())
        assertEquals("ICH_Q12.docx", hits[0].docName)
        assertTrue(hits[0].paragraphNumber in 1..3)
    }

    @Test
    fun changeIntelligenceDiffDetectsModifiedAddedDeletedAndImportant() {
        val oldV = listOf(
            "1. Scope: This guidance applies to all solid oral dosage forms.",
            "2. Stability testing should be conducted for 12 months at accelerated conditions.",
            "3. Legacy paper filings are accepted until further notice.",
        )
        val newV = listOf(
            "1. Scope: This guidance applies to all solid oral dosage forms.",
            "2. Stability testing must be conducted for 24 months at accelerated conditions.",
            "4. Sponsors shall submit eCTD Module 3 updates within 30 days of change.",
        )
        val diff = ChangeIntelligence.diffParagraphs(oldV, newV)
        assertEquals(1, diff.unchangedCount)
        assertEquals(1, diff.modifiedCount)
        assertEquals(1, diff.deletedCount)
        assertEquals(1, diff.addedCount)
        assertTrue(diff.importantCount >= 2)
        val report = ChangeIntelligence.formatReportText("v1", "v2", diff)
        assertTrue(report.contains("[IMPORTANT]"))
    }

    @Test
    fun readingTimeAndUpdaterMinSupported() {
        assertNull(estimatedReadingTime("Short title"))
        val longText = List(220) { "regulatory" }.joinToString(" ")
        assertEquals("2 min read", estimatedReadingTime(longText))

        val remote = RemoteVersion(12, "4.0.0", "https://github.com/himanshuparate8-wq/regpulse-releases/releases/download/v4.0.0/RegPulse-4.0.0.apk", "RegPulse 4.0", minSupported = 1)
        assertTrue(AppUpdater.isUpdateAvailable(11, remote))
        assertFalse(AppUpdater.isBelowMinSupported(11, remote))
    }
}
