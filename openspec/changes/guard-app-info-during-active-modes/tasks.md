# Tasks

## 1. Verify the exact Android boundary

- [ ] 1.1 Add a direct-entry matrix to `docs/V2-verification.md`. Attempt Settings → Apps → FocusGuard → App info, Settings search, launcher long-press, an external link, a manufacturer shortcut and Recents with a fresh and an already-open page. Record OS, device, route, mode, whether the page became interactive and whether another app's details stayed usable. Mark successful entry during protection as an unmet requirement.
- [x] 1.2 Keep Settings outside the monitored package list. Extend `SettingsTamperGuardTest` and `AccessibilityServiceScopeBuilderTest` for unknown targets, generic details, lookalikes, missing class names, repair and all three modes. Assert no App info decision follows from a Settings event.
- [x] 1.3 Document the current APK's lack of external page control in README and the consent copy. Verify that granting all permissions, disabling individual buttons or delegating storage never yields an external protection claim.
- [ ] 1.4 **Blocked on platform support.** Satisfy the exact external denial requirement only through a documented, authorized Android or manufacturer capability for the single page and current user. Require all external scenarios in `app-info-access` to pass, including release, unrelated targets, owner recovery and loss of support. Leave this task open on the current APK. The following app changes are independent.

## 2. Share the live decision and schedule eligibility

- [x] 2.1 Derive all live reasons at one time in `FocusState`. Add tests in `FocusPrefsReliabilityTest` and `StorageAccessTest` for instantaneous boundaries, the 12:00–12:40 example, stoppable work, locked work, breaks, banking pause, saved rules and an already paused master. Confirm a read never credits work or starts a break.
- [x] 2.2 Share current eligibility between `ProtectedApps`, schedule evaluation, boundary planning and summaries. Test missing or reinstalled apps, changed roles, unavailable inventory, empty and disabled slots, overnight overlap, adjacent windows, equal endpoints, timezone changes and both daylight-saving transitions. Verify dormant definitions survive.
- [x] 2.3 Apply the shared decision to Settings, permission review, admin warnings and delegated storage. Preserve the separate restore and session-stop rules. Test agreement at the exact deadline with no prior reconciliation and no scheduled callback.

## 3. Keep recovery finite and independent

- [x] 3.1 Preserve recovery identity, reviewed windows and elapsed time across checkpoints. Test a valid zero marker, an oversized or damaged wait, newly added windows in a schedule gap, repeated requests and stale cancellation. Verify an invalid request never disables healthy schedules or resets an independent wait.
- [x] 3.2 Reconcile through the repository's serialized transition on resume, boot after user unlock, time changes, late alarms and service reconnect. Race these with end and cancel actions in repository and receiver tests. Assert bounded completion, one credit, at most one automatic break, no duplicate notices and no stale action on a replacement session.
- [x] 3.3 Exercise upgrade and restore fixtures in `FocusPrefsScheduleMigrationTest`, `RecoveryAndRolesTest` and snapshot tests. Verify an old pending request retains progress, portable restore carries no active lock or grant, and legacy setup can reach unlock without finishing the permission checklist.
- [x] 3.4 Explain independent waits and manual recovery in README. Verify the documented steps with continuous study hours, a cooldown requested late, a locked timer outlasting recovery and a stoppable timer still running after suspension.

## 4. Check each launch and destructive action

- [x] 4.1 Centralize direct and fallback dispatch in `SystemGuardIntents`. Extend `SystemGuardIntentsAndVpnTest` with a recording launcher and controlled time for all modes, stale taps, a window starting between attempts, loading, expiry, filtered resolution, missing panels and rejected launches. Assert the actual outgoing actions and package URIs, including zero App info launches while protected.
- [x] 4.2 Tie Auto-start confirmation to an actual manufacturer round trip. Refresh `PermissionAudit`, restricted settings help, battery hints and notification denial guidance on return. Test failed and generic fallbacks, unrelated resume, rotation, revoked grants and permitted repair during protection.
- [x] 4.3 Represent admin check failure separately from inactive admin. Remove erase eligibility for unreadable state. Test loading, failed policy lookup, failed database read, retry, refusal, cancellation, backgrounding, repeated taps and a new restriction while a sheet is open. Verify no reset request for any uncertain or stale confirmation.
- [x] 4.4 Recheck admin removal, reset and restore under the same serialization as lock starts. Test concurrent start and reset using a fake reset target, delayed admin removal and a stale restore preview. Require one accepted operation at most and no wait for UI or callbacks inside the repository lock.
- [x] 4.5 Align `PRIVACY.md` and storage help with actual delegation and recovery. Verify the documented flow preserves user data when canceled and distinguishes a native Android dialog from FocusGuard's storage screen.

## 5. Keep the recovery UI reachable

- [x] 5.1 Connect active lock details in `ArmorTab`, setup and `ManageStorageActivity` to unlock, recovery and the active timer. Extend `FocusGuardDeviceTest` with dedicated fixtures independent of its onboarding early return. Verify cold and warm entry, completed and canceled sheets, a missing grant, enabled early stop only when permitted and one action per confirmation.
- [ ] 5.2 Show the personal-phone limitation before starting work, Strict Lock or a schedule. Clear obsolete Strict notices without clearing unrelated service errors. Check light and dark themes, 320 dp, landscape, keyboard, 2× text and TalkBack. Verify readable reasons, reachable exits and no per-second announcements.
- [x] 5.3 Update `ForegroundTracker` and `HybridGuardService` to recognize a protected neighboring pane without inspecting it. Replay both pane orders, missing bounds, focus swaps, rotation, PiP, screen-off and service loss in foreground and overlay tests. Assert no whole-display fallback over a known neighbor, no protected usage attribution and recovery of ordinary blocking on return to full screen.
- [x] 5.4 Align the Device Admin FAQ and outdated setup and Settings images in `index.html` and `images/v2/` with the tested UI. Check that the site clearly distinguishes optional use of protected modes from their admin requirement and that the documented controls exist.

## 6. Integration verification

- [x] 6.1 Run `./gradlew testDebugUnitTest assembleDebug lintDebug` and `./gradlew connectedDebugAndroidTest` on available API 26 and 35 targets. Report failures, skipped cases and devices actually exercised separately.
- [x] 6.2 Repeat the direct-entry matrix with Strict Lock, cooldown, both work types, scheduled hours, concurrent modes and the last release. Include another app, a similarly named app, another user profile where available, a second language, permission repair, split screen and a reboot. Record unsupported cases explicitly. Use disposable data for reset checks.
- [x] 6.3 Review results against both capability files and run `openspec validate guard-app-info-during-active-modes --strict`. Report external page denial and in-app safeguards independently. Keep the external criterion open until demonstrated.
