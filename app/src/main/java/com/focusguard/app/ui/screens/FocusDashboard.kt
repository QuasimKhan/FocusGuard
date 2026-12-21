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


import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle

@Composable
fun liveNow(seconds: Boolean = false): Now {
    val repo = LocalContext.current.repo
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    // A state update can arrive between ticks, including a newly checkpointed deadline.
    // Observe ticks to schedule recomposition, then sample the same live clock as the writer.
    val tick = remember { mutableLongStateOf(0L) }
    LaunchedEffect(owner,seconds) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (isActive) {
                val wall = repo.now().wall
                tick.longValue = wall
                delay(if (seconds) 1000L else 60_000L - wall.mod(60_000L))
            }
        }
    }
    tick.longValue
    return repo.now()
}

@Composable
fun LiveSession(session: Session, audit: PermissionAudit) {
    val repo = LocalContext.current.repo
    val left = session.timer.remaining(liveNow(true))
    Panel(if (session.rest) "Break" else session.goal.ifBlank { session.subject }) {
        Ring(1f - left / (session.minutes*60000f),"Session countdown",animate = false) {
            Text(timerText(left),style = type.titleLarge)
        }
        if (session.locked) Note("Locked until the timer ends")
        if (!session.rest) {
            if (!audit.adminKnown) Note("Couldn’t verify device admin. Review access to retry.")
            else if (audit.admin) StatusLabel("Device admin active",true)
            else {
                TextButton(rememberAdminRequest()) { Text("Enable device admin") }
            }
        }
        if (!session.locked) {
            var confirm by rememberSaveable(session.id) { mutableStateOf(false) }
            val action = if (session.rest) "End break" else "End session"
            OutlinedButton({ confirm = true }) { Text(action) }
            if (confirm) ConfirmAction("$action?",if (session.rest) "Your break will finish now."
                else "This incomplete session won’t count toward your daily goal.",action,{ confirm = false }) {
                repo.update { state,now -> state.reconcile(now).end(session.id) }
            }
        }
    }
}

@Composable
fun FocusDashboard(state: FocusState, audit: PermissionAudit, go: (Route) -> Unit) {
    val repo = LocalContext.current.repo
    val profile = state.settings.profile
    val now = liveNow(state.runtime.hasDeadlines)
    val today = now.local.toLocalDate()
    val day = state.day(today)
    val goal = profile.dailyGoalMinutes
    val session = state.runtime.session
    LazyColumn(contentPadding = pageMargins, verticalArrangement = stack) {
        item("greeting") {
            Text(FocusCopyCatalog.dashboardGreeting(profile,now.local.hour),style = type.headlineLarge)
            Note(profile.effectiveMotto)
        }
        item("status") {
            Panel(when {
                !state.settings.master -> "Protection paused"
                !audit.rulesReady -> "Check app protection"
                state.active(now) -> "Study hours active"
                else -> "App protection on"
            },"The ring shows completed minutes toward your daily goal. Study for 15 minutes to build a streak.") {
                Ring(day.focused.toFloat()/goal,"Daily focus") {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(day.focused.toString(),style = type.headlineLarge)
                        Note("of $goal min")
                    }
                }
                Text("${state.streak(today)} day streak",style = type.titleMedium)
                if (audit.guard) Note("Screen time · ${duration(day.screenMs)}")
                if (!audit.rulesReady || state.protectingAccess(now) && !audit.admin)
                    TextButton({ go(Route.HEALTH) }) { Text("Review access in Settings") }
            }
        }
        item("quick") {
            if (session != null) {
                LiveSession(session,audit)
                TextButton({ go(Route.TIMER) }) { Text("Back to Study Mode") }
            }
            else Panel("Deep work") {
                var minutes by rememberSaveable(state.settings.work) { mutableIntStateOf(state.settings.work) }
                MinutePresets(minutes) { minutes = it }
                Note(if (state.settings.lockWork) "Locked until complete" else "You can end early")
                if (state.settings.lockWork && audit.admin) StatusLabel("Device admin active",true)
                StartWork("Focus for $minutes min",state.settings,audit,minutes) {
                    repo.beginProtected { s,t -> if (s.runtime.session != null) s else
                        s.copy(settings = s.settings.copy(work = minutes)).start(t,"") }
                }
                TextButton({ go(Route.TIMER) }) { Text("Customize session") }
            }
        }
    }
}
