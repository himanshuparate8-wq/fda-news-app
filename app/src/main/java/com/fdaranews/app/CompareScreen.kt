package com.fdaranews.app

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompareScreen(onBack: () -> Unit) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val sem = LocalRegColors.current
    val scope = rememberCoroutineScope()

    var oldLabel by remember { mutableStateOf("Version A (Previous)") }
    var newLabel by remember { mutableStateOf("Version B (Updated)") }
    var oldText by remember { mutableStateOf("") }
    var newText by remember { mutableStateOf("") }
    var showUnchanged by remember { mutableStateOf(false) }
    var importantOnly by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<DiffSummary?>(null) }

    val pickOld = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            try {
                val doc = withContext(Dispatchers.IO) { DocParser.readFromUri(context, uri) }
                oldLabel = doc.name
                oldText = doc.paragraphs.joinToString("\n\n")
                Toast.makeText(context, "Loaded ${doc.name}", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(context, e.message ?: "Could not read file", Toast.LENGTH_LONG).show()
            }
        }
    }

    val pickNew = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            try {
                val doc = withContext(Dispatchers.IO) { DocParser.readFromUri(context, uri) }
                newLabel = doc.name
                newText = doc.paragraphs.joinToString("\n\n")
                Toast.makeText(context, "Loaded ${doc.name}", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(context, e.message ?: "Could not read file", Toast.LENGTH_LONG).show()
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Change Intelligence", style = MaterialTheme.typography.titleLarge)
                        Text("Compare DOCX, TXT, or pasted text", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.size(RegSpacing.minTouchTarget)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    val r = result
                    if (r != null) {
                        IconButton(
                            onClick = {
                                val report = ChangeIntelligence.formatReportText(oldLabel, newLabel, r)
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "RegPulse Change Comparison: $oldLabel vs $newLabel")
                                    putExtra(Intent.EXTRA_TEXT, report)
                                }
                                try { context.startActivity(Intent.createChooser(intent, "Share comparison")) } catch (_: Exception) {}
                            },
                            modifier = Modifier.size(RegSpacing.minTouchTarget),
                        ) {
                            Icon(Icons.Default.Share, contentDescription = "Share comparison")
                        }
                    }
                },
            )
        }
    ) { pad ->
        val diff = result
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(RegSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(RegSpacing.md),
        ) {
            item(key = "inputs") {
                Surface(color = colors.surface, shape = RoundedCornerShape(RegRadius.card), border = regBorder(), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(RegSpacing.lg), verticalArrangement = Arrangement.spacedBy(RegSpacing.sm)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(oldLabel, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                            TextButton(onClick = {
                                pickOld.launch(arrayOf("text/plain", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"))
                            }) { Text("Load DOCX/TXT") }
                        }
                        OutlinedTextField(
                            value = oldText,
                            onValueChange = { oldText = it },
                            placeholder = { Text("Paste previous version text or load a DOCX/TXT file…") },
                            minLines = 3,
                            maxLines = 6,
                            shape = RoundedCornerShape(RegRadius.card),
                            modifier = Modifier.fillMaxWidth(),
                        )

                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(newLabel, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                            TextButton(onClick = {
                                pickNew.launch(arrayOf("text/plain", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"))
                            }) { Text("Load DOCX/TXT") }
                        }
                        OutlinedTextField(
                            value = newText,
                            onValueChange = { newText = it },
                            placeholder = { Text("Paste updated version text or load a DOCX/TXT file…") },
                            minLines = 3,
                            maxLines = 6,
                            shape = RoundedCornerShape(RegRadius.card),
                            modifier = Modifier.fillMaxWidth(),
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(RegSpacing.sm)) {
                            Button(
                                enabled = oldText.isNotBlank() && newText.isNotBlank(),
                                onClick = {
                                    val a = DocParser.extractParagraphsFromTxt(oldText)
                                    val b = DocParser.extractParagraphsFromTxt(newText)
                                    result = ChangeIntelligence.diffParagraphs(a, b)
                                },
                                shape = RoundedCornerShape(RegRadius.button),
                                modifier = Modifier.weight(1f),
                            ) { Text("Compare versions") }
                            if (oldText.isNotBlank() || newText.isNotBlank()) {
                                OutlinedButton(
                                    onClick = {
                                        oldText = ""; newText = ""
                                        oldLabel = "Version A (Previous)"; newLabel = "Version B (Updated)"
                                        result = null
                                    },
                                    shape = RoundedCornerShape(RegRadius.button),
                                ) { Text("Clear") }
                            }
                        }
                    }
                }
            }

            if (diff != null) {
                item(key = "summary") {
                    Surface(color = colors.surface, shape = RoundedCornerShape(RegRadius.card), border = regBorder(), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(RegSpacing.lg), verticalArrangement = Arrangement.spacedBy(RegSpacing.sm)) {
                            Text("Change summary", style = MaterialTheme.typography.titleMedium)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(RegSpacing.xs)) {
                                OriginBadge("+${diff.addedCount} Added", sem.positiveContainer, sem.positive)
                                OriginBadge("-${diff.deletedCount} Deleted", sem.criticalContainer, sem.critical)
                                OriginBadge("~${diff.modifiedCount} Modified", sem.importantContainer, sem.important)
                                if (diff.importantCount > 0) {
                                    OriginBadge("${diff.importantCount} Key", sem.infoContainer, sem.info)
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Potential impact", style = MaterialTheme.typography.labelLarge)
                                OriginBadge("Rule-based hint", sem.importantContainer, sem.important)
                            }
                            for (h in diff.impactHints) {
                                Text("• $h", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(RegSpacing.sm)) {
                                FilterChip(
                                    selected = importantOnly,
                                    onClick = { importantOnly = !importantOnly },
                                    label = { Text("Important only") },
                                    shape = RoundedCornerShape(RegRadius.chip),
                                )
                                FilterChip(
                                    selected = showUnchanged,
                                    onClick = { showUnchanged = !showUnchanged },
                                    label = { Text("Show unchanged (${diff.unchangedCount})") },
                                    shape = RoundedCornerShape(RegRadius.chip),
                                )
                            }
                        }
                    }
                }

                val visibleBlocks = diff.blocks.filter { b ->
                    (showUnchanged || b.kind != DiffKind.UNCHANGED) &&
                        (!importantOnly || b.isImportant)
                }

                if (visibleBlocks.isEmpty()) {
                    item(key = "no_diff_blocks") {
                        RegEmptyState("No changes to display", "Adjust the filter chips above or compare two different versions.")
                    }
                } else {
                    itemsIndexed(visibleBlocks, key = { idx, b -> "${idx}_${b.kind}" }) { _, b ->
                        Surface(color = colors.surface, shape = RoundedCornerShape(RegRadius.card), border = regBorder(), modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(RegSpacing.md), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    when (b.kind) {
                                        DiffKind.ADDED -> OriginBadge("New requirement", sem.positiveContainer, sem.positive)
                                        DiffKind.DELETED -> OriginBadge("Deleted", sem.criticalContainer, sem.critical)
                                        DiffKind.MODIFIED -> OriginBadge("Modified", sem.importantContainer, sem.important)
                                        DiffKind.UNCHANGED -> OriginBadge("Unchanged", colors.surfaceVariant, colors.onSurfaceVariant)
                                    }
                                    if (b.isImportant) {
                                        OriginBadge("Important · " + b.matchedKeywords.take(2).joinToString("/"), sem.criticalContainer, sem.critical)
                                    }
                                }
                                when (b.kind) {
                                    DiffKind.MODIFIED -> {
                                        // Side-by-side comparison columns
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(RegSpacing.sm)) {
                                            Box(
                                                Modifier.weight(1f)
                                                    .clip(RoundedCornerShape(RegRadius.chip))
                                                    .background(sem.criticalContainer.copy(alpha = 0.55f))
                                                    .padding(RegSpacing.sm)
                                            ) {
                                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                    Text("Before (¶${b.oldIndex ?: "-"})", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = sem.critical)
                                                    Text(b.oldText, style = MaterialTheme.typography.bodySmall)
                                                }
                                            }
                                            Box(
                                                Modifier.weight(1f)
                                                    .clip(RoundedCornerShape(RegRadius.chip))
                                                    .background(sem.positiveContainer.copy(alpha = 0.55f))
                                                    .padding(RegSpacing.sm)
                                            ) {
                                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                    Text("After (¶${b.newIndex ?: "-"})", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = sem.positive)
                                                    Text(b.newText, style = MaterialTheme.typography.bodySmall)
                                                }
                                            }
                                        }
                                    }
                                    DiffKind.ADDED -> {
                                        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(RegRadius.chip)).background(sem.positiveContainer.copy(alpha = 0.45f)).padding(RegSpacing.sm)) {
                                            Text(b.newText, style = MaterialTheme.typography.bodySmall)
                                        }
                                    }
                                    DiffKind.DELETED -> {
                                        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(RegRadius.chip)).background(sem.criticalContainer.copy(alpha = 0.45f)).padding(RegSpacing.sm)) {
                                            Text(b.oldText, style = MaterialTheme.typography.bodySmall)
                                        }
                                    }
                                    DiffKind.UNCHANGED -> {
                                        Text(b.newText, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
