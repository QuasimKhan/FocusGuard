# Design

## Context

See `proposal.md` for the motivation and `specs/` for the externally visible requirements.

The current dashboard initializes its master state from `isEnforcementActive`, which treats an active protection lock as enforcement even when the saved master flag is false. `LockPolicy.evaluate` also continues into lock and app rules when `masterActive` is false but `protectionLocked` is true, and `FocusPrefs.setMasterActive(false)` refuses to save while locked. The Accessibility service applies app, URL, and Shorts/Reels behavior in its foreground processing path. Domain filtering uses the same enforcement-active helper.

VPN configuration is persisted separately from the live tunnel state. The dashboard can stop the VPN independently, while `MainActivity.onResume`, `BootReceiver`, and sticky VPN service starts can restart it from saved VPN state. `DnsVpnService.isTunnelActive` already represents actual runtime state. Existing app, schedule, timer, and domain preferences must remain intact while the master is off.

## Goals / Non-Goals

**Goals:**
- Make the persisted master flag the first and authoritative gate for every FocusGuard enforcement path.
- Stop and keep stopped the live VPN tunnel while paused without clearing the user's VPN preference.
- Resume only configured features when the master is re-enabled, accurately reflecting missing Android permissions or failed service starts.
- Ship a curated built-in list of exact banking, payment, and railway package IDs that FocusGuard always allows and leaves uninterpreted. Do not provide user-facing exception management.
- Keep FocusGuard's Android Accessibility setting unchanged and avoid concealing the service from banking apps.

**Non-Goals:**
- Automatically enabling, disabling, or modifying Android Accessibility or VPN permissions.
- Defeating, hiding from, dismissing, or otherwise bypassing a bank's own Accessibility checks or security warnings.
- Reworking app-rule, schedule, timer, DNS, or Reel-matching logic while Master is on, apart from the selected-app exception.
- Changing saved rules or timer/schedule definitions when the master state changes.
- Changing unrelated dashboard features, update checks, or app configuration flows.

## Decisions

### 1. Treat the master state as an enforcement gate, not another lock input

Use the existing saved master preference as the single global enable state. Enforcement must return inactive before considering lock state, app mode, or schedule membership whenever Master is off. Apply the same gate to Accessibility processing, domain filtering, tamper enforcement, overlay restoration, and scheduled enforcement callbacks. Remove any lock-based refusal to save Master OFF.

The lock and schedule clocks and saved state remain unchanged while paused. If a lock is still active when Master is turned back on, its existing policy resumes. This is preferred over clearing or rewriting lock state because it preserves configuration and avoids changing lock semantics except for the explicit global pause.

Turning Master off must synchronously update the UI state, remove FocusGuard-owned intervention and notice overlays, and prevent queued reevaluations from restoring them. The dashboard reports Master OFF independently of any still-active lock timer.

### 2. Separate configured VPN intent from tunnel runtime

Keep the user's Website Blocker preference separate from `DnsVpnService.isTunnelActive`. A master-pause stop must stop the interface, release service resources, and remove its foreground notification without changing the saved VPN preference. Turning the VPN sub-toggle off remains a user choice that clears that preference.

Every VPN start path must check the master state: the service start command, dashboard activation, app-resume recovery, and boot recovery. When Master is turned on, restart the VPN only if the saved VPN preference is enabled and Android authorization is already available. If authorization is missing or tunnel establishment fails, keep runtime state inactive and show a recoverable status in the UI; do not report a running filter or launch an unexpected system permission screen from a background callback.

### 3. Use a built-in exact-package compatibility list

Maintain a curated source-code allowlist of verified exact package IDs for identified banking, payment, and railway apps, including IRCTC and RailOne. Include common Indian banking/payment packages only after verifying their package IDs; add corporate apps only when their exact package IDs are identified. Do not infer app categories from labels, package-name patterns, or UI contents. Do not expose a user-managed exception picker or apply stale user-selected package preferences after upgrade.

An allowlisted package takes precedence over FocusGuard's app modes and active locks for that package only. Apply the exception before retrieving the active window's Accessibility node or traversing UI content. Use package identity and foreground-window confirmation only; do not read view text, content descriptions, or view IDs for an allowlisted app. Do not invoke global navigation actions or show FocusGuard overlays for it. If event and foreground package evidence disagree, do not trust the event alone to grant an exemption or inspect the mismatched app.

This design deliberately does not alter Android's enabled-service list or bypass third-party security checks. A bank or corporate app can still detect that FocusGuard is enabled and refuse to proceed; a package exemption changes FocusGuard behavior only and cannot override that external policy.

### 4. Keep feature configuration visible while paused

The master switch pauses protection behavior, not stored preferences. Individual app modes, Shorts filtering, scheduled app membership, custom domain rules, timer settings, and the VPN preference remain available to resume. UI status distinguishes a feature that is configured from one that is currently active under the master gate, especially for the VPN.

### 5. Validate at policy, lifecycle, and device boundaries

Add pure tests for master precedence over every lock action and for exact-package exemption behavior. Add service and lifecycle tests for overlay removal, no event actions while paused, VPN stop/restart preserving its configured state, and all boot/resume/service entry points honoring Master OFF. Add tests proving non-exempt apps and existing policies behave as before when Master is on.

On-device compatibility checks should record Android version, device/OEM, bank app package/version, Accessibility enabled state, and FocusGuard connection state before and after foregrounding the bank app. Do not collect transaction content or remote telemetry. If the bank itself refuses the enabled service, record that as an external compatibility limitation, not a FocusGuard bypass target.

## Risks / Trade-offs

- **Master OFF overrides an active lock and tamper guard** → This is the requested global control. Clearly label the action as pausing all protection; preserve lock data so existing behavior resumes if the user turns Master on while the lock is still active.
- **Bank apps may reject any enabled Accessibility service** → Keep FocusGuard transparent and non-interfering; report the limitation plainly and do not claim the exception guarantees bank acceptance.
- **VPN authorization can be revoked while paused** → Keep configured and runtime status separate, detect the missing authorization, and require an explicit user action to restore it.
- **A built-in allowlist can exempt more apps than a user expects** → Keep entries exact-package scoped, review each package before adding it, test non-listed packages against existing policies, and disclose that the exemption only changes FocusGuard behavior.
- **The allowlist cannot cover every corporate app or guarantee compatibility** → Add corporate packages only when their exact IDs are identified and retain the disclosure that third-party apps may still reject an enabled Accessibility service.
- **OEM lifecycle paths may restart a service unexpectedly** → Enforce the master guard at every start boundary, not only in dashboard callbacks, and cover service, boot, and app-resume paths with tests.

## Migration Plan

No preference migration is required: retain the existing master and per-feature preferences, with the current default master value unchanged. The behavioral change is that a saved Master OFF now wins over an active lock instead of being silently overridden. Replace the user-managed banking exception set with a built-in package allowlist; old per-user exception data is no longer consulted and no other app rules or schedules are changed. Rollback leaves other stored preferences readable by the previous version.

## Open Questions

The initial allowlist covers verified common banking/payment and railway packages. Corporate packages are added only when exact IDs are supplied or verified. Master ON resumes only previously configured modules.
