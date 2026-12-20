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

    fun buildMonitoredPackages(feeds: Boolean, browser: Boolean): Set<String> = buildSet {
        if (feeds) addAll(shortVideoPackages)
        if (browser) addAll(supportedBrowserPackages)
    }.filterNot(ProtectedApps::contains).toSet()
}
