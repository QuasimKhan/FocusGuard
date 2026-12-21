# Spec Delta

## Purpose

Make protection predictable across simultaneous locks, permission changes, restarts and clock adjustments, with a safe way to regain control.

## ADDED Requirements

### Requirement: Lock and pass precedence
With protection on, exemptions SHALL win, followed by global Block or an active scheduled block, then Pause and its valid package-specific pass. Strict Lock, its cooldown, all running work timers and active study windows SHALL prevent weakening protected rules. Active windows SHALL allow additions while protecting their times and existing membership.

#### Scenario: A new lock supersedes a pass
- **WHEN** a scheduled block or global Block begins during a five-minute pass
- **THEN** it takes effect immediately and invalidates that pass
- **AND** a pass cannot suppress a different package, site, feed filter or lock and expiry triggers a check even in a stationary app

#### Scenario: Attempt a locked change
- **WHEN** a user tries to switch protection off, restore weaker rules or stop a locked work session during its lock
- **THEN** the conflicting operation is refused with the controlling reason and release path
- **AND** when protection is already off, saved rules and timers remain intact and no boot, alarm or reconnect reactivates enforcement

### Requirement: Finite recovery
Users SHALL always have access to recovery and Strict Lock's request-unlock action. Cooldown expiry SHALL release only the strict restriction. A schedule with continuous coverage MUST have an explicit, time-bounded way to stop future enforcement.

#### Scenario: There is no ordinary editing window
- **WHEN** a user confirms recovery for all-day or continuously overlapping schedules
- **THEN** the app schedules suspension of those windows after a displayed 15-minute wait or the remaining independent locks, whichever finishes later
- **AND** the user can initiate any needed strict cooldown from recovery, new schedule boundaries cannot restart the wait, and saved windows can be edited or re-enabled

#### Scenario: Invalid state blocks recovery
- **WHEN** a persisted deadline is invalid or contradictory
- **THEN** the app releases the invalid restriction, preserves valid rules, reports the problem and keeps essential settings and recovery available

### Requirement: Narrow Strict Lock intervention
Settings protection SHALL require completed setup, active enforcement, Strict Lock including cooldown, and positive evidence of a protected action. The app MUST leave general settings, setup, repair and uncertain screens accessible.

#### Scenario: Confirmed target
- **WHEN** a protected FocusGuard management action is identified during Strict Lock
- **THEN** the app intervenes at most once per visit with a dismissible explanation and route to recovery
- **AND** repeated signals cannot cause automatic Back, Home or dialog-click loops

#### Scenario: Ambiguous Settings activity
- **WHEN** only the Settings package is known, another app is being managed, a service list is open or only a schedule or timer is locked
- **THEN** FocusGuard leaves the screen usable and never infers a target from a package name alone

### Requirement: Idempotent deadline recovery
Elapsed durations SHALL resist wall-clock changes within a boot. Reboot, process death, inaccessible pre-unlock storage, timezone or date changes and exact-alarm loss SHALL reconcile timers, passes, banking pause, daily windows and reminders without extending locks indefinitely.

#### Scenario: A timer finishes while the app is absent
- **WHEN** a late alarm, app resume and service reconnect observe the same expired session
- **THEN** the session is credited once to its completion date with at most one completion alert and one next phase
- **AND** duplicate or stale actions cannot replace a newer session

#### Scenario: Time or process changes
- **WHEN** the wall clock moves backward or forward, the timezone changes, the service unbinds or the device reboots
- **THEN** local windows use the new civil time, remaining waits stay bounded by saved duration and uncertain passes expire
- **AND** after unlock the current state is reconciled, unavailable exact timing is disclosed and the next eligible check enforces missed boundaries

### Requirement: Consent-based uninstall protection
FocusGuard SHALL verify active Device Admin before starting Strict Lock, a focus timer or a new schedule. It SHALL explain deactivation and leave Android recovery available. Any active schedule SHALL support the same finite recovery as a continuous schedule.

#### Scenario: Admin denied
- **WHEN** the owner declines activation
- **THEN** the protected mode does not start and the owner can leave setup for that mode

#### Scenario: Admin removed
- **WHEN** the owner revokes admin during a session
- **THEN** the interface distinguishes the session timer from uninstall protection, keeps the timer functional and never intercepts system Settings

### Requirement: Protect FocusGuard settings and storage
During Strict Lock including cooldown, any focus timer or active study hours, FocusGuard SHALL withhold its own App info shortcuts, admin removal and storage reset. It SHALL keep Android Settings, repairs and recovery accessible.

#### Scenario: A lock overlaps a reset
- **WHEN** Android delegates storage management to FocusGuard and a lock begins before reset confirmation
- **THEN** the app cancels the reset, rechecks the current lock and admin status at commit and offers recovery
- **AND** Banking and Travel Pause does not release the lock

#### Scenario: Resume storage management
- **WHEN** the last lock and work timer end and Device Admin is inactive
- **THEN** the storage screen allows a confirmed reset of private app data
- **AND** canceling preserves the data and an ordinary saved rule or break cannot prolong the restriction
