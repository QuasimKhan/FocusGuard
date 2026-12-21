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


import androidx.activity.compose.BackHandler

@Composable
fun Setup(state: FocusState, audit: PermissionAudit) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    val repo = LocalContext.current.repo
    BackHandler(step > 0) { step-- }
    AnimatedContent(step,Modifier.widthIn(max = 580.dp).fillMaxSize(),label = "Getting started") { index ->
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp,Alignment.CenterVertically)) {
            if (index > 0) {
                Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton({ step = index - 1 }) { Text("Back") }
                    Text("Step $index of 2", color = colors.primary,style = type.labelLarge)
                }
            }
            if (index < 2) RecoveryActions(state,liveNow(state.runtime.hasDeadlines))
            when (index) {
                0 -> {
                    val reveal = remember { Animatable(0f) }
                    LaunchedEffect(Unit) { reveal.animateTo(1f,tween(540)) }
                    BrandMark(88.dp,Modifier.graphicsLayer {
                        alpha = reveal.value
                        scaleX = .85f + .15f*reveal.value
                        scaleY = scaleX
                    })
                    Text("FocusGuard",style = type.headlineLarge)
                    Text("What matters to you today?",style = type.titleLarge,color = colors.primary)
                    Note("Choose a goal, quiet distractions and watch your progress grow.")
                    Spacer(Modifier.height(16.dp))
                    Button({ step = 1 },Modifier.fillMaxWidth()) { Text("Get started") }
                    BackupPanel(state,true) { step = 1 }
                }
                1 -> {
                    Text("Your focus plan",style = type.headlineLarge)
                    Note("Set a daily target. You can adjust it anytime.")
                    ProfileFields(state.settings.profile,"Continue") { profile ->
                        repo.settings { it.copy(profile = profile) }
                        step = 2
                    }
                }
                else -> {
                    Text("Set up protection",style = type.headlineLarge)
                    Note("Allow Usage Access and a way to show app rules. Other access depends on the features you use.")
                    PermissionSetupScreen(state,audit)
                    Button({ repo.finishSetup() }, Modifier.fillMaxWidth(),enabled = audit.appAccess) { Text("Open dashboard") }
                }
            }
        }
    }
}
