package com.focusguard.app

import android.Manifest
import android.os.Build
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

@Composable
fun StudyOsTab(
    isLocked: Boolean,
    pomoRemainingMs: Long,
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

    var scheduledPackages by remember {
        mutableStateOf(FocusPrefs.getScheduledPackages(context))
    }
    var scheduleSearch by remember { mutableStateOf("") }
    var scheduleApps by remember { mutableStateOf(LaunchableAppInventory.cachedApps()) }
    var appInventoryFailed by remember { mutableStateOf(false) }
    var appInventoryRetry by remember { mutableIntStateOf(0) }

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

    var selectedPomoMins by remember { mutableIntStateOf(50) }
    var lockDuringPomo by remember { mutableStateOf(FocusPrefs.isPomodoroLockEnabled(context)) }
    val todayMins = remember(pomoRemainingMs, clockTick) { FocusPrefs.getTodayFocusedMinutes(context) }
    val todaySessions = remember(pomoRemainingMs, clockTick) { FocusPrefs.getTodaySessions(context) }

    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                clockTick = System.currentTimeMillis()
                notificationReadiness = FocusNotifier.readiness(context)
                delay(15_000L)
            }
        }
    }

    val scheduleActive = remember(scheduleEnabled, startMin, endMin, clockTick) {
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
            },
            reevaluateForeground = {
                FocusAccessibilityService.requestActiveWindowReevaluation()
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
        val listMaxHeight = if (isCompact) 220.dp else 270.dp

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(sectionGap),
            contentPadding = PaddingValues(bottom = 16.dp)
        ) {
            // 1. Focus Timer Card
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
                        val totalPlannedMs = (selectedPomoMins.coerceAtLeast(1) * 60_000L).toFloat()
                        val progress = (pomoRemainingMs.toFloat() / totalPlannedMs).coerceIn(0.02f, 1f)
                        StudyTimerRing(
                            progress = progress,
                            remainingText = formatDuration(pomoRemainingMs),
                            subtitleText = if (lockDuringPomo) "Distractions locked" else "Session running"
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        if (!lockDuringPomo) {
                            OutlinedButton(
                                onClick = { FocusPrefs.stopPomodoro(context) },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) { Text("End Timer Early") }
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
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(if (isCompact) 6.dp else 8.dp)
                        ) {
                            listOf(25 to "25m\nSprint", 50 to "50m\nDeep", 90 to "90m\nExam").forEach { (mins, label) ->
                                val active = selectedPomoMins == mins
                                if (active) {
                                    Button(
                                        onClick = { selectedPomoMins = mins },
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 10.dp),
                                        modifier = Modifier.weight(1f).heightIn(min = 52.dp)
                                    ) {
                                        Text(
                                            label,
                                            fontSize = 12.sp,
                                            lineHeight = 15.sp,
                                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                        )
                                    }
                                } else {
                                    OutlinedButton(
                                        onClick = { selectedPomoMins = mins },
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 10.dp),
                                        modifier = Modifier.weight(1f).heightIn(min = 52.dp)
                                    ) {
                                        Text(
                                            label,
                                            fontSize = 12.sp,
                                            lineHeight = 15.sp,
                                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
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
                                    FocusPrefs.startPomodoro(context, selectedPomoMins)
                                }
                                if (lockDuringPomo) {
                                    requestConfirmation(
                                        "Start $selectedPomoMins-minute locked study?",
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
                                text = "Start $selectedPomoMins-Minute Focus Session",
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // 2. Daily Study Hours Card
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
                                text = "Automatically blocks chosen apps during your study schedule every day",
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
                                    if (enabled) askForFocusAlerts()
                                }
                                if (enabled && !scheduleEnabled) {
                                    requestConfirmation(
                                        "Turn on Daily Study Hours?",
                                        "${scheduledPackages.size} selected app(s) will be locked every day from ${formatMinuteOfDay(startMin, use24h)} to ${formatMinuteOfDay(endMin, use24h)}.",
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

                    // Readable summary chip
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
                            "${formatMinuteOfDay(startMin, use24h)} – ${formatMinuteOfDay(endMin, use24h)} · ${scheduledPackages.size} app(s) selected"
                        }
                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
                            Text(
                                text = if (scheduleActive) "ACTIVE NOW · $summaryLabel" else "Schedule: $summaryLabel",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = if (scheduleActive) {
                                    MaterialTheme.colorScheme.onTertiaryContainer
                                } else {
                                    TextPrimary
                                }
                            )
                            Text(
                                text = if (scheduleActive) {
                                    "Selected apps are locked until ${formatMinuteOfDay(endMin, use24h)}."
                                } else if (scheduleEnabled) {
                                    "Apps stay open outside your study hours."
                                } else {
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

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = "Apps locked during Study Hours (${scheduledPackages.size} selected)",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Selected apps stay at the top and unlock automatically when study hours end.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedTextField(
                        value = scheduleSearch,
                        onValueChange = { scheduleSearch = it },
                        label = { Text("Search apps for study schedule") },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 64.dp, max = listMaxHeight),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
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
                            items(filteredScheduleApps, key = AppEntry::packageName) { app ->
                                val selected = app.packageName in scheduledPackages
                                val canToggleApp = !selected || (!scheduleActive && !independentlyLocked)
                                val rowShape = RoundedCornerShape(10.dp)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(rowShape)
                                        .background(
                                            if (selected) {
                                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.38f)
                                            } else {
                                                Color.Transparent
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

                    Spacer(modifier = Modifier.height(10.dp))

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

            // 3. Friendly Focus Reminders Card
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
                                text = "Sends a funny reminder if you scroll 12–20 minutes on distracting apps",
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
                message = "FocusGuard can notify you when your Daily Study Hours start or end and when an app is blocked.",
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
