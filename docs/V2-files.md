# FocusGuard v2 file inventory

Android project changes relative to `f55a532`. The table includes production sources, removed legacy paths, tests, resources, documentation and OpenSpec artifacts. The separate website assets, generated APKs and build caches are excluded.

| Status | Path | Change |
| --- | --- | --- |
| Changed | `.gitignore` | Ignore Kotlin daemon error reports and temporary sessions. |
| Changed | `PRIVACY.md` | Explain actual private, network, encrypted file and platform backup boundaries. |
| Changed | `README.md` | Align installation, feature access, recovery and compatibility guidance with v2. |
| Changed | `app/build.gradle.kts` | Set 2.0.0, add Room, serialization, lifecycle, backup, splash and Android test dependencies, export the Room schema and compile the website list for each build variant. |
| Changed | `app/src/main/AndroidManifest.xml` | Register the system storage entry point, backup, launcher splash, notification defaults, visibility queries and guarded receivers and services. |
| Changed | `app/src/main/java/com/focusguard/app/AccessibilityServiceScopeBuilder.kt` | Compute exact video and browser event scopes independently of app rules. |
| Removed | `app/src/main/java/com/focusguard/app/BankingPauseExpiryReceiver.kt` | ScheduleCoordinator now handles pause expiry. |
| Changed | `app/src/main/java/com/focusguard/app/BootReceiver.kt` | Reconcile current state only with unlocked storage and trusted system actions. |
| Removed | `app/src/main/java/com/focusguard/app/DailyDigestReceiver.kt` | ScheduleCoordinator now schedules daily recaps. |
| Changed | `app/src/main/java/com/focusguard/app/DnsVpnService.kt` | Start foreground promptly, load rules on IO, exclude known payment apps, account for rejections and release tunnel resources. |
| Changed | `app/src/main/java/com/focusguard/app/DomainBlocklist.kt` | Prepare custom wildcards, normalize visible hosts and share one domain index across browser and DNS filters. |
| Added | `app/src/main/java/com/focusguard/app/DomainIndex.kt` | Validate the bundled list and search sorted hostnames without allocating strings for each comparison. |
| Changed | `app/src/main/java/com/focusguard/app/FocusAccessibilityService.kt` | Limit inspection to supported feeds and addresses, verify exits and release owned accessibility objects. |
| Changed | `app/src/main/java/com/focusguard/app/FocusCopyCatalog.kt` | Personalize greetings and shorten alert titles. |
| Changed | `app/src/main/java/com/focusguard/app/FocusDeviceAdminReceiver.kt` | Request and verify consent, guard in-app deactivation during locks and report overlapping locks when Android requests a warning. |
| Changed | `app/src/main/java/com/focusguard/app/FocusNotifier.kt` | Route all notifications through one channel-aware, immutable-action factory with timer and grouping support. |
| Removed | `app/src/main/java/com/focusguard/app/FocusPrefs.kt` | Room and immutable policy transitions replace preference-side effects. |
| Removed | `app/src/main/java/com/focusguard/app/FocusStatsStore.kt` | Daily repository rows replace the rolling preference store. |
| Removed | `app/src/main/java/com/focusguard/app/ForegroundEventGate.kt` | Foreground decisions now use usage signals. |
| Changed | `app/src/main/java/com/focusguard/app/HybridGuardService.kt` | Monitor interactive usage with a single access check per poll and rebuild the baseline after a failed query. |
| Removed | `app/src/main/java/com/focusguard/app/InterventionEdgeGesture.kt` | Shared Compose window lifecycle and inset handling replace the legacy view implementation. |
| Changed | `app/src/main/java/com/focusguard/app/InterventionOverlayController.kt` | Own the Compose lifecycle and adaptive pause and block views for either window type. |
| Removed | `app/src/main/java/com/focusguard/app/InterventionOverlayRules.kt` | Shared Compose window lifecycle and inset handling replace the legacy view implementation. |
| Changed | `app/src/main/java/com/focusguard/app/LaunchableAppInventory.kt` | Load labels on demand, cap the icon cache at 2 MiB and invalidate both caches on package or locale changes. |
| Changed | `app/src/main/java/com/focusguard/app/LockPolicy.kt` | Combine a single schedule decision, global mode and temporary pass. |
| Changed | `app/src/main/java/com/focusguard/app/MainActivity.kt` | Host the splash and adaptive destinations, suspend idle ticking and refresh permission status on resume. |
| Removed | `app/src/main/java/com/focusguard/app/OverlayWindowFrame.kt` | Shared Compose window lifecycle and inset handling replace the legacy view implementation. |
| Removed | `app/src/main/java/com/focusguard/app/PendingScheduleMembershipChange.kt` | Direct transactional edits and explicit sheet confirmation replace pending callbacks. |
| Removed | `app/src/main/java/com/focusguard/app/PendingScheduleTimeChange.kt` | Direct transactional edits and explicit sheet confirmation replace pending callbacks. |
| Removed | `app/src/main/java/com/focusguard/app/PendingUserAction.kt` | Direct transactional edits and explicit sheet confirmation replace pending callbacks. |
| Removed | `app/src/main/java/com/focusguard/app/PersonalizationPrefs.kt` | Profile settings migrate into the repository. |
| Changed | `app/src/main/java/com/focusguard/app/PomodoroActionReceiver.kt` | Validate phase-bound timer commands and reconcile dismissals. |
| Removed | `app/src/main/java/com/focusguard/app/PomodoroBoundaryReceiver.kt` | Session reconciliation now handles timer expiry. |
| Changed | `app/src/main/java/com/focusguard/app/ScheduleBoundaryCalculator.kt` | Resolve local boundaries, including daylight saving transitions. |
| Changed | `app/src/main/java/com/focusguard/app/ScheduleBoundaryReceiver.kt` | Dispatch verified alarm events asynchronously. |
| Changed | `app/src/main/java/com/focusguard/app/ScheduleCoordinator.kt` | Manage one alarm and coordinate deadlines, check-ins, transitions, reminders and completion. |
| Changed | `app/src/main/java/com/focusguard/app/ScheduleSlotEvaluator.kt` | Union enabled windows by package, resolve overnight periods and detect continuous coverage. |
| Changed | `app/src/main/java/com/focusguard/app/SettingsTamperGuard.kt` | Restrict notices to verified dedicated Settings activities during Strict Lock. |
| Removed | `app/src/main/java/com/focusguard/app/StudentPlannerStore.kt` | The complete planner now lives in SettingsData. |
| Changed | `app/src/main/java/com/focusguard/app/SystemGuardIntents.kt` | Request per-app battery exemption and guard App info shortcuts and fallbacks during protected periods. |
| Removed | `app/src/main/java/com/focusguard/app/UninstallPromptVerifier.kt` | Remove guesses based on installer text. Ambiguous prompts remain accessible. |
| Changed | `app/src/main/java/com/focusguard/app/UsageAccessMonitor.kt` | Read authorized Usage Access events, including pause, stop and interaction signals. |
| Removed | `app/src/main/java/com/focusguard/app/ui/components/AssistantGraphics.kt` | The branded reveal, shield and live rings replace static illustrations. |
| Changed | `app/src/main/java/com/focusguard/app/ui/components/CommonComponents.kt` | Provide adaptive cards, switches, hints, sheets, fields, rings and time formatting. |
| Changed | `app/src/main/java/com/focusguard/app/ui/components/PersonalizationSheet.kt` | Edit profile, goal, greeting, motto and coaching tone. |
| Changed | `app/src/main/java/com/focusguard/app/ui/onboarding/PermissionAudit.kt` | Compute independent feature readiness and live service status. |
| Changed | `app/src/main/java/com/focusguard/app/ui/onboarding/PermissionSetupScreen.kt` | Allow missing grants to be repaired while protecting active grants and OEM shortcuts during locks. |
| Changed | `app/src/main/java/com/focusguard/app/ui/onboarding/WelcomeLaunchScreen.kt` | Guide welcome, restore, profile setup and optional access checks. |
| Changed | `app/src/main/java/com/focusguard/app/ui/screens/AppsTab.kt` | Present searchable app rules, active selections, video and web controls. |
| Changed | `app/src/main/java/com/focusguard/app/ui/screens/ArmorTab.kt` | Combine health, locks, admin, recovery, pause, backups, releases and the developer credit. |
| Changed | `app/src/main/java/com/focusguard/app/ui/screens/FocusDashboard.kt` | Display personal progress, live session state, screen time and presets. |
| Changed | `app/src/main/java/com/focusguard/app/ui/screens/InsightsTab.kt` | Compare daily totals, inspect each hour or day directly, and review app attempts and streaks. |
| Changed | `app/src/main/java/com/focusguard/app/ui/screens/StudyModeTab.kt` | Provide session configuration, schedule editor, study shortcuts, subjects and exams. |
| Changed | `app/src/main/java/com/focusguard/app/ui/screens/WebTab.kt` | Separate browser filtering from VPN consent and protect both filters during work. |
| Changed | `app/src/main/java/com/focusguard/app/ui/theme/FocusGuardTheme.kt` | Define typography, spacing, shape and light and dark palette tokens. |
| Changed | `app/src/main/res/drawable/ic_launcher_background.xml` | Paint the teal gradient behind the adaptive launcher and welcome mark. |
| Changed | `app/src/main/res/drawable/ic_launcher_foreground.xml` | Draw the two-tone shield with a focus dial. |
| Changed | `app/src/main/res/drawable/ic_stat_focusguard.xml` | Supply a transparent white 24 dp shield with a cut-out check mark. |
| Removed | `app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml` | Move to the minimum SDK resource directory. |
| Removed | `app/src/main/res/mipmap-anydpi-v26/ic_launcher_round.xml` | Move to the minimum SDK resource directory. |
| Removed | `app/src/main/res/values-night/focus_overlay_colors.xml` | The shared Compose theme now supplies overlay colors. |
| Removed | `app/src/main/res/values/focus_overlay_colors.xml` | The shared Compose theme now supplies overlay colors. |
| Changed | `app/src/main/res/values/strings.xml` | Describe the actual scope of the accessibility service. |
| Changed | `app/src/main/res/xml/accessibility_service_config.xml` | Use a safe initial package filter and bounded window event types. |
| Changed | `app/src/test/java/com/focusguard/app/AccessibilityServiceScopeBuilderTest.kt` | Cover empty, video-only and browser-only scopes and protected exclusions. |
| Changed | `app/src/test/java/com/focusguard/app/DnsUpstreamPolicyTest.kt` | Pin the Android runtime for resolver fallback coverage. |
| Changed | `app/src/test/java/com/focusguard/app/DomainBlocklistTest.kt` | Cover exact, wildcard, parent, heuristic and malformed domains. |
| Changed | `app/src/test/java/com/focusguard/app/FocusNotificationTest.kt` | Check five densities, grouping, styles, routes, redaction and title limits. |
| Changed | `app/src/test/java/com/focusguard/app/FocusPrefsReliabilityTest.kt` | Exercise overlapping lock recovery through reboot, bounded deadlines and rule and banking restrictions. |
| Changed | `app/src/test/java/com/focusguard/app/FocusPrefsScheduleMigrationTest.kt` | Exercise old preferences, conflicts, migration and malformed sections. |
| Changed | `app/src/test/java/com/focusguard/app/ForegroundEventGateTest.kt` | Replay foreground evidence, rotations and legacy resume behavior. |
| Removed | `app/src/test/java/com/focusguard/app/InterventionEdgeGestureTest.kt` | Shared Compose window lifecycle and inset handling replace the legacy view implementation. |
| Changed | `app/src/test/java/com/focusguard/app/InterventionOverlayControllerTest.kt` | Check guarded creation, durations and idempotent cleanup. |
| Removed | `app/src/test/java/com/focusguard/app/InterventionOverlayRulesTest.kt` | Shared Compose window lifecycle and inset handling replace the legacy view implementation. |
| Changed | `app/src/test/java/com/focusguard/app/LockPolicyTest.kt` | Verify precedence, exact exemptions, banking and pass revocation. |
| Removed | `app/src/test/java/com/focusguard/app/OverlayWindowFrameCalculatorTest.kt` | Shared Compose window lifecycle and inset handling replace the legacy view implementation. |
| Removed | `app/src/test/java/com/focusguard/app/PendingScheduleMembershipChangeTest.kt` | Direct transactional edits and explicit sheet confirmation replace pending callbacks. |
| Removed | `app/src/test/java/com/focusguard/app/PendingScheduleTimeChangeTest.kt` | Direct transactional edits and explicit sheet confirmation replace pending callbacks. |
| Removed | `app/src/test/java/com/focusguard/app/PendingUserActionTest.kt` | Direct transactional edits and explicit sheet confirmation replace pending callbacks. |
| Changed | `app/src/test/java/com/focusguard/app/PermissionAuditTest.kt` | Test readiness and independent grants. |
| Changed | `app/src/test/java/com/focusguard/app/PersonalizationAndStatsStoreTest.kt` | Exercise streaks, midnight, repeated hours, attempts and personalized greetings. |
| Changed | `app/src/test/java/com/focusguard/app/PomodoroActionReceiverTest.kt` | Exercise phase identity, deadlines and early stop rules. |
| Changed | `app/src/test/java/com/focusguard/app/ScheduleCoordinatorTest.kt` | Exercise transactions, concurrent completion, rollback and restore guards. |
| Changed | `app/src/test/java/com/focusguard/app/SettingsTamperGuardTest.kt` | Cover untrusted, ambiguous, dedicated and repair activities. |
| Changed | `app/src/test/java/com/focusguard/app/StudentPlannerStoreTest.kt` | Test minute inputs, intervals, continuous schedules and exams. |
| Changed | `app/src/test/java/com/focusguard/app/SystemGuardIntentsAndVpnTest.kt` | Test battery requests, guarded fallbacks, stale reset confirmations, admin activation and removal, secure settings and VPN behavior. |
| Removed | `app/src/test/java/com/focusguard/app/UninstallPromptVerifierTest.kt` | Strict-only targeting tests replace installer text heuristics. |
| Changed | `gradle.properties` | Consolidate heap settings and bound local build concurrency and KSP cache writes. |
| Added | `app/schemas/com.focusguard.app.FocusDatabase/1.json` | Check in the first Room schema for migration review. |
| Added | `app/src/androidTest/java/com/focusguard/app/FocusGuardDeviceTest.kt` | Exercise setup, recreation, on-demand app labels, navigation, credit visibility and cancellation of locked focus. |
| Added | `app/src/main/java/com/focusguard/app/BackupManager.kt` | Write portable snapshots and verified encrypted SAF generations with retry work. |
| Added | `app/src/main/java/com/focusguard/app/FocusRepository.kt` | Serialize Room changes, migration, snapshots, restore and the final lock check before resetting app data. |
| Added | `app/src/main/java/com/focusguard/app/FocusState.kt` | Model durable settings, local dates, sessions, protection during all work timers, locks, passes and recovery deadlines. |
| Added | `app/src/main/java/com/focusguard/app/GuardRuntime.kt` | Track foreground evidence, bound duplicate event history, reuse schedule results within a minute and coordinate services. |
| Added | `app/src/main/java/com/focusguard/app/LegacyImport.kt` | Translate the four prior preference stores without mutating source files. |
| Added | `app/src/main/java/com/focusguard/app/ManageStorageActivity.kt` | Show active locks or recovery from Android storage settings and confirm eligible resets. |
| Added | `app/src/main/java/com/focusguard/app/Profile.kt` | Define serializable personalization and goal choices. |
| Added | `app/src/main/java/com/focusguard/app/ProtectedApps.kt` | Resolve critical handlers and exact compatibility packages and sanitize rules. |
| Added | `app/src/main/java/com/focusguard/app/Snapshot.kt` | Validate and migrate portable data and authenticate encrypted JSON. |
| Added | `app/src/main/java/com/focusguard/app/WindowContentEventThrottle.kt` | Keep content-event throttling separately from obsolete global detection. |
| Added | `app/src/main/java/com/focusguard/app/WindowEvidence.kt` | Validate scoped roots and feed identity, and release owned platform data on every exit. |
| Added | `app/src/main/java/com/focusguard/app/ui/components/BackupPanel.kt` | Provide folder selection, recovery credentials, preview and confirmed replacement. |
| Added | `app/src/main/res/drawable/ic_launcher_monochrome.xml` | Cut the dial out of a single-color shield for themed launchers. |
| Added | `app/src/main/res/mipmap-anydpi/ic_launcher.xml` | Define the adaptive launcher icon and monochrome layer at the minimum SDK. |
| Added | `app/src/main/res/mipmap-anydpi/ic_launcher_round.xml` | Define the round launcher icon with a monochrome layer. |
| Added | `app/src/main/res/values-night/colors.xml` | Adapt the opening background to night mode. |
| Added | `app/src/main/res/values/styles.xml` | Define the splash, app theme and notification accent. |
| Added | `app/src/main/res/xml-v28/backup_rules.xml` | Allow only the portable file, requiring encrypted transport on API 28–30. |
| Added | `app/src/main/res/xml/backup_rules.xml` | Limit Android 8 system backups to the portable file. |
| Added | `app/src/main/res/xml/data_extraction_rules.xml` | Separate cloud backup and device transfer inclusions. |
| Added | `app/src/test/java/com/focusguard/app/GuardLifecycleTest.kt` | Test service disconnects, window failures, grants, domain index coverage and corruption, cache invalidation and DNS offsets. |
| Added | `app/src/test/java/com/focusguard/app/MonitoringTest.kt` | Account for short, overlapping, protected and delayed events and verify schedule changes and pass expiry. |
| Added | `app/src/test/java/com/focusguard/app/NotificationControlsTest.kt` | Verify denied alerts, timer actions, child limits and summary removal. |
| Added | `app/src/test/java/com/focusguard/app/RecoveryAndRolesTest.kt` | Test role changes, retained notification settings, Android restore and inaccessible or truncated backups. |
| Added | `app/src/test/java/com/focusguard/app/SnapshotTest.kt` | Test current and legacy JSON, encrypted restore, revoked access, full storage, truncation and invalid values. |
| Added | `app/src/test/java/com/focusguard/app/StorageAccessTest.kt` | Check overlapping locks, the banking pause, timer expiry, recovery and admin deactivation before erasure. |
| Added | `app/src/test/java/com/focusguard/app/WindowEvidenceTest.kt` | Test feed IDs, stale roots, excluded packages, exit timing and resource ownership. |
| Added | `docs/V2-files.md` | Map working tree changes to features and verification. |
| Added | `docs/V2-verification.md` | Document the storage layout, recovery steps, runnable checks and physical device matrix. |
| Added | `openspec/changes/focusguard-v2-production-overhaul/.openspec.yaml` | Identify the change and workflow. |
| Added | `openspec/changes/focusguard-v2-production-overhaul/design.md` | Record architectural decisions, constraints and acceptance matrix. |
| Added | `openspec/changes/focusguard-v2-production-overhaul/proposal.md` | Define the scope, goals and affected capabilities. |
| Added | `openspec/changes/focusguard-v2-production-overhaul/specs/activity-tracking-and-insights/spec.md` | Define scenarios for activity tracking and insights. |
| Added | `openspec/changes/focusguard-v2-production-overhaul/specs/backup-and-restore/spec.md` | Define scenarios for backup and restore. |
| Added | `openspec/changes/focusguard-v2-production-overhaul/specs/banking-and-hybrid-enforcement/spec.md` | Define scenarios for banking and hybrid enforcement. |
| Added | `openspec/changes/focusguard-v2-production-overhaul/specs/deadlock-and-lifecycle-reliability/spec.md` | Define scenarios for deadlock and lifecycle reliability. |
| Added | `openspec/changes/focusguard-v2-production-overhaul/specs/enforcement-reliability/spec.md` | Define scenarios for enforcement reliability. |
| Added | `openspec/changes/focusguard-v2-production-overhaul/specs/intervention-overlay-and-notifications/spec.md` | Define scenarios for intervention overlay and notifications. |
| Added | `openspec/changes/focusguard-v2-production-overhaul/specs/permission-onboarding/spec.md` | Define scenarios for permission onboarding. |
| Added | `openspec/changes/focusguard-v2-production-overhaul/specs/responsive-ratio-ui/spec.md` | Define scenarios for responsive ratio ui. |
| Added | `openspec/changes/focusguard-v2-production-overhaul/specs/student-focus-and-personalization/spec.md` | Define scenarios for student focus and personalization. |
| Added | `openspec/changes/focusguard-v2-production-overhaul/tasks.md` | Track implementation and the remaining physical checks. |
