package com.fdaranews.app

import android.Manifest
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.fragment.app.FragmentActivity
import androidx.compose.material.icons.filled.Share
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

class MainActivity : FragmentActivity() {
    private var appLocked by mutableStateOf(false)
    private var bioError by mutableStateOf<String?>(null)
    private var openAdminRequest by mutableStateOf(false)
    private var deepLinkItemId by mutableStateOf<String?>(null)
    private var deepLinkOpenChange by mutableStateOf(false)
    private var deepLinkChangeId by mutableStateOf<String?>(null)

    private fun triggerBiometric() {
        bioError = null
        if (!BiometricPrefs.canAuthenticate(this)) {
            appLocked = false
            return
        }
        BiometricPrefs.authenticate(
            activity = this,
            onSuccess = { appLocked = false; bioError = null },
            onError = { msg -> bioError = msg }
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Feeds.init(applicationContext)
        BackgroundSync.scheduleDaily(applicationContext)
        CriticalAlertScheduler.schedule(applicationContext)
        if (intent?.getBooleanExtra(CriticalAlertScheduler.EXTRA_OPEN_ADMIN, false) == true) {
            openAdminRequest = true
        }
        DeepLinks.parseItemId(intent)?.let { deepLinkItemId = it }
        if (DeepLinks.isChangeControlIntent(intent)) {
            deepLinkOpenChange = true
            deepLinkChangeId = DeepLinks.parseChangeAssessmentId(intent?.data)
        }
        if (BiometricPrefs.isEnabled(this)) {
            appLocked = true
        }
        val store = Store(applicationContext)
        setContent {
            var themeMode by remember { mutableStateOf(store.themeMode) }
            val sysDark = isSystemInDarkTheme()
            val dark = when (themeMode) {
                ThemeMode.SYSTEM -> sysDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            SideEffect {
                val bars = if (dark) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
            }
            FdaTheme(themeMode = themeMode) {
                if (appLocked) {
                    LaunchedEffect(Unit) { triggerBiometric() }
                    BiometricLockOverlay(error = bioError, onUnlockClick = { triggerBiometric() })
                } else {
                    RegPulseApp(
                        themeMode = themeMode,
                        onChangeThemeMode = { m -> themeMode = m; store.themeMode = m },
                        openAdminRequested = openAdminRequest,
                        onConsumeOpenAdmin = { openAdminRequest = false },
                        deepLinkItemId = deepLinkItemId,
                        onConsumeDeepLink = { deepLinkItemId = null },
                        deepLinkOpenChange = deepLinkOpenChange,
                        deepLinkChangeId = deepLinkChangeId,
                        onConsumeChangeDeepLink = { deepLinkOpenChange = false; deepLinkChangeId = null }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(CriticalAlertScheduler.EXTRA_OPEN_ADMIN, false)) {
            openAdminRequest = true
        }
        DeepLinks.parseItemId(intent)?.let { deepLinkItemId = it }
        if (DeepLinks.isChangeControlIntent(intent)) {
            deepLinkOpenChange = true
            deepLinkChangeId = DeepLinks.parseChangeAssessmentId(intent.data)
        }
    }

    override fun onStop() {
        super.onStop()
        if (BiometricPrefs.isEnabled(this) && !appLocked) {
            BiometricPrefs.recordBackground(this)
        }
    }

    override fun onStart() {
        super.onStart()
        if (!appLocked && BiometricPrefs.shouldRelock(this)) {
            appLocked = true
        }
    }
}

private fun dateHeader(millis: Long): String {
    if (millis <= 0L) return "Date unknown"
    val day = Instant.ofEpochMilli(millis).atZone(Feeds.IST).toLocalDate()
    val today = LocalDate.now(Feeds.IST)
    return when (day) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        else -> Feeds.formatIst(millis)
    }
}

private enum class FeedSort(val label: String) {
    LATEST("Latest"), PRIORITY("Priority")
}

@Composable
fun RegPulseApp(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    onChangeThemeMode: (ThemeMode) -> Unit = {},
    openAdminRequested: Boolean = false,
    onConsumeOpenAdmin: () -> Unit = {},
    deepLinkItemId: String? = null,
    onConsumeDeepLink: () -> Unit = {},
    deepLinkOpenChange: Boolean = false,
    deepLinkChangeId: String? = null,
    onConsumeChangeDeepLink: () -> Unit = {},
) {
    AccessRoot { userRole ->
        RegPulseContent(
            userRole = userRole,
            themeMode = themeMode,
            onChangeThemeMode = onChangeThemeMode,
            openAdminRequested = openAdminRequested,
            onConsumeOpenAdmin = onConsumeOpenAdmin,
            deepLinkItemId = deepLinkItemId,
            onConsumeDeepLink = onConsumeDeepLink,
            deepLinkOpenChange = deepLinkOpenChange,
            deepLinkChangeId = deepLinkChangeId,
            onConsumeChangeDeepLink = onConsumeChangeDeepLink,
        )
    }
}

@Suppress("DEPRECATION")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RegPulseContent(
    userRole: String = "viewer",
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    onChangeThemeMode: (ThemeMode) -> Unit = {},
    openAdminRequested: Boolean = false,
    onConsumeOpenAdmin: () -> Unit = {},
    deepLinkItemId: String? = null,
    onConsumeDeepLink: () -> Unit = {},
    deepLinkOpenChange: Boolean = false,
    deepLinkChangeId: String? = null,
    onConsumeChangeDeepLink: () -> Unit = {},
) {
    val context = LocalContext.current
    val store = remember { Store(context) }
    val scope = rememberCoroutineScope()
    val dark = LocalIsDarkTheme.current

    var showOnboarding by remember { mutableStateOf(!store.onboardingDone) }
    var showAdmin by rememberSaveable { mutableStateOf(false) }
    var adminInitialTab by rememberSaveable { mutableStateOf(AccessGate.PENDING) }
    var showWeeklyReport by rememberSaveable { mutableStateOf(false) }
    var showAccount by rememberSaveable { mutableStateOf(false) }
    var showMarketLibrary by rememberSaveable { mutableStateOf(false) }
    var showAssistant by rememberSaveable { mutableStateOf(false) }
    var showCompare by rememberSaveable { mutableStateOf(false) }
    var changeControlInitialId by rememberSaveable { mutableStateOf<String?>(null) }
    var changeControlOpenRequest by rememberSaveable { mutableStateOf(0) }
    var showCalendar by rememberSaveable { mutableStateOf(false) }
    var showUsageInsights by rememberSaveable { mutableStateOf(false) }
    var availableUpdate by remember { mutableStateOf<RemoteVersion?>(null) }
    val offlineCache = remember { OfflineArticleCache.forContext(context) }
    var adminPendingCount by remember { mutableStateOf(0) }
    val currentUser = AccessRepo.currentUser()
    val isAdminUser = currentUser?.let { AccessGate.isAdmin(it.email, it.isEmailVerified) } ?: false
    var editedName by remember(currentUser?.uid) { mutableStateOf<String?>(null) }
    val userName = editedName ?: currentUser?.displayName?.takeIf { it.isNotBlank() }
        ?: currentUser?.email?.substringBefore("@") ?: ""

    DisposableEffect(isAdminUser) {
        val reg = if (isAdminUser) AccessRepo.listenAllUsers { list, _ ->
            if (list != null) adminPendingCount = list.count { it.status != AccessGate.APPROVED && it.status != AccessGate.BLOCKED }
        } else null
        onDispose { reg?.remove() }
    }
    LaunchedEffect(openAdminRequested, isAdminUser) {
        if (openAdminRequested && isAdminUser) {
            adminInitialTab = AccessGate.PENDING
            showAdmin = true
            onConsumeOpenAdmin()
        }
    }

    if (showAdmin && isAdminUser) {
        BackHandler { showAdmin = false }
        AdminScreen(onClose = { showAdmin = false }, initialTab = adminInitialTab)
        return
    }

    var currentTab by rememberSaveable { mutableStateOf(Tab.Home) }
    fun openChangeTab(assessmentId: String?) {
        changeControlInitialId = assessmentId
        changeControlOpenRequest++
        showCalendar = false
        currentTab = Tab.Change
    }
    LaunchedEffect(deepLinkOpenChange, deepLinkChangeId) {
        if (deepLinkOpenChange) {
            val target = NavRoutes.changeDeepLinkTarget(deepLinkChangeId)
            openChangeTab(target.assessmentId)
            onConsumeChangeDeepLink()
        }
    }
    var moreInitialSection by rememberSaveable { mutableStateOf("Saved") }

    // Preserved scroll states per tab (survive tab switches and Reader open/close).
    val homeListState = rememberLazyListState()
    val feedListState = rememberLazyListState()
    val guidancesListState = rememberLazyListState()
    val calendarListState = rememberLazyListState()
    val changeListState = rememberLazyListState()

    var items by remember { mutableStateOf<List<NewsItem>>(emptyList()) }
    var guidances by remember { mutableStateOf<List<GuidanceItem>>(emptyList()) }
    var officialEvents by remember { mutableStateOf<List<CalendarEvent>>(emptyList()) }
    var errors by remember { mutableStateOf<List<String>>(emptyList()) }
    var status by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }

    var query by rememberSaveable { mutableStateOf("") }
    var selectedAgency by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedCat by rememberSaveable { mutableStateOf<String?>(null) }
    var filterCountry by rememberSaveable { mutableStateOf<String?>(null) }
    var filterDateRange by rememberSaveable { mutableStateOf(DateRangeFilter.ANY) }
    var filterTopic by rememberSaveable { mutableStateOf<String?>(null) }
    var filterPriority by rememberSaveable { mutableStateOf<Priority?>(null) }
    var showFilterDialog by remember { mutableStateOf(false) }
    var sortMode by rememberSaveable { mutableStateOf(FeedSort.LATEST) }
    var followedOnly by rememberSaveable { mutableStateOf(false) }
    var warningLettersOnly by rememberSaveable { mutableStateOf(false) }
    var visibleLimit by rememberSaveable { mutableStateOf(30) }
    var showMoreAgenciesDialog by remember { mutableStateOf(false) }
    var dashboardPrefs by remember { mutableStateOf(store.dashboardConfig) }
    var searchHistory by remember { mutableStateOf(store.searchHistory) }

    var preferredAgencies by remember { mutableStateOf(store.preferredAgencies) }
    var followedTopics by remember { mutableStateOf(store.followedTopics) }
    var savedIds by remember { mutableStateOf(store.savedIds) }
    var readIds by remember { mutableStateOf(store.readIds) }
    var watchlist by remember { mutableStateOf(store.watchlist) }
    var checklists by remember { mutableStateOf(store.loadChecklists()) }
    var privateNotes by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var reminders by remember { mutableStateOf(store.loadReminders()) }
    var readerFontSp by remember { mutableStateOf(store.readerFontSp) }
    var digestUrl by remember { mutableStateOf(store.digestUrl) }

    var newIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    val baseline = remember { store.previouslyKnownIds() }
    var sessionIds by remember { mutableStateOf<Set<String>>(baseline ?: emptySet()) }

    var readerItem by remember { mutableStateOf<NewsItem?>(null) }
    LaunchedEffect(deepLinkItemId, items) {
        val targetId = deepLinkItemId ?: return@LaunchedEffect
        val match = items.firstOrNull { it.id == targetId }
        if (match != null) {
            readIds = readIds + match.id
            store.readIds = readIds
            readerItem = match
            onConsumeDeepLink()
        }
    }

    var checklistItem by remember { mutableStateOf<NewsItem?>(null) }

    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) Toast.makeText(context, "Notifications enabled", Toast.LENGTH_SHORT).show()
    }
    fun requestNotifPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !BackgroundSync.hasNotificationPermission(context)) {
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    fun refresh() {
        if (loading) return
        loading = true
        scope.launch {
            val dUrl = store.digestUrl
            val result = withContext(Dispatchers.IO) {
                val base = Feeds.fetchAll()
                if (dUrl.isNotBlank()) {
                    if (!SafeUrls.isSafeExternalUrl(dUrl)) {
                        return@withContext base.copy(errors = listOf("Digest data URL blocked (HTTPS required)") + base.errors)
                    }
                    try {
                        val parsed = Store.parseDigestJson(Feeds.httpGet(dUrl)).map { item ->
                            val taggedSource = if (item.source.startsWith("Digest")) item.source else "Digest · ${item.source}"
                            item.copy(source = taggedSource)
                        }
                        if (parsed.isNotEmpty()) {
                            val merged = Feeds.sortNewest(Feeds.deduplicateItems(base.items + parsed))
                            return@withContext base.copy(items = merged, usedDigest = true)
                        }
                    } catch (e: Exception) {
                        SafeLog.recordNonFatal("refresh.digestUrl", e)
                    }
                    return@withContext base.copy(errors = listOf("Digest data URL failed; showing official feeds instead") + base.errors)
                }
                base
            }
            if (result.items.isNotEmpty()) {
                items = result.items
                guidances = result.guidances
                officialEvents = result.calendarEvents
                withContext(Dispatchers.IO) {
                    store.saveCache(result)
                    val ids = result.items.map { it.id }.toSet()
                    sessionIds = sessionIds + ids
                    if (baseline != null) newIds = newIds + ids.filter { it !in baseline }
                    store.saveKnownIds(sessionIds)
                    BackgroundSync.checkWatchlistAndReminders(context, store, result.items)
                }
                try { RegPulseWidget().updateAll(context) } catch (_: Exception) {}
                status = (if (result.usedDigest) "Digest data" else "Official feeds") + " · updated " +
                    Feeds.formatIst(result.fetchedAtMillis) + " " +
                    Instant.ofEpochMilli(result.fetchedAtMillis).atZone(Feeds.IST)
                        .format(DateTimeFormatter.ofPattern("HH:mm", Locale.US)) + " IST"
            } else {
                val cached = withContext(Dispatchers.IO) { store.loadCache() }
                if (cached != null && items.isEmpty()) {
                    items = cached.items
                    guidances = cached.guidances
                    officialEvents = cached.calendarEvents
                    status = "Offline · cached " + Feeds.formatIst(cached.fetchedAtMillis)
                } else if (items.isEmpty()) {
                    status = "Could not load regulatory news. Pull down to retry."
                }
            }
            errors = result.errors
            loading = false
        }
    }

    LaunchedEffect(Unit) {
        val cached = withContext(Dispatchers.IO) { store.loadCache() }
        if (cached != null) {
            items = cached.items
            guidances = cached.guidances
            officialEvents = cached.calendarEvents
            status = "Cached " + Feeds.formatIst(cached.fetchedAtMillis)
            if (baseline != null) newIds = cached.items.map { it.id }.filter { it !in baseline }.toSet()
        }
        if (baseline == null) withContext(Dispatchers.IO) { store.saveKnownIds(emptySet()) }
        currentUser?.uid?.let { uid ->
            val synced = withContext(Dispatchers.IO) { CloudSync.syncOnStart(uid, store) }
            savedIds = synced.savedIds
            checklists = synced.checklists
            privateNotes = synced.privateNotes
        }
        refresh()
        scope.launch(Dispatchers.IO) {
            UsageTracker.recordDailyActive(context)
            try {
                val upd = AppUpdater.check(context, force = false)
                if (upd != null) withContext(Dispatchers.Main) { availableUpdate = upd }
            } catch (_: Exception) {}
        }
    }

    // Reset pagination when filters change.
    LaunchedEffect(selectedAgency, selectedCat, query, followedOnly, warningLettersOnly, sortMode) {
        visibleLimit = 30
    }

    if (showOnboarding) {
        OnboardingScreen(
            initialAgencies = preferredAgencies,
            initialTopics = followedTopics,
            onFinish = { ags, tops ->
                preferredAgencies = ags
                followedTopics = tops
                store.preferredAgencies = ags
                store.followedTopics = tops
                store.onboardingDone = true
                showOnboarding = false
            }
        )
        return
    }

    val activeFilterState = FeedFilterState(
        agency = selectedAgency,
        country = filterCountry,
        dateRange = filterDateRange,
        topic = filterTopic,
        category = selectedCat,
        priority = filterPriority,
    )
    val filteredFeed by remember(items, activeFilterState, preferredAgencies, followedOnly, followedTopics, warningLettersOnly, query, sortMode) {
        derivedStateOf {
            val q = query.trim()
            val nowMs = System.currentTimeMillis()
            val base = items.filter { it ->
                val agOk = if (activeFilterState.agency != null) true
                else preferredAgencies.isEmpty() || it.agency in preferredAgencies
                agOk &&
                    activeFilterState.matches(it, nowMs) &&
                    (!followedOnly || followedTopics.isEmpty() || it.tags.any { t -> t in followedTopics }) &&
                    (!warningLettersOnly || it.isWarningLetter) &&
                    (q.isEmpty() || listOf(it.title, it.snippet, it.source, it.agency, it.category, it.summary, it.tags.joinToString(" "), Feeds.countryForAgency(it.agency))
                        .any { f -> f.contains(q, ignoreCase = true) })
            }
            when (sortMode) {
                FeedSort.LATEST -> base
                FeedSort.PRIORITY -> base.sortedWith(compareByDescending<NewsItem> { it.priority.rank }.thenByDescending { it.publishedMillis })
            }
        }
    }

    // Incremental pagination: automatically load +30 when nearing bottom of Feed.
    val shouldLoadMore by remember(filteredFeed.size, visibleLimit) {
        derivedStateOf {
            val lastVisible = feedListState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            val totalRendered = feedListState.layoutInfo.totalItemsCount
            totalRendered > 0 && lastVisible >= totalRendered - 5 && visibleLimit < filteredFeed.size
        }
    }
    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore) visibleLimit = (visibleLimit + 30).coerceAtMost(filteredFeed.size)
    }

    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var categoryMenu by remember { mutableStateOf(false) }
    var errorDetails by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val closeSearch = { searchOpen = false; query = "" }
    BackHandler(enabled = searchOpen) { closeSearch() }
    BackHandler(enabled = !searchOpen && readerItem == null && !showCalendar && Tab.backTarget(currentTab) != null) {
        Tab.backTarget(currentTab)?.let { currentTab = it }
    }
    LaunchedEffect(searchOpen) { if (searchOpen) focus.requestFocus() }

    val colors = MaterialTheme.colorScheme
    val sem = LocalRegColors.current

    // Overlay ReaderScreen WITHOUT unmounting the Scaffold so LazyListStates keep exact scroll position!
    Box(Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = colors.background,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.background),
                    navigationIcon = {
                        if (searchOpen && currentTab == Tab.Feed) {
                            IconButton(onClick = closeSearch) { Icon(Icons.Default.ArrowBack, contentDescription = "Close search") }
                        }
                    },
                    title = {
                        if (searchOpen && currentTab == Tab.Feed) {
                            BasicTextField(
                                value = query, onValueChange = { query = it },
                                singleLine = true,
                                textStyle = TextStyle(color = colors.onBackground, fontSize = 16.sp),
                                cursorBrush = SolidColor(sem.accent),
                                modifier = Modifier.fillMaxWidth().focusRequester(focus),
                                decorationBox = { inner ->
                                    Box {
                                        if (query.isEmpty()) Text("Search regulatory updates…", color = colors.onSurfaceVariant, fontSize = 16.sp)
                                        inner()
                                    }
                                }
                            )
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                BrandLogo(sizeDp = 30)
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    if (currentTab == Tab.Home) "RegPulse" else currentTab.label,
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = colors.onBackground
                                )
                            }
                        }
                    },
                    actions = {
                        if (currentTab == Tab.Feed && searchOpen) {
                            if (query.isNotEmpty()) {
                                IconButton(onClick = { query = "" }) { Icon(Icons.Default.Close, contentDescription = "Clear search") }
                            }
                        } else if (currentTab == Tab.Home || currentTab == Tab.Feed) {
                            if (currentTab == Tab.Feed) {
                                IconButton(onClick = { searchOpen = true }, modifier = Modifier.size(RegSpacing.minTouchTarget)) {
                                    Icon(Icons.Default.Search, contentDescription = "Search")
                                }
                            }
                            IconButton(onClick = { refresh() }, modifier = Modifier.size(RegSpacing.minTouchTarget)) {
                                Icon(Icons.Default.Refresh, contentDescription = "Refresh feeds")
                            }
                            if (currentTab == Tab.Home) {
                                IconButton(onClick = { showAccount = true }, modifier = Modifier.size(RegSpacing.minTouchTarget)) {
                                    Icon(Icons.Outlined.Person, contentDescription = "Account and profile")
                                }
                            }
                        }
                    }
                )
            },
            bottomBar = {
                Column {
                    HorizontalDivider(thickness = 1.dp, color = sem.border)
                    NavigationBar(containerColor = colors.surface, tonalElevation = 0.dp) {
                        val navColors = NavigationBarItemDefaults.colors(
                            selectedIconColor = sem.accent,
                            selectedTextColor = sem.accent,
                            indicatorColor = sem.accentContainer,
                            unselectedIconColor = colors.onSurfaceVariant,
                            unselectedTextColor = colors.onSurfaceVariant,
                        )
                        for (tab in Tab.bottomTabs) {
                            val icon = when (tab) {
                                Tab.Home -> Icons.Outlined.Home
                                Tab.Feed -> Icons.AutoMirrored.Outlined.List
                                Tab.Guidances -> Icons.Outlined.Star
                                Tab.Change -> ChangeTabIcon
                                Tab.Calendar -> Icons.Outlined.DateRange
                                Tab.More -> Icons.Outlined.Menu
                            }
                            NavigationBarItem(
                                selected = Tab.highlightedBottomTab(currentTab) == tab,
                                colors = navColors,
                                onClick = {
                                    if (tab != Tab.Feed && searchOpen) closeSearch()
                                    if (showCalendar) showCalendar = false
                                    currentTab = tab
                                },
                                icon = {
                                    if (tab == Tab.More && isAdminUser && adminPendingCount > 0) {
                                        BadgedBox(badge = { Badge { Text(adminPendingCount.toString()) } }) {
                                            Icon(icon, contentDescription = "${tab.label}, $adminPendingCount pending users")
                                        }
                                    } else {
                                        Icon(icon, contentDescription = tab.label)
                                    }
                                },
                                label = { Text(tab.label, style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                            )
                        }
                    }
                }
            }
        ) { pad ->
            Box(Modifier.padding(pad).fillMaxSize()) {
                when (currentTab) {
                    Tab.Home -> {
                        val todayStartMs = remember {
                            java.time.LocalDate.now(Feeds.IST).atStartOfDay(Feeds.IST).toInstant().toEpochMilli()
                        }
                        val upcomingEvents = remember(officialEvents, reminders, todayStartMs) {
                            (officialEvents + reminders)
                                .filter { it.dateMillis >= todayStartMs }
                                .sortedBy { it.dateMillis }
                                .take(3)
                        }
                        HomeDashboard(
                            listState = homeListState,
                            userName = userName,
                            items = items,
                            guidances = guidances,
                            upcomingEvents = upcomingEvents,
                            savedItems = items.filter { it.id in savedIds },
                            onOpenSearch = {
                                currentTab = Tab.Feed
                                searchOpen = true
                            },
                        errors = errors,
                        newIds = newIds,
                        sectionPrefs = dashboardPrefs,
                        onSaveSectionPrefs = { p -> dashboardPrefs = p; store.dashboardConfig = p },
                        savedCount = savedIds.size,
                        watchlistCount = watchlist.size,
                        checklistCount = checklists.size,
                        isAdmin = isAdminUser,
                        pendingCount = adminPendingCount,
                        loading = loading,
                        status = status,
                        onRefresh = { refresh() },
                        onOpenItem = { item ->
                            readIds = readIds + item.id
                            store.readIds = readIds
                            readerItem = item
                        },
                        onOpenGuidanceUrl = { u -> openInCustomTab(context, u, dark) },
                        onOpenFeed = {
                            selectedAgency = null
                            warningLettersOnly = false
                            currentTab = Tab.Feed
                        },
                        onOpenFeedWithAgency = { ag ->
                            selectedAgency = ag
                            warningLettersOnly = false
                            currentTab = Tab.Feed
                        },
                        onOpenWarningLetters = {
                            selectedAgency = null
                            warningLettersOnly = true
                            currentTab = Tab.Feed
                        },
                        onOpenGuidances = { currentTab = Tab.Guidances },
                        onOpenCalendar = { showCalendar = true },
                        onOpenMoreSection = { sec ->
                            moreInitialSection = sec
                            currentTab = Tab.More
                        },
                        onOpenAdmin = { showAdmin = true },
                        onOpenWeeklyReport = { showWeeklyReport = true },
                        onOpenAssistant = { showAssistant = true },
                        onOpenCompare = { showCompare = true },
                        onOpenChangeControl = { openChangeTab(null) }
                        )
                    }

                    Tab.Feed -> Column(Modifier.fillMaxSize()) {
                        if (searchOpen && searchHistory.isNotEmpty()) {
                            Row(
                                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                                    .padding(horizontal = RegSpacing.lg, vertical = RegSpacing.xs),
                                horizontalArrangement = Arrangement.spacedBy(RegSpacing.xs),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("Recent:", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                                for (h in searchHistory) {
                                    AssistChip(
                                        onClick = { query = h },
                                        label = { Text(h, style = MaterialTheme.typography.labelSmall) },
                                        shape = RoundedCornerShape(RegRadius.chip),
                                    )
                                }
                                TextButton(onClick = {
                                    store.clearSearchHistory()
                                    searchHistory = emptyList()
                                }) { Text("Clear", style = MaterialTheme.typography.labelSmall) }
                            }
                        }
                        // Agency filter row
                        Row(
                            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = RegSpacing.lg, vertical = RegSpacing.xs),
                            horizontalArrangement = Arrangement.spacedBy(RegSpacing.sm)
                        ) {
                            FilterChip(
                                selected = selectedAgency == null,
                                onClick = { selectedAgency = null },
                                label = { Text("All", style = MaterialTheme.typography.labelMedium) },
                                shape = RoundedCornerShape(RegRadius.chip)
                            )
                            for (ag in Feeds.AGENCIES) {
                                FilterChip(
                                    selected = selectedAgency == ag,
                                    onClick = { selectedAgency = if (selectedAgency == ag) null else ag },
                                    label = { Text(ag, style = MaterialTheme.typography.labelMedium) },
                                    shape = RoundedCornerShape(RegRadius.chip)
                                )
                            }
                            AssistChip(
                                onClick = { showMoreAgenciesDialog = true },
                                label = { Text("More agencies", style = MaterialTheme.typography.labelMedium) },
                                shape = RoundedCornerShape(RegRadius.chip)
                            )
                        }

                        // Compact filter & sort bar
                        Row(
                            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = RegSpacing.lg, vertical = RegSpacing.xs),
                            horizontalArrangement = Arrangement.spacedBy(RegSpacing.sm),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box {
                                FilterChip(
                                    selected = selectedCat != null,
                                    onClick = { categoryMenu = true },
                                    label = { Text(selectedCat ?: "All categories", maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium) },
                                    trailingIcon = { Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    shape = RoundedCornerShape(RegRadius.chip)
                                )
                                DropdownMenu(expanded = categoryMenu, onDismissRequest = { categoryMenu = false }) {
                                    DropdownMenuItem(text = { Text("All categories") }, onClick = { selectedCat = null; categoryMenu = false })
                                    for (c in Categories.ALL) {
                                        DropdownMenuItem(text = { Text(c) }, onClick = { selectedCat = c; categoryMenu = false })
                                    }
                                }
                            }
                            val fCount = activeFilterState.activeCount()
                            FilterChip(
                                selected = fCount > 0,
                                onClick = { showFilterDialog = true },
                                label = { Text(if (fCount > 0) "Filters ($fCount)" else "Filters", style = MaterialTheme.typography.labelMedium) },
                                shape = RoundedCornerShape(RegRadius.chip)
                            )
                            FilterChip(
                                selected = sortMode == FeedSort.PRIORITY,
                                onClick = { sortMode = if (sortMode == FeedSort.LATEST) FeedSort.PRIORITY else FeedSort.LATEST },
                                label = { Text("Sort: ${sortMode.label}", style = MaterialTheme.typography.labelMedium) },
                                shape = RoundedCornerShape(RegRadius.chip)
                            )
                            if (followedTopics.isNotEmpty()) {
                                FilterChip(
                                    selected = followedOnly,
                                    onClick = { followedOnly = !followedOnly },
                                    label = { Text("Followed", style = MaterialTheme.typography.labelMedium) },
                                    shape = RoundedCornerShape(RegRadius.chip)
                                )
                            }
                            FilterChip(
                                selected = warningLettersOnly,
                                onClick = { warningLettersOnly = !warningLettersOnly },
                                label = { Text("Warning Letters", style = MaterialTheme.typography.labelMedium) },
                                shape = RoundedCornerShape(RegRadius.chip)
                            )
                            if (filteredFeed.any { it.id !in readIds }) {
                                TextButton(onClick = {
                                    readIds = readIds + filteredFeed.map { it.id }
                                    store.readIds = readIds
                                }) { Text("Mark all read", style = MaterialTheme.typography.labelMedium) }
                            }
                        }

                        if (errors.isNotEmpty()) {
                            Surface(
                                color = colors.errorContainer,
                                shape = RoundedCornerShape(RegRadius.card),
                                modifier = Modifier.fillMaxWidth().padding(horizontal = RegSpacing.lg, vertical = RegSpacing.xs)
                                    .clip(RoundedCornerShape(RegRadius.card)).clickable { errorDetails = !errorDetails }
                            ) {
                                Column(Modifier.padding(horizontal = RegSpacing.md, vertical = RegSpacing.sm)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.Info, contentDescription = null, tint = colors.onErrorContainer, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("${errors.size} feed(s) had issues", color = colors.onErrorContainer, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                                        Icon(if (errorDetails) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, contentDescription = null, tint = colors.onErrorContainer, modifier = Modifier.size(18.dp))
                                    }
                                    if (errorDetails) {
                                        Spacer(Modifier.height(4.dp))
                                        Text(errors.joinToString("\n"), color = colors.onErrorContainer, style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }

                        val pageItems = remember(filteredFeed, visibleLimit) { filteredFeed.take(visibleLimit) }

                        PullToRefreshBox(isRefreshing = loading, onRefresh = { refresh() }, modifier = Modifier.fillMaxSize()) {
                            when {
                                loading && items.isEmpty() -> LazyColumn(
                                    contentPadding = PaddingValues(horizontal = RegSpacing.lg, vertical = RegSpacing.sm),
                                    verticalArrangement = Arrangement.spacedBy(RegSpacing.sm)
                                ) {
                                    items(5, key = { "skel_$it" }, contentType = { "skeleton" }) { SkeletonCard() }
                                }
                                filteredFeed.isEmpty() -> {
                                    val tgaDown = selectedAgency == "TGA" && items.none { it.agency == "TGA" } && errors.any { it.startsWith("TGA", ignoreCase = true) }
                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        RegEmptyState(
                                            title = when {
                                                tgaDown -> "TGA source currently unavailable"
                                                items.isEmpty() -> "No updates loaded yet"
                                                else -> "No matching updates"
                                            },
                                            message = when {
                                                tgaDown -> "Could not reach tga.gov.au from this network. Pull down to retry or switch to another health authority."
                                                items.isEmpty() -> "Pull down to fetch official regulatory feeds."
                                                else -> "Try clearing one or more filters or adjusting your search query."
                                            },
                                            actionLabel = if (activeFilterState.activeCount() > 0 || query.isNotBlank() || warningLettersOnly || followedOnly) "Clear filters" else null,
                                            onAction = {
                                                selectedAgency = null
                                                selectedCat = null
                                                filterCountry = null
                                                filterDateRange = DateRangeFilter.ANY
                                                filterTopic = null
                                                filterPriority = null
                                                warningLettersOnly = false
                                                followedOnly = false
                                                query = ""
                                            },
                                        )
                                    }
                                }
                                else -> {
                                    val grouped = remember(pageItems, sortMode) {
                                        if (sortMode == FeedSort.PRIORITY) mapOf("Sorted by keyword-based priority" to pageItems)
                                        else pageItems.groupBy { dateHeader(it.publishedMillis) }
                                    }
                                    LazyColumn(
                                        state = feedListState,
                                        modifier = Modifier.fillMaxSize(),
                                        contentPadding = PaddingValues(start = RegSpacing.lg, end = RegSpacing.lg, top = RegSpacing.xs, bottom = RegSpacing.xxl),
                                        verticalArrangement = Arrangement.spacedBy(RegSpacing.sm)
                                    ) {
                                        item(key = "feed_meta", contentType = "meta") {
                                            Text(
                                                "Showing ${pageItems.size} of ${filteredFeed.size} updates · Priority is keyword-based",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.onSurfaceVariant
                                            )
                                        }
                                        for ((header, group) in grouped) {
                                            item(key = "hdr_$header", contentType = "date_header") {
                                                Text(
                                                    header,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = colors.onSurfaceVariant,
                                                    modifier = Modifier.padding(top = RegSpacing.sm, bottom = 2.dp)
                                                )
                                            }
                                            items(group, key = { it.id }, contentType = { "news_card" }) { item ->
                                                val watchHits = remember(item.id, watchlist) { TopicsAndWatch.matchingWatchTerms(item, watchlist) }
                                                SwipeableNewsCard(
                                                    item = item,
                                                    isNew = item.id in newIds,
                                                    isSaved = item.id in savedIds,
                                                    isRead = item.id in readIds,
                                                    watchlistHits = watchHits,
                                                    hasChecklist = item.id in checklists,
                                                    onToggleSave = {
                                                        val nowSaved = item.id !in savedIds
                                                        savedIds = if (nowSaved) savedIds + item.id else savedIds - item.id
                                                        store.savedIds = savedIds
                                                        scope.launch(Dispatchers.IO) {
                                                            currentUser?.uid?.let { uid -> CloudSync.pushBookmark(uid, item.id, nowSaved) }
                                                            if (nowSaved) {
                                                                UsageTracker.recordSave(context, item)
                                                                try {
                                                                    val art = Reader.extractArticle(Feeds.httpGet(item.url), item.url, item.title)
                                                                    if (art.paragraphs.isNotEmpty()) offlineCache.put(item.id, art)
                                                                } catch (_: Exception) {}
                                                            } else {
                                                                offlineCache.remove(item.id)
                                                            }
                                                        }
                                                    },
                                                    onToggleRead = {
                                                        readIds = if (item.id in readIds) readIds - item.id else readIds + item.id
                                                        store.readIds = readIds
                                                    },
                                                    onOpenChecklist = { checklistItem = item },
                                                    onClick = {
                                                        if (query.trim().length >= 2) {
                                                            searchHistory = store.addSearchHistory(query)
                                                        }
                                                        readIds = readIds + item.id
                                                        store.readIds = readIds
                                                        readerItem = item
                                                    }
                                                )
                                            }
                                        }
                                        if (visibleLimit < filteredFeed.size) {
                                            item(key = "load_more", contentType = "load_more") {
                                                OutlinedButton(
                                                    onClick = { visibleLimit = (visibleLimit + 30).coerceAtMost(filteredFeed.size) },
                                                    shape = RoundedCornerShape(RegRadius.button),
                                                    modifier = Modifier.fillMaxWidth().padding(vertical = RegSpacing.sm)
                                                ) {
                                                    Text("Load more (${filteredFeed.size - visibleLimit} remaining)")
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Tab.Guidances -> GuidancesTab(
                        listState = guidancesListState,
                        guidances = guidances,
                        onSetReminder = { g, ms ->
                            val ev = CalendarEvent(
                                id = "rem_" + UUID.randomUUID().toString(),
                                title = "Comment deadline: ${g.title}",
                                dateMillis = ms,
                                agency = g.agency,
                                type = "Reminder",
                                url = g.url,
                                isReminder = true
                            )
                            reminders = (reminders + ev).sortedBy { it.dateMillis }
                            store.saveReminders(reminders)
                            requestNotifPermission()
                            Toast.makeText(context, "Reminder saved in Calendar", Toast.LENGTH_SHORT).show()
                        }
                    )

                    Tab.Change -> ChangeControlScreen(
                        feedItems = items,
                        guidances = guidances,
                        initialAssessmentId = changeControlInitialId,
                        openRequest = changeControlOpenRequest,
                        embeddedInTab = true,
                        listState = changeListState,
                        onOpenLinkedItem = { item ->
                            readIds = readIds + item.id
                            store.readIds = readIds
                            readerItem = item
                        },
                        onBack = { currentTab = Tab.Home },
                    )

                    Tab.Calendar -> CalendarTab(
                        listState = calendarListState,
                        officialEvents = officialEvents,
                        reminders = reminders,
                        onAddReminder = { title, agency, ms ->
                            val ev = CalendarEvent("rem_" + UUID.randomUUID().toString(), title, ms, agency, "Reminder", "", true)
                            reminders = (reminders + ev).sortedBy { it.dateMillis }
                            store.saveReminders(reminders)
                            requestNotifPermission()
                        },
                        onDeleteReminder = { ev ->
                            reminders = reminders.filterNot { it.id == ev.id }
                            store.saveReminders(reminders)
                        }
                    )

                    Tab.More -> RestructuredMoreTab(
                        initialSection = moreInitialSection,
                        savedItems = items.filter { it.id in savedIds },
                        watchlist = watchlist,
                        followedTopics = followedTopics,
                        checklists = checklists,
                        digestUrl = digestUrl,
                        themeMode = themeMode,
                        onChangeThemeMode = onChangeThemeMode,
                        onOpenSavedItem = { item ->
                            readIds = readIds + item.id
                            store.readIds = readIds
                            readerItem = item
                            scope.launch(Dispatchers.IO) { UsageTracker.recordRead(context, item) }
                        },
                        onOpenChecklist = { checklistItem = it },
                        onUnsave = { it ->
                            savedIds = savedIds - it.id
                            store.savedIds = savedIds
                            scope.launch(Dispatchers.IO) {
                                offlineCache.remove(it.id)
                                currentUser?.uid?.let { uid -> CloudSync.pushBookmark(uid, it.id, false) }
                            }
                        },
                        onUpdateWatchlist = { wl -> watchlist = wl; store.watchlist = wl },
                        onToggleTopic = { t ->
                            followedTopics = if (t in followedTopics) followedTopics - t else followedTopics + t
                            store.followedTopics = followedTopics
                        },
                        onSaveDigestUrl = { u -> digestUrl = u; store.digestUrl = u; refresh() },
                        onRequestNotificationPermission = { requestNotifPermission() },
                        onRefreshNow = { currentTab = Tab.Feed; refresh() },
                        onRerunOnboarding = { showOnboarding = true },
                        accountName = userName,
                        accountEmail = currentUser?.email ?: "",
                        userRole = userRole,
                        isAdmin = isAdminUser,
                        pendingCount = adminPendingCount,
                        onOpenAccount = { showAccount = true },
                        onOpenAdminUsers = { adminInitialTab = AccessGate.PENDING; showAdmin = true },
                        onOpenAdminCodes = { adminInitialTab = "codes"; showAdmin = true },
                        onOpenUsageInsights = { showUsageInsights = true },
                        onOpenWeeklyReport = { showWeeklyReport = true },
                        onOpenMarketLibrary = { showMarketLibrary = true },
                        onOpenAssistant = { showAssistant = true },
                        onOpenCompare = { showCompare = true },
                        onOpenChangeControl = { openChangeTab(null) },
                        onOpenCalendar = { showCalendar = true },
                        onCheckForUpdates = {
                            Toast.makeText(context, "Checking for updates…", Toast.LENGTH_SHORT).show()
                            scope.launch(Dispatchers.IO) {
                                val res = runCatching { AppUpdater.check(context, force = true) }
                                withContext(Dispatchers.Main) {
                                    res.onSuccess { upd ->
                                        if (upd != null) availableUpdate = upd
                                        else Toast.makeText(context, "You are on the latest version (v" + AppUpdater.currentVersionName(context) + ").", Toast.LENGTH_SHORT).show()
                                    }.onFailure {
                                        Toast.makeText(context, "Could not check for updates.", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        }
                    )
                }
            }
        }

        if (showWeeklyReport && readerItem == null) {
            BackHandler { showWeeklyReport = false }
            Surface(Modifier.fillMaxSize(), color = colors.background) {
                WeeklyReportScreen(
                    items = items,
                    onOpenItem = { item ->
                        readIds = readIds + item.id
                        store.readIds = readIds
                        readerItem = item
                    },
                    onClose = { showWeeklyReport = false }
                )
            }
        }

        if (showAccount) {
            BackHandler { showAccount = false }
            Surface(Modifier.fillMaxSize(), color = colors.background) {
                AccountScreen(
                    onClose = { showAccount = false },
                    onOpenAdmin = { if (isAdminUser) { showAccount = false; adminInitialTab = AccessGate.PENDING; showAdmin = true } },
                    onNameChanged = { editedName = it }
                )
            }
        }

        if (showAssistant && readerItem == null) {
            BackHandler { showAssistant = false }
            Surface(Modifier.fillMaxSize(), color = colors.background) {
                AssistantScreen(
                    items = items,
                    onBack = { showAssistant = false },
                    onOpenItem = { item ->
                        readIds = readIds + item.id
                        store.readIds = readIds
                        readerItem = item
                    },
                )
            }
        }

        if (showCompare && readerItem == null) {
            BackHandler { showCompare = false }
            Surface(Modifier.fillMaxSize(), color = colors.background) {
                CompareScreen(onBack = { showCompare = false })
            }
        }

        if (showCalendar && readerItem == null) {
            BackHandler { showCalendar = false }
            Surface(Modifier.fillMaxSize(), color = colors.background) {
                Column(Modifier.fillMaxSize().statusBarsPadding()) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = RegSpacing.sm, vertical = RegSpacing.xs),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = { showCalendar = false }, modifier = Modifier.size(RegSpacing.minTouchTarget)) {
                            Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                        }
                        Spacer(Modifier.width(RegSpacing.xs))
                        Text("Calendar", style = MaterialTheme.typography.titleLarge, color = colors.onBackground)
                    }
                    CalendarTab(
                        listState = calendarListState,
                        officialEvents = officialEvents,
                        reminders = reminders,
                        onAddReminder = { title, agency, ms ->
                            val ev = CalendarEvent("rem_" + UUID.randomUUID().toString(), title, ms, agency, "Reminder", "", true)
                            reminders = (reminders + ev).sortedBy { it.dateMillis }
                            store.saveReminders(reminders)
                            requestNotifPermission()
                        },
                        onDeleteReminder = { ev ->
                            reminders = reminders.filterNot { it.id == ev.id }
                            store.saveReminders(reminders)
                        }
                    )
                }
            }
        }

        if (showMarketLibrary && readerItem == null) {
            BackHandler { showMarketLibrary = false }
            Surface(Modifier.fillMaxSize(), color = colors.background) {
                MarketLibraryScreen(onClose = { showMarketLibrary = false })
            }
        }

        if (showUsageInsights && isAdminUser && readerItem == null) {
            BackHandler { showUsageInsights = false }
            Surface(Modifier.fillMaxSize(), color = colors.background) {
                UsageInsightsScreen(onClose = { showUsageInsights = false })
            }
        }

        // Reader overlay (preserves exact underlying LazyColumn scroll position!)
        readerItem?.let { active ->
            LaunchedEffect(active.id) {
                withContext(Dispatchers.IO) { UsageTracker.recordRead(context, active) }
            }
            BackHandler { readerItem = null }
            Surface(Modifier.fillMaxSize(), color = colors.background) {
                ReaderScreen(
                    item = active,
                    isSaved = active.id in savedIds,
                    fontSp = readerFontSp,
                    onFontChange = { sz ->
                        readerFontSp = sz.coerceIn(13, 24)
                        store.readerFontSp = readerFontSp
                    },
                    onToggleSave = {
                        val nowSaved = active.id !in savedIds
                        savedIds = if (nowSaved) savedIds + active.id else savedIds - active.id
                        store.savedIds = savedIds
                        scope.launch(Dispatchers.IO) {
                            currentUser?.uid?.let { uid -> CloudSync.pushBookmark(uid, active.id, nowSaved) }
                            if (nowSaved) {
                                UsageTracker.recordSave(context, active)
                                try {
                                    val art = Reader.extractArticle(Feeds.httpGet(active.url), active.url, active.title)
                                    if (art.paragraphs.isNotEmpty()) offlineCache.put(active.id, art)
                                } catch (_: Exception) {}
                            } else {
                                offlineCache.remove(active.id)
                            }
                        }
                    },
                    onOpenChecklist = { checklistItem = active },
                    onClose = { readerItem = null },
                    currentUid = currentUser?.uid ?: "",
                    currentName = userName,
                    canPostNotes = isAdminUser || userRole.equals("editor", true) || userRole.equals("admin", true),
                    isAdmin = isAdminUser,
                    privateNote = privateNotes[active.id] ?: "",
                    onSavePrivateNote = { txt ->
                        privateNotes = if (txt.isBlank()) privateNotes - active.id else privateNotes + (active.id to txt)
                        currentUser?.uid?.let { uid -> scope.launch(Dispatchers.IO) { CloudSync.pushPrivateNote(uid, active.id, txt) } }
                    },
                    onCommentPosted = {
                        scope.launch(Dispatchers.IO) { UsageTracker.recordComment(active) }
                    }
                )
            }
        }
    }

    checklistItem?.let { ci ->
        ImpactChecklistDialog(
            item = ci,
            existing = checklists[ci.id],
            onSave = { cl ->
                checklists = store.saveChecklist(cl)
                checklistItem = null
                currentUser?.uid?.let { uid -> scope.launch(Dispatchers.IO) { CloudSync.pushChecklist(uid, cl.copy(updatedAtMillis = System.currentTimeMillis())) } }
            },
            onDismiss = { checklistItem = null }
        )
    }

    availableUpdate?.let { upd ->
        val curCode = remember { AppUpdater.currentVersionCode(context) }
        val curName = remember { AppUpdater.currentVersionName(context) }
        UpdateAvailableDialog(
            remote = upd,
            currentVersionName = curName,
            required = AppUpdater.isBelowMinSupported(curCode, upd),
            onDownload = {
                AppUpdater.openDownload(context, upd.apkUrl)
                if (!AppUpdater.isBelowMinSupported(curCode, upd)) availableUpdate = null
            },
            onDismiss = { availableUpdate = null }
        )
    }

    if (showFilterDialog) {
        FeedFilterDialog(
            initial = activeFilterState,
            onApply = { f ->
                selectedAgency = f.agency
                filterCountry = f.country
                filterDateRange = f.dateRange
                filterTopic = f.topic
                selectedCat = f.category
                filterPriority = f.priority
                showFilterDialog = false
            },
            onDismiss = { showFilterDialog = false },
        )
    }

    if (showMoreAgenciesDialog) {
        AlertDialog(
            onDismissRequest = { showMoreAgenciesDialog = false },
            title = { Text("Connected health authorities") },
            text = {
                Text(
                    "Active verified official sources (9):\n" +
                        "• FDA (United States)\n" +
                        "• EMA (European Union)\n" +
                        "• MHRA (United Kingdom)\n" +
                        "• Health Canada (Canada)\n" +
                        "• CDSCO (India)\n" +
                        "• TGA (Australia — availability may vary by network)\n" +
                        "• PMDA (Japan — English RSS feeds)\n" +
                        "• WHO (Global)\n" +
                        "• ICH (Global harmonised guidelines)",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = { TextButton(onClick = { showMoreAgenciesDialog = false }) { Text("Close") } }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeableNewsCard(
    item: NewsItem,
    isNew: Boolean,
    isSaved: Boolean,
    isRead: Boolean,
    watchlistHits: List<String>,
    hasChecklist: Boolean,
    onToggleSave: () -> Unit,
    onToggleRead: () -> Unit,
    onOpenChecklist: () -> Unit,
    onClick: () -> Unit,
) {
    val sem = LocalRegColors.current
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.StartToEnd -> { onToggleSave(); false }
                SwipeToDismissBoxValue.EndToStart -> { onToggleRead(); false }
                else -> false
            }
        }
    )
    SwipeToDismissBox(
        state = dismissState,
        backgroundContent = {
            val dir = dismissState.dismissDirection
            val bg = when (dir) {
                SwipeToDismissBoxValue.StartToEnd -> sem.positiveContainer
                SwipeToDismissBoxValue.EndToStart -> MaterialTheme.colorScheme.surfaceVariant
                else -> Color.Transparent
            }
            val align = if (dir == SwipeToDismissBoxValue.StartToEnd) Alignment.CenterStart else Alignment.CenterEnd
            val label = if (dir == SwipeToDismissBoxValue.StartToEnd) {
                if (isSaved) "Unsave" else "Save"
            } else {
                if (isRead) "Mark unread" else "Mark read"
            }
            Box(
                Modifier.fillMaxSize().clip(RoundedCornerShape(RegRadius.card)).background(bg).padding(horizontal = RegSpacing.lg),
                contentAlignment = align
            ) {
                if (dir != SwipeToDismissBoxValue.Settled) {
                    Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    ) {
        NewsCard(item, isNew, isSaved, isRead, watchlistHits, hasChecklist, onToggleSave, onToggleRead, onOpenChecklist, onClick)
    }
}

@Composable
fun SkeletonCard() {
    val colors = MaterialTheme.colorScheme
    val transition = rememberInfiniteTransition(label = "shimmer")
    val x by transition.animateFloat(
        initialValue = 0f, targetValue = 900f,
        animationSpec = infiniteRepeatable(tween(1100, easing = LinearEasing)), label = "shimmerX"
    )
    val brush = Brush.linearGradient(
        listOf(colors.surfaceVariant, colors.surfaceContainerHigh, colors.surfaceVariant),
        start = Offset(x - 300f, 0f), end = Offset(x, 0f)
    )
    Surface(
        modifier = Modifier.fillMaxWidth().height(132.dp),
        shape = RoundedCornerShape(RegRadius.card),
        color = colors.surface,
        border = regBorder()
    ) {
        Column(Modifier.padding(RegSpacing.md), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.width(120.dp).height(14.dp).clip(RoundedCornerShape(4.dp)).background(brush))
            Box(Modifier.fillMaxWidth().height(18.dp).clip(RoundedCornerShape(4.dp)).background(brush))
            Box(Modifier.fillMaxWidth(0.75f).height(14.dp).clip(RoundedCornerShape(4.dp)).background(brush))
            Spacer(Modifier.weight(1f))
            Box(Modifier.width(160.dp).height(12.dp).clip(RoundedCornerShape(4.dp)).background(brush))
        }
    }
}

@Composable
fun NewsCard(
    item: NewsItem,
    isNew: Boolean,
    isSaved: Boolean,
    isRead: Boolean,
    watchlistHits: List<String>,
    hasChecklist: Boolean,
    onToggleSave: () -> Unit,
    onToggleRead: () -> Unit,
    onOpenChecklist: () -> Unit,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val sem = LocalRegColors.current
    val body = item.summary.ifBlank { item.snippet }
    val readTime = remember(item.id) { estimatedReadingTime(item.title, item.summary, item.snippet) }
    val desc = "${item.agency}. ${item.priority.label}. ${item.title}. ${item.category}. ${Feeds.formatIst(item.publishedMillis)}."

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.background)
            .alpha(if (isRead) 0.70f else 1f)
            .clickable(onClick = onClick)
            .semantics { contentDescription = desc },
    ) {
        Column(
            Modifier.padding(vertical = RegSpacing.md),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // Row 1: Agency label, Priority indicator, category, NEW
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AgencyBadge(item.agency)
                PriorityBadge(item.priority)
                Text(
                    item.category,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (isNew && !isRead) {
                    Box(
                        Modifier.clip(RoundedCornerShape(6.dp)).background(sem.positiveContainer)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Text("NEW", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = sem.positive)
                    }
                }
            }

            // Prominent editorial headline
            Text(
                item.title,
                style = MaterialTheme.typography.titleMedium,
                color = colors.onSurface,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )

            // Compact 2-line excerpt
            if (body.isNotBlank()) {
                Text(
                    body,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // Optional Watchlist / Warning letter CMC tags
            if (watchlistHits.isNotEmpty() || (item.isWarningLetter && item.warningThemes.isNotEmpty())) {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (watchlistHits.isNotEmpty()) {
                        Box(Modifier.clip(RoundedCornerShape(6.dp)).background(sem.importantContainer).padding(horizontal = 6.dp, vertical = 2.dp)) {
                            Text("Watch: ${watchlistHits.joinToString(", ")}", style = MaterialTheme.typography.labelSmall, color = sem.important)
                        }
                    }
                    if (item.isWarningLetter && item.warningThemes.isNotEmpty()) {
                        Box(Modifier.clip(RoundedCornerShape(6.dp)).background(sem.criticalContainer).padding(horizontal = 6.dp, vertical = 2.dp)) {
                            Text("CMC: ${item.warningThemes.take(2).joinToString(", ")}", style = MaterialTheme.typography.labelSmall, color = sem.critical)
                        }
                    }
                }
            }

            // Footer: Date + Reading time + Source + One-tap animated bookmark & compact actions (48dp targets)
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    Feeds.formatIst(item.publishedMillis) +
                        (if (readTime != null) " · $readTime" else "") +
                        " · ${item.source}",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onToggleSave, modifier = Modifier.size(RegSpacing.minTouchTarget)) {
                    AnimatedBookmarkIcon(
                        saved = isSaved,
                        contentDescription = if (isSaved) "Remove bookmark" else "Bookmark",
                        sizeDp = 18,
                    )
                }
                IconButton(onClick = onToggleRead, modifier = Modifier.size(RegSpacing.minTouchTarget)) {
                    Icon(
                        Icons.Default.Check,
                        contentDescription = if (isRead) "Mark unread" else "Mark read",
                        tint = if (isRead) sem.positive else colors.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
                val ctx = LocalContext.current
                IconButton(onClick = { shareNewsItem(ctx, item) }, modifier = Modifier.size(RegSpacing.minTouchTarget)) {
                    Icon(
                        Icons.Default.Share,
                        contentDescription = "Share update",
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
                IconButton(onClick = onOpenChecklist, modifier = Modifier.size(RegSpacing.minTouchTarget)) {
                    Icon(
                        Icons.Default.Edit,
                        contentDescription = "Impact checklist",
                        tint = if (hasChecklist) sem.accent else colors.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
        HorizontalDivider(thickness = 1.dp, color = sem.border)
    }
}
