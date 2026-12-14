package com.focusguard.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PersonalizationSheet(
    initial: UserPersonalization,
    onDismiss: () -> Unit,
    onSaved: (UserPersonalization) -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var displayName by remember { mutableStateOf(initial.displayName) }
    var profileType by remember { mutableStateOf(initial.profileType) }
    var goalMins by remember { mutableIntStateOf(initial.dailyGoalMinutes) }
    var motto by remember { mutableStateOf(initial.personalMotto) }
    var tone by remember { mutableStateOf(initial.coachingTone) }
    var toolboxPackages by remember { mutableStateOf(initial.studyToolboxPackages) }
    var dailyDigest by remember { mutableStateOf(initial.dailyDigestEnabled) }
    var allowBankingDuringStrict by remember { mutableStateOf(initial.allowBankingPauseDuringStrictLock) }
    var showToolboxPicker by remember { mutableStateOf(false) }

    var installedApps by remember { mutableStateOf(LaunchableAppInventory.cachedApps()) }
    LaunchedEffect(showToolboxPicker) {
        if (showToolboxPicker && installedApps == null) {
            installedApps = runCatching { LaunchableAppInventory.load(context) }.getOrNull()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Personalize FocusGuard",
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary
            )
            Text(
                text = "Tailor goals, coaching tone, and study shortcuts to your daily routine.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted
            )

            OutlinedTextField(
                value = displayName,
                onValueChange = { displayName = it.take(32) },
                label = { Text("Your name (optional)") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Text("Who are you focusing as?", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FocusProfileType.entries.forEach { type ->
                    FilterChip(
                        selected = profileType == type,
                        onClick = {
                            val hadDefaultGoal = goalMins == profileType.defaultGoalMinutes
                            profileType = type
                            if (hadDefaultGoal) goalMins = type.defaultGoalMinutes
                        },
                        label = { Text(type.label, fontSize = 12.sp) }
                    )
                }
            }

            Text(
                text = "Daily Focus Goal: ${goalMins} mins (${String.format("%.1f", goalMins / 60f)}h)",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(60, 90, 120, 180, 240, 360).forEach { mins ->
                    FilterChip(
                        selected = goalMins == mins,
                        onClick = { goalMins = mins },
                        label = { Text("${mins}m", fontSize = 12.sp) }
                    )
                }
            }

            OutlinedTextField(
                value = motto,
                onValueChange = { motto = it.take(120) },
                label = { Text("Personal focus reminder / motto") },
                placeholder = { Text(profileType.defaultMotto) },
                maxLines = 2,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Text("Reminder & Overlay Tone", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                CoachingTone.entries.forEach { option ->
                    val selected = tone == option
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f) else ElevatedBg,
                        border = BorderStroke(
                            1.dp,
                            if (selected) MaterialTheme.colorScheme.primary else HairlineBorder
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { tone = option }
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                            Text(option.label, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                            Text(option.description, style = MaterialTheme.typography.bodySmall, color = TextMuted)
                        }
                    }
                }
            }

            HorizontalDivider(thickness = 0.5.dp, color = HairlineBorder)

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = "Study Toolbox Apps (${toolboxPackages.size})",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary
                    )
                    Text(
                        text = "Blocked-app screen offers a 1-tap jump into your chosen study app (e.g., PDF reader, Notes).",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }
                OutlinedButton(onClick = { showToolboxPicker = !showToolboxPicker }) {
                    Text(if (showToolboxPicker) "Hide" else "Choose")
                }
            }

            if (showToolboxPicker) {
                val apps = installedApps.orEmpty()
                if (apps.isEmpty()) {
                    Text("Loading apps…", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        apps.sortedBy { it.packageName !in toolboxPackages }.forEach { app ->
                            val picked = app.packageName in toolboxPackages
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        val next = toolboxPackages.toMutableSet()
                                        if (!next.add(app.packageName)) next.remove(app.packageName)
                                        toolboxPackages = next
                                    }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = picked,
                                    onCheckedChange = {
                                        val next = toolboxPackages.toMutableSet()
                                        if (it) next.add(app.packageName) else next.remove(app.packageName)
                                        toolboxPackages = next
                                    }
                                )
                                AppIconBadge(app.packageName, app.label, size = 28.dp)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = app.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text("Daily Focus Recap alerts", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    Text("Include summary notifications in your selected coaching tone", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                }
                Switch(checked = dailyDigest, onCheckedChange = { dailyDigest = it })
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text("Allow Banking Pause during Strict Lock", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    Text("Lets you use IRCTC/payments pause even while Strict Lock is active", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                }
                Switch(checked = allowBankingDuringStrict, onCheckedChange = { allowBankingDuringStrict = it })
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) { Text("Cancel") }
                Button(
                    onClick = {
                        val updated = UserPersonalization(
                            displayName = displayName.trim(),
                            profileType = profileType,
                            dailyGoalMinutes = goalMins,
                            personalMotto = motto.trim(),
                            coachingTone = tone,
                            studyToolboxPackages = toolboxPackages,
                            dailyDigestEnabled = dailyDigest,
                            allowBankingPauseDuringStrictLock = allowBankingDuringStrict
                        )
                        PersonalizationPrefs.save(context, updated)
                        onSaved(updated)
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1.4f).heightIn(min = 48.dp)
                ) { Text("Save Profile", fontWeight = FontWeight.Bold) }
            }
        }
    }
}
