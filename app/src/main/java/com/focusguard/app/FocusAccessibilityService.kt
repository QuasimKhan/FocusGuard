package com.focusguard.app

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.Intent
import android.graphics.Rect
import android.os.*
import android.view.accessibility.*
import kotlinx.coroutines.*

class FocusAccessibilityService : AccessibilityService() {
    private val main = Handler(Looper.getMainLooper())
    private val throttle = WindowContentEventThrottle(250)
    private var packages = emptySet<String>()
    private var windowId = -1
    private var candidate = ""
    private var exiting: Pair<String,Long>? = null
    private var lastBack = 0L
    private var startup: Job? = null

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
        GuardRuntime.accessibility = this
        GuardRuntime.connected.value = true
        startup = repo.scope.launch {
            repo.initialize().join()
            if (repo.state.value == null) return@launch
            repo.refreshEligibility()
            repo.reconcile()
            GuardRuntime.refresh(applicationContext)
        }
    }

    fun refresh() {
        val state = repo.state.value ?: return
        val active = state.runtime.ready && state.settings.master && state.runtime.banking == null
        val wanted = AccessibilityServiceScopeBuilder.buildMonitoredPackages(
            active && state.settings.feeds, active && state.settings.inspectBrowsers)
        if (wanted != packages || wanted.isEmpty()) {
            reset()
            packages = wanted
            runCatching {
                serviceInfo = serviceInfo.apply {
                    packageNames = wanted.ifEmpty { setOf(packageName) }.toTypedArray()
                    eventTypes = if (wanted.isEmpty()) 0 else AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED or
                        AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
                }
            }.onFailure {
                packages = emptySet()
                GuardRuntime.problem.value = "Reconnect the accessibility filter."
            }
        }
        intervention.domain?.let { host ->
            if (!DomainBlocklist.isBlocked(this,host,browser = true)) intervention.removeFor(this)
        }
        if (state.runtime.banking != null) runCatching { disableSelf() }
        GuardRuntime.hybrid?.wake()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString() ?: return
        if (pkg !in packages || ProtectedApps.contains(pkg)) return
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            event.eventType != AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) return
        if (candidate != pkg || windowId != event.windowId) {
            throttle.reset()
            candidate = pkg
            windowId = event.windowId
        }
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) GuardRuntime.hybrid?.wake()
        inspect(pkg)
    }

    private val followUp = Runnable { inspect(candidate) }

    // Ownership stays local, including when the first element matches or a provider throws.
    @Suppress("DEPRECATION")
    private inline fun <T> withWindow(block: (AccessibilityWindowInfo) -> T): T? = runCatching {
        ownedResults(windows.orEmpty(),Build.VERSION.SDK_INT < 33,{ it.recycle() }) { owned ->
            val window = owned.firstOrNull { it.isFocused && it.type == AccessibilityWindowInfo.TYPE_APPLICATION &&
                !it.isInPictureInPictureMode } ?: return@runCatching null
            val frame = Rect().also(window::getBoundsInScreen)
            val others = owned.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION && it.id != window.id }
            val display = screenBounds() ?: return@runCatching null
            if (!safePane(frame,display.width(),display.height(),others.isNotEmpty()) ||
                others.any { other ->
                    val adjacent = Rect().also(other::getBoundsInScreen)
                    adjacent.isEmpty || Rect.intersects(frame,adjacent)
                }) return@runCatching null
            block(window)
        }
    }.getOrNull()

    fun verifiedBounds(pkg: String): Rect? {
        if (GuardRuntime.foreground != pkg || ProtectedApps.contains(pkg)) return null
        return withWindow { window ->
            val root = window.root ?: return@withWindow null
            nodes(listOf(root)) {
                if (WindowEvidence.matches(pkg,root.packageName?.toString(),window.id,root.windowId))
                    Rect().also(window::getBoundsInScreen).takeUnless { it.isEmpty }
                else null
            }
        }
    }

    @Suppress("DEPRECATION")
    private inline fun <T> nodes(owned: List<AccessibilityNodeInfo>?, block: (List<AccessibilityNodeInfo>) -> T): T {
        return ownedResults(owned.orEmpty(),Build.VERSION.SDK_INT < 33,{ it.recycle() },block)
    }

    private fun isShort(pkg: String, root: AccessibilityNodeInfo): Boolean =
        WindowEvidence.feed(pkg,{ id ->
            nodes(root.findAccessibilityNodeInfosByViewId(id)) { results ->
                results.any { it.isVisibleToUser && it.packageName?.toString() == pkg }
            }
        }) {
            nodes(root.findAccessibilityNodeInfosByText("Reels")) { results ->
                results.any { it.isVisibleToUser && it.isSelected && it.packageName?.toString() == pkg &&
                    (it.text ?: it.contentDescription)?.toString().equals("Reels", true) }
            }
        }

    fun inspect(pkg: String) {
        if (pkg !in packages || ProtectedApps.contains(pkg)) return
        if (GuardRuntime.guard.value && GuardRuntime.foreground != pkg) {
            if (exiting?.first == pkg) exiting = null
            return
        }
        val tick = SystemClock.elapsedRealtime()
        if (!throttle.shouldProcess(pkg,tick)) {
            main.removeCallbacks(followUp)
            main.postDelayed(followUp,260)
            return
        }
        main.removeCallbacks(followUp)
        val overlay = intervention
        if (!getSystemService(PowerManager::class.java).isInteractive ||
            getSystemService(KeyguardManager::class.java).isKeyguardLocked) {
            overlay.removeFor(this)
            return
        }
        val found = withWindow { window ->
            if (!GuardRuntime.guard.value && (window.id != windowId || candidate != pkg)) return@withWindow false
            val node = window.root ?: return@withWindow false
            nodes(listOf(node)) {
                if (!WindowEvidence.matches(pkg,node.packageName?.toString(),window.id,node.windowId)) return@nodes false
                val state = repo.state.value ?: return@nodes false
                if (GuardRuntime.decision(pkg,state,repo.now()).action != LockAction.ALLOW) return@nodes true
                val bar = browserUrlBarIds[pkg]
                if (bar == null) filterFeed(pkg,node,tick)
                else {
                    val host = nodes(node.findAccessibilityNodeInfosByViewId(bar)) { fields ->
                        fields.firstOrNull { it.isVisibleToUser && !it.isFocused && !it.isPassword &&
                            it.packageName?.toString() == pkg }?.text?.toString()?.let(DomainBlocklist::normalize)
                    }
                    if (!host.isNullOrBlank() && host.length <= 253 && host.none(Char::isWhitespace)) {
                        if (DomainBlocklist.isBlocked(this,host,browser = true)) {
                            GuardRuntime.show(this,pkg,LockDecision(LockAction.BLOCK,LockReason.GLOBAL_BLOCK),
                                Rect().also(window::getBoundsInScreen),host,window.id.toLong())
                        } else if (overlay.domain != null) overlay.removeFor(this)
                    }
                }
                true
            }
        }
        if (found != true) overlay.removeFor(this)
        if (overlay.domain != null) candidate = pkg
        if (overlay.domain != null || exiting?.let { tick - it.second <= 2500 } == true) main.postDelayed(followUp,400)
    }

    private fun filterFeed(pkg: String, root: AccessibilityNodeInfo, now: Long) {
        val previous = exiting
        if (!isShort(pkg,root)) {
            exiting = null
            if (WindowEvidence.verifiedExit(previous,pkg,now)) {
                repo.update { state,t -> state.record(t.local.toLocalDate()) { it.copy(exits = it.exits + 1) } }
            }
        } else if (now - lastBack > 1800 && previous?.first != pkg) {
            lastBack = now
            if (performGlobalAction(GLOBAL_ACTION_BACK)) exiting = pkg to now
        } else if (previous != null && now - previous.second > 2500) {
            main.removeCallbacks(followUp)
        }
    }

    private fun reset() {
        main.removeCallbacksAndMessages(null)
        candidate = ""
        windowId = -1
        exiting = null
        throttle.reset()
        if (intervention.domain != null) intervention.removeFor(this)
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        intervention.remove()
        reset()
        GuardRuntime.hybrid?.wake()
    }

    override fun onInterrupt() {
        intervention.remove()
        reset()
    }

    private fun detach() {
        startup?.cancel()
        reset()
        intervention.removeFor(this)
        if (GuardRuntime.accessibility === this) {
            intervention.remove()
            GuardRuntime.accessibility = null
            GuardRuntime.connected.value = false
            GuardRuntime.hybrid?.wake()
        }
    }
    override fun onUnbind(intent: Intent?): Boolean { detach(); return super.onUnbind(intent) }
    override fun onDestroy() { detach(); super.onDestroy() }
}
