# Design

## Context

See [the proposal](proposal.md) for the requested behavior. This review covers the current working tree, including the existing work on delegated storage. It is a static review. The device results in `docs/V2-verification.md` are prior evidence.

### What happens on the requested route

```text
Android Settings --> Apps --> FocusGuard --> Android's App info page
                                                 |
                  Android may delegate storage --+
                                                 v
                                       ManageStorageActivity

FocusGuard --> Review access --> SystemGuardIntents --> Android panel
```

Android owns the first route. [AOSP Settings](https://android.googlesource.com/platform/packages/apps/Settings/+/master/src/com/android/settings/applications/appinfo/AppInfoDashboardFragment.java) obtains the target package from its own arguments or launch URI. The [activity events](https://developer.android.com/reference/android/app/usage/UsageEvents.Event#ACTIVITY_RESUMED) available to `UsageAccessMonitor` identify the Settings activity. The selected app is absent from that signal. The [App info intent](https://developer.android.com/reference/android/provider/Settings#ACTION_APPLICATION_DETAILS_SETTINGS) opens the page and returns no authorization request to the target. [Manage space](https://developer.android.com/guide/topics/manifest/application-element#manageSpaceActivity) delegates a separate action.

### Findings in the working tree

Paths below are relative to `app/src/main/java/com/focusguard/app/`. Line numbers identify the review baseline.

| Priority | Evidence | Risk to verify |
| --- | --- | --- |
| High | `ManageStorageActivity.kt:25–33`, `FocusDeviceAdminReceiver.kt:13–15`, `FocusRepository.kt:186–193` | Unreadable state is erasable. An admin query exception becomes false. A repeated unknown result can pass the final equality check and submit a destructive request. Android might still refuse it. |
| High | `GuardRuntime.kt:26`, `HybridGuardService.kt:115–129` | With Settings resumed alongside a blocked target, the tracker can report a single app. The resulting unbounded intervention can obscure recovery. |
| High | `LegacyImport.kt:98–104`, `MainActivity.kt` setup branch, `FocusState.kt:123–126` | A migrated strict flag can coexist with incomplete setup. The dashboard contains the only unlock action while setup can hide the App info helper needed for restricted access. |
| High | `FocusState.kt:207–215` | An oversized recovery deadline falls through like a completed wait. Recovery also disables every window present at completion, including one newly saved during a gap. |
| Medium | `SystemGuardIntents.kt:92–99`, `ManageStorageActivity.kt:29–33` | The same expired session awaiting reconciliation can still block a shortcut while storage already reports it ended. An absent repository value permits a shortcut. |
| Medium | `ui/onboarding/PermissionSetupScreen.kt:75–89,125–148`, `SystemGuardIntents.kt:132–151` | The UI sets awaiting before a launch that returns no result. A later unrelated resume can expose self-confirmation. Denial copy and saved battery hints can recommend a withheld route. |
| Medium | `ui/screens/ArmorTab.kt:230–267`, `ui/components/CommonComponents.kt:173–207` | A completed recovery sheet can show a disabled start button. The summary sends users back to Focus without offering the unlock action that recovery is waiting for. |
| Medium | `ScheduleSlotEvaluator.kt` and `ProtectedApps.kt` | A nonempty saved package set can keep a window active after its only app disappears or gains a protected role. A role refresh alone leaves the saved membership intact. |

`StorageAccessTest` already checks work, breaks and overlapping locks. `SystemGuardIntentsAndVpnTest` covers strict denial, with a fixture where setup is incomplete. `SettingsTamperGuardTest.unknownTarget` intentionally rejects generic app details. `FocusGuardDeviceTest` visits Review access and can return early if grants are missing. These checks do not establish external denial.

## Goals / Non-Goals

- Make the boundary between Android and FocusGuard testable. A passing in-app test cannot satisfy the external route.
- Preserve the user's ability to recover without access to the page being protected, an active service, network, notification grant or exact alarms.
- Preserve existing app rules, break behavior, consent and the ability to leave. Exclude phone-wide restrictions, enrollment, root, interception of system removal or revocation, and changes to feed or DNS matching.

## Decisions

### 1. Treat external denial as a separate platform capability

A supported implementation would require Android or a manufacturer to own the decision at page entry and resume. It must identify the exact page, package and Android user, honor the user's mode choice, and independently end any restriction when its authorization expires. Unknown identity, stale policy or provider loss must leave access available. Require independent owner recovery and evidence from the [external scenarios](specs/app-info-access/spec.md). No such supported provider has been identified for the current APK. Describe external protection as unavailable. Do not create a simulated switch or ship a speculative integration.

[Ordinary Device Admin](https://developer.android.com/work/device-admin) adds a deactivation step. [Managed package controls](https://developer.android.com/reference/android/app/admin/DevicePolicyManager#setUserControlDisabledPackages(android.content.ComponentName,%20java.util.List%3Cjava.lang.String%3E)) cover specific operations with different privileges. Neither supplies this per-page veto. A reminder after entry would miss the acceptance criterion. Screen text guesses would misidentify search results, other profiles and translated layouts. Keep Settings outside Accessibility scope. [Google Play's Accessibility policy](https://support.google.com/googleplay/android-developer/answer/16558241?hl=en) also restricts interference with disabling and uninstalling apps. The platform limitation applies independently of the distribution channel.

Keep the existing Strict-only clock and DNS reminders separate. They must never count as detecting App info. Clear an obsolete Strict reminder from health status on release without discarding unrelated service errors.

### 2. Derive one live set of reasons

Evaluate one immutable state, current time and eligible schedule membership per decision. Share deadline validity and expiry logic between the read-only view and the existing serialized reconciliation. Avoid invoking completion, generating a new break identity or writing history from a UI read. A second persisted lock flag would drift across reboot and cancellation.

| Situation | App info reason | Release or repair |
| --- | --- | --- |
| Strict Lock before request | Strict Lock | Offer Request unlock immediately |
| Valid unlock wait | Remaining cooldown | Release at zero |
| Work, including stoppable work | Remaining work | Allow early end only for a stoppable session |
| Effective study hours | Active windows | End of the union or confirmed recovery |
| Break, protection switch alone, banking pause, saved rules, admin alone | None | Keep independent checks for admin and restore |
| Setup incomplete with migrated work or Strict Lock | Preserve valid local restrictions | Show recovery before the setup gate and allow required setup repair |
| Loading or failed read | Unknown | Defer optional launches, show retry and close, keep OS recovery available |

Use the same eligibility for schedule summaries, boundaries, recovery and access checks. Refresh installed candidates and protected roles off main on initialization, package and role changes and resume. Preserve dormant rules. Distinguish an inventory error from a confirmed absence. Reuse the last confirmed set during a transient error, report uncertainty, and keep recovery available. Never wait for the app picker to be opened. Follow the existing local-time window evaluator, including overnight and daylight-saving transitions. A saved master-off state prevents schedule enforcement. Valid existing work and Strict Lock keep their current local semantics.

### 3. Authorize each requested action at the last responsible point

Route `SystemGuardIntents` direct, battery, notification, exact alarm, overlay and manufacturer attempts through one dispatch decision. Distinguish opened destination, withheld, unavailable and still loading. Check the latest state and time for every candidate, including after a failed launch. Use [guarded activity launches](https://developer.android.com/training/package-visibility/use-cases) so a filtered resolver query alone cannot rule out a valid repair. Preserve the Activity Result flow for admin consent. A launch already accepted by Android cannot be withdrawn.

Associate Auto-start confirmation with a successful manufacturer request and its own return. Invalidate pending hints on mode changes, failures or a new request. Keep restricted setup repair available through an explicit setup-only path. A generic repair timer cannot authorize an App info shortcut. Refresh actual grants when returning. Only present a specific missing-access action when it can be attempted. Example copy for a personal phone follows.

> FocusGuard won’t open App info during your session. Android Settings can still open it.
>
> - Strict Lock · Request unlock
> - Focus · 12 min left
> - Study hours · Recover schedules

Bind protected actions to their reviewed state. Reconcile under the existing repository mutex before a mutation. Reject changed eligibility, expired confirmations and obsolete request identities. For reset, require a positive unlocked decision and verified inactive admin at review and commit. Invalidate confirmation on backgrounding, recreation or an intervening restriction. Treat a failed admin lookup separately from an inactive result. Let the owner retry or exit. Never erase on launch. Keep restore's independent live-session check, including breaks. Recheck admin after deactivation since Android can complete it asynchronously.

### 4. Make recovery independent of the blocked route

Place a single active-mode summary in Settings. Route View active locks and the delegated storage link there. The same recovery content must work in setup when legacy state exists. Link to Strict Lock, the current timer and schedule recovery with one visible sheet at a time. Keep the 15-minute recovery deadline independent of Strict Lock and locked work. Show the controlling action if the wait is over. Replace the stale start screen with a completion or cancellation result and a clear way out.

Distinguish a valid elapsed recovery waiting for a lock from malformed state. Preserve the existing zero-duration completion marker with valid provenance. An invalid request clears only that request, retains enabled schedules and allows a fresh attempt. Scope a confirmed suspension to the reviewed windows. If membership or definitions change, show the change and obtain confirmation before extending that scope. Preserve accrued time. Existing pending requests need a one-time baseline of their current window identities on upgrade. Exclude this runtime information from backups.

Use elapsed time within a boot, persisted bounded checkpoints across boots, and fresh civil time for windows. Reconcile after user unlock, process restart, alarm, time or zone change, and on visible resume. Only the first serialized transition credits work or starts a break. Never re-enter the repository mutex from its callback, wait on a UI result under it, or block main for initialization. Give pending operations a visible error and retry on failure. Reject stale cancel or end requests using the reviewed identity across checkpoint updates.

### 5. Keep other panes usable

[Android multi-resume](https://developer.android.com/develop/ui/views/layout/support-multi-window-mode#multi-resume) can leave several activities resumed. Include protected neighbors in ambiguity detection while excluding their content and time from monitoring. In ambiguous layouts, allow only fresh bounds for a verified interactive, non-exempt target. If unavailable, remove the stale window and report limited coverage until evidence changes. Recheck on focus change, wake, rotation and service loss. Never promote a failed bounded intervention to full display. A package exemption alone cannot constrain an overlay created for its neighbor.

## Risks / Trade-offs

- [External page remains accessible on personal phones] → Keep the direct-route result visible separately in release evidence. Do not advertise a system lock.
- [Denied repair leaves a user stuck] → Offer required setup repair, independent recovery and exit, including on cold start and after revocation.
- [Unverified storage prevents an in-app reset] → Preserve private data, provide retry and retain Android's own recovery controls.
- [Temporary loss of split-screen enforcement] → Prefer safe pane bounds, disclose uncertainty and retry on fresh focus without collecting system content.

## Migration Plan

1. Preserve current preferences, deadlines and completed history. Use backward-readable defaults for any new local recovery metadata and test the existing zero marker. Keep portable snapshot format and installation grants unchanged.
2. Reconcile before publishing actionable controls. Test the APK changes separately from the currently unsupported external behavior. Roll back with a compatible build that can read live requests and retain elapsed progress. Never clear storage as a migration step.
3. Before archiving, reconcile the overlapping pending changes. `harden-protection-and-onboarding` and `production-reliability-student-personalization` proposed broader Settings intervention. `focusguard-v2-production-overhaul` preserves ordinary Settings and narrow observation. Follow that boundary for personal phones. Preserve the tested restriction on turning protection off during a live lock and respect an already paused master, resolving the conflicting older `master-toggle-and-banking-compatibility` wording. Leave those changes untouched during planning.
