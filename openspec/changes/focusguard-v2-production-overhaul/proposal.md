# Proposal

## Why

FocusGuard 1.5.6 makes Accessibility responsible for most blocking, yet some payment and railway apps reject enabled services. Two enforcement paths, competing timer callbacks, stale statistics and private-only storage also make protection hard to trust and impossible to recover after a clean uninstall.

## What Changes

- Give users a branded opening, profile or restore step, guided permissions and five destinations called Focus, Block, Study Mode, Insights and Settings. Share an adaptive shield mark, Material 3 styling, motion and short help sheets across screens and interventions. Label each chart axis and make periods directly selectable.
- **BREAKING** Move app detection, time tracking and Strict Lock checks to Usage Access. Limit Accessibility to enabled feed and browser filters and safe window verification. Require Usage Access and a way to show blocked apps for setup. Show missing grants per feature.
- Keep banking, railway and essential phone flows accessible. Recheck rapid switches, split screen, picture-in-picture, private tabs, missing events and pass expiry. Require consent to Device Admin for protected modes. During Strict Lock, focus timers and study hours, prevent changes that weaken protection in FocusGuard, including resets routed through its storage screen. Keep Android Settings accessible and provide bounded recovery for any active schedule. Offer a package-specific battery request in setup.
- Unify focus timers, breaks, session goals, check-ins and recurring windows. Show live progress, attempts, hourly distractions, streaks and feed exits from one history.
- **BREAKING** Enable selective Android backup and automatic encrypted JSON backups in a user-chosen folder. Explain retention, restore and deletion before enabling exports.
- Standardize all notifications, including foreground services, with a transparent shield, quiet grouping and lock-aware actions. Move expensive work off the UI thread and verify lifecycle cleanup.

## Capabilities

### New Capabilities

- `responsive-ratio-ui` defines the design system, adaptive navigation, rule organization and Settings.
- `permission-onboarding` covers first run, recovery and independent health checks.
- `student-focus-and-personalization` covers profile, focus sessions, breaks and schedules.
- `activity-tracking-and-insights` defines live metrics and accessible charts.
- `banking-and-hybrid-enforcement` defines observation scope, app exemptions and foreground decisions.
- `deadlock-and-lifecycle-reliability` governs lock precedence, Settings safety, deadlines and recovery.
- `intervention-overlay-and-notifications` covers intervention windows, notification channels, artwork and actions.
- `backup-and-restore` governs durable data, automatic snapshots and validated recovery.
- `enforcement-reliability` covers domain filtering, background workloads and resource ownership.

### Modified Capabilities

None. The main spec inventory is empty. Related paths exist only in pending changes.

## Impact

Changes span the single Android app module, manifest and resources, Compose screens, services, receivers, stores, tests, setup guide and privacy policy. Retain API 26–35 build compatibility, package identity and existing data. Reconcile earlier pending requirements before archiving. Device verification must distinguish FocusGuard behavior from third-party restrictions and Android limits on observation, overlays and backup availability.
