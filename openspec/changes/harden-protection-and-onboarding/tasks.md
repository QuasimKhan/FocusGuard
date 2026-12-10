# Tasks

## 1. Core Reliability & Preference Hardening

- [x] 1.1 Fix wildcard domain regex compilation in `DomainBlocklist` (split on `*` + `Regex.escape` per literal segment) and update `isBlocked` to check `FocusPrefs.isEnforcementActive(context)`; verify with new unit tests in `DomainBlocklistTest.kt` covering `*shorts*`, `*.desi`, literal dots, and locked enforcement.
- [x] 1.2 Harden `FocusPrefs` concurrency and state invariants: synchronize Pomodoro expiry/completion (`getPomodoroRemainingMs`, `startPomodoro`, `stopPomodoro`), return defensive `.toSet()` copies from `getBlockedPackages`, `getPausedPackages`, and `getCustomBlockedDomains`, add `isOnboardingCompleted` / `setOnboardingCompleted` / `isTamperProtectionActive` / `wasNotificationPermissionAsked` flags, and verify with unit tests in `FocusPrefsReliabilityTest.kt`.
- [x] 1.3 Fix `DnsVpnService` lifecycle bugs: clean up foreground notification and call `stopSelf()` if `builder.establish()` returns null, track live `isTunnelActive` state separately from `KEY_VPN_ENABLED` on `onRevoke()`/`onDestroy()`, cache `InetAddress.getByName(UPSTREAM_DNS)`, bound the DNS executor pool, and verify with Robolectric/unit tests.
- [x] 1.4 Add safe Settings intent dispatch helpers in `SystemGuardIntents` (catching `ActivityNotFoundException` and falling back cleanly to `openAppInfo` or general settings) for Accessibility, Notifications, Exact Alarms, Device Admin, VPN, and OEM Auto-Start, plus `isAccessibilityEnabledInSystem(context)` combining live connection with `AccessibilityManager` / `Settings.Secure`; verify with unit tests.

## 2. Anti-Force-Stop, Clear-Data & Anti-Uninstall Tamper Guard

- [x] 2.1 Implement pure `SettingsTamperGuard` decision engine covering FocusGuard App Info (`Force stop`, `Clear data`, `Clear storage`, `Uninstall`), Accessibility Service toggle/disable prompts, Device Admin deactivation, locked VPN disconnect, Private DNS, Date & Time, and expanded `UninstallPromptVerifier` targets (installers, Play Store, OEM security centers, launchers, curly/straight apostrophes), while failing open during onboarding, unlocked state, or on unrelated apps; verify with comprehensive tests in `SettingsTamperGuardTest.kt` and `UninstallPromptVerifierTest.kt`.
- [x] 2.2 Extract themed `InterventionOverlayController` from `FocusAccessibilityService` so both the full-screen intervention overlay and the protection notice banner use semantic `focus_overlay_colors.xml` light/dark styling, clear plain-language copy, and deadlock-free `"Got it"` / `"Open FocusGuard"` actions; verify overlay rules and notice rendering in Robolectric tests.
- [x] 2.3 Wire `SettingsTamperGuard` and throttled in-memory usage flushing into `FocusAccessibilityService`, splitting node traversal/cancel-click helpers (searching clickable parent containers and curly/straight apostrophes) cleanly and verifying `./gradlew testDebugUnitTest` passes.

## 3. Code Modularization & Industry-Grade Material 3 Design System

- [ ] 3.1 Extract `FocusGuardTheme` (`ui/theme/FocusGuardTheme.kt`) with complete semantic light/dark Material 3 color tokens and typography, replacing all hardcoded dark hex colors (`0xFF1E3A5F`, `0xFF334155`, `0xFF0C4A6E`, `0xFFBAE6FD`, etc.) across banners, nav bar, chips, and cards; verify contrast and theme compilation via debug build.
- [ ] 3.2 Extract reusable UI primitives (`CommonComponents.kt`) and custom Compose `Canvas` visual assistant illustrations & `?` interactive tooltip helper sheets (`AssistantGraphics.kt`) using plain everyday consumer language; verify minimum 48dp touch targets and responsive layout behavior.

## 4. First-Launch Welcome & Deadlock-Free Permission Onboarding

- [ ] 4.1 Implement `PermissionAudit` and `OnboardingGate` state controller with automatic migration for existing users who already have core permissions, `ON_RESUME` lifecycle refresh, and `AccessibilityManager` + `isConnected` live connection state; verify all state transitions and edge cases with unit tests in `PermissionAuditTest.kt`.
- [ ] 4.2 Build `WelcomeLaunchScreen` (clean consumer launch intro with custom FocusGuard shield illustration and plain-language benefits) and `PermissionSetupScreen` (step-by-step guided setup for App & Screen Guard, Background Protection, Uninstall Protection, Alerts & Exact Timers, OEM Background Start when applicable, and optional Web Blocker), including Android 13+ sideloaded "Restricted Settings" helper + App Info shortcut, permanently denied notification fallback to App Notification Settings, and safe post-setup revocation recovery; verify compilation and interactive edge-case flows.

## 5. Consumer Dashboard, Plain Copy & Study Mode Usability

- [ ] 5.1 Modularize dashboard tabs into `FocusDashboard.kt`, `AppsTab.kt` (reusing off-main-thread `LaunchableAppInventory` instead of UI-thread `PackageManager` queries), `WebTab.kt`, and `ArmorTab.kt` (reactively observing `autoStartAckState` and live VPN tunnel state), with lifecycle-aware (`STARTED`) polling and plain, jargon-free text + `?` assistant tooltips throughout.
- [ ] 5.2 Upgrade `StudyModeTab.kt` usability with visual Focus Timer progress indicator, plain-language active schedule summary banner (`"06:00 AM – 10:00 PM · X apps guarded"`), intuitive app selection/status chips, and friendly assistant tooltips; verify all Study Mode interactions and existing schedule/lock policy tests pass.
- [ ] 5.3 Update notification and overlay copy (`FocusNotificationCopy.kt`, `FocusNotifier.kt`, `strings.xml`) to match everyday non-technical terminology while keeping existing alert channels and behavior intact; verify `FocusNotificationTest` passes.

## 6. End-to-End Verification

- [ ] 6.1 Run the full unit test suite (`./gradlew testDebugUnitTest`) and `./gradlew assembleDebug` to confirm zero compile errors, zero regressions across existing tests (`LockPolicyTest`, `ScheduleBoundaryCalculatorTest`, `ForegroundEventGateTest`, `InterventionOverlayRulesTest`, `OverlayWindowFrameCalculatorTest`, `VpnConsentGateTest`, etc.), and clean build output.

## Workflow follow-up

- Review the proposal, specs, design, and tasks; when ready, run `openspec apply` (or tell the agent to implement `harden-protection-and-onboarding`).
- Archive the change once implementation and verification are complete.
