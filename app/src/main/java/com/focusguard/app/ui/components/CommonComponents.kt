package com.focusguard.app

import android.app.TimePickerDialog
import android.text.format.DateFormat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay

typealias ConfirmationRequester = (String, String, String, () -> Unit) -> Unit

internal data class ConfirmationPrompt(
    val title: String,
    val message: String,
    val confirmLabel: String,
    val pendingAction: PendingUserAction
)

@Composable
internal fun ConfirmationPromptDialog(
    prompt: ConfirmationPrompt,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    ResponsivePromptDialog(
        title = prompt.title,
        message = prompt.message,
        confirmLabel = prompt.confirmLabel,
        onDismiss = onDismiss,
        onConfirm = onConfirm
    )
}

@Composable
fun ResponsivePromptDialog(
    title: String,
    message: String,
    confirmLabel: String,
    dismissLabel: String = "Cancel",
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val fontScale = LocalDensity.current.fontScale
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            val stackActions = maxWidth < 360.dp || fontScale > 1.3f
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 480.dp)
                    .heightIn(max = maxHeight),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp
            ) {
                Column(
                    modifier = Modifier
                        .padding(24.dp)
                        .heightIn(max = (maxHeight - 48.dp).coerceAtLeast(120.dp))
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(title, style = MaterialTheme.typography.headlineSmall)
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(message, style = MaterialTheme.typography.bodyMedium, color = TextMuted)
                    Spacer(modifier = Modifier.height(18.dp))
                    if (stackActions) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Button(
                                onClick = onConfirm,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) { Text(confirmLabel) }
                            TextButton(
                                onClick = onDismiss,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) { Text(dismissLabel) }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(
                                onClick = onDismiss,
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) { Text(dismissLabel) }
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(
                                onClick = onConfirm,
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) { Text(confirmLabel) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SegmentedNavBar(items: List<String>, selectedIndex: Int, onSelect: (Int) -> Unit) {
    val fontScale = LocalDensity.current.fontScale
    val density = LocalDensity.current
    val scrollState = rememberScrollState()
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val compactNavigation = maxWidth < 340.dp || fontScale > 1.18f
        LaunchedEffect(selectedIndex, compactNavigation) {
            if (compactNavigation) {
                with(density) {
                    scrollState.animateScrollTo((selectedIndex * 76).dp.roundToPx())
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(PanelBg)
                .border(1.dp, HairlineBorder, RoundedCornerShape(14.dp))
                .padding(4.dp)
                .then(
                    if (compactNavigation) Modifier.horizontalScroll(scrollState)
                    else Modifier
                ),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            items.forEachIndexed { index, title ->
                val selected = index == selectedIndex
                val sizingModifier = if (compactNavigation) {
                    Modifier.defaultMinSize(minWidth = 68.dp, minHeight = 44.dp)
                } else {
                    Modifier.weight(1f).defaultMinSize(minHeight = 44.dp)
                }
                Box(
                    modifier = sizingModifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (selected) MaterialTheme.colorScheme.primaryContainer
                            else Color.Transparent
                        )
                        .border(
                            width = if (selected) 0.75.dp else 0.dp,
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                            } else {
                                Color.Transparent
                            },
                            shape = RoundedCornerShape(10.dp)
                        )
                        .clickable { onSelect(index) }
                        .padding(horizontal = if (compactNavigation) 10.dp else 4.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = title,
                        fontSize = if (items.size >= 5) 12.sp else 13.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun SectionPanel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = PanelBg,
        border = BorderStroke(1.dp, HairlineBorder)
    ) {
        Column(modifier = Modifier.padding(16.dp), content = content)
    }
}

@Composable
fun FocusGuardMark(size: Dp, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(12.dp)
    Image(
        painter = painterResource(R.drawable.ic_launcher_foreground),
        contentDescription = null,
        contentScale = ContentScale.Fit,
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(MaterialTheme.colorScheme.primaryContainer)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .padding(size * 0.1f)
    )
}

@Composable
fun EmptyAppResults(searchQuery: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 148.dp)
            .padding(horizontal = 20.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        FocusGuardMark(size = 48.dp)
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = if (searchQuery.isBlank()) "No apps found on this phone" else "No apps match \"$searchQuery\"",
            style = MaterialTheme.typography.titleMedium,
            color = TextMuted
        )
    }
}

@Composable
fun AppIconBadge(packageName: String, appLabel: String, size: Dp = 40.dp) {
    val context = LocalContext.current
    var icon by remember(packageName) {
        mutableStateOf(AppIconBitmapCache.cached(packageName)?.asImageBitmap())
    }
    LaunchedEffect(packageName) {
        if (icon == null) {
            icon = AppIconBitmapCache.load(context, packageName)?.asImageBitmap()
        }
    }
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = Modifier
            .size(size)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape),
        contentAlignment = Alignment.Center
    ) {
        icon?.let { loadedIcon ->
            Image(
                bitmap = loadedIcon,
                contentDescription = "$appLabel icon",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().padding(4.dp)
            )
        } ?: run { FocusGuardMark(size = size * 0.62f) }
    }
}

@Composable
fun MindfulPauseCard(targetPackage: String, onCancel: () -> Unit, onProceed: () -> Unit) {
    val context = LocalContext.current
    val appLabel = remember(targetPackage) {
        runCatching {
            context.packageManager
                .getApplicationLabel(context.packageManager.getApplicationInfo(targetPackage, 0))
                .toString()
        }.getOrDefault(targetPackage)
    }
    var secondsLeft by remember(targetPackage) { mutableIntStateOf(15) }

    LaunchedEffect(targetPackage) {
        secondsLeft = 15
        while (secondsLeft > 0) {
            delay(1000L)
            secondsLeft--
        }
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = "Take a quick breath",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Do you really want to open $appLabel right now?",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onCancel,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) {
                    Text("Stay Focused")
                }
                OutlinedButton(
                    onClick = onProceed,
                    enabled = secondsLeft == 0,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) {
                    Text(
                        text = if (secondsLeft > 0) "Wait ${secondsLeft}s" else "Open (5m Pass)",
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                }
            }
        }
    }
}

@Composable
fun TimeAdjustRow(
    label: String,
    minutesFromMidnight: Int,
    enabled: Boolean,
    onAdjust: (Int) -> Unit,
    onTimeSelected: (Int) -> Unit
) {
    val context = LocalContext.current
    val fontScale = LocalDensity.current.fontScale
    val hours = minutesFromMidnight / 60
    val mins = minutesFromMidnight % 60
    val use24h = DateFormat.is24HourFormat(context)
    val formatted = formatMinuteOfDay(minutesFromMidnight, use24h)
    val openPicker = {
        TimePickerDialog(
            context,
            { _, hour, minute -> onTimeSelected(hour * 60 + minute) },
            hours,
            mins,
            use24h
        ).show()
    }

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val stackAdjusters = maxWidth < 340.dp || fontScale > 1.25f
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(label, fontWeight = FontWeight.Medium, fontSize = 13.sp, color = TextPrimary)
            Spacer(modifier = Modifier.height(4.dp))
            if (stackAdjusters) {
                Button(
                    onClick = openPicker,
                    enabled = enabled,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(formatted, style = TextStyle(fontFeatureSettings = "tnum"), maxLines = 1)
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { onAdjust(-30) },
                        enabled = enabled,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 44.dp)
                    ) { Text("-30m", fontSize = 12.sp) }
                    OutlinedButton(
                        onClick = { onAdjust(30) },
                        enabled = enabled,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 44.dp)
                    ) { Text("+30m", fontSize = 12.sp) }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = { onAdjust(-30) },
                        enabled = enabled,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) { Text("-30m", fontSize = 12.sp) }
                    Button(
                        onClick = openPicker,
                        enabled = enabled,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(formatted, style = TextStyle(fontFeatureSettings = "tnum"), maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { onAdjust(30) },
                        enabled = enabled,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) { Text("+30m", fontSize = 12.sp) }
                }
            }
        }
    }
}

@Composable
fun RecentInterventionCard(
    target: String,
    onViewInsights: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val isApp = remember(target) {
        runCatching { context.packageManager.getApplicationInfo(target, 0) }.isSuccess
    }
    val displayTitle = remember(target, isApp) {
        if (isApp) {
            runCatching {
                context.packageManager.getApplicationLabel(
                    context.packageManager.getApplicationInfo(target, 0)
                ).toString()
            }.getOrDefault(target)
        } else {
            target
        }
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isApp) {
                AppIconBadge(target, displayTitle, size = 36.dp)
            } else {
                FocusGuardMark(size = 36.dp)
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isApp) "$displayTitle was paused" else "Blocked site: $displayTitle",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "FocusGuard kept you on track.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                )
            }
            TextButton(onClick = onViewInsights) { Text("Stats") }
            TextButton(onClick = onDismiss) { Text("OK") }
        }
    }
}

@Composable
fun ContactChip(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 44.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(ElevatedBg)
            .border(0.75.dp, HairlineBorder, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun StatusLine(
    label: String,
    active: Boolean,
    activeLabel: String = "ON",
    inactiveLabel: String = "OFF"
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            modifier = Modifier.weight(1f).padding(end = 8.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = TextPrimary
        )
        Surface(
            shape = RoundedCornerShape(50),
            color = if (active) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.errorContainer
        ) {
            Text(
                text = if (active) activeLabel else inactiveLabel,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.labelSmall,
                color = if (active) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onErrorContainer
                },
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
    }
}

fun formatMinuteOfDay(minutes: Int, use24Hour: Boolean = false): String {
    val h = (minutes / 60).coerceIn(0, 23)
    val m = (minutes % 60).coerceIn(0, 59)
    if (use24Hour) {
        return String.format("%02d:%02d", h, m)
    }
    val period = if (h < 12) "AM" else "PM"
    val hour12 = when {
        h == 0 -> 12
        h > 12 -> h - 12
        else -> h
    }
    return String.format("%d:%02d %s", hour12, m, period)
}

fun formatDuration(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val hours = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    return String.format("%02d:%02d:%02d", hours, mins, secs)
}
