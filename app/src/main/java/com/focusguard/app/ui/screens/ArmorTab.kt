package com.focusguard.app

import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

@Composable
fun ShieldLockTab(
    audit: PermissionAudit,
    personalization: UserPersonalization,
    onOpenPersonalize: () -> Unit,
    bankingPauseRemainingMs: Long,
    onEnableUnrestrictedBattery: () -> Unit,
    onEnableAutoStart: () -> Unit,
    onRefreshAudit: () -> Unit,
    onBankingPauseChanged: () -> Unit,
    vpnActive: Boolean,
    vpnTunnelRunning: Boolean,
    lockState: Int,
    remainingMs: Long,
    requestConfirmation: ConfirmationRequester,
    onUpdateFound: (ReleaseUpdate) -> Unit,
    onLockStateChanged: () -> Unit,
    onShowHelp: (AssistantTopic) -> Unit
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    val installedVersion = remember { UpdateChecker.getInstalledVersion(context) }

    var updateStatusText by remember { mutableStateOf<String?>(null) }
    var isCheckingUpdate by remember { mutableStateOf(false) }
    var hybridFallback by remember { mutableStateOf(FocusPrefs.isHybridFallbackEnabled(context)) }
    val allowPauseInStrict = PersonalizationPrefs.load(context).allowBankingPauseDuringStrictLock

    val presets = listOf(15 to "15m", 60 to "1h", 360 to "6h", 1440 to "24h", 10080 to "7d")
    var selectedMinutes by remember { mutableIntStateOf(1440) }

    fun reportIssue() {
        val title = Uri.encode("[Bug Report] v$installedVersion on ${Build.MANUFACTURER} ${Build.MODEL}")
        val body = Uri.encode(
            "### Describe the issue\n(Write what happened here)\n\n" +
                "---\n### Device Diagnostics\n" +
                "- **App Version:** v$installedVersion\n" +
                "- **Device:** ${Build.MANUFACTURER} ${Build.MODEL}\n" +
                "- **Android SDK:** ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})\n" +
                "- **App & Screen Guard:** ${if (audit.accessibilityAlive) "CONNECTED" else if (audit.accessibilityEnabledInSystem) "DISCONNECTED" else "OFF"}\n" +
                "- **Hybrid Guard:** ${if (audit.hybridGuardReady) "READY" else "NOT_CONFIGURED"}\n" +
                "- **Website Blocker:** ${if (vpnTunnelRunning) "ACTIVE" else if (vpnActive) "PAUSED_BY_OS" else "OFF"}\n" +
                "- **Uninstall Protection:** ${if (audit.deviceAdminActive) "ACTIVE" else "OFF"}\n" +
                "- **Background Protection:** ${if (audit.batteryUnrestricted) "YES" else "RESTRICTED"}\n"
        )
        runCatching {
            uriHandler.openUri("https://github.com/quasimkhan/FocusGuard/issues/new?title=$title&body=$body")
        }
    }

    fun checkForUpdates() {
        if (isCheckingUpdate) return
        isCheckingUpdate = true
        updateStatusText = "Checking for updates..."
        scope.launch {
            when (val result = UpdateChecker.checkForUpdate(context, force = true)) {
                is UpdateCheckResult.UpdateAvailable -> {
                    updateStatusText = "New update ${result.update.latestTag} is ready!"
                    onUpdateFound(result.update)
                }
                is UpdateCheckResult.UpToDate ->
                    updateStatusText = "You are on the latest version (v${result.currentVersion})"
                is UpdateCheckResult.Error -> updateStatusText = result.reason
            }
            isCheckingUpdate = false
        }
    }

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        SectionPanel {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Your focus profile",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${personalization.profileType.label} · ${personalization.dailyGoalMinutes} min daily goal",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }
                OutlinedButton(
                    onClick = onOpenPersonalize,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    modifier = Modifier.heightIn(min = 44.dp)
                ) {
                    Text("Personalize")
                }
            }
            if (personalization.displayName.isNotBlank()) {
                Text(
                    text = "Hi, ${personalization.displayName} · ${personalization.coachingTone.label}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // 1. IRCTC & Banking App Compatibility + Hybrid Mode Card
        SectionPanel {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "IRCTC & Payment App Mode",
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                AssistantTipButton(
                    contentDesc = "Help with IRCTC and Banking app compatibility",
                    onClick = { onShowHelp(AssistantTopic.BANKING_COMPAT) }
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "FocusGuard hides its inspection scope from built-in banking & railway apps. For strict apps like IRCTC Rail Connect that detect any enabled Accessibility service, pause Accessibility temporarily below:",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted
            )
            Spacer(modifier = Modifier.height(8.dp))
            StatusLine("Usage Access (Fallback & Tracking)", audit.usageAccessGranted)
            StatusLine("Display Over Other Apps", audit.overlayPermissionGranted)

            if (!audit.usageAccessGranted || !audit.overlayPermissionGranted) {
                Spacer(modifier = Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (!audit.usageAccessGranted) {
                        OutlinedButton(
                            onClick = {
                                SystemGuardIntents.openUsageAccessSettings(context)
                                onRefreshAudit()
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp)
                        ) { Text("Allow Usage Access (Optional)") }
                    }
                    if (!audit.overlayPermissionGranted) {
                        OutlinedButton(
                            onClick = {
                                SystemGuardIntents.openOverlayPermissionSettings(context)
                                onRefreshAudit()
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp)
                        ) { Text("Allow Display Over Other Apps (Optional)") }
                    }
                }
            } else {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Keep app blocking active during Banking Pause",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = hybridFallback,
                        onCheckedChange = {
                            hybridFallback = it
                            FocusPrefs.setHybridFallbackEnabled(context, it)
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            if (bankingPauseRemainingMs > 0L) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "Banking / Travel Pause Active · ${formatDuration(bankingPauseRemainingMs)}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        Text(
                            text = if (audit.hybridGuardReady) {
                                "Accessibility is paused for IRCTC/payments while Hybrid Shield keeps your blocked apps guarded."
                            } else {
                                "Accessibility is paused so you can complete your railway or payment session."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(top = 4.dp, bottom = 8.dp)
                        )
                        Button(
                            onClick = {
                                FocusPrefs.clearBankingPause(context)
                                onBankingPauseChanged()
                                if (!audit.accessibilityAlive) {
                                    SystemGuardIntents.openAccessibilitySettings(context)
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp)
                        ) {
                            Text(if (audit.accessibilityAlive) "End Pause" else "Restore App & Screen Guard")
                        }
                    }
                }
            } else {
                val canPauseNow = lockState == FocusPrefs.LOCK_UNLOCKED || allowPauseInStrict
                if (!canPauseNow) {
                    Text(
                        text = "Disabled while Strict Focus Lock is ON (you can opt in inside Personalize).",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(10, 15, 30).forEach { mins ->
                            OutlinedButton(
                                onClick = {
                                    requestConfirmation(
                                        "Pause Guard for ${mins}m?",
                                        "Accessibility turns off cleanly so IRCTC & banking apps run smoothly. " +
                                            if (audit.hybridGuardReady) "Hybrid Shield will keep blocking distracting apps."
                                            else "We'll remind you to turn Guard back ON after ${mins}m.",
                                        "Pause ${mins}m"
                                    ) {
                                        FocusPrefs.startBankingPause(context, mins)
                                        onBankingPauseChanged()
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 6.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 46.dp)
                            ) {
                                Text("Pause ${mins}m", fontSize = 12.sp, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // 2. Protection Health Card
        SectionPanel {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Protection Health",
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                AssistantTipButton(
                    contentDesc = "Help with protection health",
                    onClick = { onShowHelp(AssistantTopic.SYSTEM_ARMOR) }
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            StatusLine(
                label = "App & Screen Guard",
                active = audit.accessibilityAlive,
                activeLabel = "ON",
                inactiveLabel = if (audit.isAccessibilityDisconnectedWarning) "RECONNECT" else "OFF"
            )
            StatusLine("Website Blocker", vpnActive && vpnTunnelRunning)
            StatusLine("Uninstall Protection", audit.deviceAdminActive)
            StatusLine("Background Protection", audit.batteryUnrestricted)

            if (audit.isAccessibilityDisconnectedWarning) {
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { SystemGuardIntents.openAccessibilitySettings(context) },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp)
                ) { Text("Toggle App & Screen Guard Off/On to Reconnect") }
            }

            if (audit.oemAutoStartSupported) {
                Spacer(modifier = Modifier.height(10.dp))
                if (audit.oemAutoStartAcknowledged) {
                    OutlinedButton(
                        onClick = onEnableAutoStart,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) { Text("Check Auto-Start in Phone Settings") }
                } else {
                    Button(
                        onClick = onEnableAutoStart,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) { Text("Allow Start After Phone Restart") }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                "While your protection or lock mode is running, FocusGuard stops force-stops, data resets, and accidental uninstalls.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted
            )

            if (!audit.deviceAdminActive) {
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = {
                        SystemGuardIntents.openDeviceAdminPrompt(
                            context,
                            "Helps prevent accidental or impulsive removal of FocusGuard while your focus lock is active."
                        )
                    },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) { Text("Turn On Uninstall Protection") }
            }

            if (!audit.batteryUnrestricted) {
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = onEnableUnrestrictedBattery,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) { Text("Allow Background Running") }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // 3. Strict Focus Lock Card
        SectionPanel {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Strict Focus Lock",
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                AssistantTipButton(
                    contentDesc = "Help with Strict Focus Lock",
                    onClick = { onShowHelp(AssistantTopic.STRICT_LOCK) }
                )
            }
            Spacer(modifier = Modifier.height(6.dp))

            when (lockState) {
                FocusPrefs.LOCK_UNLOCKED -> {
                    Text(
                        "Locks all your FocusGuard protections, force-stops, uninstalls, and clock changes. To unlock later, you must wait out your chosen Wait Timer.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val presetsPerRow =
                            if (maxWidth < 370.dp || LocalDensity.current.fontScale > 1.25f) 3
                            else presets.size
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            presets.chunked(presetsPerRow).forEach { rowPresets ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    rowPresets.forEach { (mins, label) ->
                                        val isSelected = selectedMinutes == mins
                                        if (isSelected) {
                                            Button(
                                                onClick = { selectedMinutes = mins },
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier.weight(1f).heightIn(min = 46.dp),
                                                contentPadding = PaddingValues(horizontal = 4.dp)
                                            ) { Text(label, fontSize = 12.sp) }
                                        } else {
                                            OutlinedButton(
                                                onClick = { selectedMinutes = mins },
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier.weight(1f).heightIn(min = 46.dp),
                                                contentPadding = PaddingValues(horizontal = 4.dp)
                                            ) { Text(label, fontSize = 12.sp) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = {
                            requestConfirmation(
                                "Lock FocusGuard now?",
                                "All shields, blocked apps, and uninstall protection will stay locked until a $selectedMinutes-minute Wait Timer finishes.",
                                "Lock FocusGuard"
                            ) {
                                FocusPrefs.engageStrictLock(context, selectedMinutes)
                                onLockStateChanged()
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) { Text("Turn On Strict Focus Lock", fontWeight = FontWeight.Bold) }
                }

                FocusPrefs.LOCK_ENGAGED -> {
                    val configuredMins = FocusPrefs.getConfiguredCooldownMinutes(context)
                    Text(
                        "Strict Focus Lock is ON. You can still add more apps or websites, but nothing can be turned off or uninstalled until a $configuredMins-minute Wait Timer completes.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = {
                            FocusPrefs.requestUnlock(context)
                            onLockStateChanged()
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) { Text("Start Wait Timer (${configuredMins}m)") }
                }

                FocusPrefs.LOCK_COOLING_DOWN -> {
                    Text(
                        "Wait Timer running. Protection stays locked until the countdown reaches 00:00:00:",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = formatDuration(remainingMs),
                        fontSize = 32.sp,
                        fontWeight = FontWeight.ExtraBold,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                        color = AccentCyan
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = {
                            FocusPrefs.cancelUnlockRequest(context)
                            onLockStateChanged()
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) { Text("Cancel Wait Timer & Keep Locked") }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // 4. ECN Community Card
        SectionPanel {
            Text(text = "Educational Committee of Naseerpur", fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "ECN INITIATIVE · COMMUNITY & STUDENT WELFARE",
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = AccentEmerald,
                letterSpacing = 0.8.sp
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Built under the Educational Committee of Naseerpur (ECN) to help students and youth reclaim deep focus, protect their time from distracting feeds, and build disciplined study habits — 100% free and ad-free.",
                fontSize = 12.sp,
                color = TextMuted,
                lineHeight = 17.sp
            )
            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(thickness = 0.5.dp, color = HairlineBorder)
            Spacer(modifier = Modifier.height(10.dp))

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ContactChip(label = "YouTube Channel", modifier = Modifier.weight(1f)) {
                        runCatching { uriHandler.openUri("https://www.youtube.com/@ECNaseerpur") }
                    }
                    ContactChip(label = "FocusGuard Website", modifier = Modifier.weight(1f)) {
                        runCatching { uriHandler.openUri("https://quasimkhan.github.io/FocusGuard/") }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ContactChip(label = "Share FocusGuard", modifier = Modifier.weight(1f)) {
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(
                                Intent.EXTRA_SUBJECT,
                                "FocusGuard — Educational Committee of Naseerpur (ECN)"
                            )
                            putExtra(
                                Intent.EXTRA_TEXT,
                                "Stay focused and block YouTube Shorts, Reels & distractions with FocusGuard (by Educational Committee of Naseerpur):\nhttps://quasimkhan.github.io/FocusGuard"
                            )
                        }
                        runCatching {
                            context.startActivity(Intent.createChooser(shareIntent, "Share FocusGuard"))
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // 5. App Updates & Support Card
        SectionPanel {
            Text("App Updates & Support", fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val stackButtons = maxWidth < 380.dp || LocalDensity.current.fontScale > 1.25f
                if (stackButtons) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = { reportIssue() },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) { Text("Report a problem") }
                        OutlinedButton(
                            onClick = { checkForUpdates() },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Text(if (isCheckingUpdate) "Checking for updates…" else "Check for updates")
                        }
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { reportIssue() },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) { Text("Report bug") }
                        OutlinedButton(
                            onClick = { checkForUpdates() },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Text(if (isCheckingUpdate) "Checking…" else "Check updates")
                        }
                    }
                }
            }

            if (updateStatusText != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(text = updateStatusText ?: "", fontSize = 12.sp, color = AccentEmerald)
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(thickness = 0.5.dp, color = HairlineBorder)
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "100% On-Device · Zero Cloud Tracking",
                fontSize = 11.sp,
                color = TextMuted,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(10.dp))

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ContactChip(label = "GitHub", modifier = Modifier.weight(1f)) {
                        runCatching { uriHandler.openUri("https://github.com/quasimkhan/FocusGuard") }
                    }
                    ContactChip(label = "Email", modifier = Modifier.weight(1f)) {
                        val mail = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:quasimdotdev@gmail.com"))
                        runCatching { context.startActivity(mail) }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ContactChip(label = "X", modifier = Modifier.weight(1f)) {
                        runCatching { uriHandler.openUri("https://x.com/quasimdotdev") }
                    }
                    ContactChip(label = "LinkedIn", modifier = Modifier.weight(1f)) {
                        runCatching { uriHandler.openUri("https://linkedin.com/in/quasimkhan") }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(18.dp))
        Text(
            text = "FocusGuard v$installedVersion",
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted.copy(alpha = 0.7f)
        )
        Text(
            text = "Developed by Quasim.™",
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted.copy(alpha = 0.55f)
        )
        Spacer(modifier = Modifier.height(18.dp))
    }
}
