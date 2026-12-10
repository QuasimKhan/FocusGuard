package com.focusguard.app

import android.app.Activity
import android.content.Intent
import android.net.VpnService
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun FocusDashboard(
    audit: PermissionAudit,
    blockedBannerPkg: String?,
    frictionPkg: String?,
    onDismissBanner: () -> Unit,
    onDismissFriction: () -> Unit,
    onEnableUnrestrictedBattery: () -> Unit,
    onEnableAutoStart: () -> Unit,
    onRequestRecovery: () -> Unit
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var selectedTab by remember { mutableIntStateOf(0) }
    var masterActive by remember { mutableStateOf(FocusPrefs.isEnforcementActive(context)) }
    var blockShorts by remember { mutableStateOf(FocusPrefs.isShortsBlocked(context)) }
    var vpnActive by remember { mutableStateOf(FocusPrefs.isVpnEnabled(context)) }
    var vpnTunnelRunning by remember { mutableStateOf(DnsVpnService.isTunnelActive) }
    var staticDomainCount by remember { mutableIntStateOf(0) }

    var lockState by remember { mutableIntStateOf(FocusPrefs.getLockState(context)) }
    var cooldownRemainingMs by remember {
        mutableLongStateOf(FocusPrefs.getRemainingCooldownMs(context))
    }
    var pomoRemainingMs by remember {
        mutableLongStateOf(FocusPrefs.getPomodoroRemainingMs(context))
    }
    var isProtectionLocked by remember {
        mutableStateOf(FocusPrefs.isProtectionLocked(context))
    }
    var appModesLocked by remember {
        mutableStateOf(
            FocusPrefs.isStrictLockActive(context) ||
                FocusPrefs.isPomodoroLockCurrentlyActive(context)
        )
    }

    var availableUpdate by remember { mutableStateOf<ReleaseUpdate?>(null) }
    var pendingConfirmation by remember { mutableStateOf<ConfirmationPrompt?>(null) }
    var activeHelpTopic by remember { mutableStateOf<AssistantTopic?>(null) }

    val requestConfirmation: ConfirmationRequester = { title, message, confirmLabel, action ->
        pendingConfirmation = ConfirmationPrompt(
            title = title,
            message = message,
            confirmLabel = confirmLabel,
            pendingAction = PendingUserAction(action)
        )
    }

    var toggleFeedbackText by remember { mutableStateOf<String?>(null) }
    var toggleFeedbackIsPositive by remember { mutableStateOf(true) }
    var toggleFeedbackTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(toggleFeedbackTick) {
        if (toggleFeedbackTick > 0) {
            delay(3200L)
            toggleFeedbackText = null
        }
    }

    LaunchedEffect(Unit) {
        staticDomainCount = withContext(Dispatchers.IO) { DomainBlocklist.ensureLoaded(context) }
        val res = UpdateChecker.checkForUpdate(context, force = false)
        if (res is UpdateCheckResult.UpdateAvailable) {
            availableUpdate = res.update
            FocusNotifier.sendUpdateNotification(context, res.update)
        }
    }

    // Lifecycle-aware 1-second ticker (automatically pauses when backgrounded).
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                cooldownRemainingMs = FocusPrefs.getRemainingCooldownMs(context)
                lockState = FocusPrefs.getLockState(context)
                pomoRemainingMs = FocusPrefs.getPomodoroRemainingMs(context)
                isProtectionLocked = FocusPrefs.isProtectionLocked(context)
                appModesLocked = FocusPrefs.isStrictLockActive(context) ||
                    FocusPrefs.isPomodoroLockCurrentlyActive(context)
                masterActive = FocusPrefs.isEnforcementActive(context)
                vpnActive = FocusPrefs.isVpnEnabled(context)
                vpnTunnelRunning = DnsVpnService.isTunnelActive
                delay(1000L)
            }
        }
    }

    val vpnPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        VpnConsentGate.onAuthorizationResult(result.resultCode, Activity.RESULT_OK) {
            val authorizationGranted = runCatching { VpnService.prepare(context) == null }.getOrDefault(false)
            if (VpnStartupPolicy.shouldStart(
                    masterActive = FocusPrefs.isMasterActive(context),
                    vpnConfigured = FocusPrefs.isVpnEnabled(context),
                    authorizationGranted = authorizationGranted
                )
            ) {
                runCatching { context.startForegroundService(Intent(context, DnsVpnService::class.java)) }
            }
        }
    }

    fun applyMasterToggle(requestedActive: Boolean) {
        val accepted = FocusPrefs.setMasterActive(context, requestedActive)
        masterActive = FocusPrefs.isMasterActive(context)
        if (!accepted) {
            toggleFeedbackText = "Protection stays on until the active lock ends."
            toggleFeedbackIsPositive = false
            toggleFeedbackTick++
            return
        }
        FocusAccessibilityService.requestMasterStateRefresh()
        if (requestedActive) {
            val vpnConfigured = FocusPrefs.isVpnEnabled(context)
            val authorizationGranted = runCatching { VpnService.prepare(context) == null }.getOrDefault(false)
            if (vpnConfigured && VpnStartupPolicy.shouldStart(
                    masterActive = true,
                    vpnConfigured = vpnConfigured,
                    authorizationGranted = authorizationGranted
                )
            ) {
                val startResult = runCatching {
                    context.startForegroundService(Intent(context, DnsVpnService::class.java))
                }
                vpnTunnelRunning = DnsVpnService.isTunnelActive
                if (startResult.isFailure) {
                    toggleFeedbackText = "Protection is on, but the Website Blocker could not start. Open Websites to retry."
                    toggleFeedbackIsPositive = false
                } else {
                    toggleFeedbackText = "Protection ON — your saved app, Shorts, and Website rules have resumed."
                    toggleFeedbackIsPositive = true
                }
            } else if (vpnConfigured) {
                vpnTunnelRunning = false
                toggleFeedbackText = "Protection is on. The Website Blocker needs VPN permission; open Websites to resume it."
                toggleFeedbackIsPositive = false
            } else {
                toggleFeedbackText = "Protection ON — your saved app and Shorts rules have resumed."
                toggleFeedbackIsPositive = true
            }
        } else {
            val pauseIntent = Intent(context, DnsVpnService::class.java).apply {
                action = DnsVpnService.ACTION_MASTER_PAUSE
            }
            val pauseResult = runCatching { context.startService(pauseIntent) }
            vpnTunnelRunning = false
            toggleFeedbackText = if (pauseResult.isSuccess) {
                "Protection paused — app, Shorts, Website, and lock enforcement are off. Your settings are saved."
            } else {
                "Protection paused, but the Website Blocker may need to be stopped manually."
            }
            toggleFeedbackIsPositive = false
        }
        toggleFeedbackTick++
    }

    fun handleMasterToggle(requestedActive: Boolean) {
        if (requestedActive == masterActive) return
        if (requestedActive) {
            requestConfirmation(
                "Turn on FocusGuard protection?",
                "Your blocked apps, Shorts filter, and enabled Website Blocker will start protecting you.",
                "Turn on"
            ) { applyMasterToggle(true) }
        } else {
            applyMasterToggle(false)
        }
    }

    fun toggleVpn(enable: Boolean) {
        if (!enable && isProtectionLocked) return
        if (enable) {
            FocusPrefs.setVpnEnabled(context, true)
            vpnActive = true
            if (!masterActive) {
                vpnTunnelRunning = false
                return
            }
            val prepIntent = runCatching { VpnService.prepare(context) }.getOrNull()
            if (prepIntent != null) {
                vpnPermissionLauncher.launch(prepIntent)
            } else {
                if (VpnStartupPolicy.shouldStart(
                        masterActive = masterActive,
                        vpnConfigured = FocusPrefs.isVpnEnabled(context),
                        authorizationGranted = true
                    )
                ) {
                    runCatching { context.startForegroundService(Intent(context, DnsVpnService::class.java)) }
                }
            }
        } else {
            FocusPrefs.setVpnEnabled(context, false)
            val stopIntent = Intent(context, DnsVpnService::class.java).apply {
                action = DnsVpnService.ACTION_STOP
            }
            runCatching { context.startService(stopIntent) }
            vpnActive = false
            vpnTunnelRunning = false
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .imePadding()
            .padding(horizontal = 16.dp)
    ) {
        val compactDashboard = maxHeight < 620.dp || LocalDensity.current.fontScale > 1.3f
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(vertical = if (compactDashboard) 6.dp else 10.dp)
        ) {
            val statusColor = when {
                !masterActive -> AccentAmber
                isProtectionLocked -> AccentCyan
                else -> AccentEmerald
            }
            val statusBadgeText = when {
                !masterActive -> "PROTECTION PAUSED"
                lockState == FocusPrefs.LOCK_COOLING_DOWN ->
                    "WAIT TIMER · ${formatDuration(cooldownRemainingMs)}"
                pomoRemainingMs > 0L ->
                    "STUDY TIMER · ${formatDuration(pomoRemainingMs)}"
                FocusPrefs.isStudyWindowCurrentlyActive(context) ->
                    "STUDY HOURS · LOCKED"
                lockState == FocusPrefs.LOCK_ENGAGED ->
                    "STRICT LOCK · ACTIVE"
                masterActive -> "PROTECTION ON"
                else -> "PROTECTION PAUSED"
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = PanelBg,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (masterActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.4f) else HairlineBorder
                )
            ) {
                Column(
                    modifier = Modifier.padding(
                        horizontal = 14.dp,
                        vertical = if (compactDashboard) 9.dp else 14.dp
                    )
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FocusGuardMark(size = if (compactDashboard) 36.dp else 40.dp)
                        Spacer(modifier = Modifier.width(10.dp))
                        BoxWithConstraints(modifier = Modifier.weight(1f)) {
                            val compactHeader = maxWidth < 210.dp || LocalDensity.current.fontScale > 1.2f
                            Column {
                                if (compactHeader) {
                                    Text(
                                        text = "FocusGuard",
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = (-0.5).sp,
                                        color = TextPrimary
                                    )
                                    Text("by ECN™", fontSize = 10.sp, color = AccentCyan)
                                } else {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = "FocusGuard",
                                            fontSize = 22.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            letterSpacing = (-0.5).sp,
                                            color = TextPrimary
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = ElevatedBg,
                                            border = BorderStroke(0.75.dp, HairlineBorder)
                                        ) {
                                            Text(
                                                text = "by ECN™",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = AccentCyan,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(if (compactDashboard) 4.dp else 7.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(50))
                                        .background(statusColor.copy(alpha = 0.14f))
                                        .padding(horizontal = 8.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(statusColor)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = statusBadgeText,
                                        modifier = Modifier.weight(1f),
                                        fontSize = if (compactDashboard) 9.sp else 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        style = TextStyle(fontFeatureSettings = "tnum"),
                                        color = statusColor,
                                        maxLines = if (compactDashboard) 2 else 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.clickable { handleMasterToggle(!masterActive) }
                        ) {
                            Switch(
                                checked = masterActive,
                                onCheckedChange = { handleMasterToggle(it) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = MaterialTheme.colorScheme.onSecondary,
                                    checkedTrackColor = AccentEmerald,
                                    uncheckedThumbColor = TextMuted,
                                    uncheckedTrackColor = ElevatedBg
                                )
                            )
                            Text(
                                text = when {
                                !masterActive -> "PAUSED"
                                isProtectionLocked -> "LOCKED"
                                else -> "ON"
                                },
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.6.sp,
                                color = statusColor
                            )
                        }
                    }

                    AnimatedVisibility(visible = toggleFeedbackText != null) {
                        val bannerContainer = if (toggleFeedbackIsPositive) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.tertiaryContainer
                        }
                        val bannerText = if (toggleFeedbackIsPositive) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onTertiaryContainer
                        }
                        Surface(
                            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                            shape = RoundedCornerShape(10.dp),
                            color = bannerContainer
                        ) {
                            Text(
                                text = toggleFeedbackText ?: "",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = bannerText,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(if (compactDashboard) 6.dp else 10.dp))

            val update = availableUpdate
            if (update != null) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Update Ready · ${update.latestTag}",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = update.releaseNotes,
                                fontSize = 11.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = { runCatching { uriHandler.openUri(update.downloadUrl) } },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text("Get", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        TextButton(
                            onClick = { availableUpdate = null },
                            contentPadding = PaddingValues(horizontal = 6.dp)
                        ) {
                            Text(
                                "Later",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            if (frictionPkg != null) {
                MindfulPauseCard(
                    targetPackage = frictionPkg,
                    onCancel = onDismissFriction,
                    onProceed = {
                        FocusPrefs.grantTemporaryPass(frictionPkg)
                        val launchIntent = context.packageManager.getLaunchIntentForPackage(frictionPkg)
                        onDismissFriction()
                        if (launchIntent != null) {
                            runCatching { context.startActivity(launchIntent) }
                        }
                    }
                )
                Spacer(modifier = Modifier.height(8.dp))
            }

            if (blockedBannerPkg != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Blocked: $blockedBannerPkg",
                            modifier = Modifier.weight(1f),
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        TextButton(onClick = onDismissBanner) { Text("OK") }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            if (!audit.accessibilityReady) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
                        Text(
                            text = "App & Screen Guard is Off",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        Text(
                            text = "Turn it back on so FocusGuard can block distracting apps and protect your locks.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(top = 3.dp)
                        )
                        Button(
                            onClick = onRequestRecovery,
                            modifier = Modifier.fillMaxWidth().padding(top = 6.dp).heightIn(min = 44.dp)
                        ) { Text("Fix in Setup Guide") }
                    }
                }
                Spacer(modifier = Modifier.height(if (compactDashboard) 5.dp else 8.dp))
            }

            SegmentedNavBar(
                items = listOf("Apps", "Websites", "Study", "Armor"),
                selectedIndex = selectedTab,
                onSelect = { selectedTab = it }
            )

            Spacer(modifier = Modifier.height(if (compactDashboard) 6.dp else 12.dp))

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (selectedTab) {
                    0 -> AppsAndShortsTab(
                        blockShorts = blockShorts,
                        isLocked = isProtectionLocked,
                        appModesLocked = appModesLocked,
                        requestConfirmation = requestConfirmation,
                        onToggleShorts = {
                            if (!it && isProtectionLocked) return@AppsAndShortsTab
                            val apply = {
                                blockShorts = it
                                FocusPrefs.setShortsBlocked(context, it)
                            }
                            if (it && !blockShorts) {
                                requestConfirmation(
                                    "Block Short Videos & Reels?",
                                    "FocusGuard will automatically close YouTube Shorts, Instagram Reels, and Facebook Reels while keeping normal videos and chats open.",
                                    "Turn on",
                                    apply
                                )
                            } else {
                                apply()
                            }
                        },
                        onShowHelp = { activeHelpTopic = it }
                    )

                    1 -> WebsitesAndDnsTab(
                        vpnActive = vpnActive,
                        vpnTunnelRunning = vpnTunnelRunning,
                        masterActive = masterActive,
                        isLocked = isProtectionLocked,
                        staticDomainCount = staticDomainCount,
                        onToggleVpn = {
                            if (it && !vpnActive) {
                                requestConfirmation(
                                    "Turn on Website Blocker?",
                                    "FocusGuard will use an on-device filter to block adult and distracting websites privately.",
                                    "Continue"
                                ) { toggleVpn(true) }
                            } else {
                                toggleVpn(it)
                            }
                        },
                        onShowHelp = { activeHelpTopic = it }
                    )

                    2 -> StudyOsTab(
                        isLocked = isProtectionLocked,
                        pomoRemainingMs = pomoRemainingMs,
                        requestConfirmation = requestConfirmation,
                        onShowHelp = { activeHelpTopic = it }
                    )

                    3 -> ShieldLockTab(
                        audit = audit,
                        onEnableUnrestrictedBattery = onEnableUnrestrictedBattery,
                        onEnableAutoStart = onEnableAutoStart,
                        vpnActive = vpnActive,
                        vpnTunnelRunning = vpnTunnelRunning,
                        lockState = lockState,
                        remainingMs = cooldownRemainingMs,
                        requestConfirmation = requestConfirmation,
                        onUpdateFound = { availableUpdate = it },
                        onLockStateChanged = {
                            lockState = FocusPrefs.getLockState(context)
                            cooldownRemainingMs = FocusPrefs.getRemainingCooldownMs(context)
                            isProtectionLocked = FocusPrefs.isProtectionLocked(context)
                            masterActive = FocusPrefs.isEnforcementActive(context)
                        },
                        onShowHelp = { activeHelpTopic = it }
                    )
                }
            }

            pendingConfirmation?.let { prompt ->
                ConfirmationPromptDialog(
                    prompt = prompt,
                    onDismiss = {
                        prompt.pendingAction.cancel()
                        pendingConfirmation = null
                    },
                    onConfirm = {
                        pendingConfirmation = null
                        prompt.pendingAction.confirm()
                    }
                )
            }

            activeHelpTopic?.let { topic ->
                AssistantHelpSheet(topic = topic, onDismiss = { activeHelpTopic = null })
            }
        }
    }
}
