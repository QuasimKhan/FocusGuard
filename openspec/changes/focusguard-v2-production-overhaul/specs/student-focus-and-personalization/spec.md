# Spec Delta

## Purpose

Let users tailor their routine, start focused work quickly and reserve recurring periods for study.

## ADDED Requirements

### Requirement: Personal routine
Users SHALL be able to edit an optional name, goal including Exam Prep, Deep Work or Reducing Scroll, daily focus target, preferred greeting, coaching tone, motto, study shortcuts, subjects and exam countdowns.

#### Scenario: Change a goal
- **WHEN** the user saves a new greeting and a target of 90 minutes
- **THEN** Focus reflects the greeting and all progress views use the updated target without losing past sessions, shortcuts or deadlines

### Requirement: One live session
Focus and Study Mode SHALL share a single session with 25, 50, 90 and custom work durations, a goal label, optional subject, timer lock, break duration and optional automatic break.

#### Scenario: Run a work and break cycle
- **WHEN** the user starts 25 minutes of revision with a five-minute automatic break
- **THEN** both screens show the same task, countdown, progress ring and lock status
- **AND** work completion credits 25 minutes once and starts one unlocked break, which can end early without recording extra focus time

#### Scenario: Customize or stop
- **WHEN** the user chooses a custom session
- **THEN** work accepts 1–180 whole minutes and breaks accept 0–45, with zero disabling the break
- **AND** invalid input explains the bounds, and stopping an unlocked session early gives no completed-session credit

#### Scenario: Request a check-in
- **WHEN** the user opts into ambient check-ins for a focus session
- **THEN** a single quiet midpoint prompt recalls the goal without interrupting work or opening a screen
- **AND** disabling check-ins, ending work or starting a break cancels any pending prompt

### Requirement: Independent daily windows
Daily Auto-Lock SHALL support creating, editing and removing named windows with independent enabled state, weekday choices, minute-precision start and end, and searchable app membership. The effective rule SHALL combine all active windows.

#### Scenario: Schedule two study periods
- **WHEN** the user selects separate apps for weekday mornings and evenings
- **THEN** each set is blocked only in its own periods, subject to independent global rules, and the next change is visible
- **AND** weekends stay free even on an upgraded primary window

#### Scenario: Overlap or cross midnight
- **WHEN** a Friday 22:00–06:00 window overlaps a Saturday 05:00–07:00 window for the same app
- **THEN** that app stays blocked from Friday 22:00 inclusive until Saturday 07:00 exclusive without an intermediate release
- **AND** equal endpoints mean the full selected calendar day, while no eligible apps or no enabled days create no lock
