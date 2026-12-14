package com.focusguard.app

import android.Manifest
import android.app.DatePickerDialog
import android.os.Build
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.UUID

@Composable
fun StudyOsTab(
    isLocked: Boolean,
    pomoRemainingMs: Long,
    onPomodoroChanged: () -> Unit,
    requestConfirmation: ConfirmationRequester,
    onShowHelp: (AssistantTopic) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var scheduleEnabled by remember { mutableStateOf(FocusPrefs.isScheduleEnabled(context)) }
    var startMin by remember { mutableIntStateOf(FocusPrefs.getScheduleStartMinutes(context)) }
    var endMin by remember { mutableIntStateOf(FocusPrefs.getScheduleEndMinutes(context)) }
    var clockTick by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var pendingTimeChange by remember { mutableStateOf<PendingScheduleTimeChange?>(null) }
    var notificationReadiness by remember { mutableStateOf(FocusNotifier.readiness(context)) }
    var showNotificationRationale by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { notificationReadiness = FocusNotifier.readiness(context) }

    val askForFocusAlerts = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !notificationReadiness.permissionGranted
        ) {
            showNotificationRationale = true
        }
    }

    // Multi-slot & Student planner state
    var scheduleSlots by remember { mutableStateOf(StudentPlannerStore.getScheduleSlots(context)) }
    var primaryMask by remember {
        mutableIntStateOf(
            scheduleSlots.firstOrNull { it.id == "primary" }?.daysOfWeekMask
                ?: StudyScheduleSlot.ALL_DAYS_MASK
        )
    }
    var scheduledPackages by remember { mutableStateOf(FocusPrefs.getScheduledPackages(context)) }
    var scheduleSearch by remember { mutableStateOf("") }
    var showScheduleApps by remember { mutableStateOf(false) }
    var scheduleApps by remember { mutableStateOf(LaunchableAppInventory.cachedApps()) }
    var appInventoryFailed by remember { mutableStateOf(false) }
    var appInventoryRetry by remember { mutableIntStateOf(0) }

    var subjects by remember { mutableStateOf(StudentPlannerStore.getSubjects(context)) }
    var selectedSubject by remember { mutableStateOf(StudentPlannerStore.getSelectedSubject(context)) }
    var showAddSubjectDialog by remember { mutableStateOf(false) }
    var newSubjectInput by remember { mutableStateOf("") }

    var pomoCycle by remember { mutableStateOf(StudentPlannerStore.getPomodoroCycle(context)) }
    var selectedPomoMins by remember { mutableIntStateOf(pomoCycle.workMinutes) }
    var selectedBreakMins by remember { mutableIntStateOf(pomoCycle.breakMinutes) }
    var autoStartBreak by remember { mutableStateOf(pomoCycle.autoStartBreak) }
    var lockDuringPomo by remember { mutableStateOf(FocusPrefs.isPomodoroLockEnabled(context)) }

    var exams by remember { mutableStateOf(StudentPlannerStore.getExams(context)) }
    var showAddExamDialog by remember { mutableStateOf(false) }
    var newExamTitle by remember { mutableStateOf("") }
    var newExamDate by remember { mutableStateOf(LocalDate.now().plusDays(14)) }

    var showAddSlotDialog by remember { mutableStateOf(false) }
    var newSlotLabel by remember { mutableStateOf("Evening Revision") }
    var newSlotStartMin by remember { mutableIntStateOf(18 * 60) }
    var newSlotEndMin by remember { mutableIntStateOf(21 * 60) }
    var newSlotMask by remember { mutableIntStateOf(StudyScheduleSlot.WEEKDAYS_MASK) }

    LaunchedEffect(appInventoryRetry) {
        if (scheduleApps == null) {
            appInventoryFailed = false
            try {
                scheduleApps = LaunchableAppInventory.load(context)
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                appInventoryFailed = true
            }
        }
    }

    val filteredScheduleApps = remember(scheduleApps, scheduleSearch, scheduledPackages) {
        val availableApps = scheduleApps.orEmpty()
        val matching = if (scheduleSearch.isBlank()) {
            availableApps
        } else {
            availableApps.filter {
                it.label.contains(scheduleSearch, ignoreCase = true) ||
                    it.packageName.contains(scheduleSearch, ignoreCase = true)
            }
        }
        matching.sortedWith(
            compareBy<AppEntry> { it.packageName !in scheduledPackages }
                .thenBy { it.label.lowercase() }
        )
    }

    val todayMins = remember(pomoRemainingMs, clockTick) { FocusPrefs.getTodayFocusedMinutes(context) }
    val todaySessions = remember(pomoRemainingMs, clockTick) { FocusPrefs.getTodaySessions(context) }

    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                clockTick = System.currentTimeMillis()
                notificationReadiness = FocusNotifier.readiness(context)
                scheduleSlots = StudentPlannerStore.getScheduleSlots(context)
                delay(15_000L)
            }
        }
    }

    val scheduleActive = remember(scheduleEnabled, startMin, endMin, scheduledPackages, scheduleSlots, clockTick) {
        FocusPrefs.isStudyWindowCurrentlyActive(context)
    }

    val independentlyLocked = FocusPrefs.isStrictLockActive(context) ||
        FocusPrefs.isPomodoroLockCurrentlyActive(context)

    fun changeScheduleMembership(app: AppEntry, selected: Boolean) {
        if (!selected && (scheduleActive || independentlyLocked)) return

        val updated = scheduledPackages.toMutableSet().apply {
            if (selected) add(app.packageName) else remove(app.packageName)
        }
        val pendingChange = PendingScheduleMembershipChange(
            nextPackages = updated,
            persist = { packages ->
                FocusPrefs.setScheduledPackages(context, packages)
                scheduledPackages = FocusPrefs.getScheduledPackages(context)
                scheduleSlots = StudentPlannerStore.getScheduleSlots(context)
            },
            reevaluateForeground = {
                FocusAccessibilityService.requestScopeAndWindowRefresh(context)
            }
        )
        val apply = { pendingChange.confirm() }
        if (scheduleActive && selected) {
            requestConfirmation(
                "Add ${app.label} to active study hours?",
                "${app.label} will stay blocked right away until today's study hours end.",
                "Add app",
                apply
            )
        } else {
            apply()
        }
    }

    val exactAlarmsAvailable = ScheduleCoordinator.canScheduleExact(context)
    val use24h = DateFormat.is24HourFormat(context)

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isCompact = maxWidth < 380.dp
        val sectionGap = if (isCompact) 10.dp else 12.dp
        val iconSize = if (isCompact) 32.dp else 36.dp

        // Single unified LazyColumn (no nested LazyColumn scroll hijacking!)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(sectionGap),
            contentPadding = PaddingValues(bottom = 18.dp)
        ) {
            // 1. Focus Timer Card (Subject-Tagged + Work/Break Cycle)
            item(key = "pomo-section") {
                SectionPanel {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
                            Text(
                                text = "Focus Timer",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Today: ${todayMins}m focused ($todaySessions sessions)",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFeatureSettings = "tnum"
                                ),
                                color = AccentCyan,
                                maxLines = 1
                            )
                        }
                        AssistantTipButton(
                            contentDesc = "Help with Focus Timer",
                            onClick = { onShowHelp(AssistantTopic.STUDY_TIMER) }
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    if (pomoRemainingMs > 0L) {
                        val activePlannedMins = FocusPrefs.getPomodoroPlannedMinutes(context)
                        val activePhase = FocusPrefs.getPomodoroPhase(context)
                        val activeSubj = FocusPrefs.getPomodoroSubject(context)
                        val isBreak = activePhase == FocusPrefs.POMO_PHASE_BREAK
                        val totalPlannedMs = (activePlannedMins.coerceAtLeast(1) * 60_000L).toFloat()
                        val progress = (pomoRemainingMs.toFloat() / totalPlannedMs).coerceIn(0.02f, 1f)
                        val subtitle = when {
                            isBreak -> "Break Time"
                            activeSubj.isNotBlank() && lockDuringPomo -> "$activeSubj · Locked"
                            activeSubj.isNotBlank() -> activeSubj
                            lockDuringPomo -> "Distractions locked"
                            else -> "Session running"
                        }
                        StudyTimerRing(
                            progress = progress,
                            remainingText = formatDuration(pomoRemainingMs),
                            subtitleText = subtitle
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        if (!lockDuringPomo || isBreak) {
                            OutlinedButton(
                                onClick = {
                                    FocusPrefs.stopPomodoro(context)
                                    FocusNotifier.cancelPomodoroOngoing(context)
                                    onPomodoroChanged()
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) { Text(if (isBreak) "End Break Early" else "End Timer Early") }
                        } else {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Blocked apps and settings stay locked until this session finishes.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    } else {
                        Text(
                            text = "Study Subject / Task",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextMuted
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            subjects.forEach { subj ->
                                FilterChip(
                                    selected = selectedSubject == subj,
                                    onClick = {
                                        selectedSubject = subj
                                        StudentPlannerStore.setSelectedSubject(context, subj)
                                    },
                                    label = { Text(subj, fontSize = 12.sp) }
                                )
                            }
                            FilterChip(
                                selected = false,
                                onClick = { showAddSubjectDialog = true },
                                label = { Text("+ Subject", fontSize = 12.sp) }
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(if (isCompact) 6.dp else 8.dp)
                        ) {
                            listOf(
                                Triple(25, 5, "25m/5m\nSprint"),
                                Triple(50, 10, "50m/10m\nDeep"),
                                Triple(90, 15, "90m/15m\nExam")
                            ).forEach { (work, brk, label) ->
                                val active = selectedPomoMins == work
                                val selectCycle = {
                                    selectedPomoMins = work
                                    selectedBreakMins = brk
                                    pomoCycle = PomodoroCycleConfig(work, brk, autoStartBreak)
                                    StudentPlannerStore.savePomodoroCycle(context, pomoCycle)
                                }
                                if (active) {
                                    Button(
                                        onClick = selectCycle,
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                                        modifier = Modifier.weight(1f).heightIn(min = 52.dp)
                                    ) {
                                        Text(
                                            label,
                                            fontSize = 11.5.sp,
                                            lineHeight = 14.sp,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                } else {
                                    OutlinedButton(
                                        onClick = selectCycle,
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                                        modifier = Modifier.weight(1f).heightIn(min = 52.dp)
                                    ) {
                                        Text(
                                            label,
                                            fontSize = 11.5.sp,
                                            lineHeight = 14.sp,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Auto-start ${selectedBreakMins}m break after session",
                                modifier = Modifier.weight(1f).padding(end = 8.dp),
                                style = MaterialTheme.typography.bodySmall,
                                color = TextMuted
                            )
                            Switch(
                                checked = autoStartBreak,
                                onCheckedChange = {
                                    autoStartBreak = it
                                    pomoCycle = PomodoroCycleConfig(selectedPomoMins, selectedBreakMins, it)
                                    StudentPlannerStore.savePomodoroCycle(context, pomoCycle)
                                }
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Keep distractions locked until timer ends",
                                modifier = Modifier.weight(1f).padding(end = 8.dp),
                                style = MaterialTheme.typography.bodySmall,
                                color = TextMuted
                            )
                            Switch(
                                checked = lockDuringPomo,
                                onCheckedChange = {
                                    val apply = {
                                        lockDuringPomo = it
                                        FocusPrefs.setPomodoroLockEnabled(context, it)
                                    }
                                    if (it && !lockDuringPomo) {
                                        requestConfirmation(
                                            "Lock distractions during study?",
                                            "Your blocked apps and FocusGuard settings cannot be paused until the timer reaches zero.",
                                            "Enable lock",
                                            apply
                                        )
                                    } else {
                                        apply()
                                    }
                                }
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        Button(
                            onClick = {
                                val startSession = {
                                    FocusPrefs.startPomodoro(
                                        context = context,
                                        minutes = selectedPomoMins,
                                        phase = FocusPrefs.POMO_PHASE_FOCUS,
                                        subject = selectedSubject
                                    )
                                    FocusNotifier.updatePomodoroOngoing(
                                        context = context,
                                        remainingMs = selectedPomoMins * 60_000L,
                                        subject = selectedSubject,
                                        isBreak = false
                                    )
                                    askForFocusAlerts()
                                    onPomodoroChanged()
                                }
                                if (lockDuringPomo) {
                                    requestConfirmation(
                                        "Start ${selectedPomoMins}m $selectedSubject?",
                                        "Your blocked apps will stay off limits for $selectedPomoMins minutes.",
                                        "Start Focus",
                                        startSession
                                    )
                                } else {
                                    startSession()
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Text(
                                text = "Start ${selectedPomoMins}m · $selectedSubject",
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // 2. Exam & Deadline Countdowns Card
            item(key = "exam-countdowns") {
                SectionPanel {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Exam & Goal Countdowns",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Shown on your blocked-app screen to keep your eyes on the deadline.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextMuted
                            )
                        }
                        OutlinedButton(
                            onClick = { showAddExamDialog = true },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) { Text("+ Add", fontSize = 12.sp) }
                    }
                    if (exams.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            exams.forEach { exam ->
                                val days = exam.daysRemaining()
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = ElevatedBg,
                                    border = BorderStroke(0.75.dp, HairlineBorder),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(exam.title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                                            Text(
                                                text = when {
                                                    days > 0L -> "$days day(s) remaining"
                                                    days == 0L -> "Today is the day!"
                                                    else -> "Completed (${-days}d ago)"
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (days in 0..7) AccentAmber else AccentCyan
                                            )
                                        }
                                        TextButton(
                                            onClick = {
                                                exams = StudentPlannerStore.removeExam(context, exam.id)
                                            }
                                        ) { Text("Remove", fontSize = 12.sp) }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. Daily Study Hours Card (Primary + Extra Weekday/Multi-Slot Blocks)
            item(key = "schedule-section") {
                SectionPanel {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
                            Text(
                                text = "Daily Study Hours",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Automatically locks chosen apps during your study blocks",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextMuted
                            )
                        }
                        AssistantTipButton(
                            contentDesc = "Help with Daily Study Hours",
                            onClick = { onShowHelp(AssistantTopic.DAILY_STUDY_HOURS) }
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Switch(
                            checked = scheduleEnabled,
                            enabled = !isLocked || !scheduleEnabled,
                            onCheckedChange = { enabled ->
                                if (!enabled && isLocked) return@Switch
                                val apply = {
                                    scheduleEnabled = enabled
                                    FocusPrefs.setScheduleEnabled(context, enabled)
                                    scheduleSlots = StudentPlannerStore.getScheduleSlots(context)
                                    if (enabled) askForFocusAlerts()
                                }
                                if (enabled && !scheduleEnabled) {
                                    requestConfirmation(
                                        "Turn on Daily Study Hours?",
                                        if (scheduledPackages.isEmpty()) {
                                            "Daily Study Hours will be armed. Remember to select at least 1 app below so it can guard distractions."
                                        } else {
                                            "${scheduledPackages.size} selected app(s) will be locked from ${formatMinuteOfDay(startMin, use24h)} to ${formatMinuteOfDay(endMin, use24h)}."
                                        },
                                        "Turn on",
                                        apply
                                    )
                                } else {
                                    apply()
                                }
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (scheduleActive) {
                            MaterialTheme.colorScheme.tertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val summaryLabel = if (startMin == endMin) {
                            "All day · ${scheduledPackages.size} app(s) selected"
                        } else {
                            "${formatMinuteOfDay(startMin, use24h)} – ${formatMinuteOfDay(endMin, use24h)} · ${scheduledPackages.size} app(s)"
                        }
                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
                            Text(
                                text = if (scheduleActive) "ACTIVE NOW · $summaryLabel" else "Primary: $summaryLabel",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = if (scheduleActive) {
                                    MaterialTheme.colorScheme.onTertiaryContainer
                                } else {
                                    TextPrimary
                                }
                            )
                            Text(
                                text = when {
                                    scheduleEnabled && scheduledPackages.isEmpty() ->
                                        "Select at least 1 app below so this study block can guard distractions."
                                    scheduleActive ->
                                        "Selected apps are locked until ${formatMinuteOfDay(endMin, use24h)}."
                                    scheduleEnabled ->
                                        "Apps stay open outside your study hours."
                                    else ->
                                        "Turn the switch above ON when ready."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (scheduleActive) {
                                    MaterialTheme.colorScheme.onTertiaryContainer
                                } else {
                                    TextMuted
                                }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Weekday mask selector for Primary Study Hours
                    WeekdayMaskRow(
                        mask = primaryMask,
                        enabled = !isLocked,
                        onMaskChanged = { nextMask ->
                            primaryMask = nextMask
                            val existing = scheduleSlots.firstOrNull { it.id == "primary" }
                            val updated = (existing ?: StudyScheduleSlot(
                                id = "primary",
                                label = "Primary Study Hours",
                                enabled = scheduleEnabled,
                                startMinute = startMin,
                                endMinute = endMin,
                                daysOfWeekMask = nextMask,
                                packages = scheduledPackages
                            )).copy(daysOfWeekMask = nextMask)
                            scheduleSlots = StudentPlannerStore.upsertSlot(context, updated)
                        }
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    TimeAdjustRow(
                        label = "Start Time",
                        minutesFromMidnight = startMin,
                        enabled = !isLocked,
                        onAdjust = { delta ->
                            FocusPrefs.adjustScheduleMinutes(context, isStart = true, deltaMinutes = delta)
                            startMin = FocusPrefs.getScheduleStartMinutes(context)
                        },
                        onTimeSelected = { minute ->
                            pendingTimeChange = PendingScheduleTimeChange(
                                isStart = true,
                                proposedMinutes = minute
                            ) { isStart, value ->
                                FocusPrefs.setScheduleTimeMinutes(context, isStart = isStart, minutes = value)
                                startMin = FocusPrefs.getScheduleStartMinutes(context)
                            }
                        }
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    TimeAdjustRow(
                        label = "End Time",
                        minutesFromMidnight = endMin,
                        enabled = !isLocked,
                        onAdjust = { delta ->
                            FocusPrefs.adjustScheduleMinutes(context, isStart = false, deltaMinutes = delta)
                            endMin = FocusPrefs.getScheduleEndMinutes(context)
                        },
                        onTimeSelected = { minute ->
                            pendingTimeChange = PendingScheduleTimeChange(
                                isStart = false,
                                proposedMinutes = minute
                            ) { isStart, value ->
                                FocusPrefs.setScheduleTimeMinutes(context, isStart = isStart, minutes = value)
                                endMin = FocusPrefs.getScheduleEndMinutes(context)
                            }
                        }
                    )

                    // Extra Study Slots
                    val extraSlots = scheduleSlots.filter { it.id != "primary" }
                    if (extraSlots.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        HorizontalDivider(thickness = 0.5.dp, color = HairlineBorder)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Extra Study Blocks",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        extraSlots.forEach { slot ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = ElevatedBg,
                                border = BorderStroke(0.75.dp, HairlineBorder),
                                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(slot.label, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                                        Text(
                                            text = "${formatMinuteOfDay(slot.startMinute, use24h)} – ${formatMinuteOfDay(slot.endMinute, use24h)} · ${slot.packages.size} apps",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextMuted
                                        )
                                    }
                                    if (!isLocked) {
                                        TextButton(onClick = {
                                            scheduleSlots = StudentPlannerStore.removeSlot(context, slot.id)
                                        }) { Text("Delete", fontSize = 12.sp) }
                                    }
                                    Switch(
                                        checked = slot.enabled,
                                        enabled = !isLocked || !slot.enabled,
                                        onCheckedChange = { on ->
                                            scheduleSlots = StudentPlannerStore.upsertSlot(
                                                context,
                                                slot.copy(enabled = on)
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { showAddSlotDialog = true },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp)
                    ) { Text("+ Add Extra Study Block (uses same guarded apps)") }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Apps locked during Study Hours (${scheduledPackages.size} selected)",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Unlock automatically when study hours end.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextMuted
                            )
                        }
                        OutlinedButton(
                            onClick = { showScheduleApps = !showScheduleApps },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(if (showScheduleApps) "Hide" else "Select Apps", fontSize = 12.sp)
                        }
                    }

                    if (showScheduleApps) {
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = scheduleSearch,
                            onValueChange = { scheduleSearch = it },
                            label = { Text("Search apps for study schedule") },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // Flattened app rows in outer LazyColumn when expanded (eliminates nested LazyColumn!)
            if (showScheduleApps) {
                if (scheduleApps == null && appInventoryFailed) {
                    item(key = "app-inventory-error") {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("Could not load installed apps.", color = TextMuted)
                            TextButton(onClick = { appInventoryRetry++ }) { Text("Try again") }
                        }
                    }
                } else if (scheduleApps == null) {
                    item(key = "app-inventory-loading") {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(18.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text("Loading your apps…", color = TextMuted)
                        }
                    }
                } else if (filteredScheduleApps.isEmpty()) {
                    item(key = "app-inventory-empty") { EmptyAppResults(scheduleSearch) }
                } else {
                    items(filteredScheduleApps, key = { "sched_${it.packageName}" }) { app ->
                        val selected = app.packageName in scheduledPackages
                        val isExemptBanking = BuiltInCompatibilityPackages.contains(app.packageName)
                        val canToggleApp = !isExemptBanking && (!selected || (!scheduleActive && !independentlyLocked))
                        val rowShape = RoundedCornerShape(10.dp)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(rowShape)
                                .background(
                                    if (selected) {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.38f)
                                    } else {
                                        PanelBg
                                    }
                                )
                                .border(
                                    1.dp,
                                    if (selected) {
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                                    } else {
                                        HairlineBorder.copy(alpha = 0.45f)
                                    },
                                    rowShape
                                )
                                .clickable(enabled = canToggleApp) {
                                    changeScheduleMembership(app, selected = !selected)
                                }
                                .defaultMinSize(minHeight = if (isCompact) 52.dp else 56.dp)
                                .padding(horizontal = if (isCompact) 6.dp else 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AppIconBadge(
                                packageName = app.packageName,
                                appLabel = app.label,
                                size = iconSize
                            )
                            Spacer(modifier = Modifier.width(if (isCompact) 6.dp else 8.dp))
                            Checkbox(
                                checked = selected,
                                enabled = canToggleApp,
                                onCheckedChange = { checked ->
                                    if (canToggleApp) changeScheduleMembership(app, checked)
                                }
                            )
                            Column(modifier = Modifier.weight(1f).padding(start = 2.dp)) {
                                Text(
                                    text = app.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = when {
                                        isExemptBanking -> "Banking / railway app (exempt)"
                                        selected && scheduleActive -> "Locked right now"
                                        selected -> "Guarded during study hours"
                                        else -> "Tap to include"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) MaterialTheme.colorScheme.primary else TextMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // 4. Schedule Readiness & Comic Nudges Cards
            item(key = "schedule-readiness") {
                SectionPanel {
                    StatusLine("Exact study timing", exactAlarmsAvailable)
                    if (!exactAlarmsAvailable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        TextButton(
                            onClick = { SystemGuardIntents.openExactAlarmSettings(context) }
                        ) { Text("Allow exact study timers") }
                    }
                    StatusLine("Study schedule alerts", notificationReadiness.scheduleAlertsAvailable)
                    StatusLine("Blocked app alerts", notificationReadiness.appBlockAlertsAvailable)
                    StatusLine("Focus reminder nudges", notificationReadiness.nudgeAlertsAvailable)

                    if (!notificationReadiness.permissionGranted &&
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                    ) {
                        TextButton(onClick = { showNotificationRationale = true }) {
                            Text("Allow focus alerts")
                        }
                    }
                    if (!notificationReadiness.appEnabled ||
                        !notificationReadiness.scheduleChannelEnabled ||
                        !notificationReadiness.blockChannelEnabled ||
                        !notificationReadiness.nudgeChannelEnabled
                    ) {
                        TextButton(
                            onClick = { SystemGuardIntents.openNotificationSettings(context) }
                        ) { Text("Open notification settings") }
                    }
                }
            }

            item(key = "comic-nudges-section") {
                var comicNudges by remember {
                    mutableStateOf(FocusPrefs.isComicNudgesEnabled(context))
                }
                SectionPanel {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = "Friendly Focus Reminders",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Sends a funny reminder if you scroll 12–20 minutes on distracting apps (usage tracking always stays ON)",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextMuted
                            )
                        }
                        Switch(
                            checked = comicNudges,
                            onCheckedChange = {
                                comicNudges = it
                                FocusPrefs.setComicNudgesEnabled(context, it)
                                if (it) askForFocusAlerts()
                            }
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { FocusNotifier.sendComicSessionNudge(context, 15) },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Text("Send Test Reminder", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        if (showNotificationRationale) {
            ResponsivePromptDialog(
                title = "Allow focus alerts?",
                message = "FocusGuard can notify you when your Daily Study Hours or Focus Timers finish and when an app is blocked.",
                confirmLabel = "Allow",
                dismissLabel = "Not now",
                onDismiss = { showNotificationRationale = false },
                onConfirm = {
                    showNotificationRationale = false
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        FocusPrefs.markNotificationPermissionAsked(context)
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            )
        }

        if (showAddSubjectDialog) {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { showAddSubjectDialog = false },
                title = { Text("Add Study Subject") },
                text = {
                    OutlinedTextField(
                        value = newSubjectInput,
                        onValueChange = { newSubjectInput = it.take(28) },
                        label = { Text("e.g., Physics, DSA, Polity") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                confirmButton = {
                    Button(onClick = {
                        val updated = StudentPlannerStore.addSubject(context, newSubjectInput)
                        subjects = updated
                        if (newSubjectInput.isNotBlank()) {
                            selectedSubject = newSubjectInput.trim()
                            StudentPlannerStore.setSelectedSubject(context, selectedSubject)
                        }
                        newSubjectInput = ""
                        showAddSubjectDialog = false
                    }) { Text("Add") }
                },
                dismissButton = {
                    TextButton(onClick = { showAddSubjectDialog = false }) { Text("Cancel") }
                }
            )
        }

        if (showAddExamDialog) {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { showAddExamDialog = false },
                title = { Text("Add Exam or Deadline") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = newExamTitle,
                            onValueChange = { newExamTitle = it.take(40) },
                            label = { Text("Exam / Goal name (e.g., JEE, Finals)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedButton(
                            onClick = {
                                DatePickerDialog(
                                    context,
                                    { _, y, m, d -> newExamDate = LocalDate.of(y, m + 1, d) },
                                    newExamDate.year,
                                    newExamDate.monthValue - 1,
                                    newExamDate.dayOfMonth
                                ).show()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Target Date: $newExamDate")
                        }
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        if (newExamTitle.isNotBlank()) {
                            exams = StudentPlannerStore.addExam(context, newExamTitle, newExamDate)
                            newExamTitle = ""
                            showAddExamDialog = false
                        }
                    }) { Text("Save") }
                },
                dismissButton = {
                    TextButton(onClick = { showAddExamDialog = false }) { Text("Cancel") }
                }
            )
        }

        if (showAddSlotDialog) {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { showAddSlotDialog = false },
                title = { Text("New Study Block") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = newSlotLabel,
                            onValueChange = { newSlotLabel = it.take(30) },
                            label = { Text("Block name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        WeekdayMaskRow(
                            mask = newSlotMask,
                            enabled = true,
                            onMaskChanged = { newSlotMask = it }
                        )
                        TimeAdjustRow(
                            label = "Start",
                            minutesFromMidnight = newSlotStartMin,
                            enabled = true,
                            onAdjust = { newSlotStartMin = ((newSlotStartMin + it) % 1440 + 1440) % 1440 },
                            onTimeSelected = { newSlotStartMin = it }
                        )
                        TimeAdjustRow(
                            label = "End",
                            minutesFromMidnight = newSlotEndMin,
                            enabled = true,
                            onAdjust = { newSlotEndMin = ((newSlotEndMin + it) % 1440 + 1440) % 1440 },
                            onTimeSelected = { newSlotEndMin = it }
                        )
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        val slot = StudyScheduleSlot(
                            id = UUID.randomUUID().toString(),
                            label = newSlotLabel.ifBlank { "Study Block" },
                            enabled = true,
                            startMinute = newSlotStartMin,
                            endMinute = newSlotEndMin,
                            daysOfWeekMask = newSlotMask,
                            packages = scheduledPackages
                        )
                        scheduleSlots = StudentPlannerStore.upsertSlot(context, slot)
                        showAddSlotDialog = false
                    }) { Text("Save Block") }
                },
                dismissButton = {
                    TextButton(onClick = { showAddSlotDialog = false }) { Text("Cancel") }
                }
            )
        }

        pendingTimeChange?.let { change ->
            val boundaryName = if (change.isStart) "Start" else "End"
            ResponsivePromptDialog(
                title = "Confirm $boundaryName Time",
                message = "Set your Daily Study $boundaryName Time to ${formatMinuteOfDay(change.proposedMinutes, use24h)}?",
                confirmLabel = "Save time",
                onDismiss = {
                    change.cancel()
                    pendingTimeChange = null
                },
                onConfirm = {
                    pendingTimeChange = null
                    change.confirm()
                }
            )
        }
    }
}

@Composable
private fun WeekdayMaskRow(
    mask: Int,
    enabled: Boolean,
    onMaskChanged: (Int) -> Unit
) {
    val days = listOf(
        DayOfWeek.MONDAY to "M",
        DayOfWeek.TUESDAY to "T",
        DayOfWeek.WEDNESDAY to "W",
        DayOfWeek.THURSDAY to "T",
        DayOfWeek.FRIDAY to "F",
        DayOfWeek.SATURDAY to "S",
        DayOfWeek.SUNDAY to "S"
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        days.forEach { (dow, shortLabel) ->
            val bit = 1 shl (dow.value - 1)
            val selected = (mask and bit) != 0
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else HairlineBorder),
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 36.dp)
                    .clickable(enabled = enabled) {
                        val next = if (selected) mask and bit.inv() else mask or bit
                        if (next != 0) onMaskChanged(next)
                    }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = shortLabel,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else TextMuted
                    )
                }
            }
        }
    }
}
