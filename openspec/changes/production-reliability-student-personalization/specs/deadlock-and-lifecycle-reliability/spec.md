# Spec Delta

## Purpose

Ensures FocusGuard's protection, onboarding, tamper resistance, scheduling, Focus Timer, and DNS filtering operate without deadlocks, false-positive lockouts, memory leaks, or silent background failures.

## ADDED Requirements

### Requirement: Tamper protection targets FocusGuard controls without locking general Accessibility settings
The system SHALL activate settings tamper resistance only on confirmed FocusGuard management screens, uninstall confirmations, or lock-protected system setting screens, and SHALL NOT block access to Android's general Accessibility service list or unrelated device settings.

#### Scenario: User opens Android Accessibility main service list
- **WHEN** protection is active and the user opens Android Settings -> Accessibility listing installed services (including FocusGuard) without entering FocusGuard's service toggle or stop confirmation dialog
- **THEN** FocusGuard SHALL allow the user to browse and toggle other accessibility tools without dismissing the screen

#### Scenario: User attempts to disable or force-stop FocusGuard while locked
- **WHEN** tamper protection is active and the user opens FocusGuard's App Info, Force Stop, Clear Data, Accessibility toggle confirmation, Device Admin deactivation, or Uninstall prompt
- **THEN** FocusGuard SHALL cancel or exit the protected action and display a non-blocking protection notice

### Requirement: Empty study schedules do not trigger self-lockout
The system SHALL treat Daily Study Hours as enforcing and locking protections only when at least one app is included in the schedule.

#### Scenario: Daily Study Hours enabled with zero apps selected
- **WHEN** the user enables Daily Study Hours while zero apps are selected for the schedule
- **THEN** the system SHALL NOT mark protection as locked and SHALL allow the user to adjust times, disable the schedule, or turn off protection normally

### Requirement: Permission audit distinguishes live guard connection from system enablement
The system SHALL report whether the App & Screen Guard is actively connected versus merely enabled in system settings, and SHALL allow recovery from missing optional or OEM-restricted steps without trapping the user out of the dashboard.

#### Scenario: Service enabled in system settings but killed by OS
- **WHEN** Android reports the Accessibility service as enabled in settings while the service process is disconnected
- **THEN** the health check SHALL indicate a disconnected/reconnecting state with recovery guidance instead of claiming full protection is live

### Requirement: Overlay respects system edges, power menus, and lock screen
The full-screen intervention overlay SHALL forward edge gestures for Notifications, Quick Settings, Back, and Home, and SHALL NOT fight system lock screens, volume sliders, or power menus.

#### Scenario: User performs bottom Home swipe or top Notification swipe on blocked-app overlay
- **WHEN** the intervention overlay is visible and the user performs a valid system edge gesture
- **THEN** the overlay SHALL execute the matching navigation or shade action instead of swallowing the touch

### Requirement: Focus Timer persists across backgrounding and device reboots
The system SHALL complete and credit a running Focus Timer at its exact deadline even while the app is backgrounded, and SHALL preserve locked timer deadlines across device restarts.

#### Scenario: Focus Timer finishes while user is in another app
- **WHEN** a 25, 50, or 90-minute Focus Timer expires while FocusGuard is backgrounded
- **THEN** the system SHALL record the completed minutes to the date the session completed, release any timer-only lock, and deliver a completion notification

#### Scenario: Device reboots during a locked Focus Timer
- **WHEN** the device reboots while a locked Focus Timer still has remaining wall-clock duration
- **THEN** the system SHALL restore the remaining timer duration on boot rather than resetting the timer to zero

### Requirement: Reboot Wait Timer preserves tamper resistance against clock advances
The system SHALL prevent advancing the system clock before a reboot from bypassing an active Strict Focus Lock Wait Timer.

#### Scenario: User advances clock before reboot during Wait Timer
- **WHEN** a Wait Timer is counting down and the device restarts after the system clock was moved forward
- **THEN** the system SHALL preserve the remaining monotonic lock duration when restoring the Wait Timer

### Requirement: DNS VPN remains resilient across restricted networks and concurrent lifecycle transitions
The system SHALL fall back to device/network DNS servers when the primary upstream resolver is unreachable, bound concurrent DNS forwarding work, support full EDNS0 UDP payloads, and serialize tunnel start/stop lifecycle transitions.

#### Scenario: Host network blocks direct port 53 to primary upstream DNS
- **WHEN** DNS forwarding to the primary upstream resolver times out or fails on the active network
- **THEN** the VPN filter SHALL retry using the active network's system DNS servers so browsing continues normally for allowed domains

### Requirement: Browser URL blocks resolve cleanly without redirect loops
The system SHALL intercept blocked domains in supported browsers using an in-place intervention overlay with an option to navigate back or return home, rather than repeatedly launching the dashboard in a loop.

#### Scenario: User visits a blocked domain in a supported mobile browser
- **WHEN** a blocked domain is detected in the browser address bar
- **THEN** FocusGuard SHALL show the blocked-site intervention overlay and exit the tab cleanly without creating an endless Activity launch loop
