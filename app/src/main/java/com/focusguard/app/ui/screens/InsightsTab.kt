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
private fun Comparison(label: String, value: String, amount: Long, max: Long, tone: Color) {
    Column(Modifier.fillMaxWidth(),verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FlowRow(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.size(10.dp).background(tone,CircleShape))
                Text(label,Modifier.padding(horizontal = 8.dp),style = type.titleMedium)
            }
            Text(value,style = type.titleMedium,color = tone)
        }
        Box(Modifier.fillMaxWidth().height(10.dp).background(colors.surfaceVariant,CircleShape)) {
            if (amount > 0) Spacer(Modifier.fillMaxHeight().widthIn(min = 3.dp)
                .fillMaxWidth(amount.toFloat()/max).background(tone,CircleShape))
        }
    }
}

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
        Note(if (values.size == 24) "No distraction time recorded today." else "Complete a session to see your week.")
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

@Composable
private fun TodayCard(day: Day, goal: Int, guard: Boolean, session: Session?) {
    val focus = day.focused * 60_000L
    val max = maxOf(focus,day.screenMs,1L)
    Panel("Today","Recorded screen time excludes essential, payment and system screens. Bars share a scale. Only completed sessions count toward your goal.") {
        Surface(color = colors.primaryContainer,shape = RoundedCornerShape(16.dp),modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp),verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Daily goal",style = type.labelLarge)
                Text("${day.focused} / $goal min",style = type.headlineMedium,fontWeight = FontWeight.Bold)
                Text(if (day.focused >= goal) "Goal reached" else "${goal-day.focused} min to go",style = type.bodyMedium)
            }
        }
        Spacer(Modifier.height(4.dp))
        Comparison("Focus time","${day.focused} min",focus,max,colors.primary)
        Comparison("Screen time",if (!guard && day.screenMs == 0L) "Unavailable" else duration(day.screenMs),
            day.screenMs,max,colors.secondary)
        if (!guard) Note("Live tracking is off. Check app protection in Settings.")
        if (session != null && !session.rest) Provisional(session)
        HorizontalDivider(Modifier.padding(vertical = 4.dp),color = colors.outlineVariant)
        val metrics = listOf("Sessions" to day.sessions,"Attempts" to day.totalAttempts,
            "Shorts & Reels exits" to day.exits,"DNS blocks" to day.dns)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val columns = if (maxWidth.value < 235f * LocalDensity.current.fontScale) 1 else 2
            Column(verticalArrangement = stack) {
                metrics.chunked(columns).forEach { row ->
                    Row(horizontalArrangement = stack) {
                        row.forEach { (name,count) ->
                            Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                                Text(count.toString(),style = type.titleLarge)
                                Note(name)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun InsightsTab(state: FocusState, apps: List<AppEntry>, audit: PermissionAudit) {
    val today = liveNow().local.toLocalDate()
    val day = state.day(today)
    val lookup = remember(apps) { apps.associateBy { it.packageName } }
    val history = remember(today) { (27 downTo 0).map { today.minusDays(it.toLong()) } }
    val week = history.takeLast(7)
    var ranking by remember(today) { mutableStateOf(emptyList<String>()) }
    LaunchedEffect(day.attempts,day.screen) {
        ranking = withContext(Dispatchers.IO) {
            (day.attempts.keys + day.screen.keys).sortedWith(
                compareByDescending<String> { day.attempts[it] ?: 0 }.thenByDescending { day.screen[it] ?: 0L })
        }
    }
    LazyColumn(contentPadding = pageMargins,verticalArrangement = stack) {
        item("title") {
            Text("Insights",style = type.headlineLarge)
            Note(today.format(DateTimeFormatter.ofPattern("EEEE, d MMMM")))
        }
        item("totals") { TodayCard(day,state.settings.profile.dailyGoalMinutes,audit.guard,state.runtime.session) }
        item("week") {
            Panel("Daily focus","The last seven days, including today. Tap any bar to see completed minutes.") {
                val values = week.map { state.day(it).focused.toLong() }
                Text("${values.sum()} min in 7 days",style = type.titleMedium)
                PeriodChart(today,values,week.map { it.format(DateTimeFormatter.ofPattern("EEE d MMM")) },
                    week.map { it.format(DateTimeFormatter.ofPattern("EEEEE")) },colors.primary,6) { "$it min" }
                day.subjects.forEach { (label,minutes) -> Note("$label · $minutes min today") }
            }
        }
        item("hours") {
            Panel("Distractions by hour","Time spent in apps with Pause, Block or active study rules. Tap a bar to check an hour. The busiest hour is selected first.") {
                val hours = (0..23).map { day.hours[it] ?: 0L }
                PeriodChart(today,hours,(0..23).map { "%02d:00".format(it) },listOf("00","06","12","18","24"),
                    colors.tertiary,hours.indexOf(hours.max()),::duration)
                if (day.previousDistraction > 0) Note("Without hourly detail · ${duration(day.previousDistraction)}")
            }
        }
        item("apps") {
            Heading("Apps & attempts","Sorted by interventions, then by recorded screen time. A continuous visit counts once.")
            if (day.previousAttempts > 0) Note("${day.previousAttempts} older attempts without app detail")
            if (day.screen.isEmpty() && day.attempts.isEmpty()) Note("No app activity recorded today")
        }
        items(ranking,key = { "app/$it" }) { pkg ->
            Panel {
                AppLabel(lookup[pkg] ?: AppEntry(pkg,pkg))
                Note("${duration(day.screen[pkg] ?: 0L)} · ${day.attempts[pkg] ?: 0} attempts")
            }
        }
        item("streak") {
            Panel("${state.streak(today)} day streak","Each filled day has at least 15 completed focus minutes.") {
                Note("Last four weeks · 15 min per day")
                history.chunked(7).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        row.forEach { date ->
                            val amount = state.day(date).focused
                            val shape = RoundedCornerShape(10.dp)
                            Box(Modifier.weight(1f).heightIn(min = 36.dp)
                                .then(if (date == today) Modifier.border(2.dp,colors.primary,shape) else Modifier)
                                .background(if (amount >= 15) colors.primary else colors.surfaceVariant,shape)
                                .clearAndSetSemantics { contentDescription = "$date, $amount minutes" },contentAlignment = Alignment.Center) {
                                Text(date.dayOfMonth.toString(),style = type.labelSmall,
                                    color = if (amount >= 15) colors.onPrimary else colors.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}
