package com.fdaranews.app

/**
 * Concise, conservative Regulatory Affairs glossary (45 terms).
 */
object Glossary {
    val TERMS: List<GlossaryTerm> = listOf(
        GlossaryTerm("PAS", "Prior Approval Supplement", "A US FDA post-approval CMC supplement for major changes (21 CFR 314.70(b)) that requires FDA approval before the product made with the change is distributed.", "Post-Approval"),
        GlossaryTerm("CBE-30", "Changes Being Effected in 30 Days", "A US FDA supplement for moderate post-approval changes (21 CFR 314.70(c)) where distribution may begin 30 days after FDA receives the supplement unless FDA notifies otherwise.", "Post-Approval"),
        GlossaryTerm("CBE-0", "Changes Being Effected Immediately", "A US FDA supplement for specific moderate post-approval changes (such as certain safety labeling updates or tighter controls) that may be implemented upon FDA receipt.", "Post-Approval"),
        GlossaryTerm("Annual Report", "FDA Annual Report", "A yearly report submitted to FDA (21 CFR 314.81(b)(2)) documenting minor CMC changes that have minimal potential to adversely affect product quality, plus distribution and status summaries.", "Post-Approval"),
        GlossaryTerm("Type IA Variation", "EU Minor Variation (Do and Tell)", "An EU post-authorisation change with minimal or no impact on quality, safety, or efficacy; implemented by the holder and notified to the authority within specified timelines.", "EU / EMA"),
        GlossaryTerm("Type IB Variation", "EU Minor Variation (Tell, Wait, and Do)", "An EU minor post-authorisation change that is neither Type IA nor Type II; notified to the authority before implementation with a review period.", "EU / EMA"),
        GlossaryTerm("Type II Variation", "EU Major Variation", "An EU post-authorisation change that may have a significant impact on quality, safety, or efficacy and requires formal scientific assessment and approval before implementation.", "EU / EMA"),
        GlossaryTerm("NOC", "Notice of Compliance", "The official authorization issued by Health Canada indicating that a drug submission meets Food and Drug Regulations requirements for marketing in Canada.", "Health Canada"),
        GlossaryTerm("DIN", "Drug Identification Number", "A unique 8-digit number assigned by Health Canada to each authorized drug product, identifying its manufacturer, product name, active ingredients, strength, and dosage form.", "Health Canada"),
        GlossaryTerm("NDS", "New Drug Submission", "A Health Canada submission filed to obtain market authorization (NOC) for a new drug, containing quality, nonclinical, and clinical safety and efficacy data.", "Health Canada"),
        GlossaryTerm("ANDS", "Abbreviated New Drug Submission", "A Health Canada submission for a generic drug demonstrating pharmaceutical equivalence and bioequivalence to a Canadian Reference Product.", "Health Canada"),
        GlossaryTerm("SNDS", "Supplement to a New Drug Submission", "A Health Canada filing for significant post-authorization changes to an approved drug (such as new indications, labeling, or major CMC changes).", "Health Canada"),
        GlossaryTerm("ARTG", "Australian Register of Therapeutic Goods", "The official public register maintained by Australia's TGA listing therapeutic goods (medicines, biologicals, medical devices) approved for supply in Australia.", "TGA / Australia"),
        GlossaryTerm("CHMP", "Committee for Medicinal Products for Human Use", "EMA's main scientific committee responsible for preparing opinions on all questions concerning human medicines in the EU centralised procedure.", "EU / EMA"),
        GlossaryTerm("PRAC", "Pharmacovigilance Risk Assessment Committee", "EMA's committee responsible for assessing and monitoring safety issues for human medicines across the EU, including signals, PSURs, and risk management plans.", "EU / EMA"),
        GlossaryTerm("PSUR", "Periodic Safety Update Report", "A pharmacovigilance report providing an evaluation of the benefit-risk balance of a medicine at defined post-authorization intervals; harmonized with ICH E2C(R2) PBRER.", "Safety"),
        GlossaryTerm("PBRER", "Periodic Benefit-Risk Evaluation Report", "The ICH E2C(R2) harmonized format for periodic post-marketing safety and benefit-risk evaluation of an approved medicinal product.", "Safety"),
        GlossaryTerm("REMS", "Risk Evaluation and Mitigation Strategy", "A US FDA drug safety program required for certain medications with serious safety concerns to ensure the benefits of the drug outweigh its risks.", "Safety"),
        GlossaryTerm("DMF", "Drug Master File", "A confidential submission to FDA providing detailed information about facilities, processes, or articles used in manufacturing, processing, packaging, and storing human drugs (Type II covers drug substances).", "CMC"),
        GlossaryTerm("CEP", "Certificate of Suitability", "A certificate issued by the EDQM confirming that a pharmaceutical substance's quality is suitably controlled by the relevant European Pharmacopoeia monograph.", "CMC"),
        GlossaryTerm("ANDA", "Abbreviated New Drug Application", "A US FDA application (505(j)) for approval of a generic drug product demonstrating bioequivalence and pharmaceutical equivalence to a Reference Listed Drug.", "Submissions"),
        GlossaryTerm("NDA", "New Drug Application", "A US FDA application (505(b)(1) or 505(b)(2)) requesting approval to market a new pharmaceutical drug in the United States.", "Submissions"),
        GlossaryTerm("BLA", "Biologics License Application", "A US FDA application (under Section 351 of the Public Health Service Act) requesting permission to introduce a biologic or biosimilar product into interstate commerce.", "Submissions"),
        GlossaryTerm("eCTD", "Electronic Common Technical Document", "The standard electronic format and XML backbone specified by ICH for submitting regulatory dossiers (Modules 1 to 5) to health authorities.", "Submissions"),
        GlossaryTerm("Module 1", "CTD Module 1 (Regional Administrative)", "Region-specific administrative information, application forms, and prescribing/labeling documents; not part of the harmonized ICH CTD core.", "Submissions"),
        GlossaryTerm("Module 2", "CTD Module 2 (Summaries)", "High-level summaries and overviews: Quality Overall Summary (2.3), Nonclinical Overview/Summaries (2.4/2.6), and Clinical Overview/Summaries (2.5/2.7).", "Submissions"),
        GlossaryTerm("Module 3", "CTD Module 3 (Quality / CMC)", "Detailed Chemistry, Manufacturing, and Controls documentation for the Drug Substance (3.2.S) and Drug Product (3.2.P).", "CMC"),
        GlossaryTerm("Module 4", "CTD Module 4 (Nonclinical Study Reports)", "Pharmacology, pharmacokinetics, and toxicology study reports supporting the safety profile of the product.", "Submissions"),
        GlossaryTerm("Module 5", "CTD Module 5 (Clinical Study Reports)", "Clinical trial study reports, biopharmaceutics/bioequivalence studies, and integrated summaries of efficacy and safety.", "Submissions"),
        GlossaryTerm("CMC", "Chemistry, Manufacturing, and Controls", "The technical discipline covering drug substance and drug product composition, manufacturing process, analytical testing, specifications, and stability.", "CMC"),
        GlossaryTerm("cGMP", "Current Good Manufacturing Practice", "Enforceable quality system regulations (e.g., 21 CFR Parts 210/211 in the US) ensuring proper design, monitoring, and control of manufacturing processes and facilities.", "Compliance"),
        GlossaryTerm("Form 483", "FDA Form 483 (Inspectional Observations)", "A written notice issued at the conclusion of an FDA inspection listing conditions or practices observed by investigators that may indicate violations of the FD&C Act or cGMP.", "Compliance"),
        GlossaryTerm("Warning Letter", "FDA Warning Letter", "A formal public advisory from FDA to a firm identifying significant regulatory violations and requesting prompt corrective action, typically with a 15-working-day response window.", "Compliance"),
        GlossaryTerm("PDUFA", "Prescription Drug User Fee Act", "US legislation authorizing FDA to collect user fees from sponsors of NDAs and BLAs to support timely review performance goals.", "Policy"),
        GlossaryTerm("GDUFA", "Generic Drug User Fee Amendments", "US legislation authorizing FDA to collect user fees from generic drug sponsors and facilities to fund ANDA review and inspection programs.", "Policy"),
        GlossaryTerm("OAI", "Official Action Indicated", "An FDA inspection classification indicating significant objectionable conditions were found and regulatory or administrative action is recommended.", "Compliance"),
        GlossaryTerm("VAI", "Voluntary Action Indicated", "An FDA inspection classification indicating objectionable conditions were found, but the agency is not prepared to take or recommend regulatory action.", "Compliance"),
        GlossaryTerm("NAI", "No Action Indicated", "An FDA inspection classification indicating no objectionable conditions or practices were found during the inspection.", "Compliance"),
        GlossaryTerm("ICH Q1", "Stability Testing (Q1A–Q1F)", "ICH quality guidelines covering stability testing of new drug substances and products, photostability, bracketing/matrixing, and evaluation of stability data.", "ICH Quality"),
        GlossaryTerm("ICH Q2", "Validation of Analytical Procedures", "ICH guideline (Q2(R2)) describing validation characteristics and methodology for analytical procedures used in registration applications.", "ICH Quality"),
        GlossaryTerm("ICH Q3", "Impurities (Q3A–Q3E)", "ICH guidelines covering reporting, identification, and qualification thresholds for organic impurities, residual solvents (Q3C), and elemental impurities (Q3D).", "ICH Quality"),
        GlossaryTerm("ICH Q6", "Specifications (Q6A / Q6B)", "ICH guidelines establishing test procedures and acceptance criteria for chemical drug substances/products (Q6A) and biotechnological/biological products (Q6B).", "ICH Quality"),
        GlossaryTerm("ICH Q7", "Good Manufacturing Practice for APIs", "ICH guideline providing harmonized GMP guidance for the manufacture of Active Pharmaceutical Ingredients.", "ICH Quality"),
        GlossaryTerm("ICH Q8/Q9/Q10", "Pharmaceutical Development, QRM & PQS", "Core ICH quality triad: Q8 (Pharmaceutical Development / QbD), Q9 (Quality Risk Management), and Q10 (Pharmaceutical Quality System).", "ICH Quality"),
        GlossaryTerm("ICH Q11/Q12", "API Development & Lifecycle Management", "ICH Q11 covers development and manufacture of drug substances; ICH Q12 provides a framework for technical and regulatory post-approval CMC lifecycle management.", "ICH Quality"),
    )

    fun search(query: String): List<GlossaryTerm> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return TERMS
        return TERMS.filter {
            it.term.lowercase().contains(q) ||
                it.fullName.lowercase().contains(q) ||
                it.definition.lowercase().contains(q) ||
                it.category.lowercase().contains(q)
        }
    }

    fun findExact(term: String): GlossaryTerm? =
        TERMS.firstOrNull { it.term.equals(term.trim(), ignoreCase = true) }

    /** Find glossary terms present in a block of text (word-boundary matched) for Reader Mode chips/highlights. */
    fun findInText(text: String): List<GlossaryTerm> {
        val low = text.lowercase()
        return TERMS.filter { t ->
            val key = t.term.lowercase()
            if (key.contains("/")) {
                key.split("/").any { part -> part.length >= 3 && Categories.matches(part.trim(), low) }
            } else {
                Categories.matches(key, low)
            }
        }
    }
}
