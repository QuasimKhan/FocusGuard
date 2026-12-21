@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package com.focusguard.app

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.compose.animation.*
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.*
import kotlinx.coroutines.*
import java.time.LocalDate
import java.time.format.DateTimeFormatter


val colors @Composable get() = MaterialTheme.colorScheme
val type @Composable get() = MaterialTheme.typography
val pageMargins = PaddingValues(Space.gap, Space.edge)
val stack = Arrangement.spacedBy(Space.gap)

@Composable
fun Panel(title: String = "", hint: String = "", content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = Space.shape, border = BorderStroke(1.dp,colors.outlineVariant)) {
        Column(Modifier.padding(Space.gap), verticalArrangement = Arrangement.spacedBy(Space.small)) {
            if (title.isNotEmpty()) Heading(title,hint)
            content()
        }
    }
}

@Composable
fun Heading(label: String, hint: String = "") {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label,Modifier.weight(1f),style = type.titleLarge)
        if (hint.isNotBlank()) Info(label,hint)
    }
}

@Composable
fun Note(label: String) = Text(label,color = colors.onSurfaceVariant,style = type.bodyMedium)

@Composable
fun Info(label: String, hint: String) {
    var opened by rememberSaveable { mutableStateOf(false) }
    IconButton(onClick = { opened = true }, modifier = Modifier.size(48.dp).clearAndSetSemantics {
        contentDescription = "About $label"
        onClick { opened = true; true }
    }) {
        Box(Modifier.size(22.dp).border(1.dp,colors.primary,CircleShape),contentAlignment = Alignment.Center) {
            Text("i",fontSize = with(LocalDensity.current) { 14.dp.toSp() }, lineHeight = with(LocalDensity.current) { 16.dp.toSp() },
                color = colors.primary,fontWeight = FontWeight.Bold)
        }
    }
    if (opened) Sheet(label,{ opened = false }) {
        Text(hint)
        Button({ opened = false },Modifier.fillMaxWidth()) { Text("Got it") }
    }
}

@Composable
fun Sheet(title: String, close: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(onDismissRequest = close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.surface, contentWindowInsets = { WindowInsets.safeDrawing }) {
        Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState())
            .padding(start = Space.edge,end = Space.edge,bottom = Space.edge), verticalArrangement = stack) {
            Text(title,style = type.titleLarge)
            content()
        }
    }
}

@Composable
fun Choices(content: @Composable FlowRowScope.() -> Unit) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.small),
        verticalArrangement = Arrangement.spacedBy(4.dp), content = content)
}

@Composable
fun Option(label: String, selected: Boolean, enabled: Boolean = true, select: () -> Unit) {
    FilterChip(selected,select,label = { Text(label) }, enabled = enabled, modifier = Modifier.heightIn(min = 48.dp),
        shape = RoundedCornerShape(16.dp), border = if (selected) null else BorderStroke(1.dp,colors.outlineVariant))
}

@Composable
fun Toggle(label: String, value: Boolean, enabled: Boolean = true, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
        .toggleable(value,enabled,Role.Switch,change).heightIn(min = 52.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(label,Modifier.weight(1f).padding(end = Space.small),color = if (enabled) colors.onSurface else colors.onSurfaceVariant)
        Switch(value,null,enabled = enabled)
    }
}

@Composable
fun Field(label: String, value: String, limit: Int, number: Boolean = false, edit: (String) -> Unit) {
    OutlinedTextField(value,{ if (it.length <= limit && (!number || it.all(Char::isDigit))) edit(it) },
        Modifier.fillMaxWidth(),label = { Text(label) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = if (number) KeyboardType.Number else KeyboardType.Text),
        shape = RoundedCornerShape(14.dp))
}

@Composable
fun Ring(value: Float, description: String, breathing: Boolean = false, animate: Boolean = true, content: @Composable () -> Unit) {
    val target = value.coerceIn(0f,1f)
    val progress = remember { Animatable(target) }
    if (animate) LaunchedEffect(target) {
        if (kotlin.math.abs(target-progress.value) < .02f) progress.snapTo(target)
        else progress.animateTo(target,tween(320))
    }
    val accent = colors.primary
    val base = colors.surfaceVariant
    val breath = if (breathing) rememberInfiniteTransition(label = "Breathing").animateFloat(
        0.84f,1f,infiniteRepeatable(tween(3500,easing = FastOutSlowInEasing), RepeatMode.Reverse),label = "Breath") else null
    Box(Modifier.fillMaxWidth().padding(vertical = Space.small).semantics { contentDescription = description },
        contentAlignment = Alignment.Center) {
        Canvas(Modifier.widthIn(max = 196.dp).fillMaxWidth().aspectRatio(1f).graphicsLayer {
            scaleX = breath?.value ?: 1f
            scaleY = scaleX
        }) {
            val stroke = Stroke(9.dp.toPx(),cap = StrokeCap.Round)
            val inset = stroke.width / 2
            drawCircle(base,radius = size.minDimension / 2 - inset,style = stroke)
            drawArc(accent,-90f,(if (animate) progress.value else target) * 360f,false,Offset(inset,inset), Size(size.width-stroke.width,size.height-stroke.width),style = stroke)
        }
        content()
    }
}

fun duration(ms: Long): String {
    val seconds = ms.coerceAtLeast(0) / 1000
    return when {
        ms in 1..999 -> "<1s"
        seconds < 60 -> "${seconds}s"
        seconds < 3600 -> "${seconds/60}m ${seconds%60}s"
        else -> "${seconds/3600}h ${(seconds/60)%60}m"
    }
}
fun timerText(ms: Long): String {
    val seconds = (ms.coerceAtLeast(0)+999)/1000
    return "%02d:%02d".format(seconds/60,seconds%60)
}

@Composable
fun MinutePresets(minutes: Int, set: (Int) -> Unit) {
    Choices { listOf(25,50,90).forEach { Option("$it min",it == minutes) { set(it) } } }
}

internal fun FocusState.activeLockLabels(now: Now): List<String> = buildList {
    val reasons = modes(now)
    if (reasons.strict) {
        add(reasons.unlockMs?.let { "Strict Lock · ${timerText(it)} left" } ?: "Strict Lock is on")
    }
    reasons.work?.let { session ->
        val name = if (session.locked) "Time left in locked focus" else "Time left in focus"
        add("$name · ${timerText(session.timer.remaining(now))}")
    }
    if (reasons.windows.isNotEmpty()) add("Scheduled study hours · ${reasons.windows.joinToString { it.label }}")
    reasons.recoveryMs?.takeIf { it > 0 || reasons.fixed }?.let {
        add(if (it > 0) "Recovering study hours · ${timerText(it)} left" else "Recovery is waiting for other locks")
    }
}

/** Used only on FocusGuard-owned screens, including Android's delegated storage activity. */
@Composable
fun ActiveLockSummary(state: FocusState, now: Now) {
    Surface(Modifier.fillMaxWidth(), shape = Space.shape, color = colors.primaryContainer) {
        Column(Modifier.padding(Space.gap), verticalArrangement = Arrangement.spacedBy(Space.small)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BrandMark(40.dp)
                Text("FocusGuard controls locked", style = type.titleMedium)
            }
            state.activeLockLabels(now).forEach { label ->
                Text(label, style = type.bodyMedium)
            }
            Text("FocusGuard withholds App info shortcuts, admin removal and data reset here. Android Settings can still open App info.",style = type.bodyMedium)
        }
    }
}

@Composable
fun rememberAdminRequest(): () -> Unit {
    val context = LocalContext.current
    // Android refuses ADD_DEVICE_ADMIN launched in a new task, including from a wrapped sheet context.
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        when (UninstallProtection.status(context)) {
            null -> context.repo.error.value = "Couldn’t verify device admin. Review access again."
            false -> context.repo.error.value = "Device admin is off."
            true -> Unit
        }
    }
    return {
        runCatching { launcher.launch(SystemGuardIntents.deviceAdminIntent(context)) }
            .onFailure { context.repo.error.value = "Device admin is unavailable on this device." }
    }
}

@Composable
fun ConfirmAction(
    title: String, body: String, action: String, dismiss: () -> Unit,
    destructive: Boolean = false, confirm: () -> Unit
) {
    var submitted by remember { mutableStateOf(false) }
    Sheet(title,dismiss) {
        Text(body,style = type.bodyLarge)
        Button({
            if (submitted) return@Button
            submitted = true
            dismiss()
            confirm()
        },Modifier.fillMaxWidth(),colors = if (destructive)
            ButtonDefaults.buttonColors(containerColor = colors.error,contentColor = colors.onError)
            else ButtonDefaults.buttonColors()) { Text(action,textAlign = TextAlign.Center) }
        TextButton(dismiss,Modifier.fillMaxWidth()) { Text("Cancel") }
    }
}

@Composable
fun ProtectionRequirements(config: SettingsData, audit: PermissionAudit) {
    val context = LocalContext.current
    val requestAdmin = rememberAdminRequest()
    val missing = audit.missingForLock(config)
    if (missing == null) {
        StatusLabel("App rules and device admin ready",true)
        Note("This locks controls inside FocusGuard. Android Settings can still open App info, even with all permissions granted.")
        return
    }
    StatusLabel("Required for this mode",false)
    if (!audit.admin) Note(UninstallProtection.explanation)
    Button({
        when {
            !config.master -> context.repo.settings { it.copy(master = true) }
            !audit.usage -> SystemGuardIntents.openUsageAccessSettings(context)
            !audit.display && !audit.connected -> SystemGuardIntents.openOverlayPermissionSettings(context)
            !audit.guard -> GuardRuntime.refresh(context)
            !audit.adminKnown -> context.repo.error.value = "Waiting for Android to verify device admin."
            else -> requestAdmin()
        }
    },Modifier.fillMaxWidth()) { Text(missing,textAlign = TextAlign.Center) }
}

@Composable
fun StartWork(label: String, config: SettingsData, audit: PermissionAudit, minutes: Int,
              enabled: Boolean = true, start: () -> Unit) {
    var review by rememberSaveable { mutableStateOf(false) }
    Button({ review = true },Modifier.fillMaxWidth(),enabled = enabled) { Text(label) }
    if (review) Sheet(if (config.lockWork) "Locked focus" else "Start a session?",{ review = false }) {
        Text(if (config.lockWork) "Your timer and current rules stay locked for $minutes minutes. You can’t end this session early."
            else "Focus for $minutes minutes. You can end early without earning focus minutes.")
        ProtectionRequirements(config,audit)
        Button({
            review = false
            start()
        },Modifier.fillMaxWidth(),enabled = enabled && config.master && audit.lockReady) {
            Text("Start $minutes min session",textAlign = TextAlign.Center)
        }
        TextButton({ review = false },Modifier.fillMaxWidth()) { Text("Cancel") }
    }
}

@Composable
fun StatusLabel(label: String, positive: Boolean) {
    val tone = if (positive) colors.primary else colors.tertiary
    Row(verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Spacer(Modifier.size(8.dp).background(tone,CircleShape))
        Text(label,style = type.labelLarge,color = tone)
    }
}

@Composable
fun BrandMark(size: Dp, modifier: Modifier = Modifier) {
    Box(modifier.size(size).clip(RoundedCornerShape(29)),contentAlignment = Alignment.Center) {
        Image(painterResource(R.drawable.ic_launcher_background),null,Modifier.fillMaxSize())
        Image(painterResource(R.drawable.ic_launcher_foreground),null,Modifier.fillMaxSize().scale(1.18f))
    }
}

@Composable
fun Segments(labels: List<String>, selected: Int, enabled: (Int) -> Boolean = { true }, pick: (Int) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val shape = RoundedCornerShape(13.dp)
        val stackLabels = maxWidth.value / LocalDensity.current.fontScale < labels.size * 80f
        val button: @Composable (Modifier,Int,String) -> Unit = { modifier,index,label ->
            val active = selected == index
            val tint by animateColorAsState(if (active) colors.primary else Color.Transparent,tween(160),label = "Selection")
            Box(modifier.clip(shape).background(tint)
                .selectable(active,enabled(index),Role.RadioButton) { if (!active) pick(index) }
                .heightIn(min = 48.dp).padding(horizontal = 6.dp,vertical = 8.dp),contentAlignment = Alignment.Center) {
                Text(label,style = type.labelLarge,textAlign = TextAlign.Center,color = when {
                    active -> colors.onPrimary
                    enabled(index) -> colors.onSurface
                    else -> colors.outline
                })
            }
        }
        val group = Modifier.fillMaxWidth().selectableGroup()
            .background(colors.surfaceVariant,RoundedCornerShape(16.dp)).padding(4.dp)
        if (stackLabels) Column(group) {
            labels.forEachIndexed { index,label -> button(Modifier.fillMaxWidth(),index,label) }
        } else Row(group) { labels.forEachIndexed { index,label -> button(Modifier.weight(1f),index,label) } }
    }
}
