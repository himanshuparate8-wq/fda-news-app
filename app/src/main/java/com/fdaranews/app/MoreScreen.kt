package com.fdaranews.app

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class MorePage(val title: String) {
    HOME("More"),
    SAVED("Saved updates"),
    CHECKLISTS("Impact checklists"),
    WATCHLIST("Watchlist"),
    GLOSSARY("RA Glossary"),
    AGENCIES_TOPICS("Agencies & topics"),
    NOTIFICATIONS("Notifications"),
    APPEARANCE("Appearance"),
    SECURITY("Security"),
    DATA("Data & storage"),
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RestructuredMoreTab(
    initialSection: String = "",
    savedItems: List<NewsItem>,
    watchlist: List<String>,
    followedTopics: Set<String>,
    checklists: Map<String, ImpactChecklist>,
    digestUrl: String,
    themeMode: ThemeMode,
    onChangeThemeMode: (ThemeMode) -> Unit,
    onOpenSavedItem: (NewsItem) -> Unit,
    onOpenChecklist: (NewsItem) -> Unit,
    onUnsave: (NewsItem) -> Unit,
    onUpdateWatchlist: (List<String>) -> Unit,
    onToggleTopic: (String) -> Unit,
    onSaveDigestUrl: (String) -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onRefreshNow: () -> Unit,
    onRerunOnboarding: () -> Unit,
    accountName: String,
    accountEmail: String,
    userRole: String,
    isAdmin: Boolean,
    pendingCount: Int,
    onOpenAccount: () -> Unit,
    onOpenAdminUsers: () -> Unit,
    onOpenAdminCodes: () -> Unit,
    onOpenUsageInsights: () -> Unit,
    onOpenWeeklyReport: () -> Unit,
    onOpenMarketLibrary: () -> Unit,
    onOpenAssistant: () -> Unit = {},
    onOpenCompare: () -> Unit = {},
    onOpenChangeControl: () -> Unit = {},
    onOpenCalendar: () -> Unit = {},
    onCheckForUpdates: () -> Unit,
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val sem = LocalRegColors.current
    val scope = rememberCoroutineScope()

    var page by remember(initialSection) {
        mutableStateOf(
            when (initialSection) {
                "Saved" -> MorePage.SAVED
                "Checklists" -> MorePage.CHECKLISTS
                "Watchlist" -> MorePage.WATCHLIST
                "Glossary" -> MorePage.GLOSSARY
                "Topics" -> MorePage.AGENCIES_TOPICS
                "Settings" -> MorePage.HOME
                else -> MorePage.HOME
            }
        )
    }

    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showSourcesDialog by remember { mutableStateOf(false) }
    var showLicensesDialog by remember { mutableStateOf(false) }
    var adminSignupAlerts by remember { mutableStateOf(CriticalAlertPrefs.isAdminSignupAlertsEnabled(context)) }

    if (page != MorePage.HOME) {
        BackHandler { page = MorePage.HOME }
    }

    when (page) {
        MorePage.HOME -> {
            val offlineStats = remember(savedItems.size) { OfflineArticleCache.forContext(context).stats() }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = RegSpacing.lg, vertical = RegSpacing.md),
                verticalArrangement = Arrangement.spacedBy(RegSpacing.md)
            ) {
                // 1) Account card at top
                item(key = "account_card") {
                    MoreAccountCard(
                        name = accountName,
                        email = accountEmail,
                        roleLabel = AccountInfo.roleLabel(userRole, isAdmin),
                        statusLabel = AccountInfo.statusLabel(AccessGate.APPROVED, isAdmin),
                        onClick = onOpenAccount
                    )
                }

                // 2) Admin console (visible ONLY to admin)
                if (isAdmin) {
                    item(key = "admin_hdr") { MoreSectionHeader("Admin console") }
                    item(key = "admin_group") {
                        MoreGroupedCard {
                            MoreNavRow(
                                icon = Icons.Default.Person,
                                title = "User access",
                                subtitle = if (pendingCount > 0) pendingCount.toString() + " pending approval" else "Approve, block, or change user roles",
                                onClick = onOpenAdminUsers
                            )
                            HorizontalDivider(thickness = 1.dp, color = sem.border)
                            MoreNavRow(
                                icon = Icons.Default.Lock,
                                title = "Invite codes",
                                subtitle = "Create, share, or revoke sign-up codes",
                                onClick = onOpenAdminCodes
                            )
                            HorizontalDivider(thickness = 1.dp, color = sem.border)
                            MoreNavRow(
                                icon = Icons.Default.Star,
                                title = "Usage insights",
                                subtitle = "Top read, saved, discussed items & active users",
                                onClick = onOpenUsageInsights
                            )
                            HorizontalDivider(thickness = 1.dp, color = sem.border)
                            MoreToggleRow(
                                icon = Icons.Default.Notifications,
                                title = "Sign-up alerts",
                                subtitle = "Notify when new users await approval",
                                checked = adminSignupAlerts,
                                onCheckedChange = { v ->
                                    adminSignupAlerts = v
                                    CriticalAlertPrefs.setAdminSignupAlertsEnabled(context, v)
                                    if (v) onRequestNotificationPermission()
                                }
                            )
                        }
                    }
                }

                // 3) Tools
                item(key = "tools_hdr") { MoreSectionHeader("Tools") }
                item(key = "tools_group") {
                    MoreGroupedCard {
                        MoreNavRow(
                            icon = Icons.Default.CheckCircle,
                            title = "Change Control Assessment",
                            subtitle = "Opens the Change tab · US FDA, EU (2026) & Health Canada CMC classification",
                            onClick = onOpenChangeControl
                        )
                        HorizontalDivider(thickness = 1.dp, color = sem.border)
                        MoreNavRow(
                            icon = Icons.Default.DateRange,
                            title = "Calendar",
                            subtitle = "Official agency events, comment deadlines & your reminders",
                            onClick = onOpenCalendar
                        )
                        HorizontalDivider(thickness = 1.dp, color = sem.border)
                        MoreNavRow(
                            icon = Icons.Default.Search,
                            title = "Regulatory Assistant",
                            subtitle = "On-device summaries, agency compare, templates & DOCX/TXT Q&A",
                            onClick = onOpenAssistant
                        )
                        HorizontalDivider(thickness = 1.dp, color = sem.border)
                        MoreNavRow(
                            icon = Icons.Default.Edit,
                            title = "Compare document versions",
                            subtitle = "Side-by-side regulatory diff for DOCX, TXT or pasted text",
                            onClick = onOpenCompare
                        )
                        HorizontalDivider(thickness = 1.dp, color = sem.border)
                        MoreNavRow(
                            icon = Icons.Default.Favorite,
                            title = "Saved",
                            subtitle = if (savedItems.isEmpty()) "Bookmarked updates & offline copies"
                            else savedItems.size.toString() + " saved · " + offlineStats.count + " offline",
                            onClick = { page = MorePage.SAVED }
                        )
                        HorizontalDivider(thickness = 1.dp, color = sem.border)
                        MoreNavRow(
                            icon = Icons.Default.DateRange,
                            title = "Weekly report",
                            subtitle = "7-day agency & category recap with PDF export",
                            onClick = onOpenWeeklyReport
                        )
                        HorizontalDivider(thickness = 1.dp, color = sem.border)
                        MoreNavRow(
                            icon = Icons.Default.Warning,
                            title = "Watchlist",
                            subtitle = if (watchlist.isEmpty()) "Keyword alerts for drugs & CMC topics"
                            else watchlist.size.toString() + " active keyword" + if (watchlist.size == 1) "" else "s",
                            onClick = { page = MorePage.WATCHLIST }
                        )
                        HorizontalDivider(thickness = 1.dp, color = sem.border)
                        MoreNavRow(
                            icon = Icons.AutoMirrored.Filled.List,
                            title = "Glossary",
                            subtitle = Glossary.TERMS.size.toString() + " regulatory terms & definitions",
                            onClick = { page = MorePage.GLOSSARY }
                        )
                        HorizontalDivider(thickness = 1.dp, color = sem.border)
                        MoreNavRow(
                            icon = Icons.Default.Build,
                            title = "Market library",
                            subtitle = "US, EU, UK, Canada, Australia, India & WHO reference",
                            onClick = onOpenMarketLibrary
                        )
                        HorizontalDivider(thickness = 1.dp, color = sem.border)
                        MoreNavRow(
                            icon = Icons.Default.Share,
                            title = "Impact checklist export",
                            subtitle = if (checklists.isEmpty()) "No checklists yet — open any item to start"
                            else "Export " + checklists.size + " checklist" + (if (checklists.size == 1) "" else "s") + " as CSV",
                            onClick = {
                                if (checklists.isEmpty()) {
                                    Toast.makeText(context, "Open any update and tap Edit to create an impact checklist.", Toast.LENGTH_SHORT).show()
                                } else {
                                    shareChecklistsCsv(context, checklists.values.toList())
                                }
                            }
                        )
                    }
                }

                // 4) Preferences (user settings only)
                item(key = "prefs_hdr") { MoreSectionHeader("Preferences") }
                item(key = "prefs_group") {
                    MoreGroupedCard {
                        MoreNavRow(
                            icon = Icons.Default.Settings,
                            title = "Agencies & topics",
                            subtitle = if (followedTopics.isEmpty()) "Choose preferred agencies & regulatory topics"
                            else followedTopics.size.toString() + " topic" + (if (followedTopics.size == 1) "" else "s") + " followed",
                            onClick = { page = MorePage.AGENCIES_TOPICS }
                        )
                        HorizontalDivider(thickness = 1.dp, color = sem.border)
                        MoreNavRow(
                            icon = Icons.Default.Notifications,
                            title = "Notifications",
                            subtitle = "Daily digest, critical alerts, quiet hours & weekly recap",
                            onClick = { page = MorePage.NOTIFICATIONS }
                        )
                        HorizontalDivider(thickness = 1.dp, color = sem.border)
                        MoreNavRow(
                            icon = Icons.Default.Edit,
                            title = "Appearance",
                            subtitle = "Theme: " + themeMode.label,
                            onClick = { page = MorePage.APPEARANCE }
                        )
                        HorizontalDivider(thickness = 1.dp, color = sem.border)
                        MoreNavRow(
                            icon = Icons.Default.Lock,
                            title = "Security",
                            subtitle = if (BiometricPrefs.isEnabled(context)) "Biometric app lock enabled" else "Biometric app lock off",
                            onClick = { page = MorePage.SECURITY }
                        )
                        HorizontalDivider(thickness = 1.dp, color = sem.border)
                        MoreNavRow(
                            icon = Icons.Default.Refresh,
                            title = "Data",
                            subtitle = "Digest URL · Offline cache (" + offlineStats.formattedSize() + ")",
                            onClick = { page = MorePage.DATA }
                        )
                    }
                }

                // 5) About
                item(key = "about_hdr") { MoreSectionHeader("About") }
                item(key = "about_group") {
                    val vName = remember { AppUpdater.currentVersionName(context) }
                    val vCode = remember { AppUpdater.currentVersionCode(context) }
                    MoreGroupedCard {
                        MoreInfoRow(
                            icon = Icons.Default.Info,
                            title = "Version",
                            subtitle = "RegPulse v" + vName + " (build " + vCode + ")"
                        )
                        HorizontalDivider(thickness = 1.dp, color = sem.border)
                        MoreNavRow(
                            icon = Icons.Default.Refresh,
                            title = "Check for updates",
                            subtitle = "Check regpulse-app.web.app for newer releases",
                            onClick = onCheckForUpdates
                        )
                        HorizontalDivider(thickness = 1.dp, color = sem.border)
                        MoreNavRow(
                            icon = Icons.Default.CheckCircle,
                            title = "Privacy & data",
                            subtitle = "Aggregate usage counts, no personal tracking or ads",
                            onClick = { showPrivacyDialog = true }
                        )
                        HorizontalDivider(thickness = 1.dp, color = sem.border)
                        MoreNavRow(
                            icon = Icons.AutoMirrored.Filled.List,
                            title = "Sources list",
                            subtitle = Feeds.AGENCIES.joinToString(", "),
                            onClick = { showSourcesDialog = true }
                        )
                        HorizontalDivider(thickness = 1.dp, color = sem.border)
                        MoreNavRow(
                            icon = Icons.Default.Info,
                            title = "Licenses",
                            subtitle = "Open-source libraries used in RegPulse",
                            onClick = { showLicensesDialog = true }
                        )
                    }
                }

                item(key = "bottom_pad") { Spacer(Modifier.height(RegSpacing.lg)) }
            }
        }

        MorePage.SAVED -> MoreSubScaffold("Saved updates", { page = MorePage.HOME }) {
            val cache = remember { OfflineArticleCache.forContext(context) }
            if (savedItems.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(RegSpacing.xxl), contentAlignment = Alignment.Center) {
                    Text("No saved updates yet. Tap Bookmark on any update to save it for offline reading.", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(RegSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(RegSpacing.sm)
                ) {
                    items(savedItems, key = { it.id }) { item ->
                        val hasOffline = remember(item.id) { cache.has(item.id) }
                        Surface(
                            color = colors.surface,
                            shape = RoundedCornerShape(RegRadius.card),
                            border = regBorder(),
                            modifier = Modifier.fillMaxWidth().clickable { onOpenSavedItem(item) }
                        ) {
                            Column(Modifier.padding(RegSpacing.md), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(RegSpacing.sm)) {
                                    AgencyBadge(item.agency)
                                    PriorityBadge(item.priority)
                                    if (hasOffline) {
                                        Box(Modifier.clip(RoundedCornerShape(RegRadius.chip)).background(sem.positiveContainer).padding(horizontal = 6.dp, vertical = 2.dp)) {
                                            Text("Offline copy", style = MaterialTheme.typography.labelSmall, color = sem.positive)
                                        }
                                    }
                                }
                                Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text(Feeds.formatIst(item.publishedMillis), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                                    Row {
                                        TextButton(onClick = { onOpenChecklist(item) }) { Text("Checklist") }
                                        TextButton(onClick = { onUnsave(item) }) { Text("Remove", color = colors.error) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        MorePage.CHECKLISTS -> MoreSubScaffold("Impact checklists", { page = MorePage.HOME }) {
            val list = remember(checklists) { checklists.values.sortedByDescending { it.updatedAtMillis } }
            Column(Modifier.fillMaxSize()) {
                if (list.isEmpty()) {
                    RegEmptyState(
                        title = "No impact checklists yet",
                        message = "Open any regulatory update and tap the checklist button to record whether it applies to your products, requires change control, or needs a submission.",
                    )
                } else {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = RegSpacing.lg, vertical = RegSpacing.sm),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("${list.size} reviewed item(s)", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                        OutlinedButton(
                            shape = RoundedCornerShape(RegRadius.button),
                            onClick = { shareChecklistsCsv(context, list) },
                        ) { Text("Export CSV") }
                    }
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = RegSpacing.lg, vertical = RegSpacing.sm),
                        verticalArrangement = Arrangement.spacedBy(RegSpacing.sm),
                    ) {
                        items(list, key = { it.itemId }) { cl ->
                            Surface(
                                color = colors.surface,
                                shape = RoundedCornerShape(RegRadius.card),
                                border = regBorder(),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(Modifier.padding(RegSpacing.md), verticalArrangement = Arrangement.spacedBy(RegSpacing.xs)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(RegSpacing.sm), verticalAlignment = Alignment.CenterVertically) {
                                        AgencyBadge(cl.agency)
                                        Text(
                                            "Applies: " + cl.appliesToUs,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (cl.appliesToUs == "Yes") sem.important else colors.onSurfaceVariant,
                                        )
                                    }
                                    Text(cl.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    val flags = buildList {
                                        if (cl.changeControlNeeded) add("Change control")
                                        if (cl.submissionNeeded) add("Submission")
                                    }
                                    if (flags.isNotEmpty()) {
                                        Text("Required: " + flags.joinToString(" · "), style = MaterialTheme.typography.labelSmall, color = sem.critical)
                                    }
                                    if (cl.notes.isNotBlank()) {
                                        Text(cl.notes, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        MorePage.WATCHLIST -> MoreSubScaffold("Watchlist", { page = MorePage.HOME }) {
            var newTerm by remember { mutableStateOf("") }
            Column(Modifier.fillMaxSize().padding(RegSpacing.lg), verticalArrangement = Arrangement.spacedBy(RegSpacing.md)) {
                Text("Get daily alerts when new updates mention your drugs, excipients, or CMC keywords.", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(RegSpacing.sm)) {
                    OutlinedTextField(
                        value = newTerm,
                        onValueChange = { newTerm = it },
                        placeholder = { Text("e.g. nitrosamine, sterile, metformin") },
                        singleLine = true,
                        shape = RoundedCornerShape(RegRadius.card),
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        shape = RoundedCornerShape(RegRadius.button),
                        onClick = {
                            val t = newTerm.trim()
                            if (t.isNotEmpty() && watchlist.none { it.equals(t, true) }) {
                                onUpdateWatchlist(watchlist + t)
                                newTerm = ""
                                onRequestNotificationPermission()
                            }
                        }
                    ) { Text("Add") }
                }
                if (watchlist.isEmpty()) {
                    Text("No watchlist terms yet.", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(RegSpacing.sm)) {
                        items(watchlist, key = { it }) { term ->
                            Surface(color = colors.surface, shape = RoundedCornerShape(RegRadius.card), border = regBorder(), modifier = Modifier.fillMaxWidth()) {
                                Row(Modifier.padding(horizontal = RegSpacing.md, vertical = RegSpacing.xs), verticalAlignment = Alignment.CenterVertically) {
                                    Text(term, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                                    IconButton(onClick = { onUpdateWatchlist(watchlist - term) }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Remove", tint = colors.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        MorePage.GLOSSARY -> MoreSubScaffold("RA Glossary", { page = MorePage.HOME }) {
            var q by remember { mutableStateOf("") }
            val filtered = remember(q) {
                val query = q.trim().lowercase()
                if (query.isEmpty()) Glossary.TERMS
                else Glossary.TERMS.filter { it.term.lowercase().contains(query) || it.fullName.lowercase().contains(query) || it.definition.lowercase().contains(query) }
            }
            Column(Modifier.fillMaxSize().padding(RegSpacing.lg), verticalArrangement = Arrangement.spacedBy(RegSpacing.md)) {
                OutlinedTextField(
                    value = q,
                    onValueChange = { q = it },
                    placeholder = { Text("Search eCTD, PAS, SmPC, CBE-30…") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = if (q.isNotEmpty()) { { IconButton(onClick = { q = "" }) { Icon(Icons.Default.Close, contentDescription = "Clear") } } } else null,
                    singleLine = true,
                    shape = RoundedCornerShape(RegRadius.card),
                    modifier = Modifier.fillMaxWidth()
                )
                LazyColumn(verticalArrangement = Arrangement.spacedBy(RegSpacing.sm)) {
                    items(filtered, key = { it.term }) { g ->
                        Surface(color = colors.surface, shape = RoundedCornerShape(RegRadius.card), border = regBorder(), modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(RegSpacing.md), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(g.term + " — " + g.fullName, style = MaterialTheme.typography.titleSmall)
                                Text(g.definition, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }

        MorePage.AGENCIES_TOPICS -> MoreSubScaffold("Agencies & topics", { page = MorePage.HOME }) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(RegSpacing.lg), verticalArrangement = Arrangement.spacedBy(RegSpacing.md)) {
                Surface(color = colors.surface, shape = RoundedCornerShape(RegRadius.card), border = regBorder(), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(RegSpacing.lg), verticalArrangement = Arrangement.spacedBy(RegSpacing.sm)) {
                        Text("Followed regulatory topics", style = MaterialTheme.typography.titleMedium)
                        Text("Topics highlight relevant updates in your dashboard and feed.", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(RegSpacing.sm), verticalArrangement = Arrangement.spacedBy(RegSpacing.sm)) {
                            for (t in TopicsAndWatch.ALL_TOPICS) {
                                FilterChip(
                                    selected = t in followedTopics,
                                    onClick = { onToggleTopic(t) },
                                    label = { Text(t) },
                                    shape = RoundedCornerShape(RegRadius.chip)
                                )
                            }
                        }
                    }
                }
                Surface(color = colors.surface, shape = RoundedCornerShape(RegRadius.card), border = regBorder(), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(RegSpacing.lg), verticalArrangement = Arrangement.spacedBy(RegSpacing.sm)) {
                        Text("Agency setup", style = MaterialTheme.typography.titleMedium)
                        Text("Re-run the initial agency and topic picker at any time.", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                        OutlinedButton(shape = RoundedCornerShape(RegRadius.button), onClick = onRerunOnboarding) {
                            Text("Choose preferred agencies")
                        }
                    }
                }
            }
        }

        MorePage.NOTIFICATIONS -> MoreSubScaffold("Notifications", { page = MorePage.HOME }) {
            var critEnabled by remember { mutableStateOf(CriticalAlertPrefs.isCriticalEnabled(context)) }
            var quietEnabled by remember { mutableStateOf(CriticalAlertPrefs.isQuietHoursEnabled(context)) }
            var quietStart by remember { mutableStateOf(CriticalAlertPrefs.quietStartHour(context)) }
            var quietEnd by remember { mutableStateOf(CriticalAlertPrefs.quietEndHour(context)) }
            var weeklyEnabled by remember { mutableStateOf(CriticalAlertPrefs.isWeeklyReportNotifEnabled(context)) }

            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(RegSpacing.lg), verticalArrangement = Arrangement.spacedBy(RegSpacing.md)) {
                MoreGroupedCard {
                    MoreToggleRow(
                        icon = Icons.Default.Warning,
                        title = "Critical safety alerts",
                        subtitle = "Checks FDA MedWatch/Recalls/DSC, MHRA & Health Canada every 15 min",
                        checked = critEnabled,
                        onCheckedChange = { v ->
                            critEnabled = v
                            CriticalAlertPrefs.setCriticalEnabled(context, v)
                            if (v) {
                                onRequestNotificationPermission()
                                CriticalAlertScheduler.schedule(context)
                            }
                        }
                    )
                    HorizontalDivider(thickness = 1.dp, color = sem.border)
                    MoreToggleRow(
                        icon = Icons.Default.Notifications,
                        title = "Quiet hours",
                        subtitle = String.format(java.util.Locale.US, "Silence alerts %02d:00 – %02d:00 IST", quietStart, quietEnd),
                        checked = quietEnabled,
                        onCheckedChange = { v ->
                            quietEnabled = v
                            CriticalAlertPrefs.setQuietHoursEnabled(context, v)
                        }
                    )
                    if (quietEnabled) {
                        HorizontalDivider(thickness = 1.dp, color = sem.border)
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = RegSpacing.lg, vertical = RegSpacing.sm),
                            horizontalArrangement = Arrangement.spacedBy(RegSpacing.sm)
                        ) {
                            for (preset in listOf(Triple("22:00–07:00", 22, 7), Triple("21:00–08:00", 21, 8), Triple("23:00–06:00", 23, 6))) {
                                FilterChip(
                                    selected = quietStart == preset.second && quietEnd == preset.third,
                                    onClick = {
                                        quietStart = preset.second
                                        quietEnd = preset.third
                                        CriticalAlertPrefs.setQuietHours(context, preset.second, preset.third)
                                    },
                                    label = { Text(preset.first, style = MaterialTheme.typography.labelSmall) },
                                    shape = RoundedCornerShape(RegRadius.chip)
                                )
                            }
                        }
                    }
                    HorizontalDivider(thickness = 1.dp, color = sem.border)
                    MoreToggleRow(
                        icon = Icons.Default.DateRange,
                        title = "Monday weekly report",
                        subtitle = "Summary notification on Monday morning (IST)",
                        checked = weeklyEnabled,
                        onCheckedChange = { v ->
                            weeklyEnabled = v
                            CriticalAlertPrefs.setWeeklyReportNotifEnabled(context, v)
                            if (v) onRequestNotificationPermission()
                        }
                    )
                }

                Surface(color = colors.surface, shape = RoundedCornerShape(RegRadius.card), border = regBorder(), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(RegSpacing.lg), verticalArrangement = Arrangement.spacedBy(RegSpacing.sm)) {
                        Text("Daily 8:00 AM IST digest & watchlist", style = MaterialTheme.typography.titleMedium)
                        Text("Ensure Android notification permission is enabled so RegPulse can deliver watchlist matches and calendar reminders.", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                        OutlinedButton(shape = RoundedCornerShape(RegRadius.button), onClick = onRequestNotificationPermission) {
                            Text("Enable notification permission")
                        }
                    }
                }
            }
        }

        MorePage.APPEARANCE -> MoreSubScaffold("Appearance", { page = MorePage.HOME }) {
            Column(Modifier.fillMaxSize().padding(RegSpacing.lg), verticalArrangement = Arrangement.spacedBy(RegSpacing.md)) {
                MoreGroupedCard {
                    ThemeMode.entries.forEachIndexed { idx, mode ->
                        if (idx > 0) HorizontalDivider(thickness = 1.dp, color = sem.border)
                        Row(
                            Modifier.fillMaxWidth().defaultMinSize(minHeight = RegSpacing.minTouchTarget)
                                .clickable { onChangeThemeMode(mode) }
                                .padding(horizontal = RegSpacing.lg, vertical = RegSpacing.sm),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = themeMode == mode, onClick = { onChangeThemeMode(mode) })
                            Spacer(Modifier.width(RegSpacing.sm))
                            Text(mode.label, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }
        }

        MorePage.SECURITY -> MoreSubScaffold("Security", { page = MorePage.HOME }) {
            var bioEnabled by remember { mutableStateOf(BiometricPrefs.isEnabled(context)) }
            val bioAvailable = remember { BiometricPrefs.canAuthenticate(context) }
            Column(Modifier.fillMaxSize().padding(RegSpacing.lg), verticalArrangement = Arrangement.spacedBy(RegSpacing.md)) {
                MoreGroupedCard {
                    MoreToggleRow(
                        icon = Icons.Default.Lock,
                        title = "Biometric app lock",
                        subtitle = if (bioAvailable) "Require fingerprint, face, or device PIN on launch and after 5 min in background"
                        else "No biometric or screen lock configured on this device",
                        checked = bioEnabled,
                        enabled = bioAvailable,
                        onCheckedChange = { v ->
                            bioEnabled = v
                            BiometricPrefs.setEnabled(context, v)
                        }
                    )
                }
            }
        }

        MorePage.DATA -> MoreSubScaffold("Data & storage", { page = MorePage.HOME }) {
            var urlInput by remember(digestUrl) { mutableStateOf(digestUrl) }
            val cache = remember { OfflineArticleCache.forContext(context) }
            var stats by remember { mutableStateOf(cache.stats()) }
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(RegSpacing.lg), verticalArrangement = Arrangement.spacedBy(RegSpacing.md)) {
                Surface(color = colors.surface, shape = RoundedCornerShape(RegRadius.card), border = regBorder(), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(RegSpacing.lg), verticalArrangement = Arrangement.spacedBy(RegSpacing.sm)) {
                        Text("Optional digest data URL", style = MaterialTheme.typography.titleMedium)
                        Text("Paste a raw JSON URL to load pre-summarised daily updates. Leave blank to pull directly from official agency feeds.", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                        OutlinedTextField(
                            value = urlInput,
                            onValueChange = { urlInput = it },
                            placeholder = { Text("https://…/news.json") },
                            singleLine = true,
                            shape = RoundedCornerShape(RegRadius.card),
                            modifier = Modifier.fillMaxWidth()
                        )
                        val digestUrlValid = SafeUrls.isSafeDigestUrl(urlInput)
                        if (!digestUrlValid) {
                            Text(
                                "Enter a valid public https:// URL, or leave blank to disable.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.error,
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(RegSpacing.sm)) {
                            Button(
                                enabled = digestUrlValid,
                                shape = RoundedCornerShape(RegRadius.button),
                                onClick = {
                                    onSaveDigestUrl(urlInput.trim())
                                    Toast.makeText(context, if (urlInput.isBlank()) "Digest URL cleared" else "Digest URL saved", Toast.LENGTH_SHORT).show()
                                }
                            ) { Text("Save URL") }
                            OutlinedButton(shape = RoundedCornerShape(RegRadius.button), onClick = onRefreshNow) { Text("Refresh feeds now") }
                        }
                    }
                }
                Surface(color = colors.surface, shape = RoundedCornerShape(RegRadius.card), border = regBorder(), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(RegSpacing.lg), verticalArrangement = Arrangement.spacedBy(RegSpacing.sm)) {
                        Text("Offline saved articles", style = MaterialTheme.typography.titleMedium)
                        Text(
                            stats.count.toString() + " articles cached (" + stats.formattedSize() + " / 20 MB limit, up to 50 articles).",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                        OutlinedButton(
                            shape = RoundedCornerShape(RegRadius.button),
                            enabled = stats.count > 0,
                            onClick = {
                                scope.launch {
                                    withContext(Dispatchers.IO) { cache.clear() }
                                    stats = cache.stats()
                                    Toast.makeText(context, "Offline article cache cleared", Toast.LENGTH_SHORT).show()
                                }
                            }
                        ) { Text("Clear offline cache") }
                    }
                }
            }
        }
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            title = { Text("Privacy & data") },
            text = {
                Text(
                    "RegPulse is ad-free. Your bookmarks, checklists, and private notes sync privately under your Firebase account. " +
                        "To help the administrator improve coverage, RegPulse records aggregate counters (item reads, saves, comments, and daily active user counts) without tracking personal reading history or content beyond these counts. " +
                        "Crash reports use your anonymous Firebase UID only (never your email).",
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = { TextButton(onClick = { showPrivacyDialog = false }) { Text("OK") } }
        )
    }

    if (showSourcesDialog) {
        AlertDialog(
            onDismissRequest = { showSourcesDialog = false },
            title = { Text("Official regulatory sources") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Verified live agencies:", style = MaterialTheme.typography.labelLarge)
                    Text("• US FDA (CDER, CBER, MedWatch, Press Releases, Recalls, Drug Safety Communications, Guidances, Warning Letters)", style = MaterialTheme.typography.bodySmall)
                    Text("• EMA (News, Regulatory Guidelines, New Human Medicines, Events)", style = MaterialTheme.typography.bodySmall)
                    Text("• MHRA (Updates, Drug Safety Update, Alerts & Recalls)", style = MaterialTheme.typography.bodySmall)
                    Text("• Health Canada (Recalls & Alerts, Drug Products, PDL, eSubmissions)", style = MaterialTheme.typography.bodySmall)
                    Text("• CDSCO India (Public Notices, Alerts)", style = MaterialTheme.typography.bodySmall)
                    Text("• WHO (News API, Medical Product Alerts)", style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(4.dp))
                    Text("Reference-only (no verified live English RSS): TGA, PMDA.", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
            },
            confirmButton = { TextButton(onClick = { showSourcesDialog = false }) { Text("Close") } }
        )
    }

    if (showLicensesDialog) {
        AlertDialog(
            onDismissRequest = { showLicensesDialog = false },
            title = { Text("Open-source licenses") },
            text = {
                Text(
                    "• Jetpack Compose & AndroidX (Apache-2.0)\n" +
                        "• Kotlin & Coroutines (Apache-2.0)\n" +
                        "• OkHttp (Apache-2.0)\n" +
                        "• Jsoup (MIT)\n" +
                        "• Firebase Android SDK (Apache-2.0)",
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = { TextButton(onClick = { showLicensesDialog = false }) { Text("Close") } }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MoreSubScaffold(title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val sem = LocalRegColors.current
    Scaffold(
        containerColor = colors.background,
        topBar = {
            Column {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.background),
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                    title = { Text(title, style = MaterialTheme.typography.titleLarge) }
                )
                HorizontalDivider(thickness = 1.dp, color = sem.border)
            }
        }
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) { content() }
    }
}

@Composable
private fun MoreAccountCard(name: String, email: String, roleLabel: String, statusLabel: String, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val sem = LocalRegColors.current
    Surface(
        color = colors.surface,
        shape = RoundedCornerShape(RegRadius.card),
        border = regBorder(),
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(RegRadius.card)).clickable(onClick = onClick)
    ) {
        Row(
            Modifier.padding(RegSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(RegSpacing.md)
        ) {
            Box(
                Modifier.size(44.dp).clip(CircleShape).background(Color(0xFF14243A)),
                contentAlignment = Alignment.Center
            ) {
                Text(AccountInfo.initials(name, email), color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(name.ifBlank { "My profile" }, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(email, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(roleLabel, style = MaterialTheme.typography.labelSmall, color = colors.primary, fontWeight = FontWeight.SemiBold)
                    Box(Modifier.clip(RoundedCornerShape(RegRadius.chip)).background(sem.positiveContainer).padding(horizontal = 6.dp, vertical = 1.dp)) {
                        Text(statusLabel, style = MaterialTheme.typography.labelSmall, color = sem.positive)
                    }
                }
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun MoreSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, top = 4.dp)
    )
}

@Composable
private fun MoreGroupedCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(RegRadius.card),
        border = regBorder(),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(content = content)
    }
}

@Composable
private fun MoreNavRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().defaultMinSize(minHeight = 56.dp).clickable(onClick = onClick)
            .padding(horizontal = RegSpacing.md, vertical = RegSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(RegSpacing.md)
    ) {
        Icon(icon, contentDescription = null, tint = colors.primary, modifier = Modifier.size(20.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = colors.onSurfaceVariant)
    }
}

@Composable
private fun MoreInfoRow(icon: ImageVector, title: String, subtitle: String) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().defaultMinSize(minHeight = 52.dp)
            .padding(horizontal = RegSpacing.md, vertical = RegSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(RegSpacing.md)
    ) {
        Icon(icon, contentDescription = null, tint = colors.primary, modifier = Modifier.size(20.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun MoreToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().defaultMinSize(minHeight = 56.dp)
            .padding(horizontal = RegSpacing.md, vertical = RegSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(RegSpacing.md)
    ) {
        Icon(icon, contentDescription = null, tint = colors.primary, modifier = Modifier.size(20.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}
