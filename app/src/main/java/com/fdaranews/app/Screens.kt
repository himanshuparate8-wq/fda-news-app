package com.fdaranews.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.browser.customtabs.CustomTabColorSchemeParams
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Notifications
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
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

fun openInCustomTab(context: Context, url: String, dark: Boolean) {
    if (!SafeUrls.isSafeExternalUrl(url)) {
        if (url.isNotBlank()) Toast.makeText(context, "Blocked unsafe link", Toast.LENGTH_SHORT).show()
        return
    }
    try {
        val toolbarColor = if (dark) 0xFF121417.toInt() else 0xFF14243A.toInt()
        val params = CustomTabColorSchemeParams.Builder().setToolbarColor(toolbarColor).build()
        val intent = CustomTabsIntent.Builder()
            .setDefaultColorSchemeParams(params)
            .setShowTitle(true)
            .build()
        intent.launchUrl(context, Uri.parse(url))
    } catch (e: Exception) {
        SafeLog.recordNonFatal("openInCustomTab", e)
        try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } catch (_: Exception) {}
    }
}

fun shareNewsItem(context: Context, item: NewsItem) {
    val desc = item.summary.ifBlank { item.snippet }.take(280)
    val text = buildString {
        append("${item.title} — ${item.agency} — ${Feeds.formatIst(item.publishedMillis)}")
        if (desc.isNotBlank()) append("\n$desc")
        if (SafeUrls.isSafeExternalUrl(item.url)) append("\n${item.url}")
        append("\nvia RegPulse")
    }
    try {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, item.title)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, "Share regulatory update"))
    } catch (_: Exception) {}
}

fun shareChecklistsCsv(context: Context, checklists: Collection<ImpactChecklist>) {
    if (checklists.isEmpty()) {
        Toast.makeText(context, "No impact checklists saved yet", Toast.LENGTH_SHORT).show()
        return
    }
    try {
        val csv = TopicsAndWatch.exportChecklistsCsv(checklists.toList())
        val file = File(context.cacheDir, "regpulse_impact_tracker.csv")
        file.writeText(csv)
        val uri = FileProvider.getUriForFile(context, "com.fdaranews.app.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "RegPulse Regulatory Impact Tracker")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Export Impact Tracker CSV"))
    } catch (e: Exception) {
        Toast.makeText(context, "Export failed: ${e.message}", Toast.LENGTH_SHORT).show()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(
    initialAgencies: Set<String>,
    initialTopics: Set<String>,
    onFinish: (Set<String>, Set<String>) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    var agencies by remember { mutableStateOf(initialAgencies.ifEmpty { Feeds.AGENCIES.toSet() }) }
    var topics by remember { mutableStateOf(initialTopics) }

    Scaffold(containerColor = colors.background) { pad ->
        Box(Modifier.padding(pad).fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(RegSpacing.xxl),
                verticalArrangement = Arrangement.spacedBy(RegSpacing.lg)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BrandLogo(sizeDp = 36)
                    Spacer(Modifier.width(12.dp))
                    Text("Welcome to RegPulse", style = MaterialTheme.typography.headlineMedium)
                }
                Text(
                    "Personalise your global regulatory intelligence feed. You can change these anytime in More.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant
                )

                Text("1. Health authorities to follow", style = MaterialTheme.typography.titleMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(RegSpacing.sm),
                    verticalArrangement = Arrangement.spacedBy(RegSpacing.sm)
                ) {
                    for (ag in Feeds.AGENCIES) {
                        val sel = ag in agencies
                        FilterChip(
                            selected = sel,
                            onClick = { agencies = if (sel && agencies.size > 1) agencies - ag else agencies + ag },
                            label = { Text(ag) },
                            shape = RoundedCornerShape(RegRadius.chip)
                        )
                    }
                }

                Text("2. Regulatory topics (optional)", style = MaterialTheme.typography.titleMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(RegSpacing.sm),
                    verticalArrangement = Arrangement.spacedBy(RegSpacing.sm)
                ) {
                    for (t in TopicsAndWatch.ALL_TOPICS) {
                        val sel = t in topics
                        FilterChip(
                            selected = sel,
                            onClick = { topics = if (sel) topics - t else topics + t },
                            label = { Text(t, style = MaterialTheme.typography.labelMedium) },
                            shape = RoundedCornerShape(RegRadius.chip)
                        )
                    }
                }

                Spacer(Modifier.height(RegSpacing.sm))
                Button(
                    onClick = { onFinish(agencies, topics) },
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = RegSpacing.minTouchTarget),
                    shape = RoundedCornerShape(RegRadius.button)
                ) {
                    Text("Start reading", fontWeight = FontWeight.SemiBold)
                }
                TextButton(
                    onClick = { onFinish(Feeds.AGENCIES.toSet(), emptySet()) },
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    Text("Skip for now")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
    item: NewsItem,
    isSaved: Boolean,
    fontSp: Int,
    onFontChange: (Int) -> Unit,
    onToggleSave: () -> Unit,
    onOpenChecklist: () -> Unit,
    onClose: () -> Unit,
    currentUid: String = "",
    currentName: String = "",
    canPostNotes: Boolean = false,
    isAdmin: Boolean = false,
    privateNote: String = "",
    onSavePrivateNote: (String) -> Unit = {},
    onCommentPosted: () -> Unit = {},
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val sem = LocalRegColors.current
    val dark = LocalIsDarkTheme.current
    val offlineCache = remember { OfflineArticleCache.forContext(context) }
    var loading by remember(item.id) { mutableStateOf(true) }
    var article by remember(item.id) { mutableStateOf<ArticleContent?>(null) }
    var isOfflineCopy by remember(item.id) { mutableStateOf(false) }
    var error by remember(item.id) { mutableStateOf<String?>(null) }
    var activeTerm by remember { mutableStateOf<GlossaryTerm?>(null) }

    LaunchedEffect(item.id) {
        loading = true
        error = null
        isOfflineCopy = false
        val cached = withContext(Dispatchers.IO) { offlineCache.get(item.id) }
        if (cached != null && cached.paragraphs.isNotEmpty()) {
            article = cached
            isOfflineCopy = true
            loading = false
            return@LaunchedEffect
        }
        val res = withContext(Dispatchers.IO) {
            runCatching { Reader.extractArticle(Feeds.httpGet(item.url), item.url, item.title) }
        }
        res.onSuccess {
            if (it.paragraphs.isEmpty()) error = "Could not extract article text."
            else {
                article = it
                if (isSaved) withContext(Dispatchers.IO) { offlineCache.put(item.id, it) }
            }
        }.onFailure {
            if (cached != null) {
                article = cached
                isOfflineCopy = true
            } else {
                error = it.message ?: "Failed to load article."
            }
        }
        loading = false
    }

    val fullText = remember(article, item) {
        (listOf(item.title, item.summary, item.snippet) + (article?.paragraphs ?: emptyList())).joinToString(" ")
    }
    val glossaryHits = remember(fullText) { Glossary.findInText(fullText) }
    val lineHeightSp = (fontSp * 1.5f).sp

    Scaffold(
        containerColor = colors.background,
        topBar = {
            Column {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.background),
                    navigationIcon = {
                        IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                    },
                    title = { Text("Reader", style = MaterialTheme.typography.titleLarge) },
                    actions = {
                        TextButton(onClick = { onFontChange(fontSp - 1) }) { Text("A-", fontWeight = FontWeight.Bold) }
                        TextButton(onClick = { onFontChange(fontSp + 1) }) { Text("A+", fontWeight = FontWeight.Bold) }
                        IconButton(onClick = onToggleSave, modifier = Modifier.size(RegSpacing.minTouchTarget)) {
                            AnimatedBookmarkIcon(saved = isSaved, contentDescription = if (isSaved) "Remove bookmark" else "Bookmark")
                        }
                        IconButton(onClick = { shareNewsItem(context, item) }) {
                            Icon(Icons.Default.Share, contentDescription = "Share update")
                        }
                        IconButton(onClick = onOpenChecklist) {
                            Icon(Icons.Default.Edit, contentDescription = "Impact checklist")
                        }
                    }
                )
                HorizontalDivider(thickness = 1.dp, color = sem.border)
            }
        }
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier
                    .widthIn(max = RegSpacing.maxReadingWidth)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = RegSpacing.xl, vertical = RegSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(RegSpacing.md)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(RegSpacing.sm)) {
                    AgencyBadge(item.agency)
                    PriorityBadge(item.priority)
                    if (isOfflineCopy) {
                        Box(Modifier.clip(RoundedCornerShape(RegRadius.chip)).background(sem.positiveContainer).padding(horizontal = 6.dp, vertical = 2.dp)) {
                            Text("Offline copy", style = MaterialTheme.typography.labelSmall, color = sem.positive)
                        }
                    }
                    Text(
                        "${item.source} · ${Feeds.formatIst(item.publishedMillis)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Text(
                    article?.title?.ifBlank { item.title } ?: item.title,
                    fontSize = (fontSp + 6).sp,
                    lineHeight = ((fontSp + 6) * 1.35f).sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onBackground
                )

                val readTime = remember(fullText) { estimatedReadingTime(fullText) }
                if (readTime != null || SafeUrls.isSafeExternalUrl(item.url)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        if (readTime != null) {
                            Text(readTime, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                        } else {
                            Spacer(Modifier.width(1.dp))
                        }
                        if (SafeUrls.isSafeExternalUrl(item.url)) {
                            Button(
                                onClick = { openInCustomTab(context, item.url, dark) },
                                shape = RoundedCornerShape(RegRadius.button),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            ) {
                                Text("Open original source", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }

                if (glossaryHits.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(RegSpacing.xs)) {
                        Text("Glossary terms in this update:", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            for (gt in glossaryHits) {
                                AssistChip(
                                    onClick = { activeTerm = gt },
                                    label = { Text(gt.term, style = MaterialTheme.typography.labelMedium) },
                                    shape = RoundedCornerShape(RegRadius.chip)
                                )
                            }
                        }
                    }
                }

                if (item.summary.isNotBlank()) {
                    Surface(
                        color = colors.surface,
                        shape = RoundedCornerShape(RegRadius.card),
                        border = regBorder(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(RegSpacing.md), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Summary", style = MaterialTheme.typography.labelLarge, color = sem.accent)
                            Text(item.summary, fontSize = fontSp.sp, lineHeight = lineHeightSp, color = colors.onSurface)
                            if (item.impact.isNotBlank()) {
                                HorizontalDivider(thickness = 1.dp, color = sem.border)
                                Text("Regulatory impact: ${item.impact}", fontSize = (fontSp - 1).sp, lineHeight = ((fontSp - 1) * 1.45f).sp, color = colors.onSurfaceVariant)
                            }
                        }
                    }
                }

                val smartArt = article
                if (!loading && smartArt != null && smartArt.paragraphs.isNotEmpty()) {
                    SmartSummarySection(
                        articleId = item.id,
                        title = smartArt.title.ifBlank { item.title },
                        paragraphs = smartArt.paragraphs,
                        sourceUrl = item.url,
                    )
                }

                when {
                    loading -> {
                        Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(strokeWidth = 2.5.dp)
                        }
                    }
                    error != null -> {
                        Surface(
                            color = colors.surface,
                            shape = RoundedCornerShape(RegRadius.card),
                            border = regBorder(),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(RegSpacing.lg), verticalArrangement = Arrangement.spacedBy(RegSpacing.md)) {
                                Text(item.snippet.ifBlank { "Reader view could not extract the full page." }, fontSize = fontSp.sp, lineHeight = lineHeightSp)
                                Text("Reader note: $error", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                                Button(
                                    onClick = { openInCustomTab(context, item.url, dark) },
                                    shape = RoundedCornerShape(RegRadius.button),
                                    modifier = Modifier.defaultMinSize(minHeight = RegSpacing.minTouchTarget)
                                ) {
                                    Text("Open official page in browser")
                                }
                            }
                        }
                    }
                    else -> {
                        val art = article!!
                        val secs = art.sections
                        if (secs.size > 1) {
                            val longArticle = secs.size > 3
                            for ((idx, sec) in secs.withIndex()) {
                                if (sec.heading.isBlank()) {
                                    for (p in sec.paragraphs) {
                                        Text(p, fontSize = fontSp.sp, lineHeight = lineHeightSp, color = colors.onSurface)
                                    }
                                } else {
                                    var expanded by remember(item.id, idx) { mutableStateOf(!longArticle || idx < 2) }
                                    Surface(
                                        color = colors.surface,
                                        shape = RoundedCornerShape(RegRadius.card),
                                        border = regBorder(),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column {
                                            Row(
                                                Modifier
                                                    .fillMaxWidth()
                                                    .defaultMinSize(minHeight = RegSpacing.minTouchTarget)
                                                    .clickable { expanded = !expanded }
                                                    .padding(horizontal = RegSpacing.md, vertical = RegSpacing.sm),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    sec.heading,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    color = colors.onSurface,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Icon(
                                                    if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                                    contentDescription = if (expanded) "Collapse section" else "Expand section",
                                                    tint = colors.onSurfaceVariant
                                                )
                                            }
                                            if (expanded) {
                                                HorizontalDivider(thickness = 1.dp, color = sem.border)
                                                Column(
                                                    Modifier.padding(RegSpacing.md),
                                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                                ) {
                                                    for (p in sec.paragraphs) {
                                                        Text(p, fontSize = fontSp.sp, lineHeight = lineHeightSp, color = colors.onSurface)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            for (p in art.paragraphs) {
                                Text(p, fontSize = fontSp.sp, lineHeight = lineHeightSp, color = colors.onSurface)
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = { openInCustomTab(context, item.url, dark) },
                    shape = RoundedCornerShape(RegRadius.button),
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = RegSpacing.minTouchTarget)
                ) {
                    Text("Open official source in Chrome Custom Tab")
                }

                // Private per-user note (cloud-synced)
                if (currentUid.isNotBlank()) {
                    var noteDraft by remember(item.id, privateNote) { mutableStateOf(privateNote) }
                    Surface(
                        color = colors.surface,
                        shape = RoundedCornerShape(RegRadius.card),
                        border = regBorder(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(RegSpacing.md), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("My private note (synced)", style = MaterialTheme.typography.titleMedium)
                            OutlinedTextField(
                                value = noteDraft, onValueChange = { noteDraft = it },
                                placeholder = { Text("Add a private note for yourself…") },
                                maxLines = 4, shape = RoundedCornerShape(RegRadius.card), modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedButton(
                                shape = RoundedCornerShape(RegRadius.button),
                                onClick = {
                                    onSavePrivateNote(noteDraft)
                                    Toast.makeText(context, "Private note saved", Toast.LENGTH_SHORT).show()
                                }
                            ) { Text("Save private note") }
                        }
                    }

                    // Shared team notes
                    TeamNotesSection(
                        itemId = item.id,
                        currentUid = currentUid,
                        currentName = currentName,
                        canPost = canPostNotes,
                        isAdmin = isAdmin,
                        onCommentPosted = onCommentPosted,
                    )
                }
                Spacer(Modifier.height(RegSpacing.xl))
            }
        }
    }

    activeTerm?.let { gt ->
        AlertDialog(
            onDismissRequest = { activeTerm = null },
            title = { Text("${gt.term} — ${gt.fullName}", style = MaterialTheme.typography.titleMedium) },
            text = { Text(gt.definition, style = MaterialTheme.typography.bodyMedium) },
            confirmButton = { TextButton(onClick = { activeTerm = null }) { Text("Close") } }
        )
    }
}

@Composable
fun ImpactChecklistDialog(
    item: NewsItem,
    existing: ImpactChecklist?,
    onSave: (ImpactChecklist) -> Unit,
    onDismiss: () -> Unit,
) {
    var applies by remember { mutableStateOf(existing?.appliesToUs ?: "Unreviewed") }
    var cc by remember { mutableStateOf(existing?.changeControlNeeded ?: false) }
    var sub by remember { mutableStateOf(existing?.submissionNeeded ?: false) }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Impact checklist", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(RegSpacing.sm)) {
                Text(item.title, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Applies to our portfolio?", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (opt in listOf("Yes", "No", "Unreviewed")) {
                        FilterChip(
                            selected = applies == opt,
                            onClick = { applies = opt },
                            label = { Text(opt, style = MaterialTheme.typography.labelMedium) },
                            shape = RoundedCornerShape(RegRadius.chip)
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { cc = !cc }) {
                    Checkbox(checked = cc, onCheckedChange = { cc = it })
                    Text("Change control needed", style = MaterialTheme.typography.bodyMedium)
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { sub = !sub }) {
                    Checkbox(checked = sub, onCheckedChange = { sub = it })
                    Text("Regulatory submission needed", style = MaterialTheme.typography.bodyMedium)
                }
                OutlinedTextField(
                    value = notes, onValueChange = { notes = it },
                    label = { Text("Notes / affected products") },
                    shape = RoundedCornerShape(RegRadius.card),
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(ImpactChecklist(item.id, item.title, item.agency, item.url, applies, cc, sub, notes.trim()))
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun GuidancesTab(
    listState: LazyListState,
    guidances: List<GuidanceItem>,
    onSetReminder: (GuidanceItem, Long) -> Unit,
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val sem = LocalRegColors.current
    val dark = LocalIsDarkTheme.current
    var agencyFilter by remember { mutableStateOf<String?>(null) }
    var statusFilter by remember { mutableStateOf<String?>(null) }
    var reminderTarget by remember { mutableStateOf<GuidanceItem?>(null) }

    val filtered = remember(guidances, agencyFilter, statusFilter) {
        guidances.filter {
            (agencyFilter == null || it.agency == agencyFilter) &&
                (statusFilter == null || it.status.equals(statusFilter, true))
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = RegSpacing.lg, vertical = RegSpacing.xs),
            horizontalArrangement = Arrangement.spacedBy(RegSpacing.sm)
        ) {
            FilterChip(selected = agencyFilter == null, onClick = { agencyFilter = null }, label = { Text("All") }, shape = RoundedCornerShape(RegRadius.chip))
            for (ag in Feeds.AGENCIES) {
                FilterChip(selected = agencyFilter == ag, onClick = { agencyFilter = if (agencyFilter == ag) null else ag }, label = { Text(ag) }, shape = RoundedCornerShape(RegRadius.chip))
            }
        }
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = RegSpacing.lg, vertical = RegSpacing.xs),
            horizontalArrangement = Arrangement.spacedBy(RegSpacing.sm)
        ) {
            for (st in listOf(null to "All status", "Draft" to "Draft", "Final" to "Final")) {
                FilterChip(selected = statusFilter == st.first, onClick = { statusFilter = st.first }, label = { Text(st.second) }, shape = RoundedCornerShape(RegRadius.chip))
            }
        }
        if (filtered.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Text("No guidances match your filter.", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = RegSpacing.lg, vertical = RegSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(RegSpacing.sm)
            ) {
                items(filtered, key = { it.id }, contentType = { "guidance_card" }) { g ->
                    Surface(
                        color = colors.surface,
                        shape = RoundedCornerShape(RegRadius.card),
                        border = regBorder(),
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(RegRadius.card)).clickable { openInCustomTab(context, g.url, dark) }
                    ) {
                        Column(Modifier.padding(RegSpacing.md), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                AgencyBadge(g.agency)
                                val (bg, fg) = when (g.status) {
                                    "Final" -> sem.positiveContainer to sem.positive
                                    "Draft" -> sem.importantContainer to sem.important
                                    else -> sem.infoContainer to sem.info
                                }
                                Box(Modifier.clip(RoundedCornerShape(RegRadius.chip)).background(bg).padding(horizontal = 6.dp, vertical = 2.dp)) {
                                    Text(g.status, style = MaterialTheme.typography.labelSmall, color = fg)
                                }
                                Spacer(Modifier.weight(1f))
                                IconButton(onClick = { reminderTarget = g }, modifier = Modifier.size(RegSpacing.minTouchTarget)) {
                                    Icon(Icons.Default.Notifications, contentDescription = "Set deadline reminder", modifier = Modifier.size(18.dp), tint = colors.onSurfaceVariant)
                                }
                            }
                            Text(g.title, style = MaterialTheme.typography.titleMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                            Text(
                                "Issued: ${Feeds.formatIst(g.issueDateMillis)}" +
                                    if (g.commentDeadlineMillis > 0L) " · Comments due: ${Feeds.formatIst(g.commentDeadlineMillis)}"
                                    else " · Check source for comment deadline",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    reminderTarget?.let { g ->
        var dateText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { reminderTarget = null },
            title = { Text("Set comment deadline reminder") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(g.title, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    OutlinedTextField(
                        value = dateText, onValueChange = { dateText = it },
                        label = { Text("Date (YYYY-MM-DD)") }, placeholder = { Text("2027-02-15") },
                        singleLine = true, shape = RoundedCornerShape(RegRadius.card), modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val ms = Feeds.parseDate(dateText.trim())
                    if (ms > 0L) {
                        onSetReminder(g, ms)
                        reminderTarget = null
                    } else Toast.makeText(context, "Use YYYY-MM-DD format", Toast.LENGTH_SHORT).show()
                }) { Text("Save reminder") }
            },
            dismissButton = { TextButton(onClick = { reminderTarget = null }) { Text("Cancel") } }
        )
    }
}

@Composable
fun CalendarTab(
    listState: LazyListState,
    officialEvents: List<CalendarEvent>,
    reminders: List<CalendarEvent>,
    onAddReminder: (String, String, Long) -> Unit,
    onDeleteReminder: (CalendarEvent) -> Unit,
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val sem = LocalRegColors.current
    val dark = LocalIsDarkTheme.current
    var showAdd by remember { mutableStateOf(false) }

    val all = remember(officialEvents, reminders) {
        (officialEvents + reminders).sortedBy { it.dateMillis }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = RegSpacing.lg, vertical = RegSpacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Official agency events & your reminders",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            FilledTonalButton(onClick = { showAdd = true }, shape = RoundedCornerShape(RegRadius.button)) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Reminder")
            }
        }
        if (all.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Text("No upcoming events loaded yet. Pull to refresh Feed or add a reminder.", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = RegSpacing.lg, vertical = RegSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(RegSpacing.sm)
            ) {
                items(all, key = { it.id }, contentType = { "calendar_event" }) { ev ->
                    Surface(
                        color = colors.surface,
                        shape = RoundedCornerShape(RegRadius.card),
                        border = regBorder(),
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(RegRadius.card)).clickable {
                            if (ev.url.isNotBlank()) openInCustomTab(context, ev.url, dark)
                        }
                    ) {
                        Row(Modifier.padding(RegSpacing.md), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    AgencyBadge(ev.agency)
                                    Text(
                                        "${Feeds.formatIst(ev.dateMillis)} · ${ev.type}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (ev.isReminder) sem.important else sem.accent
                                    )
                                }
                                Text(ev.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            if (ev.isReminder) {
                                IconButton(onClick = { onDeleteReminder(ev) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete reminder")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAdd) {
        var title by remember { mutableStateOf("") }
        var agency by remember { mutableStateOf("FDA") }
        var dateText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("Add regulatory reminder") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title (e.g. CBE-30 filing)") }, singleLine = true, shape = RoundedCornerShape(RegRadius.card))
                    OutlinedTextField(value = dateText, onValueChange = { dateText = it }, label = { Text("Date (YYYY-MM-DD)") }, placeholder = { Text("2027-01-30") }, singleLine = true, shape = RoundedCornerShape(RegRadius.card))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (ag in Feeds.AGENCIES) {
                            FilterChip(selected = agency == ag, onClick = { agency = ag }, label = { Text(ag, style = MaterialTheme.typography.labelSmall) }, shape = RoundedCornerShape(RegRadius.chip))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val ms = Feeds.parseDate(dateText.trim())
                    if (title.isNotBlank() && ms > 0L) {
                        onAddReminder(title.trim(), agency, ms)
                        showAdd = false
                    } else Toast.makeText(context, "Enter title and YYYY-MM-DD date", Toast.LENGTH_SHORT).show()
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text("Cancel") } }
        )
    }
}

@Composable
fun SavedSection(
    savedItems: List<NewsItem>,
    checklists: Map<String, ImpactChecklist>,
    onOpenItem: (NewsItem) -> Unit,
    onOpenChecklist: (NewsItem) -> Unit,
    onUnsave: (NewsItem) -> Unit,
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val sem = LocalRegColors.current
    Column(Modifier.fillMaxSize()) {
        if (checklists.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = RegSpacing.lg, vertical = RegSpacing.xs), verticalAlignment = Alignment.CenterVertically) {
                Text("${checklists.size} impact checklist(s)", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, modifier = Modifier.weight(1f))
                OutlinedButton(onClick = { shareChecklistsCsv(context, checklists.values) }, shape = RoundedCornerShape(RegRadius.button)) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Export CSV")
                }
            }
        }
        if (savedItems.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Text("Swipe right on any update in Feed, or tap Bookmark, to save it here.", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = RegSpacing.lg, vertical = RegSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(RegSpacing.sm)
            ) {
                items(savedItems, key = { it.id }, contentType = { "saved_card" }) { item ->
                    val cl = checklists[item.id]
                    Surface(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(RegRadius.card)).clickable { onOpenItem(item) },
                        color = colors.surface,
                        shape = RoundedCornerShape(RegRadius.card),
                        border = regBorder()
                    ) {
                        Column(Modifier.padding(RegSpacing.md), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                AgencyBadge(item.agency)
                                PriorityBadge(item.priority)
                                Text(item.category, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                IconButton(onClick = { onOpenChecklist(item) }, modifier = Modifier.size(RegSpacing.minTouchTarget)) {
                                    Icon(Icons.Default.Edit, contentDescription = "Impact checklist", modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { onUnsave(item) }, modifier = Modifier.size(RegSpacing.minTouchTarget)) {
                                    Icon(Icons.Default.Delete, contentDescription = "Remove saved", modifier = Modifier.size(18.dp))
                                }
                            }
                            Text(item.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            if (cl != null) {
                                Text(
                                    "Checklist: Applies=${cl.appliesToUs}" +
                                        (if (cl.changeControlNeeded) " · Change control" else "") +
                                        (if (cl.submissionNeeded) " · Submission" else ""),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = sem.accent
                                )
                            }
                            Text("${item.source} · ${Feeds.formatIst(item.publishedMillis)}", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

