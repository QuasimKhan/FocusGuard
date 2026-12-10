package com.focusguard.app

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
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

        fun requestMasterStateRefresh() {
            val service = connectedService ?: return
            service.mainHandler.post {
                if (FocusPrefs.isMasterActive(service)) {
                    service.reevaluateActiveWindow()
                } else {
                    service.pauseProtectionForMasterOff()
                }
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
    private var dismissedTarget: String? = null
    private val systemUiReevaluation = Runnable { reevaluateActiveWindow() }

    private val overlayController: InterventionOverlayController by lazy {
        InterventionOverlayController(
            service = this,
            mainHandler = mainHandler,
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
        "com.sec.android.app.sbrowser" to "com.sec.android.app.sbrowser:id/location_bar_edit_text"
    )

    override fun onServiceConnected() {
        super.onServiceConnected()
        isConnected = true
        connectedService = this
        mainHandler.post { reevaluateActiveWindow() }
    }

    override fun onUnbind(intent: Intent?): Boolean {
        flushPendingUsage()
        isConnected = false
        if (connectedService === this) connectedService = null
        mainHandler.removeCallbacks(systemUiReevaluation)
        overlayController.removeInterventionOverlay()
        overlayController.removeProtectionNotice()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        flushPendingUsage()
        isConnected = false
        if (connectedService === this) connectedService = null
        mainHandler.removeCallbacks(systemUiReevaluation)
        overlayController.removeInterventionOverlay()
        overlayController.removeProtectionNotice()
        super.onDestroy()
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
            val rootNode = rootInActiveWindow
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

            val decision = lockDecision(target)
            if (decision.action == LockAction.ALLOW) {
                overlayController.removeInterventionOverlay()
            } else {
                overlayController.showInterventionOverlay(target, decision, forceRebuild = true)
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
            dismissNotificationShadeForActiveIntervention()
            mainHandler.removeCallbacks(systemUiReevaluation)
            mainHandler.postDelayed(systemUiReevaluation, 400L)
        }

        val rootNode = rootInActiveWindow ?: return
        val rootPackage = rootNode.packageName?.toString()

        // Inspect Settings / Installer / Launcher tamper targets even on launchers ignored by app rules.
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
    }

    private fun reevaluateActiveWindow() {
        if (!FocusPrefs.isMasterActive(this)) {
            pauseProtectionForMasterOff()
            return
        }
        if (shouldSkipAllowlistedAppProcessing()) return
        val visibleOverlayTarget = overlayController.overlayTarget
        if (visibleOverlayTarget != null && isSystemUiFocused()) {
            dismissNotificationShadeForActiveIntervention()
            return
        }
        val rootNode = rootInActiveWindow ?: return
        val pkg = rootNode.packageName?.toString() ?: return

        if (handleTamperGuardIfApplicable(pkg, rootNode, SystemClock.elapsedRealtime())) {
            return
        }

        if (!isConfirmedForeground(pkg, rootNode, false, false, isBoundaryRecheck = true)) {
            clearInterventionIfForegroundChanged(pkg)
            dismissedTarget = InterventionOverlayRules.clearDismissalAfterFocusChange(dismissedTarget, pkg)
            return
        }

        if (visibleOverlayTarget != null) {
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

    private fun dismissNotificationShadeForActiveIntervention() {
        val dismissed = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)
        if (!dismissed) performGlobalAction(GLOBAL_ACTION_BACK)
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
        for (window in windows) {
            val root = window.root ?: continue
            val windowPackage = root.packageName?.toString()
            @Suppress("DEPRECATION") root.recycle()
            if (window.isFocused && focusedPackage == null) focusedPackage = windowPackage
            if (window.isActive && activePackage == null) activePackage = windowPackage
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

        if (overlayController.overlayTarget == pkg) overlayController.removeInterventionOverlay()

        // 3. Browser URL Bar Guard
        val urlBarId = browserUrlBarIds[pkg]
        if (urlBarId != null && now - lastWebBlockTime > 800L) {
            val blockedDomain = findBlockedDomainInUrlBar(rootNode, urlBarId)
            if (blockedDomain != null) {
                lastWebBlockTime = now
                performGlobalAction(GLOBAL_ACTION_BACK)
                performGlobalAction(GLOBAL_ACTION_HOME)
                launchIntervention(blockedTarget = blockedDomain, frictionPkg = null)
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
            performGlobalAction(GLOBAL_ACTION_BACK)
        }
    }

    private fun lockDecision(pkg: String): LockDecision {
        val now = ZonedDateTime.now()
        return LockPolicy.evaluate(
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
            @Suppress("DEPRECATION") child.recycle()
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
                @Suppress("DEPRECATION") parent.recycle()
                if (clicked) return true
                parent = nextParent
                hops++
            }
            @Suppress("DEPRECATION") parent?.recycle()
        }
        for (index in 0 until node.childCount) {
            val child = node.getChild(index) ?: continue
            val clicked = clickCancelAction(child, depth + 1)
            @Suppress("DEPRECATION") child.recycle()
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
            @Suppress("DEPRECATION") node.recycle()
        }
        return matched
    }

    private fun launchIntervention(blockedTarget: String?, frictionPkg: String?) {
        val lockIntent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra("blocked_pkg", blockedTarget)
            putExtra("friction_pkg", frictionPkg)
        }
        startActivity(lockIntent)
    }

    private fun launchFocusGuardHome() {
        val homeIntent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        runCatching { startActivity(homeIntent) }
    }

    private fun hasAnyViewId(root: AccessibilityNodeInfo, ids: List<String>): Boolean {
        for (viewId in ids) {
            val nodes = root.findAccessibilityNodeInfosByViewId(viewId)
            if (!nodes.isNullOrEmpty()) {
                for (node in nodes) {
                    @Suppress("DEPRECATION") node.recycle()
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
            @Suppress("DEPRECATION") node.recycle()
        }
        if (found) return true
        if (!hasReelsHeader) return false

        val audioNodes = root.findAccessibilityNodeInfosByText("Original audio").orEmpty() +
            root.findAccessibilityNodeInfosByText("Original Audio").orEmpty()
        val hasOriginalAudio = audioNodes.isNotEmpty()
        for (node in audioNodes) {
            @Suppress("DEPRECATION") node.recycle()
        }
        if (hasOriginalAudio) return true

        val commentNodes = root.findAccessibilityNodeInfosByText("Add a comment").orEmpty()
        val hasReelCommentBox = commentNodes.isNotEmpty()
        for (node in commentNodes) {
            @Suppress("DEPRECATION") node.recycle()
        }
        return hasReelCommentBox
    }

    private fun trackAppUsageAndMaybeNudge(pkg: String, nowElapsed: Long) {
        if (!FocusPrefs.isComicNudgesEnabled(this)) return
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
        if (delta in 1_000L..120_000L) {
            lastTrackedTickElapsed = nowElapsed
            pendingUsageMs += delta
            val totalDailyMs = if (nowElapsed - lastUsageFlushElapsed >= 15_000L) {
                lastUsageFlushElapsed = nowElapsed
                val chunk = pendingUsageMs
                pendingUsageMs = 0L
                FocusPrefs.addDistractionUsageMs(this, chunk)
            } else {
                0L
            }
            val continuousMs = nowElapsed - trackedStartElapsed

            if (continuousMs >= nextSessionThresholdMs && FocusPrefs.canSendComicNudgeNow(this)) {
                FocusNotifier.sendComicSessionNudge(this, (continuousMs / 60_000L).toInt())
                trackedStartElapsed = nowElapsed
            } else if (totalDailyMs >= 45 * 60_000L &&
                FocusPrefs.canSendComicNudgeNow(this, 45 * 60_000L)
            ) {
                FocusNotifier.sendHeavyDailyUsageNudge(this, (totalDailyMs / 60_000L).toInt())
            }
        } else if (delta > 120_000L) {
            flushPendingUsage()
            trackedStartElapsed = nowElapsed
            lastTrackedTickElapsed = nowElapsed
            lastUsageFlushElapsed = nowElapsed
        }
    }

    private fun flushPendingUsage() {
        val chunk = pendingUsageMs
        if (chunk > 0L) {
            pendingUsageMs = 0L
            FocusPrefs.addDistractionUsageMs(this, chunk)
        }
    }

    override fun onInterrupt() {}
}
