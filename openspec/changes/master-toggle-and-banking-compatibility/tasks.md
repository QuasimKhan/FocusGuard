# Tasks

## 1. Authoritative Master Enforcement Gate

- [x] 1.1 Make Master OFF take precedence over protection locks in `FocusPrefs` and `LockPolicy`, while preserving saved lock/schedule state; update `LockPolicyTest` and preference tests to prove locked enforcement is inactive when Master is off and resumes when turned on.
- [x] 1.2 Gate Accessibility processing, overlay restoration, and tamper enforcement on Master; clear FocusGuard overlays when Master turns off and avoid UI inspection/actions while paused; add focused service/policy tests for no app, Shorts/Reels, or overlay actions while off.
- [x] 1.3 Gate domain filtering and scheduled enforcement/transition notices on Master without clearing schedule configuration; add tests proving Master OFF suppresses enforcement and Master ON preserves existing schedule-boundary behavior.

## 2. VPN Lifecycle and Master UI

- [x] 2.1 Add a master-pause VPN stop path that releases the tunnel and foreground notification without clearing the saved VPN preference; verify with `SystemGuardIntentsAndVpnTest` that runtime state becomes inactive while configured state remains enabled.
- [x] 2.2 Guard VPN startup from the service, dashboard, app-resume, and boot paths while Master is off; add lifecycle tests proving no entry point restarts the tunnel until Master is on and authorization is available.
- [x] 2.3 Update the dashboard to show the master state independently from lock state and distinguish configured VPN from a running tunnel; verify toggling Master off during a lock pauses enforcement and turning it on resumes only previously configured modules.

## 3. Banking-App Compatibility

- [x] 3.1 Add a curated built-in allowlist of verified exact package IDs for common banking/payment apps plus IRCTC and RailOne; add corporate apps only when exact package IDs are identified.
- [x] 3.2 Remove the user-facing exception picker and stored-selection behavior; apply the built-in allowlist before Accessibility UI-content traversal or intervention actions, and verify allowlisted apps are allowed during locks while non-listed apps retain existing policy.
- [x] 3.3 Add plain-language disclosure that a bank may still reject an enabled Accessibility service; verify the UI does not claim to override bank restrictions and does not offer to hide or automatically disable FocusGuard.

## 4. Integration Verification

- [x] 4.1 Run `./gradlew testDebugUnitTest` and `./gradlew assembleDebug`; resolve regressions while keeping existing behavior unchanged whenever Master is on and no banking exception applies.
- [x] 4.2 Validate on supported Android/OEM devices with Accessibility enabled: Master OFF must stay off through app resume and reboot, Master ON must resume configured features, and a built-in allowlisted bank app must not be inspected or interrupted by FocusGuard; record only app/device/service status and do not perform real payments.

## Workflow follow-up

- After implementation and review, archive this change once all tracked tasks are complete.
