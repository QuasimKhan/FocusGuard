package com.focusguard.app

/** Pure gate for Accessibility events; callers supply active and focused window package evidence. */
object ForegroundEventGate {
    private val ignoredPackages = setOf(
        "com.android.systemui",
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller",
        "com.miui.home",
        "com.sec.android.app.launcher",
        "com.google.android.apps.nexuslauncher"
    )

    enum class AllowlistedAppStatus { NOT_ALLOWLISTED, CONFIRMED, UNCONFIRMED }

    fun allowsAppRuleEvaluation(isWindowStateChange: Boolean, isBoundaryRecheck: Boolean): Boolean =
        isWindowStateChange || isBoundaryRecheck

    fun allowlistedAppStatus(
        eventPackage: String?,
        focusedWindowPackage: String?,
        activeWindowPackage: String?,
        allowlistedPackages: Set<String>,
        focusGuardPackage: String
    ): AllowlistedAppStatus {
        val foregroundPackage = focusedWindowPackage ?: activeWindowPackage
        val eventAllowlisted = eventPackage in allowlistedPackages
        val foregroundAllowlisted = foregroundPackage in allowlistedPackages

        if (eventPackage != null && eventPackage != foregroundPackage) {
            if (foregroundPackage != null &&
                foregroundAllowlisted &&
                foregroundPackage != focusGuardPackage &&
                !isIgnored(foregroundPackage)
            ) {
                return AllowlistedAppStatus.CONFIRMED
            }
            return if (eventAllowlisted || foregroundAllowlisted) {
                AllowlistedAppStatus.UNCONFIRMED
            } else {
                AllowlistedAppStatus.NOT_ALLOWLISTED
            }
        }
        if (foregroundPackage == null) {
            return if (eventAllowlisted) {
                AllowlistedAppStatus.UNCONFIRMED
            } else {
                AllowlistedAppStatus.NOT_ALLOWLISTED
            }
        }
        if (!foregroundAllowlisted) {
            return if (eventAllowlisted) {
                AllowlistedAppStatus.UNCONFIRMED
            } else {
                AllowlistedAppStatus.NOT_ALLOWLISTED
            }
        }
        if (foregroundPackage == focusGuardPackage || isIgnored(foregroundPackage)) {
            return AllowlistedAppStatus.UNCONFIRMED
        }
        return AllowlistedAppStatus.CONFIRMED
    }

    fun accepts(
        eventPackage: String?,
        rootPackage: String?,
        focusedWindowPackage: String?,
        activeWindowPackage: String?,
        focusGuardPackage: String,
        masterActive: Boolean = true,
        isWindowStateChange: Boolean,
        isWindowContentChange: Boolean,
        isBoundaryRecheck: Boolean = false
    ): Boolean {
        if (!masterActive) return false
        if (!isBoundaryRecheck && !isWindowStateChange && !isWindowContentChange) return false
        val root = rootPackage?.takeIf { it.isNotBlank() } ?: return false
        if (root == focusGuardPackage || isIgnored(root)) return false
        if (!isBoundaryRecheck && eventPackage != root) return false
        if (eventPackage != null && eventPackage != root) return false

        // A focused system dialog/IME above the app wins; don't fall back to an underlying active window.
        val foregroundWindowPackage = focusedWindowPackage ?: activeWindowPackage ?: return false
        return foregroundWindowPackage == root && !isIgnored(foregroundWindowPackage)
    }

    private fun isIgnored(packageName: String): Boolean =
        packageName in ignoredPackages ||
            packageName.startsWith("com.android.inputmethod") ||
            packageName.startsWith("com.google.android.inputmethod") ||
            packageName.startsWith("com.samsung.android.honeyboard")
}

internal class WindowContentEventThrottle(
    private val minimumIntervalMs: Long
) {
    private var lastPackageName: String? = null
    private var lastEventElapsedMs = 0L

    init {
        require(minimumIntervalMs > 0L)
    }

    fun shouldProcess(packageName: String, nowElapsedMs: Long): Boolean {
        val elapsedSinceLastEvent = nowElapsedMs - lastEventElapsedMs
        if (lastPackageName == packageName &&
            nowElapsedMs >= lastEventElapsedMs &&
            elapsedSinceLastEvent < minimumIntervalMs
        ) {
            return false
        }

        lastPackageName = packageName
        lastEventElapsedMs = nowElapsedMs
        return true
    }

    fun reset() {
        lastPackageName = null
    }
}
