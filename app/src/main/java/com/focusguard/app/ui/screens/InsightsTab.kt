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

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput

@Composable
private fun ChartStep(previous: Boolean, enabled: Boolean, move: () -> Unit) {
    val tone = if (enabled) colors.onSurface else colors.outlineVariant
    IconButton(onClick = move,enabled = enabled,modifier = Modifier.semantics {
        contentDescription = if (previous) "Previous period" else "Next period"
    }) {
        Canvas(Modifier.size(20.dp)) {
            val span = if (previous) -size.width*.16f else size.width*.16f
            val path = Path().apply {
                moveTo(center.x-span,size.height*.17f)
                lineTo(center.x+span,center.y)
                lineTo(center.x-span,size.height*.83f)
            }
            drawPath(path,tone,style = Stroke(2.dp.toPx(),cap = StrokeCap.Round,join = StrokeJoin.Round))
        }
    }
}

@Composable
private fun PeriodChart(today: LocalDate, values: List<Long>, labels: List<String>, ticks: List<String>,
                        tone: Color, defaultIndex: Int, format: (Long) -> String) {
    var selection by rememberSaveable(today.toEpochDay()) { mutableIntStateOf(-1) }
    val index = selection.takeIf { it in values.indices } ?: defaultIndex
    val peak = values.maxOrNull() ?: 0L
    val grid = colors.outlineVariant
    val detail = labels[index] + " · " + format(values[index])
    if (peak == 0L) {
        Note(if (values.size == 24) "No distraction time recorded." else "No completed sessions in this week.")
        return
    }
    Text("Peak · ${format(peak)}",style = type.labelLarge,color = colors.onSurfaceVariant)
    Canvas(Modifier.fillMaxWidth().height(124.dp)
        .pointerInput(values.size) {
            detectTapGestures { position ->
                selection = (position.x * values.size / size.width).toInt().coerceIn(values.indices)
            }
        }.semantics { contentDescription = "Peak ${format(peak)}. Use previous or next to inspect each period." }) {
        val stride = size.width / values.size
        val width = minOf(stride * .64f, 30.dp.toPx())
        repeat(3) { i ->
            val y = i * size.height / 2
            drawLine(grid, Offset(0f,y),Offset(size.width,y),1.dp.toPx())
        }
        values.forEachIndexed { i,value ->
            val height = (size.height * value / peak).coerceAtLeast(3.dp.toPx())
            val x = stride * (i+.5f) - width/2
            val corner = CornerRadius(minOf(width/2,5.dp.toPx(),height/2))
            val fill = when {
                i == index -> tone
                value == 0L -> grid
                else -> tone.copy(alpha = .47f)
            }
            drawRoundRect(fill,Offset(x,size.height-height),Size(width,height),corner)
        }
    }
    Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.SpaceBetween) {
        ticks.forEach { tick ->
            Text(tick,if (ticks.size == values.size) Modifier.weight(1f) else Modifier,
                color = colors.onSurfaceVariant,style = type.labelMedium,textAlign = TextAlign.Center)
        }
    }
    Row(Modifier.fillMaxWidth().background(colors.surfaceVariant,RoundedCornerShape(16.dp)),
        verticalAlignment = Alignment.CenterVertically) {
        ChartStep(true,index > 0) { selection = index-1 }
        Text(detail,Modifier.weight(1f).padding(vertical = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
            style = type.labelLarge,textAlign = TextAlign.Center)
        ChartStep(false,index < values.lastIndex) { selection = index+1 }
    }
}

@Composable
private fun Provisional(session: Session) {
    val live = session.minutes*60000L - session.timer.remaining(liveNow(true))
    StatusLabel("In progress · ${duration(live)}",true)
}

internal data class UsageRow(val pkg: String, val ms: Long, val attempts: Int)

internal fun rankedUsage(day: Day, attempts: Boolean): List<UsageRow> {
    val packages = if (attempts) day.attempts.keys else day.screen.keys
    return packages.map { UsageRow(it,day.screen[it] ?: 0L,day.attempts[it] ?: 0) }
        .filter { if (attempts) it.attempts > 0 else it.ms > 0 }
        .sortedWith(compareByDescending<UsageRow> { if (attempts) it.attempts.toLong() else it.ms }
            .thenByDescending { it.ms }.thenBy { it.pkg })
}

@Composable
private fun DailySummary(title: String, day: Day, goal: Int, live: Boolean, guard: Boolean, session: Session?) {
    Panel(title,"Screen time includes foreground apps seen while monitoring. It excludes system, essential and payment apps. Only completed sessions count toward the goal.") {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val narrow = maxWidth.value / LocalDensity.current.fontScale < 258f
            val totals = listOf("Screen time" to duration(day.screenMs), "Focus time" to duration(day.focused * 60_000L))
            val cell: @Composable (Modifier,Int) -> Unit = { modifier, i ->
                Surface(modifier,shape = RoundedCornerShape(16.dp),
                    color = if (i == 0) colors.secondaryContainer else colors.primaryContainer) {
                    Column(Modifier.padding(14.dp).semantics(mergeDescendants = true) {}) {
                        Text(totals[i].first,style = type.labelLarge)
                        Text(totals[i].second,style = type.titleLarge)
                    }
                }
            }
            if (narrow) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                totals.indices.forEach { cell(Modifier.fillMaxWidth(),it) }
            } else Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                totals.indices.forEach { cell(Modifier.weight(1f),it) }
            }
        }
        if (live) {
            FlowRow(Modifier.fillMaxWidth().padding(top = 6.dp),horizontalArrangement = Arrangement.SpaceBetween) {
                Text(if (day.focused >= goal) "Goal reached" else "Daily goal",style = type.titleMedium)
                Text("${day.focused} / $goal min",style = type.titleMedium,color = colors.primary)
            }
            LinearProgressIndicator(progress = { (day.focused.toFloat() / goal).coerceIn(0f,1f) },
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),trackColor = colors.surfaceVariant)
            if (session != null && !session.rest) Provisional(session)
            if (!guard) Note("Tracking paused. Review access in Settings.")
        }
    }
}

@Composable
private fun UsageItem(app: AppEntry, row: UsageRow, total: Long, attempts: Boolean) {
    val amount = if (attempts) row.attempts.toLong() else row.ms
    val share = (amount.toFloat() / total.coerceAtLeast(1)).coerceIn(0f,1f)
    val tint = if (attempts) colors.tertiary else colors.secondary
    val blocked = if (row.attempts == 1) "1 attempt" else "${row.attempts} attempts"
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),verticalAlignment = Alignment.CenterVertically) {
        AppIcon(app,44.dp)
        Column(Modifier.weight(1f),verticalArrangement = Arrangement.spacedBy(5.dp)) {
            FlowRow(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.SpaceBetween) {
                Text(app.label,Modifier.padding(end = 6.dp),style = type.titleMedium)
                Text(if (attempts) blocked else duration(row.ms),style = type.labelLarge,color = tint)
            }
            Box(Modifier.fillMaxWidth().height(6.dp).background(colors.surfaceVariant,CircleShape)) {
                Spacer(Modifier.fillMaxHeight().widthIn(min = 3.dp).fillMaxWidth(share).background(tint,CircleShape))
            }
            val percent = if (share < .01f) "<1%" else "${(share * 100).toInt()}%"
            val extra = if (attempts) " · ${duration(row.ms)}" else if (row.attempts > 0) " · $blocked" else ""
            Text(percent + (if (attempts) " of attempts" else " of screen time") + extra,
                style = type.labelMedium,color = colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun AppActivity(day: Day, apps: List<AppEntry>, date: LocalDate) {
    val lookup = remember(apps) { apps.associateBy { it.packageName } }
    var attempts by rememberSaveable { mutableStateOf(false) }
    var expanded by rememberSaveable(date.toEpochDay(),attempts) { mutableStateOf(false) }
    var rows by remember(date,attempts) { mutableStateOf<List<UsageRow>?>(null) }
    LaunchedEffect(date,attempts,day.attempts,day.screen) {
        rows = withContext(Dispatchers.IO) { rankedUsage(day,attempts) }
    }
    Panel("App activity","Apps are sorted by the selected measure. Bars show each app’s share of the recorded total. A blocked visit counts once.") {
        Segments(listOf("Screen time","Attempts"),if (attempts) 1 else 0) { attempts = it == 1 }
        val list = rows
        if (list == null) LinearProgressIndicator(Modifier.fillMaxWidth())
        else if (list.isEmpty()) Note(if (attempts) "No blocked visits recorded." else "No app use recorded.")
        else {
            val total = if (attempts) day.totalAttempts.toLong() else day.screenMs
            val render: @Composable (UsageRow) -> Unit = { row ->
                val fallback = row.pkg.substringAfterLast('.').replace('_',' ').replaceFirstChar { it.uppercase() }
                UsageItem(lookup[row.pkg] ?: AppEntry(fallback.ifBlank { row.pkg },row.pkg),row,total,attempts)
            }
            list.take(5).forEach { row -> key(row.pkg) { render(row) } }
            if (list.size > 5) TextButton({ expanded = true },Modifier.fillMaxWidth()) {
                Text("Show all ${list.size} apps")
            }
            if (expanded) Sheet(if (attempts) "Blocked attempts" else "Screen time",{ expanded = false }) {
                Note(date.format(DateTimeFormatter.ofPattern("EEE, d MMM yyyy")))
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 440.dp),verticalArrangement = stack) {
                    items(list,key = UsageRow::pkg) { render(it) }
                }
                TextButton({ expanded = false },Modifier.fillMaxWidth()) { Text("Done") }
            }
        }
        if (attempts && day.previousAttempts > 0) Note("${day.previousAttempts} older attempts without app detail")
    }
}

@Composable
fun InsightsTab(state: FocusState, audit: PermissionAudit) {
    val today = liveNow().local.toLocalDate()
    var offset by rememberSaveable(today.toEpochDay()) { mutableIntStateOf(0) }
    val date = today.minusDays(offset.toLong())
    val day = state.day(date)
    val history = remember(date) { (27 downTo 0).map { date.minusDays(it.toLong()) } }
    val week = remember(history) { history.takeLast(7) }
    val dayLabel = when (offset) {
        0 -> "Today"
        1 -> "Yesterday"
        else -> date.format(DateTimeFormatter.ofPattern("d MMMM"))
    }
    LazyColumn(contentPadding = pageMargins,verticalArrangement = stack) {
        item("title") {
            Text("Insights",style = type.headlineLarge)
            Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically) {
                ChartStep(true,offset < 27) { offset++ }
                Text(date.format(DateTimeFormatter.ofPattern("EEE, d MMM yyyy")),Modifier.weight(1f),
                    textAlign = TextAlign.Center,style = type.titleMedium)
                ChartStep(false,offset > 0) { offset-- }
            }
        }
        item("totals") { DailySummary(dayLabel,day,state.settings.profile.dailyGoalMinutes,offset == 0,
            audit.guard && state.settings.master,state.runtime.session) }
        item("apps") {
            val apps = if (day.attempts.isEmpty() && day.screen.isEmpty()) emptyList() else rememberAppInventory()
            AppActivity(day,apps.orEmpty(),date)
        }
        item("outcomes") {
            Panel("Activity summary") {
                listOf("Completed sessions" to day.sessions,"Blocked attempts" to day.totalAttempts,
                    "Shorts & Reels exits" to day.exits,"DNS blocks" to day.dns).forEach { (label,count) ->
                    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},verticalAlignment = Alignment.CenterVertically) {
                        Text(label,Modifier.weight(1f).padding(end = 8.dp),style = type.bodyLarge)
                        Text(count.toString(),style = type.titleMedium,color = colors.primary)
                    }
                }
            }
        }
        item("week") {
            Panel("Daily focus","The last seven days, ending on the selected date. Tap any bar to see completed minutes.") {
                val values = week.map { state.day(it).focused.toLong() }
                Text("${values.sum()} min in 7 days",style = type.titleMedium)
                PeriodChart(date,values,week.map { it.format(DateTimeFormatter.ofPattern("EEE d MMM")) },
                    week.map { it.format(DateTimeFormatter.ofPattern("EEEEE")) },colors.primary,6) { "$it min" }
                day.subjects.forEach { (label,minutes) -> Note("$label · $minutes min") }
            }
        }
        item("hours") {
            Panel("Distractions by hour","Time spent in apps with Pause, Block or active study rules. Tap a bar to check an hour. The busiest hour is selected first.") {
                val hours = (0..23).map { day.hours[it] ?: 0L }
                PeriodChart(date,hours,(0..23).map { "%02d:00".format(it) },listOf("00","06","12","18","24"),
                    colors.tertiary,hours.indexOf(hours.max()),::duration)
                if (day.previousDistraction > 0) Note("Without hourly detail · ${duration(day.previousDistraction)}")
            }
        }
        item("streak") {
            Panel("${state.streak(date)} day streak","Each filled day has at least 15 completed focus minutes.") {
                Note("Four weeks · 15 min per day")
                history.chunked(7).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        row.forEach { calendarDay ->
                            val amount = state.day(calendarDay).focused
                            val shape = RoundedCornerShape(10.dp)
                            Box(Modifier.weight(1f).heightIn(min = 36.dp)
                                .then(if (calendarDay == date) Modifier.border(2.dp,colors.primary,shape) else Modifier)
                                .background(if (amount >= 15) colors.primary else colors.surfaceVariant,shape)
                                .clearAndSetSemantics { contentDescription = "$calendarDay, $amount minutes" },contentAlignment = Alignment.Center) {
                                Text(calendarDay.dayOfMonth.toString(),style = type.labelSmall,
                                    color = if (amount >= 15) colors.onPrimary else colors.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}
