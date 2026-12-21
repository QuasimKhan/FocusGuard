# Spec Delta

## Purpose

Let users see every reason their FocusGuard controls are restricted and regain access predictably, even when active modes overlap or Android delays an update.

## ADDED Requirements

### Requirement: Independent reasons for protection
FocusGuard SHALL protect its App info shortcuts for the union of Strict Lock including its unlock countdown, each running work session and currently effective scheduled study hours. A reason SHALL cease at its own end, without waiting for an alarm or a screen refresh.

#### Scenario: Three modes overlap
- **WHEN** an unlock request starts at 12:00 with a five-minute wait, work runs from 12:00 to 12:25 and study hours run from 12:00 to 12:40
- **THEN** the active reasons are all three at 12:00, work and study at 12:05, and study alone at 12:25
- **AND** at 12:40 no restriction remains unless another mode is then active

#### Scenario: Stoppable work and an automatic break
- **WHEN** a work timer allows an early stop
- **THEN** it protects access while running and a confirmed early stop removes only its own reason without completion credit
- **AND** a break entered manually or automatically adds no reason, while a locked work timer cannot be ended early

#### Scenario: Protection settings without active modes
- **WHEN** only saved app rules, a pass, a configured filter, a future schedule, an open Study Mode tab or active Device Admin is present
- **THEN** App info shortcuts are unrestricted
- **AND** Banking and Travel Pause neither creates a reason nor clears another one

### Requirement: Effective study hours
Study hours SHALL restrict access only after setup, with master protection on and at least one enabled window containing an eligible app on the applicable local day. Starts are inclusive and ends exclusive. Equal times span the selected calendar day.

#### Scenario: Cross midnight with different app lists
- **WHEN** a Friday 22:00–06:00 window overlaps a Saturday 05:00–07:00 window for different apps
- **THEN** access remains protected until Saturday 07:00, even if neither app is open
- **AND** touching endpoints also produce no temporary release

#### Scenario: No enforceable membership
- **WHEN** a window is disabled, has no selected days, contains only exempt or unavailable apps, or protection was already paused
- **THEN** that window cannot lock the user out
- **AND** a change to installed apps or essential roles prompts reevaluation without deleting unrelated rules

#### Scenario: A clock changes
- **WHEN** the device changes timezone, jumps across a boundary, skips a local hour or repeats one
- **THEN** active windows reflect the new local date and minute on the next check
- **AND** current work, unlock and recovery waits use elapsed time within the same boot

### Requirement: Bounded recovery for overlapping modes
Users MUST be able to request Strict Lock release and initiate schedule recovery independently from the active lock view. A confirmed recovery SHALL suspend study windows after the existing 15-minute wait and any remaining Strict Lock or locked work, whichever finishes last. Saved definitions SHALL remain editable after release.

#### Scenario: Continuous weekly coverage and Strict Lock
- **WHEN** the user starts recovery at 12:00, requests a five-minute unlock at 12:12 and a locked session ends at 12:25
- **THEN** recovery shows the running waits and names any outstanding action, including requesting unlock if still needed
- **AND** windows suspend at 12:25 with no extra wait, even after repeated requests, intervening boundaries or a restart after the 15 minutes elapsed

#### Scenario: Work permits an early stop
- **WHEN** schedule recovery finishes during a stoppable work session with Strict Lock off
- **THEN** study hours suspend and the remaining work timer independently protects access until it ends

#### Scenario: Recovery finishes while its sheet is visible
- **WHEN** the wait completes, the user cancels, or the schedule naturally becomes inactive
- **THEN** the screen reflects the resulting state without a disabled start button as the only explanation
- **AND** a pending request stays visible during schedule gaps and a stale confirmation cannot cancel a newer request or affect newly added windows without review

### Requirement: Safe restart and repair
FocusGuard MUST reconcile time and eligibility before acting after process loss, reboot, a late alarm, a stale notification or a settings change. A damaged or inaccessible record MUST offer safe recovery without extending a wait indefinitely or silently suspending valid schedules.

#### Scenario: Late and repeated completion signals
- **WHEN** a delayed alarm, app resume and service reconnect observe an expired session together
- **THEN** the user receives at most one completion credit, alert and automatic break for that session
- **AND** no stale event replaces a newer timer or revives an elapsed reason

#### Scenario: Reboot with pending waits
- **WHEN** the device restarts during unlock or recovery with alarms unavailable or the wall clock changed
- **THEN** protected storage is read only after user unlock and each remaining wait is bounded by its last valid saved remainder
- **AND** an already completed recovery wait stays complete while an independent lock is outstanding

#### Scenario: Invalid or migrated state
- **WHEN** a deadline is impossible or an older installation carries a lock into unfinished setup
- **THEN** invalid restrictions are cleared with an explanation and no unearned credit, and valid independent restrictions remain recoverable
- **AND** setup repair, leaving setup and requesting any required unlock remain possible without enabling a missing grant or clearing data

### Requirement: Recovery stays visible and reachable
Active mode details SHALL show all current reasons, remaining waits and applicable actions. FocusGuard SHALL preserve access to its recovery screens and essential system flows through changes of window, permissions and mode.

#### Scenario: Read the current status
- **WHEN** the user opens active lock details, permission review or delegated storage with overlapping modes
- **THEN** the reasons agree across screens and each countdown or required action updates while visible
- **AND** the user can reach Strict Lock, schedule recovery or a stoppable work session without searching through admin settings

#### Scenario: Switch panes during a block
- **WHEN** a blocked app shares the display with Settings, FocusGuard, a permission screen or another essential flow
- **THEN** any intervention is confined to the verified blocked pane and disappears if safe placement cannot be confirmed
- **AND** focus loss, rotation, picture-in-picture, screen lock or service loss cannot trap the other pane behind a stale intervention

#### Scenario: Use a compact screen or assistive technology
- **WHEN** the user opens recovery at 320 dp, in landscape, with 2× text, TalkBack or a keyboard
- **THEN** reasons and actions are readable without clipping and dismiss, confirm and cancel remain reachable
- **AND** recreation or repeated taps do not replay an action or continuously announce timer ticks
