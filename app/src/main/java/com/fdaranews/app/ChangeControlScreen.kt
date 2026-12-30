package com.fdaranews.app

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.util.UUID

private enum class CcView {
    LIST,
    INTAKE,
    RESULT,
    ABOUT_RULES,
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ChangeControlScreen(
    feedItems: List<NewsItem> = emptyList(),
    guidances: List<GuidanceItem> = emptyList(),
    initialAssessmentId: String? = null,
    initialLinkedItem: NewsItem? = null,
    onOpenLinkedItem: (NewsItem) -> Unit = {},
    onBack: () -> Unit,
    /** Incremented by the host each time it asks the tab to (re)open the hub or a specific assessment. */
    openRequest: Int = 0,
    /** True when hosted as the bottom-nav Change tab: the hub has no back arrow and back falls through to the host. */
    embeddedInTab: Boolean = false,
    listState: LazyListState = rememberLazyListState(),
) {
    val context = LocalContext.current
    val dark = LocalIsDarkTheme.current
    val pack = remember { ChangeControlEngine.loadFromAssets(context) }

    var assessments by remember { mutableStateOf(ChangeControlStore.loadAll(context)) }
    var view by remember {
        mutableStateOf(
            when {
                initialAssessmentId != null && assessments.any { it.id == initialAssessmentId } -> CcView.RESULT
                initialLinkedItem != null -> CcView.INTAKE
                else -> CcView.LIST
            }
        )
    }
    var activeAssessmentId by remember { mutableStateOf(initialAssessmentId) }
    var editingAssessmentId by remember { mutableStateOf<String?>(null) }

    // Host navigation requests (deep link regpulse://change[/<id>], Home shortcut, More > Tools).
    var handledOpenRequest by remember { mutableStateOf(openRequest) }
    LaunchedEffect(openRequest) {
        if (openRequest != handledOpenRequest) {
            handledOpenRequest = openRequest
            assessments = ChangeControlStore.loadAll(context)
            val id = initialAssessmentId
            if (id != null && assessments.any { it.id == id }) {
                activeAssessmentId = id
                view = CcView.RESULT
            } else {
                activeAssessmentId = null
                view = CcView.LIST
            }
        }
    }

    // Intake draft state
    var intakeStep by remember { mutableStateOf(0) }
    var productName by remember { mutableStateOf("") }
    var trackWiseRef by remember { mutableStateOf("") }
    var dosageForm by remember { mutableStateOf(CcDosageForm.IR_ORAL_SOLID) }
    var selectedMarkets by remember { mutableStateOf(setOf(CcMarket.US, CcMarket.EU, CcMarket.CA)) }
    var multipleRelated by remember { mutableStateOf(false) }
    var changeTypeId by remember { mutableStateOf(pack.changeTypes.first().id) }
    var changeTypeQuery by remember { mutableStateOf("") }
    var presentState by remember { mutableStateOf("") }
    var proposedState by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var answers by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var linkedRefs by remember {
        mutableStateOf(
            if (initialLinkedItem != null) {
                listOf(CcLinkedReference(initialLinkedItem.id, initialLinkedItem.title, initialLinkedItem.agency, initialLinkedItem.url))
            } else emptyList()
        )
    }

    fun startNewIntake() {
        editingAssessmentId = null
        intakeStep = 0
        productName = ""
        trackWiseRef = ""
        dosageForm = CcDosageForm.IR_ORAL_SOLID
        selectedMarkets = setOf(CcMarket.US, CcMarket.EU, CcMarket.CA)
        multipleRelated = false
        changeTypeId = pack.changeTypes.first().id
        changeTypeQuery = ""
        presentState = ""
        proposedState = ""
        description = ""
        answers = emptyMap()
        linkedRefs = emptyList()
        view = CcView.INTAKE
    }

    fun loadIntoIntake(a: CcSavedAssessment) {
        editingAssessmentId = a.id
        intakeStep = 0
        productName = a.input.productName
        trackWiseRef = a.input.trackWiseRef
        dosageForm = a.input.dosageForm
        selectedMarkets = a.input.markets.toSet().ifEmpty { setOf(CcMarket.US, CcMarket.EU, CcMarket.CA) }
        multipleRelated = a.input.multipleRelatedChanges
        changeTypeId = a.input.changeTypeId
        changeTypeQuery = ""
        presentState = a.input.presentState
        proposedState = a.input.proposedState
        description = a.input.description
        answers = a.input.answers
        linkedRefs = a.linkedReferences
        view = CcView.INTAKE
    }

    fun runAndSaveAssessment() {
        val orderedMarkets = CcMarket.entries.filter { it in selectedMarkets }
            .ifEmpty { listOf(CcMarket.US, CcMarket.EU, CcMarket.CA) }
        val input = CcIntakeInput(
            productName = productName.trim().ifBlank { "Untitled Product" },
            trackWiseRef = trackWiseRef.trim(),
            dosageForm = dosageForm,
            markets = orderedMarkets,
            changeTypeId = changeTypeId,
            presentState = presentState.trim(),
            proposedState = proposedState.trim(),
            description = description.trim(),
            answers = answers,
            multipleRelatedChanges = multipleRelated,
        )
        val outcomes = ChangeControlEngine.evaluate(pack, input)
        val existing = editingAssessmentId?.let { id -> assessments.firstOrNull { it.id == id } }
        val now = System.currentTimeMillis()
        val saved = CcSavedAssessment(
            id = existing?.id ?: UUID.randomUUID().toString(),
            createdAtMillis = existing?.createdAtMillis ?: now,
            updatedAtMillis = now,
            status = existing?.status ?: CcAssessmentStatus.DRAFT,
            rulePackVersion = pack.packVersion,
            rulePackVerifiedDate = pack.lastVerifiedDate,
            input = input,
            outcomes = outcomes,
            checkedDocKeys = existing?.checkedDocKeys ?: emptySet(),
            linkedReferences = linkedRefs,
        )
        assessments = ChangeControlStore.upsert(context, saved)
        activeAssessmentId = saved.id
        editingAssessmentId = null
        view = CcView.RESULT
    }

    val activeAssessment = remember(assessments, activeAssessmentId) {
        assessments.firstOrNull { it.id == activeAssessmentId }
    }

    BackHandler(enabled = !(embeddedInTab && view == CcView.LIST)) {
        when (view) {
            CcView.LIST -> onBack()
            CcView.INTAKE -> if (intakeStep > 0) intakeStep-- else view = CcView.LIST
            CcView.RESULT -> view = CcView.LIST
            CcView.ABOUT_RULES -> view = if (activeAssessment != null) CcView.RESULT else CcView.LIST
        }
    }

    when (view) {
        CcView.LIST -> CcSavedListView(
            pack = pack,
            assessments = assessments,
            onBack = onBack,
            showBack = !embeddedInTab,
            listState = listState,
            onNew = { startNewIntake() },
            onOpen = { a -> activeAssessmentId = a.id; view = CcView.RESULT },
            onDuplicate = { a ->
                val copy = ChangeControlStore.duplicate(context, a)
                assessments = ChangeControlStore.loadAll(context)
                activeAssessmentId = copy.id
                Toast.makeText(context, "Duplicated assessment as Draft", Toast.LENGTH_SHORT).show()
                view = CcView.RESULT
            },
            onDelete = { a ->
                assessments = ChangeControlStore.delete(context, a.id)
                Toast.makeText(context, "Assessment deleted", Toast.LENGTH_SHORT).show()
            },
            onAboutRules = { view = CcView.ABOUT_RULES },
        )

        CcView.INTAKE -> CcIntakeWizardView(
            pack = pack,
            step = intakeStep,
            onStepChange = { intakeStep = it },
            productName = productName,
            onProductName = { productName = it },
            trackWiseRef = trackWiseRef,
            onTrackWiseRef = { trackWiseRef = it },
            dosageForm = dosageForm,
            onDosageForm = { dosageForm = it },
            selectedMarkets = selectedMarkets,
            onToggleMarket = { m ->
                selectedMarkets = if (m in selectedMarkets && selectedMarkets.size > 1) selectedMarkets - m else selectedMarkets + m
            },
            multipleRelated = multipleRelated,
            onMultipleRelated = { multipleRelated = it },
            changeTypeId = changeTypeId,
            onChangeTypeId = { newId ->
                if (newId != changeTypeId) {
                    changeTypeId = newId
                    answers = emptyMap()
                }
            },
            changeTypeQuery = changeTypeQuery,
            onChangeTypeQuery = { changeTypeQuery = it },
            presentState = presentState,
            onPresentState = { presentState = it },
            proposedState = proposedState,
            onProposedState = { proposedState = it },
            description = description,
            onDescription = { description = it },
            answers = answers,
            onAnswer = { qId, value -> answers = answers + (qId to value) },
            linkedRefs = linkedRefs,
            onToggleRef = { ref ->
                linkedRefs = if (linkedRefs.any { it.itemId == ref.itemId }) {
                    linkedRefs.filterNot { it.itemId == ref.itemId }
                } else linkedRefs + ref
            },
            feedItems = feedItems,
            guidances = guidances,
            onCancel = { view = CcView.LIST },
            onRun = { runAndSaveAssessment() },
        )

        CcView.RESULT -> {
            if (activeAssessment == null) {
                view = CcView.LIST
            } else {
                CcResultView(
                    pack = pack,
                    assessment = activeAssessment,
                    dark = dark,
                    feedItems = feedItems,
                    guidances = guidances,
                    onBack = { view = CcView.LIST },
                    onEdit = { loadIntoIntake(activeAssessment) },
                    onDuplicate = {
                        val copy = ChangeControlStore.duplicate(context, activeAssessment)
                        assessments = ChangeControlStore.loadAll(context)
                        activeAssessmentId = copy.id
                        Toast.makeText(context, "Duplicated as Draft", Toast.LENGTH_SHORT).show()
                    },
                    onUpdateAssessment = { updated ->
                        assessments = ChangeControlStore.upsert(context, updated)
                    },
                    onOpenLinkedItem = onOpenLinkedItem,
                    onAboutRules = { view = CcView.ABOUT_RULES },
                )
            }
        }

        CcView.ABOUT_RULES -> CcAboutRulesView(
            pack = pack,
            dark = dark,
            onBack = { view = if (activeAssessment != null) CcView.RESULT else CcView.LIST },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CcSavedListView(
    pack: CcRulePack,
    assessments: List<CcSavedAssessment>,
    onBack: () -> Unit,
    showBack: Boolean = true,
    listState: LazyListState = rememberLazyListState(),
    onNew: () -> Unit,
    onOpen: (CcSavedAssessment) -> Unit,
    onDuplicate: (CcSavedAssessment) -> Unit,
    onDelete: (CcSavedAssessment) -> Unit,
    onAboutRules: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val sem = LocalRegColors.current
    var query by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf<CcAssessmentStatus?>(null) }
    var confirmDelete by remember { mutableStateOf<CcSavedAssessment?>(null) }

    val filtered = remember(assessments, query, statusFilter) {
        ChangeControlStore.search(assessments, query, statusFilter)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Change Control", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    if (showBack) {
                        IconButton(onClick = onBack, modifier = Modifier.size(RegSpacing.minTouchTarget)) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                },
                actions = {
                    TextButton(onClick = onAboutRules, modifier = Modifier.heightIn(min = RegSpacing.minTouchTarget)) {
                        Icon(Icons.Default.Info, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Rules", style = MaterialTheme.typography.labelLarge)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.background),
            )
        },
        containerColor = colors.background,
    ) { innerPadding ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(horizontal = RegSpacing.lg, vertical = RegSpacing.md),
            verticalArrangement = Arrangement.spacedBy(RegSpacing.md),
        ) {
            item(key = "hdr_meta") {
                Column(verticalArrangement = Arrangement.spacedBy(RegSpacing.sm)) {
                    Surface(
                        color = sem.accentContainer,
                        shape = RoundedCornerShape(RegRadius.chip),
                        modifier = Modifier.clickable(onClick = onAboutRules),
                    ) {
                        Row(
                            Modifier.padding(horizontal = RegSpacing.md, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                "Rules v${pack.packVersion} · Verified ${pack.lastVerifiedDate} · US / EU (2026) / CA",
                                style = MaterialTheme.typography.labelSmall,
                                color = sem.accent,
                            )
                        }
                    }
                    Button(
                        onClick = onNew,
                        shape = RoundedCornerShape(RegRadius.button),
                        modifier = Modifier.fillMaxWidth().heightIn(min = RegSpacing.minTouchTarget),
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("New assessment", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            if (assessments.isNotEmpty()) {
                item(key = "search_filter") {
                    Column(verticalArrangement = Arrangement.spacedBy(RegSpacing.sm)) {
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            placeholder = { Text("Search product, TrackWise ref, clause…") },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            trailingIcon = {
                                if (query.isNotEmpty()) {
                                    IconButton(onClick = { query = "" }) {
                                        Icon(Icons.Default.Close, contentDescription = "Clear")
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(RegRadius.card),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(RegSpacing.sm)) {
                            FilterChip(
                                selected = statusFilter == null,
                                onClick = { statusFilter = null },
                                label = { Text("All (${assessments.size})") },
                            )
                            FilterChip(
                                selected = statusFilter == CcAssessmentStatus.DRAFT,
                                onClick = { statusFilter = CcAssessmentStatus.DRAFT },
                                label = { Text("Draft") },
                            )
                            FilterChip(
                                selected = statusFilter == CcAssessmentStatus.FINAL,
                                onClick = { statusFilter = CcAssessmentStatus.FINAL },
                                label = { Text("Final") },
                            )
                        }
                    }
                }
            }

            if (filtered.isEmpty()) {
                item(key = "empty") {
                    RegEmptyState(
                        title = if (assessments.isEmpty()) "No change control assessments yet" else "No matching assessments",
                        message = if (assessments.isEmpty()) {
                            "Classify post-approval CMC changes across US FDA, EU (2026 C/2025/5045), and Health Canada offline, with exact clause citations and TrackWise PDF/CSV export."
                        } else {
                            "Try a different search term or clear the Draft/Final filter."
                        },
                        actionLabel = if (assessments.isEmpty()) "Start first assessment" else null,
                        onAction = if (assessments.isEmpty()) onNew else null,
                    )
                }
            } else {
                items(filtered, key = { it.id }, contentType = { "cc_assessment" }) { a ->
                    val ctTitle = pack.changeTypeById(a.input.changeTypeId)?.shortTitle ?: a.input.changeTypeId
                    Surface(
                        color = colors.surface,
                        shape = RoundedCornerShape(RegRadius.card),
                        border = regBorder(),
                        modifier = Modifier.fillMaxWidth().clickable { onOpen(a) },
                    ) {
                        Column(
                            Modifier.padding(RegSpacing.md),
                            verticalArrangement = Arrangement.spacedBy(RegSpacing.sm),
                        ) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    a.input.productName.ifBlank { "Untitled Product" },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Spacer(Modifier.width(RegSpacing.sm))
                                StatusPill(a.status)
                            }
                            Text(
                                buildString {
                                    append(ctTitle)
                                    if (a.input.trackWiseRef.isNotBlank()) append(" · ${a.input.trackWiseRef}")
                                    append(" · ${Feeds.formatIst(a.updatedAtMillis)}")
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                for (o in a.outcomes) {
                                    SeverityCategoryChip(
                                        label = "${o.market.code}: ${shortCategory(o.filingCategory)}",
                                        severity = o.severity,
                                    )
                                }
                            }
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                TextButton(onClick = { onDuplicate(a) }) {
                                    Text("Duplicate", style = MaterialTheme.typography.labelMedium)
                                }
                                TextButton(onClick = { confirmDelete = a }) {
                                    Text("Delete", style = MaterialTheme.typography.labelMedium, color = sem.critical)
                                }
                            }
                        }
                    }
                }
            }

            item(key = "privacy_footer") {
                Text(
                    "Stored locally on this device only (never synced to cloud). Signing out of RegPulse clears local data — export PDF/CSV for TrackWise first.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(top = RegSpacing.sm, bottom = RegSpacing.xl),
                )
            }
        }
    }

    confirmDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Delete assessment?") },
            text = { Text("Remove \"${target.input.productName}\" from this device? This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = { onDelete(target); confirmDelete = null }) {
                    Text("Delete", color = sem.critical)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = null }) { Text("Cancel") }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun CcIntakeWizardView(
    pack: CcRulePack,
    step: Int,
    onStepChange: (Int) -> Unit,
    productName: String,
    onProductName: (String) -> Unit,
    trackWiseRef: String,
    onTrackWiseRef: (String) -> Unit,
    dosageForm: CcDosageForm,
    onDosageForm: (CcDosageForm) -> Unit,
    selectedMarkets: Set<CcMarket>,
    onToggleMarket: (CcMarket) -> Unit,
    multipleRelated: Boolean,
    onMultipleRelated: (Boolean) -> Unit,
    changeTypeId: String,
    onChangeTypeId: (String) -> Unit,
    changeTypeQuery: String,
    onChangeTypeQuery: (String) -> Unit,
    presentState: String,
    onPresentState: (String) -> Unit,
    proposedState: String,
    onProposedState: (String) -> Unit,
    description: String,
    onDescription: (String) -> Unit,
    answers: Map<String, String>,
    onAnswer: (String, String) -> Unit,
    linkedRefs: List<CcLinkedReference>,
    onToggleRef: (CcLinkedReference) -> Unit,
    feedItems: List<NewsItem>,
    guidances: List<GuidanceItem>,
    onCancel: () -> Unit,
    onRun: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val sem = LocalRegColors.current
    val stepTitles = listOf("Product & Markets", "Change Type", "Condition Questions", "RegPulse References")
    val selectedChangeType = remember(pack, changeTypeId) {
        pack.changeTypeById(changeTypeId) ?: pack.changeTypes.first()
    }
    var refQuery by remember { mutableStateOf("") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(stepTitles[step], style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Step ${step + 1} of ${stepTitles.size}",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = { if (step > 0) onStepChange(step - 1) else onCancel() },
                        modifier = Modifier.size(RegSpacing.minTouchTarget),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.background),
            )
        },
        bottomBar = {
            Surface(
                color = colors.surface,
                border = regBorder(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = RegSpacing.lg, vertical = RegSpacing.md),
                    horizontalArrangement = Arrangement.spacedBy(RegSpacing.md),
                ) {
                    OutlinedButton(
                        onClick = { if (step > 0) onStepChange(step - 1) else onCancel() },
                        shape = RoundedCornerShape(RegRadius.button),
                        modifier = Modifier.weight(1f).heightIn(min = RegSpacing.minTouchTarget),
                    ) {
                        Text(if (step > 0) "Back" else "Cancel")
                    }
                    Button(
                        onClick = { if (step < stepTitles.lastIndex) onStepChange(step + 1) else onRun() },
                        shape = RoundedCornerShape(RegRadius.button),
                        modifier = Modifier.weight(1.4f).heightIn(min = RegSpacing.minTouchTarget),
                    ) {
                        Text(if (step < stepTitles.lastIndex) "Next" else "Run Assessment")
                    }
                }
            }
        },
        containerColor = colors.background,
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = RegSpacing.lg, vertical = RegSpacing.md),
            verticalArrangement = Arrangement.spacedBy(RegSpacing.md),
        ) {
            LinearProgressIndicator(
                progress = { (step + 1f) / stepTitles.size.toFloat() },
                modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                color = sem.accent,
                trackColor = colors.surfaceVariant,
            )

            when (step) {
                0 -> {
                    OutlinedTextField(
                        value = productName,
                        onValueChange = onProductName,
                        label = { Text("Product name or alias") },
                        placeholder = { Text("e.g. Metformin HCl 500 mg IR Tablets") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = trackWiseRef,
                        onValueChange = onTrackWiseRef,
                        label = { Text("TrackWise / QMS reference (optional)") },
                        placeholder = { Text("e.g. CC-2026-0412") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Text("Target Markets (multi-select)", style = MaterialTheme.typography.titleSmall, color = colors.onSurface)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(RegSpacing.sm), verticalArrangement = Arrangement.spacedBy(RegSpacing.sm)) {
                        for (m in CcMarket.entries) {
                            val selected = m in selectedMarkets
                            FilterChip(
                                selected = selected,
                                onClick = { onToggleMarket(m) },
                                label = { Text(m.label) },
                                leadingIcon = if (selected) {
                                    { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                } else null,
                                modifier = Modifier.heightIn(min = RegSpacing.minTouchTarget),
                            )
                        }
                    }

                    Text("Dosage Form", style = MaterialTheme.typography.titleSmall, color = colors.onSurface)
                    for (df in CcDosageForm.entries) {
                        val isSel = dosageForm == df
                        Surface(
                            color = if (isSel) sem.accentContainer else colors.surface,
                            shape = RoundedCornerShape(RegRadius.card),
                            border = BorderStroke(1.dp, if (isSel) sem.accent else sem.border),
                            modifier = Modifier.fillMaxWidth().clickable { onDosageForm(df) },
                        ) {
                            Row(
                                Modifier.padding(horizontal = RegSpacing.md, vertical = RegSpacing.md),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(RegSpacing.sm),
                            ) {
                                RadioButton(selected = isSel, onClick = { onDosageForm(df) })
                                Column(Modifier.weight(1f)) {
                                    Text(df.label, style = MaterialTheme.typography.bodyMedium, color = colors.onSurface)
                                    Text(
                                        if (df.inValidatedScope) "Validated oral solid rule scope" else "Outside validated scope — flags RA judgement",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (df.inValidatedScope) sem.accent else sem.important,
                                    )
                                }
                            }
                        }
                    }

                    if (!dosageForm.inValidatedScope) {
                        Surface(
                            color = sem.importantContainer,
                            shape = RoundedCornerShape(RegRadius.card),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(Modifier.padding(RegSpacing.md), horizontalArrangement = Arrangement.spacedBy(RegSpacing.sm)) {
                                Icon(Icons.Default.Warning, contentDescription = null, tint = sem.important)
                                Text(
                                    "Outside validated scope; RA judgement required. You can still document and export this assessment, and every market will be flagged for manual RA classification.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = sem.important,
                                )
                            }
                        }
                    }

                    Surface(
                        color = colors.surface,
                        shape = RoundedCornerShape(RegRadius.card),
                        border = regBorder(),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            Modifier.padding(RegSpacing.md),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("Multiple related changes?", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Combined changes usually follow the highest reporting category and require RA review.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant,
                                )
                            }
                            Switch(checked = multipleRelated, onCheckedChange = onMultipleRelated)
                        }
                    }
                }

                1 -> {
                    OutlinedTextField(
                        value = changeTypeQuery,
                        onValueChange = onChangeTypeQuery,
                        placeholder = { Text("Quick search change types (e.g. site, 10x, CEP, blister)…") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        trailingIcon = {
                            if (changeTypeQuery.isNotEmpty()) {
                                IconButton(onClick = { onChangeTypeQuery("") }) {
                                    Icon(Icons.Default.Close, contentDescription = "Clear")
                                }
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    val filteredTypes = remember(pack, changeTypeQuery) {
                        ChangeControlEngine.filterChangeTypes(pack, changeTypeQuery)
                    }
                    for (ct in filteredTypes) {
                        val sel = ct.id == changeTypeId
                        Surface(
                            color = if (sel) sem.accentContainer else colors.surface,
                            shape = RoundedCornerShape(RegRadius.card),
                            border = BorderStroke(1.dp, if (sel) sem.accent else sem.border),
                            modifier = Modifier.fillMaxWidth().clickable { onChangeTypeId(ct.id) },
                        ) {
                            Column(Modifier.padding(RegSpacing.md), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(ct.title, style = MaterialTheme.typography.titleSmall, color = colors.onSurface, modifier = Modifier.weight(1f))
                                    Text(ct.category, style = MaterialTheme.typography.labelSmall, color = sem.accent)
                                }
                                Text(ct.description, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                            }
                        }
                    }

                    HorizontalDivider(color = sem.border)
                    Text("Change Details (included in PDF/CSV export)", style = MaterialTheme.typography.titleSmall)
                    OutlinedTextField(
                        value = presentState,
                        onValueChange = onPresentState,
                        label = { Text("Present / approved state (optional)") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = proposedState,
                        onValueChange = onProposedState,
                        label = { Text("Proposed state (optional)") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = description,
                        onValueChange = onDescription,
                        label = { Text("Free-text description / context (optional)") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                2 -> {
                    Surface(
                        color = sem.accentContainer,
                        shape = RoundedCornerShape(RegRadius.card),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(RegSpacing.md), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(selectedChangeType.title, style = MaterialTheme.typography.titleSmall, color = sem.accent)
                            Text(
                                "Answer based on verified facts. Select Unknown if uncertain — the engine will flag RA judgement rather than guessing.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurface,
                            )
                        }
                    }

                    for (q in selectedChangeType.questions) {
                        val currentAns = answers[q.id].orEmpty()
                        Surface(
                            color = colors.surface,
                            shape = RoundedCornerShape(RegRadius.card),
                            border = regBorder(),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(RegSpacing.md), verticalArrangement = Arrangement.spacedBy(RegSpacing.sm)) {
                                Text(q.prompt, style = MaterialTheme.typography.titleSmall, color = colors.onSurface)
                                if (q.helpText.isNotBlank()) {
                                    Text(q.helpText, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                                }
                                if (q.type == "yes_no_unknown") {
                                    Row(horizontalArrangement = Arrangement.spacedBy(RegSpacing.sm), modifier = Modifier.fillMaxWidth()) {
                                        for ((valKey, label) in listOf("yes" to "Yes", "no" to "No", "unknown" to "Unknown")) {
                                            val sel = currentAns.equals(valKey, ignoreCase = true)
                                            FilterChip(
                                                selected = sel,
                                                onClick = { onAnswer(q.id, valKey) },
                                                label = { Text(label) },
                                                modifier = Modifier.weight(1f).heightIn(min = RegSpacing.minTouchTarget),
                                            )
                                        }
                                    }
                                } else {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        for (opt in q.options) {
                                            val sel = currentAns.equals(opt.value, ignoreCase = true)
                                            Surface(
                                                color = if (sel) sem.accentContainer else colors.background,
                                                shape = RoundedCornerShape(RegRadius.chip),
                                                border = BorderStroke(1.dp, if (sel) sem.accent else sem.border),
                                                modifier = Modifier.fillMaxWidth().clickable { onAnswer(q.id, opt.value) },
                                            ) {
                                                Row(
                                                    Modifier.padding(horizontal = RegSpacing.md, vertical = RegSpacing.sm),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(RegSpacing.sm),
                                                ) {
                                                    RadioButton(selected = sel, onClick = { onAnswer(q.id, opt.value) })
                                                    Text(opt.label, style = MaterialTheme.typography.bodyMedium, color = colors.onSurface)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                3 -> {
                    Text(
                        "Link RegPulse Feed Items or Guidances (Optional)",
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.onSurface,
                    )
                    Text(
                        "Attach relevant agency announcements or guidance updates already loaded in RegPulse as references in your exported report.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                    if (linkedRefs.isNotEmpty()) {
                        Text("Linked (${linkedRefs.size})", style = MaterialTheme.typography.labelLarge, color = sem.accent)
                        for (r in linkedRefs) {
                            Surface(
                                color = sem.accentContainer,
                                shape = RoundedCornerShape(RegRadius.chip),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    Modifier.padding(horizontal = RegSpacing.md, vertical = RegSpacing.sm),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text("[${r.agency}] ${r.title}", style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    }
                                    IconButton(onClick = { onToggleRef(r) }) {
                                        Icon(Icons.Default.Close, contentDescription = "Remove link")
                                    }
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = refQuery,
                        onValueChange = { refQuery = it },
                        placeholder = { Text("Search loaded RegPulse items & guidances…") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    val candidates = remember(feedItems, guidances, refQuery) {
                        val q = refQuery.trim().lowercase()
                        val fromFeed = feedItems.map { CcLinkedReference(it.id, it.title, it.agency, it.url) }
                        val fromGuid = guidances.map { CcLinkedReference("g_${it.url.hashCode()}", it.title, "FDA Guidance", it.url) }
                        (fromFeed + fromGuid).filter { c ->
                            q.isEmpty() || c.title.lowercase().contains(q) || c.agency.lowercase().contains(q)
                        }.take(25)
                    }

                    if (candidates.isEmpty()) {
                        Text(
                            "No loaded feed items match. You can skip this step and run the assessment now.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                    } else {
                        for (c in candidates) {
                            val isLinked = linkedRefs.any { it.itemId == c.itemId }
                            Surface(
                                color = if (isLinked) sem.accentContainer else colors.surface,
                                shape = RoundedCornerShape(RegRadius.card),
                                border = regBorder(),
                                modifier = Modifier.fillMaxWidth().clickable { onToggleRef(c) },
                            ) {
                                Row(
                                    Modifier.padding(RegSpacing.md),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(RegSpacing.sm),
                                ) {
                                    Checkbox(checked = isLinked, onCheckedChange = { onToggleRef(c) })
                                    Column(Modifier.weight(1f)) {
                                        Text(c.agency, style = MaterialTheme.typography.labelSmall, color = sem.accent)
                                        Text(c.title, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CcResultView(
    pack: CcRulePack,
    assessment: CcSavedAssessment,
    dark: Boolean,
    feedItems: List<NewsItem>,
    guidances: List<GuidanceItem>,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onUpdateAssessment: (CcSavedAssessment) -> Unit,
    onOpenLinkedItem: (NewsItem) -> Unit,
    onAboutRules: () -> Unit,
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val sem = LocalRegColors.current
    val ctTitle = pack.changeTypeById(assessment.input.changeTypeId)?.title ?: assessment.input.changeTypeId
    var overrideTarget by remember { mutableStateOf<CcMarketOutcome?>(null) }
    var overrideCat by remember { mutableStateOf("") }
    var overrideReason by remember { mutableStateOf("") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            assessment.input.productName.ifBlank { "Assessment" },
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(ctTitle, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.size(RegSpacing.minTouchTarget)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = onEdit, modifier = Modifier.size(RegSpacing.minTouchTarget)) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit")
                    }
                    IconButton(
                        onClick = { ChangeControlExport.shareText(context, assessment, ctTitle) },
                        modifier = Modifier.size(RegSpacing.minTouchTarget),
                    ) {
                        Icon(Icons.Default.Share, contentDescription = "Share")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.background),
            )
        },
        containerColor = colors.background,
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(horizontal = RegSpacing.lg, vertical = RegSpacing.md),
            verticalArrangement = Arrangement.spacedBy(RegSpacing.md),
        ) {
            // Mandatory Decision Support Banner
            item(key = "banner") {
                Surface(
                    color = sem.importantContainer,
                    shape = RoundedCornerShape(RegRadius.card),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        Modifier.padding(RegSpacing.md),
                        horizontalArrangement = Arrangement.spacedBy(RegSpacing.sm),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = sem.important, modifier = Modifier.size(18.dp))
                        Text(
                            ChangeControlEngine.DECISION_SUPPORT_BANNER,
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = sem.important,
                        )
                    }
                }
            }

            // Status + Export Actions
            item(key = "actions") {
                Column(verticalArrangement = Arrangement.spacedBy(RegSpacing.sm)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(RegSpacing.sm), verticalAlignment = Alignment.CenterVertically) {
                            StatusPill(assessment.status)
                            if (assessment.input.trackWiseRef.isNotBlank()) {
                                Text("Ref: ${assessment.input.trackWiseRef}", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                            }
                        }
                        TextButton(
                            onClick = {
                                val next = if (assessment.status == CcAssessmentStatus.DRAFT) CcAssessmentStatus.FINAL else CcAssessmentStatus.DRAFT
                                onUpdateAssessment(assessment.copy(status = next))
                            }
                        ) {
                            Text(if (assessment.status == CcAssessmentStatus.DRAFT) "Mark Final" else "Reopen Draft")
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(RegSpacing.sm), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { ChangeControlExport.exportPdfAndShare(context, assessment, ctTitle) },
                            shape = RoundedCornerShape(RegRadius.button),
                            modifier = Modifier.weight(1f).heightIn(min = RegSpacing.minTouchTarget),
                        ) {
                            Text("Export PDF", style = MaterialTheme.typography.labelLarge)
                        }
                        OutlinedButton(
                            onClick = { ChangeControlExport.exportCsvAndShare(context, assessment, ctTitle) },
                            shape = RoundedCornerShape(RegRadius.button),
                            modifier = Modifier.weight(1f).heightIn(min = RegSpacing.minTouchTarget),
                        ) {
                            Text("Export CSV", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }

            // Cross-Market Summary Table
            item(key = "cross_market_table") {
                Surface(
                    color = colors.surface,
                    shape = RoundedCornerShape(RegRadius.card),
                    border = regBorder(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(RegSpacing.md), verticalArrangement = Arrangement.spacedBy(RegSpacing.sm)) {
                        Text("Cross-Market Summary", style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
                        Text(
                            "${assessment.input.dosageForm.label}",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                        HorizontalDivider(color = sem.border)
                        for ((idx, o) in assessment.outcomes.withIndex()) {
                            if (idx > 0) HorizontalDivider(color = sem.border)
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(o.market.label, style = MaterialTheme.typography.labelLarge, color = colors.onSurface)
                                    Text(o.basis.label, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                                }
                                Spacer(Modifier.width(RegSpacing.sm))
                                SeverityCategoryChip(
                                    label = o.overrideNote?.overriddenCategory ?: shortCategory(o.filingCategory),
                                    severity = o.severity,
                                )
                            }
                        }
                    }
                }
            }

            // Per-Market Detail Cards
            items(assessment.outcomes, key = { it.market.code }) { o ->
                Surface(
                    color = colors.surface,
                    shape = RoundedCornerShape(RegRadius.card),
                    border = regBorder(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(RegSpacing.md), verticalArrangement = Arrangement.spacedBy(RegSpacing.sm)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(o.market.label, style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
                            SeverityCategoryChip(label = o.filingCategory, severity = o.severity)
                        }

                        // Confidence / basis label
                        Surface(
                            color = if (o.basis == CcBasisLabel.RULE_MATCH) sem.positiveContainer else sem.importantContainer,
                            shape = RoundedCornerShape(RegRadius.chip),
                        ) {
                            Text(
                                o.basis.label,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = if (o.basis == CcBasisLabel.RULE_MATCH) sem.positive else sem.important,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }

                        if (o.judgementReasons.isNotEmpty()) {
                            Surface(
                                color = sem.importantContainer,
                                shape = RoundedCornerShape(RegRadius.chip),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(Modifier.padding(RegSpacing.sm), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text("RA Judgement Flag", style = MaterialTheme.typography.labelMedium, color = sem.important)
                                    for (r in o.judgementReasons) {
                                        Text("• $r", style = MaterialTheme.typography.bodySmall, color = sem.important)
                                    }
                                }
                            }
                        }

                        DetailRow("Implementation timing", o.implementationTiming)
                        DetailRow("Agency review timeline", o.reviewTimeline)
                        DetailRow("Official citation", o.clause)
                        DetailRow("Rationale", o.rationale)

                        if (SafeUrls.isSafeExternalUrl(o.sourceUrl)) {
                            OutlinedButton(
                                onClick = { openInCustomTab(context, o.sourceUrl, dark) },
                                shape = RoundedCornerShape(RegRadius.button),
                                modifier = Modifier.fillMaxWidth().heightIn(min = RegSpacing.minTouchTarget),
                            ) {
                                Text("Open official source (${o.market.authority})", style = MaterialTheme.typography.labelLarge)
                            }
                        }

                        // Supporting documents & CTD checklist
                        if (o.supportingDocuments.isNotEmpty()) {
                            HorizontalDivider(color = sem.border)
                            Text("Supporting Documents & CTD Checklist", style = MaterialTheme.typography.titleSmall, color = colors.onSurface)
                            o.supportingDocuments.forEachIndexed { idx, doc ->
                                val key = ChangeControlEngine.docChecklistKey(o.market, idx)
                                val checked = key in assessment.checkedDocKeys
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            val next = if (checked) assessment.checkedDocKeys - key else assessment.checkedDocKeys + key
                                            onUpdateAssessment(assessment.copy(checkedDocKeys = next))
                                        }
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(RegSpacing.sm),
                                ) {
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = {
                                            val next = if (checked) assessment.checkedDocKeys - key else assessment.checkedDocKeys + key
                                            onUpdateAssessment(assessment.copy(checkedDocKeys = next))
                                        },
                                    )
                                    Column(Modifier.weight(1f)) {
                                        Text(doc.title, style = MaterialTheme.typography.bodySmall, color = colors.onSurface)
                                        Text(
                                            "${doc.required} · CTD ${doc.ctdSection}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (doc.required.equals("Submit", true)) sem.accent else colors.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }

                        // Override / review note
                        if (o.overrideNote != null) {
                            Surface(
                                color = colors.surfaceVariant,
                                shape = RoundedCornerShape(RegRadius.chip),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(Modifier.padding(RegSpacing.sm), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        "Local RA Override: ${o.overrideNote.overriddenCategory}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.onSurface,
                                    )
                                    Text("Reason: ${o.overrideNote.reason}", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                                    Text(
                                        "Recorded ${Feeds.formatIst(o.overrideNote.recordedAtMillis)} (local review note; not a Part 11 e-signature)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.onSurfaceVariant,
                                    )
                                }
                            }
                        }

                        TextButton(
                            onClick = {
                                overrideTarget = o
                                overrideCat = o.overrideNote?.overriddenCategory ?: o.filingCategory
                                overrideReason = o.overrideNote?.reason.orEmpty()
                            }
                        ) {
                            Text(if (o.overrideNote == null) "Record RA override / review note" else "Edit RA override note")
                        }
                    }
                }
            }

            // Linked RegPulse References
            if (assessment.linkedReferences.isNotEmpty()) {
                item(key = "linked_refs") {
                    Surface(
                        color = colors.surface,
                        shape = RoundedCornerShape(RegRadius.card),
                        border = regBorder(),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(RegSpacing.md), verticalArrangement = Arrangement.spacedBy(RegSpacing.sm)) {
                            Text("Linked RegPulse References", style = MaterialTheme.typography.titleSmall)
                            for (ref in assessment.linkedReferences) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            val match = feedItems.firstOrNull { it.id == ref.itemId }
                                            if (match != null) onOpenLinkedItem(match)
                                            else if (SafeUrls.isSafeExternalUrl(ref.url)) openInCustomTab(context, ref.url, dark)
                                        }
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(ref.agency, style = MaterialTheme.typography.labelSmall, color = sem.accent)
                                        Text(ref.title, style = MaterialTheme.typography.bodySmall, color = colors.onSurface)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Rule freshness footer
            item(key = "footer") {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(bottom = RegSpacing.xl)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(RegSpacing.md)) {
                        TextButton(onClick = onAboutRules) {
                            Text("Rules v${assessment.rulePackVersion} (verified ${assessment.rulePackVerifiedDate}) — About these rules")
                        }
                    }
                    TextButton(onClick = onDuplicate) {
                        Text("Duplicate assessment")
                    }
                }
            }
        }
    }

    overrideTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { overrideTarget = null },
            title = { Text("RA Override — ${target.market.code}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(RegSpacing.sm)) {
                    Text(
                        "Original engine classification (${target.filingCategory}) is preserved. Record your confirmed category and rationale.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    OutlinedTextField(
                        value = overrideCat,
                        onValueChange = { overrideCat = it },
                        label = { Text("Confirmed filing category") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = overrideReason,
                        onValueChange = { overrideReason = it },
                        label = { Text("Justification / reason (required)") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = overrideCat.isNotBlank() && overrideReason.isNotBlank(),
                    onClick = {
                        val updatedOutcomes = assessment.outcomes.map { m ->
                            if (m.market == target.market) {
                                m.copy(
                                    overrideNote = CcOverrideNote(
                                        overriddenCategory = overrideCat.trim(),
                                        reason = overrideReason.trim(),
                                        recordedAtMillis = System.currentTimeMillis(),
                                    )
                                )
                            } else m
                        }
                        onUpdateAssessment(assessment.copy(outcomes = updatedOutcomes))
                        overrideTarget = null
                    },
                ) { Text("Save override") }
            },
            dismissButton = {
                TextButton(onClick = { overrideTarget = null }) { Text("Cancel") }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CcAboutRulesView(
    pack: CcRulePack,
    dark: Boolean,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val sem = LocalRegColors.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("About These Rules", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.size(RegSpacing.minTouchTarget)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.background),
            )
        },
        containerColor = colors.background,
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(horizontal = RegSpacing.lg, vertical = RegSpacing.md),
            verticalArrangement = Arrangement.spacedBy(RegSpacing.md),
        ) {
            item(key = "summary") {
                Surface(
                    color = colors.surface,
                    shape = RoundedCornerShape(RegRadius.card),
                    border = regBorder(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(RegSpacing.md), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Bundled Offline Rule Pack", style = MaterialTheme.typography.titleMedium)
                        DetailRow("Version", "v${pack.packVersion}")
                        DetailRow("Last verified", pack.lastVerifiedDate)
                        DetailRow("Validated scope", pack.validatedScope)
                        DetailRow("Coverage", "${pack.changeTypes.size} CMC change types · ${pack.rules.size} deterministic rules across US, EU, and Canada")
                        DetailRow("Governance", "Decision support only — not a validated GxP system. TrackWise and RIMS remain the official records. Rules require periodic review as guidance evolves.")
                    }
                }
            }

            item(key = "sources_hdr") {
                Text("Official Regulatory Sources (${pack.sources.size})", style = MaterialTheme.typography.titleMedium)
            }

            items(pack.sources, key = { it.id }) { src ->
                Surface(
                    color = colors.surface,
                    shape = RoundedCornerShape(RegRadius.card),
                    border = regBorder(),
                    modifier = Modifier.fillMaxWidth().clickable {
                        if (SafeUrls.isSafeExternalUrl(src.url)) openInCustomTab(context, src.url, dark)
                    },
                ) {
                    Column(Modifier.padding(RegSpacing.md), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Surface(color = sem.accentContainer, shape = RoundedCornerShape(6.dp)) {
                                Text(
                                    src.market,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = sem.accent,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                            Text(src.authority, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                        }
                        Text(src.title, style = MaterialTheme.typography.titleSmall, color = colors.onSurface)
                        Text(
                            "Version: ${src.version} · Effective: ${src.effectiveDate} · Verified: ${src.lastVerifiedDate}",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                        Text(
                            "Open official link",
                            style = MaterialTheme.typography.labelMedium,
                            color = sem.accent,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodySmall, color = colors.onSurface)
    }
}

@Composable
private fun StatusPill(status: CcAssessmentStatus) {
    val sem = LocalRegColors.current
    val bg = if (status == CcAssessmentStatus.FINAL) sem.positiveContainer else MaterialTheme.colorScheme.surfaceVariant
    val fg = if (status == CcAssessmentStatus.FINAL) sem.positive else MaterialTheme.colorScheme.onSurfaceVariant
    Surface(color = bg, shape = RoundedCornerShape(RegRadius.chip)) {
        Text(
            status.label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = fg,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

@Composable
private fun SeverityCategoryChip(label: String, severity: CcSeverity) {
    val sem = LocalRegColors.current
    val (bg, fg) = when (severity) {
        CcSeverity.MAJOR -> sem.criticalContainer to sem.critical
        CcSeverity.MODERATE, CcSeverity.JUDGEMENT -> sem.importantContainer to sem.important
        CcSeverity.MINOR -> sem.accentContainer to sem.accent
        CcSeverity.RECORD -> sem.positiveContainer to sem.positive
    }
    Surface(color = bg, shape = RoundedCornerShape(RegRadius.chip)) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

private fun shortCategory(cat: String): String = when {
    cat.startsWith("Prior Approval") -> "PAS"
    cat.startsWith("CBE-30") -> "CBE-30"
    cat.startsWith("CBE-0") -> "CBE-0"
    cat.startsWith("Annual Report") -> "Annual Report"
    cat.startsWith("Level I") -> "Level I"
    cat.startsWith("Level III") -> "Level III"
    cat.startsWith("Level IV") -> "Level IV"
    cat.startsWith("Requires RA") -> "RA Judgement"
    cat.startsWith("Submit with") -> "With CMC Filing"
    else -> cat.take(22)
}
