# Spec Delta

## Purpose

Make interruptions calm, legible and actionable while preserving the user's rules and system navigation.

## ADDED Requirements

### Requirement: One intervention per target
An app block, site block or Mindful Pause SHALL use one adaptive, themed intervention with a recognizable target, brief reason, reachable exit and a safe path back to study. Global and scheduled blocks MUST never offer a pass.

#### Scenario: Exit or rotate while blocked
- **WHEN** the user rotates, opens the shade, changes theme or tries a Home, Back or study shortcut that fails
- **THEN** the same intervention remains effective for the confirmed blocked target until actual exit or policy release
- **AND** no duplicate window, flash of stale content, hidden action or obstruction of emergency gestures occurs

#### Scenario: Complete Mindful Pause
- **WHEN** the user opens a Pause app
- **THEN** a breathing circle, readable countdown and optional goal cue guide 15 seconds without restarting on layout changes
- **AND** only explicit confirmation after the full wait and a fresh policy check grants a five-minute pass to that app

#### Scenario: Overlay access fails
- **WHEN** the window token becomes invalid, permission disappears or the host disconnects
- **THEN** the app clears stale windows and callbacks without crashing, rechecks available hosts and reports missing coverage if neither works

### Requirement: Recognizable notification artwork and copy
Every notification, including service and group summaries, SHALL use the dedicated 24 dp white shield on transparency with the brand accent. Titles MUST be shorter than 30 characters and omit the app name. Expanded text or lists SHALL carry longer context.

#### Scenario: Compare notification surfaces
- **WHEN** timer, DNS, app protection, schedule, block, nudge, recap, banking or update notifications appear on a supported device
- **THEN** the small icon is a distinct shield without an opaque square in both themes, independent of any optional rich preview
- **AND** long app names, subjects and version strings stay out of titles and private details are hidden on a locked screen

### Requirement: User-controlled channels
The system SHALL group channels under Active Focus Timer, Protection Shield/VPN, Schedule Transitions, Smart Nudges and App Updates. It SHALL preserve existing user choices, use appropriate service, progress or reminder categories and keep persistent notifications quiet.

#### Scenario: Silence a channel
- **WHEN** a user disables a channel or denies notifications
- **THEN** optional messages respect that choice after restart and upgrade, blocking continues where authorized and required foreground-service notifications are still supplied to Android

### Requirement: Safe actions and grouping
Notifications SHALL use immutable actions that open the intended destination or perform an authorized operation on the relevant session. Block alerts SHALL share a bounded group and one updating summary.

#### Scenario: Use a timer or schedule action
- **WHEN** the app is closed, already open or finishing setup
- **THEN** Back to Focus opens the live timer, Open Schedule opens its editor and an update opens Releases
- **AND** the background countdown remains current, End Session is available only for eligible sessions and stale actions cannot alter a lock

#### Scenario: Repeated blocked attempts
- **WHEN** users reopen the same app within five minutes or trigger several different app rules
- **THEN** alert frequency is limited per app, related children update under one summary without repeated sound and clearing the group leaves no orphan summary
- **AND** statistics still reflect distinct encounters
