package com.focusguard.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class AssistantTopic {
    SETUP_OVERVIEW,
    APP_GUARD,
    RESTRICTED_SETTINGS,
    APPS_AND_SHORTS,
    WEB_BLOCKER,
    STUDY_TIMER,
    DAILY_STUDY_HOURS,
    STRICT_LOCK,
    SYSTEM_ARMOR,
    INSIGHTS_TRACKING,
    BANKING_COMPAT
}

private data class AssistantGuide(
    val title: String,
    val subtitle: String,
    val bullets: List<String>
)

private fun guideFor(topic: AssistantTopic): AssistantGuide = when (topic) {
    AssistantTopic.SETUP_OVERVIEW -> AssistantGuide(
        title = "Why a quick setup helps you",
        subtitle = "FocusGuard needs a few phone permissions to stay reliable.",
        bullets = listOf(
            "App & Screen Guard notices when you open a blocked app or Reels so it can pause them right away.",
            "Background & Uninstall protection stop impulsive force-stops or resets while you are focusing.",
            "Everything runs 100% privately on your phone — nothing is uploaded or tracked."
        )
    )
    AssistantTopic.APP_GUARD -> AssistantGuide(
        title = "How App & Screen Guard works",
        subtitle = "Your automatic shield against distracting apps.",
        bullets = listOf(
            "Detects when you open apps you chose to block or pause.",
            "Closes Shorts and Reels while letting you watch normal videos and reply to messages.",
            "Protects FocusGuard from being force-stopped or uninstalled while your focus lock is active."
        )
    )
    AssistantTopic.RESTRICTED_SETTINGS -> AssistantGuide(
        title = "Why Android shows 'Restricted setting'",
        subtitle = "Extra Android security for apps installed outside Google Play.",
        bullets = listOf(
            "Tap 'Open App Info' below to open FocusGuard's settings page.",
            "Tap the 3-dot menu at the top right corner of that page.",
            "Tap 'Allow restricted settings', then come back here and turn on App & Screen Guard."
        )
    )
    AssistantTopic.APPS_AND_SHORTS -> AssistantGuide(
        title = "Choosing Open, 15s Pause, or Block",
        subtitle = "Pick the right level of control for each app.",
        bullets = listOf(
            "Open: Use the app normally anytime.",
            "15s Pause: Gives you a calm 15-second pause before granting a 5-minute pass.",
            "Block: Keeps the app completely paused until you change the rule or your study hours end.",
            "FocusGuard avoids inspecting supported banking, payment, and railway apps, but they may still reject an enabled Accessibility service."
        )
    )
    AssistantTopic.WEB_BLOCKER -> AssistantGuide(
        title = "How Website Blocker keeps you safe",
        subtitle = "Blocks adult websites and distracting domains across browsers.",
        bullets = listOf(
            "Uses a private on-device filter — your browsing history never leaves your phone.",
            "Automatically catches mirror domains and custom keywords using *wildcards* (like *shorts*).",
            "Tip: You can add any site or keyword below anytime."
        )
    )
    AssistantTopic.STUDY_TIMER -> AssistantGuide(
        title = "Using Focus Timer",
        subtitle = "Lock in for a single uninterrupted study session.",
        bullets = listOf(
            "Pick 25, 50, or 90 minutes depending on your study block.",
            "Turn on 'Keep distractions locked' so you cannot cancel the timer early or change app rules.",
            "Completed sessions add to your daily focus score automatically."
        )
    )
    AssistantTopic.DAILY_STUDY_HOURS -> AssistantGuide(
        title = "Setting Daily Study Hours",
        subtitle = "Automatic focus every day without needing to remember.",
        bullets = listOf(
            "Choose a Start Time and End Time — overnight schedules (like 10 PM to 6 AM) work too.",
            "Select the apps you want locked only during these hours.",
            "Outside your study hours, those apps open normally again."
        )
    )
    AssistantTopic.STRICT_LOCK -> AssistantGuide(
        title = "Strict Focus Lock & Wait Timer",
        subtitle = "Stops impulse uninstalls, force-stops, and rule changes.",
        bullets = listOf(
            "When locked, nobody can turn off shields, force-stop FocusGuard, or uninstall it.",
            "To unlock, you must start the Wait Timer and let the full countdown reach zero.",
            "You can still add MORE apps or websites while locked, just never remove them."
        )
    )
    AssistantTopic.SYSTEM_ARMOR -> AssistantGuide(
        title = "Keeping FocusGuard reliable",
        subtitle = "Phone makers sometimes pause background apps to save battery.",
        bullets = listOf(
            "Allowing Background Protection prevents your phone from putting FocusGuard to sleep.",
            "Uninstall Protection adds an extra warning if someone tries to turn off protection.",
            "If all green checks are ON, your protection stays active even after restarting your phone."
        )
    )
    AssistantTopic.INSIGHTS_TRACKING -> AssistantGuide(
        title = "Private On-Device Insights",
        subtitle = "See how your focus grows without sending anything to the cloud.",
        bullets = listOf(
            "FocusGuard tracks study sessions, blocks resisted, Shorts closed, and DNS blocks locally.",
            "Granting optional Usage Access unlocks exact screen time across every app on your phone.",
            "Hit your daily focus goal consistently to build a multi-day streak."
        )
    )
    AssistantTopic.BANKING_COMPAT -> AssistantGuide(
        title = "Using IRCTC & Payment Apps Smoothly",
        subtitle = "Why some financial apps alert on Accessibility and how FocusGuard handles it.",
        bullets = listOf(
            "FocusGuard automatically scopes Accessibility away from built-in railway, UPI, and banking apps.",
            "Strict apps like IRCTC Rail Connect check whether any third-party Accessibility service is enabled at all.",
            "Use 'Banking / Travel Pause' (and optional Usage Access + Overlay fallback) to run IRCTC or payments cleanly, then restore full guard."
        )
    )
}

@Composable
fun ShieldHeroIllustration(modifier: Modifier = Modifier) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val container = MaterialTheme.colorScheme.primaryContainer
    val surface = MaterialTheme.colorScheme.surface
    Canvas(modifier = modifier.size(120.dp)) {
        val w = size.width
        val h = size.height
        val center = Offset(w / 2f, h / 2f)

        drawCircle(
            color = container.copy(alpha = 0.65f),
            radius = w * 0.48f,
            center = center
        )
        drawCircle(
            color = primary.copy(alpha = 0.16f),
            radius = w * 0.39f,
            center = center
        )

        val shield = Path().apply {
            moveTo(w * 0.50f, h * 0.16f)
            lineTo(w * 0.78f, h * 0.27f)
            lineTo(w * 0.76f, h * 0.56f)
            cubicTo(w * 0.74f, h * 0.72f, w * 0.62f, h * 0.81f, w * 0.50f, h * 0.86f)
            cubicTo(w * 0.38f, h * 0.81f, w * 0.26f, h * 0.72f, w * 0.24f, h * 0.56f)
            lineTo(w * 0.22f, h * 0.27f)
            close()
        }
        drawPath(path = shield, color = surface)
        drawPath(
            path = shield,
            color = primary,
            style = Stroke(width = w * 0.045f, join = StrokeJoin.Round)
        )

        val check = Path().apply {
            moveTo(w * 0.38f, h * 0.51f)
            lineTo(w * 0.47f, h * 0.60f)
            lineTo(w * 0.64f, h * 0.41f)
        }
        drawPath(
            path = check,
            color = secondary,
            style = Stroke(width = w * 0.055f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

@Composable
fun AssistantTopicIllustration(topic: AssistantTopic, modifier: Modifier = Modifier) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val container = MaterialTheme.colorScheme.primaryContainer
    val surface = MaterialTheme.colorScheme.surface
    Canvas(modifier = modifier.size(72.dp)) {
        val w = size.width
        val h = size.height
        drawCircle(color = container, radius = w * 0.46f, center = Offset(w / 2f, h / 2f))
        when (topic) {
            AssistantTopic.STUDY_TIMER, AssistantTopic.DAILY_STUDY_HOURS -> {
                drawCircle(
                    color = primary,
                    radius = w * 0.27f,
                    center = Offset(w / 2f, h / 2f),
                    style = Stroke(width = w * 0.06f)
                )
                drawLine(
                    color = secondary,
                    start = Offset(w * 0.50f, h * 0.50f),
                    end = Offset(w * 0.50f, h * 0.33f),
                    strokeWidth = w * 0.055f,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = tertiary,
                    start = Offset(w * 0.50f, h * 0.50f),
                    end = Offset(w * 0.63f, h * 0.56f),
                    strokeWidth = w * 0.055f,
                    cap = StrokeCap.Round
                )
            }
            AssistantTopic.WEB_BLOCKER -> {
                drawRoundRect(
                    color = surface,
                    topLeft = Offset(w * 0.24f, h * 0.28f),
                    size = Size(w * 0.52f, h * 0.44f),
                    cornerRadius = CornerRadius(w * 0.08f, w * 0.08f)
                )
                drawRoundRect(
                    color = primary,
                    topLeft = Offset(w * 0.24f, h * 0.28f),
                    size = Size(w * 0.52f, h * 0.44f),
                    cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
                    style = Stroke(width = w * 0.045f)
                )
                drawCircle(
                    color = secondary,
                    radius = w * 0.11f,
                    center = Offset(w * 0.50f, h * 0.52f),
                    style = Stroke(width = w * 0.045f)
                )
            }
            AssistantTopic.APPS_AND_SHORTS -> {
                drawRoundRect(
                    color = primary,
                    topLeft = Offset(w * 0.26f, h * 0.24f),
                    size = Size(w * 0.20f, h * 0.20f),
                    cornerRadius = CornerRadius(w * 0.05f, w * 0.05f)
                )
                drawRoundRect(
                    color = secondary,
                    topLeft = Offset(w * 0.54f, h * 0.24f),
                    size = Size(w * 0.20f, h * 0.20f),
                    cornerRadius = CornerRadius(w * 0.05f, w * 0.05f)
                )
                drawRoundRect(
                    color = tertiary,
                    topLeft = Offset(w * 0.26f, h * 0.52f),
                    size = Size(w * 0.20f, h * 0.20f),
                    cornerRadius = CornerRadius(w * 0.05f, w * 0.05f)
                )
                drawRoundRect(
                    color = primary.copy(alpha = 0.5f),
                    topLeft = Offset(w * 0.54f, h * 0.52f),
                    size = Size(w * 0.20f, h * 0.20f),
                    cornerRadius = CornerRadius(w * 0.05f, w * 0.05f)
                )
            }
            else -> {
                val shield = Path().apply {
                    moveTo(w * 0.50f, h * 0.22f)
                    lineTo(w * 0.72f, h * 0.31f)
                    lineTo(w * 0.70f, h * 0.55f)
                    cubicTo(w * 0.68f, h * 0.68f, w * 0.58f, h * 0.75f, w * 0.50f, h * 0.78f)
                    cubicTo(w * 0.42f, h * 0.75f, w * 0.32f, h * 0.68f, w * 0.30f, h * 0.55f)
                    lineTo(w * 0.28f, h * 0.31f)
                    close()
                }
                drawPath(shield, color = surface)
                drawPath(shield, color = primary, style = Stroke(width = w * 0.05f, join = StrokeJoin.Round))
            }
        }
    }
}

@Composable
fun StudyTimerRing(
    progress: Float,
    remainingText: String,
    subtitleText: String,
    modifier: Modifier = Modifier
) {
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val activeColor = MaterialTheme.colorScheme.primary
    Box(
        modifier = modifier.fillMaxWidth().padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier.size(164.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.size(164.dp)) {
                val stroke = 12.dp.toPx()
                val inset = stroke / 2f
                val arcSize = Size(size.width - stroke, size.height - stroke)
                drawArc(
                    color = trackColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
                drawArc(
                    color = activeColor,
                    startAngle = -90f,
                    sweepAngle = 360f * progress.coerceIn(0f, 1f),
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = remainingText,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.ExtraBold,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = subtitleText,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
fun AssistantTipButton(
    contentDesc: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .semantics { contentDescription = contentDesc },
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
            modifier = Modifier.size(26.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = "?",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssistantHelpSheet(
    topic: AssistantTopic,
    onDismiss: () -> Unit
) {
    val guide = guideFor(topic)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AssistantTopicIllustration(topic = topic)
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = guide.title,
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
                color = TextPrimary
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = guide.subtitle,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                color = TextMuted
            )
            Spacer(modifier = Modifier.height(16.dp))
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                guide.bullets.forEachIndexed { index, bullet ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${index + 1}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = bullet,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(18.dp))
            Button(
                onClick = onDismiss,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Text("Got it", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
