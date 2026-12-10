# Proposal

## Why

FocusGuard currently lands new users directly on the main dashboard without required permissions configured, exposes technical jargon throughout the UI, allows users to bypass active protection via **Force Stop** / **Clear Data** / **Accessibility Disable** / **Uninstall** on App Info and Settings screens, and contains several reliability bugs (broken wildcard domain blocking, VPN lock-state desynchronization, main-thread `PackageManager` queries, and race conditions). Addressing these together transforms FocusGuard into a reliable, deadlock-free, industry-grade consumer app understandable by anyone with zero technical background.

## What Changes

- **First-Launch Welcome & Mandatory Setup Wizard**: Introduce a welcoming launch flow and guided permission setup screen that every new user completes before reaching the dashboard, written in plain everyday language with visual step guides and full deadlock protection (handling Android 13+ sideloaded Restricted Settings, permanently denied notifications, OEM Auto-Start limitations, Accessibility connection latency, missing Settings intents, and later permission revocation).
- **Tamper-Resistant Anti-Force-Stop & Anti-Uninstall Guard**: Extend the Accessibility watchdog so users cannot Force Stop, Clear Data, turn off Accessibility/Device Admin, disconnect locked Web Shield VPN, or uninstall FocusGuard whenever Armor or an active protection/focus mode is running—while ensuring zero deadlock during initial setup or when protection is unlocked/paused.
- **Non-Technical Consumer UI, Assistant Graphics & Study Mode Usability**: Overhaul all onboarding, dashboard, overlay, and dialog copy into friendly, jargon-free language; add custom vector/Canvas visual assistant graphics and contextual `?` tooltips/helper sheets; make Study Mode clearer and faster to configure; and upgrade the visual system to a polished, industry-grade Material 3 light & dark UI (removing hardcoded dark-only hex colors).
- **Bug Fixes & Modular Code Quality**: Fix wildcard domain regex escaping (`Regex.escape` `\Q...\E` bug), fix `DnsVpnService` foreground notification leak and lock-state desync, synchronize `FocusPrefs` Pomodoro/cooldown state & defensive `StringSet` copies, move `AppsAndShortsTab` app loading off the UI thread, make UI tickers lifecycle-aware, and split monolithic `MainActivity.kt` (3,461 lines) and `FocusAccessibilityService.kt` (1,473 lines) into clean, single-responsibility modules without changing core blocking/schedule/DNS logic.

## Capabilities

### New Capabilities
- `permission-onboarding`: First-launch welcome and mandatory step-by-step permission setup flow with plain-language guidance, deadlock-free OS/OEM edge-case recovery, and revocation handling.
- `tamper-resistance`: Runtime protection against Force Stop, Clear Data, Uninstall, Accessibility/Device Admin deactivation, and protected system setting tampering whenever Armor or an active lock/focus mode is engaged.
- `study-mode-ux`: Jargon-free consumer UX, Study Mode usability improvements (visual timer, clear active-rule summary, quick helpers), custom visual assistant graphics/tooltips, and cohesive light/dark Material 3 polish.
- `enforcement-reliability`: Reliability, concurrency, and architectural cleanup across domain wildcard matching, VPN service lifecycle, thread-safe preferences, Accessibility connection detection, and modular code structure while preserving existing policy logic.

### Modified Capabilities
<!-- None: no existing specs exist in openspec/specs/ yet. -->

## Impact

- **App UI & Navigation**: `MainActivity.kt` refactored into `ui/theme/`, `ui/components/`, `ui/onboarding/`, and `ui/screens/` packages with a dedicated launch/setup gate before `FocusDashboard`.
- **Accessibility & Anti-Tamper**: `FocusAccessibilityService.kt` modularized alongside expanded `UninstallPromptVerifier` / new Settings-guard rules (`AppInfo`, `Accessibility`, `Device Admin`, `VPN`, `PackageInstaller`, `Play Store`, and OEM security centers) and themed overlay/notice components.
- **Core Services & State**: Updates to `FocusPrefs.kt`, `DomainBlocklist.kt`, `DnsVpnService.kt`, `SystemGuardIntents.kt`, `BootReceiver.kt`, and `FocusNotifier.kt`.
- **Testing**: Expanded JVM/Robolectric unit tests covering wildcard matching, tamper-guard prompt/screen verification, onboarding state & deadlock recovery, and preference synchronization.
