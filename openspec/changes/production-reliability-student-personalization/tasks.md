# Tasks

## 1. Deadlock, Lifecycle & Reliability Fixes

- [x] 1.1 Fix `SettingsTamperGuard` Accessibility list self-lockout and global settings false positives so browsing installed services never kicks the user out, and verify with unit tests in `SettingsTamperGuardTest.kt`.
- [x] 1.2 Prevent empty-schedule self-lockout in `FocusPrefs.isStudyWindowCurrentlyActive` and `LockPolicy` when zero scheduled packages are selected, and verify with unit tests in `LockPolicyTest.kt` and `FocusPrefsReliabilityTest.kt`.
- [x] 1.3 Fix `PermissionAudit` live-connection health (`accessibilityAlive` vs `accessibilityReady`) and non-deadlocking `RECOVERY` gate, and verify with unit tests in `PermissionAuditTest.kt`.
- [x] 1.4 Persist Pomodoro wall-clock deadlines, phase, planned duration, and subject across reboots (`BootReceiver` + `FocusPrefs`), add background `PomodoroBoundaryReceiver` completion alarms, and prevent pre-reboot clock advances from zeroing Strict Lock Wait Timer; verify in `FocusPrefsReliabilityTest.kt` and `ScheduleCoordinatorTest.kt`.
- [x] 1.5 Fix `FocusAccessibilityService` `AccessibilityNodeInfo` recycling leaks, multi-window/PiP foreground checks, `SystemUI` lock-screen/volume-panel interference, and browser URL-bar infinite redirect loops (expanding browser view IDs and routing URL blocks to the in-place overlay); verify with Robolectric/unit tests.
- [x] 1.6 Harden `DnsVpnService` with active-network system DNS fallback + `NetworkCallback`, bounded `ThreadPoolExecutor`, `4096`-byte EDNS0 UDP buffer, 60s allowed-lookup cache, and synchronized start/stop lifecycle; verify with unit/Robolectric tests.

## 2. IRCTC & Banking Compatibility + Hybrid Engine

- [x] 2.1 Implement pure `AccessibilityServiceScopeBuilder` and dynamically apply `serviceInfo.packageNames` on `FocusAccessibilityService` connection and rule updates, excluding `BuiltInCompatibilityPackages`; verify with unit tests.
- [x] 2.2 Add optional `PACKAGE_USAGE_STATS` and `SYSTEM_ALERT_WINDOW` permissions/audits in `AndroidManifest.xml`, `SystemGuardIntents.kt`, and `PermissionAudit.kt` without blocking initial onboarding, and verify `PermissionAuditTest.kt`.
- [x] 2.3 Implement `UsageAccessMonitor` and `HybridGuardService` (screen-on-only `UsageEvents` polling + `TYPE_APPLICATION_OVERLAY` intervention fallback) plus 1-tap timed **Banking / Travel Pause** (`disableSelf()`, `BankingPauseExpiryReceiver`, expiry reminder) accessible from Dashboard & Armor; verify state transitions with Robolectric/unit tests.

## 3. On-Device Personalization, Student Suite & Rich Tracking

- [x] 3.1 Create `PersonalizationPrefs` (display name, profile type, daily focus minute goal, motivational motto, coaching tone, study toolbox packages) and `FocusCopyCatalog` (tone-aware copy across Hinglish Fun, Supportive Coach, Calm Minimal, and Strict Mentor); verify with unit tests.
- [x] 3.2 Create `StudentPlannerStore` (subject tags, work/break Pomodoro cycle config, weekday + multi-slot study schedules with seamless legacy migration, exam/deadline countdowns) and `ScheduleSlotEvaluator`; verify migration and multi-slot/weekday evaluation with unit tests.
- [x] 3.3 Create `FocusStatsStore` (7-day rolling history, daily focus/distraction minutes, subject breakdown, blocks resisted, Shorts exited, DNS queries blocked, streaks, and `UsageStatsManager` per-app merge), decouple tracking from comic-nudge toggle, and respect screen ON/OFF in `FocusAccessibilityService`; verify with unit tests.

## 4. Responsive Multi-Ratio UI, Overlay & Notification Upgrade

- [x] 4.1 Upgrade `InterventionOverlayController` to use `WindowMetrics`, scrollable portrait and landscape panels, wired `InterventionEdgeGesture` touch handling, guided 15s breathing ring, motto/exam/streak card, Study App / Timer quick pivot, and blocked-website mode; verify with `OverlayWindowFrameCalculatorTest.kt` and Robolectric overlay tests.
- [x] 4.2 Upgrade `FocusNotifier` with ongoing Focus Timer countdown notification, timer completion/break actions, Banking-Pause expiry reminder, and optional daily focus recap using `FocusCopyCatalog`, and replace raw `Blocked: <pkg>` dashboard banner with a humanized `RecentInterventionCard`; verify with `FocusNotificationTest.kt`.
- [x] 4.3 Make `FocusDashboard`, `SegmentedNavBar`, `AppsTab`, `StudyModeTab`, `WebTab`, `ArmorTab`, and `CommonComponents` responsive across `320dp–600dp+` widths, compact/tall/landscape ratios, foldables, and `fontScale > 1.3f` (flattening nested `LazyColumn`s in `StudyModeTab` and wrapping mode chips in `AppsTab`); verify debug compilation.
- [x] 4.4 Add the **Insights** tab/view, **Personalization & Study Toolbox** setup/editor sheets, Exam Countdowns, Subject-Tagged Pomodoro + Break Cycle UI, Multi-Slot Schedule editor, and Banking/Travel Pause controls in the Compose UI; verify debug APK build.

## 5. End-to-End Verification

- [x] 5.1 Run full JVM/Robolectric unit test suite (`./gradlew testDebugUnitTest`) and `./gradlew assembleDebug` (plus `openspec validate` on the change) to confirm zero regressions, zero compile errors, and clean build output.

## Workflow follow-up

- Review `proposal.md`, `specs/`, `design.md`, and `tasks.md`; when ready, invoke `openspec-apply-change` (or ask to apply `production-reliability-student-personalization`).
- Archive the change after implementation and verification complete.
