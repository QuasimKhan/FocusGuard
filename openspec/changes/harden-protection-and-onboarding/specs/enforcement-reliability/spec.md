# Spec: Enforcement Reliability

## Purpose

Fixes underlying correctness, concurrency, service-lifecycle, and performance bugs across domain filtering, VPN service management, preference persistence, Accessibility state tracking, and background app loading without altering core blocking, schedule, or DNS routing policies.

## ADDED Requirements

### Requirement: Accurate wildcard custom domain blocking
Custom domain rules containing `*` wildcards SHALL match domains using proper wildcard-to-regex conversion rather than literal `*` characters, and domain checks SHALL honor active enforcement locks consistently.

#### Scenario: User adds a wildcard domain rule
- **WHEN** a user adds a custom wildcard rule such as `*shorts*` or `*.example` and queries a matching domain through the Web Blocker or Browser URL Guard
- **THEN** the domain is matched and blocked as intended
- **AND** non-wildcard characters in the rule (such as `.`) are escaped properly so they match literally

#### Scenario: Locked enforcement with domain filtering
- **WHEN** protection enforcement is active (`isEnforcementActive`)
- **THEN** domain blocking evaluates rules consistently across both the VPN DNS filter and browser URL bar guard

### Requirement: Consistent VPN service lifecycle and preference state
The local VPN Web Blocker SHALL clean up its foreground notification if tunnel creation fails and keep UI-visible VPN status consistent with actual tunnel state even during locked sessions.

#### Scenario: VPN interface fails to establish
- **WHEN** `VpnService.Builder.establish()` returns null (for example, consent was revoked or another lockdown VPN is active)
- **THEN** the service immediately removes its foreground notification and stops itself cleanly without leaving a ghost notification

#### Scenario: VPN revoked or destroyed while locked
- **WHEN** the OS revokes or stops the VPN service
- **THEN** the service stops cleanly, releases its thread pool and file descriptor, and exposes accurate active-tunnel state so the UI never displays a dead Web Blocker as running

### Requirement: Thread-safe preferences and off-main-thread UI work
Preference updates for timers, notifications, and app sets SHALL avoid race conditions, defensive-copy violations, and main-thread jank.

#### Scenario: Concurrent Pomodoro expiry checks
- **WHEN** the dashboard ticker and the Accessibility service evaluate an expiring Study Timer simultaneously
- **THEN** the completed session is recorded at most once

#### Scenario: Loading installed apps and tracking usage
- **WHEN** the Apps tab loads installed apps or the Accessibility service records distraction usage
- **THEN** installed app queries run off the main UI thread via shared inventory caching, and preference writes are throttled/synchronized safely

#### Scenario: Lifecycle-aware dashboard updates
- **WHEN** the app moves to the background
- **THEN** UI polling loops pause automatically and resume cleanly when the user returns to the foreground

### Requirement: Safe system intent dispatch and reliable Accessibility state
All system Settings intent launches SHALL fail safely without throwing unhandled `ActivityNotFoundException`, and Accessibility status SHALL reflect both live binding and OS-enabled service state.

#### Scenario: Returning immediately from Android Accessibility Settings
- **WHEN** the user enables FocusGuard in Android Settings and presses Back into the app before `onServiceConnected()` finishes
- **THEN** the app accurately detects the enabled service state without getting stuck on an offline error
