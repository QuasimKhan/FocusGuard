# Spec Delta

## Purpose

Keep FocusGuard from opening its own App info during protected modes and specify the exact Android behavior required for protection outside the app. Preserve permission repair and the phone owner's recovery controls.

## ADDED Requirements

### Requirement: Only this installation's App info is in scope
The external protection target SHALL be Android's App info page for `com.focusguard.app` in the current user profile. A build claiming external protection MUST deny entry to that page while any reason in `active-mode-recovery` applies and MUST release it when the last reason ends.

#### Scenario: Direct navigation from Android
- **WHEN** a user selects Settings → Apps → FocusGuard during Strict Lock, cooldown, a work session or active study hours on a build supporting external protection
- **THEN** Android withholds the details page before it becomes interactive and keeps the previous screen usable
- **AND** the user can see the active reason and reach recovery without relaunching the denied page

#### Scenario: Other routes reach the same page
- **WHEN** the same target is opened via search, launcher long-press, an external link, notification settings navigation, Recents or a manufacturer shortcut on a supported build
- **THEN** the same decision applies regardless of route, device language or orientation
- **AND** an already open page is reassessed as a mode starts, ends or the page regains focus

#### Scenario: Another target or ambiguous identity
- **WHEN** Settings shows a list containing FocusGuard, a search result, a similarly named app, another profile's copy, an unverified target or any other app's details
- **THEN** the user retains full access to that surface without a FocusGuard interruption
- **AND** a Settings package, activity class, display name or translated button label alone never establishes the target

#### Scenario: Last restriction expires
- **WHEN** a user attempts the same route at or after the last applicable restriction ends
- **THEN** normal entry is available without a restart, a second wait, admin removal or a new permission grant
- **AND** no previously declined request opens automatically

### Requirement: Accurate external protection status
FocusGuard SHALL distinguish the ability to withhold its own shortcuts from verified Android enforcement. An unavailable, unverifiable or failed system capability MUST leave system navigation usable and MUST be described as unavailable before starting a protected mode and in active lock details.

#### Scenario: Personal-phone installation
- **WHEN** Android provides no verified per-page enforcement, even with Device Admin, Usage Access, display and Accessibility enabled
- **THEN** the app explains that Android can still open App info and identifies the controls protected inside FocusGuard
- **AND** a successful external visit remains an unmet external protection test even if Force stop is disabled or a storage request is refused

#### Scenario: A user opens system controls
- **WHEN** the owner visits App info, permissions, admin deactivation, uninstall, restricted settings, or a device recovery screen
- **THEN** FocusGuard never scans Settings content, covers system controls, sends automatic navigation, clicks dialogs or repeatedly relaunches itself
- **AND** it records no Settings screen contents, search text, browsing trail or inferred tampering event

### Requirement: Every FocusGuard shortcut checks the current mode
FocusGuard MUST withhold its own App info launches and fallbacks while protected. It SHALL check the current decision immediately before each launch and give an actionable explanation when a user request is declined.

#### Scenario: A fallback would open App info
- **WHEN** a battery, notification, exact alarm, overlay, restricted settings or manufacturer action has an App info fallback and a protected mode is active
- **THEN** FocusGuard skips the fallback and offers a permitted repair destination if available
- **AND** a direct denied App info request never silently opens a different Settings page

#### Scenario: A schedule starts during navigation
- **WHEN** an action was available at render time but study hours start before the tap or between a failed launch and its fallback
- **THEN** no subsequent FocusGuard launch opens its App info and the visible reason updates
- **AND** an OS panel already launched remains under Android control

#### Scenario: A delayed callback leaves an expired timer on screen
- **WHEN** a shortcut is requested after the final deadline while an alarm or UI update is late
- **THEN** the next decision permits normal navigation if supported and no independent restriction applies

### Requirement: Repair paths stay available
During a protected mode FocusGuard SHALL keep granted permission rows read-only while offering missing-access repair, honest failure messages and access to recovery. Setup MUST allow the user to reach required system panels without depending on a lock that can only be ended after setup.

#### Scenario: A grant is lost during a session
- **WHEN** the user returns with admin, Usage Access, display or filter access revoked
- **THEN** the affected feature shows its actual status and an available repair action
- **AND** the timer, unlock request and schedule recovery continue independently of that grant

#### Scenario: A device offers no dedicated repair panel
- **WHEN** a required panel is absent, rejects the request or only offers App info during a lock
- **THEN** FocusGuard explains the available manual or post-lock options and allows the user to leave
- **AND** no repeated prompt, stale App info instruction or automatic permission change occurs

#### Scenario: Manufacturer startup settings fail
- **WHEN** the manufacturer launch fails, is withheld, falls back to a generic screen or is followed by an unrelated resume
- **THEN** no new startup confirmation is offered for that attempt
- **AND** a successful visit and return permits explicit self-confirmation without representing it as an Android-verified grant

### Requirement: Safe delegated management
FocusGuard SHALL decline in-app admin removal and delegated data erasure while protected. Erasure MUST require a current known unlocked state, confirmed inactive admin and explicit confirmation. Unavailable state MUST preserve data and offer retry and exit.

#### Scenario: Lock or admin state changes during review
- **WHEN** a lock begins, admin becomes active or the eligibility check becomes uncertain before erase confirmation
- **THEN** the old confirmation cannot erase data, even if eligibility later returns
- **AND** the user sees the current reason and can open recovery or close the screen

#### Scenario: Storage or policy service fails
- **WHEN** initialization is incomplete, saved data is unreadable or admin status cannot be queried
- **THEN** no app-initiated reset is offered or submitted and a failed check is distinguishable from inactive admin
- **AND** an initialization failure offers a non-destructive retry and exit without trapping the owner in a loading screen

#### Scenario: Management after release
- **WHEN** the final mode ends and Device Admin remains active
- **THEN** the app offers voluntary deactivation and keeps delegated erasure unavailable until Android confirms deactivation
- **AND** a new, explicitly confirmed reset can then be submitted once, while cancellation changes nothing
