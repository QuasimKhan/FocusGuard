# Spec Delta

## Purpose

Provides one authoritative user control for pausing and resuming FocusGuard's configured protection features. A paused master state takes precedence over app rules, schedules, locks, and service-restoration paths without deleting the user's configuration.

## ADDED Requirements

### Requirement: Master OFF disables protection enforcement
When the master control is OFF, FocusGuard SHALL perform no protection enforcement, regardless of active app rules, schedules, timers, or locks.

#### Scenario: Master is turned off during an active lock
- **WHEN** the user turns Master OFF while an app block, schedule, strict lock, or locked timer is active
- **THEN** FocusGuard stops app-block interventions, Shorts/Reels actions, browser URL checks, domain filtering, tamper enforcement, and enforcement-related overlays
- **AND** the active VPN tunnel stops
- **AND** persisted rules, schedules, timers, and feature preferences remain unchanged

#### Scenario: Protection service receives events while master is off
- **WHEN** the Accessibility service remains enabled by Android while Master is OFF
- **THEN** FocusGuard does not inspect foreground-app UI or perform protection actions
- **AND** lock state does not reactivate enforcement until Master is turned on

### Requirement: Master OFF is available during locks
The user SHALL be able to turn Master OFF from FocusGuard even while a strict lock, schedule, timer, or tamper-protection state is active.

#### Scenario: User pauses all protection during a lock
- **WHEN** the user turns Master OFF while FocusGuard reports a lock as active
- **THEN** the master state is saved as OFF, current FocusGuard intervention overlays are removed, and the dashboard reports protection as paused
- **AND** saved lock and schedule state is retained but does not enforce until Master is turned on

### Requirement: Master ON resumes configured protection
When Master is ON, FocusGuard SHALL resume protection features according to their saved individual settings and applicable Android permissions.

#### Scenario: Re-enable with configured protections
- **WHEN** the user turns Master ON after pausing it
- **THEN** saved app rules, active schedules, timers, Shorts/Reels filtering, and other enabled protections resume without resetting their configuration
- **AND** features the user had individually disabled remain disabled

#### Scenario: VPN authorization is unavailable
- **WHEN** the VPN was configured on but Android VPN authorization is missing or revoked as Master turns ON
- **THEN** the VPN tunnel remains inactive, the dashboard reports that the Website Blocker needs authorization, and FocusGuard does not show the tunnel as running

### Requirement: Background entry points respect the master state
Application resume, boot handling, scheduled callbacks, and service start requests SHALL NOT restart protection while Master is OFF.

#### Scenario: App resumes or device reboots while master is off
- **WHEN** FocusGuard resumes or receives a boot event while Master is OFF
- **THEN** configured VPN and Accessibility enforcement remain inactive, and schedule callbacks do not enforce locks or show enforcement notices
- **AND** saved feature choices remain available for resumption when Master is turned on
