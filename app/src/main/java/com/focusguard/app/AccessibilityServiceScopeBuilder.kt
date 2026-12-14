package com.focusguard.app

/**
 * Computes the minimal exact package set monitored by [FocusAccessibilityService] so banking,
 * payment, and railway apps are excluded from AccessibilityServiceInfo.packageNames.
 */
object AccessibilityServiceScopeBuilder {
    val shortVideoPackages = setOf(
        "com.google.android.youtube",
        "com.instagram.android",
        "com.facebook.katana",
        "com.facebook.lite"
    )

    val supportedBrowserPackages = setOf(
        "com.android.chrome",
        "com.brave.browser",
        "org.mozilla.firefox",
        "com.microsoft.emmx",
        "com.opera.browser",
        "com.sec.android.app.sbrowser",
        "com.duckduckgo.mobile.android",
        "com.vivaldi.browser",
        "com.kiwibrowser.browser",
        "com.mi.globalbrowser",
        "com.android.browser"
    )

    val launcherPackages = setOf(
        "com.android.launcher3",
        "com.google.android.apps.nexuslauncher",
        "com.miui.home",
        "com.sec.android.app.launcher",
        "com.oppo.launcher",
        "com.oneplus.launcher"
    )

    fun buildMonitoredPackages(
        blockedPackages: Set<String>,
        pausedPackages: Set<String>,
        scheduledPackages: Set<String>,
        shortsBlocked: Boolean,
        tamperProtectionActive: Boolean,
        tamperWatchedPackages: Set<String> = SettingsTamperGuard.watchedPackages,
        exemptPackages: Set<String> = BuiltInCompatibilityPackages.packages,
        focusGuardPackage: String = "com.focusguard.app"
    ): Set<String> {
        val result = linkedSetOf<String>()
        result.addAll(blockedPackages)
        result.addAll(pausedPackages)
        result.addAll(scheduledPackages)
        result.addAll(supportedBrowserPackages)
        if (shortsBlocked) {
            result.addAll(shortVideoPackages)
        }
        if (tamperProtectionActive) {
            result.addAll(tamperWatchedPackages)
        }
        result.addAll(launcherPackages)
        result.removeAll(exemptPackages)
        result.remove(focusGuardPackage)
        return result.filter { it.isNotBlank() }.toSet()
    }
}
