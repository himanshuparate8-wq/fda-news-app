package com.fdaranews.app

import java.util.Locale
import kotlin.math.ln

data class ExtractiveSummary(
    val sentences: List<String>,
    val matchedTerms: List<GlossaryTerm>,
    val impactHints: List<String>,
    val originLabel: String = "Extracted from official source",
)

data class DocSearchHit(
    val docId: String,
    val docName: String,
    val paragraphNumber: Int, // 1-based
    val text: String,
    val score: Double,
)

data class SubmissionTemplate(
    val id: String,
    val title: String,
    val agency: String,
    val pathwaySummary: String,
    val officialPortalUrl: String,
    val checklistItems: List<String>,
)

object RegulatoryAssistant {
    private val REG_SIGNAL_WORDS = listOf(
        "shall", "must", "required", "require", "mandatory", "deadline", "effective",
        "guidance", "guideline", "draft", "final", "safety", "recall", "warning",
        "approval", "approved", "authorisation", "authorization", "variation",
        "supplement", "pas", "cbe-30", "cbe-0", "cmc", "stability", "impurity",
        "nitrosamine", "ectd", "module 3", "labeling", "labelling", "pharmacovigilance",
        "inspection", "gmp", "cgmp", "compliance", "submission", "comment", "consultation",
    )

    private val STOP_WORDS = setOf(
        "the", "and", "for", "that", "this", "with", "from", "are", "was", "were",
        "have", "has", "had", "not", "but", "all", "can", "will", "one", "about",
        "which", "their", "there", "been", "into", "more", "other", "than", "then",
        "when", "what", "where", "who", "how", "should", "would", "could", "also",
    )

    /** Deterministic extractive summary from official text; never generates new claims. */
    fun summarizeText(title: String, paragraphs: List<String>, maxSentences: Int = 4): ExtractiveSummary {
        val rawText = paragraphs.joinToString(" ").ifBlank { title }
        val sentences = splitSentences(rawText).ifEmpty { listOf(title).filter { it.isNotBlank() } }
        val titleTokens = tokenize(title).toSet()

        val scored = sentences.mapIndexed { idx, s ->
            val lower = s.lowercase(Locale.US)
            var score = 0.0
            if (idx == 0) score += 2.5
            else if (idx <= 2) score += 1.2
            for (kw in REG_SIGNAL_WORDS) {
                if (kw in lower) score += 1.5
            }
            val overlap = tokenize(s).count { it in titleTokens }
            score += overlap * 0.8
            if (s.length in 50..280) score += 1.0
            if (s.length > 400) score -= 0.8
            Triple(idx, s, score)
        }

        val top = scored
            .sortedByDescending { it.third }
            .take(maxSentences)
            .sortedBy { it.first }
            .map { it.second }

        val fullLower = (title + " " + rawText).lowercase(Locale.US)
        val matchedTerms = Glossary.TERMS.filter { term ->
            val t = term.term.lowercase(Locale.US)
            t.length >= 3 && Regex("\\b" + Regex.escape(t) + "\\b").containsMatchIn(fullLower)
        }.take(6)

        val hints = deriveImpactHints(title, rawText)
        return ExtractiveSummary(
            sentences = top,
            matchedTerms = matchedTerms,
            impactHints = hints,
        )
    }

    /** Rule-based impact hints (always labelled as rule-based, never official guidance). */
    fun deriveImpactHints(title: String, text: String): List<String> {
        val lower = "$title $text".lowercase(Locale.US)
        val hints = ArrayList<String>()
        if (listOf("recall", "safety communication", "boxed warning", "withdrawal", "shortage", "alert").any { it in lower }) {
            hints.add("Safety / Recall signal: review affected products, labeling, and pharmacovigilance obligations.")
        }
        if (listOf("cmc", "stability", "impurity", "nitrosamine", "specification", "analytical", "module 3", "manufacturing").any { it in lower }) {
            hints.add("CMC / Quality signal: assess Module 3 dossier impact, change control, and stability/analytical procedures.")
        }
        if (listOf("variation", "supplement", "pas", "cbe-30", "cbe-0", "post-approval", "lifecycle", "snds").any { it in lower }) {
            hints.add("Post-approval lifecycle signal: check reporting category and submission timelines for active registrations.")
        }
        if (listOf("labeling", "labelling", "prescribing information", "smpc", "package leaflet", "medication guide").any { it in lower }) {
            hints.add("Labeling signal: verify core data sheet (CCDS) and regional labeling alignment.")
        }
        if (listOf("comment", "consultation", "draft guidance", "draft guideline", "step 2").any { it in lower }) {
            hints.add("Draft / Consultation signal: check comment deadline if your organisation wishes to submit feedback.")
        }
        if (listOf("ectd", "submission", "validation", "portal", "gateway").any { it in lower }) {
            hints.add("eCTD / Publishing signal: review submission validation rules and publishing tools.")
        }
        if (hints.isEmpty()) {
            hints.add("General monitoring item: verify applicability against your active product portfolio and markets.")
        }
        return hints
    }

    /** On-device BM25-like search over uploaded DOCX/TXT documents returning paragraph references. */
    fun searchDocuments(query: String, docs: List<UploadedDoc>, maxHits: Int = 12): List<DocSearchHit> {
        val qTokens = tokenize(query)
        if (qTokens.isEmpty() || docs.isEmpty()) return emptyList()

        val allParas = ArrayList<Triple<UploadedDoc, Int, List<String>>>()
        for (d in docs) {
            d.paragraphs.forEachIndexed { idx, p ->
                allParas.add(Triple(d, idx + 1, tokenize(p)))
            }
        }
        if (allParas.isEmpty()) return emptyList()

        val totalDocs = allParas.size.toDouble()
        val avgLen = allParas.sumOf { it.third.size }.toDouble() / totalDocs.coerceAtLeast(1.0)
        val df = HashMap<String, Int>()
        for (qt in qTokens.distinct()) {
            df[qt] = allParas.count { qt in it.third }
        }

        val k1 = 1.5
        val b = 0.75
        val hits = ArrayList<DocSearchHit>()
        for ((doc, paraNum, tokens) in allParas) {
            if (tokens.isEmpty()) continue
            var score = 0.0
            for (qt in qTokens) {
                val tf = tokens.count { it == qt }.toDouble()
                if (tf <= 0.0) continue
                val n = (df[qt] ?: 0).toDouble()
                val idf = ln(((totalDocs - n + 0.5) / (n + 0.5)) + 1.0)
                val denom = tf + k1 * (1.0 - b + b * (tokens.size / avgLen.coerceAtLeast(1.0)))
                score += idf * ((tf * (k1 + 1.0)) / denom)
            }
            if (score > 0.0) {
                hits.add(DocSearchHit(doc.id, doc.name, paraNum, doc.paragraphs[paraNum - 1], score))
            }
        }
        return hits.sortedByDescending { it.score }.take(maxHits)
    }

    fun splitSentences(text: String): List<String> {
        val cleaned = text.replace(Regex("""\s+"""), " ").trim()
        if (cleaned.isEmpty()) return emptyList()
        return cleaned.split(Regex("""(?<=[.!?])\s+(?=[A-Z0-9])"""))
            .map { it.trim() }
            .filter { it.length >= 20 }
    }

    fun tokenize(text: String): List<String> =
        text.lowercase(Locale.US)
            .split(Regex("""[^a-z0-9]+"""))
            .filter { it.length >= 2 && it !in STOP_WORDS }

    /** General submission preparation templates (always labelled as general templates, never agency requirements). */
    val SUBMISSION_TEMPLATES: List<SubmissionTemplate> = listOf(
        SubmissionTemplate(
            id = "fda_pas_cbe30",
            title = "US FDA Post-Approval CMC Supplement (PAS / CBE-30)",
            agency = "FDA",
            pathwaySummary = "General preparation checklist for US post-approval CMC changes under 21 CFR 314.70 (verify current FDA guidance before filing).",
            officialPortalUrl = "https://www.fda.gov/drugs/guidances-drugs/newly-added-guidance-documents-drugs",
            checklistItems = listOf(
                "Confirm reporting category (PAS, CBE-30, CBE-0, or Annual Report) against current FDA CMC guidance",
                "Prepare FDA Form 356h and cover letter with clear summary of change",
                "Update CTD Module 1 regional administrative forms and labeling (if impacted)",
                "Update CTD Module 2.3 Quality Overall Summary (QOS) for affected sections",
                "Update CTD Module 3.2.S / 3.2.P sections with comparative data and updated specifications",
                "Include executed batch records, analytical validation/transfer, and stability commitment/data",
                "Run eCTD validation check before ESG submission",
            ),
        ),
        SubmissionTemplate(
            id = "ema_variation",
            title = "EU / EMA Post-Authorisation Variation (Type IA / IB / II)",
            agency = "EMA",
            pathwaySummary = "General preparation checklist for EU variations (confirm classification against current European Commission Variation Guidelines).",
            officialPortalUrl = "https://www.ema.europa.eu/en/human-regulatory-overview/post-authorisation",
            checklistItems = listOf(
                "Confirm variation classification code (Type IA, IAIN, IB, or Type II) and grouping rules",
                "Complete electronic Application Form (eAF) and cover letter",
                "Prepare present vs. proposed comparison table for all modified dossier sections",
                "Update Module 1 (SmPC, Annex II, Labelling, Package Leaflet) if affected",
                "Update Module 2.3 QOS and Module 3 quality documentation with supporting batch/stability data",
                "Verify CEP / ASMF version alignment if drug substance is affected",
                "Validate eCTD sequence against current EU eCTD validation criteria",
            ),
        ),
        SubmissionTemplate(
            id = "hc_snds",
            title = "Health Canada Post-NOC Change (SNDS / Level III)",
            agency = "Health Canada",
            pathwaySummary = "General preparation checklist for Health Canada post-NOC quality/safety changes (confirm level in Health Canada Post-NOC Changes guidance).",
            officialPortalUrl = "https://www.canada.ca/en/health-canada/services/drugs-health-products/drug-products.html",
            checklistItems = listOf(
                "Confirm change level (Level I Supplement, Level II Notifiable Change, or Level III Annual Notification)",
                "Prepare Regulatory Enrolment Process (REP) XML files and cover letter",
                "Update Product Monograph (Parts I, II, III) and mock-up labels if impacted",
                "Prepare Certified Product Information Document (CPID-CE) updates",
                "Update Module 2.3 QOS and Module 3 with comparative quality/stability data",
                "Validate eCTD sequence against Health Canada validation rules",
            ),
        ),
        SubmissionTemplate(
            id = "ich_ctd_m3",
            title = "Global ICH CTD Module 3 (Quality / CMC) Readiness",
            agency = "ICH",
            pathwaySummary = "General cross-region CMC readiness template aligned with ICH M4Q and Q-series guidelines.",
            officialPortalUrl = "https://ich.org/page/quality-guidelines",
            checklistItems = listOf(
                "3.2.S: Verify API manufacturer GMP/CEP/DMF status, route of synthesis, and impurity profile (ICH Q3A/Q3C/Q3D/M7)",
                "3.2.P.1–P.2: Confirm formulation composition, excipient compendial compliance, and pharmaceutical development (ICH Q8)",
                "3.2.P.3: Confirm batch formula, manufacturing process flow, IPCs, and process validation status",
                "3.2.P.5: Verify drug product specifications (ICH Q6A), analytical method validation (ICH Q2(R2)), and batch analyses",
                "3.2.P.7–P.8: Confirm container closure suitability and stability data/protocols (ICH Q1A–Q1E)",
                "Verify regional Module 1 requirements for each target market before publishing",
            ),
        ),
        SubmissionTemplate(
            id = "cdsco_filing",
            title = "CDSCO India Regulatory Filing Readiness",
            agency = "CDSCO",
            pathwaySummary = "General preparation checklist for CDSCO SUGAM submissions (verify latest CDSCO notices and New Drugs and Clinical Trials Rules).",
            officialPortalUrl = "https://cdsco.gov.in/opencms/opencms/en/Notifications/Public-Notices/",
            checklistItems = listOf(
                "Verify applicable SUGAM application form and fee challan requirements",
                "Prepare covering letter, Free Sale Certificate / CoPP (if import), and site GMP certificates",
                "Compile CTD dossier (Modules 1–3, plus 4–5 as applicable to application type)",
                "Verify Indian Pharmacopoeia (IP) / compendial testing and labeling compliance",
                "Cross-check recent CDSCO Public Notices and Alerts for any updated requirements",
            ),
        ),
    )
}
