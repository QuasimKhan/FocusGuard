# FocusGuard 2.0 privacy and retention

Applies to package `com.focusguard.app` in version 2.0. Contact Quasim Khan at quasimdotdev@gmail.com. The [source code](https://github.com/quasimkhan/FocusGuard) is public.

## What stays on the device

FocusGuard keeps your profile, preferences, study plan, app and website rules, timer and lock state, notification choices and dated activity totals in private app storage. Historical totals include app identifiers, usage time, blocked attempts, hourly distractions, feed exits, DNS counts, completed minutes and subjects. They remain until you replace the data, clear app storage or uninstall. Upgrades can retain older private preferences for migration. A private recovery snapshot can be kept before replacing conflicting history.

Usage Access supplies foreground app and activity events. The app excludes essential system flows and listed financial and travel apps from recorded history. It queries launchable apps for your picker. Display permission shows focus screens. Accessibility can check the focused application window, recognize supported short-video viewers and compare visible addresses with custom rules and the built-in adult list on the device, independently of the optional VPN. It can leave a recognized short-video feed or take you Home on request. FocusGuard does not save page contents, browser history, messages or passwords. A browser block is counted under the browser app.

Setup requires Usage Access and a way to display app rules. Video filtering, notifications, exact alarms, battery settings and startup controls are individually configurable. Starting a focus session, Strict Lock or a new schedule requires Device Admin. This adds a deactivation step before uninstall and stays on across sessions until removed. Android device admin settings always permit deactivation on a personal device. FocusGuard requests no device locking or data wipe policy. Android can still open this installation’s App info during any mode. FocusGuard withholds its own shortcuts and avoids reading Settings content. It checks installed app identifiers and essential roles locally to determine which schedules apply. It uses foreground signals and, where available, focused window bounds to avoid covering neighboring controls. Essential apps receive no usage time.

Android can delegate Manage space to the **FocusGuard storage** screen. Clearing data there requires verified saved state, no active protection, inactive Device Admin and fresh confirmation. Retry or Close preserves data when a check fails. Canceling leaves private data intact. An accepted reset asks Android to delete private app data. Exported files remain in their chosen folder. Android owns its native storage dialogs and can provide independent recovery options.

Android can show private notification details on unlocked screens. Manage channels and lock-screen visibility in system settings.

## Network activity

The optional local VPN checks routed DNS requests against the built-in list and your rules. Allowed lookups can send domain names to Cloudflare, your network’s DNS servers or Quad9 over ordinary DNS. The VPN does not provide anonymity. Some connections bypass local DNS filtering. The app checks public GitHub releases periodically and on request. Your network address is visible to services you contact. External community and release links open in your browser. A bug report opens an editable public GitHub draft. Review it for personal details before publishing.

FocusGuard has no account, advertising SDK or analytics service. It does not operate a server for personal profiles or activity histories.

## Backups and deletion

Android Auto Backup and device transfer can copy a private portable JSON snapshot of your settings, profile, planner, rules, custom domains and dated history. Android controls transport, retention, quotas and restore availability. Where supported, cloud backup requires client-side encryption. Older Android versions use their platform backup protections. Manage cloud copies in your device or backup provider settings. The portable snapshot excludes active locks, live timers, passes, permissions, file grants, caches and installation keys.

For optional local backups, choose a folder and a recovery passphrase. FocusGuard uses AES-256-GCM with a salted passphrase-derived key. A key protected by this installation’s Android Keystore allows automatic saves. The passphrase is needed after reinstall and cannot be recovered by the developer. The folder provider can see filenames, sizes and timestamps. A cloud-backed folder can sync the encrypted files elsewhere. Choose a local Documents folder for an offline copy.

Verified local backup files survive uninstall. FocusGuard rotates the two latest verified copies for the current setup when the provider permits deletion. Previous folders, interrupted writes or previous installations can leave extra files. Stopping automatic saves releases the current folder grant. Delete retained copies separately in Files and any synced copies with the provider. Where Android opens FocusGuard’s Manage storage screen, clearing private data requires confirmation after active focus sessions, Strict Lock and study windows end and Device Admin is inactive. Android controls its own app settings and removal screens. Clearing app storage or uninstalling removes private app data and local key material. Android may restore eligible data on reinstall.
