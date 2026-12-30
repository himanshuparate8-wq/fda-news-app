package com.fdaranews.app

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class AssistantTab(val label: String) {
    SUMMARISE("Summarise"),
    COMPARE("Agencies"),
    CHECKLISTS("Pathways"),
    DOCS("Doc Q&A"),
    GLOSSARY("Glossary"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssistantScreen(
    items: List<NewsItem>,
    initialItem: NewsItem? = null,
    onBack: () -> Unit,
    onOpenItem: (NewsItem) -> Unit,
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val sem = LocalRegColors.current
    val dark = LocalIsDarkTheme.current
    val scope = rememberCoroutineScope()

    var tab by remember { mutableStateOf(AssistantTab.SUMMARISE) }

    // Summarise state
    var selectedItem by remember(initialItem) { mutableStateOf(initialItem ?: items.firstOrNull()) }
    var fetchedParagraphs by remember(selectedItem?.id) { mutableStateOf<List<String>>(emptyList()) }
    var loadingArticle by remember(selectedItem?.id) { mutableStateOf(false) }

    LaunchedEffect(selectedItem?.id) {
        val it = selectedItem ?: return@LaunchedEffect
        val cached = withContext(Dispatchers.IO) { OfflineArticleCache.forContext(context).get(it.id) }
        if (cached != null && cached.paragraphs.isNotEmpty()) {
            fetchedParagraphs = cached.paragraphs
            return@LaunchedEffect
        }
        if (SafeUrls.isSafeExternalUrl(it.url)) {
            loadingArticle = true
            val paras = withContext(Dispatchers.IO) {
                try {
                    Reader.extractArticle(Feeds.httpGet(it.url), it.url, it.title).paragraphs
                } catch (_: Exception) {
                    emptyList()
                }
            }
            fetchedParagraphs = paras
            loadingArticle = false
        }
    }

    // Uploaded docs state
    val docStore = remember { UploadedDocsStore.forContext(context) }
    var uploadedDocs by remember { mutableStateOf(docStore.list()) }
    var docQuery by remember { mutableStateOf("") }
    val docHits = remember(docQuery, uploadedDocs) {
        RegulatoryAssistant.searchDocuments(docQuery, uploadedDocs)
    }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            try {
                val parsed = withContext(Dispatchers.IO) {
                    val d = DocParser.readFromUri(context, uri)
                    docStore.save(d)
                    d
                }
                uploadedDocs = docStore.list()
                Toast.makeText(context, "Loaded ${parsed.name} (${parsed.paragraphs.size} paragraphs)", Toast.LENGTH_SHORT).show()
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
                        Text("Regulatory Assistant", style = MaterialTheme.typography.titleLarge)
                        Text("On-device · No external AI key", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.size(RegSpacing.minTouchTarget)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        }
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = RegSpacing.lg, vertical = RegSpacing.xs),
                horizontalArrangement = Arrangement.spacedBy(RegSpacing.sm),
            ) {
                for (t in AssistantTab.entries) {
                    FilterChip(
                        selected = tab == t,
                        onClick = { tab = t },
                        label = { Text(t.label, style = MaterialTheme.typography.labelMedium) },
                        shape = RoundedCornerShape(RegRadius.chip),
                    )
                }
            }

            when (tab) {
                AssistantTab.SUMMARISE -> {
                    val cur = selectedItem
                    val baseParas = remember(cur?.id, fetchedParagraphs) {
                        if (cur == null) emptyList()
                        else fetchedParagraphs.ifEmpty {
                            listOfNotNull(cur.summary.ifBlank { null }, cur.snippet.ifBlank { null }, cur.title)
                        }
                    }
                    val summary = remember(cur?.id, baseParas) {
                        if (cur == null) null else RegulatoryAssistant.summarizeText(cur.title, baseParas)
                    }
                    LazyColumn(
                        contentPadding = PaddingValues(RegSpacing.lg),
                        verticalArrangement = Arrangement.spacedBy(RegSpacing.md),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        item(key = "pick_hdr") {
                            Text("Select a recent official update", style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
                            Spacer(Modifier.height(6.dp))
                            Row(
                                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(RegSpacing.sm),
                            ) {
                                for (it in items.take(12)) {
                                    FilterChip(
                                        selected = cur?.id == it.id,
                                        onClick = { selectedItem = it },
                                        label = { Text("${it.agency}: ${it.title.take(28)}", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        shape = RoundedCornerShape(RegRadius.chip),
                                    )
                                }
                            }
                        }

                        if (cur == null) {
                            item(key = "no_item") {
                                RegEmptyState("No updates loaded", "Refresh the Feed first, then open Assistant to extract key points from official text.")
                            }
                        } else if (summary != null) {
                            item(key = "sum_card") {
                                Surface(color = colors.surface, shape = RoundedCornerShape(RegRadius.card), border = regBorder(), modifier = Modifier.fillMaxWidth()) {
                                    Column(Modifier.padding(RegSpacing.lg), verticalArrangement = Arrangement.spacedBy(RegSpacing.sm)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            AgencyBadge(cur.agency)
                                            OriginBadge(summary.originLabel, sem.infoContainer, sem.info)
                                            Spacer(Modifier.weight(1f))
                                            IconButton(
                                                onClick = {
                                                    val txt = buildString {
                                                        append("${cur.title} (${cur.agency}, ${Feeds.formatIst(cur.publishedMillis)})\n")
                                                        append("[Extracted from official source]\n")
                                                        summary.sentences.forEach { s -> append("• $s\n") }
                                                        if (SafeUrls.isSafeExternalUrl(cur.url)) append("\nOfficial source: ${cur.url}")
                                                    }
                                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                                        type = "text/plain"
                                                        putExtra(Intent.EXTRA_SUBJECT, cur.title)
                                                        putExtra(Intent.EXTRA_TEXT, txt)
                                                    }
                                                    try { context.startActivity(Intent.createChooser(intent, "Share extracted summary")) } catch (_: Exception) {}
                                                },
                                                modifier = Modifier.size(RegSpacing.minTouchTarget),
                                            ) {
                                                Icon(Icons.Default.Share, contentDescription = "Share summary")
                                            }
                                        }
                                        Text(cur.title, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            "${cur.source} · ${Feeds.formatIst(cur.publishedMillis)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.onSurfaceVariant,
                                        )
                                        if (loadingArticle) {
                                            LinearProgressIndicator(Modifier.fillMaxWidth())
                                        }
                                        for (s in summary.sentences) {
                                            Text("• $s", style = MaterialTheme.typography.bodyMedium)
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(RegSpacing.sm)) {
                                            OutlinedButton(
                                                onClick = { onOpenItem(cur) },
                                                shape = RoundedCornerShape(RegRadius.button),
                                            ) { Text("Open in Reader") }
                                            if (SafeUrls.isSafeExternalUrl(cur.url)) {
                                                TextButton(onClick = { openInCustomTab(context, cur.url, dark) }) {
                                                    Text("Official source")
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            if (fetchedParagraphs.isNotEmpty()) {
                                item(key = "smart_summary") {
                                    SmartSummarySection(
                                        articleId = cur.id,
                                        title = cur.title,
                                        paragraphs = fetchedParagraphs,
                                        sourceUrl = cur.url,
                                    )
                                }
                            }

                            item(key = "impact_hints") {
                                Surface(color = colors.surface, shape = RoundedCornerShape(RegRadius.card), border = regBorder(), modifier = Modifier.fillMaxWidth()) {
                                    Column(Modifier.padding(RegSpacing.lg), verticalArrangement = Arrangement.spacedBy(RegSpacing.xs)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Text("Potential regulatory impact", style = MaterialTheme.typography.titleSmall)
                                            OriginBadge("Rule-based hint", sem.importantContainer, sem.important)
                                        }
                                        for (h in summary.impactHints) {
                                            Text("• $h", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                                        }
                                    }
                                }
                            }

                            if (summary.matchedTerms.isNotEmpty()) {
                                item(key = "terms_in_text") {
                                    Surface(color = colors.surface, shape = RoundedCornerShape(RegRadius.card), border = regBorder(), modifier = Modifier.fillMaxWidth()) {
                                        Column(Modifier.padding(RegSpacing.lg), verticalArrangement = Arrangement.spacedBy(RegSpacing.sm)) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Text("Terms explained simply", style = MaterialTheme.typography.titleSmall)
                                                OriginBadge("Glossary explanation", sem.positiveContainer, sem.positive)
                                            }
                                            for (t in summary.matchedTerms) {
                                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                    Text("${t.term} — ${t.fullName}", style = MaterialTheme.typography.labelLarge)
                                                    Text(t.definition, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                AssistantTab.COMPARE -> {
                    var selectedTopic by remember { mutableStateOf(TopicsAndWatch.ALL_TOPICS.first()) }
                    val byAgency = remember(items, selectedTopic) {
                        Feeds.AGENCIES.map { ag ->
                            val matches = items.filter { it.agency == ag && (selectedTopic in it.tags || it.category.contains(selectedTopic, true) || it.title.contains(selectedTopic, true)) }.take(2)
                            ag to matches
                        }
                    }
                    LazyColumn(
                        contentPadding = PaddingValues(RegSpacing.lg),
                        verticalArrangement = Arrangement.spacedBy(RegSpacing.md),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        item(key = "cmp_intro") {
                            Column(verticalArrangement = Arrangement.spacedBy(RegSpacing.sm)) {
                                OriginBadge("Built from fetched official feeds", sem.infoContainer, sem.info)
                                Text("Compare recent official updates by topic across health authorities. Empty rows mean no matching item was fetched — not that no requirement exists.", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                                Row(
                                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(RegSpacing.sm),
                                ) {
                                    for (t in TopicsAndWatch.ALL_TOPICS) {
                                        FilterChip(
                                            selected = selectedTopic == t,
                                            onClick = { selectedTopic = t },
                                            label = { Text(t) },
                                            shape = RoundedCornerShape(RegRadius.chip),
                                        )
                                    }
                                }
                            }
                        }
                        items(byAgency, key = { it.first }) { (ag, list) ->
                            Surface(color = colors.surface, shape = RoundedCornerShape(RegRadius.card), border = regBorder(), modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(RegSpacing.md), verticalArrangement = Arrangement.spacedBy(RegSpacing.xs)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        AgencyBadge(ag)
                                        Text(Feeds.countryForAgency(ag), style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                                    }
                                    if (list.isEmpty()) {
                                        Text("No item found in current RegPulse sources for $selectedTopic.", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                                    } else {
                                        for (it in list) {
                                            Column(
                                                Modifier.fillMaxWidth().clip(RoundedCornerShape(RegRadius.chip)).clickable { onOpenItem(it) }.padding(vertical = 4.dp),
                                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                            ) {
                                                Text(it.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                                Text("${it.source} · ${Feeds.formatIst(it.publishedMillis)}", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                AssistantTab.CHECKLISTS -> {
                    var checkedKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
                    LazyColumn(
                        contentPadding = PaddingValues(RegSpacing.lg),
                        verticalArrangement = Arrangement.spacedBy(RegSpacing.md),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        item(key = "tpl_notice") {
                            OriginBadge("General template — not an agency requirement", sem.importantContainer, sem.important)
                        }
                        items(RegulatoryAssistant.SUBMISSION_TEMPLATES, key = { it.id }) { tpl ->
                            Surface(color = colors.surface, shape = RoundedCornerShape(RegRadius.card), border = regBorder(), modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(RegSpacing.lg), verticalArrangement = Arrangement.spacedBy(RegSpacing.sm)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        AgencyBadge(tpl.agency)
                                        Text(tpl.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                    }
                                    Text(tpl.pathwaySummary, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                                    tpl.checklistItems.forEachIndexed { idx, step ->
                                        val k = "${tpl.id}_$idx"
                                        val done = k in checkedKeys
                                        Row(
                                            Modifier.fillMaxWidth().clip(RoundedCornerShape(RegRadius.chip)).clickable {
                                                checkedKeys = if (done) checkedKeys - k else checkedKeys + k
                                            }.padding(vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Checkbox(checked = done, onCheckedChange = { v -> checkedKeys = if (v) checkedKeys + k else checkedKeys - k })
                                            Text(step, style = MaterialTheme.typography.bodySmall)
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(RegSpacing.sm)) {
                                        TextButton(onClick = { openInCustomTab(context, tpl.officialPortalUrl, dark) }) {
                                            Text("Verify on official portal")
                                        }
                                        TextButton(onClick = {
                                            val txt = buildString {
                                                append("${tpl.title}\n[General template — not an agency requirement]\n\n")
                                                tpl.checklistItems.forEachIndexed { idx, step ->
                                                    val mark = if ("${tpl.id}_$idx" in checkedKeys) "[x]" else "[ ]"
                                                    append("$mark $step\n")
                                                }
                                                append("\nOfficial portal: ${tpl.officialPortalUrl}")
                                            }
                                            val intent = Intent(Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(Intent.EXTRA_SUBJECT, tpl.title)
                                                putExtra(Intent.EXTRA_TEXT, txt)
                                            }
                                            try { context.startActivity(Intent.createChooser(intent, "Share checklist template")) } catch (_: Exception) {}
                                        }) { Text("Share") }
                                    }
                                }
                            }
                        }
                    }
                }

                AssistantTab.DOCS -> {
                    LazyColumn(
                        contentPadding = PaddingValues(RegSpacing.lg),
                        verticalArrangement = Arrangement.spacedBy(RegSpacing.md),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        item(key = "doc_upload") {
                            Surface(color = colors.surface, shape = RoundedCornerShape(RegRadius.card), border = regBorder(), modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(RegSpacing.lg), verticalArrangement = Arrangement.spacedBy(RegSpacing.sm)) {
                                    Text("On-device Document Search", style = MaterialTheme.typography.titleMedium)
                                    Text("Upload DOCX or TXT regulatory documents. Search runs locally on your phone and returns exact paragraph matches. (PDF upload is not included.)", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                                    Button(
                                        onClick = {
                                            filePicker.launch(
                                                arrayOf(
                                                    "text/plain",
                                                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                                                )
                                            )
                                        },
                                        shape = RoundedCornerShape(RegRadius.button),
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Upload DOCX or TXT")
                                    }
                                }
                            }
                        }

                        if (uploadedDocs.isNotEmpty()) {
                            item(key = "doc_search_box") {
                                OutlinedTextField(
                                    value = docQuery,
                                    onValueChange = { docQuery = it },
                                    label = { Text("Ask / search inside uploaded documents") },
                                    placeholder = { Text("e.g. stability, nitrosamine, reporting category…") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(RegRadius.card),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }

                            if (docQuery.isNotBlank()) {
                                if (docHits.isEmpty()) {
                                    item(key = "no_hits") {
                                        RegEmptyState("No matching passages", "Try different keywords from your uploaded document(s).")
                                    }
                                } else {
                                    items(docHits, key = { "${it.docId}_${it.paragraphNumber}" }) { hit ->
                                        Surface(color = colors.surface, shape = RoundedCornerShape(RegRadius.card), border = regBorder(), modifier = Modifier.fillMaxWidth()) {
                                            Column(Modifier.padding(RegSpacing.md), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    OriginBadge("Matched from document", sem.positiveContainer, sem.positive)
                                                    Text("${hit.docName} · Para ${hit.paragraphNumber}", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                }
                                                Text(hit.text, style = MaterialTheme.typography.bodySmall)
                                            }
                                        }
                                    }
                                }
                            }

                            item(key = "doc_list_hdr") {
                                Text("Uploaded documents (${uploadedDocs.size})", style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
                            }
                            items(uploadedDocs, key = { it.id }) { d ->
                                Surface(color = colors.surface, shape = RoundedCornerShape(RegRadius.card), border = regBorder(), modifier = Modifier.fillMaxWidth()) {
                                    Row(Modifier.padding(RegSpacing.md), verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text(d.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("${d.format} · ${d.paragraphs.size} paragraphs", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                                        }
                                        IconButton(
                                            onClick = {
                                                docStore.delete(d.id)
                                                uploadedDocs = docStore.list()
                                            },
                                            modifier = Modifier.size(RegSpacing.minTouchTarget),
                                        ) {
                                            Icon(Icons.Default.Delete, contentDescription = "Remove document", tint = colors.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                AssistantTab.GLOSSARY -> {
                    var gQuery by remember { mutableStateOf("") }
                    val matches = remember(gQuery) { Glossary.search(gQuery) }
                    Column(Modifier.fillMaxSize().padding(horizontal = RegSpacing.lg)) {
                        OutlinedTextField(
                            value = gQuery,
                            onValueChange = { gQuery = it },
                            placeholder = { Text("Search regulatory terms (PAS, Type II, ICH Q12…)") },
                            singleLine = true,
                            shape = RoundedCornerShape(RegRadius.card),
                            modifier = Modifier.fillMaxWidth().padding(vertical = RegSpacing.sm),
                        )
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(RegSpacing.sm), contentPadding = PaddingValues(bottom = RegSpacing.lg)) {
                            items(matches, key = { it.term }) { t ->
                                Surface(color = colors.surface, shape = RoundedCornerShape(RegRadius.card), border = regBorder(), modifier = Modifier.fillMaxWidth()) {
                                    Column(Modifier.padding(RegSpacing.md), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Text(t.term, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                            OriginBadge("Glossary explanation", sem.positiveContainer, sem.positive)
                                        }
                                        Text(t.fullName, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                                        Text(t.definition, style = MaterialTheme.typography.bodySmall)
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

@Composable
fun OriginBadge(label: String, bg: androidx.compose.ui.graphics.Color, fg: androidx.compose.ui.graphics.Color) {
    Box(
        Modifier.clip(RoundedCornerShape(RegRadius.chip)).background(bg).padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = fg)
    }
}
