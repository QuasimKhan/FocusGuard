# Spec Delta

## Purpose

Help people start with a personal goal, understand each permission and recover missing protection without being trapped in setup.

## ADDED Requirements

### Requirement: Profile before permissions
First launch SHALL present a matching branded splash and welcome reveal, a choice to restore or begin, a profile step and guided permissions in that order.

#### Scenario: Set up a new installation
- **WHEN** the user chooses to begin
- **THEN** they can enter a name, primary goal, daily target and preferred greeting before permission requests
- **AND** going back, rotating or returning from Settings preserves the last step and entered data

#### Scenario: Upgrade or reinstall
- **WHEN** an existing installation upgrades or valid data is restored
- **THEN** the app preserves saved choices, prefills missing profile steps and checks this installation's permissions independently
- **AND** a completed setup skips the welcome on later launches

### Requirement: Guided feature access
Setup SHALL offer individual actions, “Why we need this” sheets and live status for notifications, Usage Access, display over other apps, Accessibility, unrestricted battery and applicable OEM auto-start. Setup SHALL require Usage Access and either display permission or connected Accessibility. It SHALL explain optional exact alarms, Device Admin for protected modes and VPN consent.

#### Scenario: Permission changes
- **WHEN** the user grants, denies or revokes access, returns from system settings or a service connects or disconnects
- **THEN** the affected row and feature status refresh without restart, distinguishing granted, connected, connecting, missing and restricted states
- **AND** unavailable features explain what is missing and the dashboard remains accessible after setup

#### Scenario: System action is unavailable
- **WHEN** a sideloaded installation encounters restricted settings, notifications are permanently denied or a requested activity is missing
- **THEN** concise help routes to available system panels, omitting App info during protected periods, and permits continuing without a repeated prompt

### Requirement: Independent battery and startup status
Setup and Settings SHALL report battery exemption, manufacturer startup policy and Device Admin independently. A verified checkmark MUST represent an observable grant.

#### Scenario: Check manufacturer restrictions
- **WHEN** Device Admin is enabled with battery restrictions still on or startup unresolved on MIUI, HyperOS, ColorOS, OxygenOS, One UI or Funtouch OS
- **THEN** both remaining controls stay visible where applicable and opening an OEM panel alone marks nothing complete
- **AND** unqueryable settings allow explicit “Confirmed by you” after return, and unsupported controls are marked unavailable or omitted without blocking progress

### Requirement: Direct permission controls
Setup SHALL explain the two app protection permissions separately from optional tools. Battery setup SHALL request exemption for this installation and verify the result through Android.

#### Scenario: Missing battery panel
- **WHEN** an OEM omits the per-app prompt
- **THEN** the user receives an available battery settings fallback and manual guidance without a false checkmark
