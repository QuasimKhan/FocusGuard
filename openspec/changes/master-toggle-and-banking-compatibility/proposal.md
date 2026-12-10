# Proposal

## Why

The dashboard's master switch does not currently act as a global off switch: active protection locks can keep enforcement running, and the VPN can restart independently after the app resumes or the device reboots. Some banking apps also restrict use when Accessibility services are enabled; FocusGuard needs a compatibility path that avoids interfering with selected banking apps without concealing or disabling its service.

## What Changes

- Make Master OFF an authoritative pause for FocusGuard enforcement, including app blocking, schedules and lock enforcement, Shorts/Reels handling, website filtering, tamper enforcement, and related Accessibility-event processing.
- Stop the live VPN tunnel while Master is off, preserve the user's per-feature settings and rules, and prevent app-resume or boot flows from restarting configured protections until Master is on again.
- When Master is turned on, resume only configured features. Start the VPN only when it was previously enabled and Android VPN authorization is available; report unmet permission or service requirements accurately.
- Ship a curated, built-in list of exact banking, payment, and railway app package IDs that FocusGuard exempts from its own app rules and Accessibility processing; do not expose a user-managed exception picker. Corporate apps are added only when their exact package IDs are identified and verified.
- Do not hide the Accessibility service, dismiss banking-app security warnings, or bypass a bank's own restrictions. A bank that refuses operation while any Accessibility service is enabled remains outside FocusGuard's control.
- Preserve existing app rules, schedules, timers, VPN preference, and other configuration. Do not change their behavior while Master is on except for the explicit banking-app exception.

## Capabilities

### New Capabilities
- `master-protection-control`: Defines the global enable/disable behavior for configured FocusGuard protection features.
- `banking-app-compatibility`: Defines built-in exact-package exemptions and the boundary between FocusGuard non-interference and third-party Accessibility restrictions.

### Modified Capabilities

None. The project has no main specs yet; the new requirements are captured as new change capabilities.

## Impact

- **Dashboard and preferences:** `FocusDashboard.kt` and `FocusPrefs.kt` for authoritative master state, preserved feature configuration, accurate active/configured status, and a built-in package allowlist without user-facing exception controls.
- **Policy and Accessibility:** `LockPolicy.kt`, `FocusAccessibilityService.kt`, `ForegroundEventGate.kt`, `SettingsTamperGuard.kt`, and `DomainBlocklist.kt` for master gating and banking-app non-interference.
- **VPN lifecycle:** `DnsVpnService.kt`, `BootReceiver.kt`, and `MainActivity.kt` to stop and resume the live tunnel without losing the user's VPN choice or restarting protection while Master is off.
- **Validation:** focused policy, event-gate, tamper-guard, VPN lifecycle, and Robolectric tests, followed by device testing with Accessibility enabled and no real payment.
- **Dependencies:** No new external dependencies or Android permissions are intended.
