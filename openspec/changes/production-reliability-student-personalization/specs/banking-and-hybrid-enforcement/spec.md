# Spec Delta

## Purpose

Maximizes compatibility with strict railway, banking, and payment apps (such as IRCTC Rail Connect and UPI apps) using sanctioned Android APIs while keeping FocusGuard's blocking and tracking active.

## ADDED Requirements

### Requirement: Accessibility service dynamically scopes monitored packages
The system SHALL dynamically configure its Accessibility service to listen only to packages required for active enforcement (blocked, paused, and scheduled apps, supported browsers, short-video apps, tamper-watched settings/installers, and launchers) rather than listening globally to all packages when unnecessary.

#### Scenario: Banking or railway app runs while Accessibility is scoped
- **WHEN** a built-in banking, UPI, or railway package is not in the active watched package set
- **THEN** the Accessibility service configuration SHALL omit that package from its monitored package list and perform zero UI inspection on it

### Requirement: Optional Hybrid Usage-Access Engine supports strict apps without Accessibility
The system SHALL offer an optional Hybrid Engine powered by Usage Access and Display Over Other Apps permissions so app blocking and per-app screen-time tracking continue even when Accessibility is paused.

#### Scenario: User enables Usage Access and Display Over Other Apps
- **WHEN** both optional permissions are granted and enabled
- **THEN** FocusGuard SHALL enforce blocked/paused app interventions and record per-app foreground duration even while the Accessibility service is turned off

### Requirement: Timed Banking and Travel Pause for zero-tolerance apps
The system SHALL provide a 1-tap timed Banking / Travel Pause that cleanly suspends the Accessibility service when needed for strict apps like IRCTC or banking apps, falls back to the Hybrid Engine if available, and reminds the user to restore full guard protection after the chosen window.

#### Scenario: User starts a 15-minute Banking / Travel Pause while Strict Lock is off
- **WHEN** the user activates Banking / Travel Pause for a supported duration (such as 10 or 15 minutes)
- **THEN** FocusGuard SHALL disable its Accessibility service cleanly, notify the user of active Hybrid fallback (or paused guard status), and send an actionable reminder notification when the pause timer expires
