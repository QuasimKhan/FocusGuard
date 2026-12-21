package com.focusguard.app

/**
 * Computes the minimal exact package set monitored by [FocusAccessibilityService].
 * Banking, payment, and railway apps stay permanently excluded. Settings packages are included
 * only when a lock or non-break work session is active and Banking & Travel Pause is off.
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

    val settingsGuardPackages = setOf(
        "com.android.settings",
        "com.samsung.android.settings",
        "com.samsung.android.lool",
        "com.miui.securitycenter",
        "com.coloros.safecenter",
        "com.oplus.safecenter",
        "com.oplus.securitypermission",
        "com.oplus.appdetail",
        "com.vivo.permissionmanager",
        "com.iqoo.secure",
        "com.oneplus.security",
        "com.transsion.phonemaster"
    )

    private val neverMonitored = BuiltInCompatibilityPackages.packages + setOf(
        "com.focusguard.app",
        "com.focusguard.app.test"
    )

    fun buildMonitoredPackages(
        feeds: Boolean,
        browser: Boolean,
        settingsGuard: Boolean = false
    ): Set<String> = buildSet {
        if (feeds) addAll(shortVideoPackages.filterNot(ProtectedApps::contains))
        if (browser) addAll(supportedBrowserPackages.filterNot(ProtectedApps::contains))
        if (settingsGuard) addAll(settingsGuardPackages)
    }.filterNot { it in neverMonitored }.toSet()
}
