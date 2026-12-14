# Proposal

## Why

FocusGuard currently suffers from critical deadlocks and reliability gaps—including Accessibility Settings self-lockouts, empty-schedule lockouts, broken overlay edge gestures, background Pomodoro loss, DNS VPN blackouts on restricted networks, and rigid UI layouts on compact, narrow, landscape, and foldable phone ratios. Additionally, strict railway/banking apps (such as IRCTC Rail Connect and UPI/bank apps) reject any globally enabled Accessibility service, while students and individual users lack rich activity tracking, personalized coaching, study tools, and polished blocked-app/notification experiences.

## What Changes

- **Bug & Deadlock Fixes (`deadlock-and-lifecycle-reliability`)**:
  - Fix `SettingsTamperGuard` false-positive lockout on the main Android Accessibility list and unrelated settings pages; require explicit FocusGuard toggle/dialog context before blocking.
  - Prevent empty-schedule self-lockout when Daily Study Hours is turned ON with zero selected apps (`isStudyWindowCurrentlyActive` requires at least one scheduled app or explicit guard).
  - Fix `PermissionAudit.accessibilityReady` to distinguish system-enabled vs live service connection (`isConnected`), and prevent ungrantable optional/restricted steps from deadlocking Recovery mode.
  - Wire `InterventionEdgeGesture` into `InterventionOverlayController` and refine `SystemUI` interruption handling so notification shade, lock screen, power menu, and volume controls never fight the overlay.
  - Fix `AccessibilityNodeInfo` recycling leaks on API 26–32, multi-window/PiP foreground checks, background browser URL-block redirect loops (use in-place intervention overlay + expanded browser IDs), Pomodoro background completion/reboot persistence, and reboot Wait Timer clock-tamper handling.
  - Harden `DnsVpnService` with network/system DNS fallback, bounded thread-pool queue, larger EDNS0 response buffer, and synchronized start/stop lifecycle.
- **IRCTC & Payment App Compatibility (`banking-and-hybrid-enforcement`)**:
  - Dynamically scope `FocusAccessibilityService`'s `serviceInfo.packageNames` to watched packages (blocked, paused, scheduled, browsers, Shorts/Reels apps, Settings/installer guard targets, and launchers) instead of listening globally to every app.
  - Add an optional **Usage Access (`PACKAGE_USAGE_STATS`) + Display Over Other Apps (`SYSTEM_ALERT_WINDOW`)** Hybrid Engine plus a **1-tap Banking / Travel Pause** (`disableSelf()` with timed reminder), allowing IRCTC and strict payment apps to run cleanly while keeping app blocking and screen-time tracking active through Usage Access when granted.
- **Responsive Multi-Ratio UI (`responsive-ratio-ui`)**:
  - Replace nested `LazyColumn`s in `StudyModeTab`, eliminate app-title squeezing on `320dp–360dp` screens in `AppsTab`, make `SegmentedNavBar` and `TimeAdjustRow` adapt cleanly to narrow screens and large `fontScale`, collapse/scroll dashboard headers on compact/landscape screens, add max-width/adaptive spacing for foldables/tablets, and upgrade `InterventionOverlayController` to `WindowMetrics` with scrollable landscape support.
- **Student Focus Suite & Individual Personalization (`student-focus-and-personalization`)**:
  - Add individual onboarding/profile personalization (display name, focus profile such as School/College/Competitive Exam/Professional, daily focus minute goal, custom motivational motto, and selectable coaching tone: Friendly Hinglish, Supportive Coach, Calm Minimal, or Strict Mentor).
  - Add student productivity tools: subject/task tagging for Focus Timer sessions, configurable Pomodoro work + break cycles with auto-break option, multi-slot / weekday-aware Daily Study Schedules, Exam/Deadline countdown cards, and a "Study Toolbox" quick-launch whitelist for allowed study apps.
- **Deep On-Device Tracking & Insights (`activity-tracking-and-insights`)**:
  - Add a dedicated **Insights** summary (with 100% on-device storage, decoupled from comic nudges): per-app screen time (via `UsageStatsManager` when granted, plus improved screen-aware foreground tracking fallback), daily focus minutes vs goal, app-block resist counts, Shorts/Reels auto-exits, DNS queries blocked, and multi-day focus streaks + 7-day history.
- **Enhanced Blocked-App UI & Notifications (`intervention-overlay-and-notifications`)**:
  - Redesign the blocked-app/domain intervention overlay with a calm breathing progress ring for 15s pauses, personal motto + exam/goal reminder, today's blocks-resisted & focus progress pill, tone-matched messaging, and a "Switch to Study App / Focus Timer" quick pivot (and replace the raw `"Blocked: com.example"` dashboard banner with a rich humanized card).
  - Add live ongoing Focus Timer notifications, session-complete alerts, daily focus recap notifications, Banking-Pause expiry reminders, and quick notification actions.

## Capabilities

### New Capabilities
- `deadlock-and-lifecycle-reliability`: Guarantees deadlock-free state transitions, leak-free Accessibility/VPN lifecycle, background Pomodoro completion, and tamper/clock resilience.
- `banking-and-hybrid-enforcement`: Provides dynamic `packageNames` scoping for Accessibility plus optional `UsageStatsManager` + `SYSTEM_ALERT_WINDOW` hybrid enforcement and timed Banking/Travel Pause for strict apps like IRCTC and payment apps.
- `responsive-ratio-ui`: Ensures every screen, dialog, tab, and overlay adapts cleanly across narrow (`320dp–360dp`), tall (`20:9`+), compact (`16:9`), landscape, split-screen/foldable, and large-font configurations.
- `student-focus-and-personalization`: Provides student workflows (subject tags, work/break Pomodoro cycles, multi-slot/weekday schedules, exam countdowns, study-app quick launch) and individual user personalization (profile, motto, daily target, coaching tone).
- `activity-tracking-and-insights`: Tracks per-app screen time, focus vs distraction ratios, blocks/Shorts/DNS saves, streaks, and 7-day trends privately on-device.
- `intervention-overlay-and-notifications`: Delivers an interactive, personalized blocked-app/site overlay and actionable notifications (ongoing timer, completion, reminders, daily digest).

### Modified Capabilities
<!-- None: no main specs exist under openspec/specs/ yet. -->

## Impact

- **Manifest & Permissions**: Optional runtime-requested `PACKAGE_USAGE_STATS` and `SYSTEM_ALERT_WINDOW` (used for hybrid banking-safe mode & rich app tracking; core onboarding remains deadlock-free if skipped), plus `android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE` / foreground service support for hybrid usage monitor / active Focus Timer if enabled.
- **Core Services & Data**: `FocusAccessibilityService.kt`, `SettingsTamperGuard.kt`, `DnsVpnService.kt`, `FocusPrefs.kt`, `LockPolicy.kt`, `ScheduleCoordinator.kt`, `BootReceiver.kt`, `FocusNotifier.kt`, `FocusNotificationCopy.kt`, `InterventionOverlayController.kt`, plus new tracker/insights/personalization stores and `UsageAccessMonitor` helper.
- **UI Layer**: `MainActivity.kt`, `FocusDashboard.kt`, `AppsTab.kt`, `WebTab.kt`, `StudyModeTab.kt`, `ArmorTab.kt`, `PermissionAudit.kt`, `PermissionSetupScreen.kt`, `CommonComponents.kt`, `AssistantGraphics.kt`, plus new Insights/Personalization & Student UI components.
- **Tests**: Unit & Robolectric tests across tamper guard, empty-schedule guard, Pomodoro persistence/alarms, edge gestures, DNS resilience, tracking/streaks, hybrid enforcement policy, and responsive audit rules.
