# Spec Delta

## Purpose

Lets FocusGuard avoid inspecting or enforcing its own app rules against a curated set of banking, payment, and railway apps while its Accessibility service remains enabled. It does not override a third-party app's own decision to restrict operation when Accessibility services are enabled.

## ADDED Requirements

### Requirement: Built-in banking and payment packages are exempt from FocusGuard enforcement
The system SHALL ship a curated allowlist of exact package IDs for identified banking, payment, and railway apps and SHALL always allow those packages through FocusGuard app-mode, schedule, and lock enforcement. The system SHALL NOT provide a user-managed exception picker. Corporate apps SHALL be added only by exact package ID after identification; package labels or name patterns SHALL NOT be used to infer exemptions.

#### Scenario: Allowlisted app opens during an active lock
- **WHEN** an allowlisted app is confirmed in the foreground while a schedule, strict lock, or app-block rule is active
- **THEN** FocusGuard does not block or pause that app
- **AND** the exception does not change enforcement for any other app

#### Scenario: Package is not in the built-in allowlist
- **WHEN** an app package is not present in the built-in allowlist
- **THEN** FocusGuard applies the existing app-mode, schedule, and lock policies without changing their behavior

### Requirement: FocusGuard does not inspect or interfere with allowlisted app screens
While an allowlisted app is confirmed in the foreground, FocusGuard SHALL avoid retrieving or traversing its UI content and SHALL not act on its interface.

#### Scenario: Allowlisted app receives Accessibility events
- **WHEN** Android reports an Accessibility event for an allowlisted app and foreground package evidence confirms that app
- **THEN** FocusGuard does not inspect its view text or identifiers, show an intervention overlay, navigate away, run URL or Reels rules, or record app-screen usage
- **AND** the FocusGuard Accessibility service remains enabled and does not change Android Accessibility settings

#### Scenario: Event and foreground package evidence disagree
- **WHEN** an Accessibility event's package does not match the confirmed foreground package
- **THEN** FocusGuard does not apply an exception based only on the event package and does not inspect the mismatched app's UI

### Requirement: App compatibility does not conceal or override third-party restrictions
FocusGuard SHALL remain transparent as an enabled Accessibility service and SHALL NOT bypass or suppress an app's security controls. The built-in allowlist SHALL be described as controlling FocusGuard behavior only and SHALL NOT claim to make a third-party app accept an enabled Accessibility service.

#### Scenario: Third-party app requires Accessibility services to be disabled
- **WHEN** a third-party app refuses to proceed or asks the user to disable Accessibility services
- **THEN** FocusGuard does not hide its service, dismiss the bank's warning, or alter the bank's UI
- **AND** FocusGuard does not claim that its package exception can make the third-party app permit use
