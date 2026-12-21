# Tasks

## 1. Build and storage foundations

- [x] 1.1 Record the 1.5.6 baseline with `./gradlew testDebugUnitTest assembleDebug`. Capture test counts, warnings and failures separately.
- [x] 1.2 Consolidate duplicate Gradle JVM settings. Add compatible Room/KSP, WorkManager, lifecycle, splash and Compose test dependencies. Verify debug compilation and an instrumentation smoke test on API 26 and 35.
- [x] 1.3 Create transactional repositories and immutable streams for settings, profile, planner, runtime and aggregates. Test rollback, concurrent readers and schema migration without destructive fallback.
- [x] 1.4 Import all four legacy stores once, including custom rules, weekday slots, history and live upgrade state. Test partial, malformed, conflicting and repeated imports with 1.5.6 fixtures. Document the schema and recovery procedure.

## 2. Policy, sessions and deadlines

- [x] 2.1 Centralize essential roles, system handlers and exact compatibility packages in `LockPolicy`. Test stale rules, imports, default-app changes and package lookalikes.
- [x] 2.2 Replace dual legacy and slot evaluation with one schedule model. Test independent memberships, overlaps, weekends, empty and equal endpoints, overnight periods and both DST transitions.
- [x] 2.3 Enforce master, strict, cooldown, schedule, timer and pass precedence at every mutation. Extend `FocusPrefsReliabilityTest` for all-day recovery, invalid deadlines, active-window additions and restore attempts.
- [x] 2.4 Centralize session transitions and remove dashboard completion side effects. Race receiver, UI and restart events in tests and assert one dated credit, one alert and one unlocked break.
- [x] 2.5 Rework `ScheduleCoordinator`, boot and action receivers for bounded monotonic deadlines, phase IDs, check-ins, banking expiry and exact-alarm fallback. Test locked boot, time jumps, stale actions, process death and late delivery.

## 3. General protection and scoped filters

- [x] 3.1 Promote `HybridGuardService` and stream Usage Access events on IO. Replay rapid switches, long visits, Recents, split screen, PiP, missing signals, revoked grants and wake in foreground tests.
- [x] 3.2 Restrict service XML, dynamic scope and `FocusAccessibilityService` to enabled filters and safe verification. Replace obsolete scope expectations and test empty scope, sensitive screens, stale roots and cancellation.
- [x] 3.3 Recycle owned nodes, result lists, ancestors and window roots on applicable APIs. Exercise early returns, exceptions and repeated unbind/reconnect cycles with leak checks.
- [x] 3.4 Replace general Settings scanning with Strict-only verified notices. Update tamper and uninstall tests for ambiguous activities, recovery, other apps and one notice per visit.
- [x] 3.5 Keep authorized blocking active through Banking and Travel Pause. Test expiry, denied startup, reconnect and strict preselection. Document compatibility limits in setup help and README.
- [x] 3.6 Handle content-only loads in YouTube, Instagram and Facebook, verify exits and check observable private-tab hosts. Test ordinary videos, messages, navigation, dropped events and hidden addresses.
- [x] 3.7 Move domain loading and wildcard preparation off main. Fix VPN network permission, sensitive exclusions, consent and cleanup. Test failed reads, IPv4/IPv6, resolver fallback, cache invalidation and revocation.

## 4. History and backups

- [x] 4.1 Replace aggregate-only recording with deduplicated encounter, feed, DNS and interval metrics. Test midnight, repeated hours, overlapping apps, excluded flows, muted nudges and streaks over 14 days.
- [x] 4.2 Implement strict versioned snapshot validation and transactional restore. Test round trips, prior versions, corrupt, oversized and future data, revision conflicts and interrupted commits.
- [x] 4.3 Wire manifest backup flags, `backup_rules.xml` and `data_extraction_rules.xml` to the atomic portable snapshot. Verify cloud and transfer inclusions, quota handling, runtime exclusions and first-launch restore.
- [x] 4.4 Add encrypted JSON export to a selected SAF folder with coalesced retries and verified generations. Test wrong passphrases, missing install keys, revoked grants, full storage, truncation and restart.
- [x] 4.5 Update PRIVACY.md and setup guidance. Verify retention, deletion, file access, cloud transport and passphrase-loss disclosures match actual behavior.

## 5. Interaction and navigation

- [x] 5.1 Build Material 3 tokens, shared hint chips, adaptive sheets and dialogs, safe insets and motion. Test both palettes, long labels, 48 dp targets, keyboard access, reduced motion and one-shot confirmations.
- [x] 5.2 Replace numeric navigation with five destinations and legacy route translation. Remove intent-driven pass creation and redundant banners. Test cold, warm, repeated and deferred links and invalid extras.
- [x] 5.3 Build splash, welcome, restore and profile-first setup. Test saved input, upgrade prefill, cancellation and greeting and target edits across destinations.
- [x] 5.4 Rework `PermissionAudit` and `SystemGuardIntents` for live independent checks. Test denial, restricted settings, missing OEM panels, explicit acknowledgment after return, disconnected service and dashboard access.
- [x] 5.5 Implement Focus and Block, including the status ring, quick launcher, pulse, pinned rules, feed toggle and web controls. Test live status, search, mode changes and protected app exclusions.
- [x] 5.6 Rebuild Study Mode with presets, custom goal and cycles, check-ins, schedules, shortcuts and exams. Test shared timer state, validation, weekday editing, independent app sets and lock-aware controls.
- [x] 5.7 Draw accessible live Insights charts. Test all metrics against seeded history, missing access, two-second refresh and lifecycle suspension.
- [x] 5.8 Consolidate Settings, recovery, profile, health, backup status, restore preview, releases, ECN and bug reporting. Test both restore entries, redacted drafts, unavailable links and failed updates.
- [x] 5.9 Replace duplicate intervention surfaces with one adaptive Compose host across both overlay types. Test 15-second breathing, five-minute expiry, rotation, failed exits, safe gestures, host switches and invalid window tokens.
- [x] 5.10 Cache inventory, labels and icons on IO. Verify package and locale invalidation, stable lazy keys and scoped recomposition with traces during scrolling and timer ticks.

## 6. Notifications

- [x] 6.1 Replace `res/drawable/ic_stat_focusguard.xml` with the transparent 24 dp shield. Add `notification_accent` and manifest entries for `com.google.firebase.messaging.default_notification_icon` and `com.google.firebase.messaging.default_notification_color`. Render all five densities and verify transparent corners, white artwork and recognizable silhouette.
- [x] 6.2 Route all four builder sites through one compat factory. Test icon, accent, redaction, category, expanded content and titles under 30 characters across all tones, services and summaries.
- [x] 6.3 Create the five channel groups and preserve legacy choices. Test new and upgraded channels, app denial, muted groups and required foreground notifications.
- [x] 6.4 Add live countdowns, immutable destination and phase actions, block summary and child limits. Test locked and stale actions, sound throttling, repeated attempts and dismissal cleanup.

## 7. Integration and handoff

- [x] 7.1 Audit merged permissions, exported components, service types, receiver guards and direct boot. Remove dead paths and duplicate resources. Verify manifest output, source scan and lint contain no unfinished implementation or unexplained warnings.
- [x] 7.2 Run `./gradlew clean assembleDebug testDebugUnitTest lintDebug --warning-mode all` and `./gradlew connectedDebugAndroidTest` on available targets. Resolve errors and warnings and record results and APK path.
- [ ] 7.3 Execute the physical-device matrix in design.md including clean reinstall and upgrade. Record device-specific gaps separately. Add and retest mdpi–xxxhdpi shield PNG fallbacks if an OEM fails vector rendering.
- [x] 7.4 Validate the change strictly and deliver a file-by-file change summary, architecture decisions, build and test evidence and reproducible manual steps. Check the inventory against the final working tree.

## 8. Visual and recovery follow-up

- [x] 8.1 Replace the adaptive and themed launcher mark. Refresh setup, the rule list and intervention screens, add the Settings credit and verify scalable layouts.
- [x] 8.2 Replace ambiguous sliders with directly labeled charts, accessible hourly detail and clear empty states. Limit idle countdown redraws.
- [x] 8.3 Route battery setup to FocusGuard's own exemption prompt with a safe fallback and live verification.
- [x] 8.4 Verify consent to Device Admin before Strict Lock, focus sessions and new schedules. Verify Android admin status, cancellation, removal warnings, independent release and recovery from overlapping and partial schedules.
- [x] 8.5 Protect FocusGuard settings and delegated storage resets across overlapping timers, Strict Lock and study windows. Verify the banking pause, recovery, cancellation and confirmed reset while keeping Android Settings accessible.
