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


@Composable
fun ProfileFields(profile: UserPersonalization, action: String, save: (UserPersonalization) -> Unit) {
    var name by rememberSaveable { mutableStateOf(profile.displayName) }
    var greeting by rememberSaveable { mutableStateOf(profile.greeting) }
    var goal by rememberSaveable { mutableStateOf(profile.profileType) }
    var minutes by rememberSaveable { mutableStateOf(profile.dailyGoalMinutes.toString()) }
    var motto by rememberSaveable { mutableStateOf(profile.personalMotto) }
    var tone by rememberSaveable { mutableStateOf(profile.coachingTone) }
    Field("Your name",name,32) { name = it }
    Text("Primary goal",style = type.titleMedium)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = if (maxWidth.value / LocalDensity.current.fontScale >= 285f) 2 else 1
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FocusProfileType.entries.chunked(columns).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { choice ->
                        val title = when (choice) {
                            FocusProfileType.EXAM_PREP -> "Exam prep"
                            FocusProfileType.CODING_WORK -> "Deep work"
                            FocusProfileType.REDUCE_SCROLL -> "Less scrolling"
                            FocusProfileType.SCHOOL -> "School"
                            FocusProfileType.COLLEGE -> "College"
                            FocusProfileType.GENERAL -> "Personal"
                        }
                        val active = choice == goal
                        Surface(selected = active,onClick = {
                            if (minutes.toIntOrNull() == goal.defaultGoalMinutes) minutes = choice.defaultGoalMinutes.toString()
                            goal = choice
                        },modifier = Modifier.weight(1f),shape = RoundedCornerShape(16.dp),
                            color = if (active) colors.primaryContainer else colors.surface,
                            border = BorderStroke(1.dp,if (active) colors.primary else colors.outlineVariant)) {
                            Box(Modifier.heightIn(min = 48.dp).padding(8.dp),contentAlignment = Alignment.Center) {
                                Text(title,style = type.labelLarge,textAlign = TextAlign.Center)
                            }
                        }
                    }
                }
            }
        }
    }
    Field("Daily minutes",minutes,3,true) { minutes = it }
    val target = minutes.toIntOrNull() ?: 0
    if (target !in 15..720) Note("Choose 15 to 720 minutes.")
    Field("Greeting",greeting,48) { greeting = it }
    var more by rememberSaveable { mutableStateOf(action != "Continue") }
    if (more) {
        Field("Personal motto",motto,120) { motto = it }
        Heading("Reminder style",tone.description)
        Choices { CoachingTone.entries.forEach { Option(it.label,it == tone) { tone = it } } }
    } else TextButton({ more = true }) { Text("Customize reminders") }
    Button({ save(profile.copy(displayName = name.trim(),greeting = greeting.trim(),profileType = goal,
        dailyGoalMinutes = target,personalMotto = motto.trim(),coachingTone = tone)) },
        Modifier.fillMaxWidth(),enabled = target in 15..720) { Text(action) }
}
