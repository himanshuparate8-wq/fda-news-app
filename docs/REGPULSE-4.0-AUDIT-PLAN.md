# RegPulse 4.0: Source Code Audit and Implementation Plan (Phase 1)

Date: 30-Dec-2026 (IST). Scope: audit and plan only. No app source, build output, Firebase config or release was changed in this phase.
Baseline: RegPulse 3.3.0 (versionCode 11), /workspace/fda-news-app, package com.fdaranews.app.

Owner decision applied: **no external LLM or API key**. The "AI Regulatory Assistant" is planned as an on-device, keyless assistant (section 5, M3). Nothing in it is presented as AI-generated.

---

## 1. Architecture snapshot

| Area | Current state |
|---|---|
| Language / UI | Kotlin 2.0.21, Jetpack Compose, Material 3 (Compose BOM 2024.12.01), single Activity (MainActivity : FragmentActivity) |
| Build | AGP 8.7.3, Gradle 8.9, compileSdk/targetSdk 35, minSdk 26, release minify + shrinkResources on |
| Dependencies | OkHttp 4.12.0, Jsoup 1.18.3, WorkManager 2.10.0, Glance 1.1.1, Biometric 1.1.0, Browser 1.8.0, Firebase BOM 33.7.0 (Auth, Firestore, Crashlytics), coroutines 1.8.1 |
| Modules | One Gradle module (:app), 30 Kotlin files, ~9,100 lines. Largest: MainActivity.kt 1,255, Screens.kt 1,072, MoreScreen.kt 848, AccessScreens.kt 607, Feeds.kt 506 |
| Navigation | No Navigation library. Tab state (Tab enum: Home, Feed, Guidances, Calendar, More) plus boolean overlay flags (reader, admin, account, weekly report, market library, usage insights) in RegPulseContent (MainActivity.kt:198-1020). Back handled with BackHandler |
| Data | Feeds object (fetch + parsers), Store (SharedPreferences + JSON files: news_cache.json, checklists.json, reminders.json), OfflineArticleCache (LRU files), Firestore via CloudSync, AccessRepo, TeamNotes, UsageTracker |
| Background | DailySyncWorker (24 h, aimed at ~08:00 IST), CriticalAlertsWorker (15 min, quiet hours), Glance widget |
| Backend | Firebase regpulse-app (Spark). Rules in /workspace/regpulse-firebase/firestore.rules (identical to the copy in firebase/) |

Screens/modules reviewed: sign-in / sign-up (invite code) / reset, verify email, pending, blocked, profile error (AccessScreens.kt); Home dashboard (HomeDashboard.kt); Feed with agency/category/sort/search/pagination (MainActivity.kt); Guidances, Calendar, Saved, onboarding, reader, impact checklist (Screens.kt); More and sub-pages Saved, Watchlist, Glossary, Agencies & topics, Notifications, Appearance, Security, Data & storage (MoreScreen.kt); Account; Admin console; Market library; Usage insights; Weekly report; Team notes; Biometric lock; Update dialog; Widget.

### Tests and lint (run on a copy in /tmp/regpulse-audit so the project itself was not built)
- testDebugUnitTest: **47 tests, 0 failures, 0 errors, 2 skipped**. All 9 test classes pass.
- lintDebug: **2 errors, 16 warnings**. Both errors are NewApi: android:windowLightNavigationBar needs API 27 but minSdk is 26 (res/values/themes.xml:7 and res/values-night/themes.xml:7). Warnings: newer dependency versions available, obsolete SDK_INT checks, unused app_name, widget targetCell attributes. Lint's androidTest model first failed offline because androidx.collection 1.4.0 was not cached; it ran once network was allowed.
- No emulator (/dev/kvm missing), so nothing was checked on a device or by screenshot.

---

## 2. Findings by severity

### Critical
None found. No hardcoded credentials, no cleartext HTTP endpoints, XML parsing disables DOCTYPE (XXE protection, Feeds.kt:163), Firestore rules deny by default and scope user data to owners.

### High
1. **External URLs are opened without validation.** openInCustomTab (Screens.kt:47-60) only checks for blank, then passes feed/digest-provided URLs to Custom Tabs or ACTION_VIEW. AppUpdater.openDownload opens apkUrl from version.json with only a startsWith("https://") check. A compromised or malformed feed, digest or version file could hand the user a non-https or non-web scheme. Fix: central SafeUrls allowing only https, rejecting other schemes, and restricting update downloads to github.com / regpulse-app.web.app hosts.
2. **Digest data URL is unvalidated and replaces official items.** More > Data & storage saves any string (MoreScreen.kt:600-618). When set, refresh() replaces the official feed items with the digest JSON (MainActivity.kt:303-315), so unofficial content can appear under agency labels. Fix: require https, show a clear "Digest source" label, never silently overwrite official agency items.
3. **Unbounded downloads and slow failure path.** Feeds.httpGet (Feeds.kt:76-90) reads the whole body into a String with no size cap, and on failure retries with up to 3 user agents, so a dead host can cost ~3 timeouts. Reader/offline downloads of article pages (which may be PDFs) use the same path. Fix: cap body size (e.g. 5 MB), check content type, use one UA plus a fallback only on 403, per-host timeouts.
4. **Lint errors (NewApi) in themes.** res/values/themes.xml:7, res/values-night/themes.xml:7. Low runtime risk on API 26 but lint fails; move the attribute to values-v27.

### Medium
5. **Local data is not cleared on sign-out and is backed up.** android:allowBackup="true" (manifest) with no backup rules; bookmarks, private notes, checklists, watchlist and cached articles stay on the device after sign-out, so the next account on the same phone can see the previous user's local data until cloud sync merges. Fix: backup rules excluding sensitive files; clear or offer to clear user-specific local data on sign-out.
6. **Invite codes are enforced only in the app.** AccessRepo.signUp checks and redeems the code client-side; Firestore rules let any signed-in user create their own pending profile without a code. Impact is limited because admin approval is still required. Optional fix: require a redeemed code in rules (rules change + deploy).
7. **No deep links.** Manifest has only MAIN/LAUNCHER. Notifications open the app but not the item (BackgroundSync.kt notify, CriticalAlerts.kt notifyHigh). Widget tap opens the app, not the headline.
8. **Widget is light-only and refreshes only after app refresh/daily sync.** RegPulseWidget.kt hardcodes light colours; it is not updated by the 15-min critical worker; rows are not individually tappable.
9. **Notifications show content on the lock screen.** No VISIBILITY_PRIVATE / public version. Content is regulatory headlines, but admin sign-up alerts and watchlist terms should be hidden on the lock screen.
10. **Battery/network cost of 15-min polling.** CriticalAlertsWorker fetches 5 sources every 15 minutes (up to 96 runs/day); no conditional requests (ETag / If-Modified-Since), no backoff. True push is not possible on Spark without a server.
11. **Duplicate detection is URL-only.** itemId hashes the canonical URL and strips query strings, which can merge distinct items differing only by query; the same story under two URLs appears twice.
12. **Errors are swallowed.** ~65 catch (_: Exception) blocks; cloud sync, offline download and worker failures leave no trace (no Crashlytics non-fatal logs).
13. **Dark-mode mismatch in browser toolbar.** RegPulseContent uses isSystemInDarkTheme() (MainActivity.kt:208), as do Screens.kt:206/557/676, ignoring the in-app Light/Dark choice.
14. **Dashboard "Checklists" quick chip goes to the wrong place.** HomeDashboard.kt calls onOpenMoreSection("Settings"), which MoreScreen maps to the More home page (MoreScreen.kt:108).
15. **Touch targets below 48 dp.** Card action icons are 36 dp (MainActivity.kt, Screens.kt, TeamNotes.kt).

### Low
16. Dead code: MoreTab in Screens.kt:848 is unused (replaced by RestructuredMoreTab).
17. No responsive layout logic: no window-size classes; tablets/landscape/foldables get a stretched phone layout.
18. Storage is JSON files + SharedPreferences; fine for current volume, but full-file rewrites on cache save. Room only if document search/diff storage grows.
19. Feeds are text-only, so image caching is not a current bottleneck.
20. Startup runs cache load, cloud sync, full fetch and update check on launch; can be parallelised/deferred.
21. Skeleton loading exists only for Feed and Home first load; empty/error states are basic outside the Feed.
22. TGA/PMDA shown as "not connected" in the "More agencies" dialog (MainActivity.kt ~1000).
23. ProGuard keeps all com.fdaranews.app.** classes (no obfuscation). Acceptable; no secrets in code.

### Already good (keep)
Light/dark/system theme with navy palette (DesignSystem.kt), spacing/radius tokens, priority badges, pagination with preserved scroll, skeleton cards, pull-to-refresh, offline article LRU cache, quiet hours, biometric lock with 5-min relock, Crashlytics user id = UID only, release signing from keystore.properties (permissions 600).

---

## 3. Source check: TGA, PMDA, ICH (30-Dec-2026)

| Agency | Result | URLs |
|---|---|---|
| ICH | **Available.** RSS 2.0, 10 items, latest 15-Dec-2026 ("ICH Releases Two Draft Guidelines for Public Consultation...") | https://ich.org/feed/ (linked from https://ich.org/ as application/rss+xml). https://ich.org/news-events/news/ and https://ich.org/guidelines-products/ return 200 HTML |
| PMDA | **Available.** RSS 1.0 (RDF) feeds linked from https://www.pmda.go.jp/english/, English titles. The parser already accepts RDF roots (Feeds.kt parseRss) but needs fixture tests | https://www.pmda.go.jp/rss_008.xml (Top All, 22 items), https://www.pmda.go.jp/rss_011.xml (Reviews), https://www.pmda.go.jp/rss_013.xml (Safety Measures), https://www.pmda.go.jp/rss_012.xml (Standards/JP), https://www.pmda.go.jp/rss_009.xml (International). https://www.pmda.go.jp/english/rss_001.xml returns 404 |
| TGA | **Feeds exist, but not reachable from this box.** curl and wget from the box fail for www.tga.gov.au (HTTP/2 INTERNAL_ERROR or timeout) with all three app user agents. The same URLs fetched through the web-fetch service returned valid RSS with current items (latest 21-23 Dec 2026) | https://www.tga.gov.au/feeds/article/news.xml, https://www.tga.gov.au/feeds/guidance.xml, https://www.tga.gov.au/feeds/alert.xml (listed on https://www.tga.gov.au/news/email-subscriptions/rss-feeds). Reachability from phones must be checked on the owner's phone |

TGA and PMDA feeds also cover devices/IVD, so apply the existing medicine relevance filter (Categories.isAgencyMedicineRelated).

---

## 4. Hard constraints

- **AI / LLM key:** none will be used (owner decision). No key is embedded, requested or stored. All assistant features run on device with deterministic methods. Gemini Nano / ML Kit GenAI is a possible future option on supported phones only.
- **Push notifications:** server-sent FCM needs a trusted sender (Cloud Functions = Blaze, or another server). On Spark, notifications stay WorkManager polling (15-min minimum for periodic work). Plan: keep polling, make it cheaper (conditional requests, backoff), keep quiet hours, and describe it in the UI as "checks every 15 minutes".
- **PDF/DOCX text extraction on device:** DOCX is a ZIP of XML and can be parsed with built-in APIs. PDF text extraction needs a library (e.g. PdfBox-Android, Apache 2.0, adds a few MB), because Android's PdfRenderer only draws pages. Scanned PDFs without a text layer need OCR (not planned). Page references are available for PDF; DOCX has no fixed pages, so references use section/paragraph numbers.
- **Diff:** a rule-based paragraph/sentence diff (Myers algorithm, pure Kotlin, no new dependency) works for text documents; tables in PDFs extract imperfectly.
- **Not verifiable without a device:** visual QA, dark-mode appearance, tablet layouts, widget refresh timing, notification delivery and lock-screen behaviour, biometric prompt, battery use, install/update flow, TGA reachability from Indian mobile networks.

---

## 5. Module-by-module plan

Each module ends with unit tests, lint and a signed release candidate APK for the owner to try. Existing features stay.

### M1: Foundation, security, performance, theme polish (effort: medium, risk: low)
- SafeUrls validator for Custom Tabs, share, update download, digest URL (High 1-2).
- Response size cap, content-type check, smarter UA fallback, per-source timeouts (High 3).
- Fix lint NewApi errors (High 4); backup rules; option to clear user-local data on sign-out (Medium 5).
- In-app theme choice for Custom Tab colours (13); 48 dp touch targets (15); remove dead MoreTab (16); fix Checklists chip (14).
- Crashlytics non-fatal logging instead of silent catches, no personal data (12).
- Conditional requests (ETag/Last-Modified); duplicate detection by URL + normalised title (10, 11).
- Theme: keep navy palette; refine dark surfaces; shared empty/error components; skeletons on all list screens; width-aware layout (single column on phones, list-detail on >= 600 dp).

### M2: Dashboard, filters, agencies (effort: medium-high, risk: medium)
- Add ICH (ich.org/feed) and PMDA (rss_008, or 011 + 013) with fixtures and parser tests; add TGA with a graceful "source unavailable" state if the phone cannot reach it.
- Customisable Home: Latest intelligence, Important announcements, Agency-wise updates, Priority alerts, Recent guidelines, Bookmarks, Assistant shortcut; show/hide and reorder, stored locally.
- Filters: agency, country (derived from agency), publication date range, topic (existing 12 topics), document category (existing 9 categories), priority; filter sheet + active-filter chips.
- Every card/reader shows source, publication date and official link; "Date unknown" shown honestly.

### M3: On-device Regulatory Assistant, keyless (effort: medium-high, risk: medium)
No external AI. Every output is labelled by origin.
- **Extractive summaries:** key sentences from the official article text (Reader.kt extraction), scored by keywords/position; labelled "Extracted from source" with the official link.
- **Explain simply:** glossary-based explanations (Glossary.kt) of terms in the text, labelled "Glossary explanation".
- **Cross-agency comparison view:** table from fetched items and the market library, grouped by topic/agency, each cell linking to its official source; empty cells say "No item found in RegPulse sources", never "no requirement".
- **Pathways and submission checklists:** curated templates in app assets, labelled "General template, not an agency requirement", linking official pages where verified.
- **Impact hints:** existing impact checklist + keyword priority, labelled "Rule-based suggestion".
- **Document Q&A:** user picks PDF/DOCX/TXT with the system file picker; text extracted and stored on device; keyword/BM25 search returns matching passages with page (PDF) or paragraph (DOCX) references.
- Guardrails: no generated claims, no invented references; every reference comes from a fetched item, an uploaded document or a bundled verified link.
- Future option only: Gemini Nano via ML Kit GenAI on supported devices.

### M4: Regulatory Change Intelligence (effort: medium, risk: medium)
- Compare two versions (uploaded files, or two saved/offline articles).
- Rule-based paragraph/sentence diff: added, deleted, modified (word-level highlight), section headings tracked.
- Side-by-side on wide screens; stacked before/after on phones.
- Change summary: counts, plus changed "shall/must/should" sentences flagged as potential requirement changes; impact notes labelled "Rule-based suggestion, review against the official document".
- Export/share comparison as PDF (existing PdfDocument approach).

### M5: Android features (effort: medium, risk: low-medium)
- Deep links: regpulse://item/<id>; notification and widget taps open the item.
- Search history: recent searches stored locally, clear-all.
- Widget: dark-mode colours, per-row tap, refresh after critical worker when new items arrive, optional agency/critical filter, "updated at" time.
- Background: cheaper critical polling (conditional requests, backoff), keep quiet hours; lock-screen privacy for notifications.
- Keep offline articles, bookmarks, share; add sharing of assistant results/comparisons.

### M6: QA and release (effort: low-medium, risk: low)
- Unit tests (ICH/PMDA/TGA parser fixtures, URL validator, diff, extractive summary, document search), lint clean, signed release with the existing keystore (same signature as 3.1+, updates in place).
- versionCode 12, versionName 4.0.0. Publish to GitHub release only after owner approval.
- Owner device checklist: update over 3.3, dark mode, dashboard customise, filters, assistant, diff, widget, notifications, deep link, tablet/landscape if available.

---

## 6. Decisions needed from the owner

1. **TGA:** include TGA even though this box cannot reach tga.gov.au (phones may)? Recommended: yes, with a clear "source unavailable" state, confirmed on your phone.
2. **Notifications:** keep 15-minute polling (free Spark) instead of true push (paid Blaze + server)? Recommended: keep polling, made more battery-efficient.
3. **PDF support for uploads/diff:** add PdfBox-Android (Apache 2.0, APK grows by a few MB) plus DOCX/TXT? Recommended: yes, PDF + DOCX + TXT.
4. **Placement of Assistant and Compare:** under Tools in More plus a Home shortcut, keeping the 5 tabs? Recommended: yes.

(The AI key question is settled: no external key.)
