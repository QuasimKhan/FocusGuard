@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package com.focusguard.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch

private enum class Setting(val title: String) {
    PROFILE("Profile"), ACCESS("Review access"), LOCK("Strict Lock"), ADMIN("Uninstall protection"),
    BANK("Banking and Travel Pause"), REMINDERS("Reminders"), BACKUP("Your data"),
    RELEASES("Releases"), RECOVER("Recover schedules")
}

@Composable
private fun SettingRow(icon: ImageVector, title: String, detail: String = "", open: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button,onClick = open)
        .heightIn(min = 56.dp).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(38.dp).background(colors.surfaceVariant,RoundedCornerShape(13.dp)),
            contentAlignment = Alignment.Center) {
            Icon(icon,null,Modifier.size(21.dp),tint = colors.primary)
        }
        Column(Modifier.weight(1f),verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title,style = type.titleMedium)
            if (detail.isNotBlank()) Note(detail)
        }
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight,null,tint = colors.onSurfaceVariant)
    }
}

@Composable
fun ArmorTab(state: FocusState, audit: PermissionAudit, route: Route, go: (Route) -> Unit) {
    val context = LocalContext.current
    val repo = context.repo
    val config = state.settings
    val profile = config.profile
    val live = state.runtime
    val message by GuardRuntime.problem.collectAsStateWithLifecycle()
    val now = liveNow(live.hasDeadlines)
    val accessLocked = state.protectingAccess(now)
    val issue = audit.issue(state,now)
    var modal by rememberSaveable(route) {
        mutableStateOf(
            when (route) {
                Route.RELEASES -> Setting.RELEASES
                Route.LOCK -> Setting.LOCK
                else -> null
            }
        )
    }
    var pause by rememberSaveable { mutableStateOf(false) }
    val close: () -> Unit = { modal = null }
    LazyColumn(Modifier.fillMaxSize(),contentPadding = pageMargins,verticalArrangement = stack) {
        item("title") { Text("Settings",style = type.headlineLarge) }
        item("profile") {
            Panel {
                SettingRow(Icons.Outlined.AccountCircle,profile.displayName.ifBlank { "Your profile" },
                    "${profile.profileType.label} · ${profile.dailyGoalMinutes} min") { modal = Setting.PROFILE }
            }
        }
        item("health") {
            Panel("System health","Usage Access identifies apps. Display over apps keeps protection running even when Accessibility is paused. Android controls system settings.") {
                Toggle("Protection",config.master,!config.master || !accessLocked) { on ->
                    if (on) {
                        repo.settings { it.copy(master = true) }
                        if (!audit.appAccess) modal = Setting.ACCESS
                    } else pause = true
                }
                StatusLabel(when {
                    !config.master -> "Paused"
                    audit.rulesReady -> "App rules running"
                    else -> "App rules inactive"
                },config.master && audit.rulesReady)
                if (accessLocked) {
                    TextButton({ modal = Setting.ADMIN }) {
                        Text(if (!audit.adminKnown || audit.admin) "View active locks" else "Device admin is off · review locks")
                    }
                }
                HorizontalDivider(color = colors.outlineVariant)
                SettingRow(Icons.Outlined.Settings,"Review access",issue ?: "All required access granted") {
                    modal = Setting.ACCESS
                }
                if (message != null) Note(message.orEmpty())
                if (config.master && (!audit.guard && audit.usage || message != null)) {
                    OutlinedButton({
                        GuardRuntime.problem.value = null
                        GuardRuntime.refresh(context)
                    }) { Text("Retry protection") }
                }
            }
        }
        item("locks") {
            Panel("Protection & recovery") {
                SettingRow(Icons.Outlined.Lock,"Strict Lock",when {
                    state.modes(now).unlockMs != null -> "Unlock requested · view countdown"
                    state.modes(now).strict -> "On · request unlock"
                    else -> "Off · ${config.cooldown} min unlock wait"
                }) { modal = Setting.LOCK }
                if (state.active(now) || live.recovering != null)
                    SettingRow(Icons.Outlined.DateRange,"Recover schedules",
                        if (live.recovering != null) "Recovery requested" else "Study hours active") { modal = Setting.RECOVER }
                SettingRow(Icons.Outlined.CheckCircle,"Uninstall protection",
                    if (!audit.adminKnown) "Couldn’t check device admin" else if (audit.admin) "Device admin active" else "Required for protected modes") { modal = Setting.ADMIN }
                SettingRow(Icons.Outlined.Phone,"Banking and Travel Pause",
                    if (live.banking != null) "Filters paused" else "Pause filters for 15 minutes") { modal = Setting.BANK }
            }
        }
        item("preferences") {
            Panel("Preferences") {
                SettingRow(Icons.Outlined.Notifications,"Reminders",if (audit.alerts) "Alerts allowed" else "Notifications off") { modal = Setting.REMINDERS }
                SettingRow(Icons.Outlined.Share,"Backup & restore","Encrypted local copies") { modal = Setting.BACKUP }
            }
        }
        item("about") {
            Panel("About FocusGuard") {
                SettingRow(Icons.Outlined.Refresh,"Releases","Check for updates") { modal = Setting.RELEASES }
                SettingRow(Icons.Outlined.Info,"ECN initiative","Educational Committee of Naseerpur") {
                    context.openWeb("https://www.youtube.com/@ECNaseerpur")
                }
                SettingRow(Icons.Outlined.Email,"Report a bug","Open a draft on GitHub") {
                    context.openWeb("https://github.com/quasimkhan/FocusGuard/issues/new?body=" +
                        Uri.encode("Steps to reproduce\n\nExpected result\n\nWhat happened\n\nPlease remove private details before posting."))
                }
            }
        }
        item("credit") {
            Text("Developed by Quasim",Modifier.fillMaxWidth().clickable { context.openWeb("https://linkedin.com/in/quasimkhan") }
                .padding(vertical = 16.dp),style = type.labelLarge,color = colors.onSurfaceVariant,textAlign = TextAlign.Center)
        }
    }
    LaunchedEffect(accessLocked) { if (accessLocked) pause = false }
    if (pause && !accessLocked) {
        ConfirmAction("Pause protection?","App rules, screen time, schedules and website filtering will stop until you turn protection back on.",
            "Pause protection",{ pause = false },destructive = true) { repo.settings { it.copy(master = false) } }
        return
    }
    val page = modal ?: return
    Sheet(page.title,close) {
        when (page) {
            Setting.PROFILE -> ProfileFields(profile,"Save profile") { person ->
                repo.settings { it.copy(profile = person.copy(dailyDigestEnabled = it.profile.dailyDigestEnabled,
                    allowBankingPauseDuringStrictLock = it.profile.allowBankingPauseDuringStrictLock)) }
                close()
            }
            Setting.ACCESS -> PermissionSetupScreen(state,audit)
            Setting.LOCK -> StrictControls(state,audit,close)
            Setting.RECOVER -> Recovery(state,close)
            Setting.ADMIN -> AdminControls(state,audit,accessLocked,close) {
                close()
                go(Route.TIMER)
            }
            Setting.BANK -> Banking(state,audit,close)
            Setting.REMINDERS -> {
                Toggle("Long visits",config.nudges) { on -> repo.settings { it.copy(nudges = on) } }
                Toggle("Evening recap",profile.dailyDigestEnabled) { on ->
                    repo.settings { it.copy(profile = it.profile.copy(dailyDigestEnabled = on)) }
                }
                if (!accessLocked || !audit.alerts)
                    OutlinedButton({ SystemGuardIntents.openNotificationSettings(context) }) { Text("Notification channels") }
            }
            Setting.BACKUP -> BackupPanel(state)
            Setting.RELEASES -> Releases()
        }
    }
}

@Composable
private fun StrictControls(state: FocusState, audit: PermissionAudit, close: () -> Unit) {
    val repo = LocalContext.current.repo
    val config = state.settings
    val live = state.runtime
    val now = liveNow(live.unlocking != null || live.session != null)
    var confirm by remember(live.strict,live.unlockId) { mutableStateOf(false) }
    Note("Freeze your rules and protection settings. The unlock wait starts when you request it. Timers and study hours end separately.")
    if (!state.modes(now).strict) {
        Text("Unlock wait · ${config.cooldown} min",style = type.titleMedium)
        Choices {
            listOf(5,15,60,180,1440).forEach { minutes ->
                Option(if (minutes < 60) "$minutes min" else "${minutes / 60} hr",
                    config.cooldown == minutes,!state.protectingAccess(now)) { repo.settings { it.copy(cooldown = minutes) } }
            }
        }
        Toggle("Allow banking pause during locks",config.profile.allowBankingPauseDuringStrictLock,!state.protectingAccess(now)) { on ->
            repo.settings { it.copy(profile = it.profile.copy(allowBankingPauseDuringStrictLock = on)) }
        }
        if (live.banking != null) Note("End Banking and Travel Pause first.")
        ProtectionRequirements(config,audit)
        Button({ confirm = true },Modifier.fillMaxWidth(),enabled = config.master && audit.lockReady && live.banking == null) {
            Text("Start Strict Lock")
        }
        if (confirm) ConfirmAction("Start Strict Lock?",
            "After requesting unlock, you’ll wait ${config.cooldown} minutes before you can relax rules. Android’s recovery controls stay available.",
            "Start lock",{ confirm = false }) {
            repo.beginProtected { s,_ ->
                if (s.runtime.strict || s.runtime.banking != null || s.settings.cooldown != config.cooldown) s
                else s.copy(runtime = s.runtime.copy(strict = true))
            }
            close()
        }
    } else if (live.unlocking == null) {
        UnlockButton(state)
    } else {
        Text("Unlocks in ${timerText(live.unlocking.remaining(now,true))}",style = type.titleLarge)
        TextButton({ confirm = true }) { Text("Cancel unlock") }
        if (confirm) ConfirmAction("Cancel unlock?","You’ll need to start the full wait again.","Cancel unlock",{ confirm = false }) {
            repo.update { s,t -> s.reconcile(t).cancelUnlock(live.unlockId.orEmpty()) }
        }
    }
    if (state.protectingAccess(now) && !state.modes(now).strict) ActiveLockSummary(state,now)
    if (state.active(now)) Note("Study hours active")
    live.session?.takeIf { !it.rest }?.let {
        Note((if (it.locked) "Session locked" else "Focus session active") + " · ${timerText(it.timer.remaining(now))}")
    }
}

@Composable
private fun Recovery(state: FocusState, close: () -> Unit) {
    val repo = LocalContext.current.repo
    val now = liveNow(true)
    val modes = state.modes(now)
    val left = modes.recoveryMs
    if (modes.strict && modes.unlockMs == null) {
        Note("Request unlock too. Both waits can run together.")
        UnlockButton(state)
    }
    if (modes.protected) ActiveLockSummary(state,now)
    if (left == null && modes.windows.isNotEmpty()) {
        if (remember(state.settings.windows,state.eligibility) { ScheduleSlotEvaluator.continuous(state.eligibleWindows()) })
            StatusLabel("Your schedules cover the full week",false)
        val reviewed = state.settings.windows
        Note("Suspend the following enabled windows after 15 minutes and any remaining Strict Lock or locked focus. Re-enable them individually later.")
        reviewed.filter { it.enabled }.forEach { Note(it.label + " · " + windowHours(it)) }
        Button({ repo.update { s,t -> s.reconcile(t).recover(t,reviewed) } }) { Text("Start recovery") }
    } else if (left != null && (left > 0 || modes.fixed)) {
        if (!modes.protected) Note("Recovery continues during this gap · " + timerText(left))
        val review = state.runtime.recoveryReview
        review?.let { Note("Reviewed windows · " + it.windows.joinToString { slot -> slot.label }) }
        Note("New or changed windows stay enabled. A stoppable timer can continue independently.")
        val updated = state.settings.windows
        val additions = updated.filter { it.enabled && it !in review?.windows.orEmpty() }
        if (review != null && additions.isNotEmpty()) {
            Note("Also suspend these windows with the same wait?")
            additions.forEach { Note(it.label + " · " + windowHours(it) + " · " + it.packages.size + " apps") }
            OutlinedButton({ repo.update { s,t -> s.reconcile(t).extendRecovery(review.id,updated) } }) {
                Text("Include changed windows")
            }
        }
        var cancel by remember(review?.id) { mutableStateOf(false) }
        TextButton({ cancel = true }) { Text("Cancel recovery") }
        if (cancel && review != null) ConfirmAction("Cancel recovery?","Your schedules will stay enabled.","Cancel recovery",{ cancel = false }) {
            repo.update { s,t -> s.reconcile(t).cancelRecovery(review.id) }
        }
    } else Note("No active study hours need recovery. Review saved windows in Study Mode.")
    TextButton(close) { Text("Close") }
}

private fun windowHours(slot: StudyScheduleSlot): String {
    fun time(minutes: Int) = "%02d:%02d".format(minutes / 60, minutes % 60)
    return time(slot.startMinute) + "–" + time(slot.endMinute) +
        if (slot.startMinute == slot.endMinute) " (24 hours)" else ""
}

@Composable
private fun UnlockButton(state: FocusState) {
    val repo = LocalContext.current.repo
    Button({ repo.update { s,t ->
        if (s.accessVersion == state.accessVersion) s.reconcile(t).requestUnlock(t) else s
    } }) { Text("Request unlock · " + state.settings.cooldown + " min") }
}

@Composable
fun RecoveryActions(state: FocusState, now: Now, openTimer: (() -> Unit)? = null) {
    val modes = state.modes(now)
    val repo = LocalContext.current.repo
    if (modes.protected) ActiveLockSummary(state,now)
    if (modes.strict && modes.unlockMs == null) UnlockButton(state)
    var review by remember { mutableStateOf(false) }
    if (modes.windows.isNotEmpty() || modes.recoveryMs != null)
        OutlinedButton({ review = true }) { Text("Recover schedules") }
    if (review) Sheet("Recover schedules",{ review = false }) { Recovery(state) { review = false } }
    modes.work?.let { work ->
        if (openTimer != null) OutlinedButton(openTimer) { Text("View focus timer") }
        if (!work.locked) {
            var end by remember(work.id) { mutableStateOf(false) }
            OutlinedButton({ end = true }) { Text("End session") }
            if (end) ConfirmAction("End focus early?","Incomplete work earns no focus minutes.","End focus",{ end = false }) {
                repo.update { s,t -> s.reconcile(t).end(work.id) }
            }
        }
    }
}

@Composable
private fun AdminControls(
    state: FocusState, audit: PermissionAudit, locked: Boolean, close: () -> Unit, backToFocus: () -> Unit
) {
    val context = LocalContext.current
    val request = rememberAdminRequest()
    if (locked) {
        val now = liveNow(state.runtime.hasDeadlines)
        RecoveryActions(state,now,backToFocus)
        Note("You can change protected controls here after the last lock ends.")
    }
    Note(UninstallProtection.explanation)
    if (!audit.adminKnown) Note("Couldn’t verify device admin. Retry in Review access.")
    else if (!audit.admin) Button(request) { Text("Enable device admin") }
    else if (!locked) {
        var confirm by remember(state.accessVersion) { mutableStateOf<ManagementReview?>(null) }
        androidx.lifecycle.compose.LifecycleResumeEffect(state.accessVersion) {
            onPauseOrDispose { confirm?.cancel(); confirm = null }
        }
        OutlinedButton({ confirm = context.repo.review(state) }) { Text("Deactivate device admin") }
        confirm?.let { ticket ->
            ConfirmAction("Deactivate device admin?","This removes the extra step before uninstalling FocusGuard.",
                "Deactivate",{ confirm = null },true) { UninstallProtection.remove(context,ticket); close() }
        }
    }
    TextButton(close) { Text("Close") }
}

@Composable
private fun Banking(state: FocusState, audit: PermissionAudit, close: () -> Unit) {
    val repo = LocalContext.current.repo
    val context = LocalContext.current
    val pause = state.runtime.banking
    val now = liveNow(pause != null)
    if (pause != null) {
        Text("Pause ends in ${timerText(pause.remaining(now))}",style = type.titleLarge)
        Note("Reconnect Accessibility manually when the pause ends.")
        Button({ repo.update { s,_ -> s.copy(runtime = s.runtime.copy(banking = null)) }; close() }) { Text("End pause") }
    } else {
        Note("Some banks and IRCTC reject Accessibility. Disconnect it for 15 minutes and reconnect manually afterward. App rules stay active with display access.")
        val allowed = !state.locked(now) || state.settings.profile.allowBankingPauseDuringStrictLock
        if (!allowed) Note("Banking pauses weren’t enabled before this lock.")
        if (!audit.display) OutlinedButton({ SystemGuardIntents.openOverlayPermissionSettings(context) }) { Text("Allow display over apps") }
        if (!audit.connected) Note("Accessibility is disconnected.")
        Button({ repo.update { s,t -> s.pauseBanking(t) }; close() },
            enabled = allowed && audit.connected && audit.display && audit.usage) { Text("Pause for 15 minutes") }
    }
}

private fun Context.openWeb(url: String) {
    runCatching { startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(url))) }.onFailure {
        repo.error.value = "No browser available."
    }
}

@Composable
private fun Releases() {
    val context = LocalContext.current
    var result by remember { mutableStateOf<UpdateCheckResult?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    when (val value = result) {
        is UpdateCheckResult.UpdateAvailable -> Button({ context.openWeb(value.update.downloadUrl) }) {
            Text("Open ${value.update.latestTag}")
        }
        is UpdateCheckResult.UpToDate -> Note("Up to date · ${value.currentVersion}")
        is UpdateCheckResult.Error -> Note("Update unavailable. Check your connection and try again.")
        null -> Note("Check public releases on GitHub.")
    }
    OutlinedButton({
        busy = true
        scope.launch {
            try { result = UpdateChecker.checkForUpdate(context,true) } finally { busy = false }
        }
    },enabled = !busy) { Text(if (busy) "Checking…" else "Check for updates") }
}
