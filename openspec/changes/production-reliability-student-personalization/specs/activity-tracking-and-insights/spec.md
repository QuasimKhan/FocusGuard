# Spec Delta

## Purpose

Delivers comprehensive, 100% on-device usage and focus analytics—tracking per-app screen time, focus sessions by subject, blocked attempts, Shorts/Reels saves, DNS blocks, streaks, and 7-day trends independently of reminder toggles.

## ADDED Requirements

### Requirement: Always-on on-device tracking independent of comic nudges
The system SHALL track focus minutes, distraction minutes, app-block counts, Shorts/Reels auto-exits, and blocked website queries continuously whenever protection or tracking is active, regardless of whether comic reminder notifications are enabled.

#### Scenario: User disables Friendly Focus Reminders
- **WHEN** the user turns off reminder nudges while using blocked apps and Focus Timers
- **THEN** daily distraction time, blocks resisted, Shorts saved, and focus minutes SHALL continue updating accurately

### Requirement: Per-app screen time and 7-day insights history
The system SHALL provide a local Insights dashboard showing today's focused time vs daily goal, per-app screen time breakdown (sourced from Usage Access when granted, or screen-state-aware foreground tracking fallback), subject breakdown, blocks resisted, Shorts/Reels exited, DNS sites blocked, current daily streak, and 7-day history.

#### Scenario: User views Insights with Usage Access granted
- **WHEN** Usage Access permission is granted and the user opens the Insights view
- **THEN** FocusGuard SHALL display top used apps with exact foreground durations, focus-vs-distraction balance, daily goal progress, and 7-day bar trends without sending any data off-device

#### Scenario: User opens blocked app multiple times in one day
- **WHEN** FocusGuard blocks or pauses an app or exits a Shorts/Reels feed
- **THEN** the daily blocked-attempts or Shorts-saved counter SHALL increment and reflect immediately in Insights and intervention stats
