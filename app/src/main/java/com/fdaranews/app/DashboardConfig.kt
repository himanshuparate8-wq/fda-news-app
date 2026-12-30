package com.fdaranews.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

enum class DashboardSection(val id: String, val label: String) {
    LATEST("latest", "Latest updates"),
    PRIORITY_ALERTS("priority_alerts", "Critical alerts"),
    AGENCY_UPDATES("agency_updates", "Agency shortcuts"),
    CALENDAR_PREVIEW("calendar_preview", "Regulatory calendar preview"),
    ASSISTANT("assistant", "Regulatory Assistant & Compare"),
    IMPORTANT("important", "Important announcements"),
    GUIDELINES("guidelines", "Recently published guidelines"),
    BOOKMARKS("bookmarks", "Bookmarked updates");

    companion object {
        fun fromId(id: String): DashboardSection? = entries.firstOrNull { it.id == id }
    }
}

@Immutable
data class DashboardSectionPref(
    val section: DashboardSection,
    val visible: Boolean = true,
)

object DashboardConfigCodec {
    fun defaultPrefs(): List<DashboardSectionPref> =
        DashboardSection.entries.map { DashboardSectionPref(it, true) }

    fun encode(list: List<DashboardSectionPref>): String =
        list.joinToString(";") { "${it.section.id}:${if (it.visible) 1 else 0}" }

    fun decode(raw: String?): List<DashboardSectionPref> {
        if (raw.isNullOrBlank()) return defaultPrefs()
        val parsed = ArrayList<DashboardSectionPref>()
        val seen = HashSet<DashboardSection>()
        for (part in raw.split(";")) {
            val pieces = part.split(":")
            if (pieces.isEmpty()) continue
            val sec = DashboardSection.fromId(pieces[0].trim()) ?: continue
            if (seen.add(sec)) {
                val vis = pieces.getOrNull(1)?.trim() != "0"
                parsed.add(DashboardSectionPref(sec, vis))
            }
        }
        for (sec in DashboardSection.entries) {
            if (seen.add(sec)) parsed.add(DashboardSectionPref(sec, true))
        }
        return parsed
    }
}

@Composable
fun DashboardCustomiseDialog(
    current: List<DashboardSectionPref>,
    onSave: (List<DashboardSectionPref>) -> Unit,
    onDismiss: () -> Unit,
) {
    var draft by remember(current) { mutableStateOf(current) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Customise Home dashboard") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(RegSpacing.xs),
            ) {
                Text(
                    "Show, hide, or reorder sections on your Home dashboard.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(RegSpacing.xs))
                draft.forEachIndexed { idx, pref ->
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(RegRadius.card),
                        border = regBorder(),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = RegSpacing.sm, vertical = RegSpacing.xs),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(
                                enabled = idx > 0,
                                onClick = {
                                    val m = draft.toMutableList()
                                    val item = m.removeAt(idx)
                                    m.add(idx - 1, item)
                                    draft = m
                                },
                                modifier = Modifier.size(RegSpacing.minTouchTarget),
                            ) {
                                Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Move up")
                            }
                            IconButton(
                                enabled = idx < draft.lastIndex,
                                onClick = {
                                    val m = draft.toMutableList()
                                    val item = m.removeAt(idx)
                                    m.add(idx + 1, item)
                                    draft = m
                                },
                                modifier = Modifier.size(RegSpacing.minTouchTarget),
                            ) {
                                Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Move down")
                            }
                            Text(
                                pref.section.label,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f),
                            )
                            Switch(
                                checked = pref.visible,
                                onCheckedChange = { v ->
                                    draft = draft.mapIndexed { i, p -> if (i == idx) p.copy(visible = v) else p }
                                },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(draft) },
                shape = RoundedCornerShape(RegRadius.button),
            ) { Text("Save") }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = { draft = DashboardConfigCodec.defaultPrefs() }) { Text("Reset") }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}
