@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package com.focusguard.app

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.*
import kotlinx.coroutines.*
import java.time.LocalDate
import java.time.format.DateTimeFormatter


import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts

@Composable
private fun AccessRow(label: String, granted: Boolean, why: String, status: String = "", open: () -> Unit) {
    val tint = if (granted) colors.primary else colors.onSurfaceVariant
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
        .clickable(role = Role.Button,onClickLabel = if (granted) "Manage" else "Set up", onClick = open)
        .padding(vertical = 6.dp),verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(32.dp)) {
            drawCircle(tint.copy(alpha = .1f))
            val s = size.width
            val line = Stroke(2.dp.toPx(),cap = StrokeCap.Round,join = StrokeJoin.Round)
            val symbol = Path().apply {
                if (granted) {
                    moveTo(.27f*s,.5f*s); lineTo(.44f*s,.67f*s); lineTo(.73f*s,.35f*s)
                } else {
                    moveTo(.42f*s,.31f*s); lineTo(.61f*s,.5f*s); lineTo(.42f*s,.69f*s)
                }
            }
            drawPath(symbol,tint,style = line)
        }
        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
            Text(label,style = type.titleMedium)
            Text(status.ifBlank { if (granted) "Allowed" else "Set up" },color = tint,style = type.bodyMedium)
        }
        Info(label,why)
    }
}

@Composable
fun PermissionSetupScreen(state: FocusState, audit: PermissionAudit) {
    val context = LocalContext.current
    val repo = context.repo
    val live = state.runtime
    val requestAdmin = rememberAdminRequest()
    var awaiting by rememberSaveable { mutableStateOf(false) }
    var returned by rememberSaveable { mutableStateOf(false) }
    var batteryHint by rememberSaveable { mutableStateOf("") }
    var restrictedHelp by rememberSaveable { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        if (awaiting) { returned = true; awaiting = false }
        onPauseOrDispose { GuardRuntime.repairUntil = SystemClock.elapsedRealtime()+120000L }
    }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        if (!allowed) repo.error.value = "Notifications are off. You can allow them in App info."
    }
    fun checkPanel(opened: Boolean) {
        if (!opened) repo.error.value = "This screen is unavailable. Check FocusGuard in Android Settings."
    }
    with(SystemGuardIntents) {
        Panel {
            val ready = audit.usage && (audit.display || audit.connected)
            Text("App rules",style = type.titleLarge)
            StatusLabel(if (ready) "Access granted" else "Needs attention",ready)
            AccessRow("Usage Access",audit.usage,"Identifies the app in front for rules, study hours and screen time. We skip essential apps and known payment and railway apps.",
                if (audit.usage) "Allowed" else "Detect app use") { checkPanel(openUsageAccessSettings(context)) }
            HorizontalDivider(color = colors.outlineVariant)
            AccessRow("Display over apps",audit.display,"Shows a focus screen over apps you choose. This keeps rules working during Banking and Travel Pause.",
                if (audit.display) "Allowed" else "Show the block screen") { checkPanel(openOverlayPermissionSettings(context)) }
        }
        Panel("Background activity") {
            AccessRow("Battery",audit.battery,"Allow background use to keep app rules and timers running. If you see App info, open Battery or App battery usage and choose Unrestricted. Manufacturer startup controls are separate.",
                if (audit.battery) "Unrestricted" else "Allow unrestricted use") {
                batteryHint = when (openUnrestrictedBatterySettings(context)) {
                    SystemGuardIntents.BatteryPanel.REQUEST -> ""
                    SystemGuardIntents.BatteryPanel.APP_DETAILS -> "Open Battery in App info and choose Unrestricted."
                    SystemGuardIntents.BatteryPanel.LIST -> "Choose All apps, then FocusGuard and Don’t optimize."
                    SystemGuardIntents.BatteryPanel.UNAVAILABLE -> "Open Android Settings, Apps, FocusGuard, then Battery."
                }
            }
            if (!audit.battery && batteryHint.isNotEmpty()) Note(batteryHint)
            if (audit.hasOem) {
                HorizontalDivider(color = colors.outlineVariant)
                AccessRow("Auto-start",false,"Allow background startup in your phone’s app manager. On Samsung, exclude FocusGuard from sleeping apps. Android cannot report this switch.",
                    if (live.autoStart) "Confirmed by you" else "Check on device") {
                    awaiting = true
                    openAutoStartSettings(context)
                }
                if (returned || live.autoStart) Toggle("I allowed startup",live.autoStart) { confirmed ->
                    repo.update { s,_ -> s.copy(runtime = s.runtime.copy(autoStart = confirmed)) }
                }
            }
            if (Build.VERSION.SDK_INT >= 31) {
                HorizontalDivider(color = colors.outlineVariant)
                AccessRow("Exact alarms",audit.exact,"Android may delay timer and study alerts while asleep without this permission.",
                    if (audit.exact) "Allowed" else "Keep timers precise") { checkPanel(openExactAlarmSettings(context)) }
            }
        }
        Panel("Optional tools","Turn on website protection in Block → Web to request VPN consent. Only one VPN can be active at a time.") {
            AccessRow("Notifications",audit.alerts,"See the live timer, schedule changes and reminders. You can mute each type separately.",
                if (audit.alerts) "Allowed" else "Timer and alerts") {
                if (Build.VERSION.SDK_INT >= 33 && !audit.alerts && !live.askedAlerts) {
                    repo.update { s,_ -> s.copy(runtime = s.runtime.copy(askedAlerts = true)) }
                    request.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                } else checkPanel(openNotificationSettings(context))
            }
            HorizontalDivider(color = colors.outlineVariant)
            AccessRow("Accessibility",audit.connected,"Checks Shorts, Reels and visible browser addresses. Some banks and IRCTC reject any enabled service. Use Banking and Travel Pause in Settings. If Android restricts a trusted installation, review restricted settings in App info.",
                when {
                    live.banking != null -> "Paused"
                    audit.connected -> "Connected"
                    audit.accessibility -> "Waiting for connection"
                    else -> "Video and web filters"
                }) {
                restrictedHelp = true
                checkPanel(openAccessibilitySettings(context))
            }
            if (!audit.connected && restrictedHelp) TextButton({ openAppInfo(context) }) { Text("Restricted? Open App info") }
            HorizontalDivider(color = colors.outlineVariant)
            AccessRow("Device admin",audit.admin,UninstallProtection.explanation,
                if (audit.admin) "Uninstall protection on" else "Protect against uninstall") {
                if (audit.admin) checkPanel(safeStartActivity(context,Intent(android.provider.Settings.ACTION_SECURITY_SETTINGS)))
                else requestAdmin()
            }
        }
    }
}
