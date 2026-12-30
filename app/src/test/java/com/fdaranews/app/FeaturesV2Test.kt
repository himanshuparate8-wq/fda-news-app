package com.fdaranews.app

import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

class FeaturesV2Test {
    private fun fixture(name: String) = javaClass.classLoader!!.getResource(name)!!.readText()

    @Test fun topicAutoTagging() {
        val t1 = TopicsAndWatch.extractTopics("FDA issues draft guidance on Nitrosamine impurities and cGMP stability", "")
        assertTrue("Nitrosamines" in t1)
        assertTrue("Quality/CMC" in t1)

        val t2 = TopicsAndWatch.extractTopics("Type II variation for biosimilar pediatric indication and SmPC labeling", "")
        assertTrue("Variations" in t2)
        assertTrue("Biosimilars" in t2)
        assertTrue("Pediatric" in t2)
        assertTrue("Labeling" in t2)

        val t3 = TopicsAndWatch.extractTopics("eCTD Module 1 electronic submission for REMS and PSUR", "")
        assertTrue("eCTD" in t3)
        assertTrue("REMS" in t3)
        assertTrue("PSUR/PBRER" in t3)

        val t4 = TopicsAndWatch.extractTopics("Cell therapy shortage update and 21 CFR Part 11 data integrity", "")
        assertTrue("Cell & Gene Therapy" in t4)
        assertTrue("Drug Shortages" in t4)
        assertTrue("Data Integrity" in t4)
    }

    @Test fun watchlistMatching() {
        val item = NewsItem("1", "FDA approves Semaglutide injection from Apotex", "https://www.fda.gov/x", "CDER", 0L, "Includes DMF reference", Categories.APPROVALS)
        val hits = TopicsAndWatch.matchingWatchTerms(item, listOf("semaglutide", "APOTEX", "dmf", "ranitidine"))
        assertEquals(listOf("semaglutide", "APOTEX", "dmf"), hits)
    }

    @Test fun warningLettersAndCmcThemes() {
        assertTrue(TopicsAndWatch.isWarningLetter("Acme Pharma", "https://www.fda.gov/inspections-compliance-enforcement-and-criminal-investigations/warning-letters/acme-123"))
        assertFalse(TopicsAndWatch.isWarningLetter("FDA approves drug", "https://www.fda.gov/drugs/approvals/abc"))

        val themes = TopicsAndWatch.extractWarningThemes(
            "Warning Letter: Sterile Aseptic Facility",
            "Deficiencies in cGMP cleaning validation, OOS investigation, and data integrity audit trail."
        )
        assertTrue("Sterility/Aseptic" in themes)
        assertTrue("Cleaning validation" in themes)
        assertTrue("OOS" in themes)
        assertTrue("Data integrity" in themes)
        assertTrue("CGMP" in themes)
    }

    @Test fun guidanceStatusAndFdaTableFixture() {
        assertEquals("Draft", TopicsAndWatch.parseGuidanceStatus("Draft", "Stability Guidance"))
        assertEquals("Final", TopicsAndWatch.parseGuidanceStatus("Final", "Stability Guidance"))
        assertEquals("Draft", TopicsAndWatch.parseGuidanceStatus("", "Consultation: Release of draft (Step 2) ICH S13"))
        assertEquals("Final", TopicsAndWatch.parseGuidanceStatus("", "FDA Issues Final Guidance on Prescription Drug Apps"))

        val guidances = Feeds.parseFdaNewGuidances(fixture("fixture_fda_guidances.html"))
        assertTrue("expected >= 20 FDA guidances, got ${guidances.size}", guidances.size >= 20)
        assertTrue(guidances.any { it.status == "Draft" })
        assertTrue(guidances.any { it.status == "Final" })
        assertTrue(guidances.all { it.issueDateMillis > 0L && it.url.startsWith("https://") })
    }

    @Test fun calendarDateParsing() {
        val fdaMs = TopicsAndWatch.extractEventDateMillis(
            "February 8, 2027| Peripheral and Central Nervous System Drugs Advisory Committee Meeting Announcement - 02/08/2027"
        )
        assertEquals("08-Feb-2027", Feeds.formatIst(fdaMs))

        val emaMs = TopicsAndWatch.extractEventDateMillis("19th Industry Standing Group (ISG) meeting, Online, 15 February 2027")
        assertEquals("15-Feb-2027", Feeds.formatIst(emaMs))

        val emaRange = TopicsAndWatch.extractEventDateMillis("Management Board meeting: 9-10 December 2026, Online")
        assertEquals("09-Dec-2026", Feeds.formatIst(emaRange))
    }

    @Test fun impactChecklistCsvExport() {
        val csv = TopicsAndWatch.exportChecklistsCsv(
            listOf(
                ImpactChecklist("id1", "Draft Guidance, \"CMC\"", "FDA", "https://www.fda.gov/g1", "Yes", true, false, "Review stability\nfor Site A", Feeds.parseDate("2026-12-30"))
            )
        )
        assertTrue(csv.startsWith("Title,Agency,Applies To Us,Change Control Needed,Submission Needed,Notes,Source URL,Updated (IST)\n"))
        assertTrue(csv.contains("\"Draft Guidance, \"\"CMC\"\"\""))
        assertTrue(csv.contains(",Yes,Yes,No,\"Review stability\nfor Site A\",https://www.fda.gov/g1,30-Dec-2026"))
    }

    @Test fun glossaryLookupAndTextMatch() {
        assertTrue(Glossary.TERMS.size >= 40)
        assertNotNull(Glossary.findExact("CBE-30"))
        assertNotNull(Glossary.findExact("CHMP"))
        assertTrue(Glossary.search("stability").any { it.term == "ICH Q1" })
        val found = Glossary.findInText("The sponsor filed a PAS and eCTD Module 3 update following a Form 483.")
        val terms = found.map { it.term }
        assertTrue("PAS" in terms)
        assertTrue("eCTD" in terms)
        assertTrue("Module 3" in terms)
        assertTrue("Form 483" in terms)
    }

    @Test fun readerExtractionOnFixture() {
        val html = """
            <html><head><title>FDA Update</title></head><body>
            <header><nav><a href="/">Home</a> Skip to main content</nav></header>
            <main><article>
              <h1>Stability Considerations for Drug Substances</h1>
              <p>The FDA has issued a draft guidance addressing stability testing requirements for drug substances and drug products.</p>
              <p>Sponsors submitting an ANDA, NDA, or PAS should evaluate storage conditions and shelf-life specifications accordingly.</p>
              <li>Applies to Module 3 CMC documentation in eCTD submissions.</li>
            </article></main>
            <footer>Copyright FDA</footer>
            </body></html>
        """.trimIndent()
        val art = Reader.extractArticle(html, "https://www.fda.gov/example")
        assertEquals("Stability Considerations for Drug Substances", art.title)
        assertEquals(3, art.paragraphs.size)
        assertTrue(art.paragraphs[0].contains("stability testing requirements"))
        assertTrue(art.paragraphs[2].startsWith("• "))
    }

    @Test fun liveAllSourcesV2() {
        assumeTrue(System.getenv("LIVE_FDA") == "1")
        val res = Feeds.fetchAll()
        println("LIVE V2 | items=${res.items.size} guidances=${res.guidances.size} calendarEvents=${res.calendarEvents.size} warningLetters=${res.items.count { it.isWarningLetter }} errors=${res.errors}")
        assertTrue("Unexpected errors: ${res.errors}", res.errors.isEmpty())
        assertTrue("Expected news items", res.items.size >= 80)
        assertTrue("Expected guidances", res.guidances.size >= 25)
        assertTrue("Expected calendar events", res.calendarEvents.isNotEmpty())
    }
}
