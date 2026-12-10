# Spec: Permission Onboarding

## Purpose

Ensures every first-time user completes a welcoming, plain-language permission setup wizard before accessing the main FocusGuard dashboard, with full deadlock prevention across Android versions, sideloaded APKs, and OEM skins.

## ADDED Requirements

### Requirement: First-launch welcome and mandatory setup gate
The system SHALL present a dedicated launch welcome and step-by-step permission setup flow before displaying the main dashboard whenever initial setup has not been completed or any mandatory core protection permission is missing.

#### Scenario: First launch on a fresh installation
- **WHEN** a new user opens FocusGuard for the first time
- **THEN** the system displays a welcoming launch screen and guided setup wizard instead of the main dashboard
- **AND** every step title, explanation, and button label uses plain everyday language free of technical terms (no "Accessibility Service", "Device Admin", "Battery Optimization", or "Exact Alarm API" jargon)

#### Scenario: Returning user with completed setup and valid permissions
- **WHEN** a returning user opens FocusGuard after completing setup and all mandatory permissions remain active
- **THEN** the system navigates directly to the main dashboard without re-showing onboarding

#### Scenario: Existing upgrading user
- **WHEN** an existing user updates from an earlier version where mandatory permissions are already active
- **THEN** the system detects granted permissions automatically, allows completion of any newly missing step, and transitions to the dashboard without resetting saved rules or schedules

### Requirement: Mandatory permission checklist and live verification
The setup flow SHALL verify and guide the user through enabling all required protection permissions in a clear sequence: App & Screen Guard (Accessibility), Background Reliability (Unrestricted Battery), Uninstall Warning (Device Admin), Focus Alerts & Timers (Notifications on Android 13+ and Exact Timers on Android 12+), and OEM Background Start (only on supported OEM devices).

#### Scenario: Live permission status update on return from system settings
- **WHEN** the user taps a permission step action, grants the permission in Android Settings, and returns to FocusGuard
- **THEN** the step status immediately reflects as completed without requiring an app restart or manual refresh
- **AND** if the system Accessibility binding takes a brief moment to connect after the user enables it in Settings, the UI shows a connecting state or verifies system-enabled status rather than falsely reporting failure

#### Scenario: Optional Local Web Shield consent
- **WHEN** the user reaches the optional Web Shield setup step
- **THEN** the user may enable Website & Adult Content Blocking now or skip it and enable it later from the Web tab without blocking onboarding completion

### Requirement: Deadlock-free edge-case recovery during setup
The system SHALL handle Android OS and OEM edge cases so the user can never become trapped in an uncompletable setup state.

#### Scenario: Android 13+ sideloaded Restricted Settings block
- **WHEN** a user installs FocusGuard via APK (sideloaded) on Android 13 or higher where the system greys out the App & Screen Guard toggle
- **THEN** the setup step provides plain-language visual instructions and a direct "Open App Info" button so the user can tap the top-right menu and choose "Allow restricted settings"
- **AND** tamper-protection SHALL remain inactive throughout setup so App Info is never blocked

#### Scenario: Notification permission permanently denied
- **WHEN** the user denies the notification permission prompt twice on Android 13+ and the OS stops showing the runtime prompt
- **THEN** tapping the step action automatically opens the app's system notification settings screen instead of silently doing nothing

#### Scenario: OEM Background Auto-Start cannot be queried programmatically
- **WHEN** the user is on a supported OEM device (such as Xiaomi, Redmi, Poco, Oppo, Realme, Vivo, iQOO, OnePlus, or Transsion) where Android provides no API to verify auto-start status
- **THEN** opening the OEM background-start screen and returning allows the user to confirm completion cleanly without an impossible OS query gate
- **AND** on devices without OEM auto-start screens, this step is automatically omitted

#### Scenario: Missing or unsupported system Settings screen
- **WHEN** a device or custom ROM lacks a targeted Settings activity for battery, alarms, notifications, or auto-start
- **THEN** the system catches the missing activity safely and falls back to the general settings screen or App Info without crashing

### Requirement: Post-setup permission revocation recovery
The system SHALL detect if a mandatory permission is later revoked while no lock is active and guide the user back to restore it cleanly.

#### Scenario: Mandatory guard disabled after onboarding
- **WHEN** the user returns to FocusGuard and the App & Screen Guard permission has been turned off
- **THEN** the system guides the user to restore the missing permission via the plain-language recovery flow without trapping them in tamper-protection screens
