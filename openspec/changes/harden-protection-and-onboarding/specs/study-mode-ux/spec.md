# Spec: Study Mode UX & Non-Technical Interface

## Purpose

Makes FocusGuard's entire interface—from launch and permissions to dashboard tabs, Study Mode, Armor, and block overlays—immediately intuitive for everyday users with zero technical knowledge, enriched with custom assistant graphics, interactive tooltips, and industry-grade Material 3 polish.

## ADDED Requirements

### Requirement: Plain everyday consumer copy across all screens
All user-facing text in launch screens, permission onboarding, dashboard tabs, dialogs, notifications, and block overlays SHALL use clear, non-technical language that explains *what happens for the user* rather than Android implementation details.

#### Scenario: Everyday labels replace technical jargon
- **WHEN** a user browses the app, onboarding steps, or settings dialogs
- **THEN** technical labels (such as "Local DNS & Mirror Firewall", "Accessibility & Settings Watchdog", "Device Admin deactivation warning", "Pomodoro", "package", or "cooldown") are presented in clear consumer terms (such as "Website & Adult Blocker", "App & Screen Guard", "Uninstall Protection", "Study Timer", "app", and "Wait Timer")

### Requirement: Visual assistant graphics and interactive tooltips
The UI SHALL provide custom vector/Canvas assistant graphics and interactive `?` info tooltips / helper explanations across onboarding and every main section so first-time users understand each feature without guesswork.

#### Scenario: User taps a contextual help icon or views an assistant illustration
- **WHEN** a user views the launch/setup screens or taps a `?` help button next to a feature (App Rules, Shorts Blocker, Web Blocker, Study Timer, Daily Study Hours, or Strict Lock)
- **THEN** a concise, friendly explanation with clear visual cues explains how the feature helps them and what happens when it is turned on

### Requirement: Usable and clear Study Mode experience
Study Mode SHALL present a streamlined, high-clarity workflow for both instant focus sessions and recurring daily study schedules.

#### Scenario: Active Study Timer session display
- **WHEN** a user starts a Study Timer session (25m, 50m, 90m, or custom preset)
- **THEN** the timer displays a prominent countdown with a visual progress indicator, today's completed focus summary, and a plain-language note showing whether distractions are locked until the timer finishes

#### Scenario: Easy Daily Study Hours setup and app selection
- **WHEN** a user configures Daily Study Hours
- **THEN** the UI shows a readable time summary (such as "06:00 AM – 10:00 PM · 4 apps guarded"), simple start/end time pickers, quick-search app selection with clear selected badges, and plain status feedback for alerts and timing accuracy

### Requirement: Industry-grade Material 3 light and dark visual consistency
All screens, banners, chips, dialogs, and system overlays SHALL adapt cleanly to both Light and Dark themes with accessible contrast, minimum 48dp touch targets, edge-to-edge safe insets, and responsive layouts on narrow screens or large font scales.

#### Scenario: Switching between Light and Dark system themes
- **WHEN** the device uses Light theme or Dark theme
- **THEN** every surface, update banner, navigation bar, contact chip, and protection notice overlay uses semantic theme colors with readable contrast and zero hardcoded dark-only background/text mismatches
