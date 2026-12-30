package com.fdaranews.app

/** Keyword classifier. Rules copied from the FDA digest project's config.json. */
object Categories {
    const val CMC = "CMC & Manufacturing"
    const val LIFECYCLE = "Post-approval & Lifecycle"
    const val SAFETY = "Safety & Pharmacovigilance"
    const val LABELING = "Labeling"
    const val ANDA = "ANDA/NDA/BLA"
    const val ECTD = "eCTD & Submissions"
    const val GUIDANCE = "Guidance & Policy"
    const val APPROVALS = "Approvals & Launches"
    const val OTHER = "Other"

    val ALL = listOf(CMC, LIFECYCLE, SAFETY, LABELING, ANDA, ECTD, GUIDANCE, APPROVALS, OTHER)

    private val RULES: List<Pair<String, List<String>>> = listOf(
        CMC to listOf("cmc", "chemistry, manufacturing", "manufacturing", "cgmp", "gmp", "quality", "stability",
            "validation", "sterile", "aseptic", "impurity", "nitrosamine", "excipient", "api", "drug substance",
            "drug product", "facility", "inspection", "form 483", "warning letter", "batch", "dissolution", "specification"),
        LIFECYCLE to listOf("post-approval", "postapproval", "supplement", "pas", "cbe-30", "cbe-0", "annual report",
            "lifecycle", "variation", "scale-up", "supac", "comparability protocol", "site transfer",
            "manufacturing change", "change control", "variations", "post-authorisation", "post-noc"),
        SAFETY to listOf("safety communication", "medwatch", "pharmacovigilance", "adverse", "faers", "rems", "recall",
            "market withdrawal", "safety alert", "contamination", "side effect", "risk evaluation",
            "postmarketing safety", "post-marketing", "warning", "death", "injury", "toxicity", "overdose", "prac", "dhpc", "recalls"),
        LABELING to listOf("labeling", "label", "boxed warning", "black box", "prescribing information",
            "medication guide", "package insert", "contraindication", "indication", "dosage and administration",
            "safety labeling change", "slc", "product monograph", "labelling", "smpc", "electronic product information"),
        ANDA to listOf("anda", "nda", "bla", "abbreviated new drug", "new drug application", "biologics license",
            "biosimilar", "gdufa", "pdufa", "bsufa", "generic drug", "orange book", "purple book", "bioequivalence",
            "complete response letter", "crl", "priority review", "breakthrough therapy", "fast track", "orphan drug", "din", "artg", "chmp", "marketing authorisation application"),
        ECTD to listOf("ectd", "electronic submission", "electronic format", "esg", "electronic submissions gateway",
            "ctd", "module 1", "module 2", "module 3", "study data", "cdisc", "send", "sdtm", "spl",
            "structured product labeling", "validation criteria", "technical conformance", "electronic submissions", "common electronic submissions gateway"),
        GUIDANCE to listOf("guidance", "draft guidance", "final guidance", "ich", "policy", "federal register",
            "rulemaking", "proposed rule", "final rule", "cfr", "docket", "public meeting", "advisory committee",
            "workshop", "monograph", "q&a", "guideline", "guidelines", "consultation"),
        APPROVALS to listOf("approves", "approved", "approval", "novel drug", "first generic",
            "grants accelerated approval", "authorizes", "authorization", "clears", "launch", "new indication", "noc", "notice of compliance", "marketing authorisation"),
    )

    private val INCLUDE = listOf("drug", "drugs", "medicine", "medicines", "medication", "pharmaceutical", "pharma",
        "biologic", "biologics", "biosimilar", "vaccine", "vaccines", "cder", "cber", "nda", "anda", "bla", "gdufa",
        "pdufa", "bsufa", "ectd", "cgmp", "cmc", "tablet", "tablets", "capsule", "capsules", "injection", "injectable",
        "vial", "infusion", "oral solution", "suspension", "inhaler", "ointment", "cream", "gel", "ophthalmic",
        "sterile", "compounded", "compounding", "active ingredient", "prescription", "otc", "over-the-counter",
        "monograph", "boxed warning", "labeling", "prescribing information", "rems", "pharmacovigilance", "faers",
        "safety communication", "generic", "oncology", "antibiotic", "insulin", "opioid", "gene therapy",
        "cell therapy", "monoclonal antibody", "glp-1", "clinical trial", "advisory committee", "guidance")

    private val EXCLUDE = listOf("salmonella", "listeria", "e. coli", "undeclared milk", "undeclared soy",
        "undeclared wheat", "undeclared peanuts", "undeclared tree nuts", "undeclared egg", "undeclared sesame",
        "undeclared sulfites", "seafood", "pomfret", "shrimp", "cheese", "ice cream", "bakery", "cookies", "pet food",
        "dog food", "cat food", "infant formula", "medical device", "catheter", "pacemaker", "defibrillator", "stent",
        "ventilator", "syringe pump", "introducer", "surgical mesh", "tobacco", "e-cigarette", "vape", "cosmetic",
        "sunscreen", "iv pump", "infusion pump", "cdrh", "iv pumps", "infusion pumps")

    private val FOOD_HINTS = listOf("food", "foods", "allergen", "allergy alert", "undeclared", "snack", "snacks",
        "chocolate", "croissant", "croissants", "sauce", "dip", "hummus", "salad", "nutrition products")

    private val APPROVAL_HINTS = listOf("approves", "approved", "approval", "treatment", "therapy", "therapeutic")

    private val patternCache = HashMap<String, Regex>()

    /** Word-boundary match so short acronyms (nda, bla, api, pas) don't match inside other words. */
    fun matches(keyword: String, text: String): Boolean {
        val kw = keyword.trim().lowercase()
        if (kw.isEmpty()) return false
        val re = patternCache.getOrPut(kw) { Regex("(?<!\\w)" + Regex.escape(kw) + "(?!\\w)") }
        return re.containsMatchIn(text)
    }

    fun classify(title: String, snippet: String, defaultCategory: String): String {
        val text = "$title $snippet".lowercase()
        var best = if (defaultCategory in ALL) defaultCategory else OTHER
        var bestScore = 0
        for ((cat, kws) in RULES) {
            val score = kws.count { matches(it, text) }
            if (score > bestScore) { bestScore = score; best = cat }
        }
        return best
    }

    fun isDrugRelated(title: String, snippet: String, url: String): Boolean {
        // "Food and Drug Administration" contains "drug"; remove it so food recalls that mention FDA are not kept.
        val hay = "$title $snippet $url".lowercase().replace("food and drug administration", "fda")
        if ("/medical-devices/" in url.lowercase()) return false
        val hasDrug = INCLUDE.any { matches(it, hay) }
        val hasExclude = EXCLUDE.any { matches(it, hay) } || FOOD_HINTS.any { matches(it, hay) }
        if (hasExclude) return false
        if (hasDrug) return true
        // Press releases about drug approvals often never say "drug"; keep approval/treatment news unless excluded above.
        return APPROVAL_HINTS.any { matches(it, hay) }
    }

    /** The additional agencies' selected feeds are medicine-specific; exclude obvious unrelated notices. */
    fun isAgencyMedicineRelated(item: NewsItem): Boolean {
        val title = item.title.lowercase()
        val url = item.url.lowercase()
        if ("/medicines/veterinary" in url || "/veterinary-" in url) return false
        val nonMedicine = listOf("veterinary", "medical device", "medical devices", "cosmetic", "cosmetics", "food recall")
        if (nonMedicine.any { matches(it, title) }) return matches("human and veterinary", title)
        return true
    }

    /** Map category text from an external digest file (long or short names) to an app category. */
    fun normalize(name: String): String {
        val n = name.trim().lowercase()
        ALL.firstOrNull { it.lowercase() == n }?.let { return it }
        return when {
            n.startsWith("cmc") -> CMC
            n.startsWith("post-approval") -> LIFECYCLE
            n.contains("safety") -> SAFETY
            n.startsWith("label") -> LABELING
            n.contains("anda") -> ANDA
            n.contains("ectd") -> ECTD
            n.contains("guidance") -> GUIDANCE
            n.contains("approval") -> APPROVALS
            else -> OTHER
        }
    }

    private val CRITICAL_KW = listOf(
        "safety communication", "drug safety update", "class i recall", "class 1 recall",
        "warning letter", "boxed warning", "black box", "drug shortage", "shortage",
        "market withdrawal", "contaminated", "counterfeit", "immediate recall", "class 1 medicines recall"
    )
    private val IMPORTANT_KW = listOf(
        "final guidance", "guidance for industry", "approves", "approval", "approved",
        "marketing authorisation", "labeling change", "label update", "prescribing information",
        "safety alert", "safety update", "safety measures", "recall", "variation", "supplement", "cbe-30", "pas", "dhpc", "prac"
    )

    /** Rule-based, keyword-driven priority (Critical / Important / Info). */
    fun classifyPriority(title: String, snippet: String, category: String, isWarningLetter: Boolean = false): Priority {
        if (isWarningLetter) return Priority.CRITICAL
        val text = "$title $snippet".lowercase()
        if (CRITICAL_KW.any { matches(it, text) }) return Priority.CRITICAL
        if (category == APPROVALS || category == LABELING || IMPORTANT_KW.any { matches(it, text) }) return Priority.IMPORTANT
        return Priority.INFO
    }

}
