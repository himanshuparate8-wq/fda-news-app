package com.fdaranews.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * Strictly local-only persistence for Change Control Assessments.
 * Never synced to Firestore, never sent to Crashlytics, and wiped on sign-out.
 */
object ChangeControlStore {
    private const val FILE_NAME = "change_control_assessments.json"

    private fun file(context: Context): File = File(context.filesDir, FILE_NAME)

    fun loadAll(context: Context): List<CcSavedAssessment> {
        val f = file(context)
        if (!f.exists()) return emptyList()
        return try {
            fromJsonString(f.readText()).sortedByDescending { it.updatedAtMillis }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveAll(context: Context, list: List<CcSavedAssessment>) {
        try {
            val f = file(context)
            val tmp = File(f.path + ".tmp")
            tmp.writeText(toJsonString(list))
            if (!tmp.renameTo(f)) {
                f.writeText(toJsonString(list))
                tmp.delete()
            }
        } catch (_: Exception) {}
    }

    fun upsert(context: Context, item: CcSavedAssessment): List<CcSavedAssessment> {
        val current = loadAll(context).toMutableList()
        val idx = current.indexOfFirst { it.id == item.id }
        val updated = item.copy(updatedAtMillis = System.currentTimeMillis())
        if (idx >= 0) current[idx] = updated else current.add(0, updated)
        val sorted = current.sortedByDescending { it.updatedAtMillis }
        saveAll(context, sorted)
        return sorted
    }

    fun delete(context: Context, id: String): List<CcSavedAssessment> {
        val remaining = loadAll(context).filterNot { it.id == id }
        saveAll(context, remaining)
        return remaining
    }

    fun duplicate(context: Context, source: CcSavedAssessment): CcSavedAssessment {
        val now = System.currentTimeMillis()
        val copy = source.copy(
            id = UUID.randomUUID().toString(),
            createdAtMillis = now,
            updatedAtMillis = now,
            status = CcAssessmentStatus.DRAFT,
            input = source.input.copy(
                productName = (source.input.productName.ifBlank { "Untitled" }) + " (Copy)",
            ),
        )
        upsert(context, copy)
        return copy
    }

    fun clearAll(context: Context) {
        try { file(context).delete() } catch (_: Exception) {}
    }

    fun search(list: List<CcSavedAssessment>, query: String, statusFilter: CcAssessmentStatus?): List<CcSavedAssessment> {
        val q = query.trim().lowercase()
        return list.filter { a ->
            val statusOk = statusFilter == null || a.status == statusFilter
            val queryOk = q.isEmpty() ||
                a.input.productName.lowercase().contains(q) ||
                a.input.trackWiseRef.lowercase().contains(q) ||
                a.input.description.lowercase().contains(q) ||
                a.input.changeTypeId.lowercase().contains(q) ||
                a.outcomes.any { it.filingCategory.lowercase().contains(q) || it.clause.lowercase().contains(q) }
            statusOk && queryOk
        }
    }

    fun toJsonString(list: List<CcSavedAssessment>): String {
        val arr = JSONArray()
        for (a in list) arr.put(assessmentToJson(a))
        return arr.toString()
    }

    fun fromJsonString(text: String): List<CcSavedAssessment> {
        if (text.isBlank()) return emptyList()
        val arr = JSONArray(text)
        return (0 until arr.length()).mapNotNull { i ->
            try { jsonToAssessment(arr.getJSONObject(i)) } catch (_: Exception) { null }
        }
    }

    private fun assessmentToJson(a: CcSavedAssessment): JSONObject = JSONObject().apply {
        put("id", a.id)
        put("createdAtMillis", a.createdAtMillis)
        put("updatedAtMillis", a.updatedAtMillis)
        put("status", a.status.name)
        put("rulePackVersion", a.rulePackVersion)
        put("rulePackVerifiedDate", a.rulePackVerifiedDate)
        put("input", JSONObject().apply {
            put("productName", a.input.productName)
            put("trackWiseRef", a.input.trackWiseRef)
            put("dosageForm", a.input.dosageForm.code)
            put("markets", JSONArray(a.input.markets.map { it.code }))
            put("changeTypeId", a.input.changeTypeId)
            put("presentState", a.input.presentState)
            put("proposedState", a.input.proposedState)
            put("description", a.input.description)
            put("multipleRelatedChanges", a.input.multipleRelatedChanges)
            put("answers", JSONObject().apply {
                for ((k, v) in a.input.answers) put(k, v)
            })
        })
        put("outcomes", JSONArray().apply {
            for (o in a.outcomes) {
                put(JSONObject().apply {
                    put("market", o.market.code)
                    put("matchedRuleId", o.matchedRuleId ?: JSONObject.NULL)
                    put("filingCategory", o.filingCategory)
                    put("severity", o.severity.code)
                    put("basis", o.basis.name)
                    put("requiresJudgement", o.requiresJudgement)
                    put("judgementReasons", JSONArray(o.judgementReasons))
                    put("implementationTiming", o.implementationTiming)
                    put("reviewTimeline", o.reviewTimeline)
                    put("clause", o.clause)
                    put("sourceTitle", o.sourceTitle)
                    put("sourceUrl", o.sourceUrl)
                    put("rationale", o.rationale)
                    put("supportingDocuments", JSONArray().apply {
                        for (d in o.supportingDocuments) {
                            put(JSONObject().apply {
                                put("title", d.title)
                                put("ctdSection", d.ctdSection)
                                put("required", d.required)
                            })
                        }
                    })
                    if (o.overrideNote != null) {
                        put("overrideNote", JSONObject().apply {
                            put("overriddenCategory", o.overrideNote.overriddenCategory)
                            put("reason", o.overrideNote.reason)
                            put("recordedAtMillis", o.overrideNote.recordedAtMillis)
                        })
                    }
                })
            }
        })
        put("checkedDocKeys", JSONArray(a.checkedDocKeys.toList()))
        put("linkedReferences", JSONArray().apply {
            for (r in a.linkedReferences) {
                put(JSONObject().apply {
                    put("itemId", r.itemId)
                    put("title", r.title)
                    put("agency", r.agency)
                    put("url", r.url)
                })
            }
        })
    }

    private fun jsonToAssessment(o: JSONObject): CcSavedAssessment {
        val inp = o.getJSONObject("input")
        val mArr = inp.optJSONArray("markets") ?: JSONArray()
        val markets = (0 until mArr.length()).mapNotNull { CcMarket.fromCode(mArr.getString(it)) }
            .ifEmpty { listOf(CcMarket.US, CcMarket.EU, CcMarket.CA) }
        val ansObj = inp.optJSONObject("answers") ?: JSONObject()
        val answers = linkedMapOf<String, String>()
        val ak = ansObj.keys()
        while (ak.hasNext()) {
            val k = ak.next()
            answers[k] = ansObj.optString(k, "")
        }
        val input = CcIntakeInput(
            productName = inp.optString("productName", ""),
            trackWiseRef = inp.optString("trackWiseRef", ""),
            dosageForm = CcDosageForm.fromCode(inp.optString("dosageForm", "IR_ORAL_SOLID")),
            markets = markets,
            changeTypeId = inp.optString("changeTypeId", "mfg_site"),
            presentState = inp.optString("presentState", ""),
            proposedState = inp.optString("proposedState", ""),
            description = inp.optString("description", ""),
            answers = answers,
            multipleRelatedChanges = inp.optBoolean("multipleRelatedChanges", false),
        )

        val oArr = o.optJSONArray("outcomes") ?: JSONArray()
        val outcomes = (0 until oArr.length()).mapNotNull { i ->
            val oo = oArr.getJSONObject(i)
            val m = CcMarket.fromCode(oo.optString("market", "")) ?: return@mapNotNull null
            val jrArr = oo.optJSONArray("judgementReasons") ?: JSONArray()
            val dArr = oo.optJSONArray("supportingDocuments") ?: JSONArray()
            val ovObj = oo.optJSONObject("overrideNote")
            val override = ovObj?.let {
                CcOverrideNote(
                    overriddenCategory = it.optString("overriddenCategory", ""),
                    reason = it.optString("reason", ""),
                    recordedAtMillis = it.optLong("recordedAtMillis", 0L),
                )
            }
            CcMarketOutcome(
                market = m,
                matchedRuleId = if (oo.isNull("matchedRuleId")) null else oo.optString("matchedRuleId"),
                filingCategory = oo.optString("filingCategory", "Requires RA judgement"),
                severity = CcSeverity.fromCode(oo.optString("severity", "JUDGEMENT")),
                basis = CcBasisLabel.fromName(oo.optString("basis", "JUDGEMENT_REQUIRED")),
                requiresJudgement = oo.optBoolean("requiresJudgement", true),
                judgementReasons = (0 until jrArr.length()).map { jrArr.getString(it) },
                implementationTiming = oo.optString("implementationTiming", ""),
                reviewTimeline = oo.optString("reviewTimeline", ""),
                clause = oo.optString("clause", ""),
                sourceTitle = oo.optString("sourceTitle", ""),
                sourceUrl = oo.optString("sourceUrl", ""),
                rationale = oo.optString("rationale", ""),
                supportingDocuments = (0 until dArr.length()).map { di ->
                    val dObj = dArr.getJSONObject(di)
                    CcSupportingDoc(
                        title = dObj.optString("title", ""),
                        ctdSection = dObj.optString("ctdSection", ""),
                        required = dObj.optString("required", "Submit"),
                    )
                },
                overrideNote = override,
            )
        }

        val cArr = o.optJSONArray("checkedDocKeys") ?: JSONArray()
        val checked = (0 until cArr.length()).map { cArr.getString(it) }.toSet()

        val lArr = o.optJSONArray("linkedReferences") ?: JSONArray()
        val refs = (0 until lArr.length()).map { li ->
            val lo = lArr.getJSONObject(li)
            CcLinkedReference(
                itemId = lo.optString("itemId", ""),
                title = lo.optString("title", ""),
                agency = lo.optString("agency", ""),
                url = lo.optString("url", ""),
            )
        }

        return CcSavedAssessment(
            id = o.optString("id", UUID.randomUUID().toString()),
            createdAtMillis = o.optLong("createdAtMillis", 0L),
            updatedAtMillis = o.optLong("updatedAtMillis", 0L),
            status = CcAssessmentStatus.fromName(o.optString("status", "DRAFT")),
            rulePackVersion = o.optString("rulePackVersion", ""),
            rulePackVerifiedDate = o.optString("rulePackVerifiedDate", ""),
            input = input,
            outcomes = outcomes,
            checkedDocKeys = checked,
            linkedReferences = refs,
        )
    }
}
