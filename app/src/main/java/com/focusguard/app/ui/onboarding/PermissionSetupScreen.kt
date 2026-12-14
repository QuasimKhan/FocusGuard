package com.focusguard.app

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.net.VpnService
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat

@Composable
fun PermissionSetupScreen(
    audit: PermissionAudit,
    isRecoveryMode: Boolean,
    onRefreshAudit: () -> Unit,
    onSetupComplete: () -> Unit
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    var activeHelpTopic by remember { mutableStateOf<AssistantTopic?>(null) }
    var showRestrictedGuide by remember { mutableStateOf(false) }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        onRefreshAudit()
    }

    val vpnLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        VpnConsentGate.onAuthorizationResult(result.resultCode, Activity.RESULT_OK) {
            FocusPrefs.setVpnEnabled(context, true)
            val authorizationGranted = runCatching { VpnService.prepare(context) == null }.getOrDefault(false)
            if (VpnStartupPolicy.shouldStart(
                    masterActive = FocusPrefs.isMasterActive(context),
                    vpnConfigured = FocusPrefs.isVpnEnabled(context),
                    authorizationGranted = authorizationGranted
                )
            ) {
                runCatching {
                    context.startForegroundService(
                        android.content.Intent(context, DnsVpnService::class.java)
                    )
                }
            }
            onRefreshAudit()
        }
    }

    val progress = if (audit.totalMandatorySteps > 0) {
        audit.completedMandatorySteps.toFloat() / audit.totalMandatorySteps.toFloat()
    } else 1f

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FocusGuardMark(size = 38.dp)
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isRecoveryMode) "Restore App Protection" else "Quick Phone Setup",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary
                )
                Text(
                    text = "${audit.completedMandatorySteps} of ${audit.totalMandatorySteps} essential steps ready",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted
                )
            }
            AssistantTipButton(
                contentDesc = "Help with phone permissions",
                onClick = { activeHelpTopic = AssistantTopic.SETUP_OVERVIEW }
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(50)),
            trackColor = MaterialTheme.colorScheme.surfaceVariant
        )
        Spacer(modifier = Modifier.height(12.dp))

        if (isRecoveryMode) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.tertiaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "App & Screen Guard was turned off. Turn it back on below so FocusGuard can protect your focus again.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.padding(12.dp)
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Step 1: App & Screen Guard (Accessibility)
            SetupStepCard(
                stepNumber = 1,
                title = "App & Screen Guard",
                description = "Lets FocusGuard pause blocked apps, exit Shorts & Reels, and protect your locks.",
                statusText = when {
                    audit.accessibilityServiceConnected -> "Ready"
                    audit.accessibilityEnabledInSystem -> "Connecting…"
                    else -> "Needed"
                },
                isComplete = audit.accessibilityReady,
                onHelpClick = { activeHelpTopic = AssistantTopic.APP_GUARD }
            ) {
                if (!audit.accessibilityReady) {
                    Button(
                        onClick = { SystemGuardIntents.openAccessibilitySettings(context) },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Text("Turn On App & Screen Guard")
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        Spacer(modifier = Modifier.height(4.dp))
                        TextButton(
                            onClick = { showRestrictedGuide = !showRestrictedGuide },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                if (showRestrictedGuide) "Hide sideload help"
                                else "Switch greyed out or says 'Restricted setting'?"
                            )
                        }
                        AnimatedVisibility(visible = showRestrictedGuide) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = "How to unlock Restricted Setting:",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "1. Tap 'Open App Info' below.\n2. Tap the 3 dots in the top-right corner.\n3. Tap 'Allow restricted settings', then come back here.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextMuted
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    OutlinedButton(
                                        onClick = { SystemGuardIntents.openAppInfo(context) },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp)
                                    ) { Text("Open App Info") }
                                }
                            }
                        }
                    }
                }
            }

            // Step 2: Background Protection (Battery)
            SetupStepCard(
                stepNumber = 2,
                title = "Background Protection",
                description = "Keeps FocusGuard awake so your study blocks never turn off unexpectedly.",
                statusText = if (audit.batteryUnrestricted) "Ready" else "Needed",
                isComplete = audit.batteryUnrestricted,
                onHelpClick = { activeHelpTopic = AssistantTopic.SYSTEM_ARMOR }
            ) {
                if (!audit.batteryUnrestricted) {
                    Button(
                        onClick = { SystemGuardIntents.openUnrestrictedBatterySettings(context) },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Text("Allow Background Running")
                    }
                }
            }

            // Step 3: Uninstall Protection (Device Admin)
            SetupStepCard(
                stepNumber = 3,
                title = "Uninstall Protection",
                description = "Adds an extra safety lock so FocusGuard is harder to remove impulsively.",
                statusText = if (audit.deviceAdminActive) "Ready" else "Needed",
                isComplete = audit.deviceAdminActive,
                onHelpClick = { activeHelpTopic = AssistantTopic.STRICT_LOCK }
            ) {
                if (!audit.deviceAdminActive) {
                    Button(
                        onClick = {
                            SystemGuardIntents.openDeviceAdminPrompt(
                                context,
                                "Helps prevent accidental or impulsive removal of FocusGuard while your focus lock is active."
                            )
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Text("Turn On Uninstall Protection")
                    }
                }
            }

            // Step 4: Focus Alerts & Exact Timers
            SetupStepCard(
                stepNumber = 4,
                title = "Alerts & Study Timers",
                description = "Lets FocusGuard start your Daily Study Hours right on time and notify you.",
                statusText = if (audit.alertsAndTimersReady) "Ready" else "Needed",
                isComplete = audit.alertsAndTimersReady,
                onHelpClick = { activeHelpTopic = AssistantTopic.DAILY_STUDY_HOURS }
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!audit.notificationsGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        val askedBefore = FocusPrefs.wasNotificationPermissionAsked(context)
                        val shouldShowRationale = activity != null &&
                            ActivityCompat.shouldShowRequestPermissionRationale(
                                activity,
                                Manifest.permission.POST_NOTIFICATIONS
                            )
                        val openSettingsDirectly = askedBefore && !shouldShowRationale
                        Button(
                            onClick = {
                                if (openSettingsDirectly) {
                                    SystemGuardIntents.openNotificationSettings(context)
                                } else {
                                    FocusPrefs.markNotificationPermissionAsked(context)
                                    notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Text(
                                if (openSettingsDirectly) "Allow Alerts in Phone Settings"
                                else "Allow Focus Alerts"
                            )
                        }
                    }
                    if (!audit.exactAlarmsGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        Button(
                            onClick = { SystemGuardIntents.openExactAlarmSettings(context) },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Text("Allow Exact Study Timers")
                        }
                    }
                }
            }

            // Step 5 (OEM only): Auto-Start
            if (audit.oemAutoStartSupported) {
                SetupStepCard(
                    stepNumber = 5,
                    title = "Start After Phone Restart",
                    description = "Your phone maker requires Auto-Start to keep Study Hours active after reboot.",
                    statusText = if (audit.oemAutoStartAcknowledged) "Ready" else "Needed",
                    isComplete = audit.oemAutoStartAcknowledged,
                    onHelpClick = { activeHelpTopic = AssistantTopic.SYSTEM_ARMOR }
                ) {
                    if (!audit.oemAutoStartAcknowledged) {
                        Button(
                            onClick = {
                                FocusPrefs.setAutoStartAcknowledged(context, true)
                                SystemGuardIntents.openAutoStartSettings(context)
                                onRefreshAudit()
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Text("Open Phone Auto-Start Settings")
                        }
                    }
                }
            }

            // Optional: Website & Adult Blocker
            SetupStepCard(
                stepNumber = audit.totalMandatorySteps + 1,
                title = "Website & Adult Blocker (Optional)",
                description = "Blocks adult sites and distracting domains privately on your phone. You can also turn this on later.",
                statusText = if (audit.vpnPrepared) "Ready" else "Optional",
                isComplete = audit.vpnPrepared,
                onHelpClick = { activeHelpTopic = AssistantTopic.WEB_BLOCKER }
            ) {
                if (!audit.vpnPrepared) {
                    OutlinedButton(
                        onClick = {
                            val prep = runCatching { VpnService.prepare(context) }.getOrNull()
                            if (prep != null) {
                                vpnLauncher.launch(prep)
                            } else {
                                FocusPrefs.setVpnEnabled(context, true)
                                runCatching {
                                    context.startForegroundService(
                                        android.content.Intent(context, DnsVpnService::class.java)
                                    )
                                }
                                onRefreshAudit()
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Text("Turn On Website Blocker Now")
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
        }

        Spacer(modifier = Modifier.height(8.dp))

        val canComplete = if (isRecoveryMode) audit.accessibilityReady else audit.allMandatoryGranted
        Button(
            onClick = {
                FocusPrefs.setOnboardingCompleted(context, true)
                onSetupComplete()
            },
            enabled = canComplete,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)
        ) {
            Text(
                text = if (canComplete) {
                    if (isRecoveryMode) "Return to FocusGuard" else "Finish Setup & Enter App"
                } else if (isRecoveryMode) {
                    "Turn On App & Screen Guard above to continue"
                } else {
                    "Complete the ${audit.totalMandatorySteps - audit.completedMandatorySteps} remaining step(s) above"
                },
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }

    activeHelpTopic?.let { topic ->
        AssistantHelpSheet(topic = topic, onDismiss = { activeHelpTopic = null })
    }
}

@Composable
private fun SetupStepCard(
    stepNumber: Int,
    title: String,
    description: String,
    statusText: String,
    isComplete: Boolean,
    onHelpClick: () -> Unit,
    actionContent: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = PanelBg,
        border = BorderStroke(
            width = 1.dp,
            color = if (isComplete) MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f) else HairlineBorder
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isComplete) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    }
                ) {
                    Text(
                        text = "$stepNumber",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (isComplete) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        },
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (isComplete) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.tertiaryContainer
                    }
                ) {
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (isComplete) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onTertiaryContainer
                        },
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                AssistantTipButton(contentDesc = "Help for $title", onClick = onHelpClick)
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted
            )
            if (!isComplete) {
                Spacer(modifier = Modifier.height(10.dp))
            }
            actionContent()
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
