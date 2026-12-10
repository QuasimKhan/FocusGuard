# Spec: Tamper Resistance

## Purpose

Prevents users from bypassing FocusGuard by force-stopping, clearing storage/data, turning off protection services, disconnecting a locked web shield, or uninstalling the app while Armor or any active protection/focus mode is running, without creating deadlocks during setup or unlocked states.

## ADDED Requirements

### Requirement: Tamper-guard activation scope
The system SHALL enforce tamper-resistance against Force Stop, Clear Data, Uninstall, and protection-disabling settings whenever initial setup is complete AND either an explicit lock mode (Strict Lock, active Daily Study Schedule, or locked Study Timer) or active protection mode (Armor/Shields or active Study/Web session) is engaged.

#### Scenario: Setup incomplete or all protection modes inactive
- **WHEN** initial onboarding is incomplete OR all protection/lock modes are paused/unlocked
- **THEN** the user can open FocusGuard's App Info, Settings, and Uninstall dialogs normally without interception

#### Scenario: Strict Lock, Daily Schedule, or Study Timer lock is active
- **WHEN** Strict Lock (including cooldown), an active Daily Study Schedule, or a locked Study Timer is active
- **THEN** any attempt to Force Stop, Clear Storage/Data, Uninstall FocusGuard, deactivate Device Admin, turn off FocusGuard's App & Screen Guard, or tamper with Private DNS / Date & Time is immediately blocked and dismissed

#### Scenario: Standard Shield / Armor / Unlocked Study or Web mode is active
- **WHEN** an unlocked protection mode (such as Main Shield, Web Shield, or an active Study session) is running
- **THEN** external Force Stop, Clear Data, Uninstall, and service-disable actions in system settings or launchers are blocked
- **AND** the protection notice offers a direct action to open FocusGuard, where the user can intentionally pause unprotected shields if they wish to manage or uninstall the app

### Requirement: Multi-surface Force Stop, Clear Data, and Accessibility protection
The watchdog SHALL detect and exit FocusGuard-targeted control screens across stock Android, Pixel, Samsung, Xiaomi/MIUI/HyperOS, Oppo/ColorOS, Realme, Vivo/iQOO, OnePlus, and Transsion settings packages.

#### Scenario: User opens FocusGuard App Info to Force Stop or Clear Data
- **WHEN** a protected mode is active and the user navigates to FocusGuard's App Info page or taps Force Stop / Clear Data / Storage dialogs referencing FocusGuard
- **THEN** the system dismisses the dialog or navigates back and returns home, displaying a clear, non-technical protection notice explaining why the action is paused

#### Scenario: User opens FocusGuard's Accessibility or Device Admin toggle page
- **WHEN** a protected mode is active and the user opens FocusGuard's App & Screen Guard toggle screen or Device Admin deactivation screen
- **THEN** the system exits the settings screen before the user can switch off protection and displays the protection notice

#### Scenario: User opens another unrelated app's App Info
- **WHEN** a protected mode is active and the user opens App Info or uninstalls a different third-party app (not FocusGuard)
- **THEN** the watchdog does NOT interfere with the unrelated app

### Requirement: Multi-surface Uninstall interception
The watchdog SHALL detect and block FocusGuard uninstall prompts from package installers, system settings, launchers, and app stores while protection is active.

#### Scenario: Uninstall triggered from system installer, launcher long-press, or Play Store
- **WHEN** an uninstall confirmation or store uninstall page clearly targeting FocusGuard appears while protection is active
- **THEN** the system dismisses/cancels the prompt (supporting both straight and curly apostrophe labels and common OEM cancel buttons), returns away from the uninstall flow, and displays the themed protection notice

#### Scenario: Ambiguous screen without FocusGuard identity
- **WHEN** an installer or settings screen does not clearly identify FocusGuard by app name or package ID
- **THEN** the watchdog fails open and does not block unrelated system dialogs

### Requirement: Locked Web Shield and system clock protection
The system SHALL block attempts to disable FocusGuard's local VPN Web Shield or change system Date & Time / Private DNS while protection is locked.

#### Scenario: User opens FocusGuard VPN settings or system Date & Time / Private DNS
- **WHEN** a lock mode is active and the user opens Private DNS, Date & Time / Automatic Time, or FocusGuard's VPN disconnect settings
- **THEN** the system exits the settings screen and displays a clear protection notice
