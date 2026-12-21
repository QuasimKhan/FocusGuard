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


import java.util.UUID

@Composable
fun StudyModeTab(state: FocusState, route: Route, audit: PermissionAudit) {
    var section by rememberSaveable(route) { mutableIntStateOf(if (route == Route.SCHEDULE) 1 else 0) }
    val config = state.settings
    val repo = LocalContext.current.repo
    val now = liveNow(state.runtime.hasDeadlines)
    val locked = state.protectingAccess(now)
    var action by rememberSaveable { mutableStateOf("") }
    var targetId by rememberSaveable { mutableStateOf("") }
    var editor by rememberSaveable { mutableStateOf<String?>(null) }
    val apps = if (section == 2 || editor != null) rememberAppInventory() else emptyList()
    LazyColumn(Modifier.fillMaxSize(),contentPadding = pageMargins,verticalArrangement = stack) {
        item("title") {
            Text("Study Mode",style = type.headlineLarge)
            Note("${state.streak(now.local.toLocalDate())} day streak")
            Spacer(Modifier.height(12.dp))
            Segments(listOf("Timer","Schedule","Planner"),section) { section = it }
        }
        when (section) {
            0 -> item("timer") {
                val session = state.runtime.session
                if (session != null) LiveSession(session,audit) else SessionForm(config,audit)
            }
            1 -> {
                item("schedule") {
                    Heading("Daily Auto-Lock","Choose apps and days separately for each window. Equal times cover the full selected day. An overnight window runs into the next morning. Edit protected hours after they end, or use recovery in Settings.")
                    val next = remember(config.windows,state.eligibility,config.master,now.wall/60000,now.zone) {
                        ScheduleSlotEvaluator.nextGlobalBoundary(state.eligibleWindows(),now.local.toInstant(),now.zone)
                    }
                    if (next != null) Note("Next change · " + next.at.atZone(now.zone).format(DateTimeFormatter.ofPattern("EEE HH:mm")))
                    if (!config.master) Note("Protection paused")
                    if (state.eligibility.uncertain) Note("Couldn’t verify installed apps. Reopen to retry.")
                    Button({ editor = "" }) { Text("Add window") }
                }
                items(config.windows,key = { "slot/${it.id}" }) { slot ->
                    Panel(slot.label) {
                        Text("${minuteText(slot.startMinute)} – ${minuteText(slot.endMinute)}")
                        Note(days.filterIndexed { i,_ -> (slot.daysOfWeekMask and (1 shl i)) != 0 }.joinToString(" ") +
                            " · ${slot.packages.size} apps")
                        val eligible = state.eligibility.effective(listOf(slot.copy(enabled = true))).singleOrNull()
                        if (eligible == null) Note("No eligible apps or days. This window is inactive.")
                        else if (eligible.packages.size < slot.packages.size) Note("${eligible.packages.size} eligible apps")
                        Toggle("Enabled",slot.enabled,!locked || !slot.enabled) { checked ->
                            targetId = slot.id
                            action = if (checked) "Enable" else "Disable"
                        }
                        Choices {
                            OutlinedButton({ editor = slot.id }) { Text(if (locked) "Add apps" else "Edit") }
                            TextButton({ targetId = slot.id; action = "Remove" },
                                enabled = !locked) { Text("Remove") }
                        }
                    }
                }
            }
            else -> item("planner") {
                if (apps == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                else Planner(config,apps,now.local.toLocalDate())
            }
        }
    }
    if (action.isNotEmpty()) {
        val target = config.windows.find { it.id == targetId }
        if (target != null) Sheet("$action schedule?",{ action = "" }) {
            Text("${target.label} · ${minuteText(target.startMinute)} – ${minuteText(target.endMinute)}")
            if (action == "Enable") ProtectionRequirements(config,audit)
            else Note(if (action == "Remove") "This window will be deleted." else "These apps will no longer be blocked by this window.")
            Button({
                val change = action
                action = ""
                repo.settings { s -> s.copy(windows = s.windows.mapNotNull { slot ->
                    when {
                        slot != target -> slot
                        change == "Remove" -> null
                        else -> slot.copy(enabled = change == "Enable")
                    }
                }) }
            },Modifier.fillMaxWidth(),enabled = if (action == "Enable") config.master && audit.lockReady else !locked) {
                Text("$action schedule")
            }
            TextButton({ action = "" }) { Text("Cancel") }
        }
    }
    editor?.let { id ->
        val slot = config.windows.find { it.id == id }
        Sheet(if (slot == null) "New window" else slot.label,{ editor = null }) {
            if (apps == null) LinearProgressIndicator(Modifier.fillMaxWidth())
            else WindowEditor(slot,apps,locked && slot != null,config,audit,state.eligibility) { change ->
                repo.settings { s -> s.copy(windows = s.windows.filterNot { it.id == id } + change) }
                editor = null
            }
        }
    }
}

@Composable
private fun SessionForm(config: SettingsData, audit: PermissionAudit) {
    val repo = LocalContext.current.repo
    var goal by rememberSaveable { mutableStateOf("") }
    var work by rememberSaveable(config.work) { mutableStateOf(config.work.toString()) }
    var rest by rememberSaveable(config.rest) { mutableStateOf(config.rest.toString()) }
    val minutes = work.toIntOrNull() ?: 0
    val pause = rest.toIntOrNull() ?: -1
    val valid = minutes in 1..180 && pause in 0..45
    Panel("Focus timer","A locked session prevents early stops and protects existing rules. Choose zero break minutes to skip breaks. Only completed focus sessions earn minutes.") {
        Field("Session goal",goal,80) { goal = it }
        MinutePresets(minutes) { work = it.toString() }
        Field("Focus minutes",work,3,true) { work = it }
        Field("Break minutes",rest,2,true) { rest = it }
        if (!valid) Note("Choose 1–180 focus minutes and 0–45 break minutes.")
        Toggle("Start breaks automatically",config.autoBreak && pause > 0,pause > 0) { on -> repo.settings { it.copy(autoBreak = on) } }
        Toggle("Lock until complete",config.lockWork) { on -> repo.settings { it.copy(lockWork = on) } }
        if (config.lockWork && audit.admin) StatusLabel("Device admin active",true)
        Toggle("Midpoint check-in",config.checkIn) { on -> repo.settings { it.copy(checkIn = on) } }
        Text("Subject",style = type.titleMedium)
        Choices { config.subjects.forEach { name ->
            Option(name,config.subject == name) { repo.settings { it.copy(subject = name) } }
        } }
        StartWork("Start focus",config,audit,minutes,valid) {
            repo.beginProtected { s,t ->
                if (s.runtime.session != null) s else s.copy(settings = s.settings.copy(work = minutes,rest = pause,
                    autoBreak = pause > 0 && s.settings.autoBreak)).start(t,goal)
            }
        }
    }
}

private val days = listOf("Mon","Tue","Wed","Thu","Fri","Sat","Sun")
private fun minuteText(value: Int) = "%02d:%02d".format(java.util.Locale.ROOT,value/60,value%60)
internal fun parseMinute(value: String): Int? {
    if (value.length != 4 && (value.length != 5 || value[2] != ':')) return null
    val digits = value.replace(":","")
    if (digits.length != 4 || !digits.all(Char::isDigit)) return null
    val hour = digits.take(2).toInt()
    val minute = digits.takeLast(2).toInt()
    return (hour*60+minute).takeIf { hour < 24 && minute < 60 }
}

@Composable
private fun WindowEditor(slot: StudyScheduleSlot?, apps: List<AppEntry>, fixed: Boolean, config: SettingsData, audit: PermissionAudit, eligibility: ScheduleEligibility, save: (StudyScheduleSlot) -> Unit) {
    var label by rememberSaveable { mutableStateOf(slot?.label ?: "Study hours") }
    var start by rememberSaveable { mutableStateOf(minuteText(slot?.startMinute ?: 540)) }
    var end by rememberSaveable { mutableStateOf(minuteText(slot?.endMinute ?: 600)) }
    var mask by rememberSaveable { mutableIntStateOf(slot?.daysOfWeekMask ?: 127) }
    var packages by rememberSaveable { mutableStateOf<List<String>>(slot?.packages.orEmpty().toList()) }
    if (!fixed) {
        Field("Window name",label,80) { label = it }
        Field("Start · HH:mm",start,5) { start = it }
        Field("End · HH:mm",end,5) { end = it }
        Choices { days.forEachIndexed { index, name ->
            val bit = 1 shl index
            Option(name,mask and bit != 0) { mask = mask xor bit }
        } }
    }
    val from = parseMinute(start)
    val to = parseMinute(end)
    if (from != null && from == to) Note("Full selected days")
    AppChooser(apps,packages.toSet(),if (fixed) slot?.packages.orEmpty() else emptySet()) { packages = it.toList() }
    val valid = from != null && to != null && label.isNotBlank() && mask > 0 && packages.isNotEmpty()
    if (!valid) Note("Enter valid times and choose at least one day and app.")
    val enabling = slot == null
    if (enabling) ProtectionRequirements(config,audit)
    val ready = valid && (!enabling || config.master && audit.lockReady)
    var confirm by rememberSaveable { mutableStateOf(false) }
    Button({ confirm = true },Modifier.fillMaxWidth(),enabled = ready) { Text("Review window") }
    if (confirm && ready) {
        val pending = StudyScheduleSlot(slot?.id ?: UUID.randomUUID().toString(),label.trim(),slot?.enabled ?: true,
            requireNotNull(from),requireNotNull(to),mask,packages.toSet())
        val continuous = remember(pending,config.windows,eligibility) {
            ScheduleSlotEvaluator.continuous(eligibility.effective(config.windows.filterNot { it.id == pending.id } + pending))
        }
        val warning = when {
            !pending.enabled -> "This window will stay disabled."
            continuous -> "Your windows cover the full week. To suspend them, use Recover schedules in Settings and wait 15 minutes plus any remaining locks."
            else -> "Rules lock during these hours. You can request schedule recovery in Settings."
        }
        ConfirmAction("Save study hours?","${pending.label} · $start – $end · ${packages.size} apps\n\n$warning",
            "Save window",{ confirm = false }) { save(pending) }
    }
}

@Composable
private fun AppChooser(apps: List<AppEntry>, selected: Set<String>, fixed: Set<String> = emptySet(), change: (Set<String>) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    Field("Search apps · ${selected.size} selected",query,80) { query = it }
    val list = remember(apps,query) { apps.filter { it.label.contains(query,true) }.sortedByDescending { it.packageName in selected } }
    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 260.dp)) {
        items(list,key = { it.packageName }) { app ->
            val pkg = app.packageName
            Toggle(app.label,pkg in selected,pkg !in fixed) { change(if (it) selected + pkg else selected - pkg) }
        }
    }
}

@Composable
private fun Planner(config: SettingsData, apps: List<AppEntry>, today: LocalDate) {
    val context = LocalContext.current
    val repo = context.repo
    var title by rememberSaveable { mutableStateOf("") }
    var date by rememberSaveable { mutableStateOf("") }
    var subject by rememberSaveable { mutableStateOf("") }
    val target = runCatching { LocalDate.parse(date) }.getOrNull()
    Column(verticalArrangement = stack) {
        Panel("Study shortcuts") {
            val shortcuts = config.profile.studyToolboxPackages
            Choices {
                apps.filter { it.packageName in shortcuts }.forEach { app ->
                    OutlinedButton({
                        runCatching { context.startActivity(requireNotNull(context.packageManager.getLaunchIntentForPackage(app.packageName))) }
                            .onFailure { repo.error.value = "App is unavailable." }
                    }) { Text(app.label) }
                }
            }
            AppChooser(apps,shortcuts) { selected ->
                repo.settings { it.copy(profile = it.profile.copy(studyToolboxPackages = selected)) }
            }
        }
        Panel("Subjects") {
            Field("New subject",subject,80) { subject = it }
            OutlinedButton({
                val name = subject.trim()
                repo.settings { it.copy(subjects = (it.subjects + name).distinct(),subject = name) }
                subject = ""
            },enabled = subject.isNotBlank()) { Text("Add subject") }
            config.subjects.forEach { name ->
                var remove by rememberSaveable(name) { mutableStateOf(false) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(name,Modifier.weight(1f))
                    TextButton({ remove = true }, enabled = config.subjects.size > 1) { Text("Remove") }
                }
                if (remove) ConfirmAction("Remove subject?","Remove $name from your planner? Past sessions stay in Insights.",
                    "Remove",{ remove = false },true) {
                    repo.settings { s ->
                        val remaining = s.subjects - name
                        if (remaining.isEmpty()) s else s.copy(subjects = remaining,subject = if (s.subject == name) remaining.first() else s.subject)
                    }
                }
            }
        }
        Panel("Exams") {
            config.exams.sortedBy { it.targetEpochDay }.forEach { exam ->
                Text(exam.title,style = type.titleMedium)
                Note("${exam.daysRemaining(today)} days · ${LocalDate.ofEpochDay(exam.targetEpochDay)}")
                var remove by rememberSaveable(exam.id) { mutableStateOf(false) }
                TextButton({ remove = true }) { Text("Remove") }
                if (remove) ConfirmAction("Remove exam?","Delete the countdown for ${exam.title}?",
                    "Remove",{ remove = false },true) { repo.settings { it.copy(exams = it.exams - exam) } }
            }
            Field("Exam name",title,80) { title = it }
            Field("Date · YYYY-MM-DD",date,10) { date = it }
            Button({
                val exam = ExamCountdown(UUID.randomUUID().toString(),title.trim(),requireNotNull(target).toEpochDay())
                repo.settings { it.copy(exams = it.exams + exam) }
                title = ""
                date = ""
            },enabled = target != null && !target.isBefore(today) && title.isNotBlank()) { Text("Add exam") }
        }
    }
}
