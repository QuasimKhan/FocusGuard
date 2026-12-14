# Spec Delta

## Purpose

Ensures FocusGuard's onboarding, dashboard, tabs, dialogs, and full-screen intervention overlays render cleanly without clipping, squished labels, or scroll conflicts across all phone aspect ratios, screen sizes, orientations, and font scales.

## ADDED Requirements

### Requirement: Dashboard and tabs adapt across narrow, tall, compact, landscape, and foldable screens
The system SHALL render all navigation controls, app rows, time pickers, dialogs, and dashboard headers without horizontal overflow, truncated single-word labels, or nested vertical scroll hijacking across 320dp+ narrow phones, 16:9 compact screens, 20:9+ tall phones, landscape orientation, foldables, and font scales above 1.3x.

#### Scenario: Narrow phone with large font scale displays Apps list
- **WHEN** the Apps tab is rendered on a 320dp–360dp wide screen with font scale 1.3x or higher
- **THEN** app names SHALL remain clearly readable alongside mode selectors (stacking or compacting controls cleanly rather than squeezing app names to a few characters)

#### Scenario: Landscape or compact 16:9 viewport opens Dashboard or Study tab
- **WHEN** the user views the dashboard or Study tab in landscape or on a compact screen height (< 620dp)
- **THEN** the header SHALL collapse or scroll cleanly with the page, and the Study tab SHALL use a single unified scroll container without nested vertical scroll conflicts

#### Scenario: Wide tablet or unfolded foldable opens FocusGuard
- **WHEN** the viewport width is 600dp or wider
- **THEN** content SHALL be centered with a comfortable readable max-width or responsive multi-column layout rather than stretching edge-to-edge

### Requirement: Full-screen intervention overlay adapts safely to window metrics and orientation
The intervention overlay SHALL size and position itself using current window bounds and system insets, and SHALL remain scrollable in both portrait and landscape orientations.

#### Scenario: Overlay displayed in landscape with large accessibility font scale
- **WHEN** a blocked-app overlay opens in landscape or split-screen with large system font scale
- **THEN** the overlay SHALL fit within the active window bounds and allow vertical scrolling so action buttons remain reachable
