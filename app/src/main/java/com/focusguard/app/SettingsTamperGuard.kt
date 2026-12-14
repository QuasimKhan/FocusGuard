package com.focusguard.app

enum class TamperProtectionType {
    NONE,
    UNINSTALL_CONFIRMATION,
    APP_INFO_OR_FORCE_STOP,
    ACCESSIBILITY_TOGGLE,
    DEVICE_ADMIN_DEACTIVATION,
    VPN_DISCONNECT,
    PROTECTED_SYSTEM_SETTING
}

data class TamperGuardDecision(
    val blocked: Boolean,
    val type: TamperProtectionType = TamperProtectionType.NONE,
    val preferDialogCancel: Boolean = false
)

/**
 * Pure decision engine for detecting FocusGuard Force Stop, Clear Data, Uninstall,
 * Accessibility/Device-Admin deactivation, and locked system settings tampering.
 */
object SettingsTamperGuard {
    val watchedPackages: Set<String> = setOf(
        "com.android.settings",
        "com.android.packageinstaller",
        "com.google.android.packageinstaller",
        "com.miui.securitycenter",
        "com.miui.packageinstaller",
        "com.samsung.android.packageinstaller",
        "com.samsung.android.settings",
        "com.oplus.securitypermission",
        "com.oplus.appdetail",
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

    private val forceStopOrStorageTokens = listOf(
        "force stop",
        "if you force stop",
        "misbehave",
        "stop app",
        "clear data",
        "clear storage",
        "delete app data",
        "erase all data",
        "all of this app's data",
        "app info",
        "storage & cache"
    )

    private val accessibilityDialogOrToggleTokens = listOf(
        "use focusguard",
        "stop focusguard",
        "turn off focusguard",
        "focusguard shortcut",
        "turn off shortcut",
        "use service",
        "allow focusguard to have full control"
    )

    private val accessibilityListMarkers = listOf(
        "downloaded apps",
        "downloaded services",
        "installed apps",
        "installed services",
        "screen readers",
        "talkback",
        "select to speak",
        "switch access",
        "interaction controls",
        "display size and text"
    )

    private val deviceAdminTokens = listOf(
        "device admin",
        "deactivate",
        "remove active admin",
        "device administrator"
    )

    private val vpnTokens = listOf(
        "disconnect",
        "forget vpn",
        "always-on vpn",
        "block connections without vpn",
        "focusguard dns",
        "focusguard website blocker"
    )

    private val privateDnsControlTokens = listOf(
        "private dns provider hostname",
        "private dns mode",
        "off",
        "automatic"
    )

    private val dateTimeControlTokens = listOf(
        "set time automatically",
        "use network-provided time",
        "use 24-hour format",
        "set date",
        "set time",
        "select time zone"
    )

    fun evaluate(
        packageName: String,
        tamperProtectionActive: Boolean,
        strictOrScheduleLocked: Boolean,
        vpnLocked: Boolean,
        focusGuardLabel: String,
        focusGuardPackage: String,
        visibleTexts: List<String>
    ): TamperGuardDecision {
        if (!tamperProtectionActive || packageName !in watchedPackages) {
            return TamperGuardDecision(blocked = false)
        }

        if (UninstallPromptVerifier.isVerifiedFocusGuardPrompt(
                installerPackage = packageName,
                focusGuardLabel = focusGuardLabel,
                focusGuardPackage = focusGuardPackage,
                visibleTexts = visibleTexts
            )
        ) {
            return TamperGuardDecision(
                blocked = true,
                type = TamperProtectionType.UNINSTALL_CONFIRMATION,
                preferDialogCancel = true
            )
        }

        val texts = visibleTexts
            .map { it.trim().lowercase().replace('\u2019', '\'') }
            .filter { it.isNotBlank() }

        val labelLower = focusGuardLabel.trim().lowercase()
        val pkgLower = focusGuardPackage.trim().lowercase()
        val targetsFocusGuard = texts.any { text ->
            (pkgLower.isNotBlank() && (text == pkgLower || text.contains(pkgLower))) ||
                (labelLower.isNotBlank() && (text == labelLower || text.contains(labelLower)))
        }

        if (targetsFocusGuard) {
            if (texts.any { text -> deviceAdminTokens.any { token -> text.contains(token) } }) {
                val isDialog = texts.any { it.contains("deactivate") && (it.contains("cancel") || it.contains("remove")) }
                return TamperGuardDecision(
                    blocked = true,
                    type = TamperProtectionType.DEVICE_ADMIN_DEACTIVATION,
                    preferDialogCancel = isDialog
                )
            }

            val isStopConfirmDialog = texts.any {
                it.contains("stop focusguard") ||
                    it.contains("turn off focusguard") ||
                    ((it.contains("stop") || it.contains("turn off")) &&
                        texts.any { btn -> btn == "cancel" || btn == "stop" || btn == "turn off" })
            }
            val isAccessibilityListPage = texts.any { text ->
                accessibilityListMarkers.any { marker -> text.contains(marker) }
            }
            val hasExplicitAccessibilityControl = texts.any { text ->
                accessibilityDialogOrToggleTokens.any { token -> text.contains(token) }
            }
            if (isStopConfirmDialog || (hasExplicitAccessibilityControl && !isAccessibilityListPage)) {
                return TamperGuardDecision(
                    blocked = true,
                    type = TamperProtectionType.ACCESSIBILITY_TOGGLE,
                    preferDialogCancel = isStopConfirmDialog
                )
            }

            if (packageName == "com.android.vending" && texts.any { it.contains("uninstall") }) {
                return TamperGuardDecision(
                    blocked = true,
                    type = TamperProtectionType.UNINSTALL_CONFIRMATION,
                    preferDialogCancel = false
                )
            }

            val hasForceStopOrStorage = texts.any { text ->
                forceStopOrStorageTokens.any { token -> text.contains(token) }
            }
            val hasAppInfoControls = texts.any { it.contains("uninstall") } &&
                texts.any { it.contains("force stop") || it.contains("open") || it.contains("permissions") }
            if (hasForceStopOrStorage || hasAppInfoControls) {
                val isConfirmDialog = texts.any {
                    it.contains("if you force stop") ||
                        it.contains("all of this app's data") ||
                        it.contains("erase all data") ||
                        it.contains("delete app data")
                }
                return TamperGuardDecision(
                    blocked = true,
                    type = TamperProtectionType.APP_INFO_OR_FORCE_STOP,
                    preferDialogCancel = isConfirmDialog
                )
            }

            if (vpnLocked && texts.any { text -> vpnTokens.any { token -> text.contains(token) } }) {
                return TamperGuardDecision(
                    blocked = true,
                    type = TamperProtectionType.VPN_DISCONNECT,
                    preferDialogCancel = texts.any { it == "cancel" }
                )
            }
        }

        if (strictOrScheduleLocked && isProtectedSystemSettingScreen(texts)) {
            return TamperGuardDecision(
                blocked = true,
                type = TamperProtectionType.PROTECTED_SYSTEM_SETTING,
                preferDialogCancel = false
            )
        }

        return TamperGuardDecision(blocked = false)
    }

    private fun isProtectedSystemSettingScreen(texts: List<String>): Boolean {
        val isPrivateDnsPage = texts.any { it.contains("private dns") } &&
            texts.any { text -> privateDnsControlTokens.any { token -> text == token || text.contains(token) } }
        val isDateTimePage = texts.any { text ->
            text.contains("set time automatically") ||
                text.contains("use network-provided time") ||
                ((text.contains("date & time") || text.contains("date and time")) &&
                    texts.any { ctl -> dateTimeControlTokens.any { token -> ctl.contains(token) } })
        }
        return isPrivateDnsPage || isDateTimePage
    }
}
