# Design

## Context

The baseline is `f55a532` (1.5.6). One `:app` module uses Gradle 8.9, AGP 8.7.2, Kotlin 2.0.21, Java 17, Compose BOM 2024.10.01, minSdk 26 and compile/target 35. There are 54 production Kotlin files and 28 JVM/Robolectric test files. No instrumentation source set or published OpenSpec capability exists.

| Area | Finding in the current tree | Consequence |
| --- | --- | --- |
| Entry | `MainActivity` accepts `friction_pkg` and numbered tabs. Setup can skip profile or require Device Admin. | An intent can reach a second pass path. Reordering tabs breaks older links. |
| Observation | `HybridGuardService` usually runs only when Accessibility disconnects. It polls a 12-second resume history on main. Both services evaluate rules. | Long visits disappear, previous targets stay dismissed and two missing roots can remove a block. |
| Locks | `FocusPrefs` evaluates legacy daily hours alongside migrated weekday slots. Dashboard and boundary receiver both handle completion. | Weekends can lock unexpectedly. Breaks inherit work locks and alerts can duplicate. |
| History | `FocusStatsStore` caps streaks at 14 days and drops the attempt package. `InsightsTab` refreshes from its own snapshot. | Per-app attempts and hourly history cannot be reconstructed from totals. |
| Services | Four platform notification builders use a padlock vector. VPN startup loads 153,692 asset lines synchronously. Backup is disabled. | Notification styling diverges, startup stalls and reinstall loses private storage. |

## Goals / Non-Goals

Keep one authoritative policy and one session history, with fast immutable reads for services and screens. Preserve package identity, Android compatibility and user control. Exclude device-owner privileges, covert Accessibility, third-party security workarounds, remote analytics, release publishing and claims about activity Android cannot expose.

## Decisions

### 1. Reconcile earlier changes explicitly

The related paths are pending deltas, so this change uses ADDED requirements. Before archiving, reconcile overlapping sections against the then-current inventory.

- `master-toggle-and-banking-compatibility` permits switching off during locks. Current code and `FocusPrefsReliabilityTest` reject it. Keep the tested lock rule, add finite recovery, and keep an already-off master authoritative.
- `harden-protection-and-onboarding` calls for mandatory setup and broad tamper interception. Adopt feature-specific grants and Strict-only, positively identified protection. General Settings and repair stay usable.
- `production-reliability-student-personalization` treats Usage Access as optional fallback. Promote it to the general observation source. Retain timed Banking and Travel Pause, exact package exemptions, subjects, exams, toolbox, tone, reminders and channel IDs.

### 2. One policy, two narrowly scoped inputs

Promote `HybridGuardService` to a user-started foreground app guard. Replace the latest-resume lookup with a serialized `UsageAccessMonitor` cursor over [usage events](https://developer.android.com/reference/android/app/usage/UsageEvents.Event). Deduplicate overlapping queries, track resume/pause/stop per activity, support API 26–28 foreground/background events and invalidate stale evidence on clock changes, screen lock or reboot. Query on IO only while interactive and authorized. Start with 250 ms near transitions and up to 1 s while stable. Wake immediately on policy, pass and boundary changes. Measure latency and battery on device.

Feed a shared, pure `LockPolicy` an immutable snapshot. Resolve essential handlers using system roles, defaults, trusted system activities and exact OEM fallbacks. Recompute on package/default changes, resume and import. Exclude protected packages in pickers, at write time and again at decision time. Keep payment and railway IDs exact. Exempt installed sensitive packages from VPN routing where supported. Never persist their usage or read their screens.

Constrain XML defaults and `AccessibilityServiceScopeBuilder` to enabled video and browser packages. Disable event delivery when idle, since [a null package filter watches everything](https://developer.android.com/reference/android/accessibilityservice/AccessibilityServiceInfo#packageNames). Reject out-of-scope and conflicting signals before acquiring content. Verify focused window identity and bounds where safe, with no general root sweep. Coalesce content bursts with a trailing check. Extract only matching feed identifiers or an unfocused URL host. Recheck after navigation and verify feed exit before counting it. Timed user-requested [service disablement](https://developer.android.com/reference/android/accessibilityservice/AccessibilityService#disableSelf()) ends with a reminder to reconnect.

Keep Android Settings usable. During Strict Lock, a verified visit to a dedicated clock or Private DNS panel can trigger one reminder when relevant. Skip reminders during repair. Never infer an app from a generic Settings activity or automate Android controls.

### 3. One intervention and one clock

Let a single controller own the target, encounter ID, policy revision, pause deadline and host. Prefer `TYPE_APPLICATION_OVERLAY` for general rules. Use `TYPE_ACCESSIBILITY_OVERLAY` from a connected service for scoped filters or authorized display fallback. Reuse one themed Compose view with explicit lifecycle and saved-state owners. Dispose it on detach. Guard add, update and removal against token, permission and detached-view failures, cancel stale callbacks and retry only with fresh evidence.

Keep the intervention through unconfirmed exits. A missing root alone grants nothing. On ambiguity recheck promptly, retain the policy, yield the surface to protected flows and remove stale coverage if the target can no longer be established. Bound split-screen interventions to verified bounds. Recheck PiP on focus or expansion. Preserve system edges. Revalidate target, elapsed 15 seconds and policy revision before issuing an in-memory five-minute pass. Expire it on deadline, stronger policy, process loss or reboot. Remove the exported intent path to pass creation.

Use one session coordinator for UI, services, receivers and notification actions. Store phase ID, planned duration, subject, goal, boot identity, elapsed deadline and bounded reboot checkpoint. Within a boot use elapsed time, avoiding the current maximum of wall and elapsed waits. Rebase once per boot, cap by last valid remaining time and separate configured cooldown from remaining duration. Keep only minimal runtime markers in device-protected storage before unlock. Reconcile the full record after unlock.

Compute all windows from one migrated slot list using local civil time with explicit gap and repeated-hour boundaries. Union matching intervals before notifying. Detect continuous weekly coverage, including chained windows, and persist a confirmed 15-minute recovery deadline independent of boundary callbacks. Honor concurrent strict cooldown and locked work. Suspend affected windows at release while keeping their definitions.

Claim a phase completion, record credit at its actual end and schedule the next phase as one durable transition. Dispatch idempotent alarm and notification effects after commit. Ignore stale IDs. Reconcile after startup, boot, replacement, clock, zone, date, exact-access changes and late delivery. Fall back to inexact alarms with visible timing status. Keep receiver work bounded with guaranteed completion.

### 4. Transactional history and recovery

Use Room with Kotlin-compatible KSP for versioned user records, rules, slots, session IDs and daily, hourly and package aggregates. [Transactions](https://developer.android.com/reference/androidx/room/Transaction) provide atomic restore and completion across records that currently span four independent preferences. Separate transient runtime state from portable records. Publish immutable flows from committed data, derive visible elapsed time locally and deduplicate overlapping usage intervals. Split at local boundaries and retain historical dates. Preserve legacy totals as unattributed where detail is absent.

Enable `allowBackup`, `fullBackupContent` and `dataExtractionRules`. In `res/xml/backup_rules.xml` and `data_extraction_rules.xml`, allow only a versioned, sanitized portable snapshot generated from migrated preferences and Room in a consistent read. Publish via [AtomicFile](https://developer.android.com/reference/android/util/AtomicFile) in private files. Exclude raw databases, legacy preferences, protected storage and secrets by default. Use Android's encrypted transport conditions where available, separate cloud and device-transfer rules and test the [25 MB system limit](https://developer.android.com/identity/data/autobackup). Check for restored data before initializing defaults.

Offer the [system folder picker](https://developer.android.com/training/data-storage/shared/documents-files) for local Documents/FocusGuard. Persist permission for this install. A unique WorkManager job coalesces committed revisions, retries transient failures and reports pending, verified and needs-access states. Never write defaults over a discovered backup. Store a versioned JSON envelope with authenticated metadata and an encrypted payload. Use platform [authenticated encryption](https://developer.android.com/privacy-and-security/cryptography) with AES-256-GCM, a fresh nonce and a passphrase-derived key using salted PBKDF2-HMAC-SHA256 with versioned, bounded parameters. Protect the reusable key locally with Android Keystore and exclude it from backup. The passphrase independently recovers the key after reinstall. Explain that a forgotten passphrase cannot decrypt the file.

Shared document providers differ in rename support. Write a new generation, close, reopen, authenticate and validate it before promotion. Retain the prior verified file. Ignore partial generations. Bound input size, parse strictly, migrate sequentially, validate dates, ranges, IDs, exemptions and references, then preview replacement. Recheck settings and lock state at commit. Preserve conflicting live history separately and export only committed snapshots. Commit in one transaction, reconcile alarms and invalidate caches once. Use the same import path for Android restore and require renewed access before automatic exports resume.

### 5. Compose and lifecycle

Use the platform-compatible splash API, lifecycle-aware state collection and stable named destinations. Translate legacy indices 0–4 to Block apps, Study Mode, Insights, Block web and Settings. Consume navigation once after setup on cold or warm launch. Replace dashboard polling and duplicated banners with per-screen flows, visible timer ticks and one actionable status. Reuse the profile editor during setup. Track OEM confirmation only after returning and explicitly confirming, independently of battery and admin.

Use a restrained ink and teal palette, amber for waits, aligned timer digits, 4/8/12/16/20/24 dp spacing, hairline dividers and a shield motif. Use safe drawing insets once, `imePadding()`, one primary scroll container, a navigation rail at wider widths and measured stacking at large fonts. Standardize information chips and responsive dialog or sheet actions. Animate only visible state transitions, tab springs, live rings and the pause breath. Draw accessible charts with Compose Canvas and equivalent text.

Move package queries, icons, JSON, usage aggregation and blocklist loading to `Dispatchers.IO`. Invalidate bounded caches on package, locale and rule changes. Use stable lazy keys and `remember` for expensive derivations. Release nodes, children, parents, search results, window roots and windows in finally paths, recycling on older APIs and dropping references [from API 33](https://developer.android.com/reference/android/view/accessibility/AccessibilityNodeInfo#recycle()). Cancel service jobs, receivers, callbacks and animations on teardown.

### 6. DNS and notification delivery

Start foreground status promptly, load the blocklist once outside the VPN lock and publish only a complete immutable matcher. Precompile custom patterns, normalize hosts consistently and apply policy before cache lookup. Keep bounded IPv4/IPv6 forwarding, [network callbacks](https://developer.android.com/reference/android/net/ConnectivityManager#registerNetworkCallback(android.net.NetworkRequest,%20android.net.ConnectivityManager.NetworkCallback)) with `ACCESS_NETWORK_STATE`, fallback resolvers and deterministic cleanup after failed establishment, worker exit or revocation.

Route both services and all alerts through `FocusNotifier` and a single `NotificationCompat.Builder` factory. Always call `.setSmallIcon(R.drawable.ic_stat_focusguard)` and `.setColor(ContextCompat.getColor(context, R.color.notification_accent))`. Replace the padlock vector with a 24 × 24 dp white shield with transparent negative space. Add matching mdpi through xxxhdpi PNGs only for reproduced rendering failures. Declare [default icon and color metadata](https://firebase.google.com/docs/cloud-messaging/android/receive-messages) using the two messaging resource keys. Local builders apply both explicitly. No messaging SDK is required.

| Channel group | New-install importance and category |
| --- | --- |
| Active Focus Timer | LOW progress for work and break countdowns, HIGH reminder at completion |
| Protection Shield/VPN | LOW service for guard and VPN, DEFAULT reminder for banking pause expiry |
| Schedule Transitions | DEFAULT reminder with Open Schedule |
| Smart Nudges | LOW reminder for check-ins, blocks and nudges, DEFAULT reminder for recap |
| App Updates | DEFAULT reminder opening Releases |

Preserve existing [channel choices](https://developer.android.com/develop/ui/compose/notifications/channels). Use private visibility, redacted previews, fixed short titles and BigTextStyle or InboxStyle. Use a system countdown chronometer, immutable distinct PendingIntents and phase-checked controls. Keep large icons optional. Cap visible block children at three, update a stable [group summary](https://developer.android.com/develop/ui/views/notifications/group) and clean up on dismissal. Keep five-minute package throttling separate from statistics.

## Risks / Trade-offs

- [Third-party security checks] → Test scoped Accessibility and Usage Access alone. Record refusals separately. Never promise that a bank will accept an enabled service.
- [Delayed evidence or restricted overlays] → Recheck on each available signal, expose degraded status and prioritize emergency access. Android can [change overlay visibility](https://developer.android.com/reference/android/view/WindowManager.LayoutParams#TYPE_APPLICATION_OVERLAY). Force-stop, hidden private tabs, external encrypted DNS and OEM process kills preclude an absolute guarantee.
- [Export unavailable] → Show last verified time and retry. A reinstall can recover only a successfully saved generation. Folder permission, passphrase and file selection are separate from Android backup.

## Migration Plan

1. Capture upgrade fixtures from `focus_guard_prefs`, `focus_guard_personalization`, `focus_guard_student_planner` and `focus_guard_stats`. Prefer migrated weekday slots. Keep `focus_guard_updates` and device grants local. Import once transactionally, retaining originals until verification.
2. Switch readers, alarms and service ownership together. Reconcile a running local session on upgrade. Exclude that runtime state on reinstall. Preserve configured features and report missing grants before resumption.
3. Verify upgrade and clean installation before release. On migration failure roll back the transaction and preserve source data. For regressions after adoption ship a compatible corrective build using the last verified snapshot, without destructive database fallback or blind downgrade.

## Physical-device verification

Use a disposable test profile and synthetic data. Record device, OS, app version, permissions and outcomes. Never capture payment content, submit a transaction, book a ticket or dial emergency services.

1. Grant Usage Access and overlay permission. Block a test app. Enable scoped Accessibility, then alternate between that app, IRCTC, PhonePe, Google Pay and Paytm. Check for stale overlays and sensitive history. Repeat with Banking and Travel Pause, confirm the test app still blocks and check the reconnect reminder.
2. With one Block and one Pause rule, alternate rapidly via Recents ten times. Rotate, open the shade, lock/unlock, switch split panes and expand PiP. Confirm one intervention on each confirmed return. Wait 15 seconds, accept a pass and leave the app open for five minutes. Repeat with a schedule starting during the pass. Verify essential apps and ordinary Settings stay usable.
3. Add `example.org`, enable the shield and open normal and private tabs with routed DNS. Confirm denial, then open `example.com` and confirm access. Switch Wi-Fi to mobile data. Check all three feed filters and ordinary long videos.
4. Disable nudges. Start a one-minute labeled session, leave the app, cause two distinct attempts and one feed exit, then return to Insights. Verify counts, hourly bar, one completion and no break credit. Reach 15 completed minutes and verify the calendar. Reboot mid-session and test clock and zone changes on the test phone.
5. Disable cloud backup on the test profile. Set a name, target, two windows, app and domain rules and history. Choose a local folder, save the recovery passphrase separately and wait for verified export. Change a rule and verify a new generation. Uninstall and reinstall the same signed build. Restore from welcome, compare every section and recheck grants. Repeat in Settings with a truncated copy and wrong passphrase. Confirm no changes.
6. Test light/dark, keyboard, reduced motion, 320 dp, tall, landscape, split windows and 1.3×/2× text. Inspect shield, countdown, grouped alerts, muted channels and cold/warm actions on Pixel, Samsung One UI, Xiaomi HyperOS/MIUI, Oppo ColorOS, OnePlus OxygenOS and Vivo Funtouch OS. Report untested combinations explicitly.

## Follow-up on personal phones

[Android device administrator activation](https://developer.android.com/work/device-admin) is voluntary and remains active until explicitly removed. Check for consent and active administration before starting Strict Lock, a focus session or a new study window. Offer in-app deactivation after all work and locks end. Never automate Settings or claim owner-only uninstall policies. Use the [package-specific Doze exemption request](https://developer.android.com/training/monitoring-device-state/doze-standby) for uninterrupted foreground enforcement with app details as fallback outside protected periods. Separate the required app checks from optional features. Give the launcher and interventions the same shield mark and replace chart sliders with direct selection, text values and labeled axes.

### Storage and access on personal phones

Protect in-app controls during Strict Lock and its cooldown, any running work timer and active daily windows. Keep missing-access repair available. Suppress App info shortcuts and fallbacks. A break or saved app rule alone cannot keep controls locked. Banking and Travel Pause leaves the lock intact.

Use [Android’s storage activity](https://developer.android.com/guide/topics/manifest/application-element) when Settings delegates Clear storage. Show recovery while protected. Require explicit confirmation and recheck time, overlapping locks and admin status under the same mutex used to start sessions before requesting an Android reset. Cancel leaves all data intact. A normal APK cannot prevent the owner from revoking admin, stopping the app or using system removal and reset controls.
