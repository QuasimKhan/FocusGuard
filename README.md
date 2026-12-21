<div align="center">

# FocusGuard by [Quasim.](https://linkedin.com/in/quasimkhan)
<img src="images/icon.png" alt="FocusGuard Logo" width="112" height="112" />

<br/><br/>

[![Latest Release](https://img.shields.io/github/v/release/quasimkhan/FocusGuard?style=for-the-badge&color=62BCEB&labelColor=111B25&label=Release)](https://github.com/quasimkhan/FocusGuard/releases/latest)
[![Total Downloads](https://img.shields.io/github/downloads/quasimkhan/FocusGuard/total?style=for-the-badge&color=79C6A5&labelColor=111B25&label=Downloads)](https://github.com/quasimkhan/FocusGuard/releases/latest)
[![Platform](https://img.shields.io/badge/Android-8%2B%20(API%2026+)-FFC66D?style=for-the-badge&labelColor=111B25)](https://github.com/quasimkhan/FocusGuard/releases/latest)
[![License: MIT](https://img.shields.io/badge/License-MIT-E9EFF5?style=for-the-badge&labelColor=111B25)](LICENSE)

<br/>

**Study timers, app rules and an optional DNS shield for Android 8 and later.**

<br />

[**🌐 Live Website**](https://quasimkhan.github.io/FocusGuard/) ·
[**⬇️ Direct APK**](https://github.com/quasimkhan/FocusGuard/releases/latest) ·
[**📱 Indus Appstore**](https://indusapp.store/9o4g51w8) ·
[**📦 APKPure**](https://apkpure.com/p/com.focusguard.app) ·
[**🔄 Obtainium**](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/quasimkhan/FocusGuard) ·
[**📖 User Wiki**](https://github.com/quasimkhan/FocusGuard/wiki)

</div>

---

## FocusGuard 2.0

FocusGuard is a free Kotlin and Jetpack Compose app from the Educational Committee of Naseerpur. It requires no account. The current source tree may be newer than the published APK.

### Official Download Channels

| Channel | Best For | Link |
| :--- | :--- | :--- |
| **GitHub Releases (Direct APK)** | Verified primary release signed by `Quasim.™` | [**Download Latest APK**](https://github.com/quasimkhan/FocusGuard/releases/latest) |
| **Indus Appstore (PhonePe)** | One-tap install and store updates in India | [**Get on Indus Appstore**](https://indusapp.store/9o4g51w8) |
| **APKPure** | Alternative store mirror for `com.focusguard.app` | [**Get on APKPure**](https://apkpure.com/p/com.focusguard.app) |
| **Obtainium** | Automatic in-place updates directly from GitHub | [**Add to Obtainium**](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/quasimkhan/FocusGuard) |

---

## Getting started

1. Choose **Get started** or **Restore from Local Backup**. Set your name, primary goal, greeting and daily target. You can change these in Settings.
2. To finish setup, allow **Usage Access** and **Display over apps**. Connected Accessibility can also display app rules. Before starting Strict Lock, a focus session or a new schedule, turn on protection and confirm **Device admin** in Android. Android requires deactivation before normal uninstall. This remains on after a session. Deactivate from FocusGuard when sessions and locks have ended, or use Android’s Device admin apps settings at any time. Android controls Force stop on personal devices.
3. Allow notifications for the live countdown, schedule alerts, reminders and updates. Exact alarm access improves timing while asleep. Use **Battery** to open Android’s background-use request for FocusGuard. If the request fails during protection, use the battery list or retry after release. FocusGuard offers Auto-start self-confirmation only after a manufacturer panel opens and returns. Android cannot verify that switch.
4. In **Block**, choose Open, Pause or Block. Pause offers a five-minute pass after 15 seconds. Block and scheduled restrictions take priority. Optional Accessibility checks supported video feeds and visible browser addresses. In **Block → Web**, the adult list and custom domains can filter visible addresses without a VPN. The optional DNS shield needs separate VPN consent. Disconnecting it leaves browser rules in place.
5. In **Study Mode**, choose 25, 50, 90 or custom minutes, a subject and a goal. Add independent weekday windows. Equal times cover a full selected day. An overnight window continues into the next morning. Completed sessions count toward your target. A 15-minute day counts toward your streak.
6. **Insights** shows app usage, attempts, exits, DNS blocks and focus history. Use the date arrows to review the last four weeks and switch between screen time and attempts. Totals exclude essential and listed payment apps and intervals when monitoring is unavailable.

## Recovery and compatibility

Strict Lock protects rules and the master switch until the cooldown ends. Use **Settings → Strict Lock → Request unlock** to begin that wait. Active schedules offer **Recover schedules**, which suspends windows after 15 minutes and any remaining strict or locked work period. From **View active locks**, request unlock and start schedule recovery independently. You can request unlock during setup if an upgrade retained a lock. Recovery covers the windows you reviewed. A new or changed window needs its own review. Re-enable suspended windows individually after editing.

For example, start recovery at noon, request a five-minute unlock at 12:12 and finish locked work at 12:25. The 15-minute recovery wait ends at 12:15, the cooldown ends at 12:17, and the windows suspend at 12:25. A stoppable timer keeps its own controls protected until it ends but never delays schedule suspension. Breaks add no restriction. FocusGuard keeps other Android settings and emergency controls available.

On personal phones, Strict Lock, running focus sessions and active study windows protect the in-app switches and prevent FocusGuard from opening its App info page. Choose **Settings → View active locks** to see which restrictions are still running, including overlapping timers. If admin access is missing, choose **Device admin is off · review locks**. Where Android uses the app’s Manage storage screen, FocusGuard checks the lock again before erasing private data. End the session and any overlapping locks, then deactivate Device Admin before requesting a reset. Normal app rules alone do not create a permanent settings lock.

If you lose a grant, use **Review access** to restore it. An interrupted setup also shows unlock and timer actions. If Android requires restricted settings, use its own permission controls or retry after release. If **FocusGuard storage** cannot verify saved data, installed apps or admin status, use **Retry** or **Close**. Canceling leaves data intact. A native Android confirmation is controlled by the OS.

**Android Settings → Apps → FocusGuard → App info remains accessible during every mode**, including when all permissions are granted. A disabled Force stop button or a delegated storage screen does not prevent entry. Android controls App info, Force stop and uninstall. “Device admin active” means Android has granted admin access. The owner can still use App info. Some phones allow Force stop while admin is active. The phone owner can still revoke permissions, deactivate admin and remove the app. The app does not intercept system Settings. See [Android device policy controls](https://developer.android.com/reference/android/app/admin/DevicePolicyManager#setUserControlDisabledPackages(android.content.ComponentName,%20java.util.List%3Cjava.lang.String%3E)).

Some banks, UPI apps and IRCTC reject any active Accessibility service. **Settings → Banking and Travel Pause** disconnects FocusGuard’s service for 15 minutes. With Usage Access and display permission, general app rules continue. Re-enable Accessibility yourself after the reminder. If you need this during Strict Lock, allow it before locking. A bank may separately disallow overlays, VPNs or device configurations. Follow the provider’s instructions.

Android can delay foreground events and alarms, restrict overlays, kill services or hide private-tab addresses. Split-screen, picture-in-picture and app-specific video layouts vary. The local VPN handles routed DNS queries. Cached pages, encrypted DNS and other VPNs can limit coverage. Check **Settings → System health** after reboot or permission changes.

## Keeping a local copy

In **Settings → Backup & restore**, select a device folder such as Documents/FocusGuard and confirm a recovery passphrase. Wait for the verified timestamp before uninstalling. **Save now** forces a fresh copy. Store that passphrase separately. After reinstalling, select the newest verified JSON file from Welcome or Settings, enter the passphrase, review and confirm. Grant permissions and select a backup folder again.

Android system restore depends on the device and backup transport. Without a retained local file or Android restore, uninstalling deletes private data. See [privacy and retention](PRIVACY.md) and the [v2 verification guide](docs/V2-verification.md).

## Building & Releasing from Source

<details>
<summary><strong>Local Builds & Automated GitHub Actions CI</strong></summary>

### Local Builds

Debug builds require no signing setup:

```bash
./gradlew --no-daemon testDebugUnitTest assembleDebug
```

Edit the built-in domain list in `app/src/main/assets/blocked_domains.txt`. Use one ASCII hostname per line and punycode for international domain names. Gradle compiles `domains.idx` for each variant, removes duplicates and subdomains covered by a parent, and excludes the source text from the APK. The coverage test checks all source entries.

Release builds require the following credentials:

- `RELEASE_STORE_FILE`
- `RELEASE_STORE_PASSWORD`
- `RELEASE_KEY_ALIAS`
- `RELEASE_KEY_PASSWORD`

Supply them through user-level Gradle properties (`~/.gradle/gradle.properties`) or CI environment variables.

**Keep these credentials and your keystore outside the repository.**

### Automated Production Releases

Pushing an annotated `vMAJOR.MINOR.PATCH` tag triggers `.github/workflows/release.yml`, which:

1. Verifies that the Git tag matches `versionName` and the version-code formula:

   `MAJOR × 10000 + MINOR × 100 + PATCH`

2. Executes:

   ```bash
   ./gradlew --no-daemon testDebugUnitTest assembleRelease
   ```

3. Signs the APK as `FocusGuard-v<version>-Quasim.apk` and publishes it as the repository's latest GitHub Release.

### Configure GitHub Actions Secrets

Configure these repository Actions secrets before cutting a release:

| Secret | Description |
| :--- | :--- |
| `KEYSTORE_BASE64` | Release `.jks` keystore encoded as Base64 |
| `RELEASE_STORE_PASSWORD` | Keystore password |
| `RELEASE_KEY_ALIAS` | Signing key alias |
| `RELEASE_KEY_PASSWORD` | Signing key password |

### Create and Push a Release Tag

```bash
git tag -a v1.5.2 -m "FocusGuard 1.5.2"
git push origin main v1.5.2
```

</details>

---

## Documentation, Support & Contact

- **Official Website:** [quasimkhan.github.io/FocusGuard](https://quasimkhan.github.io/FocusGuard/)
- **Documentation & Troubleshooting Wiki:** [github.com/quasimkhan/FocusGuard/wiki](https://github.com/quasimkhan/FocusGuard/wiki)
- **Privacy Policy:** [PRIVACY.md](PRIVACY.md)
- **Report a Bug / Request a Feature:** [Open a GitHub Issue](https://github.com/quasimkhan/FocusGuard/issues)
- **Email:** quasimdotdev@gmail.com
- **X (Twitter):** [@quasimdotdev](https://x.com/quasimdotdev)
- **LinkedIn:** [linkedin.com/in/quasimkhan](https://linkedin.com/in/quasimkhan)

---

<div align="center">

Released under the MIT License · Crafted in Native Kotlin by **Quasim.™**

</div>
