package com.fdaranews.app

import android.content.Context
import androidx.compose.runtime.Immutable
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class CcMarket(val code: String, val label: String, val authority: String) {
    US("US", "United States (FDA)", "US FDA"),
    EU("EU", "European Union (EMA/EC)", "EU EMA / EC"),
    CA("CA", "Canada (Health Canada)", "Health Canada");

    companion object {
        fun fromCode(code: String): CcMarket? = entries.firstOrNull { it.code.equals(code, ignoreCase = true) }
    }
}

enum class CcDosageForm(val code: String, val label: String, val inValidatedScope: Boolean) {
    IR_ORAL_SOLID("IR_ORAL_SOLID", "Immediate-Release Oral Solid (Tablet / Capsule)", true),
    MR_ORAL_SOLID("MR_ORAL_SOLID", "Modified-Release Oral Solid (ER / DR / CR)", true),
    STERILE_INJECTABLE("STERILE_INJECTABLE", "Sterile / Injectable / Ophthalmic", false),
    LIQUID_SEMISOLID("LIQUID_SEMISOLID", "Non-Sterile Liquid / Semisolid", false),
    BIOLOGIC("BIOLOGIC", "Biologic / Biosimilar", false),
    OTHER("OTHER", "Other Dosage Form (Inhalation / Transdermal / etc.)", false);

    companion object {
        fun fromCode(code: String): CcDosageForm =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: IR_ORAL_SOLID
    }
}

enum class CcSeverity(val code: String) {
    MAJOR("MAJOR"),
    MODERATE("MODERATE"),
    MINOR("MINOR"),
    RECORD("RECORD"),
    JUDGEMENT("JUDGEMENT");

    companion object {
        fun fromCode(code: String): CcSeverity =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: JUDGEMENT
    }
}

enum class CcBasisLabel(val label: String) {
    RULE_MATCH("Rule match: all conditions met"),
    PARTIAL_JUDGEMENT("Partial; judgement needed"),
    JUDGEMENT_REQUIRED("Requires RA judgement");

    companion object {
        fun fromName(name: String): CcBasisLabel =
            entries.firstOrNull { it.name == name } ?: JUDGEMENT_REQUIRED
    }
}

enum class CcAssessmentStatus(val label: String) {
    DRAFT("Draft"),
    FINAL("Final");

    companion object {
        fun fromName(name: String): CcAssessmentStatus =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: DRAFT
    }
}

@Immutable
data class CcSourceDoc(
    val id: String,
    val market: String,
    val authority: String,
    val title: String,
    val version: String,
    val effectiveDate: String,
    val url: String,
    val lastVerifiedDate: String,
)

@Immutable
data class CcQuestionOption(val value: String, val label: String)

@Immutable
data class CcQuestion(
    val id: String,
    val prompt: String,
    val helpText: String,
    val type: String, // "yes_no_unknown" | "choice"
    val options: List<CcQuestionOption>,
)

@Immutable
data class CcChangeType(
    val id: String,
    val title: String,
    val shortTitle: String,
    val category: String,
    val description: String,
    val keywords: List<String>,
    val questions: List<CcQuestion>,
)

@Immutable
data class CcSupportingDoc(
    val title: String,
    val ctdSection: String,
    val required: String, // "Submit" | "Retain"
)

@Immutable
data class CcRule(
    val id: String,
    val market: String,
    val changeTypeId: String,
    val priority: Int,
    val dosageFormFilter: String, // "ANY_ORAL_SOLID" | "IR_ORAL_SOLID" | "MR_ORAL_SOLID"
    val conditions: Map<String, List<String>>,
    val category: String,
    val severity: CcSeverity,
    val implementationTiming: String,
    val reviewTimeline: String,
    val clause: String,
    val sourceId: String,
    val supportingDocuments: List<CcSupportingDoc>,
    val rationale: String,
    val requiresJudgement: Boolean,
)

@Immutable
data class CcRulePack(
    val packVersion: String,
    val lastVerifiedDate: String,
    val validatedScope: String,
    val sources: List<CcSourceDoc>,
    val changeTypes: List<CcChangeType>,
    val rules: List<CcRule>,
) {
    fun sourceById(id: String): CcSourceDoc? = sources.firstOrNull { it.id == id }
    fun changeTypeById(id: String): CcChangeType? = changeTypes.firstOrNull { it.id == id }
}

@Immutable
data class CcLinkedReference(
    val itemId: String,
    val title: String,
    val agency: String,
    val url: String,
)

@Immutable
data class CcOverrideNote(
    val overriddenCategory: String,
    val reason: String,
    val recordedAtMillis: Long,
)

@Immutable
data class CcMarketOutcome(
    val market: CcMarket,
    val matchedRuleId: String?,
    val filingCategory: String,
    val severity: CcSeverity,
    val basis: CcBasisLabel,
    val requiresJudgement: Boolean,
    val judgementReasons: List<String>,
    val implementationTiming: String,
    val reviewTimeline: String,
    val clause: String,
    val sourceTitle: String,
    val sourceUrl: String,
    val rationale: String,
    val supportingDocuments: List<CcSupportingDoc>,
    val overrideNote: CcOverrideNote? = null,
)

@Immutable
data class CcIntakeInput(
    val productName: String,
    val trackWiseRef: String = "",
    val dosageForm: CcDosageForm = CcDosageForm.IR_ORAL_SOLID,
    val markets: List<CcMarket> = listOf(CcMarket.US, CcMarket.EU, CcMarket.CA),
    val changeTypeId: String,
    val presentState: String = "",
    val proposedState: String = "",
    val description: String = "",
    val answers: Map<String, String> = emptyMap(),
    val multipleRelatedChanges: Boolean = false,
)

@Immutable
data class CcSavedAssessment(
    val id: String = UUID.randomUUID().toString(),
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
    val status: CcAssessmentStatus = CcAssessmentStatus.DRAFT,
    val rulePackVersion: String,
    val rulePackVerifiedDate: String,
    val input: CcIntakeInput,
    val outcomes: List<CcMarketOutcome>,
    val checkedDocKeys: Set<String> = emptySet(),
    val linkedReferences: List<CcLinkedReference> = emptyList(),
)

object ChangeControlEngine {
    const val ASSET_FILE = "change_control_rules_v1.json"
    const val DECISION_SUPPORT_BANNER =
        "Decision support only — verify against current guidance; record the final decision in your QMS."

    @Volatile
    private var cachedPack: CcRulePack? = null

    fun loadFromAssets(context: Context): CcRulePack {
        cachedPack?.let { return it }
        val jsonText = context.assets.open(ASSET_FILE).bufferedReader().use { it.readText() }
        val pack = parseRulePack(jsonText)
        cachedPack = pack
        return pack
    }

    fun parseRulePack(jsonText: String): CcRulePack {
        val root = JSONObject(jsonText)
        val sources = mutableListOf<CcSourceDoc>()
        val sArr = root.getJSONArray("sources")
        for (i in 0 until sArr.length()) {
            val o = sArr.getJSONObject(i)
            sources.add(
                CcSourceDoc(
                    id = o.getString("id"),
                    market = o.getString("market"),
                    authority = o.getString("authority"),
                    title = o.getString("title"),
                    version = o.getString("version"),
                    effectiveDate = o.getString("effectiveDate"),
                    url = o.getString("url"),
                    lastVerifiedDate = o.getString("lastVerifiedDate"),
                )
            )
        }

        val changeTypes = mutableListOf<CcChangeType>()
        val ctArr = root.getJSONArray("changeTypes")
        for (i in 0 until ctArr.length()) {
            val o = ctArr.getJSONObject(i)
            val kwArr = o.optJSONArray("keywords") ?: JSONArray()
            val keywords = (0 until kwArr.length()).map { kwArr.getString(it) }
            val qArr = o.getJSONArray("questions")
            val questions = (0 until qArr.length()).map { qi ->
                val qo = qArr.getJSONObject(qi)
                val optArr = qo.optJSONArray("options") ?: JSONArray()
                val options = (0 until optArr.length()).map { oi ->
                    val oo = optArr.getJSONObject(oi)
                    CcQuestionOption(oo.getString("value"), oo.getString("label"))
                }
                CcQuestion(
                    id = qo.getString("id"),
                    prompt = qo.getString("prompt"),
                    helpText = qo.optString("helpText", ""),
                    type = qo.getString("type"),
                    options = options,
                )
            }
            changeTypes.add(
                CcChangeType(
                    id = o.getString("id"),
                    title = o.getString("title"),
                    shortTitle = o.optString("shortTitle", o.getString("title")),
                    category = o.optString("category", "CMC"),
                    description = o.optString("description", ""),
                    keywords = keywords,
                    questions = questions,
                )
            )
        }

        val rules = mutableListOf<CcRule>()
        val rArr = root.getJSONArray("rules")
        for (i in 0 until rArr.length()) {
            val o = rArr.getJSONObject(i)
            val condObj = o.optJSONObject("conditions") ?: JSONObject()
            val conditions = linkedMapOf<String, List<String>>()
            val keys = condObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = condObj.get(k)
                conditions[k] = when (v) {
                    is JSONArray -> (0 until v.length()).map { v.getString(it) }
                    else -> listOf(v.toString())
                }
            }
            val dArr = o.optJSONArray("supportingDocuments") ?: JSONArray()
            val docs = (0 until dArr.length()).map { di ->
                val dObj = dArr.getJSONObject(di)
                CcSupportingDoc(
                    title = dObj.getString("title"),
                    ctdSection = dObj.optString("ctdSection", ""),
                    required = dObj.optString("required", "Submit"),
                )
            }
            rules.add(
                CcRule(
                    id = o.getString("id"),
                    market = o.getString("market"),
                    changeTypeId = o.getString("changeTypeId"),
                    priority = o.optInt("priority", 50),
                    dosageFormFilter = o.optString("dosageFormFilter", "ANY_ORAL_SOLID"),
                    conditions = conditions,
                    category = o.getString("category"),
                    severity = CcSeverity.fromCode(o.optString("severity", "JUDGEMENT")),
                    implementationTiming = o.getString("implementationTiming"),
                    reviewTimeline = o.optString("reviewTimeline", "Not specified in guidance"),
                    clause = o.getString("clause"),
                    sourceId = o.getString("sourceId"),
                    supportingDocuments = docs,
                    rationale = o.getString("rationale"),
                    requiresJudgement = o.optBoolean("requiresJudgement", false),
                )
            )
        }

        return CcRulePack(
            packVersion = root.getString("packVersion"),
            lastVerifiedDate = root.getString("lastVerifiedDate"),
            validatedScope = root.optString("validatedScope", ""),
            sources = sources,
            changeTypes = changeTypes,
            rules = rules,
        )
    }

    fun filterChangeTypes(pack: CcRulePack, query: String): List<CcChangeType> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return pack.changeTypes
        return pack.changeTypes.filter { ct ->
            ct.title.lowercase().contains(q) ||
                ct.shortTitle.lowercase().contains(q) ||
                ct.category.lowercase().contains(q) ||
                ct.description.lowercase().contains(q) ||
                ct.keywords.any { it.lowercase().contains(q) }
        }
    }

    fun evaluate(pack: CcRulePack, input: CcIntakeInput): List<CcMarketOutcome> {
        val markets = input.markets.ifEmpty { listOf(CcMarket.US, CcMarket.EU, CcMarket.CA) }
        return markets.map { market -> evaluateForMarket(pack, input, market) }
    }

    private fun evaluateForMarket(pack: CcRulePack, input: CcIntakeInput, market: CcMarket): CcMarketOutcome {
        val reasons = mutableListOf<String>()
        val inScope = input.dosageForm.inValidatedScope
        if (!inScope) {
            reasons.add("Dosage form (${input.dosageForm.label}) is outside validated generic oral solid scope; RA judgement required.")
        }
        if (input.multipleRelatedChanges) {
            reasons.add("Multiple related changes flagged: combined changes generally follow the highest reporting category and require RA review.")
        }

        val changeType = pack.changeTypeById(input.changeTypeId)
        val unknownQuestions = changeType?.questions.orEmpty().filter { q ->
            val ans = input.answers[q.id]?.lowercase().orEmpty()
            ans.isBlank() || ans == "unknown"
        }

        // If outside validated dosage form scope, never emit a false exact rule match.
        val marketRules = pack.rules
            .filter { it.market.equals(market.code, ignoreCase = true) && it.changeTypeId == input.changeTypeId }
            .sortedByDescending { it.priority }

        val defaultSource = pack.sources.firstOrNull { it.market.equals(market.code, ignoreCase = true) }

        if (!inScope) {
            val refClause = marketRules.firstOrNull()?.clause ?: (defaultSource?.title ?: market.authority)
            return CcMarketOutcome(
                market = market,
                matchedRuleId = null,
                filingCategory = "Requires RA judgement",
                severity = CcSeverity.JUDGEMENT,
                basis = CcBasisLabel.JUDGEMENT_REQUIRED,
                requiresJudgement = true,
                judgementReasons = reasons,
                implementationTiming = "Do not implement before RA confirms the applicable filing category for ${input.dosageForm.label}.",
                reviewTimeline = "Not specified — depends on confirmed category.",
                clause = "Outside validated oral solid scope (reference: $refClause)",
                sourceTitle = defaultSource?.title ?: market.authority,
                sourceUrl = defaultSource?.url.orEmpty(),
                rationale = "Bundled rules are validated for immediate-release and modified-release oral solid dosage forms. Sterile, liquid/semisolid, biologic, and device-metered products have distinct risk thresholds.",
                supportingDocuments = emptyList(),
            )
        }

        // Find highest-priority rule whose dosageFormFilter and all conditions match
        val matched = marketRules.firstOrNull { rule ->
            dosageMatches(rule.dosageFormFilter, input.dosageForm) &&
                rule.conditions.all { (qId, accepted) ->
                    val ans = input.answers[qId]?.trim()?.lowercase().orEmpty()
                    accepted.any { it.equals(ans, ignoreCase = true) }
                }
        }

        if (matched == null) {
            if (unknownQuestions.isNotEmpty()) {
                reasons.add(
                    "Condition(s) answered Unknown or left blank: " +
                        unknownQuestions.joinToString("; ") { it.prompt.take(60) }
                )
            } else {
                reasons.add("Condition combination does not match a single pre-classified rule in ${market.authority} tables.")
            }
            val refRule = marketRules.firstOrNull()
            val refSource = refRule?.let { pack.sourceById(it.sourceId) } ?: defaultSource
            return CcMarketOutcome(
                market = market,
                matchedRuleId = null,
                filingCategory = "Requires RA judgement",
                severity = CcSeverity.JUDGEMENT,
                basis = CcBasisLabel.JUDGEMENT_REQUIRED,
                requiresJudgement = true,
                judgementReasons = reasons,
                implementationTiming = "Confirm all regulatory conditions before implementing or filing.",
                reviewTimeline = "Not specified — depends on confirmed category.",
                clause = refRule?.clause ?: (refSource?.title ?: market.authority),
                sourceTitle = refSource?.title ?: market.authority,
                sourceUrl = refSource?.url.orEmpty(),
                rationale = "No rule matched all conditions for ${market.label}. Never silently downgrade a filing category; review the official guidance directly.",
                supportingDocuments = refRule?.supportingDocuments.orEmpty(),
            )
        }

        // Check if any non-matched questions for this change type were Unknown
        val otherUnknowns = unknownQuestions.filter { it.id !in matched.conditions.keys }
        if (otherUnknowns.isNotEmpty() && matched.severity != CcSeverity.MAJOR) {
            reasons.add("Additional condition(s) marked Unknown — confirm they do not trigger a higher category.")
        }
        if (matched.requiresJudgement) {
            reasons.add("Official guidance requires RA judgement to confirm exact subcategory or bundling.")
        }

        val needsJudgement = matched.requiresJudgement || reasons.isNotEmpty()
        val basis = when {
            !needsJudgement -> CcBasisLabel.RULE_MATCH
            matched.severity == CcSeverity.JUDGEMENT -> CcBasisLabel.JUDGEMENT_REQUIRED
            else -> CcBasisLabel.PARTIAL_JUDGEMENT
        }
        val src = pack.sourceById(matched.sourceId) ?: defaultSource

        return CcMarketOutcome(
            market = market,
            matchedRuleId = matched.id,
            filingCategory = matched.category,
            severity = matched.severity,
            basis = basis,
            requiresJudgement = needsJudgement,
            judgementReasons = reasons,
            implementationTiming = matched.implementationTiming,
            reviewTimeline = matched.reviewTimeline,
            clause = matched.clause,
            sourceTitle = src?.title ?: market.authority,
            sourceUrl = src?.url.orEmpty(),
            rationale = matched.rationale,
            supportingDocuments = matched.supportingDocuments,
        )
    }

    private fun dosageMatches(filter: String, form: CcDosageForm): Boolean = when (filter.uppercase()) {
        "ANY_ORAL_SOLID" -> form == CcDosageForm.IR_ORAL_SOLID || form == CcDosageForm.MR_ORAL_SOLID
        "IR_ORAL_SOLID" -> form == CcDosageForm.IR_ORAL_SOLID
        "MR_ORAL_SOLID" -> form == CcDosageForm.MR_ORAL_SOLID
        else -> false
    }

    fun docChecklistKey(market: CcMarket, docIndex: Int): String = "${market.code}_$docIndex"
}
