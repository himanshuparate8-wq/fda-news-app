package com.fdaranews.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PriorityAndMhraTest {
    @Test fun priorityRulesWork() {
        assertEquals(Priority.CRITICAL, Categories.classifyPriority("FDA Drug Safety Communication on Nitrosamines", "", Categories.SAFETY))
        assertEquals(Priority.CRITICAL, Categories.classifyPriority("Class I Recall of Sterile Injectable", "", Categories.SAFETY))
        assertEquals(Priority.CRITICAL, Categories.classifyPriority("Warning Letter issued to Plant A", "", Categories.CMC, isWarningLetter = true))
        assertEquals(Priority.IMPORTANT, Categories.classifyPriority("FDA approves new oncology biologic", "", Categories.APPROVALS))
        assertEquals(Priority.IMPORTANT, Categories.classifyPriority("Final Guidance for Industry on Stability", "", Categories.GUIDANCE))
        assertEquals(Priority.INFO, Categories.classifyPriority("Agency publishes monthly administrative update", "", Categories.OTHER))
    }

    @Test fun parsesMhraAtomFeed() {
        val atom = """<?xml version="1.0" encoding="UTF-8"?>
            <feed xmlns="http://www.w3.org/2005/Atom">
              <title>Drug Safety Update</title>
              <entry>
                <id>https://www.gov.uk/drug-safety-update/valproate-test</id>
                <title>Valproate: new safety measures for medicines</title>
                <link rel="alternate" type="text/html" href="https://www.gov.uk/drug-safety-update/valproate-test"/>
                <updated>2026-12-07T14:09:28+00:00</updated>
                <summary>Important pharmacovigilance safety update for prescribers.</summary>
              </entry>
            </feed>""".trimIndent()
        val src = FeedSource("MHRA Drug Safety Update", "https://www.gov.uk/drug-safety-update.atom", false, Categories.SAFETY, "MHRA")
        val items = Feeds.relevantItems(atom, src)
        assertEquals(1, items.size)
        assertEquals("MHRA", items[0].agency)
        assertEquals(Priority.IMPORTANT, items[0].priority)
    }

    @Test fun readerExtractsSectionsWithHeadings() {
        val html = """<html><body><main><h1>Guidance Overview</h1>
            <h2>Background</h2><p>This is a detailed regulatory background paragraph exceeding twenty-five characters.</p>
            <h2>CMC Requirements</h2><p>Manufacturers must validate analytical methods and maintain stability data records.</p>
            </main></body></html>"""
        val art = Reader.extractArticle(html, "https://www.fda.gov/test")
        assertEquals(2, art.sections.size)
        assertEquals("Background", art.sections[0].heading)
        assertEquals("CMC Requirements", art.sections[1].heading)
        assertTrue(art.paragraphs.size == 2)
    }
}
