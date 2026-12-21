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
private fun AccessRow(label: String, granted: Boolean, why: String, status: String = "", enabled: Boolean = true, open: () -> Unit) {
    val tint = if (granted) colors.primary else colors.onSurfaceVariant
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
        .then(if (enabled) Modifier.clickable(role = Role.Button,onClickLabel = if (granted) "Manage" else "Set up",onClick = open)
            else Modifier)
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
    val now = liveNow(live.hasDeadlines)
    val protected = state.protectingAccess(now)
    val filters = state.settings.feeds || state.settings.inspectBrowsers
    var visit by remember(state.accessVersion,protected) { mutableStateOf(StartupVisit.NONE) }
    var batteryHint by remember(state.accessVersion,protected,audit.battery) { mutableStateOf("") }
    var restrictedHelp by remember(state.accessVersion,protected,audit.connected) { mutableStateOf(false) }
    var returningFromPanel by remember(state.accessVersion,protected) { mutableStateOf(false) }
    val startup = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        visit = visit.result()
    }
    LifecycleResumeEffect(state.accessVersion,protected) {
        visit = visit.resumed()
        onPauseOrDispose {
            if (visit == StartupVisit.LAUNCHED || restrictedHelp)
                GuardRuntime.repairUntil = SystemClock.elapsedRealtime() + 120_000L
            visit = visit.paused()
            if (!returningFromPanel) {
                batteryHint = ""
                restrictedHelp = false
            }
            returningFromPanel = false
        }
    }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        if (!allowed) repo.error.value = "Notifications are off. Try Notifications again to review access."
    }
    fun checkPanel(opened: Boolean) {
        if (!opened) repo.error.value = when (repo.state.value?.protectingAccess(repo.now())) {
            null -> "Still checking access. Please retry."
            true -> "This shortcut is unavailable during protection. Use Android permission controls or review active locks."
            false -> "Panel unavailable. Check the permission in Android Settings."
        }
    }
    with(SystemGuardIntents) {
        RecoveryActions(state,now)
        if (protected) Note("During a lock you can restore missing access. Granted permissions are read-only here.")
        Panel("App rules","Usage Access and a way to display the block screen are required. Display over apps works even during a banking pause.") {
            StatusLabel(if (audit.appAccess) "Required access granted" else "Required for app rules",audit.appAccess)
            AccessRow("Usage Access",audit.usage,"Identifies the app in front for rules, study hours and screen time. We skip essential apps and known payment and railway apps.",
                if (audit.usage) "Allowed" else "Detect app use",!protected || !audit.usage) { checkPanel(openUsageAccessSettings(context)) }
            HorizontalDivider(color = colors.outlineVariant)
            AccessRow("Display over apps",audit.display,"Shows a focus screen over apps you choose. This keeps rules working during Banking and Travel Pause.",
                if (audit.display) "Allowed" else "Show the block screen",!protected || !audit.display) { checkPanel(openOverlayPermissionSettings(context)) }
        }
        Panel("Protected modes") {
            AccessRow("Device admin",audit.admin,UninstallProtection.explanation,
                if (!audit.adminKnown) "Couldn’t check. Reopen to retry." else if (audit.admin) "Device admin active" else "Required for focus, locks and schedules",
                audit.adminKnown && !audit.admin) { requestAdmin() }
        }
        Panel("Video & web filters","The DNS shield is separate. Turn it on in Block → Web.") {
            AccessRow("Accessibility",audit.connected,"Checks selected video feeds and visible addresses against your rules and the adult list. Some banking and railway apps reject this permission. Banking and Travel Pause disconnects it for 15 minutes.",
                when {
                    live.banking != null -> "Paused for banking"
                    audit.connected -> "Connected"
                    audit.accessibility -> "Waiting for connection"
                    filters -> "Required for browser and video rules"
                    else -> "Optional"
                },live.banking == null && (!protected || !audit.connected)) {
                batteryHint = ""
                val panel = accessibilityPanel(context)
                restrictedHelp = panel.opened?.action == android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS
                returningFromPanel = restrictedHelp
                checkPanel(panel.opened != null)
            }
            if (!audit.connected && protected)
                Note("If Android restricts this service, review restricted settings manually or retry after recovery. Usage Access and Display over apps still support app rules.")
            if (!audit.connected && restrictedHelp && !protected) TextButton({ checkPanel(openAppInfo(context)) }) {
                Text("Restricted? Open App info")
            }
            if (state.settings.web) StatusLabel(if (audit.tunnel) "DNS shield connected"
                else "Check DNS shield in Block → Web",audit.tunnel)
        }
        Panel("Background activity") {
            AccessRow("Battery",audit.battery,"Allow background use to keep app rules and timers running. Choose Unrestricted if offered. Manufacturer startup controls are separate.",
                if (audit.battery) "Unrestricted" else "Allow unrestricted use",!protected || !audit.battery) {
                restrictedHelp = false
                val panel = openUnrestrictedBatterySettings(context)
                returningFromPanel = panel != SystemGuardIntents.BatteryPanel.UNAVAILABLE
                batteryHint = when (panel) {
                    SystemGuardIntents.BatteryPanel.REQUEST -> ""
                    SystemGuardIntents.BatteryPanel.APP_DETAILS -> "Open Battery in App info and choose Unrestricted."
                    SystemGuardIntents.BatteryPanel.LIST -> "Choose All apps, then FocusGuard and Don’t optimize."
                    SystemGuardIntents.BatteryPanel.UNAVAILABLE -> "Battery panel unavailable. Review background use manually in Android Settings."
                }
            }
            if (!audit.battery && batteryHint.isNotEmpty()) Note(batteryHint)
            if (audit.hasOem) {
                HorizontalDivider(color = colors.outlineVariant)
                AccessRow("Auto-start",live.autoStart,"Allow background startup in your phone’s app manager. On Samsung, exclude FocusGuard from sleeping apps. Android cannot report this switch.",
                    when {
                        live.autoStart -> "Confirmed by you"
                        protected -> "Available after your lock"
                        else -> "Check on device"
                    },!protected) {
                    if (visit != StartupVisit.LAUNCHED) {
                        visit = StartupVisit.NONE
                        restrictedHelp = false
                        batteryHint = ""
                        val opened = openAutoStartSettings(context) { startup.launch(it) }
                        if (opened) visit = StartupVisit.LAUNCHED
                        else checkPanel(false)
                    }
                }
                if (visit == StartupVisit.CONFIRM || live.autoStart) Toggle("I allowed startup",live.autoStart,!protected) { confirmed ->
                    val visited = visit == StartupVisit.CONFIRM
                    visit = StartupVisit.NONE
                    repo.update { s,t ->
                        if (s.accessVersion != state.accessVersion || s.protectingAccess(t) || confirmed && !visited) s
                        else s.copy(runtime = s.runtime.copy(autoStart = confirmed))
                    }
                }
            }
            if (Build.VERSION.SDK_INT >= 31) {
                HorizontalDivider(color = colors.outlineVariant)
                AccessRow("Exact alarms",audit.exact,"Android may delay timer and study alerts while asleep without this permission.",
                    if (audit.exact) "Allowed" else "Keep timers precise",!protected || !audit.exact) { checkPanel(openExactAlarmSettings(context)) }
            }
        }
        Panel("Reminders") {
            AccessRow("Notifications",audit.alerts,"See the live timer, schedule changes and reminders. You can mute each type separately.",
                if (audit.alerts) "Allowed" else "Timer and alerts",!protected || !audit.alerts) {
                if (Build.VERSION.SDK_INT >= 33 && !audit.alerts && !live.askedAlerts) {
                    repo.update { s,_ -> s.copy(runtime = s.runtime.copy(askedAlerts = true)) }
                    request.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                } else checkPanel(openNotificationSettings(context))
            }
        }
    }
}
