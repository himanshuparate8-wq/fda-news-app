# RegPulse (Android)

Debug APK: `RegPulse-1.3.apk`, version 1.3.0 (applicationId com.fdaranews.app, minSdk 26, targetSdk 35).

Reads 5 official FDA RSS feeds on the phone (CDER, CBER, MedWatch, Press Releases, Recalls), filters press/recall items to drug-related ones, classifies by the digest project's keyword rules into 9 categories, and shows them newest first with category chips, search, pull-to-refresh, NEW badges, and an offline cache. Tapping a card opens the FDA page.

Optional: Settings > "Digest data URL" loads a news.json (array or {"items":[...]}) with fields title, summary, impact, category, url, date. If it fails, the app falls back to the FDA feeds.

Build: `ANDROID_HOME=/opt/android-sdk ./gradlew assembleDebug`
Tests: `LIVE_FDA=1 ./gradlew testDebugUnitTest` (LIVE_FDA=1 also fetches the real feeds)

Note: this debug APK is signed with the local debug key on the build machine, which differs from the key used for the RupeePulse APKs.

# Version 1.1.0

APK: RA-News-1.1.apk. Version 1.1.0 adds four Health Canada feeds (drug products, Prescription Drug List, electronic submissions, health product recalls) and three EMA feeds (news, regulatory guidelines, new human medicines), with an agency filter. TGA was skipped because its official feeds could not be reached from the build computer.

# Version 1.2.0

APK: RA-News-1.2.apk. Teal, ad-free redesigned interface, new launcher icon and in-app browser reading.

# Version 1.3.0 — RegPulse

APK: RegPulse-1.3.apk. Renamed to RegPulse. The package name is unchanged so this version installs over previous versions.

# Version 2.0.0 — RegPulse

APK: RegPulse-2.0.apk. Adds bottom navigation (Feed, Guidances, Calendar, Saved, More), Guidance Library, 12 topic auto-tags, Warning Letter / 483 watch with keyword-based CMC themes, Watchlist with daily WorkManager alerts, Regulatory Calendar (FDA Advisory Committees, EMA Events, user reminders; no PDUFA dates), Impact Checklist + CSV export, 45-term RA Glossary, Dashboard header, Swipe actions, Reader mode with Jsoup, Glance home screen widget, and Onboarding.

# Version 2.1.0 — Accounts and admin approval

APK: RegPulse-2.1.apk (versionCode 6). Everyone must create an account (email + password), verify their email, and wait for approval by the super user (himanshu.parate8@gmail.com). New accounts start as "pending". The super user always has access and sees Admin · User access in More > Settings, where users can be approved, blocked, unblocked or removed. A badge on the More tab shows how many accounts are pending. Sign out is in More > Settings > Account.

Firebase project: regpulse-app (https://console.firebase.google.com/project/regpulse-app/overview). Email/Password sign-in and Cloud Firestore are enabled. The Firestore rules are in firebase/firestore.rules; redeploy with `cd firebase && npx firebase-tools deploy --only firestore`.

Note: "Remove" deletes the user's access record in Firestore, not their sign-in account (that needs the Firebase Admin SDK). If a removed user signs in again, they come back as pending. Use "Block" to keep someone out.

# Version 2.1.1

APK: RegPulse-2.1.1.apk (versionCode 7). If a verification email link shows an error, copy the link from the email and paste it into the verification screen in the app.

# Version 3.0.0 — Premium Redesign, MHRA Feeds & Performance

APK: RegPulse-3.0.apk (versionCode 8, versionName 3.0.0).
- Access control: Non-admin users no longer require email verification (sign up -> pending -> admin approval). Admin (himanshu.parate8@gmail.com) still requires a verified email with the in-app link-paste fallback.
- Design system (DesignSystem.kt): Deep Navy (#14243A), Slate (#64748B), Soft White (#F8FAFC), White (#FFFFFF), Borders (#E2E8F0), Accent (#3478F6), semantic Green/Amber/Red/Blue, dark mode, 8dp cards with 1dp borders, 6dp chips, updated navy adaptive launcher icon & Glance widget.
- Navigation & Dashboard: 5 bottom tabs (Home, Feed, Guidances, Calendar, More; Saved accessible via Home quick access and More). Home dashboard in one LazyColumn with welcome greeting, summary metrics, quick-access chips, important alerts, latest updates (5), and recent guidelines (5).
- Feeds & Priority: Added 3 verified MHRA (UK) GOV.UK Atom feeds alongside FDA, EMA, and Health Canada. Rule-based keyword Priority badges (Critical / Important / Info), monochrome agency code badges, sort toggle (Latest / Priority), incremental pagination (30 items at a time), OkHttp 10 MB disk HTTP cache, preserved scroll states across tabs and Reader overlay, structured Reader with headings and collapsible sections.

# Version 3.1.0 — Weekly Report, CDSCO/WHO, Cloud Sync, Team Notes, Admin Upgrades, Crashlytics, Biometrics & Release Build

APKs: RegPulse-3.1-release.apk (minified, shrunk, release-signed; main deliverable) and RegPulse-3.1-debug.apk (versionCode 9, versionName 3.1.0).
- Weekly intelligence report: 7-day summary by agency/category + top Critical/Important items, in-app screen from Home quick access, PDF export via PdfDocument + FileProvider, optional Monday 9 AM IST WorkManager notification.
- Share button on every Feed card and Reader top bar ("Headline — Agency — date
short description
link
via RegPulse").
- CDSCO (India) Public Notices & Alerts + WHO Newsroom API & Medical Product Alerts verified and added (6 active agencies: FDA, EMA, MHRA, Health Canada, CDSCO, WHO).
- Cloud sync: private per-user Firestore subcollections (users/{uid}/bookmarks, /checklists, /notes) merged by updatedAt, migrating local data on first sync.
- Team notes: shared notes/{itemId}/comments thread in Reader (viewers read-only, editors/admin post, own/admin delete).
- Admin upgrades: invite codes (single/multi-use, create/copy/revoke/delete, required on sign-up, admin exempt), Viewer/Editor roles, hourly throttled lastActive timestamp.
- Firebase Crashlytics (UID-only user ID, no email) + Biometric app lock (Settings toggle, off by default, locks on cold start and after 5 min in background, device-credential fallback).
- Release signing: keystore stored at keystore/regpulse-release.jks (git-ignored, backed up outside repo). Uninstall prior debug-signed builds once before installing the release APK.

# Version 3.2.0 — Account

APK: RegPulse-3.2-release.apk. Adds an Account screen at the top of More, showing profile details and allowing users to edit their display name, change their password, send a password reset email, and sign out. Settings links to this screen.

# Version 3.3.0 — Market Library, Critical Alerts, Usage Insights, Offline Articles & Restructured More

APK: RegPulse-3.3-release.apk (versionCode 11). Adds Market requirement library (bundled JSON, searchable), 15-min WorkManager critical safety alerts with quiet hours, admin-only new sign-up alerts, aggregate Firestore Usage insights (admin-only), in-app update check via Firebase Hosting (regpulse-app.web.app/app/version.json) with scripts/publish_release.sh, offline LRU saved articles cache (50 articles / 20 MB), and restructured More & Preferences separating user settings from the Admin console.
