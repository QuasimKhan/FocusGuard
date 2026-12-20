# Spec Delta

## Purpose

Recover personal settings and history on the same phone after reinstall, including when Android cloud backup is unavailable.

## ADDED Requirements

### Requirement: Portable data boundary
Android Auto Backup, device transfer and local backup SHALL cover user preferences, profile, daily targets, schedules, global rules, custom domains, planner items and focus history. They MUST exclude device grants, active restrictions, passes, notification tokens, live sessions, file access grants, key material, caches and raw screen or browsing content.

#### Scenario: Android restores a snapshot
- **WHEN** Android supplies a valid saved snapshot before launch
- **THEN** durable choices and history are recovered once and presented for review, independent of device permissions
- **AND** prior locks and timers never restart from backup, and scheduled protection resumes only after setup and current authorization

### Requirement: Automatic encrypted local backup
After informed folder selection and recovery passphrase setup, FocusGuard SHALL automatically maintain a versioned, encrypted JSON backup outside app-specific storage and show the last verified save, outstanding changes, errors and a retry action.

#### Scenario: Enable backup
- **WHEN** the user selects a local folder such as Documents/FocusGuard and confirms their passphrase
- **THEN** the app creates a verified snapshot and refreshes it after durable changes without further prompts while access is valid
- **AND** setup explains file visibility, retention after uninstall, removal, passphrase loss and how system backup differs

#### Scenario: A write fails
- **WHEN** the provider truncates a write, access is revoked, storage fills or the process stops mid-export
- **THEN** the last verified generation remains recoverable, the incomplete copy is never selected automatically and pending changes retry after recovery

### Requirement: Restore from either entry point
Welcome and Settings SHALL each offer a single “Restore from Local Backup” action. Restore MUST support reselecting the file after reinstall without any app account, previous install key or network.

#### Scenario: Reinstall without cloud backup
- **WHEN** the user reinstalls, selects the retained file, enters the recovery passphrase and confirms the preview
- **THEN** one complete snapshot is restored, missing installed apps remain dormant and reimporting it creates no duplicate rules or history
- **AND** existing data replacement requires explicit review, and fresh permission checks precede any enforcement

### Requirement: Atomic migration and import
Restore SHALL validate the whole snapshot, migrate supported earlier versions and publish all sections together or preserve the previous state. An unconfirmed restore MUST never overwrite the selected backup.

#### Scenario: Bad input or interrupted commit
- **WHEN** a passphrase is wrong, a snapshot is truncated, malformed, oversized, from a future schema or interrupted during import
- **THEN** the user can retry or cancel and the app exposes only a complete validated generation after restart
- **AND** missing or unreadable sections cannot silently replace existing data with defaults
