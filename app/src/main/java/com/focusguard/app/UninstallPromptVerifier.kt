package com.focusguard.app

object UninstallPromptVerifier {
    private val installerPackages = setOf(
        "com.android.packageinstaller",
        "com.android.settings",
        "com.google.android.packageinstaller",
        "com.miui.packageinstaller",
        "com.miui.securitycenter",
        "com.samsung.android.packageinstaller",
        "com.samsung.android.settings",
        "com.oplus.appdetail",
        "com.oplus.securitypermission",
        "com.coloros.safecenter",
        "com.iqoo.secure",
        "com.vivo.permissionmanager",
        "com.oneplus.security",
        "com.transsion.phonemaster",
        "com.android.vending",
        "com.android.launcher3",
        "com.google.android.apps.nexuslauncher",
        "com.miui.home",
        "com.sec.android.app.launcher",
        "com.oppo.launcher",
        "com.oneplus.launcher"
    )

    fun isVerifiedFocusGuardPrompt(
        installerPackage: String,
        focusGuardLabel: String,
        focusGuardPackage: String,
        visibleTexts: List<String>
    ): Boolean {
        if (installerPackage !in installerPackages) return false
        val texts = visibleTexts
            .map { it.trim().lowercase().replace('\u2019', '\'') }
            .filter { it.isNotBlank() }
        val label = focusGuardLabel.trim().lowercase()
        val targetIdentified = texts.any { it == focusGuardPackage.lowercase() } ||
            (label.isNotBlank() && texts.any { it == label || it.contains(label) })
        val uninstallAction = texts.any { it.contains("uninstall") }
        val confirmation = texts.any { text ->
            text.contains("do you want to uninstall") ||
                text.contains("uninstall this app") ||
                text.contains("uninstall app") ||
                text.contains("uninstall $label") ||
                text.contains("app will be removed") ||
                text.contains("remove this app") ||
                text.contains("delete this app")
        }
        return targetIdentified && uninstallAction && confirmation
    }
}
