package com.fdaranews.app

import org.jsoup.Jsoup
import org.jsoup.nodes.Element

/**
 * Lightweight Readability-like article extractor using Jsoup,
 * preserving headings (h2/h3) so ReaderScreen can group and collapse long sections.
 */
object Reader {
    fun extractArticle(html: String, url: String, fallbackTitle: String = ""): ArticleContent {
        val doc = Jsoup.parse(html, url)
        doc.select("script, style, noscript, nav, header, footer, aside, form, iframe, svg, .breadcrumb, .breadcrumbs, .skip-link, .share, .social, [role=navigation], [role=banner], [role=contentinfo]").remove()

        val title = doc.selectFirst("h1")?.text()?.trim()?.ifBlank { null }
            ?: doc.title().trim().ifBlank { fallbackTitle }

        val container: Element = doc.selectFirst("main article")
            ?: doc.selectFirst("article")
            ?: doc.selectFirst("main")
            ?: doc.selectFirst("[role=main]")
            ?: doc.selectFirst(".field--name-body")
            ?: doc.selectFirst("#main-content")
            ?: doc.body()
            ?: return ArticleContent(title, emptyList(), url)

        val paragraphs = ArrayList<String>()
        val sections = ArrayList<ArticleSection>()
        val seen = HashSet<String>()
        var currentHeading = ""
        var currentBuf = ArrayList<String>()

        fun flushSection() {
            if (currentBuf.isNotEmpty()) {
                sections.add(ArticleSection(currentHeading, currentBuf.toList()))
                currentBuf = ArrayList()
            }
        }

        for (el in container.select("h2, h3, p, li")) {
            val tag = el.tagName().lowercase()
            val txt = el.text().trim().replace(Regex("""\s+"""), " ")
            if (tag == "h2" || tag == "h3") {
                if (txt.length in 3..140 && txt != title && !txt.startsWith("Skip to ")) {
                    flushSection()
                    currentHeading = txt
                }
                continue
            }
            if (txt.length < 25) continue
            if (txt.startsWith("Skip to ") || txt.startsWith("Share ") || txt == title) continue
            if (seen.add(txt)) {
                val formatted = if (tag == "li") "• $txt" else txt
                paragraphs.add(formatted)
                currentBuf.add(formatted)
                if (paragraphs.size >= 120) break
            }
        }
        flushSection()
        return ArticleContent(title, paragraphs, url, sections)
    }
}
