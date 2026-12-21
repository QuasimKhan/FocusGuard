# Proposal

## Why

A user can open Android Settings → Apps → FocusGuard → App info during Strict Lock, a focus session or scheduled study hours. FocusGuard already withholds most of its own shortcuts, but those checks do not control Android's page, and inconsistent handling of expiry, permission failures and overlapping modes can leave users without a clear way back.

## What Changes

- Define the exact target as the App info page for this installation of `com.focusguard.app` in the current Android user profile. The requested behavior is to deny entry only there, including via search, launcher shortcuts and resumed tasks, until the last applicable mode ends. Keep the Apps list, every other app's details, unrelated Settings, permission repair and recovery usable.
- **The current APK cannot deny external entry.** Android would have to enforce the restriction on this one page. Require a verified system capability before claiming this behavior. Record a successful direct visit during a lock as an unmet requirement, even if Android disables individual buttons. See [Android's App info implementation](https://android.googlesource.com/platform/packages/apps/Settings/+/master/src/com/android/settings/applications/appinfo/AppInfoDashboardFragment.java) and [device policy controls](https://developer.android.com/reference/android/app/admin/DevicePolicyManager#setUserControlDisabledPackages(android.content.ComponentName,%20java.util.List%3Cjava.lang.String%3E)).
- Use one current decision for FocusGuard's own direct links, fallbacks, lock explanations, admin changes and delegated storage requests. Recheck immediately before action. Cover Strict Lock through cooldown, every non-break work timer and enabled study windows in effect. Release each reason independently.
- Show what is locked, what Android still controls, how to end each mode and how to restore missing access. Correct stale permission guidance, false Auto-start return prompts and reset eligibility when data or admin status is unknown.
- Keep recovery usable through split screen, restarts, delayed alarms, stale confirmations, repeated taps and all-week schedules. Prevent an intervention for a different app from covering Settings or FocusGuard.
- Verify the exact external route and the in-app safeguards separately. Align user guidance, screenshots and device checks with the measured results.

## Capabilities

### New Capabilities

- `app-info-access` defines the single-page target, platform support criteria, FocusGuard's own Settings launches, permission repair and delegated management.
- `active-mode-recovery` defines which restrictions are live, how they expire together, how to recover and how to keep essential screens reachable.

### Modified Capabilities

None. The main inventory is empty. The design identifies overlapping requirements in pending changes and their conflicts.

## Impact

The Android work would touch state and repository decisions, Settings intents, Compose setup, Focus, Study Mode and Settings, the delegated storage activity, window handling, tests and public guidance. Preserve the API 26–35 build, current grants and stored user data. No new monitoring, device enrollment or blanket Settings restriction is proposed. A system integration for exact external denial has no identified provider in this repository and is separate from the implementable APK work.
