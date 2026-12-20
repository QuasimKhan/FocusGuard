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
2. Allow **Usage Access** for app rules and screen time, and **Display over apps** for the intervention screen. Neither Device Admin nor Accessibility is required to enter the dashboard. Before Strict Lock or locked focus, you can enable **Uninstall protection**. Android requires admin deactivation before normal uninstall. This persists between sessions. Finish active locks to deactivate inside FocusGuard, or use Android Settings → Device admin apps at any time.
3. Allow notifications for the live countdown, schedule alerts, reminders and updates. Exact alarm access improves timing while asleep. Use **Battery** to open Android’s background-use request for FocusGuard. If unavailable, open App info → Battery → Unrestricted. Review any manufacturer startup panel independently. Auto-start is a self-confirmation.
4. In **Block**, choose Open, Pause or Block. Pause offers a five-minute pass after 15 seconds. Block and scheduled restrictions take priority. Optional Accessibility checks supported video feeds and visible browser addresses. The DNS shield requires separate VPN consent.
5. In **Study Mode**, choose 25, 50, 90 or custom minutes, a subject and a goal. Add independent weekday windows. Equal times cover a full selected day. An overnight window continues into the next morning. Completed sessions count toward your target. A 15-minute day counts toward your streak.
6. **Insights** shows observed screen time, attempts, exits, DNS blocks and focus history. Totals exclude essential and listed payment apps and intervals when monitoring is unavailable.

## Recovery and compatibility

Strict Lock protects rules and the master switch until the cooldown ends. Use **Settings → Request unlock** to begin that wait. Active schedules offer **Recover schedules**, which suspends windows after 15 minutes and any remaining strict or locked work period. Re-enable saved windows individually after editing. The app never automatically presses Back on a Settings screen.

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
