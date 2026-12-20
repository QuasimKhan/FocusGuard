# Spec Delta

## Purpose

Give users a live, understandable account of focused time and interruptions while keeping private activity out of the record.

## ADDED Requirements

### Requirement: Live and accessible Insights
Insights SHALL present today's screen time alongside focus time, progress toward the daily goal, app usage and blocked attempts by app, hourly distraction bars, a streak calendar, Shorts and Reels exits, DNS blocks, subject totals and seven-day trends. Charts MUST have readable values and screen-reader equivalents.

#### Scenario: Follow an active day
- **WHEN** a session runs, a new event is recorded or the user returns to Insights
- **THEN** visible elapsed time advances each second and new data appears within two seconds of becoming available without reopening the tab
- **AND** Focus and Study Mode agree with Insights, with provisional work labeled separately from completed credit

#### Scenario: Missing access or history
- **WHEN** usage data is unavailable, historical detail was never recorded or a date has no events
- **THEN** unavailable data is distinguished from a measured zero and recovery guidance is available without hiding saved focus history

### Requirement: Consistent daily accounting
The system SHALL count interactive foreground intervals once, split them at local hour and day boundaries, and exclude sensitive and essential flows, system surfaces and screen-off time. Distraction bars SHALL cover time in apps with a configured Pause, Block or currently applicable schedule rule.

#### Scenario: Overlapping signals
- **WHEN** two apps are resumed in split screen or a query repeats an already observed interval
- **THEN** total screen time counts the union of eligible intervals, app attribution uses confirmed foreground evidence and no fallback duration is added twice
- **AND** hourly bars handle skipped or repeated local hours without losing or duplicating elapsed time

### Requirement: Count distinct outcomes
One intervention per continuous app encounter SHALL count as one attempt. Only confirmed feed exits count as exits, and rejected DNS queries remain separate from browser interventions. Metrics SHALL be independent of notification preferences.

#### Scenario: Rotate and reopen
- **WHEN** an intercepted app rotates, reattaches its overlay and later reopens after a confirmed exit, with notifications disabled
- **THEN** two attempts are recorded for that app, regardless of alert throttling
- **AND** repeated feed callbacks, failed Back actions and browser overlay redraws add no spurious exits or DNS blocks

### Requirement: Stable streak history
All screens SHALL count consecutive local dates with at least 15 completed focus minutes, independently of the personal target, and preserve streaks longer than the prior 14-day limit.

#### Scenario: A new day starts
- **WHEN** the last 20 days qualified and today has only ten completed minutes
- **THEN** the calendar and streak show 20 until five more minutes qualify today, then show 21
- **AND** an entire missed day breaks the streak
