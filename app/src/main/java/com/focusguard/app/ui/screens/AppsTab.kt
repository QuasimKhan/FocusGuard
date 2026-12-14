package com.focusguard.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException

private enum class AppFilterTab(val label: String) {
    ALL("All"),
    BLOCKED("Blocked"),
    PAUSED("15s Pause"),
    OPEN("Open")
}

@Composable
fun AppsAndShortsTab(
    blockShorts: Boolean,
    isLocked: Boolean,
    appModesLocked: Boolean,
    requestConfirmation: ConfirmationRequester,
    onToggleShorts: (Boolean) -> Unit,
    onShowHelp: (AssistantTopic) -> Unit
) {
    val context = LocalContext.current
    var blockedSet by remember { mutableStateOf(FocusPrefs.getBlockedPackages(context)) }
    var pausedSet by remember { mutableStateOf(FocusPrefs.getPausedPackages(context)) }
    var searchQuery by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf(AppFilterTab.ALL) }

    var installedApps by remember { mutableStateOf(LaunchableAppInventory.cachedApps()) }
    var inventoryFailed by remember { mutableStateOf(false) }
    var inventoryRetry by remember { mutableIntStateOf(0) }

    LaunchedEffect(inventoryRetry) {
        if (installedApps == null) {
            inventoryFailed = false
            try {
                installedApps = LaunchableAppInventory.load(context)
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                inventoryFailed = true
            }
        }
    }

    val filteredApps = remember(searchQuery, installedApps, blockedSet, pausedSet, activeFilter) {
        val available = installedApps.orEmpty()
        val matching = available.filter { app ->
            val matchesQuery = searchQuery.isBlank() ||
                app.label.contains(searchQuery, ignoreCase = true) ||
                app.packageName.contains(searchQuery, ignoreCase = true)
            if (!matchesQuery) return@filter false
            when (activeFilter) {
                AppFilterTab.ALL -> true
                AppFilterTab.BLOCKED -> app.packageName in blockedSet
                AppFilterTab.PAUSED -> app.packageName in pausedSet
                AppFilterTab.OPEN -> app.packageName !in blockedSet && app.packageName !in pausedSet
            }
        }
        matching.sortedWith(
            compareBy<AppEntry> { app ->
                when {
                    blockedSet.contains(app.packageName) -> 0
                    pausedSet.contains(app.packageName) -> 1
                    else -> 2
                }
            }.thenBy { it.label.lowercase() }
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val stackModeChips = maxWidth < 375.dp || LocalDensity.current.fontScale > 1.25f

        Column(modifier = Modifier.fillMaxSize()) {
            SectionPanel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
                        Text(
                            text = "Block Short Videos & Reels",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp,
                            color = TextPrimary
                        )
                        Text(
                            text = "Closes YouTube Shorts, Instagram & Facebook Reels while keeping normal videos and chats open",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                    }
                    AssistantTipButton(
                        contentDesc = "Help with app rules and Shorts filter",
                        onClick = { onShowHelp(AssistantTopic.APPS_AND_SHORTS) }
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Switch(
                        checked = blockShorts,
                        enabled = !isLocked || !blockShorts,
                        onCheckedChange = onToggleShorts
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = {
                    Text("Search apps (${blockedSet.size} blocked, ${pausedSet.size} paused)")
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AppFilterTab.entries.forEach { tab ->
                    val countLabel = when (tab) {
                        AppFilterTab.ALL -> tab.label
                        AppFilterTab.BLOCKED -> "${tab.label} (${blockedSet.size})"
                        AppFilterTab.PAUSED -> "${tab.label} (${pausedSet.size})"
                        AppFilterTab.OPEN -> tab.label
                    }
                    FilterChip(
                        selected = activeFilter == tab,
                        onClick = { activeFilter = tab },
                        label = { Text(countLabel, fontSize = 12.sp, maxLines = 1) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (installedApps == null && inventoryFailed) {
                    item(key = "apps-load-error") {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("Could not load installed apps.", color = TextMuted)
                            TextButton(onClick = { inventoryRetry++ }) { Text("Try again") }
                        }
                    }
                } else if (installedApps == null) {
                    item(key = "apps-loading") {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(24.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text("Loading your apps…", color = TextMuted)
                        }
                    }
                } else if (filteredApps.isEmpty()) {
                    item(key = "empty-app-results") { EmptyAppResults(searchQuery) }
                } else {
                    items(filteredApps, key = { it.packageName }) { app ->
                        val isExemptBanking = BuiltInCompatibilityPackages.contains(app.packageName)
                        val currentMode = when {
                            isExemptBanking -> FocusPrefs.APP_MODE_OPEN
                            blockedSet.contains(app.packageName) -> FocusPrefs.APP_MODE_BLOCKED
                            pausedSet.contains(app.packageName) -> FocusPrefs.APP_MODE_PAUSE
                            else -> FocusPrefs.APP_MODE_OPEN
                        }

                        Column(modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AppIconBadge(packageName = app.packageName, appLabel = app.label)
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
                                    Text(
                                        text = app.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val modeDescription = when {
                                        isExemptBanking -> "Protected banking / railway app (always open)"
                                        currentMode == FocusPrefs.APP_MODE_BLOCKED -> "Blocked"
                                        currentMode == FocusPrefs.APP_MODE_PAUSE -> "15s Pause before opening"
                                        else -> "Open anytime"
                                    }
                                    val modeDescriptionColor = when {
                                        isExemptBanking -> AccentEmerald
                                        currentMode == FocusPrefs.APP_MODE_BLOCKED -> MaterialTheme.colorScheme.error
                                        currentMode == FocusPrefs.APP_MODE_PAUSE -> MaterialTheme.colorScheme.tertiary
                                        else -> TextMuted
                                    }
                                    Text(
                                        text = modeDescription,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = modeDescriptionColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (!stackModeChips && !isExemptBanking) {
                                    ModeChipsRow(
                                        app = app,
                                        currentMode = currentMode,
                                        appModesLocked = appModesLocked,
                                        fillWidth = false,
                                        requestConfirmation = requestConfirmation,
                                        onModeSaved = {
                                            blockedSet = FocusPrefs.getBlockedPackages(context)
                                            pausedSet = FocusPrefs.getPausedPackages(context)
                                        }
                                    )
                                } else if (isExemptBanking) {
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = MaterialTheme.colorScheme.secondaryContainer
                                    ) {
                                        Text(
                                            text = "Safe",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                            if (stackModeChips && !isExemptBanking) {
                                Spacer(modifier = Modifier.height(6.dp))
                                ModeChipsRow(
                                    app = app,
                                    currentMode = currentMode,
                                    appModesLocked = appModesLocked,
                                    fillWidth = true,
                                    requestConfirmation = requestConfirmation,
                                    onModeSaved = {
                                        blockedSet = FocusPrefs.getBlockedPackages(context)
                                        pausedSet = FocusPrefs.getPausedPackages(context)
                                    }
                                )
                            }
                        }
                        HorizontalDivider(thickness = 0.5.dp, color = HairlineBorder)
                    }
                }
            }
        }
    }
}

@Composable
private fun ModeChipsRow(
    app: AppEntry,
    currentMode: Int,
    appModesLocked: Boolean,
    fillWidth: Boolean,
    requestConfirmation: ConfirmationRequester,
    onModeSaved: () -> Unit
) {
    val context = LocalContext.current
    Row(
        modifier = if (fillWidth) Modifier.fillMaxWidth() else Modifier,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        val modes = listOf(
            FocusPrefs.APP_MODE_OPEN to "Open",
            FocusPrefs.APP_MODE_PAUSE to "15s",
            FocusPrefs.APP_MODE_BLOCKED to "Block"
        )
        modes.forEach { (mode, label) ->
            val selected = currentMode == mode
            val canSelect = !appModesLocked || mode >= currentMode
            val chipBg = when {
                selected && mode == FocusPrefs.APP_MODE_BLOCKED ->
                    MaterialTheme.colorScheme.errorContainer
                selected && mode == FocusPrefs.APP_MODE_PAUSE ->
                    MaterialTheme.colorScheme.tertiaryContainer
                selected -> MaterialTheme.colorScheme.primaryContainer
                else -> Color.Transparent
            }
            val chipText = when {
                selected && mode == FocusPrefs.APP_MODE_BLOCKED ->
                    MaterialTheme.colorScheme.onErrorContainer
                selected && mode == FocusPrefs.APP_MODE_PAUSE ->
                    MaterialTheme.colorScheme.onTertiaryContainer
                selected -> MaterialTheme.colorScheme.onPrimaryContainer
                canSelect -> TextMuted
                else -> TextMuted.copy(alpha = 0.45f)
            }
            val baseModifier = if (fillWidth) {
                Modifier.weight(1f).defaultMinSize(minHeight = 44.dp)
            } else {
                Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 44.dp)
            }
            Box(
                modifier = baseModifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(chipBg)
                    .border(
                        1.dp,
                        if (selected) chipText.copy(alpha = 0.5f) else HairlineBorder,
                        RoundedCornerShape(8.dp)
                    )
                    .clickable(enabled = canSelect) {
                        val applyMode = {
                            FocusPrefs.setAppMode(context, app.packageName, mode)
                            onModeSaved()
                        }
                        if (mode > currentMode) {
                            val effect = if (mode == FocusPrefs.APP_MODE_BLOCKED) {
                                "${app.label} will stay blocked whenever protection is on."
                            } else {
                                "Opening ${app.label} will ask you to wait 15 seconds first."
                            }
                            requestConfirmation(
                                "${if (mode == FocusPrefs.APP_MODE_BLOCKED) "Block" else "Pause"} ${app.label}?",
                                effect,
                                "Save rule",
                                applyMode
                            )
                        } else {
                            applyMode()
                        }
                    }
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = chipText,
                    maxLines = 1
                )
            }
        }
    }
}
