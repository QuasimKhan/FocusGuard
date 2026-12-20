@file:OptIn(
        androidx.compose.material3.ExperimentalMaterial3Api::class,
        androidx.compose.foundation.layout.ExperimentalLayoutApi::class
)

package com.focusguard.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.*
import kotlinx.coroutines.*

@Composable
fun ArmorTab(state: FocusState, audit: PermissionAudit, route: Route) {
    val context = LocalContext.current
    val repo = context.repo
    val config = state.settings
    val profile = config.profile
    val message by GuardRuntime.problem.collectAsStateWithLifecycle()
    var modal by rememberSaveable { mutableStateOf("") }
    val scroll = rememberLazyListState()
    LaunchedEffect(route) { if (route == Route.RELEASES) scroll.scrollToItem(6) }
    LazyColumn(
            Modifier.fillMaxSize(),
            state = scroll,
            contentPadding = pageMargins,
            verticalArrangement = stack
    ) {
        item("title") {
            Text("Settings", style = type.headlineLarge)
            TextButton({ modal = "Profile" }) {
                Text("Edit profile · ${profile.displayName.ifBlank { profile.profileType.label }}")
            }
        }
        item("health") {
            Panel(
                    "System health",
                    "App rules need Usage Access and a display method. Banking and Travel Pause disconnects Accessibility, so display permission is recommended."
            ) {
                Toggle("Protection", config.master, !config.master || !state.locked(repo.now())) {
                        on ->
                    repo.settings { it.copy(master = on) }
                }
                Note(
                        if (audit.rulesReady) "✓ App protection running"
                        else "App protection inactive"
                )
                Note(
                        if (audit.connected) "✓ Filters connected"
                        else "Video and address filters disconnected"
                )
                Note(
                        if (audit.battery) "✓ Battery unrestricted"
                        else "Battery restrictions may stop protection"
                )
                if (audit.hasOem)
                        Note(
                                if (state.runtime.autoStart) "Auto-start · confirmed by you"
                                else "Check auto-start"
                        )
                if (!audit.exact) Note("Alarms may be delayed")
                if (!message.isNullOrEmpty()) Note(message.orEmpty())
                Button({ modal = "Access & battery" }) { Text("Review access") }
                OutlinedButton({
                    GuardRuntime.problem.value = null
                    GuardRuntime.refresh(context)
                }) { Text("Retry protection") }
            }
        }
        item("locks") { LockControls(state, audit) }
        item("reminders") {
            Panel("Reminders") {
                Toggle("Long visits", config.nudges) { on ->
                    repo.settings { it.copy(nudges = on) }
                }
                Toggle("Evening recap", profile.dailyDigestEnabled) { on ->
                    repo.settings { it.copy(profile = it.profile.copy(dailyDigestEnabled = on)) }
                }
                TextButton({ SystemGuardIntents.openNotificationSettings(context) }) {
                    Text("Notification channels")
                }
            }
        }
        item("backups") { Panel { BackupPanel(state) } }
        item("community") {
            Panel("ECN initiative") {
                Text(
                        text =
                                "Developed under the Educational Committee of Naseerpur (ECN) to help students and young people stay focused, avoid algorithmic distractions, and build disciplined study habits — 100% free and ad-free.",
                        style = type.bodySmall,
                        color = colors.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                OutlinedButton({ context.openWeb("https://www.youtube.com/@ECNaseerpur") }) {
                    Text("Community")
                }
            }
        }
        item("updates") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Releases()
                OutlinedButton(
                        onClick = {
                            context.openWeb(
                                    "https://github.com/quasimkhan/FocusGuard/issues/new?body=" +
                                            Uri.encode(
                                                    "Steps to reproduce\n\nExpected result\n\nWhat happened\n\nPlease remove private details before posting."
                                            )
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                ) { Text("Report a bug") }
            }
        }
        item("credit") {
            Text(
                    text = "Developed by Quasim.",
                    modifier =
                            Modifier.fillMaxWidth()
                                    .clickable {
                                        context.openWeb("https://linkedin.com/in/quasimkhan")
                                    }
                                    .padding(vertical = 12.dp),
                    style = type.labelSmall.copy(fontSize = 11.sp, letterSpacing = 0.6.sp),
                    color = colors.onSurfaceVariant.copy(alpha = 0.55f),
                    textAlign = TextAlign.Center
            )
        }
    }
    if (modal.isNotEmpty())
            Sheet(modal, { modal = "" }) {
                if (modal == "Profile") {
                    ProfileFields(profile, "Save profile") { p ->
                        repo.settings { it.copy(profile = p) }
                        modal = ""
                    }
                } else {
                    PermissionSetupScreen(state, audit)
                }
            }
}

@Composable
private fun LockControls(state: FocusState, audit: PermissionAudit) {
    val repo = LocalContext.current.repo
    val live = state.runtime
    val config = state.settings
    val now =
            liveNow(
                    live.unlocking != null ||
                            live.recovering != null ||
                            live.session?.locked == true ||
                            live.banking != null
            )
    val context = LocalContext.current
    val requestAdmin = rememberAdminRequest()
    var confirm by rememberSaveable { mutableStateOf("") }
    val continuous = remember(config.windows) { ScheduleSlotEvaluator.continuous(config.windows) }
    Panel(
            "Strict Lock",
            "Protects rules during the lock and its cooldown. You can always request unlock. Other timers and study hours finish independently. System and emergency controls remain available."
    ) {
        if (!live.strict) {
            Text("Unlock wait · ${config.cooldown} min")
            Choices {
                listOf(5, 15, 60, 180, 1440).forEach { minutes ->
                    Option("$minutes min", config.cooldown == minutes, !state.locked(now)) {
                        repo.settings { it.copy(cooldown = minutes) }
                    }
                }
            }
            Toggle(
                    "Allow banking pause during lock",
                    config.profile.allowBankingPauseDuringStrictLock
            ) { on ->
                repo.settings {
                    it.copy(profile = it.profile.copy(allowBankingPauseDuringStrictLock = on))
                }
            }
            Button(
                    { confirm = "Start Strict Lock" },
                    enabled = config.master && live.banking == null
            ) { Text("Start Strict Lock") }
        } else if (live.unlocking == null) {
            Button({ repo.update { s, t -> s.requestUnlock(t) } }) {
                Text("Request unlock · ${config.cooldown} min")
            }
        } else {
            Text("Unlocks in ${timerText(live.unlocking.remaining(now,true))}")
            TextButton({
                repo.update { s, _ -> s.copy(runtime = s.runtime.copy(unlocking = null)) }
            }) { Text("Cancel unlock") }
        }
        if (state.active(now))
                Note(if (continuous) "Study hours cover the full week" else "Study hours active")
        if (!config.master) Note("Turn protection on to start Strict Lock.")
        else if (live.banking != null && !live.strict)
                Note("End the banking pause to start Strict Lock.")
        if (live.session?.locked == true)
                Note("Session locked · ${timerText(live.session.timer.remaining(now))}")
        if (live.recovering != null) {
            val remaining = live.recovering.remaining(now, true)
            Note(
                    if (remaining == 0L && state.fixed)
                            "Recovery ready. Finish the active locks to release study hours."
                    else "Schedule recovery · ${timerText(remaining)}"
            )
            TextButton({
                repo.update { s, _ -> s.copy(runtime = s.runtime.copy(recovering = null)) }
            }) { Text("Cancel recovery") }
        } else if (state.active(now))
                OutlinedButton({ confirm = "Recover schedules" }) { Text("Recover schedules") }
        HorizontalDivider()
        Heading("Uninstall protection", UninstallProtection.explanation)
        if (audit.admin) {
            StatusLabel("Device admin active", true)
            if (state.locked(now))
                    Note("Finish active locks to remove here. Android Settings remains available.")
            else
                    TextButton({ confirm = "Remove uninstall protection" }) {
                        Text("Deactivate device admin")
                    }
        } else {
            StatusLabel("Uninstall protection off", false)
            OutlinedButton(requestAdmin) { Text("Enable protection") }
        }
        HorizontalDivider()
        Heading(
                "Banking and Travel Pause",
                "Some banks, payment apps and IRCTC reject any active Accessibility service. A 15-minute pause disconnects it. App rules keep working with Usage Access and display permission. Reconnect manually after the reminder."
        )
        if (live.banking != null) {
            Text(timerText(live.banking.remaining(now)))
            TextButton({
                repo.update { s, _ -> s.copy(runtime = s.runtime.copy(banking = null)) }
            }) { Text("End pause") }
        } else {
            if (!audit.display || !audit.usage)
                    Note(
                            "Grant Usage Access and display permission first to keep app rules active."
                    )
            OutlinedButton(
                    { confirm = "Pause Accessibility" },
                    enabled = !live.strict || config.profile.allowBankingPauseDuringStrictLock
            ) { Text("Pause for 15 minutes") }
        }
    }
    if (confirm.isNotEmpty())
            Sheet(confirm, { confirm = "" }) {
                Text(
                        when (confirm) {
                            "Start Strict Lock" ->
                                    "You’ll need to wait ${config.cooldown} minutes after requesting unlock before you can weaken app rules."
                            "Remove uninstall protection" ->
                                    "Android will no longer ask you to deactivate FocusGuard before uninstalling."
                            "Recover schedules" ->
                                    "Suspend all study windows after 15 minutes and any remaining locks. Your windows will be saved."
                            else ->
                                    "Disconnect Accessibility for payments or travel. Re-enable it manually after 15 minutes. Without display access, app protection will be limited."
                        }
                )
                val starting = confirm == "Start Strict Lock"
                if (starting) ProtectionOffer(audit.admin)
                Button(
                        {
                            val action = confirm
                            confirm = ""
                            if (action == "Remove uninstall protection")
                                    UninstallProtection.remove(context)
                            else
                                    repo.update { s, t ->
                                        when (action) {
                                            "Start Strict Lock" ->
                                                    if (!s.settings.master ||
                                                                    s.runtime.banking != null
                                                    )
                                                            s
                                                    else
                                                            s.copy(
                                                                    runtime =
                                                                            s.runtime.copy(
                                                                                    strict = true
                                                                            )
                                                            )
                                            "Recover schedules" -> s.recover(t)
                                            else -> s.pauseBanking(t)
                                        }
                                    }
                        },
                        Modifier.fillMaxWidth()
                ) {
                    Text(
                            if (starting && !audit.admin) "Start without uninstall protection"
                            else "Confirm",
                            textAlign = TextAlign.Center
                    )
                }
                TextButton({ confirm = "" }) { Text("Cancel") }
            }
}

private fun Context.openWeb(url: String) {
    runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }.onFailure {
        repo.error.value = "No browser available."
    }
}

@Composable
private fun Releases() {
    val context = LocalContext.current
    var result by remember { mutableStateOf<UpdateCheckResult?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Panel("Releases") {
        when (val value = result) {
            is UpdateCheckResult.UpdateAvailable ->
                    TextButton({ context.openWeb(value.update.downloadUrl) }) {
                        Text("Open ${value.update.latestTag}")
                    }
            is UpdateCheckResult.UpToDate -> Note("Up to date · ${value.currentVersion}")
            is UpdateCheckResult.Error ->
                    Note("Update unavailable. Check your connection and try again.")
            null -> Note("Check public releases on GitHub")
        }
        OutlinedButton(
                {
                    busy = true
                    scope.launch {
                        result = UpdateChecker.checkForUpdate(context, true)
                        busy = false
                    }
                },
                enabled = !busy
        ) { Text(if (busy) "Checking…" else "Check for updates") }
    }
}
