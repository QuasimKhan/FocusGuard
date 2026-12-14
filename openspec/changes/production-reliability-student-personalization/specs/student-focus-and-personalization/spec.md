# Spec Delta

## Purpose

Empowers students and individual users with personalized focus profiles, coaching tones, daily focus goals, subject-tagged Focus Timers with break cycles, exam countdowns, weekday/multi-slot study schedules, and quick-access study toolboxes.

## ADDED Requirements

### Requirement: Individual personalization profile shapes goals and copy
The system SHALL let each user configure a personal focus profile (such as Student — School/College, Competitive Exam, Coding/Work, or General), optional display name, daily focus minute goal, personal motivational motto, and preferred coaching tone (Friendly Hinglish, Supportive Coach, Calm Minimal, or Strict Mentor).

#### Scenario: User saves personal focus motto and coaching tone
- **WHEN** the user sets a custom motto and selects "Supportive Coach" tone
- **THEN** the dashboard greeting, intervention overlays, and focus notifications SHALL reflect that motto and tone consistently

### Requirement: Student Focus Timer supports subject tags and work/break Pomodoro cycles
The system SHALL allow users to tag Focus Timer sessions with a subject or task (e.g., Math, Coding, Revision, Reading, or custom tag) and optionally chain an automatic break countdown (e.g., 25/5 or 50/10) upon session completion.

#### Scenario: Student completes a tagged 50-minute Focus Timer with auto-break enabled
- **WHEN** a 50-minute session tagged "Physics" finishes with a 10-minute break configured
- **THEN** FocusGuard SHALL log 50 focused minutes under "Physics", notify the user, and offer or start the 10-minute break timer

### Requirement: Multi-slot and weekday-aware Daily Study Schedules
The system SHALL support configuring active days of the week and multiple daily study windows (such as Morning Study and Evening Revision) in addition to single daily schedules, without breaking existing saved schedules.

#### Scenario: User configures weekday-only morning and evening study windows
- **WHEN** a user configures Monday–Friday 06:00–08:30 and 18:00–21:00 study blocks
- **THEN** scheduled apps SHALL lock automatically during both windows on weekdays and remain open on weekends

### Requirement: Exam countdowns and Study Toolbox quick-launch
The system SHALL allow students to add upcoming exam or deadline countdowns and pin allowed Study Apps (such as PDF readers, flashcards, or note apps) for quick distraction-free launching.

#### Scenario: Student adds an exam countdown
- **WHEN** the user adds an exam name and target date
- **THEN** the Study view and intervention reminders SHALL display the remaining days alongside the student's daily focus goal progress
