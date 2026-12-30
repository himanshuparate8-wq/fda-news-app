package com.fdaranews.app

import java.util.Locale

enum class DiffKind { UNCHANGED, ADDED, DELETED, MODIFIED }

data class DiffBlock(
    val kind: DiffKind,
    val oldText: String = "",
    val newText: String = "",
    val oldIndex: Int? = null, // 1-based paragraph number
    val newIndex: Int? = null, // 1-based paragraph number
    val isImportant: Boolean = false,
    val matchedKeywords: List<String> = emptyList(),
)

data class DiffSummary(
    val blocks: List<DiffBlock>,
    val addedCount: Int,
    val deletedCount: Int,
    val modifiedCount: Int,
    val unchangedCount: Int,
    val importantCount: Int,
    val impactHints: List<String>,
)

object ChangeIntelligence {
    val IMPORTANT_KEYWORDS = listOf(
        "shall", "must", "required", "require", "mandatory", "prohibited",
        "deadline", "effective", "within", "days", "limit", "threshold",
        "specification", "validation", "stability", "impurity", "nitrosamine",
        "recall", "warning", "labeling", "labelling", "variation", "supplement",
        "pas", "cbe-30", "submission", "inspection", "cgmp", "gmp",
    )

    fun detectImportantKeywords(text: String): List<String> {
        val lower = text.lowercase(Locale.US)
        return IMPORTANT_KEYWORDS.filter { kw ->
            Regex("\\b" + Regex.escape(kw) + "\\b").containsMatchIn(lower)
        }
    }

    /** Computes a paragraph-level diff between two document versions (pure Kotlin, no external deps). */
    fun diffParagraphs(oldParas: List<String>, newParas: List<String>): DiffSummary {
        val a = oldParas.map { it.trim() }.filter { it.isNotEmpty() }
        val b = newParas.map { it.trim() }.filter { it.isNotEmpty() }
        val m = a.size
        val n = b.size

        // Cap DP matrix for huge documents to keep memory bounded on mobile
        val rawOps: List<DiffBlock> = if (m * n <= 160_000) {
            lcsDiff(a, b)
        } else {
            greedyDiff(a, b)
        }

        // Pair best-matching DELETED + ADDED blocks (>= 0.30 Jaccard) across contiguous changed runs into MODIFIED
        val merged = ArrayList<DiffBlock>()
        var i = 0
        while (i < rawOps.size) {
            if (rawOps[i].kind == DiffKind.UNCHANGED) {
                merged.add(rawOps[i])
                i++
                continue
            }
            val dels = ArrayList<DiffBlock>()
            val adds = ArrayList<DiffBlock>()
            while (i < rawOps.size && rawOps[i].kind != DiffKind.UNCHANGED) {
                if (rawOps[i].kind == DiffKind.DELETED) dels.add(rawOps[i]) else adds.add(rawOps[i])
                i++
            }
            val matchedAddIdx = HashSet<Int>()
            for (d in dels) {
                var bestIdx = -1
                var bestSim = 0.299
                for (ai in adds.indices) {
                    if (ai in matchedAddIdx) continue
                    val sim = similarity(d.oldText, adds[ai].newText)
                    if (sim > bestSim) { bestSim = sim; bestIdx = ai }
                }
                if (bestIdx >= 0) {
                    matchedAddIdx.add(bestIdx)
                    val aBlock = adds[bestIdx]
                    val kws = (detectImportantKeywords(d.oldText) + detectImportantKeywords(aBlock.newText)).distinct()
                    merged.add(
                        DiffBlock(
                            kind = DiffKind.MODIFIED,
                            oldText = d.oldText,
                            newText = aBlock.newText,
                            oldIndex = d.oldIndex,
                            newIndex = aBlock.newIndex,
                            isImportant = kws.isNotEmpty(),
                            matchedKeywords = kws,
                        )
                    )
                } else {
                    val kws = detectImportantKeywords(d.oldText)
                    merged.add(d.copy(isImportant = kws.isNotEmpty(), matchedKeywords = kws))
                }
            }
            for (ai in adds.indices) {
                if (ai !in matchedAddIdx) {
                    val aBlock = adds[ai]
                    val kws = detectImportantKeywords(aBlock.newText)
                    merged.add(aBlock.copy(isImportant = kws.isNotEmpty(), matchedKeywords = kws))
                }
            }
        }

        val added = merged.count { it.kind == DiffKind.ADDED }
        val deleted = merged.count { it.kind == DiffKind.DELETED }
        val modified = merged.count { it.kind == DiffKind.MODIFIED }
        val unchanged = merged.count { it.kind == DiffKind.UNCHANGED }
        val important = merged.count { it.isImportant }

        val changedText = merged.filter { it.kind != DiffKind.UNCHANGED }
            .joinToString(" ") { it.oldText + " " + it.newText }
        val hints = if (added + deleted + modified == 0) {
            listOf("No textual differences detected between the two versions.")
        } else {
            buildList {
                if (important > 0) {
                    add("$important changed section(s) contain obligation or compliance terms (e.g. shall/must/required/deadline) — review carefully against the official document.")
                }
                addAll(RegulatoryAssistant.deriveImpactHints("", changedText))
            }.distinct()
        }

        return DiffSummary(
            blocks = merged,
            addedCount = added,
            deletedCount = deleted,
            modifiedCount = modified,
            unchangedCount = unchanged,
            importantCount = important,
            impactHints = hints,
        )
    }

    private fun lcsDiff(a: List<String>, b: List<String>): List<DiffBlock> {
        val m = a.size
        val n = b.size
        val dp = Array(m + 1) { IntArray(n + 1) }
        for (i in m - 1 downTo 0) {
            for (j in n - 1 downTo 0) {
                dp[i][j] = if (a[i] == b[j]) dp[i + 1][j + 1] + 1 else maxOf(dp[i + 1][j], dp[i][j + 1])
            }
        }
        val out = ArrayList<DiffBlock>()
        var i = 0
        var j = 0
        while (i < m && j < n) {
            when {
                a[i] == b[j] -> {
                    out.add(DiffBlock(DiffKind.UNCHANGED, oldText = a[i], newText = b[j], oldIndex = i + 1, newIndex = j + 1))
                    i++; j++
                }
                dp[i + 1][j] >= dp[i][j + 1] -> {
                    out.add(DiffBlock(DiffKind.DELETED, oldText = a[i], oldIndex = i + 1))
                    i++
                }
                else -> {
                    out.add(DiffBlock(DiffKind.ADDED, newText = b[j], newIndex = j + 1))
                    j++
                }
            }
        }
        while (i < m) { out.add(DiffBlock(DiffKind.DELETED, oldText = a[i], oldIndex = i + 1)); i++ }
        while (j < n) { out.add(DiffBlock(DiffKind.ADDED, newText = b[j], newIndex = j + 1)); j++ }
        return out
    }

    private fun greedyDiff(a: List<String>, b: List<String>): List<DiffBlock> {
        val out = ArrayList<DiffBlock>()
        val bSet = b.toSet()
        val aSet = a.toSet()
        var i = 0; var j = 0
        while (i < a.size || j < b.size) {
            when {
                i < a.size && j < b.size && a[i] == b[j] -> {
                    out.add(DiffBlock(DiffKind.UNCHANGED, a[i], b[j], i + 1, j + 1))
                    i++; j++
                }
                i < a.size && a[i] !in bSet -> {
                    out.add(DiffBlock(DiffKind.DELETED, oldText = a[i], oldIndex = i + 1))
                    i++
                }
                j < b.size && b[j] !in aSet -> {
                    out.add(DiffBlock(DiffKind.ADDED, newText = b[j], newIndex = j + 1))
                    j++
                }
                i < a.size -> {
                    out.add(DiffBlock(DiffKind.DELETED, oldText = a[i], oldIndex = i + 1))
                    i++
                }
                else -> {
                    out.add(DiffBlock(DiffKind.ADDED, newText = b[j], newIndex = j + 1))
                    j++
                }
            }
        }
        return out
    }

    fun similarity(s1: String, s2: String): Double {
        val t1 = RegulatoryAssistant.tokenize(s1).toSet()
        val t2 = RegulatoryAssistant.tokenize(s2).toSet()
        if (t1.isEmpty() && t2.isEmpty()) return 1.0
        if (t1.isEmpty() || t2.isEmpty()) return 0.0
        val inter = t1.intersect(t2).size.toDouble()
        val union = t1.union(t2).size.toDouble()
        return inter / union
    }

    fun formatReportText(oldLabel: String, newLabel: String, summary: DiffSummary): String = buildString {
        append("RegPulse Regulatory Change Comparison\n")
        append("Version A: $oldLabel\n")
        append("Version B: $newLabel\n")
        append("Summary: +${summary.addedCount} added, -${summary.deletedCount} deleted, ~${summary.modifiedCount} modified, ${summary.importantCount} important\n\n")
        append("Rule-based impact hints (review against official document):\n")
        summary.impactHints.forEach { append("• $it\n") }
        append("\nChanges:\n")
        for (b in summary.blocks.filter { it.kind != DiffKind.UNCHANGED }.take(40)) {
            val flag = if (b.isImportant) " [IMPORTANT]" else ""
            when (b.kind) {
                DiffKind.ADDED -> append("[+ NEW$flag] ${b.newText}\n\n")
                DiffKind.DELETED -> append("[- DELETED$flag] ${b.oldText}\n\n")
                DiffKind.MODIFIED -> append("[~ MODIFIED$flag]\n  Before: ${b.oldText}\n  After:  ${b.newText}\n\n")
                DiffKind.UNCHANGED -> {}
            }
        }
    }
}
