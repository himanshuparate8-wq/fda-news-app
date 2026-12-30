package com.fdaranews.app

import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.File

class ChangeControlEngineTest {

    private lateinit var pack: CcRulePack

    @Before
    fun setUp() {
        val assetFile = listOf(
            File("src/main/assets/${ChangeControlEngine.ASSET_FILE}"),
            File("app/src/main/assets/${ChangeControlEngine.ASSET_FILE}")
        ).firstOrNull { it.exists() }
        assertNotNull("Rule pack asset file must exist", assetFile)
        pack = ChangeControlEngine.parseRulePack(assetFile!!.readText())
    }

    @Test
    fun everyRuleHasVerifiedSourceLinkAndClause() {
        assertTrue("Pack version must be non-empty", pack.packVersion.isNotBlank())
        assertTrue("Last verified date must be non-empty", pack.lastVerifiedDate.isNotBlank())
        assertEquals("All 10 CMC change types must be present", 10, pack.changeTypes.size)
        assertTrue("Rule pack must contain >= 90 rules", pack.rules.size >= 90)

        val seenIds = mutableSetOf<String>()
        for (rule in pack.rules) {
            assertTrue("Duplicate rule id: ${rule.id}", seenIds.add(rule.id))
            assertTrue("Rule ${rule.id} missing clause", rule.clause.isNotBlank())
            assertTrue("Rule ${rule.id} missing implementationTiming", rule.implementationTiming.isNotBlank())
            assertTrue("Rule ${rule.id} missing rationale", rule.rationale.isNotBlank())
            assertNotNull("Rule ${rule.id} unknown changeTypeId ${rule.changeTypeId}", pack.changeTypeById(rule.changeTypeId))
            val src = pack.sourceById(rule.sourceId)
            assertNotNull("Rule ${rule.id} missing sourceId ${rule.sourceId}", src)
            assertTrue(
                "Rule ${rule.id} source URL must be https: ${src!!.url}",
                src.url.startsWith("https://")
            )
            assertTrue("Rule ${rule.id} must list at least one supporting document", rule.supportingDocuments.isNotEmpty())
        }
    }

    @Test
    fun usSiteChangeWithoutCgmpInspectionIsPas() {
        val input = CcIntakeInput(
            productName = "Metformin HCl 500 mg IR Tablets",
            dosageForm = CcDosageForm.IR_ORAL_SOLID,
            markets = listOf(CcMarket.US),
            changeTypeId = "mfg_site",
            answers = mapOf(
                "site_scope" to "dp_manufacture",
                "satisfactory_cgmp" to "no",
                "same_process_specs" to "yes",
                "api_has_cep" to "no",
            )
        )
        val out = ChangeControlEngine.evaluate(pack, input).single()
        assertEquals("Prior Approval Supplement (PAS)", out.filingCategory)
        assertEquals(CcSeverity.MAJOR, out.severity)
        assertEquals(CcBasisLabel.RULE_MATCH, out.basis)
        assertFalse(out.requiresJudgement)
        assertTrue(out.clause.contains("VI.B.1"))
        assertTrue(out.sourceUrl.startsWith("https://"))
    }

    @Test
    fun usIrSiteChangeWithCgmpIsCbe30AndMrSiteChangeIsPas() {
        val irInput = CcIntakeInput(
            productName = "Atorvastatin 20 mg Tablets",
            dosageForm = CcDosageForm.IR_ORAL_SOLID,
            markets = listOf(CcMarket.US),
            changeTypeId = "mfg_site",
            answers = mapOf(
                "site_scope" to "dp_manufacture",
                "satisfactory_cgmp" to "yes",
                "same_process_specs" to "yes",
                "api_has_cep" to "no",
            )
        )
        val irOut = ChangeControlEngine.evaluate(pack, irInput).single()
        assertEquals("CBE-30 Supplement", irOut.filingCategory)
        assertEquals(CcBasisLabel.RULE_MATCH, irOut.basis)

        val mrOut = ChangeControlEngine.evaluate(pack, irInput.copy(dosageForm = CcDosageForm.MR_ORAL_SOLID)).single()
        assertEquals("Prior Approval Supplement (PAS)", mrOut.filingCategory)
        assertTrue(mrOut.clause.contains("VI.B.3"))
    }

    @Test
    fun euTypeIaExamplesMatchCurrent2026Codes() {
        // 1. EU Specification tightening -> Type IA under Q.II.d.1(a)
        val specOut = ChangeControlEngine.evaluate(
            pack,
            CcIntakeInput(
                productName = "Amlodipine 5 mg Tablets",
                dosageForm = CcDosageForm.IR_ORAL_SOLID,
                markets = listOf(CcMarket.EU),
                changeTypeId = "specification",
                answers = mapOf("spec_action" to "tighten", "compendial_update" to "no", "non_significant_obsolete" to "no")
            )
        ).single()
        assertEquals("Type IA", specOut.filingCategory)
        assertTrue(specOut.clause.contains("Q.II.d.1(a)"))
        assertEquals(CcBasisLabel.RULE_MATCH, specOut.basis)

        // 2. EU 2026 Shelf-life extension real-time for IR film-coated tablet -> Type IA under Q.II.f.1(b)(1)
        val stabIrFct = ChangeControlEngine.evaluate(
            pack,
            CcIntakeInput(
                productName = "Losartan 50 mg Film-Coated Tablets",
                dosageForm = CcDosageForm.IR_ORAL_SOLID,
                markets = listOf(CcMarket.EU),
                changeTypeId = "shelf_life_storage",
                answers = mapOf(
                    "stability_action" to "extend_realtime_approved",
                    "is_ir_film_coated" to "yes",
                    "more_restrictive_storage" to "no"
                )
            )
        ).single()
        assertEquals("Type IA", stabIrFct.filingCategory)
        assertTrue(stabIrFct.clause.contains("Q.II.f.1(b)(1)"))

        // Other oral solid (not IR film-coated) -> Type IB
        val stabOther = ChangeControlEngine.evaluate(
            pack,
            CcIntakeInput(
                productName = "Metoprolol ER Tablets",
                dosageForm = CcDosageForm.MR_ORAL_SOLID,
                markets = listOf(CcMarket.EU),
                changeTypeId = "shelf_life_storage",
                answers = mapOf(
                    "stability_action" to "extend_realtime_approved",
                    "is_ir_film_coated" to "no",
                    "more_restrictive_storage" to "no"
                )
            )
        ).single()
        assertEquals("Type IB", stabOther.filingCategory)
    }

    @Test
    fun healthCanadaLevelIiiAndLevelIExamples() {
        // HC Batch size <=10x IR -> Level III Annual Notification
        val batchL3 = ChangeControlEngine.evaluate(
            pack,
            CcIntakeInput(
                productName = "Ramipril 10 mg Capsules",
                dosageForm = CcDosageForm.IR_ORAL_SOLID,
                markets = listOf(CcMarket.CA),
                changeTypeId = "batch_size",
                answers = mapOf(
                    "scale_direction" to "up_to_10x",
                    "same_equipment_process" to "yes",
                    "specs_unchanged" to "yes"
                )
            )
        ).single()
        assertEquals("Level III – Annual Notification", batchL3.filingCategory)
        assertTrue(batchL3.clause.contains("Change #24"))

        // HC MR batch size >10x -> Level I Supplement
        val mrOver10 = ChangeControlEngine.evaluate(
            pack,
            CcIntakeInput(
                productName = "Metformin ER 500 mg",
                dosageForm = CcDosageForm.MR_ORAL_SOLID,
                markets = listOf(CcMarket.CA),
                changeTypeId = "batch_size",
                answers = mapOf(
                    "scale_direction" to "over_10x",
                    "same_equipment_process" to "yes",
                    "specs_unchanged" to "yes"
                )
            )
        ).single()
        assertEquals("Level I – Supplement", mrOver10.filingCategory)
    }

    @Test
    fun outOfScopeDosageFormFlagsRequiresJudgement() {
        val out = ChangeControlEngine.evaluate(
            pack,
            CcIntakeInput(
                productName = "Sterile Injection 10 mg/mL",
                dosageForm = CcDosageForm.STERILE_INJECTABLE,
                markets = listOf(CcMarket.US, CcMarket.EU, CcMarket.CA),
                changeTypeId = "mfg_site",
                answers = mapOf("site_scope" to "dp_manufacture", "satisfactory_cgmp" to "yes", "same_process_specs" to "yes")
            )
        )
        assertEquals(3, out.size)
        for (m in out) {
            assertEquals("Requires RA judgement", m.filingCategory)
            assertTrue(m.requiresJudgement)
            assertEquals(CcBasisLabel.JUDGEMENT_REQUIRED, m.basis)
            assertTrue(m.judgementReasons.any { it.contains("outside validated", ignoreCase = true) })
        }
    }

    @Test
    fun unknownAnswersAndMultipleRelatedChangesFlagJudgement() {
        // Unknown answer on required condition -> Requires RA judgement
        val unk = ChangeControlEngine.evaluate(
            pack,
            CcIntakeInput(
                productName = "Generic Tablet",
                dosageForm = CcDosageForm.IR_ORAL_SOLID,
                markets = listOf(CcMarket.US),
                changeTypeId = "batch_size",
                answers = mapOf("scale_direction" to "up_to_10x", "same_equipment_process" to "unknown", "specs_unchanged" to "yes")
            )
        ).single()
        assertEquals("Requires RA judgement", unk.filingCategory)
        assertTrue(unk.requiresJudgement)

        // Multiple related changes -> Partial; judgement needed
        val multi = ChangeControlEngine.evaluate(
            pack,
            CcIntakeInput(
                productName = "Generic Tablet",
                dosageForm = CcDosageForm.IR_ORAL_SOLID,
                markets = listOf(CcMarket.US),
                changeTypeId = "specification",
                answers = mapOf("spec_action" to "tighten", "compendial_update" to "no", "non_significant_obsolete" to "no"),
                multipleRelatedChanges = true
            )
        ).single()
        assertTrue(multi.requiresJudgement)
        assertEquals(CcBasisLabel.PARTIAL_JUDGEMENT, multi.basis)
    }

    @Test
    fun storeJsonRoundTripAndCsvExportWork() {
        val input = CcIntakeInput(
            productName = "Rosuvastatin 10 mg Tablets",
            trackWiseRef = "CC-2026-0412",
            dosageForm = CcDosageForm.IR_ORAL_SOLID,
            markets = listOf(CcMarket.US, CcMarket.EU, CcMarket.CA),
            changeTypeId = "packaging",
            presentState = "HDPE 30-count bottle",
            proposedState = "PVC/Alu blister pack",
            description = "Add blister presentation",
            answers = mapOf(
                "pkg_change_scope" to "new_container_type",
                "equal_or_better_protection" to "yes",
                "controls_dose" to "no"
            )
        )
        val outcomes = ChangeControlEngine.evaluate(pack, input)
        val saved = CcSavedAssessment(
            rulePackVersion = pack.packVersion,
            rulePackVerifiedDate = pack.lastVerifiedDate,
            input = input,
            outcomes = outcomes,
            checkedDocKeys = setOf("US_0"),
            linkedReferences = listOf(CcLinkedReference("id1", "FDA Packaging Guidance", "FDA", "https://www.fda.gov/"))
        )
        val roundTripped = ChangeControlStore.fromJsonString(ChangeControlStore.toJsonString(listOf(saved)))
        assertEquals(1, roundTripped.size)
        assertEquals("CC-2026-0412", roundTripped.first().input.trackWiseRef)
        assertEquals(3, roundTripped.first().outcomes.size)
        assertTrue("US_0" in roundTripped.first().checkedDocKeys)

        val csv = ChangeControlExport.buildCsv(saved, "Container Closure / Packaging")
        val lines = csv.lines()
        assertEquals("Header + 3 market rows", 4, lines.size)
        assertTrue(lines[0].contains("TrackWiseRef"))
        assertTrue(csv.contains("CC-2026-0412"))
        assertTrue(csv.contains("CBE-30 Supplement"))
        assertTrue(csv.contains("Type IB"))
        assertTrue(csv.contains("Level I – Supplement"))
    }
}
