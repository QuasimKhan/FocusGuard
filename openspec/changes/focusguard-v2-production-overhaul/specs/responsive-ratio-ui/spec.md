# Spec Delta

## Purpose

Give people quick access to focus tools and rules on any usable window size without losing context when the layout changes.

## ADDED Requirements

### Requirement: Five predictable destinations
FocusGuard SHALL organize the app into Focus, Block, Study Mode, Insights and Settings, preserving the active destination and unfinished input across layout changes.

#### Scenario: Open Focus
- **WHEN** a user finishes setup or returns without a specific destination
- **THEN** Focus shows a personalized greeting, a labeled ring reflecting actual protection and session progress, a quick deep-work launcher, today's progress, current streak and live screen-time pulse
- **AND** an active session replaces the launcher with a return action

#### Scenario: Manage rules
- **WHEN** the user opens Block
- **THEN** active rules appear first with searchable Open, Pause and Block choices, schedule status, Shorts and Reels for YouTube, Instagram and Facebook, the web and adult DNS shield and custom domains
- **AND** searching, filtering and clearing search preserve each saved rule and its eligibility

#### Scenario: Find protection and support
- **WHEN** the user opens Settings
- **THEN** they can edit their profile, inspect system health, battery and auto-start, manage Strict Lock and its wait timer, access banking compatibility, backup and restore, releases, updates, the ECN initiative and bug reporting
- **AND** external reporting opens a user-reviewable draft without private usage, domain or profile details

### Requirement: Shared visual language and concise guidance
All destinations, setup, sheets and interventions SHALL use consistent light and dark surfaces, typography, spacing, fine borders, accessible contrast, plain labels and touch targets of at least 48 dp.

#### Scenario: Learn about a setting
- **WHEN** a user taps a labeled information chip
- **THEN** an accessible sheet or tooltip explains purpose, instructions and edge cases without duplicate banners or actions
- **AND** closing help preserves field values and focus while essential consent and lock consequences remain visible before confirmation

### Requirement: Usable windows and confirmations
Every screen and modal SHALL reflow, scroll and respect cutouts, system gestures, safe drawing bounds and the keyboard without clipped text, overlapping controls or competing vertical scroll regions.

#### Scenario: Change the available space
- **WHEN** a compact 320 dp or tall phone rotates, enters split screen, expands to 600 dp or wider, or uses 1.3× or 2× fonts
- **THEN** headers and lists remain reachable, controls and dialog buttons stack when necessary and long names or action labels stay readable
- **AND** a keyboard user can reach confirm and cancel, with one commit on confirmation and none on dismissal

### Requirement: Purposeful motion
The app SHALL animate screen transitions, spring selection indicators, switch feedback and live rings only while visible and respect disabled animations.

#### Scenario: Reduce motion
- **WHEN** system animations are disabled or the app is backgrounded
- **THEN** decorative movement stops and the next visible progress value reflects the actual deadline

### Requirement: Visual consistency and readable data
The launcher, setup and blocking surfaces SHALL use one adaptive brand mark. Insights SHALL use visible units and time axes without requiring sliders. Settings SHALL end with “Developed by Quasim”.

#### Scenario: Reading chart values
- **WHEN** a user selects a day or hour
- **THEN** Insights identifies the period and measured value in text and provides an accessible alternative to precise touch
