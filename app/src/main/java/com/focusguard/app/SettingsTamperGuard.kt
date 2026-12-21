package com.focusguard.app

/**
 * Evaluates Settings tamper signals:
 * - [matches] checks dedicated Date/Time and Private DNS usage-event activity classes.
 * - [matchWindow] inspects Accessibility text strictly inside Settings packages while a lock
 *   or non-break work session is active to catch only FocusGuard's own App info or Device Admin
 *   deactivation screens.
 */
object SettingsTamperGuard {
    enum class TamperTarget { NONE, APP_INFO, DEVICE_ADMIN }

    val settingsPackages: Set<String> = AccessibilityServiceScopeBuilder.settingsGuardPackages

    private val dedicated = setOf(
        "com.android.settings.Settings\$DateTimeSettingsActivity",
        "com.android.settings.Settings\$PrivateDnsSettingsActivity",
        "com.android.settings.datetime.DateTimeSettings",
        "com.android.settings.network.PrivateDnsSettings"
    )

    private val appInfoActionTokens = listOf(
        "force stop",
        "if you force stop",
        "stop app",
        "uninstall",
        "clear storage",
        "clear data",
        "delete app data",
        "erase all data",
        "all of this app's data"
    )

    private val strongAppInfoDialogTokens = listOf(
        "if you force stop",
        "clear storage",
        "clear data",
        "delete app data",
        "erase all data",
        "all of this app's data",
        "do you want to uninstall",
        "uninstall this app",
        "uninstall app"
    )

    private val dedicatedBatteryOrWifiMarkers = listOf(
        "use wi-fi",
        "turn on wi-fi",
        "wi-fi preferences",
        "saved networks",
        "add network",
        "battery optimization",
        "unrestricted",
        "optimized",
        "background restriction",
        "manage battery usage",
        "screen time since last full charge"
    )

    private val appListMarkers = listOf(
        "see all",
        "recently opened apps",
        "search apps",
        "manage apps",
        "all apps",
        "find my device"
    )

    private val deviceAdminContextTokens = listOf(
        "device admin",
        "device administrator",
        "admin app",
        "uninstall protection"
    )

    private val deviceAdminDeactivateTokens = listOf(
        "deactivate this device admin app",
        "deactivate this device administrator",
        "remove active admin"
    )

    fun matches(signal: UsageSignal, state: FocusState, repairing: Boolean): Boolean =
        state.runtime.ready && state.runtime.strict && state.settings.master && !repairing &&
            signal.pkg == "com.android.settings" && signal.activity in dedicated &&
            ("Dns" !in signal.activity || state.settings.web)

    fun shouldGuardSettings(state: FocusState, now: Now, repairing: Boolean = false): Boolean =
        state.runtime.ready &&
            state.settings.master &&
            state.runtime.banking == null &&
            !repairing &&
            state.protectingAccess(now)

    fun isMatchingSettingsWindow(
        pkg: String,
        rootPackage: String?,
        expectedWindowId: Int,
        actualWindowId: Int
    ): Boolean = pkg in settingsPackages &&
        pkg == rootPackage &&
        expectedWindowId == actualWindowId &&
        !BuiltInCompatibilityPackages.contains(pkg)

    fun matchWindow(
        pkg: String,
        state: FocusState,
        now: Now,
        repairing: Boolean,
        focusGuardLabel: String,
        focusGuardPackage: String,
        visibleTexts: List<String>
    ): TamperTarget {
        if (pkg !in settingsPackages || !shouldGuardSettings(state, now, repairing)) {
            return TamperTarget.NONE
        }
        val texts = visibleTexts
            .map { it.trim().lowercase().replace('\u2019', '\'') }
            .filter { it.isNotBlank() }
        if (texts.isEmpty()) return TamperTarget.NONE

        val labelLower = focusGuardLabel.trim().lowercase()
        val pkgLower = focusGuardPackage.trim().lowercase()
        if (!targetsFocusGuard(texts, labelLower, pkgLower)) return TamperTarget.NONE

        // 1. Device Admin deactivation screen (exclude activation screen and multi-admin list)
        val isActivateScreen = texts.any {
            it == "activate" ||
                Regex("(^|[^a-z])activate this device admin").containsMatchIn(it)
        }
        if (!isActivateScreen) {
            val hasExplicitDeactivatePhrase = texts.any { text ->
                deviceAdminDeactivateTokens.any { token -> text.contains(token) }
            }
            val hasDeactivateButton = texts.any { text ->
                text == "deactivate" ||
                    text == "deactivate app" ||
                    text.contains("deactivate $labelLower") ||
                    (pkgLower.isNotBlank() && text.contains("deactivate $pkgLower"))
            }
            val hasAdminContext = texts.any { text ->
                deviceAdminContextTokens.any { token -> text.contains(token) }
            }
            val isDeactivateConfirmDialog = hasDeactivateButton &&
                texts.any { it == "cancel" || it.contains("deactivate") } &&
                (hasAdminContext || texts.any {
                    it.contains("deactivate $labelLower") ||
                        (pkgLower.isNotBlank() && it.contains("deactivate $pkgLower"))
                })
            if (hasExplicitDeactivatePhrase || (hasDeactivateButton && hasAdminContext) || isDeactivateConfirmDialog) {
                return TamperTarget.DEVICE_ADMIN
            }
        }

        // 2. FocusGuard's own App Info / Force Stop / Uninstall / Clear Storage screen
        val hasAppInfoAction = texts.any { text ->
            appInfoActionTokens.any { token -> matchesActionToken(text, token) }
        }
        if (!hasAppInfoAction) return TamperTarget.NONE

        val hasStrongAppInfoDialog = texts.any { text ->
            strongAppInfoDialogTokens.any { token -> text.contains(token) }
        }
        val hasAppInfoPageTitle = texts.any {
            it == "app info" || it == "application info" || it == "app details"
        }
        val hasExactUninstallAction = texts.any { text ->
            text == "uninstall" ||
                (labelLower.isNotBlank() && text.startsWith("uninstall $labelLower")) ||
                (pkgLower.isNotBlank() && text.startsWith("uninstall $pkgLower"))
        }
        val hasExactForceStopAction = texts.any { text ->
            text == "force stop" ||
                text == "stop app" ||
                (labelLower.isNotBlank() && text.startsWith("force stop $labelLower"))
        }
        val hasExactStorageAction = texts.any { text ->
            text == "clear storage" || text == "clear data" || text.contains("clear storage") || text.contains("clear data")
        }

        val isDedicatedBatteryOrWifiPage = !hasStrongAppInfoDialog &&
            !hasAppInfoPageTitle &&
            !hasExactUninstallAction &&
            !hasExactStorageAction &&
            texts.any { text -> dedicatedBatteryOrWifiMarkers.any { marker -> text.contains(marker) } }
        if (isDedicatedBatteryOrWifiPage) return TamperTarget.NONE

        val isMultiAppList = !hasStrongAppInfoDialog && !hasAppInfoPageTitle && texts.count { text ->
            appListMarkers.any { marker -> text.contains(marker) }
        } >= 2
        if (isMultiAppList) return TamperTarget.NONE

        val actionCount = listOf(hasExactForceStopAction, hasExactUninstallAction, hasExactStorageAction).count { it }
        return if (hasStrongAppInfoDialog || hasAppInfoPageTitle || actionCount >= 2 || hasExactForceStopAction || hasExactStorageAction || hasExactUninstallAction) {
            TamperTarget.APP_INFO
        } else {
            TamperTarget.NONE
        }
    }

    private fun targetsFocusGuard(
        texts: List<String>,
        labelLower: String,
        pkgLower: String
    ): Boolean {
        val pkgRegex = if (pkgLower.isNotBlank()) {
            Regex("(^|[^a-z0-9_.])${Regex.escape(pkgLower)}([^a-z0-9_.]|$)")
        } else null
        return texts.any { text ->
            (pkgRegex != null && pkgRegex.containsMatchIn(text)) ||
                (labelLower.isNotBlank() && matchesExactLabel(text, labelLower))
        }
    }

    private fun matchesExactLabel(text: String, labelLower: String): Boolean {
        if (text == labelLower) return true
        if (text.startsWith("$labelLower\n")) return true
        val exactForms = listOf(
            "app info: $labelLower",
            "$labelLower app info",
            "$labelLower - app info",
            "force stop $labelLower",
            "force stop $labelLower?",
            "uninstall $labelLower",
            "uninstall $labelLower?",
            "do you want to uninstall $labelLower",
            "do you want to uninstall $labelLower?",
            "deactivate $labelLower",
            "deactivate $labelLower?",
            "clear $labelLower data",
            "clear $labelLower data?",
            "clear $labelLower storage",
            "clear $labelLower storage?",
            "manage $labelLower"
        )
        return text in exactForms ||
            Regex("^(force stop|uninstall|do you want to uninstall|deactivate|stop|clear)\\s+${Regex.escape(labelLower)}(\\s+(data|storage|app|now))?[?.!]*$")
                .matches(text)
    }

    private fun matchesActionToken(text: String, token: String): Boolean {
        if (token == "uninstall") {
            return text.contains("uninstall") && !text.contains("uninstalled")
        }
        return text.contains(token)
    }
}
