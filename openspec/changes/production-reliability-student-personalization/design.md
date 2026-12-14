# Design

## Context

See `proposal.md` for motivation and `specs/*/spec.md` for behavioral contracts.

FocusGuard is a zero-cloud, single-module Android Kotlin + Jetpack Compose application (`minSdk = 26`, `targetSdk = 35`). Currently, `FocusAccessibilityService` handles app blocking, Shorts/Reels closing, browser URL checks, tamper protection, and usage tracking via an unrestricted XML `accessibility_service_config.xml` (`packageNames = null`). `InterventionOverlayController` draws `TYPE_ACCESSIBILITY_OVERLAY` windows using deprecated `defaultDisplay.getRealMetrics()` and unscrollable landscape layouts. `FocusPrefs` stores scalar `SharedPreferences` values without multi-day analytics, schedule slots, or personalization, and `DnsVpnService` forwards UDP DNS packets only to hardcoded `1.1.1.1` on an unbounded executor queue.

## Goals / Non-Goals

**Goals:**
- Eliminate all identified deadlocks, memory/node leaks, clock-tamper bypasses, background Pomodoro losses, and DNS network blackouts.
- Deliver maximum IRCTC/banking/payment-app compatibility using dynamic `AccessibilityServiceInfo.packageNames` scoping plus an optional `UsageStatsManager` + `SYSTEM_ALERT_WINDOW` Hybrid Engine and timed Banking/Travel Pause (`disableSelf()`).
- Make every UI surface (Welcome, Onboarding, Dashboard, Apps, Websites, Study, Insights, Armor, Dialogs, and Overlays) responsive across `320dp–600dp+` widths, `16:9` to `21:9` aspect ratios, landscape, split-screen, and `>1.3x` font scales.
- Add production-grade on-device tracking (per-app usage, blocks resisted, Shorts saved, DNS blocks, 7-day history, streaks), student workflows (subject tags, work/break Pomodoro cycles, weekday/multi-slot schedules, exam countdowns, study toolbox), individual personalization (profile, motto, goal, coaching tone), and upgraded overlays/notifications.

**Non-Goals:**
- Spoofing Android system APIs, hiding Accessibility services from OS inspection, or bypassing banking security policies illegally/deceptively.
- Adding cloud accounts, remote analytics, or third-party network dependencies.
- Requiring Device Owner / root / ADB provisioning.

## Decisions

### 1. Deadlock & Lifecycle Hardening
- **`SettingsTamperGuard` Precision**:
  - Replace generic `"accessibility"` substring matching with explicit FocusGuard toggle/dialog cues (`"use focusguard"`, `"stop focusguard"`, `"turn off focusguard"`, `"focusguard"` + `"stop"` / `"turn off"` / `"shortcut"` + dialog/toggle context). Browsing the top-level Accessibility services list never triggers a block.
  - Require explicit confirmation dialogs or settings sub-pages for `"device admin"` / `"private dns"` / `"date & time"` rather than matching casual mentions in Settings search results.
- **Empty-Schedule Guard**:
  - In `FocusPrefs.isStudyWindowCurrentlyActive(context)` and `LockPolicy`, require `scheduledPackages.isNotEmpty()` before reporting an active/locking study window.
- **Live Accessibility Health vs System Flag**:
  - Track `accessibilityEnabledInSystem` and `accessibilityServiceConnected` separately in `PermissionAudit`. Keep `accessibilityReady = accessibilityServiceConnected || accessibilityEnabledInSystem` for onboarding recovery transitions, while adding `accessibilityAlive = accessibilityServiceConnected` so the dashboard and Armor tab surface a clear `"Reconnecting / Restart if stuck"` banner when the OS enabled flag is true but the service is dead.
  - In `RECOVERY` mode, gate `"Return to FocusGuard"` on `!isRecoveryBlocked` (Accessibility restored) rather than re-blocking on optional/ungrantable OEM states.
- **Pomodoro Background Persistence & Alarms**:
  - Persist `KEY_POMO_END_WALL_MS`, `KEY_POMO_END_ELAPSED_MS`, `KEY_POMO_PLANNED_MINS`, `KEY_POMO_PHASE` (`FOCUS` vs `BREAK`), and `KEY_POMO_SUBJECT`.
  - Schedule an `AlarmManager` boundary via `PomodoroBoundaryReceiver` (exact when permitted, inexact fallback) so completion fires even while backgrounded, logs the session to the completion date, posts the completion notification (and starts/offers the configured break), and triggers `FocusAccessibilityService.requestActiveWindowReevaluation()`.
  - On `BootReceiver` (`BOOT_COMPLETED` / `LOCKED_BOOT_COMPLETED`), recompute remaining Pomodoro wall time for locked timers (`KEY_POMO_END_WALL_MS - System.currentTimeMillis()`, capped at planned duration) instead of resetting to `0L`.
- **Reboot Strict-Lock Clock Safety**:
  - On `onDeviceReboot`, clamp `wallRemaining` with `minOf(wallRemaining, previousRemainingDuration)` persisted periodically or at lock/request time so advancing the wall clock before a reboot cannot zero out `KEY_COOLDOWN_DURATION_MS`.
- **AccessibilityNodeInfo & Multi-Window Safety**:
  - Wrap `rootInActiveWindow` in `use/finally` recycling helper on API `< 33`.
  - Guard `windows` access with `runCatching` and resolve the highest-layer active application window (ignoring non-blocking PiP overlays unless actually focused).
  - Decouple `SystemUI` interruption handling from `GLOBAL_ACTION_BACK` spam when a volume/power/lock-screen window appears; only yield/dismiss shade when an active `TYPE_ACCESSIBILITY_OVERLAY` is actually obscured by the notification shade (`Build.VERSION_CODES.S`+ `GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE` with debounce).
- **Browser URL Block Without Loop**:
  - Expand `browserUrlBarIds` (Chrome, Brave, Edge, Firefox, Opera, Samsung Internet, DuckDuckGo, Vivaldi, Kiwi, Mi Browser) and show `InterventionOverlayController` with a blocked-website mode (`Exit Tab / Go Back` + `Home`), instead of launching `MainActivity` from background and leaving a raw `blocked_pkg` banner.
- **DNS VPN Resilience (`DnsVpnService`)**:
  - Query active link DNS servers from `ConnectivityManager.getLinkProperties(activeNetwork)?.dnsServers` as fallback when `1.1.1.1` times out (`SocketTimeoutException`) or fails; register a `ConnectivityManager.NetworkCallback` to refresh fallback DNS when Wi-Fi/cellular changes.
  - Replace unbounded `Executors.newFixedThreadPool(8)` with a bounded `ThreadPoolExecutor(4, 8, 30s, ArrayBlockingQueue(64), DiscardOldestPolicy())`, expand UDP response buffer to `4096` bytes, add a tiny 60-second in-memory LRU DNS response cache for non-blocked lookups, and synchronize `startVpn` / `stopVpn` under `lifecycleLock`.

### 2. IRCTC & Payment App Compatibility (`banking-and-hybrid-enforcement`)
- **Layer 1 — Dynamic `packageNames` Scoping**:
  - Add `AccessibilityServiceScopeBuilder` (pure helper): builds `Set<String>` of watched packages = `blockedPackages + pausedPackages + scheduledPackages + shortVideoPackages + supportedBrowsers + SettingsTamperGuard.watchedPackages + deviceLaunchers`, excluding `BuiltInCompatibilityPackages`.
  - Call `serviceInfo = serviceInfo.apply { packageNames = watched.toTypedArray() }` on `onServiceConnected()` and whenever `FocusPrefs` rules/schedules change (via a lightweight broadcast/callback).
  - Note: Any SDK checking `AccessibilityServiceInfo.packageNames` sees FocusGuard is scoped away from banking/IRCTC packages.
- **Layer 2 — Optional Hybrid Usage-Access Engine (`UsageAccessMonitor`)**:
  - Declare `<uses-permission android:name="android.permission.PACKAGE_USAGE_STATS" />` and `<uses-permission android:name="android.permission.SYSTEM_ALERT_WINDOW" />` as **optional** capabilities (never blocking initial onboarding).
  - When granted, `HybridGuardService` (lightweight foreground service active only when Accessibility is paused via Banking Mode OR when Hybrid Fallback is enabled) polls `UsageStatsManager.queryEvents()` on a screen-on-only adaptive cadence (`1000ms` active, paused completely on `ACTION_SCREEN_OFF`) and renders the exact same `InterventionOverlayController` (using `TYPE_APPLICATION_OVERLAY` when Accessibility isn't bound).
- **Layer 3 — 1-Tap Timed "Banking / Travel Pause"**:
  - Available from the Dashboard quick bar, Armor tab, and Quick Settings / notification action (blocked only while `Strict Focus Lock` is engaged, unless the user explicitly enables "Allow Banking Pause during Strict Lock" or uses `HybridGuardService` with Usage Access!).
  - When triggered for 10m / 15m / 30m: calls `FocusAccessibilityService.disableSelf()` (on API 24+), starts `HybridGuardService` if `UsageStatsManager` + `SYSTEM_ALERT_WINDOW` are granted so blocked apps stay blocked even during IRCTC/UPI use, schedules a `BankingPauseExpiryReceiver` alarm, and posts a persistent/reminder notification with a 1-tap shortcut to Accessibility Settings to re-enable when finished.

### 3. Responsive Multi-Ratio UI (`responsive-ratio-ui`)
- **Overlay**:
  - Replace `defaultDisplay.getRealMetrics()` with `WindowMetrics` (`API 30+` `windowManager.currentWindowMetrics`) with `DisplayMetrics` fallback for API 26–29.
  - Wrap **both** portrait and landscape overlay layouts in `ScrollView` (`isFillViewport = true`), wire `InterventionEdgeGesture` to `root.setOnTouchListener` (only forwarding edge swipes, consuming inner touches), and dynamically scale card widths/paddings by `WindowSizeClass` (`compactWidth`, `shortHeight`, `landscape`).
- **Dashboard & Tabs**:
  - Make `FocusDashboard` header collapsible or compact on `maxHeight < 620.dp` / landscape, and center content within `widthIn(max = 680.dp)` on tablets/foldables (`>= 600.dp`).
  - Upgrade `SegmentedNavBar` to fit 5 concise tabs (`Apps`, `Study`, `Insights`, `Web`, `Armor`) cleanly on `320dp+` widths (adaptive icon+short-label or scrollable pill row with visible edge fade).
  - Fix `AppsTab` rows on narrow/large-font screens: wrap `[Open | 15s | Block]` below the app title when `maxWidth < 360.dp || fontScale > 1.25f`, and add quick category/status filter chips (`All`, `Blocked`, `15s`, `Open`).
  - Fix `StudyModeTab` nested scrolling by flattening the scheduled-apps selector into the single outer `LazyColumn` (or opening a clean searchable bottom sheet / expandable section with bounded non-nested items), and make `TimeAdjustRow` stack/wrap gracefully on narrow screens.

### 4. Student Suite, Tracking & Personalization (`student-focus-and-personalization`, `activity-tracking-and-insights`)
- **On-Device Data Stores (JSON/Prefs-backed, zero cloud)**:
  - `PersonalizationPrefs`: `displayName`, `profileType` (`SCHOOL`, `COLLEGE`, `EXAM_PREP`, `CODING_WORK`, `GENERAL`), `dailyGoalMinutes` (default `120`), `personalMotto`, `coachingTone` (`HINGLISH_FUN`, `COACH`, `CALM`, `STRICT`), `studyToolboxPackages` (pinned study apps).
  - `StudentPlannerStore`: `studySubjects` (preset + custom tags), `pomodoroCycleConfig` (`workMins`, `breakMins`, `autoStartBreak`), `studyScheduleSlots` (list of `{id, label, startMin, endMin, daysOfWeekMask, packages}`, automatically migrating existing single `KEY_SCHEDULE_*` settings into Slot 1 for zero data loss!), and `examCountdowns` (`{id, title, targetEpochDay}`).
  - `FocusStatsStore`: 7-day rolling daily buckets (`date`, `focusedMinutes`, `sessionsCompleted`, `subjectMinutesMap`, `distractionMs`, `blocksResisted`, `shortsExited`, `dnsBlockedCount`, `perAppUsageMsMap`) + `currentStreakDays` / `bestStreakDays`.
- **Tracking Decoupling & Accuracy**:
  - Remove the `isComicNudgesEnabled` gate from `FocusAccessibilityService` usage tracking; respect screen ON/OFF (`Intent.ACTION_SCREEN_ON` / `ACTION_SCREEN_OFF` / `PowerManager.isInteractive`) so passive reading/watching is counted while screen-off idle time is never counted.
  - Supplement with `UsageStatsManager.queryUsageStats(INTERVAL_DAILY, ...)` in Insights whenever Usage Access is granted so users get exact OS-level per-app screen time across all apps (with `BuiltInCompatibilityPackages` excluded from any content inspection).

### 5. Intervention Overlay & Notification Upgrade (`intervention-overlay-and-notifications`)
- **Overlay Redesign**:
  - Support `BLOCK_APP`, `PAUSE_APP`, and `BLOCK_WEBSITE` modes inside `InterventionOverlayController` (themed via `focus_overlay_colors.xml`, dark & light).
  - Add animated breathing ring/pulse during `PAUSE_APP` countdown, personalized motto + nearest Exam Countdown badge, `"Resisted X times today · Ym focused"`, tone-matched message from `FocusCopyCatalog`, and a `"Open Study App / Timer"` quick-pivot button alongside `"Exit to Home"`.
  - Replace the raw `MainActivity` `"Blocked: <pkg>"` banner with a humanized `RecentInterventionCard` showing app label/icon, reason, and quick action.
- **Notification Upgrade (`FocusNotifier`)**:
  - Add channels: `CHANNEL_TIMER_ID` (`IMPORTANCE_LOW` ongoing countdown + `IMPORTANCE_HIGH` completion/break alert), `CHANNEL_BANKING_PAUSE_ID` (`IMPORTANCE_HIGH` expiry reminder), and `CHANNEL_DIGEST_ID` (`IMPORTANCE_DEFAULT` optional evening focus summary).
  - Format all copy via `FocusCopyCatalog` keyed by user `CoachingTone` + `displayName`, and deep-link notification taps to the relevant dashboard tab (`EXTRA_OPEN_TAB`).

## Risks / Trade-offs

- **[Zero-tolerance banking apps still block any active AccessibilityService]** → Mitigation: Dynamic `packageNames` scoping resolves package-inspecting SDKs immediately, while the 1-tap Banking/Travel Pause (`disableSelf()`) + optional Hybrid Usage-Access Engine handles zero-tolerance apps like IRCTC cleanly without bypassing OS security checks.
- **[`PACKAGE_USAGE_STATS` and `SYSTEM_ALERT_WINDOW` are special-access permissions]** → Mitigation: Keep both strictly optional; never block onboarding or core Accessibility mode if the user declines them, and gracefully fall back to Accessibility-based tracking when ungranted.
- **[Schedule migration from single window to multi-slot]** → Mitigation: Migrate legacy `KEY_SCHEDULE_*` keys idempotently on first read while keeping legacy getters/setters synchronized for existing `LockPolicy` and `ScheduleBoundaryCalculator` contracts until all call sites use the unified evaluator.
- **[Large surface area across services and UI]** → Mitigation: Keep all pure decision logic (`SettingsTamperGuard`, `LockPolicy`, `AccessibilityServiceScopeBuilder`, `FocusStatsStore` math, `FocusCopyCatalog`, `ScheduleSlotEvaluator`) unit-testable in JVM/Robolectric tests and break implementation into independent, verifiable task phases.

## Migration Plan

1. On upgrade, existing `blocked_packages`, `paused_packages`, `blocked_domains`, `lock_state`, `today_focused_mins`, and `schedule_*` preferences migrate seamlessly: legacy single Daily Study Window becomes the primary everyday schedule slot, and existing `onboarding_completed = true` users land directly on the updated dashboard with a dismissible personalization card.
2. All pure policy/test suites remain backward-compatible or explicitly extended for fixed deadlocks (`SettingsTamperGuardTest`, `LockPolicyTest`, `FocusPrefsReliabilityTest`, `PermissionAuditTest`).
