# Spec Delta

## Purpose

Keep ordinary app rules effective without reading sensitive app screens or requiring Accessibility for general app monitoring.

## ADDED Requirements

### Requirement: Narrow observation
General app detection, usage timing and anti-tamper candidates SHALL come from Usage Access. Accessibility SHALL be limited to enabled short-feed and supported browser filters and safe active-window verification. No rule SHALL expand observation to arbitrary app content.

#### Scenario: General blocking without Accessibility
- **WHEN** Usage Access and display over other apps are granted with Accessibility disabled
- **THEN** Open, Pause, Block, scheduled rules and screen-time measurement still operate, and feed and address-bar checks show unavailable
- **AND** a permitted DNS tunnel continues independently

#### Scenario: Degraded access
- **WHEN** Usage Access, the overlay host or a service becomes unavailable
- **THEN** FocusGuard reports the exact loss, retains independent capabilities and offers recovery without global Accessibility monitoring or claiming blocked access
- **AND** restoring access reevaluates the current foreground without duplicating interventions

### Requirement: Financial and travel compatibility
FocusGuard SHALL exempt exact built-in banking, payment and rail packages from rules, interventions, screen inspection and usage history. It MUST respect third-party security decisions.

#### Scenario: Switch to a sensitive app
- **WHEN** the confirmed foreground changes from a blocked app to IRCTC, RailOne, PhonePe, Google Pay, Paytm or a listed bank during any lock
- **THEN** FocusGuard removes its prior intervention, skips the sensitive screen and takes no action on it
- **AND** a similar label, package prefix or background event alone never exempts an unrelated target

#### Scenario: A third party rejects enabled Accessibility
- **WHEN** the user chooses the timed Banking and Travel Pause
- **THEN** the app explains reduced coverage, suspends its own Accessibility service on user request and keeps authorized app protection running
- **AND** expiry offers manual reactivation without concealing the service, changing third-party warnings or claiming automatic reactivation
- **AND** during Strict Lock this option is available only if enabled before locking

### Requirement: Essential system flows
The system SHALL always protect access to FocusGuard, Home, phone and default dialer, emergency calls, contacts, default SMS, clock and alarms, camera, Settings, permission and recovery screens, keyguard and System UI. Only confirmed protected Settings actions during Strict Lock qualify for limited intervention.

#### Scenario: A protected package enters a rule
- **WHEN** an app is selected, imported, migrated or becomes the current handler for a protected function
- **THEN** its protected role takes precedence in rule and schedule pickers and at enforcement time even if stale data contains a block
- **AND** emergency controls, calls and alarms remain reachable from every overlay and lock state

### Requirement: Reconcile foreground changes
Enforcement SHALL recheck the actual interactive target after rapid switches, Recents, split-screen focus changes, picture-in-picture transitions, content-only loading, missed events, rule changes, wake, pass expiry and schedule boundaries.

#### Scenario: A blocked app returns rapidly
- **WHEN** a blocked target reappears or another blocked app takes focus without a window-state event
- **THEN** the next confirmed observation enforces its own rule without a previous dismissal or throttle suppressing it
- **AND** transient missing evidence prompts a bounded recheck without granting access

#### Scenario: Multiple visible apps
- **WHEN** a blocked app moves into or out of picture-in-picture or shares a display with an allowed app
- **THEN** FocusGuard acts on confirmed interactive targets, leaves unrelated panes usable and rechecks on focus or expansion
- **AND** ambiguous background visibility alone cannot trigger a whole-device overlay
