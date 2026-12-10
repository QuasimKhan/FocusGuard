# Design

## Context

FocusGuard is a single-module Android Kotlin + Jetpack Compose application (`minSdk = 26`, `targetSdk = 35`) with a pure-Kotlin policy layer (`LockPolicy`, `ScheduleBoundaryCalculator`, `InterventionOverlayRules`, `ForegroundEventGate`, `UninstallPromptVerifier`) backed by Robolectric/JUnit unit tests, `FocusAccessibilityService` (1,473 lines), `DnsVpnService` (410 lines), `FocusPrefs` (470 lines), and `MainActivity` (3,461 lines). See `proposal.md` for motivation and `specs/*/spec.md` for behavioral contracts.

## Goals / Non-Goals

**Goals:**
- Enforce a welcoming, zero-jargon first-launch permission wizard before `FocusDashboard`, handling Android 13+ sideloaded Restricted Settings, permanently denied notifications, OEM Auto-Start non-queryability, Accessibility connection latency, and post-setup revocations without deadlocks.
- Prevent Force Stop, Clear Storage/Data, Accessibility/Device Admin deactivation, VPN disconnect, and Uninstall across stock Android, Pixel, Samsung, MIUI/HyperOS, ColorOS/Realme, Vivo/iQOO, OnePlus, Transsion, Play Store, and launchers whenever Armor or an active protection/focus mode is running.
- Upgrade the UI to a cohesive Material 3 light/dark consumer design with plain everyday wording, a more usable Study Mode, and built-in visual assistant graphics & tooltips.
- Fix all discovered reliability, concurrency, and theming bugs while modularizing `MainActivity.kt` and `FocusAccessibilityService.kt` cleanly.

**Non-Goals:**
- Changing core app blocking (`LockPolicy`), Daily Study Window boundaries (`ScheduleBoundaryCalculator`), Shorts/Reels view-ID detection logic, or DNS packet parsing/blackholing (`DnsVpnService` protocol rules).
- Device Owner / MDM provisioning via ADB (FocusGuard remains a standard zero-root consumer app).
- Adding cloud telemetry, analytics, or external dependencies beyond standard AndroidX/Compose BOM libraries already configured.

## Decisions

### 1. Package & Module Organization (Modular Refactor)
Split monolithic files into focused files inside `com.focusguard.app`:
- `data/`: `FocusPrefs.kt`, `DomainBlocklist.kt`, `LaunchableAppInventory.kt`, `PendingUserAction.kt`, `PendingScheduleTimeChange.kt`, `PendingScheduleMembershipChange.kt`, `UpdateChecker.kt`.
- `policy/`: `LockPolicy.kt`, `ScheduleBoundaryCalculator.kt`, `InterventionOverlayRules.kt`, `ForegroundEventGate.kt`, `UninstallPromptVerifier.kt`, `SettingsTamperGuard.kt` (new pure decision helper for App Info / Force Stop / Clear Data / Accessibility / Device Admin / VPN settings detection).
- `service/`: `FocusAccessibilityService.kt` (slimmed event coordinator), `InterventionOverlayController.kt` (themed `WindowManager` overlays & protection notices), `DnsVpnService.kt`, `ScheduleCoordinator.kt`, `BootReceiver.kt`, `ScheduleBoundaryReceiver.kt`, `FocusNotifier.kt`, `FocusNotificationCopy.kt`, `SystemGuardIntents.kt`.
- `ui/theme/`: `FocusGuardTheme.kt` (semantic colors, typography, zero hardcoded dark-only hex values).
- `ui/components/`: `AssistantGraphics.kt` (custom Compose `Canvas` / vector illustrations & `?` info tooltip sheet), `CommonComponents.kt` (`FocusGuardMark`, `SectionPanel`, `SegmentedNavBar`, `ResponsivePromptDialog`, `StatusLine`, `AppIconBadge`).
- `ui/onboarding/`: `OnboardingGate.kt`, `WelcomeLaunchScreen.kt`, `PermissionSetupScreen.kt` (with `PermissionStateMonitor` combining `AccessibilityManager`, `Settings.Secure`, `PowerManager`, `DevicePolicyManager`, `AlarmManager`, `NotificationManager`, and `FocusPrefs`).
- `ui/screens/`: `FocusDashboard.kt`, `AppsTab.kt`, `WebTab.kt`, `StudyModeTab.kt`, `ArmorTab.kt`.

*Alternative considered*: Leaving all Compose UI in `MainActivity.kt` and adding onboarding there. Rejected because 3,461 lines already degrades readability and reviewability; splitting by layer keeps existing unit tests working with zero package-migration churn if classes stay in `com.focusguard.app` (or cleanly organized subpackages/files within `com.focusguard.app`). Keeping package `com.focusguard.app` while splitting into separate `.kt` files avoids breaking any manifest/test references!

### 2. Anti-Tamper Scope & Deadlock-Free Watchdog (`SettingsTamperGuard`)
Separate pure screen classification (`SettingsTamperGuard`) from `FocusAccessibilityService` so it is 100% unit-testable:
- **Activation Gate**: Watchdog activates ONLY when `FocusPrefs.isOnboardingCompleted(context)` is `true` AND `FocusPrefs.isTamperProtectionActive(context)` is `true` (`isProtectionLocked(context) || isMasterActive(context)`).
  - Wait: what if a user wants to uninstall when *only* `Master Shield` is on (no Strict Lock / Schedule / Locked Study Timer)? The themed protection notice overlay provides two actions: `"Got it"` and `"Open FocusGuard"` (when not locked by Strict Lock/Schedule/Timer, tapping `"Open FocusGuard"` lets them pause Main Shield in 1 tap and then uninstall cleanly; when locked by Strict Lock/Schedule/Timer, it clearly explains when the lock ends).
- **Watched Package Surfaces**:
  - Settings & Security Centers: `com.android.settings`, `com.samsung.android.settings`, `com.miui.securitycenter`, `com.oplus.securitypermission`, `com.coloros.safecenter`, `com.iqoo.secure`, `com.vivo.permissionmanager`, `com.oneplus.security`, `com.transsion.phonemaster`.
  - Package Installers & Stores: `com.android.packageinstaller`, `com.google.android.packageinstaller`, `com.miui.packageinstaller`, `com.samsung.android.packageinstaller`, `com.oplus.appdetail`, `com.android.vending` (Play Store FocusGuard listing when uninstall/disable visible).
  - Common OEM Launchers (inline uninstall confirmation dialogs): `com.android.launcher3`, `com.google.android.apps.nexuslauncher`, `com.miui.home`, `com.sec.android.app.launcher`, `com.oppo.launcher`, `com.oneplus.launcher`.
- **Target Verification (Strict FocusGuard Identity)**:
  - Before blocking App Info, Force Stop, Clear Data, Accessibility toggle, Device Admin deactivation, or Uninstall, `SettingsTamperGuard` verifies that visible window text contains FocusGuard's app label or `"com.focusguard.app"` alongside action indicators (e.g., `"force stop"`, `"clear data"`, `"clear storage"`, `"uninstall"`, `"deactivate"`, `"use focusguard"`, `"stop"`, `"turn off"`), OR global lock-protected settings (`"private dns"`, `"set time automatically"`, `"date & time"`, `"device admin"`, `"always-on vpn"` / `"disconnect"` when FocusGuard VPN is active).
  - Note: Handle both straight apostrophe `'` and typographic `’` (`don't` / `don’t`) when cancelling dialogs, and search parent clickable containers if the text node itself is not clickable.
- **Exit Strategy**:
  - For confirmation dialogs: attempt clicking Cancel/Keep/No -> fallback `GLOBAL_ACTION_BACK` + `GLOBAL_ACTION_HOME` + themed protection notice overlay (replacing raw dark RGB `showProtectionNotice`).

### 3. Onboarding State Machine & Deadlock Prevention
- **Persistence**: `KEY_ONBOARDING_COMPLETED` in `FocusPrefs`.
  - Auto-migration for existing users: if `onboarding_completed` is unset AND `Accessibility` + `Battery Unrestricted` + `Device Admin` are already active, mark completed automatically.
- **Live Permission Snapshot (`PermissionAudit`)**:
  1. `accessibilityEnabled`: true if `FocusAccessibilityService.isConnected` OR `AccessibilityManager.getEnabledAccessibilityServiceList(FEEDBACK_ALL_MASK)` contains `FocusAccessibilityService` OR `Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES` includes it (eliminating the `onServiceConnected` timing race).
  2. `batteryUnrestricted`: `SystemGuardIntents.isBatteryUnrestricted(context)`.
  3. `deviceAdminActive`: `DevicePolicyManager.isAdminActive(...)`.
  4. `notificationsGranted`: `Build.VERSION.SDK_INT < 33` OR `FocusNotifier.readiness(context).permissionGranted`.
  5. `exactAlarmsGranted`: `ScheduleCoordinator.canScheduleExact(context)`.
  6. `oemAutoStartDone`: `!SystemGuardIntents.supportsOemAutoStart(context)` OR `FocusPrefs.isAutoStartAcknowledged(context)`.
- **Deadlock Mitigations**:
  - **Sideloaded Android 13+ Restricted Settings**: Step 1 includes a compact visual guide ("If the switch is greyed out: tap App Info below -> tap the 3 dots at top-right -> Allow restricted settings") + a direct `"Open App Info"` secondary action.
  - **Notifications Permanently Denied**: Track `KEY_NOTIF_PERMISSION_ASKED` in prefs; if `permissionGranted == false` and `askedBefore && !shouldShowRequestPermissionRationale`, route directly to `Settings.ACTION_APP_NOTIFICATION_SETTINGS` (fallback `openAppInfo`).
  - **All Settings Intents**: Centralized safe launcher helper (`try/catch` + `resolveActivity` + `openAppInfo` fallback) in `SystemGuardIntents`.
  - **Lifecycle Refresh**: `LifecycleEventEffect(Lifecycle.Event.ON_RESUME)` refreshes `PermissionAudit` immediately upon returning from any Android Settings screen.

### 4. Reliability & Concurrency Fixes
- **Wildcard Regex Fix (`DomainBlocklist.kt`)**: Convert glob `*` safely without `Regex.escape` `\Q...\E` bug by splitting on `*` and escaping each literal segment:
  `rule.split("*").joinToString(".*") { Regex.escape(it) }` wrapped in `^...$`.
  Also check `FocusPrefs.isEnforcementActive(context)` instead of `isMasterActive(context)`.
- **VPN Lifecycle & Tunnel State (`DnsVpnService.kt`)**:
  - Track actual tunnel running state (`DnsVpnService.isTunnelActive`) separately from user preference `KEY_VPN_ENABLED` so `stopVpn()` never fights `isProtectionLocked` while the UI shows accurate status.
  - Only start foreground notification after validating `builder.establish()`, or call `stopForeground(STOP_FOREGROUND_REMOVE); stopSelf()` immediately if `establish()` returns `null`.
  - Cache `InetAddress.getByName(UPSTREAM_DNS)` once and use a bounded thread pool (`Executors.newFixedThreadPool(8)`).
- **Thread-Safe `FocusPrefs`**:
  - Synchronize `getPomodoroRemainingMs` / `stopPomodoro` / `startPomodoro` on a lock object and use `.commit()` when clearing expired `KEY_POMO_END_ELAPSED_MS` so `recordCompletedSession` can never double-fire.
  - Return `.toSet()` defensive copies from `getBlockedPackages`, `getPausedPackages`, and `getCustomBlockedDomains`.
- **Throttled Usage Tracking & Shared App Inventory**:
  - Buffer distraction usage increments in memory inside `FocusAccessibilityService` and flush to `FocusPrefs` every 15 seconds (or on app switch / `onUnbind`).
  - Reuse `LaunchableAppInventory` in `AppsTab` so `PackageManager` never runs on the Compose UI thread.

### 5. Non-Technical UX, Assistant Graphics & Study Mode
- **Copy Dictionary**: Consistently replace jargon:
  - "Accessibility & Settings Watchdog" -> "App & Screen Guard"
  - "Local DNS & Mirror Firewall" -> "Website & Adult Blocker"
  - "Device Admin deactivation warning" -> "Uninstall Protection"
  - "Battery optimization: No restrictions" -> "Background Protection (Never Sleep)"
  - "Pomodoro" -> "Focus Timer"
  - "Strict Lock" / "Cooldown" -> "Strict Focus Lock" / "Wait Timer"
  - Tabs: `"Apps"`, `"Websites"`, `"Study"`, `"Armor"`
- **Visual Assistant**:
  - Custom Compose `Canvas` illustrations on the Welcome Launch screen, each Onboarding step, and empty states.
  - Reusable `AssistantTipButton` (`?` icon) opening a clean Material 3 modal bottom sheet / dialog with plain-language explanation + visual summary for every section.
- **Study Mode Usability**:
  - Prominent circular/linear progress indicator during active Focus Timer, quick preset chips (`25m`, `50m`, `90m`), clear "What will be blocked" chip summary, and readable Daily Study Hours card (`"Active 06:00 AM – 10:00 PM · X apps guarded"`).

## Risks / Trade-offs

- **[OEM Settings Localization & Label Differences]** -> Detection keywords cover common English stock/OEM strings (`Force stop`, `Clear data`, `Clear storage`, `Uninstall`, `Deactivate`, `Turn off`, `Private DNS`, `Date & time`) plus package-ID / App-Info structural cues; non-English system locales may vary on some OEM dialogs. Mitigation: combine package-name targeting (`packageinstaller`, `securitycenter`, `settings`) with FocusGuard app-name/package-name matching and safe fail-open for unrelated apps.
- **[Strict Watchdog False Positives]** -> Blocking Settings too broadly could block legitimate permission granting. Mitigation: disable tamper watchdog entirely during onboarding (`!isOnboardingCompleted`), scope checks strictly to screens identifying FocusGuard (or global clock/DNS during lock), and never block when `isTamperProtectionActive` is false.
- **[Robolectric / Unit Test Execution]** -> New UI & service refactoring must preserve existing unit test contracts (`LockPolicyTest`, `UninstallPromptVerifierTest`, `ForegroundEventGateTest`, `InterventionOverlayRulesTest`, etc.). Mitigation: keep pure logic objects intact in `com.focusguard.app`, update `UninstallPromptVerifierTest` only where intentional behavior expanded (e.g., FocusGuard App Info Force Stop blocking during active lock), and add dedicated tests for `SettingsTamperGuard`, wildcard `DomainBlocklist`, and `OnboardingGate`.
