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
fun AppIcon(app: AppEntry, size: Dp = 40.dp) {
    val context = LocalContext.current
    var bitmap by remember(app) { mutableStateOf(AppIconBitmapCache.cached(app.packageName)) }
    LaunchedEffect(app) {
        bitmap = AppIconBitmapCache.load(context,app.packageName)
    }
    val icon = bitmap
    if (icon != null) Image(icon.asImageBitmap(),null,Modifier.size(size))
    else Box(Modifier.size(size).background(colors.secondaryContainer,CircleShape),contentAlignment = Alignment.Center) {
        Text(app.label.take(1).uppercase(),style = type.titleMedium,color = colors.onSecondaryContainer)
    }
}

@Composable
fun AppLabel(app: AppEntry) {
    Row(verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        AppIcon(app)
        Text(app.label,style = type.titleMedium)
    }
}

@Composable
fun AppsTab(state: FocusState, audit: PermissionAudit, route: Route) {
    val repo = LocalContext.current.repo
    val config = state.settings
    val locked = state.protectingAccess(liveNow())
    var query by rememberSaveable { mutableStateOf("") }
    var web by rememberSaveable(route) { mutableStateOf(route == Route.WEB) }
    var filtered by rememberSaveable { mutableStateOf(false) }
    val apps = if (web) emptyList() else rememberAppInventory()
    val schedules = remember(config.windows,state.eligibility,config.master) { state.eligibleWindows() }
    val pinned = remember(config.modes,schedules) {
        config.modes.keys + schedules.flatMap { it.packages }
    }
    val list = remember(apps,query,pinned,filtered) {
        val term = query.trim()
        apps.orEmpty().filter { (!filtered || it.packageName in pinned) &&
            (it.label.contains(term,true) || it.packageName.contains(term,true)) }
            .sortedByDescending { it.packageName in pinned }
    }
    val scroll = rememberLazyListState()
    LaunchedEffect(web,query,filtered) {
        if (web) scroll.scrollToItem(0)
        else if (query.isNotEmpty() || filtered) scroll.scrollToItem(3)
    }
    LazyColumn(Modifier.fillMaxSize(),state = scroll,contentPadding = pageMargins,verticalArrangement = stack) {
        item("title") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Block",Modifier.weight(1f),style = type.headlineLarge)
                    Info("App rules","Open allows normal use. Pause asks you to breathe for 15 seconds before a five-minute pass. Block and study hours override passes. Essentials and known payment apps are excluded.")
                }
                Segments(listOf("Apps","Web"),if (web) 1 else 0) { web = it == 1 }
            }
        }
        if (web) item("web") { WebTab(state,audit) }
        else {
            item("summary") {
                val running = config.master && audit.rulesReady
                Surface(Modifier.fillMaxWidth(),shape = Space.shape,
                    color = if (running) colors.primaryContainer else colors.secondaryContainer) {
                    Column(Modifier.padding(Space.gap),verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(if (running) "App protection on" else "App protection off",style = type.titleLarge)
                        if (!running) Text("Review access in Settings",style = type.bodyMedium)
                        HorizontalDivider(color = LocalContentColor.current.copy(alpha = .16f))
                        val blocked = config.modes.values.count { it == LockAction.BLOCK }
                        val paused = config.modes.values.count { it == LockAction.PAUSE }
                        val scheduled = schedules.flatMap { it.packages }.distinct().size
                        FlowRow(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.SpaceBetween) {
                            listOf("Blocked" to blocked,"Pause" to paused,"Scheduled" to scheduled).forEach { (name,count) ->
                                Column(Modifier.padding(top = 4.dp,end = 8.dp).semantics(mergeDescendants = true) {}) {
                                    Text(count.toString(),style = type.titleLarge)
                                    Text(name,style = type.labelLarge)
                                }
                            }
                        }
                    }
                }
            }
            item("feeds") {
                Panel("Short videos","Uses optional Accessibility to leave recognized YouTube Shorts and Instagram and Facebook Reels. Layout changes and hidden controls may affect detection.") {
                    var disable by rememberSaveable { mutableStateOf(false) }
                    Toggle("Exit Shorts & Reels",config.feeds,!locked || !config.feeds) { value ->
                        if (value) repo.settings { it.copy(feeds = true) } else disable = true
                    }
                    if (disable) ConfirmAction("Turn off the video filter?","Shorts and Reels will stay open.",
                        "Turn off",{ disable = false }) { repo.settings { it.copy(feeds = false) } }
                    if (config.feeds && !audit.connected) ConnectFilters(state)
                }
            }
            item("search") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("App rules",style = type.titleLarge)
                    Field("Find an app",query,80) { query = it }
                    Choices {
                        Option("All apps",!filtered) { filtered = false }
                        Option("With rules",filtered) { filtered = true }
                        if (query.isNotEmpty()) TextButton({ query = "" }) { Text("Clear") }
                    }
                    if (locked) Note("You can tighten rules until the lock ends.")
                }
            }
            if (apps == null) item("loading") { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            else if (list.isEmpty()) item("empty") { Note(if (filtered && query.isEmpty()) "No app rules yet" else "No matching apps") }
            items(list,key = { "app/${it.packageName}" }) { app ->
                val pkg = app.packageName
                val mode = config.modes[pkg] ?: LockAction.ALLOW
                Panel {
                    AppLabel(app)
                    val hours = schedules.filter { pkg in it.packages }
                    if (hours.isNotEmpty()) StatusLabel(hours.joinToString { it.label },true)
                    Segments(listOf("Open","Pause","Block"),mode.ordinal,{ !locked || it >= mode.ordinal }) { index ->
                        val action = LockAction.entries[index]
                        repo.settings { it.copy(modes = if (action == LockAction.ALLOW) it.modes - pkg else it.modes + (pkg to action)) }
                    }
                }
            }
        }
    }
}
