package com.fdaranews.app

import android.content.Context
import okhttp3.Cache
import okhttp3.OkHttpClient
import java.io.File
import okhttp3.Request
import org.json.JSONObject
import org.jsoup.Jsoup
import org.xml.sax.InputSource
import java.io.StringReader
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.util.Locale
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.xml.parsers.DocumentBuilderFactory

object Feeds {
    const val PRIMARY_UA = "curl/8.5.0"
    const val FALLBACK_UA = "UniversalFeedParser/6.0"

    const val FDA_NEW_GUIDANCES_URL = "https://www.fda.gov/drugs/guidances-drugs/newly-added-guidance-documents-drugs"
    const val FDA_WARNING_LETTERS_URL = "https://www.fda.gov/inspections-compliance-enforcement-and-criminal-investigations/compliance-actions-and-activities/warning-letters"
    const val FDA_DSC_URL = "https://www.fda.gov/drugs/drug-safety-and-availability/drug-safety-communications"
    const val EMA_EVENTS_URL = "https://www.ema.europa.eu/en/events.xml"
    const val CDSCO_PUBLIC_NOTICES_URL = "https://cdsco.gov.in/opencms/opencms/en/Notifications/Public-Notices/"
    const val CDSCO_ALERTS_URL = "https://cdsco.gov.in/opencms/opencms/en/Notifications/Alerts/"
    const val WHO_NEWS_API_URL = "https://www.who.int/api/news/newsitems?%24top=20&%24orderby=PublicationDateAndTime%20desc"
    const val WHO_ALERTS_URL = "https://www.who.int/teams/regulation-prequalification/incidents-and-SF/full-list-of-who-medical-product-alerts"
    const val BROWSER_UA = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/125.0.0.0 Mobile Safari/537.36"

    val SOURCES = listOf(
        FeedSource("CDER What's New", "https://www.fda.gov/about-fda/contact-fda/stay-informed/rss-feeds/drugs/rss.xml", false, Categories.OTHER),
        FeedSource("CBER What's New", "https://www.fda.gov/about-fda/contact-fda/stay-informed/rss-feeds/biologics/rss.xml", false, Categories.OTHER),
        FeedSource("MedWatch Safety", "https://www.fda.gov/about-fda/contact-fda/stay-informed/rss-feeds/medwatch/rss.xml", true, Categories.SAFETY),
        FeedSource("FDA Press Releases", "https://www.fda.gov/about-fda/contact-fda/stay-informed/rss-feeds/press-releases/rss.xml", true, Categories.APPROVALS),
        FeedSource("FDA Recalls", "https://www.fda.gov/about-fda/contact-fda/stay-informed/rss-feeds/recalls/rss.xml", true, Categories.SAFETY),
        FeedSource("Health products recalls and alerts", "https://recalls-rappels.canada.ca/en/feed/health-products-alerts-recalls", false, Categories.SAFETY, "Health Canada"),
        FeedSource("Drug products", "https://www.canada.ca/content/dam/hc-sc/migration/hc-sc/rss/dhp-mps/prod-eng.xml", false, Categories.OTHER, "Health Canada"),
        FeedSource("Prescription Drug List", "https://www.canada.ca/content/dam/hc-sc/migration/hc-sc/rss/dhp-mps/drugs-drogues-eng.xml", false, Categories.GUIDANCE, "Health Canada"),
        FeedSource("Electronic submissions", "https://www.canada.ca/content/dam/hc-sc/migration/hc-sc/rss/dhp-mps/electronic-submissions-eng.xml", false, Categories.ECTD, "Health Canada"),
        FeedSource("News and press releases", "https://www.ema.europa.eu/en/news.xml", false, Categories.OTHER, "EMA"),
        FeedSource("Regulatory and procedural guidelines", "https://www.ema.europa.eu/en/regulatory-and-procedural-guideline.xml", false, Categories.GUIDANCE, "EMA"),
        FeedSource("New human medicines", "https://www.ema.europa.eu/en/new-human-medicine-new.xml", false, Categories.APPROVALS, "EMA"),
        FeedSource("MHRA Updates", "https://www.gov.uk/government/organisations/medicines-and-healthcare-products-regulatory-agency.atom", false, Categories.OTHER, "MHRA"),
        FeedSource("MHRA Drug Safety Update", "https://www.gov.uk/drug-safety-update.atom", false, Categories.SAFETY, "MHRA"),
        FeedSource("MHRA Alerts & Recalls", "https://www.gov.uk/drug-device-alerts.atom", true, Categories.SAFETY, "MHRA"),
        FeedSource("ICH News & Guidelines", "https://ich.org/feed/", false, Categories.GUIDANCE, "ICH"),
        FeedSource("PMDA Reviews", "https://www.pmda.go.jp/rss_011.xml", true, Categories.APPROVALS, "PMDA"),
        FeedSource("PMDA Safety Measures", "https://www.pmda.go.jp/rss_013.xml", true, Categories.SAFETY, "PMDA"),
        FeedSource("PMDA Standards & JP", "https://www.pmda.go.jp/rss_012.xml", true, Categories.CMC, "PMDA"),
        FeedSource("PMDA International", "https://www.pmda.go.jp/rss_009.xml", true, Categories.GUIDANCE, "PMDA"),
        FeedSource("PMDA What's New", "https://www.pmda.go.jp/rss_008.xml", true, Categories.OTHER, "PMDA"),
        FeedSource("TGA News", "https://www.tga.gov.au/feeds/article/news.xml", true, Categories.OTHER, "TGA"),
        FeedSource("TGA Guidance", "https://www.tga.gov.au/feeds/guidance.xml", true, Categories.GUIDANCE, "TGA"),
        FeedSource("TGA Safety Alerts", "https://www.tga.gov.au/feeds/alert.xml", true, Categories.SAFETY, "TGA"),
    )
    val AGENCIES = listOf("FDA", "EMA", "MHRA", "Health Canada", "CDSCO", "TGA", "PMDA", "WHO", "ICH")
    val UNVERIFIED_AGENCIES = emptyList<String>()

    val AGENCY_COUNTRIES: Map<String, String> = linkedMapOf(
        "FDA" to "United States",
        "EMA" to "European Union",
        "MHRA" to "United Kingdom",
        "Health Canada" to "Canada",
        "CDSCO" to "India",
        "TGA" to "Australia",
        "PMDA" to "Japan",
        "WHO" to "Global (WHO)",
        "ICH" to "Global (ICH)",
    )

    fun countryForAgency(agency: String): String = AGENCY_COUNTRIES[agency] ?: "International"

    val IST: ZoneId = ZoneId.of("Asia/Kolkata")

    @Volatile
    var client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()
        private set

    fun init(context: Context) {
        try {
            val cacheDir = File(context.applicationContext.cacheDir, "regpulse_http_cache")
            client = client.newBuilder().cache(Cache(cacheDir, 10L * 1024L * 1024L)).build()
        } catch (_: Exception) {}
    }

    const val MAX_RESPONSE_BYTES = 5 * 1024 * 1024 // 5 MB safety cap

    data class ConditionalResponse(
        val notModified: Boolean,
        val body: String = "",
        val etag: String? = null,
        val lastModified: String? = null,
    )

    private fun isDisallowedContentType(ct: String?): Boolean {
        val c = ct?.lowercase()?.substringBefore(';')?.trim().orEmpty()
        if (c.isEmpty()) return false
        return c == "application/pdf" ||
            c == "application/octet-stream" ||
            c == "application/zip" ||
            c.startsWith("image/") ||
            c.startsWith("video/") ||
            c.startsWith("audio/")
    }

    private fun readBoundedBody(resp: okhttp3.Response, maxBytes: Int = MAX_RESPONSE_BYTES): String {
        if (isDisallowedContentType(resp.header("Content-Type"))) {
            throw IllegalStateException("Unsupported content type: " + (resp.header("Content-Type") ?: "unknown"))
        }
        val body = resp.body ?: return ""
        val declaredLen = body.contentLength()
        if (declaredLen > maxBytes) {
            throw IllegalStateException("Response exceeds ${maxBytes / (1024 * 1024)} MB limit")
        }
        val stream = body.byteStream()
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (true) {
            val n = stream.read(buf)
            if (n <= 0) break
            total += n
            if (total > maxBytes) {
                throw IllegalStateException("Response exceeds ${maxBytes / (1024 * 1024)} MB limit")
            }
            out.write(buf, 0, n)
        }
        return out.toString(Charsets.UTF_8.name())
    }

    fun httpGetConditional(url: String, etag: String? = null, lastModified: String? = null): ConditionalResponse {
        var lastError: Exception? = null
        val uas = listOf(PRIMARY_UA, FALLBACK_UA, BROWSER_UA)
        for ((idx, ua) in uas.withIndex()) {
            try {
                val rb = Request.Builder().url(url).header("User-Agent", ua)
                    .header("Accept", "application/rss+xml, application/xml, text/xml, text/html, application/json, */*")
                if (!etag.isNullOrBlank()) rb.header("If-None-Match", etag)
                if (!lastModified.isNullOrBlank()) rb.header("If-Modified-Since", lastModified)
                client.newCall(rb.build()).execute().use { resp ->
                    if (resp.code == 304) {
                        return ConditionalResponse(
                            notModified = true,
                            etag = resp.header("ETag") ?: etag,
                            lastModified = resp.header("Last-Modified") ?: lastModified,
                        )
                    }
                    if (resp.isSuccessful) {
                        return ConditionalResponse(
                            notModified = false,
                            body = readBoundedBody(resp),
                            etag = resp.header("ETag"),
                            lastModified = resp.header("Last-Modified"),
                        )
                    }
                    lastError = Exception("HTTP ${resp.code}")
                    // Only try alternate User-Agents on bot-block / forbidden responses
                    if (resp.code != 403 && resp.code != 406 && resp.code != 429) {
                        throw lastError!!
                    }
                }
            } catch (e: Exception) {
                lastError = e
                // Don't burn multiple timeouts on unreachable hosts
                if (idx == 0 && e !is IllegalStateException && e.message?.startsWith("HTTP 403") != true && e.message?.startsWith("HTTP 406") != true && e.message?.startsWith("HTTP 429") != true) {
                    throw e
                }
            }
        }
        throw lastError ?: Exception("Unknown network error")
    }

    fun httpGet(url: String): String = httpGetConditional(url).body

    fun canonicalize(url: String): String {
        var u = url.trim()
        if (u.isEmpty()) return ""
        u = u.substringBefore('#').substringBefore('?')
        val m = Regex("^(https?)://([^/]+)(.*)", RegexOption.IGNORE_CASE).find(u) ?: return u.trimEnd('/')
        var scheme = m.groupValues[1].lowercase()
        val host = m.groupValues[2].lowercase()
        if (host.endsWith("fda.gov") && scheme == "http") scheme = "https"
        return scheme + "://" + host + m.groupValues[3].trimEnd('/')
    }

    fun itemId(url: String, fallback: String): String {
        val basis = canonicalize(url).ifEmpty { fallback.trim().lowercase() }
        val d = MessageDigest.getInstance("SHA-256").digest(basis.toByteArray())
        return d.joinToString("") { "%02x".format(it) }.substring(0, 16)
    }

    private val RFC822: DateTimeFormatter = DateTimeFormatterBuilder().parseCaseInsensitive()
        .appendPattern("[EEE, ]d MMM yyyy HH:mm[:ss] [z][Z][X]").toFormatter(Locale.US)

    private val US_ZONES = mapOf(
        "EST" to ZoneOffset.ofHours(-5), "EDT" to ZoneOffset.ofHours(-4),
        "CST" to ZoneOffset.ofHours(-6), "CDT" to ZoneOffset.ofHours(-5),
        "MST" to ZoneOffset.ofHours(-7), "MDT" to ZoneOffset.ofHours(-6),
        "PST" to ZoneOffset.ofHours(-8), "PDT" to ZoneOffset.ofHours(-7),
    )

    fun parseDate(raw: String?, localZone: ZoneId = ZoneOffset.UTC): Long {
        val t = raw?.trim().orEmpty().replace(Regex("""^(\d{4}-\d{2}-\d{2})T(\d):"""), "$1T0$2:")
        if (t.isEmpty()) return 0L
        val zoneWord = Regex("\\s([A-Z]{3})$").find(t)
        val normalized = if (zoneWord != null && US_ZONES.containsKey(zoneWord.groupValues[1])) {
            t.removeSuffix(zoneWord.groupValues[1]) + US_ZONES[zoneWord.groupValues[1]]!!.id
        } else t
        try { return ZonedDateTime.parse(normalized, RFC822).toInstant().toEpochMilli() } catch (_: Exception) {}
        try { return Instant.parse(t).toEpochMilli() } catch (_: Exception) {}
        try { return ZonedDateTime.parse(t, DateTimeFormatter.ISO_DATE_TIME).toInstant().toEpochMilli() } catch (_: Exception) {}
        try { return java.time.LocalDateTime.parse(t).atZone(localZone).toInstant().toEpochMilli() } catch (_: Exception) {}
        for (p in listOf("M/d/yyyy", "M-d-yyyy", "yyyy-MM-dd", "yyyy-MMM-dd", "d MMMM yyyy", "dd MMMM yyyy", "yyyyMMdd", "MMM d, yyyy", "MMMM d, yyyy", "d MMM yyyy")) {
            try {
                return LocalDate.parse(t, DateTimeFormatter.ofPattern(p, Locale.US)).atStartOfDay(IST).toInstant().toEpochMilli()
            } catch (_: Exception) {}
        }
        return 0L
    }

    fun formatIst(millis: Long): String =
        if (millis <= 0L) "Date unknown"
        else Instant.ofEpochMilli(millis).atZone(IST).format(DateTimeFormatter.ofPattern("dd-MMM-yyyy", Locale.US))

    fun cleanHtml(s: String?): String {
        if (s.isNullOrEmpty()) return s.orEmpty()
        var t = s.replace(Regex("<[^>]+>"), " ")
        t = t.replace("&nbsp;", " ").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
            .replace("&quot;", "\"").replace("&#39;", "'").replace("&apos;", "'")
        t = Regex("&#(\\d+);").replace(t) { m -> m.groupValues[1].toIntOrNull()?.toChar()?.toString() ?: "" }
        return t.split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString(" ")
    }

    fun enrich(item: NewsItem): NewsItem {
        val wl = item.isWarningLetter || TopicsAndWatch.isWarningLetter(item.title, item.url, item.source)
        val themes = if (wl) TopicsAndWatch.extractWarningThemes(item.title, item.snippet) else emptyList()
        val tags = TopicsAndWatch.extractTopics(item.title, item.snippet, item.category)
        val prio = Categories.classifyPriority(item.title, item.snippet, item.category, wl)
        return item.copy(tags = tags, isWarningLetter = wl, warningThemes = themes, priority = prio)
    }

    fun parseRss(xml: String, source: FeedSource): List<NewsItem> {
        val factory = DocumentBuilderFactory.newInstance()
        factory.isNamespaceAware = false
        try { factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) } catch (_: Exception) {}
        val builder = factory.newDocumentBuilder()
        builder.setErrorHandler(null)
        val doc = builder.parse(InputSource(StringReader(xml.trim().removePrefix("\uFEFF"))))
        val root = doc.documentElement.tagName
        val atom = root == "feed" || root.endsWith(":feed")
        if (!atom && root != "rss" && !root.endsWith("RDF")) throw IllegalArgumentException("Not an RSS or Atom feed")
        val atomEntries = doc.documentElement.childNodes
        val nodes: List<org.w3c.dom.Node> = if (atom) (0 until atomEntries.length).map { atomEntries.item(it) }
            .filter { it.nodeName == "entry" || it.nodeName.endsWith(":entry") }
        else doc.getElementsByTagName("item").let { n -> (0 until n.length).map { n.item(it) } }
        val out = ArrayList<NewsItem>()
        for (node in nodes) {
            val el = node as? org.w3c.dom.Element ?: continue
            fun child(name: String): String {
                val kids = el.childNodes
                for (k in 0 until kids.length) {
                    val n = kids.item(k)
                    if (n.nodeName == name || n.localName == name || (atom && n.nodeName.substringAfter(':') == name)) {
                        if (atom && name == "link") {
                            val linkEl = n as? org.w3c.dom.Element
                            if (linkEl != null && (linkEl.getAttribute("rel").isEmpty() || linkEl.getAttribute("rel") == "alternate")) return linkEl.getAttribute("href")
                            continue
                        }
                        return n.textContent ?: ""
                    }
                }
                return ""
            }
            val title = cleanHtml(child("title"))
            var link = child("link").trim()
            val guid = (if (atom) child("id") else child("guid")).trim()
            if (link.isEmpty()) link = guid
            if (title.isEmpty() || link.isEmpty()) continue
            val canon = canonicalize(link)
            val url = if (canon.startsWith("https://www.fda.gov")) canon else link
            val date = if (atom) child("published").ifBlank { child("updated") } else child("pubDate").ifBlank { child("dc:date") }
            val snippet = cleanHtml(if (atom) child("summary").ifBlank { child("content") } else child("description")).take(600)
            val cat = Categories.classify(title, snippet, source.defaultCategory)
            val zone = if (source.agency == "Health Canada") ZoneId.of("America/Toronto") else ZoneOffset.UTC
            out.add(enrich(NewsItem(itemId(url, guid.ifEmpty { title }), title, url, source.name, parseDate(date, zone), snippet, cat, agency = source.agency)))
        }
        return out
    }

    /** Parse official FDA Newly Added Drug Guidances HTML table. */
    fun parseFdaNewGuidances(html: String): List<GuidanceItem> {
        val doc = Jsoup.parse(html, FDA_NEW_GUIDANCES_URL)
        val out = ArrayList<GuidanceItem>()
        for (tr in doc.select("table tbody tr, table tr")) {
            val tds = tr.select("td")
            if (tds.size < 4) continue
            val topic = tds[0].text().trim()
            val linkEl = tds[1].selectFirst("a[href]")
            val title = (linkEl?.text() ?: tds[1].text()).trim()
            val url = linkEl?.absUrl("href")?.ifBlank { linkEl.attr("href") } ?: FDA_NEW_GUIDANCES_URL
            val status = TopicsAndWatch.parseGuidanceStatus(tds[2].text(), title)
            val dateMs = parseDate(tds[3].text())
            if (title.isEmpty()) continue
            out.add(GuidanceItem(itemId(url, title), title, canonicalize(url).ifEmpty { url }, "FDA", status, dateMs, 0L, topic))
        }
        return out.sortedByDescending { it.issueDateMillis }
    }

    private val DRUG_WL_OFFICES = listOf(
        "center for drug evaluation", "cder", "center for biologics", "cber",
        "pharmaceutical quality", "manufacturing quality", "compounding quality", "drug security",
        "human and animal drug", "office of drug"
    )

    /** Parse official FDA Warning Letters HTML table, filtered to drug/biologic offices or drug subjects. */
    fun parseFdaWarningLettersTable(html: String): List<NewsItem> {
        val doc = Jsoup.parse(html, FDA_WARNING_LETTERS_URL)
        val out = ArrayList<NewsItem>()
        for (tr in doc.select("table tbody tr, table tr")) {
            val tds = tr.select("td")
            if (tds.size < 5) continue
            val posted = tds[0].text().trim()
            val issued = tds[1].text().trim()
            val linkEl = tds[2].selectFirst("a[href]")
            val company = (linkEl?.text() ?: tds[2].text()).trim()
            val url = linkEl?.absUrl("href")?.ifBlank { linkEl.attr("href") } ?: ""
            val office = tds[3].text().trim()
            val subject = tds[4].text().trim()
            if (company.isEmpty() || url.isEmpty()) continue
            val officeLow = office.lowercase()
            if ("tobacco" in officeLow || "food" in officeLow || "veterinary" in officeLow || "radiological" in officeLow) continue
            val isDrugOffice = DRUG_WL_OFFICES.any { it in officeLow }
            val isDrugSubject = Categories.isDrugRelated(company, subject, url)
            if (!isDrugOffice && !isDrugSubject) continue
            val title = "Warning Letter: $company"
            val snippet = "$office — $subject".trim(' ', '—')
            val dateMs = parseDate(posted).takeIf { it > 0L } ?: parseDate(issued)
            val cat = Categories.classify(title, snippet, Categories.CMC)
            out.add(enrich(NewsItem(itemId(url, title), title, canonicalize(url).ifEmpty { url }, "FDA Warning Letters", dateMs, snippet, cat, agency = "FDA", isWarningLetter = true)))
        }
        return out
    }

    /** Parse official EMA Events RSS into CalendarEvents using dates stated in titles. */
    fun parseEmaEvents(xml: String): List<CalendarEvent> {
        val src = FeedSource("EMA Events", EMA_EVENTS_URL, false, Categories.OTHER, "EMA")
        val items = parseRss(xml, src)
        val out = ArrayList<CalendarEvent>()
        for (it in items) {
            val eventMs = TopicsAndWatch.extractEventDateMillis(it.title)
            if (eventMs > 0L) {
                out.add(CalendarEvent(it.id, it.title, eventMs, "EMA", "EMA Event", it.url))
            }
        }
        return out.sortedBy { it.dateMillis }
    }


    /** Parse official CDSCO Public Notices / Alerts HTML tables. */
    fun parseCdscoTable(html: String, baseUrl: String, sourceName: String, defaultCategory: String): List<NewsItem> {
        val doc = Jsoup.parse(html, baseUrl)
        val out = ArrayList<NewsItem>()
        for (tr in doc.select("table tr")) {
            val tds = tr.select("td")
            if (tds.size < 3) continue
            val title = cleanHtml(tds[1].text())
            if (title.length < 8) continue
            val dateStr = cleanHtml(tds[2].text())
            val linkEl = tr.selectFirst("a[href]")
            val url = linkEl?.absUrl("href")?.ifBlank { linkEl.attr("href") }?.ifBlank { baseUrl } ?: baseUrl
            val dateMs = parseDate(dateStr, IST)
            val cat = Categories.classify(title, "", defaultCategory)
            out.add(enrich(NewsItem(itemId(url, title), title, url, sourceName, dateMs, "", cat, agency = "CDSCO")))
            if (out.size >= 25) break
        }
        return out
    }

    /** Parse official WHO Newsroom OData JSON API. */
    fun parseWhoNewsApi(jsonText: String): List<NewsItem> {
        val root = JSONObject(jsonText)
        val arr = root.optJSONArray("value") ?: return emptyList()
        val out = ArrayList<NewsItem>()
        for (k in 0 until arr.length()) {
            val o = arr.optJSONObject(k) ?: continue
            val title = cleanHtml(o.optString("Title"))
            if (title.isEmpty()) continue
            val relUrl = o.optString("ItemDefaultUrl").trim()
            val url = if (relUrl.startsWith("http")) relUrl else "https://www.who.int/news/item" + (if (relUrl.startsWith("/")) relUrl else "/$relUrl")
            val overview = cleanHtml(o.optString("Overview")).take(500)
            val dateMs = parseDate(o.optString("PublicationDateAndTime"))
            val cat = Categories.classify(title, overview, Categories.OTHER)
            out.add(enrich(NewsItem(itemId(url, title), title, url, "WHO Newsroom", dateMs, overview, cat, agency = "WHO")))
        }
        return out
    }

    /** Parse official WHO Medical Product Alerts HTML page. */
    fun parseWhoAlertsPage(html: String): List<NewsItem> {
        val doc = Jsoup.parse(html, WHO_ALERTS_URL)
        val out = ArrayList<NewsItem>()
        val seen = HashSet<String>()
        val dateRe = Regex("""(\d{1,2}\s+[A-Za-z]+\s+20\d{2})""")
        for (a in doc.select("a[href*=medical-product-alert]")) {
            val url = a.absUrl("href").ifBlank { a.attr("href") }.trim()
            if (url.isEmpty() || !seen.add(url)) continue
            val raw = cleanHtml(a.text())
            if (raw.length < 15) continue
            val dm = dateRe.find(raw)
            val dateMs = if (dm != null) parseDate(dm.groupValues[1]) else 0L
            val title = raw.replace(dateRe, "").replace("Medical product alert", "", ignoreCase = true).trim().ifBlank { raw }
            out.add(enrich(NewsItem(itemId(url, title), title, url, "WHO Medical Product Alerts", dateMs, "WHO substandard and falsified medical product alert.", Categories.SAFETY, agency = "WHO")))
            if (out.size >= 20) break
        }
        return out
    }

    fun relevantItems(xml: String, src: FeedSource): List<NewsItem> {
        val parsed = parseRss(xml, src)
        if (src.agency != "FDA") return parsed.filter { Categories.isAgencyMedicineRelated(it) }
        return if (src.requireDrugFilter) parsed.filter { Categories.isDrugRelated(it.title, it.snippet, it.url) } else parsed
    }

    fun parseFdaDrugSafetyComms(html: String): List<NewsItem> {
        val out = ArrayList<NewsItem>()
        try {
            val doc = Jsoup.parse(html, FDA_DSC_URL)
            val seen = HashSet<String>()
            for (tr in doc.select("table tbody tr")) {
                val a = tr.selectFirst("a[href]") ?: continue
                val title = cleanHtml(a.text())
                val href = a.absUrl("href").ifBlank { a.attr("href") }
                if (title.length < 10 || href.isBlank() || !seen.add(href)) continue
                val tds = tr.select("td")
                val dateText = tds.firstOrNull { parseDate(it.text()) > 0L }?.text() ?: ""
                out.add(enrich(NewsItem(
                    id = itemId(href, title),
                    title = title,
                    url = href,
                    source = "FDA Drug Safety Communications",
                    publishedMillis = parseDate(dateText),
                    snippet = title,
                    category = Categories.SAFETY,
                    agency = "FDA",
                    priority = Priority.CRITICAL,
                )))
                if (out.size >= 20) break
            }
            if (out.isEmpty()) {
                for (a in doc.select("main a[href*='drug-safety-communication'], article a[href*='drug-safety-communication']")) {
                    val title = cleanHtml(a.text())
                    val href = a.absUrl("href").ifBlank { a.attr("href") }
                    if (title.length < 15 || href.isBlank() || !seen.add(href)) continue
                    out.add(enrich(NewsItem(
                        id = itemId(href, title),
                        title = title,
                        url = href,
                        source = "FDA Drug Safety Communications",
                        publishedMillis = 0L,
                        snippet = title,
                        category = Categories.SAFETY,
                        agency = "FDA",
                        priority = Priority.CRITICAL,
                    )))
                    if (out.size >= 15) break
                }
            }
        } catch (_: Exception) {}
        return out
    }

    /** Lightweight conditional fetch (ETag / If-Modified-Since) of critical safety feeds for 15-min background alerts. */
    fun fetchCriticalFeeds(context: Context? = null): List<NewsItem> {
        val condPrefs = context?.applicationContext?.getSharedPreferences("regpulse_http_cond", Context.MODE_PRIVATE)
        fun getCond(url: String): String? {
            val k = itemId(url, url)
            val etag = condPrefs?.getString("e_" + k, null)
            val lm = condPrefs?.getString("l_" + k, null)
            val resp = httpGetConditional(url, etag, lm)
            if (condPrefs != null) {
                val ed = condPrefs.edit()
                if (!resp.etag.isNullOrBlank()) ed.putString("e_" + k, resp.etag)
                if (!resp.lastModified.isNullOrBlank()) ed.putString("l_" + k, resp.lastModified)
                ed.apply()
            }
            return if (resp.notModified) null else resp.body
        }
        val criticalSources = SOURCES.filter {
            it.name in setOf("MedWatch Safety", "FDA Recalls", "MHRA Alerts & Recalls", "Health products recalls and alerts")
        }
        val pool = java.util.concurrent.Executors.newFixedThreadPool(5)
        val futures = ArrayList<java.util.concurrent.Future<List<NewsItem>>>()
        for (src in criticalSources) {
            futures.add(pool.submit<List<NewsItem>> {
                try {
                    val body = getCond(src.url) ?: return@submit emptyList()
                    relevantItems(body, src)
                } catch (e: Exception) {
                    SafeLog.recordNonFatal("criticalFeed." + src.agency, e)
                    emptyList()
                }
            })
        }
        futures.add(pool.submit<List<NewsItem>> {
            try {
                val body = getCond(FDA_DSC_URL) ?: return@submit emptyList()
                parseFdaDrugSafetyComms(body)
            } catch (e: Exception) {
                SafeLog.recordNonFatal("criticalFeed.FDA_DSC", e)
                emptyList()
            }
        })
        val all = ArrayList<NewsItem>()
        for (f in futures) {
            try { all.addAll(f.get(15, TimeUnit.SECONDS)) } catch (_: Exception) {}
        }
        pool.shutdownNow()
        return sortNewest(all.distinctBy { it.id })
    }

    fun fetchAll(): FetchResult {
        val items = LinkedHashMap<String, NewsItem>()
        val guidances = LinkedHashMap<String, GuidanceItem>()
        val events = LinkedHashMap<String, CalendarEvent>()
        val errors = ArrayList<String>()
        val pool = Executors.newFixedThreadPool(8)
        try {
            val rssTasks = SOURCES.map { src -> pool.submit(Callable { runCatching { httpGet(src.url) } }) }
            val guidTask = pool.submit(Callable { runCatching { httpGet(FDA_NEW_GUIDANCES_URL) } })
            val wlTask = pool.submit(Callable { runCatching { httpGet(FDA_WARNING_LETTERS_URL) } })
            val emaEvTask = pool.submit(Callable { runCatching { httpGet(EMA_EVENTS_URL) } })
            val cdscoPnTask = pool.submit(Callable { runCatching { httpGet(CDSCO_PUBLIC_NOTICES_URL) } })
            val cdscoAlTask = pool.submit(Callable { runCatching { httpGet(CDSCO_ALERTS_URL) } })
            val whoNewsTask = pool.submit(Callable { runCatching { httpGet(WHO_NEWS_API_URL) } })
            val whoAlertsTask = pool.submit(Callable { runCatching { httpGet(WHO_ALERTS_URL) } })

            for ((index, src) in SOURCES.withIndex()) {
                try {
                    val xml = rssTasks[index].get().getOrThrow()
                    for (it in relevantItems(xml, src)) {
                        items.putIfAbsent(it.id, it)
                        // Derive guidances from EMA guidelines & Health Canada guidance/consultation items
                        if ((src.agency == "EMA" && src.name.contains("guideline", true)) ||
                            (src.agency == "Health Canada" && (it.title.contains("guidance", true) || it.title.contains("consultation", true) || it.title.contains("monograph", true) || it.category == Categories.GUIDANCE)) ||
                            (src.agency == "MHRA" && (it.title.contains("guidance", true) || it.title.contains("consultation", true))) ||
                            (src.agency == "ICH" && (it.title.contains("guideline", true) || it.title.contains("draft", true) || it.title.contains("consultation", true) || it.title.contains("step", true))) ||
                            (src.agency == "PMDA" && (src.name.contains("Standards", true) || it.title.contains("guideline", true) || it.title.contains("guidance", true))) ||
                            (src.agency == "TGA" && (src.name.contains("Guidance", true) || it.title.contains("guidance", true)))
                        ) {
                            val st = TopicsAndWatch.parseGuidanceStatus("", it.title)
                            guidances.putIfAbsent(it.id, GuidanceItem(it.id, it.title, it.url, it.agency, st, it.publishedMillis, 0L, it.category))
                        }
                        // Derive FDA Advisory Committee calendar events from CDER/CBER announcements
                        if (src.agency == "FDA" && it.title.contains("Advisory Committee", true)) {
                            val evMs = TopicsAndWatch.extractEventDateMillis(it.title)
                            if (evMs > 0L) {
                                events.putIfAbsent(it.id, CalendarEvent(it.id, it.title, evMs, "FDA", "Advisory Committee", it.url))
                            }
                        }
                    }
                } catch (e: Exception) {
                    errors.add("${src.name}: ${e.message ?: e.javaClass.simpleName}")
                }
            }

            try {
                for (g in parseFdaNewGuidances(guidTask.get().getOrThrow())) guidances.putIfAbsent(g.id, g)
            } catch (e: Exception) {
                errors.add("FDA Guidances: ${e.message ?: e.javaClass.simpleName}")
            }

            try {
                for (wl in parseFdaWarningLettersTable(wlTask.get().getOrThrow())) items.putIfAbsent(wl.id, wl)
            } catch (e: Exception) {
                errors.add("FDA Warning Letters: ${e.message ?: e.javaClass.simpleName}")
            }

            try {
                for (ev in parseEmaEvents(emaEvTask.get().getOrThrow())) events.putIfAbsent(ev.id, ev)
            } catch (e: Exception) {
                errors.add("EMA Events: ${e.message ?: e.javaClass.simpleName}")
            }

            try {
                for (it in parseCdscoTable(cdscoPnTask.get().getOrThrow(), CDSCO_PUBLIC_NOTICES_URL, "CDSCO Public Notices", Categories.GUIDANCE)) items.putIfAbsent(it.id, it)
            } catch (e: Exception) {
                errors.add("CDSCO Notices: ${e.message ?: e.javaClass.simpleName}")
            }
            try {
                for (it in parseCdscoTable(cdscoAlTask.get().getOrThrow(), CDSCO_ALERTS_URL, "CDSCO Alerts", Categories.SAFETY)) items.putIfAbsent(it.id, it)
            } catch (e: Exception) {
                errors.add("CDSCO Alerts: ${e.message ?: e.javaClass.simpleName}")
            }
            try {
                for (it in parseWhoNewsApi(whoNewsTask.get().getOrThrow())) items.putIfAbsent(it.id, it)
            } catch (e: Exception) {
                errors.add("WHO News: ${e.message ?: e.javaClass.simpleName}")
            }
            try {
                for (it in parseWhoAlertsPage(whoAlertsTask.get().getOrThrow())) items.putIfAbsent(it.id, it)
            } catch (e: Exception) {
                errors.add("WHO Alerts: ${e.message ?: e.javaClass.simpleName}")
            }
        } finally {
            pool.shutdownNow()
        }
        return FetchResult(
            items = sortNewest(deduplicateItems(items.values.toList())),
            errors = errors,
            fetchedAtMillis = System.currentTimeMillis(),
            guidances = guidances.values.sortedByDescending { it.issueDateMillis },
            calendarEvents = events.values.sortedBy { it.dateMillis },
        )
    }

    fun normalizeTitleKey(title: String, agency: String): String {
        val norm = title.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()
        return agency.lowercase(Locale.US) + "::" + norm
    }

    /** Deduplicates items by canonical ID and normalized agency+title, keeping the richer entry. */
    fun deduplicateItems(list: List<NewsItem>): List<NewsItem> {
        val byId = LinkedHashMap<String, NewsItem>()
        val byTitle = LinkedHashMap<String, String>()
        for (item in list) {
            val existingById = byId[item.id]
            if (existingById != null) {
                if (itemRichness(item) > itemRichness(existingById)) byId[item.id] = item
                continue
            }
            val tKey = normalizeTitleKey(item.title, item.agency)
            val prevId = if (item.title.length >= 12) byTitle[tKey] else null
            if (prevId != null) {
                val prev = byId[prevId]
                if (prev != null && itemRichness(item) > itemRichness(prev)) {
                    byId.remove(prevId)
                    byId[item.id] = item
                    byTitle[tKey] = item.id
                }
                continue
            }
            byId[item.id] = item
            if (item.title.length >= 12) byTitle[tKey] = item.id
        }
        return byId.values.toList()
    }

    private fun itemRichness(i: NewsItem): Int =
        (if (i.publishedMillis > 0L) 100 else 0) +
            i.summary.length.coerceAtMost(200) +
            i.snippet.length.coerceAtMost(200) +
            (if (i.url.isNotBlank()) 50 else 0)

    fun sortNewest(list: List<NewsItem>): List<NewsItem> = list.sortedByDescending { it.publishedMillis }
}
