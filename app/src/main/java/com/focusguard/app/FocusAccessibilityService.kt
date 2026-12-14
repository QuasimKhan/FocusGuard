package com.focusguard.app

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import java.time.ZonedDateTime

class FocusAccessibilityService : AccessibilityService() {

    companion object {
        private const val WINDOW_CONTENT_MIN_INTERVAL_MS = 250L

        @Volatile var isConnected = false

        @Volatile private var connectedService: FocusAccessibilityService? = null

        fun requestActiveWindowReevaluation() {
            val service = connectedService ?: return
            service.mainHandler.post { service.reevaluateActiveWindow() }
        }

        fun requestScopeAndWindowRefresh(context: Context? = null) {
            val service = connectedService ?: return
            service.mainHandler.post {
                service.applyDynamicPackageScope()
                service.reevaluateActiveWindow()
            }
        }

        fun requestMasterStateRefresh() {
            val service = connectedService ?: return
            service.mainHandler.post {
                service.applyDynamicPackageScope()
                if (FocusPrefs.isMasterActive(service)) {
                    service.reevaluateActiveWindow()
                } else {
                    service.pauseProtectionForMasterOff()
                }
            }
        }

        fun pauseForBanking() {
            val service = connectedService ?: return
            service.mainHandler.post {
                service.pauseProtectionForMasterOff()
                runCatching { service.disableSelf() }
            }
        }
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val windowContentEventThrottle =
        WindowContentEventThrottle(WINDOW_CONTENT_MIN_INTERVAL_MS)

    private var lastShortExitTime = 0L
    private var lastAppBlockTime = 0L
    private var lastWebBlockTime = 0L
    private var lastSettingsBlockTime = 0L
    private var missingRootTicks = 0
    private var screenInteractive = true
    private var dismissedTarget: String? = null
    private val systemUiReevaluation = Runnable { reevaluateActiveWindow() }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    flushPendingUsage()
                    screenInteractive = false
                    trackedStartElapsed = 0L
                    lastTrackedTickElapsed = 0L
                }
                Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> {
                    screenInteractive = true
                    val now = SystemClock.elapsedRealtime()
                    trackedStartElapsed = now
                    lastTrackedTickElapsed = now
                    lastUsageFlushElapsed = now
                    mainHandler.post { reevaluateActiveWindow() }
                }
            }
        }
    }

    private val overlayController: InterventionOverlayController by lazy {
        InterventionOverlayController(
            service = this,
            mainHandler = mainHandler,
            useSystemAlertOverlay = false,
            lockDecisionProvider = { pkg -> lockDecision(pkg) },
            onReevaluateForeground = { reevaluateActiveWindow() },
            onExitToHome = { targetPkg ->
                dismissedTarget = targetPkg
                performGlobalAction(GLOBAL_ACTION_HOME)
            },
            onTemporaryPassGranted = { targetPackage ->
                FocusPrefs.grantTemporaryPass(targetPackage)
                dismissedTarget = null
                requestActiveWindowReevaluation()
            },
            onOpenFocusGuard = {
                launchFocusGuardHome()
            },
            onOpenStudyApp = {
                launchStudyPivot()
            },
            onEdgeGestureAction = { edgeAction ->
                when (edgeAction) {
                    InterventionEdgeAction.NOTIFICATIONS ->
                        performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
                    InterventionEdgeAction.QUICK_SETTINGS ->
                        performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)
                    InterventionEdgeAction.BACK ->
                        performGlobalAction(GLOBAL_ACTION_BACK)
                    InterventionEdgeAction.HOME -> {
                        dismissedTarget = overlayController.overlayTarget
                        overlayController.removeInterventionOverlay()
                        performGlobalAction(GLOBAL_ACTION_HOME)
                    }
                }
            }
        )
    }

    private var trackedPkg: String? = null
    private var trackedStartElapsed = 0L
    private var lastTrackedTickElapsed = 0L
    private var lastUsageFlushElapsed = 0L
    private var pendingUsageMs = 0L
    private var nextSessionThresholdMs = 15 * 60_000L

    private val ignoredUsagePackages = setOf(
        "com.android.systemui",
        "com.miui.home",
        "com.sec.android.app.launcher",
        "com.google.android.apps.nexuslauncher",
        "com.android.launcher3",
        "com.oppo.launcher",
        "com.oneplus.launcher",
        "com.android.settings",
        "com.miui.securitycenter",
        "com.android.dialer",
        "com.google.android.dialer"
    )

    private val youtubeShortIds = listOf(
        "com.google.android.youtube:id/reel_watch_fragment_root",
        "com.google.android.youtube:id/shorts_player_container",
        "com.google.android.youtube:id/reel_recycler"
    )

    private val instagramReelIds = listOf(
        "com.instagram.android:id/clips_viewer_view_pager",
        "com.instagram.android:id/clips_video_container"
    )

    private val facebookPackages = setOf("com.facebook.katana", "com.facebook.lite")

    private val browserUrlBarIds = mapOf(
        "com.android.chrome" to "com.android.chrome:id/url_bar",
        "com.brave.browser" to "com.brave.browser:id/url_bar",
        "org.mozilla.firefox" to "org.mozilla.firefox:id/mozac_browser_toolbar_url_view",
        "com.microsoft.emmx" to "com.microsoft.emmx:id/url_bar",
        "com.opera.browser" to "com.opera.browser:id/url_field",
        "com.sec.android.app.sbrowser" to "com.sec.android.app.sbrowser:id/location_bar_edit_text",
        "com.duckduckgo.mobile.android" to "com.duckduckgo.mobile.android:id/omnibarTextInput",
        "com.vivaldi.browser" to "com.vivaldi.browser:id/url_bar",
        "com.kiwibrowser.browser" to "com.kiwibrowser.browser:id/url_bar",
        "com.mi.globalbrowser" to "com.mi.globalbrowser:id/url",
        "com.android.browser" to "com.android.browser:id/url"
    )

    override fun onServiceConnected() {
        super.onServiceConnected()
        isConnected = true
        connectedService = this
        FocusPrefs.clearBankingPause(this)
        HybridGuardService.syncWithState(this)

        val pm = getSystemService(PowerManager::class.java)
        screenInteractive = pm?.isInteractive ?: true
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(screenReceiver, filter, RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                registerReceiver(screenReceiver, filter)
            }
        }

        applyDynamicPackageScope()
        mainHandler.post { reevaluateActiveWindow() }
    }

    private fun applyDynamicPackageScope() {
        val info = runCatching { serviceInfo }.getOrNull() ?: return
        val slotPackages = StudentPlannerStore.getScheduleSlots(this)
            .filter { it.enabled }
            .flatMap { it.packages }
            .toSet()
        val monitored = AccessibilityServiceScopeBuilder.buildMonitoredPackages(
            blockedPackages = FocusPrefs.getBlockedPackages(this),
            pausedPackages = FocusPrefs.getPausedPackages(this),
            scheduledPackages = FocusPrefs.getScheduledPackages(this) + slotPackages,
            shortsBlocked = FocusPrefs.isShortsBlocked(this),
            tamperProtectionActive = FocusPrefs.isTamperProtectionActive(this),
            focusGuardPackage = packageName
        )
        info.packageNames = monitored.toTypedArray()
        runCatching { serviceInfo = info }
    }

    override fun onUnbind(intent: Intent?): Boolean {
        cleanupServiceState()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        cleanupServiceState()
        super.onDestroy()
    }

    private fun cleanupServiceState() {
        flushPendingUsage()
        isConnected = false
        if (connectedService === this) connectedService = null
        mainHandler.removeCallbacks(systemUiReevaluation)
        runCatching { unregisterReceiver(screenReceiver) }
        overlayController.removeInterventionOverlay()
        overlayController.removeProtectionNotice()
        HybridGuardService.syncWithState(this)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (!FocusPrefs.isMasterActive(this)) {
            pauseProtectionForMasterOff()
            return
        }
        if (shouldSkipAllowlistedAppProcessing()) return
        val target = overlayController.overlayTarget ?: return
        mainHandler.post {
            val rootNode = runCatching { rootInActiveWindow }.getOrNull()
            try {
                val foregroundPackage = rootNode?.packageName?.toString()
                if (rootNode != null &&
                    foregroundPackage != target &&
                    !isSystemUiFocused() &&
                    isConfirmedForeground(
                        foregroundPackage,
                        rootNode,
                        isWindowStateChange = false,
                        isWindowContentChange = false,
                        isBoundaryRecheck = true
                    )
                ) {
                    clearInterventionIfForegroundChanged(foregroundPackage)
                    return@post
                }

                if (overlayController.overlayWebsiteDomain != null) {
                    overlayController.showBlockedWebsiteOverlay(
                        browserPackage = target,
                        blockedDomain = overlayController.overlayWebsiteDomain!!,
                        onGoBack = { performGlobalAction(GLOBAL_ACTION_BACK) },
                        forceRebuild = true
                    )
                    return@post
                }

                val decision = lockDecision(target)
                if (decision.action == LockAction.ALLOW) {
                    overlayController.removeInterventionOverlay()
                } else {
                    overlayController.showInterventionOverlay(target, decision, forceRebuild = true)
                }
            } finally {
                recycleNodeSafely(rootNode)
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (!FocusPrefs.isMasterActive(this)) {
            pauseProtectionForMasterOff()
            return
        }
        val pkg = event?.packageName?.toString() ?: return
        val eventType = event.eventType
        val isWindowStateChange = eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
        val isWindowContentChange = eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
        if (!isWindowStateChange && !isWindowContentChange) return

        val now = SystemClock.elapsedRealtime()
        if (isWindowStateChange) {
            windowContentEventThrottle.reset()
        } else if (pkg !in SettingsTamperGuard.watchedPackages &&
            !windowContentEventThrottle.shouldProcess(pkg, now)
        ) {
            return
        }

        if (shouldSkipAllowlistedAppProcessing(pkg)) return

        if (isWindowStateChange &&
            InterventionOverlayRules.isTransientSystemUiInterruption(pkg, overlayController.overlayTarget)
        ) {
            mainHandler.removeCallbacks(systemUiReevaluation)
            mainHandler.postDelayed(systemUiReevaluation, 450L)
        }

        val rootNode = runCatching { rootInActiveWindow }.getOrNull() ?: return
        try {
            val rootPackage = rootNode.packageName?.toString()

            if (rootPackage == pkg && handleTamperGuardIfApplicable(pkg, rootNode, now)) {
                return
            }

            if (!isConfirmedForeground(pkg, rootNode, isWindowStateChange, isWindowContentChange)) {
                clearInterventionIfForegroundChanged(rootPackage)
                dismissedTarget = InterventionOverlayRules.clearDismissalAfterFocusChange(
                    dismissedTarget,
                    rootPackage
                )
                return
            }
            missingRootTicks = 0
            trackAppUsageAndMaybeNudge(pkg, now)
            processForegroundWindow(
                pkg,
                rootNode,
                now,
                allowAppRules = ForegroundEventGate.allowsAppRuleEvaluation(
                    isWindowStateChange,
                    isBoundaryRecheck = false
                )
            )
        } finally {
            recycleNodeSafely(rootNode)
        }
    }

    private fun reevaluateActiveWindow() {
        if (!FocusPrefs.isMasterActive(this)) {
            pauseProtectionForMasterOff()
            return
        }
        if (shouldSkipAllowlistedAppProcessing()) return
        val visibleOverlayTarget = overlayController.overlayTarget
        if (visibleOverlayTarget != null && isSystemUiFocused()) {
            return
        }
        val rootNode = runCatching { rootInActiveWindow }.getOrNull()
        if (rootNode == null) {
            if (visibleOverlayTarget != null) {
                missingRootTicks++
                // If user moved to an unscoped app (e.g., Banking/Calculator), do not leave overlay stuck.
                if (missingRootTicks >= 2) {
                    missingRootTicks = 0
                    overlayController.removeInterventionOverlay()
                }
            }
            return
        }
        missingRootTicks = 0
        try {
            val pkg = rootNode.packageName?.toString() ?: return

            if (handleTamperGuardIfApplicable(pkg, rootNode, SystemClock.elapsedRealtime())) {
                return
            }

            if (!isConfirmedForeground(pkg, rootNode, false, false, isBoundaryRecheck = true)) {
                clearInterventionIfForegroundChanged(pkg)
                dismissedTarget = InterventionOverlayRules.clearDismissalAfterFocusChange(dismissedTarget, pkg)
                return
            }

            if (visibleOverlayTarget != null && overlayController.overlayWebsiteDomain == null) {
                val decision = lockDecision(visibleOverlayTarget)
                if (InterventionOverlayRules.shouldRestoreIntervention(
                        visibleOverlayTarget,
                        pkg,
                        decision
                    )
                ) {
                    overlayController.showInterventionOverlay(visibleOverlayTarget, decision)
                    return
                } else {
                    overlayController.removeInterventionOverlay()
                }
            }

            processForegroundWindow(
                pkg,
                rootNode,
                SystemClock.elapsedRealtime(),
                allowAppRules = ForegroundEventGate.allowsAppRuleEvaluation(
                    isWindowStateChange = false,
                    isBoundaryRecheck = true
                )
            )
        } finally {
            recycleNodeSafely(rootNode)
        }
    }

    private fun pauseProtectionForMasterOff() {
        mainHandler.removeCallbacks(systemUiReevaluation)
        flushPendingUsage()
        trackedPkg = null
        overlayController.removeInterventionOverlay()
        overlayController.removeProtectionNotice()
    }

    private fun shouldSkipAllowlistedAppProcessing(eventPackage: String? = null): Boolean {
        val (focusedPackage, activePackage) = foregroundWindowPackages()
        val status = ForegroundEventGate.allowlistedAppStatus(
            eventPackage = eventPackage,
            focusedWindowPackage = focusedPackage,
            activeWindowPackage = activePackage,
            allowlistedPackages = BuiltInCompatibilityPackages.packages,
            focusGuardPackage = packageName
        )
        if (status == ForegroundEventGate.AllowlistedAppStatus.CONFIRMED) {
            val foregroundPackage = focusedPackage ?: activePackage
            if (trackedPkg == foregroundPackage) {
                pendingUsageMs = 0L
                trackedPkg = null
            } else {
                flushPendingUsage()
                trackedPkg = null
            }
            overlayController.removeInterventionOverlay()
            overlayController.removeProtectionNotice()
        }
        return status != ForegroundEventGate.AllowlistedAppStatus.NOT_ALLOWLISTED
    }

    private fun handleTamperGuardIfApplicable(
        pkg: String,
        rootNode: AccessibilityNodeInfo,
        now: Long
    ): Boolean {
        if (!FocusPrefs.isMasterActive(this)) return false
        if (pkg !in SettingsTamperGuard.watchedPackages) return false
        if (!FocusPrefs.isTamperProtectionActive(this)) return false

        val label = runCatching {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(packageName, 0)).toString()
        }.getOrDefault("FocusGuard")
        val visibleTexts = mutableListOf<String>()
        collectVisibleTexts(rootNode, 0, visibleTexts)

        val decision = SettingsTamperGuard.evaluate(
            packageName = pkg,
            tamperProtectionActive = true,
            strictOrScheduleLocked = FocusPrefs.isProtectionLocked(this),
            vpnLocked = FocusPrefs.isVpnEnabled(this),
            focusGuardLabel = label,
            focusGuardPackage = packageName,
            visibleTexts = visibleTexts
        )
        if (!decision.blocked) return false

        if (now - lastSettingsBlockTime > 700L) {
            lastSettingsBlockTime = now
            val cancelledDialog = if (decision.preferDialogCancel) clickCancelAction(rootNode, 0) else false
            if (!cancelledDialog) {
                performGlobalAction(GLOBAL_ACTION_BACK)
                if (decision.type != TamperProtectionType.UNINSTALL_CONFIRMATION) {
                    performGlobalAction(GLOBAL_ACTION_HOME)
                }
            }
            overlayController.showProtectionNotice(
                type = decision.type,
                isHardLocked = FocusPrefs.isProtectionLocked(this)
            )
        }
        return true
    }

    private fun isSystemUiFocused(): Boolean {
        val (focusedPackage, activePackage) = foregroundWindowPackages()
        return focusedPackage == "com.android.systemui" ||
            (focusedPackage == null && activePackage == "com.android.systemui")
    }

    private fun clearInterventionIfForegroundChanged(foregroundPackage: String?) {
        val target = overlayController.overlayTarget ?: return
        val (focusedPackage, activePackage) = foregroundWindowPackages()
        if (InterventionOverlayRules.shouldClearForDifferentForeground(
                targetPackage = target,
                foregroundPackage = foregroundPackage,
                focusedWindowPackage = focusedPackage,
                activeWindowPackage = activePackage
            )
        ) {
            overlayController.removeInterventionOverlay()
        }
    }

    private fun isConfirmedForeground(
        eventPackage: String?,
        root: AccessibilityNodeInfo,
        isWindowStateChange: Boolean,
        isWindowContentChange: Boolean,
        isBoundaryRecheck: Boolean = false
    ): Boolean {
        val rootPackage = root.packageName?.toString()
        val windowPackages = foregroundWindowPackages()
        return ForegroundEventGate.accepts(
            eventPackage = eventPackage,
            rootPackage = rootPackage,
            focusedWindowPackage = windowPackages.first,
            activeWindowPackage = windowPackages.second,
            focusGuardPackage = packageName,
            masterActive = FocusPrefs.isMasterActive(this),
            isWindowStateChange = isWindowStateChange,
            isWindowContentChange = isWindowContentChange,
            isBoundaryRecheck = isBoundaryRecheck
        )
    }

    private fun foregroundWindowPackages(): Pair<String?, String?> {
        var focusedPackage: String? = null
        var activePackage: String? = null
        val windowList = runCatching { windows }.getOrNull().orEmpty()
        for (window in windowList) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && window.isInPictureInPictureMode) {
                continue
            }
            val root = runCatching { window.root }.getOrNull() ?: continue
            val windowPackage = root.packageName?.toString()
            recycleNodeSafely(root)
            if (window.isFocused) {
                if (focusedPackage == null || window.type == AccessibilityWindowInfo.TYPE_APPLICATION) {
                    focusedPackage = windowPackage
                }
            }
            if (window.isActive) {
                if (activePackage == null || window.type == AccessibilityWindowInfo.TYPE_APPLICATION) {
                    activePackage = windowPackage
                }
            }
        }
        return focusedPackage to activePackage
    }

    private fun processForegroundWindow(
        pkg: String,
        rootNode: AccessibilityNodeInfo,
        now: Long,
        allowAppRules: Boolean
    ) {
        dismissedTarget = InterventionOverlayRules.clearDismissalAfterFocusChange(dismissedTarget, pkg)
        if (overlayController.overlayTarget != null && overlayController.overlayTarget != pkg) {
            overlayController.removeInterventionOverlay()
        }

        val decision = if (allowAppRules || overlayController.overlayTarget == pkg) {
            lockDecision(pkg)
        } else {
            LockDecision(LockAction.ALLOW, LockReason.NONE)
        }

        // 1. Hard App Blocker
        if (decision.action == LockAction.BLOCK) {
            if (!InterventionOverlayRules.isDismissedFor(pkg, dismissedTarget) &&
                (overlayController.overlayTarget == pkg || now - lastAppBlockTime > 600L)
            ) {
                lastAppBlockTime = now
                overlayController.showInterventionOverlay(pkg, decision)
            }
            return
        }

        // 2. Mindful 15-Second Friction Pause
        if (decision.action == LockAction.PAUSE) {
            if (!InterventionOverlayRules.isDismissedFor(pkg, dismissedTarget) &&
                (overlayController.overlayTarget == pkg || now - lastAppBlockTime > 1200L)
            ) {
                lastAppBlockTime = now
                overlayController.showInterventionOverlay(pkg, decision)
            }
            return
        }

        if (overlayController.overlayTarget == pkg && overlayController.overlayWebsiteDomain == null) {
            overlayController.removeInterventionOverlay()
        }

        // 3. Browser URL Bar Guard (renders in-place overlay instead of background Activity redirect loops)
        val urlBarId = browserUrlBarIds[pkg]
        if (urlBarId != null && now - lastWebBlockTime > 800L) {
            val blockedDomain = findBlockedDomainInUrlBar(rootNode, urlBarId)
            if (blockedDomain != null) {
                lastWebBlockTime = now
                FocusStatsStore.recordDnsBlocked(this)
                overlayController.showBlockedWebsiteOverlay(
                    browserPackage = pkg,
                    blockedDomain = blockedDomain,
                    onGoBack = {
                        performGlobalAction(GLOBAL_ACTION_BACK)
                    }
                )
                return
            }
        }

        // 4. YouTube Shorts & Instagram/Facebook Reels Surgeon
        if (!FocusPrefs.isShortsBlocked(this)) return
        if (now - lastShortExitTime < 900L) return

        val isShortFeed = when (pkg) {
            "com.google.android.youtube" -> hasAnyViewId(rootNode, youtubeShortIds)
            "com.instagram.android" -> hasAnyViewId(rootNode, instagramReelIds)
            in facebookPackages -> isFacebookReelsActive(rootNode)
            else -> false
        }
        if (isShortFeed) {
            lastShortExitTime = now
            FocusStatsStore.recordShortExited(this)
            performGlobalAction(GLOBAL_ACTION_BACK)
        }
    }

    private fun lockDecision(pkg: String): LockDecision {
        val now = ZonedDateTime.now()
        val base = LockPolicy.evaluate(
            LockPolicyInput(
                packageName = pkg,
                now = now.toLocalDateTime(),
                masterActive = FocusPrefs.isMasterActive(this),
                protectionLocked = FocusPrefs.isProtectionLocked(this),
                globalMode = FocusPrefs.getAppMode(this, pkg),
                scheduleEnabled = FocusPrefs.isScheduleEnabled(this),
                scheduledPackages = FocusPrefs.getScheduledPackages(this),
                scheduleStartMinute = FocusPrefs.getScheduleStartMinutes(this),
                scheduleEndMinute = FocusPrefs.getScheduleEndMinutes(this),
                temporaryPassActive = FocusPrefs.hasActivePass(pkg),
                timeZone = now.zone,
                nowInstant = now.toInstant(),
                builtInPackageExempt = BuiltInCompatibilityPackages.contains(pkg)
            )
        )
        if (base.action == LockAction.BLOCK) return base

        if (FocusPrefs.isMasterActive(this) && !BuiltInCompatibilityPackages.contains(pkg)) {
            val slots = StudentPlannerStore.getScheduleSlots(this)
            val slotEval = ScheduleSlotEvaluator.evaluatePackage(
                packageName = pkg,
                slots = slots,
                now = now.toLocalDateTime(),
                zone = now.zone,
                nowInstant = now.toInstant()
            )
            if (slotEval.active) {
                return LockDecision(LockAction.BLOCK, LockReason.DAILY_AUTO_LOCK, slotEval.endsAt)
            }
        }
        return base
    }

    private fun collectVisibleTexts(
        node: AccessibilityNodeInfo?,
        depth: Int,
        results: MutableList<String>
    ) {
        if (node == null || depth > 14 || results.size >= 220) return
        node.text?.toString()?.let(results::add)
        node.contentDescription?.toString()?.let(results::add)
        for (index in 0 until node.childCount) {
            val child = node.getChild(index) ?: continue
            collectVisibleTexts(child, depth + 1, results)
            recycleNodeSafely(child)
        }
    }

    private fun clickCancelAction(node: AccessibilityNodeInfo?, depth: Int): Boolean {
        if (node == null || depth > 14) return false
        val text = node.text?.toString()?.trim()?.lowercase()?.replace('\u2019', '\'').orEmpty()
        val description = node.contentDescription?.toString()?.trim()?.lowercase()?.replace('\u2019', '\'').orEmpty()
        val isCancelLabel = text == "cancel" ||
            description == "cancel" ||
            text == "don't uninstall" ||
            text == "keep" ||
            text == "dismiss"
        if (isCancelLabel) {
            if (node.isClickable && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                return true
            }
            var parent = node.parent
            var hops = 0
            while (parent != null && hops < 3) {
                val clicked = parent.isClickable && parent.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                val nextParent = if (!clicked) parent.parent else null
                recycleNodeSafely(parent)
                if (clicked) return true
                parent = nextParent
                hops++
            }
            recycleNodeSafely(parent)
        }
        for (index in 0 until node.childCount) {
            val child = node.getChild(index) ?: continue
            val clicked = clickCancelAction(child, depth + 1)
            recycleNodeSafely(child)
            if (clicked) return true
        }
        return false
    }

    private fun findBlockedDomainInUrlBar(root: AccessibilityNodeInfo, urlBarId: String): String? {
        val nodes = root.findAccessibilityNodeInfosByViewId(urlBarId) ?: return null
        var matched: String? = null

        for (node in nodes) {
            if (!node.isFocused) {
                val rawText = node.text?.toString()?.trim()?.lowercase() ?: ""
                val host = rawText.removePrefix("https://")
                    .removePrefix("http://")
                    .removePrefix("www.")
                    .substringBefore("/")
                    .substringBefore("?")
                    .substringBefore(":")
                    .trimEnd('.')

                if (host.contains(".") &&
                    !host.contains(" ") &&
                    DomainBlocklist.isBlocked(this, host)
                ) {
                    matched = host
                }
            }
            recycleNodeSafely(node)
        }
        return matched
    }

    private fun launchFocusGuardHome(tab: Int = FocusNotifier.TAB_APPS) {
        val homeIntent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(FocusNotifier.EXTRA_OPEN_TAB, tab)
        }
        runCatching { startActivity(homeIntent) }
    }

    private fun launchStudyPivot() {
        val toolboxPkg = PersonalizationPrefs.load(this).studyToolboxPackages.firstOrNull()
        val studyIntent = toolboxPkg?.let { packageManager.getLaunchIntentForPackage(it) }
        if (studyIntent != null) {
            studyIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { startActivity(studyIntent) }.isSuccess) return
        }
        launchFocusGuardHome(FocusNotifier.TAB_STUDY)
    }

    private fun hasAnyViewId(root: AccessibilityNodeInfo, ids: List<String>): Boolean {
        for (viewId in ids) {
            val nodes = root.findAccessibilityNodeInfosByViewId(viewId)
            if (!nodes.isNullOrEmpty()) {
                for (node in nodes) {
                    recycleNodeSafely(node)
                }
                return true
            }
        }
        return false
    }

    private fun isFacebookReelsActive(root: AccessibilityNodeInfo): Boolean {
        var found = false
        val reelNodes = root.findAccessibilityNodeInfosByText("Reels").orEmpty()
        var hasReelsHeader = false
        for (node in reelNodes) {
            val text = node.text?.toString().orEmpty()
            val desc = node.contentDescription?.toString().orEmpty()
            val cls = node.className?.toString().orEmpty()
            val isReelsLabel = text.equals("Reels", ignoreCase = true) ||
                desc.contains("Reels", ignoreCase = true)

            if (isReelsLabel && (node.isSelected || desc.contains("Selected", ignoreCase = true))) {
                found = true
            }
            if (cls.contains("TextView") || cls.contains("Button")) {
                hasReelsHeader = true
            }
            recycleNodeSafely(node)
        }
        if (found) return true
        if (!hasReelsHeader) return false

        val audioNodes = root.findAccessibilityNodeInfosByText("Original audio").orEmpty() +
            root.findAccessibilityNodeInfosByText("Original Audio").orEmpty()
        val hasOriginalAudio = audioNodes.isNotEmpty()
        for (node in audioNodes) {
            recycleNodeSafely(node)
        }
        if (hasOriginalAudio) return true

        val commentNodes = root.findAccessibilityNodeInfosByText("Add a comment").orEmpty()
        val hasReelCommentBox = commentNodes.isNotEmpty()
        for (node in commentNodes) {
            recycleNodeSafely(node)
        }
        return hasReelCommentBox
    }

    private fun trackAppUsageAndMaybeNudge(pkg: String, nowElapsed: Long) {
        if (!screenInteractive) return
        if (ignoredUsagePackages.contains(pkg)) {
            flushPendingUsage()
            trackedPkg = null
            return
        }

        if (trackedPkg != pkg) {
            flushPendingUsage()
            trackedPkg = pkg
            trackedStartElapsed = nowElapsed
            lastTrackedTickElapsed = nowElapsed
            lastUsageFlushElapsed = nowElapsed
            nextSessionThresholdMs = (12..20).random() * 60_000L
            return
        }

        val delta = nowElapsed - lastTrackedTickElapsed
        if (delta in 1_000L..600_000L) {
            lastTrackedTickElapsed = nowElapsed
            pendingUsageMs += delta
            val totalDailyMs = if (nowElapsed - lastUsageFlushElapsed >= 15_000L) {
                lastUsageFlushElapsed = nowElapsed
                val chunk = pendingUsageMs
                pendingUsageMs = 0L
                FocusStatsStore.recordDistractionUsage(this, pkg, chunk)
                FocusPrefs.addDistractionUsageMs(this, chunk)
            } else {
                0L
            }
            val continuousMs = nowElapsed - trackedStartElapsed

            if (FocusPrefs.isComicNudgesEnabled(this)) {
                if (continuousMs >= nextSessionThresholdMs && FocusPrefs.canSendComicNudgeNow(this)) {
                    FocusNotifier.sendComicSessionNudge(this, (continuousMs / 60_000L).toInt())
                    trackedStartElapsed = nowElapsed
                } else if (totalDailyMs >= 45 * 60_000L &&
                    FocusPrefs.canSendComicNudgeNow(this, 45 * 60_000L)
                ) {
                    FocusNotifier.sendHeavyDailyUsageNudge(this, (totalDailyMs / 60_000L).toInt())
                }
            }
        } else if (delta > 600_000L) {
            flushPendingUsage()
            trackedStartElapsed = nowElapsed
            lastTrackedTickElapsed = nowElapsed
            lastUsageFlushElapsed = nowElapsed
        }
    }

    private fun flushPendingUsage() {
        val chunk = pendingUsageMs
        val pkg = trackedPkg
        if (chunk > 0L) {
            pendingUsageMs = 0L
            if (pkg != null) {
                FocusStatsStore.recordDistractionUsage(this, pkg, chunk)
            }
            FocusPrefs.addDistractionUsageMs(this, chunk)
        }
    }

    private fun recycleNodeSafely(node: AccessibilityNodeInfo?) {
        if (node != null && Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            @Suppress("DEPRECATION")
            runCatching { node.recycle() }
        }
    }

    override fun onInterrupt() {}
}
