package com.fdaranews.app

import android.content.Context
import android.content.Intent
import android.graphics.Color as AColor
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream

object ChangeControlExport {

    fun buildCsv(assessment: CcSavedAssessment, changeTypeTitle: String): String {
        val header = listOf(
            "AssessmentID",
            "DateIST",
            "Status",
            "TrackWiseRef",
            "Product",
            "DosageForm",
            "ChangeType",
            "Market",
            "FilingCategory",
            "Basis",
            "RequiresJudgement",
            "JudgementReasons",
            "ImplementationTiming",
            "ReviewTimeline",
            "Clause",
            "OfficialSourceURL",
            "SupportingDocsCTD",
            "ChecklistCompleted",
            "OverrideCategory",
            "OverrideReason",
            "RulePackVersion",
            "RulePackVerifiedDate",
            "LinkedRegPulseRefs"
        ).joinToString(",")

        val dateStr = Feeds.formatIst(assessment.updatedAtMillis)
        val refsStr = assessment.linkedReferences.joinToString("; ") { "${it.agency}: ${it.title} (${it.url})" }

        val rows = assessment.outcomes.map { o ->
            val docsStr = o.supportingDocuments.joinToString("; ") {
                "[${it.required}] ${it.title} (${it.ctdSection})"
            }
            val doneCount = o.supportingDocuments.indices.count { idx ->
                ChangeControlEngine.docChecklistKey(o.market, idx) in assessment.checkedDocKeys
            }
            val checklistStr = "$doneCount/${o.supportingDocuments.size}"
            listOf(
                assessment.id,
                dateStr,
                assessment.status.label,
                assessment.input.trackWiseRef,
                assessment.input.productName,
                assessment.input.dosageForm.label,
                changeTypeTitle,
                o.market.code,
                o.filingCategory,
                o.basis.label,
                if (o.requiresJudgement) "Yes" else "No",
                o.judgementReasons.joinToString("; "),
                o.implementationTiming,
                o.reviewTimeline,
                o.clause,
                o.sourceUrl,
                docsStr,
                checklistStr,
                o.overrideNote?.overriddenCategory.orEmpty(),
                o.overrideNote?.reason.orEmpty(),
                assessment.rulePackVersion,
                assessment.rulePackVerifiedDate,
                refsStr
            ).joinToString(",") { csvCell(it) }
        }
        return (listOf(header) + rows).joinToString("\n")
    }

    fun buildPlainTextSummary(assessment: CcSavedAssessment, changeTypeTitle: String): String = buildString {
        appendLine("RegPulse — Regulatory Change Control Assessment")
        appendLine(ChangeControlEngine.DECISION_SUPPORT_BANNER)
        appendLine()
        appendLine("Product: ${assessment.input.productName.ifBlank { "Unspecified" }}")
        if (assessment.input.trackWiseRef.isNotBlank()) appendLine("TrackWise Ref: ${assessment.input.trackWiseRef}")
        appendLine("Dosage Form: ${assessment.input.dosageForm.label}")
        appendLine("Change Type: $changeTypeTitle")
        appendLine("Status: ${assessment.status.label} | Date: ${Feeds.formatIst(assessment.updatedAtMillis)}")
        appendLine("Rule Pack: v${assessment.rulePackVersion} (verified ${assessment.rulePackVerifiedDate})")
        if (assessment.input.description.isNotBlank()) {
            appendLine("Summary: ${assessment.input.description}")
        }
        appendLine()
        appendLine("Cross-Market Summary:")
        for (o in assessment.outcomes) {
            appendLine("- ${o.market.code}: ${o.filingCategory} [${o.basis.label}]")
            appendLine("  Clause: ${o.clause}")
            appendLine("  Timing: ${o.implementationTiming}")
            if (o.overrideNote != null) {
                appendLine("  RA Override: ${o.overrideNote.overriddenCategory} — ${o.overrideNote.reason}")
            }
        }
    }

    fun exportCsvAndShare(context: Context, assessment: CcSavedAssessment, changeTypeTitle: String) {
        try {
            val dir = File(context.cacheDir, "exports").apply { mkdirs() }
            val safeRef = (assessment.input.trackWiseRef.ifBlank { assessment.input.productName }.ifBlank { "assessment" })
                .replace(Regex("[^A-Za-z0-9_-]"), "_").take(32)
            val outFile = File(dir, "RegPulse_CC_${safeRef}.csv")
            outFile.writeText(buildCsv(assessment, changeTypeTitle))
            shareFile(context, outFile, "text/csv", "Share Change Control CSV (TrackWise)")
        } catch (e: Exception) {
            Toast.makeText(context, "CSV export failed: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    fun exportPdfAndShare(context: Context, assessment: CcSavedAssessment, changeTypeTitle: String) {
        try {
            val doc = PdfDocument()
            val pageW = 595
            val pageH = 842
            val margin = 38f
            val usableW = pageW - margin * 2
            var pageNum = 1
            var page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
            var canvas = page.canvas
            var y = 46f

            val titlePaint = Paint().apply { color = AColor.rgb(20, 36, 58); textSize = 16f; typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD); isAntiAlias = true }
            val h2Paint = Paint().apply { color = AColor.rgb(13, 118, 128); textSize = 12f; typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD); isAntiAlias = true }
            val boldPaint = Paint().apply { color = AColor.rgb(23, 32, 51); textSize = 10f; typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD); isAntiAlias = true }
            val bodyPaint = Paint().apply { color = AColor.rgb(30, 41, 59); textSize = 9.5f; isAntiAlias = true }
            val subPaint = Paint().apply { color = AColor.rgb(92, 107, 127); textSize = 8.5f; isAntiAlias = true }
            val warnBgPaint = Paint().apply { color = AColor.rgb(254, 243, 199); style = Paint.Style.FILL }
            val warnTextPaint = Paint().apply { color = AColor.rgb(146, 64, 14); textSize = 9f; typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD); isAntiAlias = true }
            val linePaint = Paint().apply { color = AColor.rgb(218, 224, 232); strokeWidth = 1f }

            fun newPageIfNeeded(needed: Float) {
                if (y + needed > pageH - 42f) {
                    doc.finishPage(page)
                    pageNum++
                    page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
                    canvas = page.canvas
                    y = 44f
                }
            }

            fun drawWrapped(text: String, paint: Paint, x: Float = margin, maxW: Float = usableW, lineH: Float = 13f) {
                val words = text.split(Regex("\\s+"))
                var line = StringBuilder()
                for (w in words) {
                    val cand = if (line.isEmpty()) w else "$line $w"
                    if (paint.measureText(cand) > maxW && line.isNotEmpty()) {
                        newPageIfNeeded(lineH)
                        canvas.drawText(line.toString(), x, y, paint)
                        y += lineH
                        line = StringBuilder(w)
                    } else {
                        line = StringBuilder(cand)
                    }
                }
                if (line.isNotEmpty()) {
                    newPageIfNeeded(lineH)
                    canvas.drawText(line.toString(), x, y, paint)
                    y += lineH
                }
            }

            // Header
            canvas.drawText("RegPulse — Regulatory Change Control Assessment", margin, y, titlePaint)
            y += 16f
            canvas.drawText(
                "Status: ${assessment.status.label}  |  Updated: ${Feeds.formatIst(assessment.updatedAtMillis)}  |  Rules v${assessment.rulePackVersion} (verified ${assessment.rulePackVerifiedDate})",
                margin, y, subPaint
            )
            y += 14f

            // Decision support banner
            canvas.drawRect(margin, y, pageW - margin, y + 22f, warnBgPaint)
            canvas.drawText(ChangeControlEngine.DECISION_SUPPORT_BANNER, margin + 8f, y + 14f, warnTextPaint)
            y += 34f

            // Metadata
            drawWrapped("Product: ${assessment.input.productName.ifBlank { "Unspecified" }}" +
                if (assessment.input.trackWiseRef.isNotBlank()) "   |   TrackWise Ref: ${assessment.input.trackWiseRef}" else "", boldPaint)
            drawWrapped("Dosage Form: ${assessment.input.dosageForm.label}   |   Change Type: $changeTypeTitle", bodyPaint)
            if (assessment.input.presentState.isNotBlank() || assessment.input.proposedState.isNotBlank()) {
                drawWrapped("Present: ${assessment.input.presentState.ifBlank { "—" }}   ->   Proposed: ${assessment.input.proposedState.ifBlank { "—" }}", bodyPaint)
            }
            if (assessment.input.description.isNotBlank()) {
                drawWrapped("Description: ${assessment.input.description}", bodyPaint)
            }
            y += 8f
            canvas.drawLine(margin, y, pageW - margin, y, linePaint)
            y += 16f

            // Cross-market summary table
            canvas.drawText("Cross-Market Summary", margin, y, h2Paint)
            y += 15f
            for (o in assessment.outcomes) {
                newPageIfNeeded(26f)
                drawWrapped("${o.market.code}: ${o.filingCategory}  [${o.basis.label}]", boldPaint)
                drawWrapped("Clause: ${o.clause}", subPaint, margin + 10f, usableW - 10f, 11f)
                y += 3f
            }
            y += 8f

            // Detailed market sections
            for (o in assessment.outcomes) {
                newPageIfNeeded(90f)
                canvas.drawLine(margin, y, pageW - margin, y, linePaint)
                y += 16f
                canvas.drawText("${o.market.label} — ${o.filingCategory}", margin, y, h2Paint)
                y += 14f
                drawWrapped("Basis: ${o.basis.label}", boldPaint)
                drawWrapped("Implementation timing: ${o.implementationTiming}", bodyPaint)
                drawWrapped("Agency review timeline: ${o.reviewTimeline}", bodyPaint)
                drawWrapped("Citation: ${o.clause}", bodyPaint)
                if (o.sourceUrl.isNotBlank()) drawWrapped("Official source: ${o.sourceUrl}", subPaint)
                drawWrapped("Rationale: ${o.rationale}", bodyPaint)
                if (o.judgementReasons.isNotEmpty()) {
                    drawWrapped("RA Judgement Notes: ${o.judgementReasons.joinToString(" | ")}", warnTextPaint)
                }
                if (o.overrideNote != null) {
                    drawWrapped(
                        "Local RA Override (not a Part 11 e-signature): ${o.overrideNote.overriddenCategory} — ${o.overrideNote.reason}",
                        boldPaint
                    )
                }
                if (o.supportingDocuments.isNotEmpty()) {
                    y += 4f
                    drawWrapped("Supporting Documents / CTD Checklist:", boldPaint)
                    o.supportingDocuments.forEachIndexed { idx, d ->
                        val checked = ChangeControlEngine.docChecklistKey(o.market, idx) in assessment.checkedDocKeys
                        val mark = if (checked) "[x]" else "[ ]"
                        drawWrapped("$mark [${d.required}] ${d.title} (${d.ctdSection})", bodyPaint, margin + 10f, usableW - 10f, 12f)
                    }
                }
                y += 6f
            }

            if (assessment.linkedReferences.isNotEmpty()) {
                newPageIfNeeded(40f)
                canvas.drawLine(margin, y, pageW - margin, y, linePaint)
                y += 16f
                canvas.drawText("Linked RegPulse References", margin, y, h2Paint)
                y += 14f
                for (r in assessment.linkedReferences) {
                    drawWrapped("• [${r.agency}] ${r.title} — ${r.url}", bodyPaint)
                }
            }

            doc.finishPage(page)
            val dir = File(context.cacheDir, "exports").apply { mkdirs() }
            val safeRef = (assessment.input.trackWiseRef.ifBlank { assessment.input.productName }.ifBlank { "assessment" })
                .replace(Regex("[^A-Za-z0-9_-]"), "_").take(32)
            val outFile = File(dir, "RegPulse_CC_${safeRef}.pdf")
            FileOutputStream(outFile).use { doc.writeTo(it) }
            doc.close()
            shareFile(context, outFile, "application/pdf", "Share Change Control PDF Report")
        } catch (e: Exception) {
            Toast.makeText(context, "PDF export failed: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    fun shareText(context: Context, assessment: CcSavedAssessment, changeTypeTitle: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "RegPulse Change Control: ${assessment.input.productName.ifBlank { changeTypeTitle }}")
            putExtra(Intent.EXTRA_TEXT, buildPlainTextSummary(assessment, changeTypeTitle))
        }
        context.startActivity(Intent.createChooser(intent, "Share Assessment Summary"))
    }

    private fun shareFile(context: Context, file: File, mimeType: String, chooserTitle: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, chooserTitle))
    }

    private fun csvCell(v: String): String {
        val clean = v.replace("\r", " ").replace("\n", " ")
        return if (clean.contains(",") || clean.contains("\"") || clean.contains(" ")) {
            "\"${clean.replace("\"", "\"\"")}\""
        } else clean
    }
}
