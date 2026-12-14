package com.focusguard.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.format.TextStyle as DateTextStyle
import java.util.Locale

@Composable
fun InsightsTab(
    audit: PermissionAudit,
    personalization: UserPersonalization,
    onRefreshAudit: () -> Unit,
    onOpenPersonalize: () -> Unit,
    onShowHelp: (AssistantTopic) -> Unit
) {
    val context = LocalContext.current
    var todayStats by remember { mutableStateOf(FocusStatsStore.getDailyStats(context)) }
    var weekStats by remember { mutableStateOf(FocusStatsStore.getLast7DaysStats(context)) }
    var streakDays by remember { mutableStateOf(FocusStatsStore.getCurrentStreakDays(context)) }
    var topApps by remember { mutableStateOf<List<AppUsageStat>>(emptyList()) }
    var appLabels by remember { mutableStateOf<Map<String, String>>(emptyMap()) }

    LaunchedEffect(audit.usageAccessGranted, todayStats.focusedMinutes, todayStats.blocksResisted) {
        withContext(Dispatchers.IO) {
            val today = FocusStatsStore.getDailyStats(context)
            val week = FocusStatsStore.getLast7DaysStats(context)
            val streak = FocusStatsStore.getCurrentStreakDays(context)
            val apps = FocusStatsStore.getTopTrackedApps(context).take(8)
            val pm = context.packageManager
            val labels = apps.associate { item ->
                val label = runCatching {
                    pm.getApplicationLabel(pm.getApplicationInfo(item.packageName, 0)).toString()
                }.getOrDefault(item.packageName)
                item.packageName to label
            }
            todayStats = today
            weekStats = week
            streakDays = streak
            topApps = apps
            appLabels = labels
        }
    }

    val goalMins = personalization.dailyGoalMinutes.coerceAtLeast(15)
    val goalProgress = (todayStats.focusedMinutes.toFloat() / goalMins.toFloat()).coerceIn(0f, 1f)
    val goalPct = ((todayStats.focusedMinutes * 100) / goalMins).coerceAtMost(999)

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isCompact = maxWidth < 380.dp

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 18.dp)
        ) {
            // 1. Daily Goal & Streak Hero Card
            item(key = "goal-summary") {
                SectionPanel {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Today's Focus Progress",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${todayStats.focusedMinutes} / ${goalMins} mins ($goalPct%)",
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = AccentCyan
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = "$streakDays-day streak",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        AssistantTipButton(
                            contentDesc = "Help with Insights and Tracking",
                            onClick = { onShowHelp(AssistantTopic.INSIGHTS_TRACKING) }
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { goalProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(50)),
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "\"${personalization.effectiveMotto}\"",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                        )
                        OutlinedButton(
                            onClick = onOpenPersonalize,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Edit Goal", fontSize = 12.sp)
                        }
                    }
                }
            }

            // 2. Key Counters Grid (responsive 2x2 or 4-across)
            item(key = "counters-grid") {
                val distractionMins = (todayStats.distractionMs / 60_000L).toInt()
                val cards = listOf(
                    Triple("Sessions", "${todayStats.sessionsCompleted}", "completed today"),
                    Triple("Blocked", "${todayStats.blocksResisted}", "temptations stopped"),
                    Triple("Shorts Exited", "${todayStats.shortsExited}", "reels closed"),
                    Triple("Sites / Usage", "${todayStats.dnsBlockedCount}", "${distractionMins}m tracked")
                )
                if (isCompact) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        cards.chunked(2).forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                pair.forEach { (title, value, sub) ->
                                    InsightStatCard(title, value, sub, Modifier.weight(1f))
                                }
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        cards.forEach { (title, value, sub) ->
                            InsightStatCard(title, value, sub, Modifier.weight(1f))
                        }
                    }
                }
            }

            // 3. 7-Day Focus History Bars
            item(key = "weekly-bars") {
                val maxMins = maxOf(goalMins, weekStats.maxOfOrNull { it.focusedMinutes } ?: 60)
                SectionPanel {
                    Text(
                        text = "Last 7 Days Focus",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "100% stored privately on your phone",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().height(128.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        weekStats.forEach { day ->
                            val ratio = (day.focusedMinutes.toFloat() / maxMins.toFloat()).coerceIn(0.05f, 1f)
                            val dayLabel = day.date.dayOfWeek.getDisplayName(DateTextStyle.SHORT, Locale.getDefault())
                                .take(3)
                            Column(
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Bottom
                            ) {
                                Text(
                                    text = "${day.focusedMinutes}m",
                                    fontSize = 10.sp,
                                    color = if (day.focusedMinutes >= goalMins) AccentEmerald else TextMuted,
                                    style = TextStyle(fontFeatureSettings = "tnum"),
                                    maxLines = 1
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth(0.68f),
                                    contentAlignment = Alignment.BottomCenter
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .fillMaxHeight(ratio)
                                            .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                                            .background(
                                                if (day.focusedMinutes >= goalMins) AccentEmerald
                                                else MaterialTheme.colorScheme.primary
                                            )
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(dayLabel, fontSize = 11.sp, color = TextMuted)
                            }
                        }
                    }
                }
            }

            // 4. Subject Breakdown (if any sessions logged)
            if (todayStats.subjectMinutes.isNotEmpty()) {
                item(key = "subject-breakdown") {
                    SectionPanel {
                        Text(
                            text = "Study Time by Subject",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        val totalSubjMins = todayStats.subjectMinutes.values.sum().coerceAtLeast(1)
                        todayStats.subjectMinutes.entries.sortedByDescending { it.value }.forEach { (subject, mins) ->
                            val frac = (mins.toFloat() / totalSubjMins.toFloat()).coerceIn(0.05f, 1f)
                            Column(modifier = Modifier.padding(vertical = 4.dp)) {
                                Row(modifier = Modifier.fillMaxWidth()) {
                                    Text(subject, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                    Text("${mins}m", style = MaterialTheme.typography.labelLarge, color = AccentCyan)
                                }
                                Spacer(modifier = Modifier.height(3.dp))
                                LinearProgressIndicator(
                                    progress = { frac },
                                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50))
                                )
                            }
                        }
                    }
                }
            }

            // 5. Per-App Usage Breakdown + Usage Access Prompt
            item(key = "app-usage-list") {
                SectionPanel {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Today's App Screen Time",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (audit.usageAccessGranted) {
                                    "Full OS screen-time tracking active"
                                } else {
                                    "Showing guard-tracked apps (enable Usage Access for all apps)"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = TextMuted
                            )
                        }
                    }

                    if (!audit.usageAccessGranted) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = "Unlock Full App Tracking & Banking-Safe Fallback",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Grants exact per-app screen time across all apps and keeps blocking active when Accessibility is paused for IRCTC or payment apps.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextMuted,
                                    modifier = Modifier.padding(top = 3.dp, bottom = 8.dp)
                                )
                                Button(
                                    onClick = {
                                        SystemGuardIntents.openUsageAccessSettings(context)
                                        onRefreshAudit()
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp)
                                ) {
                                    Text("Allow Usage Access (Optional)")
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    if (topApps.isEmpty()) {
                        Text(
                            text = "No app screen time logged yet today.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                    } else {
                        val maxAppMs = topApps.maxOf { it.totalForegroundMs }.coerceAtLeast(1L)
                        topApps.forEachIndexed { idx, app ->
                            val label = appLabels[app.packageName] ?: app.packageName
                            val mins = (app.totalForegroundMs / 60_000L).toInt()
                            val secs = ((app.totalForegroundMs % 60_000L) / 1000L).toInt()
                            val timeLabel = if (mins >= 60) "${mins / 60}h ${mins % 60}m" else if (mins > 0) "${mins}m" else "${secs}s"
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AppIconBadge(app.packageName, label, size = 34.dp)
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(modifier = Modifier.fillMaxWidth()) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = timeLabel,
                                            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                            color = TextPrimary
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(3.dp))
                                    LinearProgressIndicator(
                                        progress = { (app.totalForegroundMs.toFloat() / maxAppMs.toFloat()).coerceIn(0.04f, 1f) },
                                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(50))
                                    )
                                }
                            }
                            if (idx < topApps.lastIndex) {
                                HorizontalDivider(thickness = 0.5.dp, color = HairlineBorder)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InsightStatCard(
    title: String,
    value: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = PanelBg,
        border = BorderStroke(1.dp, HairlineBorder)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = TextMuted, maxLines = 1)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = value,
                fontSize = 22.sp,
                fontWeight = FontWeight.ExtraBold,
                style = TextStyle(fontFeatureSettings = "tnum"),
                color = AccentCyan,
                maxLines = 1
            )
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
