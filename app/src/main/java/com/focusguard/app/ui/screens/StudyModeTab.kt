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
fun StudyModeTab(state: FocusState, apps: List<AppEntry>, route: Route, audit: PermissionAudit) {
    var section by rememberSaveable(route) { mutableIntStateOf(if (route == Route.SCHEDULE) 1 else 0) }
    val config = state.settings
    val repo = LocalContext.current.repo
    val now = liveNow()
    val locked = state.locked(now)
    var editor by rememberSaveable { mutableStateOf<String?>(null) }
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
                if (session != null) LiveSession(session,audit.admin) else SessionForm(config,audit.admin)
            }
            1 -> {
                item("schedule") {
                    Heading("Daily Auto-Lock","Choose apps and days separately for each window. Equal times cover the full selected day. An overnight window runs into the next morning. Edit protected hours after they end, or use recovery in Settings.")
                    val next = remember(config.windows,now.wall/60000,now.zone) {
                        ScheduleSlotEvaluator.nextGlobalBoundary(config.windows,now.local.toInstant(),now.zone)
                    }
                    if (next != null) Note("Next change · " + next.at.atZone(now.zone).format(DateTimeFormatter.ofPattern("EEE HH:mm")))
                    if (!config.master) Note("Protection paused")
                    Button({ editor = "" }) { Text("Add window") }
                }
                items(config.windows,key = { "slot/${it.id}" }) { slot ->
                    Panel(slot.label) {
                        Text("${minuteText(slot.startMinute)} – ${minuteText(slot.endMinute)}")
                        Note(days.filterIndexed { i,_ -> (slot.daysOfWeekMask and (1 shl i)) != 0 }.joinToString(" ") +
                            " · ${slot.packages.size} apps")
                        Toggle("Enabled",slot.enabled,!locked || !slot.enabled) { checked ->
                            repo.settings { s -> s.copy(windows = s.windows.map { if (it.id == slot.id) it.copy(enabled = checked) else it }) }
                        }
                        Choices {
                            OutlinedButton({ editor = slot.id }) { Text(if (locked) "Add apps" else "Edit") }
                            TextButton({ repo.settings { s -> s.copy(windows = s.windows.filterNot { it.id == slot.id }) } },
                                enabled = !locked) { Text("Remove") }
                        }
                    }
                }
            }
            else -> item("planner") { Planner(config,apps,now.local.toLocalDate()) }
        }
    }
    editor?.let { id ->
        val slot = config.windows.find { it.id == id }
        Sheet(if (slot == null) "New window" else slot.label,{ editor = null }) {
            WindowEditor(slot,apps,locked && slot != null) { change ->
                repo.settings { s -> s.copy(windows = s.windows.filterNot { it.id == id } + change) }
                editor = null
            }
        }
    }
}

@Composable
private fun SessionForm(config: SettingsData, admin: Boolean) {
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
        if (config.lockWork && admin) StatusLabel("Uninstall protection on",true)
        Toggle("Midpoint check-in",config.checkIn) { on -> repo.settings { it.copy(checkIn = on) } }
        Text("Subject",style = type.titleMedium)
        Choices { config.subjects.forEach { name ->
            Option(name,config.subject == name) { repo.settings { it.copy(subject = name) } }
        } }
        StartWork("Start focus",config.lockWork,admin,valid) {
            repo.update { s,t ->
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
private fun WindowEditor(slot: StudyScheduleSlot?, apps: List<AppEntry>, fixed: Boolean, save: (StudyScheduleSlot) -> Unit) {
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
    Button({ save(StudyScheduleSlot(slot?.id ?: UUID.randomUUID().toString(),label.trim(),slot?.enabled ?: true,
        requireNotNull(from),requireNotNull(to),mask,packages.toSet())) },Modifier.fillMaxWidth(),enabled = valid) {
        Text("Save window")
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
                Toggle(name,true,config.subjects.size > 1) {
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
                TextButton({ repo.settings { it.copy(exams = it.exams - exam) } }) { Text("Remove") }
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
