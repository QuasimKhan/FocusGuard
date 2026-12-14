# Spec Delta

## Purpose

Transforms blocked-app/site interventions and FocusGuard notifications into an encouraging, actionable, personalized experience rather than raw package banners and silent background timers.

## ADDED Requirements

### Requirement: Interactive and personalized intervention overlay for blocked apps and sites
When a blocked or paused app or blocked domain is intercepted, the overlay SHALL display the humanized app or domain name, the user's personal motto or active exam/goal reminder, today's focus progress and times stayed strong, a guided breathing countdown animation during 15-second pauses, and a quick pivot button to return to a Study App or Focus Timer.

#### Scenario: User opens a 15-second paused app
- **WHEN** the intervention overlay opens for a paused app
- **THEN** it SHALL display an animated breathing prompt alongside the countdown, the user's personalized goal/motto, and actions to Exit to Home, Open Focus Timer/Study App, or wait for the 5-minute pass

#### Scenario: User visits a blocked domain or taps a blocked-app notification
- **WHEN** a domain is blocked or a block notification is tapped
- **THEN** the UI SHALL present the humanized site/app title and focus context rather than a raw package string

### Requirement: Rich Focus Timer, summary, and reminder notifications
The system SHALL deliver an ongoing Focus Timer notification while a timer runs, a celebratory completion alert when it finishes, a Banking-Pause expiration reminder when temporary pause ends, and an optional daily focus recap notification, all respecting the user's selected tone and Android notification permissions.

#### Scenario: Active Focus Timer runs in the background
- **WHEN** the user starts a Focus Timer and leaves FocusGuard
- **THEN** a low-noise ongoing notification SHALL display the remaining countdown and tagged subject with quick access back to the timer
