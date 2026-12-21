package com.focusguard.app

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.view.accessibility.AccessibilityManager

object SystemGuardIntents {
    private const val batteryRequest = Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS

    fun isAccessibilityEnabledInSystem(context: Context): Boolean {
        if (GuardRuntime.connected.value) return true
        val expectedComponent = ComponentName(context, FocusAccessibilityService::class.java)
        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
        val enabledInManager = am?.getEnabledAccessibilityServiceList(
            AccessibilityServiceInfo.FEEDBACK_ALL_MASK
        )?.any { info ->
            val serviceInfo = info.resolveInfo?.serviceInfo ?: return@any false
            serviceInfo.packageName == context.packageName &&
                serviceInfo.name == FocusAccessibilityService::class.java.name
        } == true
        if (enabledInManager) return true

        val enabledSetting = runCatching {
            Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            )
        }.getOrNull().orEmpty()
        if (enabledSetting.isBlank()) return false

        val full = expectedComponent.flattenToString()
        val short = expectedComponent.flattenToShortString()
        return enabledSetting.split(':').any { entry ->
            entry.equals(full, ignoreCase = true) || entry.equals(short, ignoreCase = true)
        }
    }

    fun isBatteryUnrestricted(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun openAccessibilitySettings(context: Context) = accessibilityPanel(context).opened != null

    internal fun accessibilityPanel(context: Context) = dispatch(context,
        listOf(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),Intent(Settings.ACTION_SETTINGS)))

    fun openNotificationSettings(context: Context): Boolean {
        val appNotifIntent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        }
        return safeStartActivity(
            context,
            appNotifIntent,
            fallbackIntent = appInfoIntent(context)
        )
    }

    fun openExactAlarmSettings(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val alarmIntent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
            data = Uri.parse("package:${context.packageName}")
        }
        return safeStartActivity(context, alarmIntent, fallbackIntent = appInfoIntent(context))
    }

    fun deviceAdminIntent(context: Context): Intent {
        val adminComponent = ComponentName(context, FocusDeviceAdminReceiver::class.java)
        return Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
            putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, adminComponent)
            putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, UninstallProtection.explanation)
        }
    }

    fun openVpnSettings(context: Context): Boolean =
        safeStartActivity(
            context,
            Intent(Settings.ACTION_VPN_SETTINGS),
            fallbackIntent = Intent(Settings.ACTION_WIRELESS_SETTINGS)
        )

    // Android can hide a handler from resolveActivity while still allowing the launch.
    // Never cache the decision across attempts, even within a single click.
    enum class Outcome { OPENED, WITHHELD, LOADING, UNAVAILABLE }
    data class Dispatch(val outcome: Outcome, val opened: Intent? = null)

    internal fun dispatch(
        context: Context, candidates: List<Intent>,
        protected: () -> Boolean? = { context.repo.state.value?.protectingAccess(context.repo.now()) },
        launch: (Intent) -> Boolean = { context.startActivity(it); true }
    ): Dispatch {
        var outcome = Outcome.UNAVAILABLE
        for ((index,candidate) in candidates.withIndex()) {
            val intent = Intent(candidate)
            // Manufacturer panels use ActivityResult even from a wrapped Compose context.
            if (intent.component == null && context !is android.app.Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val restricted = intent.action == Settings.ACTION_APPLICATION_DETAILS_SETTINGS || intent.component != null
            val active = protected()
            if (active != false && (restricted || alreadyGranted(context,intent.action))) {
                outcome = if (active == null) Outcome.LOADING else Outcome.WITHHELD
                if (index == 0) return Dispatch(outcome)
                continue
            }
            try {
                if (launch(intent)) return Dispatch(Outcome.OPENED,intent)
            } catch (_: RuntimeException) {
                // Missing or denied panel. Try the next permitted repair panel.
            }
        }
        return Dispatch(outcome)
    }

    private fun alreadyGranted(context: Context, action: String?) = runCatching {
        when (action) {
            Settings.ACTION_USAGE_ACCESS_SETTINGS -> UsageAccessMonitor.hasUsageAccess(context)
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION -> UsageAccessMonitor.hasOverlayPermission(context)
            Settings.ACTION_ACCESSIBILITY_SETTINGS -> GuardRuntime.connected.value
            Settings.ACTION_APP_NOTIFICATION_SETTINGS -> FocusNotifier.granted(context)
            Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM -> ScheduleCoordinator.canScheduleExact(context)
            batteryRequest,
            Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS -> isBatteryUnrestricted(context)
            else -> false
        }
    }.getOrDefault(false)

    enum class BatteryPanel { REQUEST, APP_DETAILS, LIST, UNAVAILABLE }

    fun openUnrestrictedBatterySettings(context: Context): BatteryPanel =
        chooseBatteryPanel(context,runCatching { isBatteryUnrestricted(context) }.getOrDefault(false)) {
            context.startActivity(it)
            true
        }

    internal fun chooseBatteryPanel(context: Context, granted: Boolean, launch: (Intent) -> Boolean): BatteryPanel {
        val candidates = buildList {
            if (!granted) add(Intent(batteryRequest,
                Uri.fromParts("package", context.packageName, null)))
            add(appInfoIntent(context))
            add(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
        return when (dispatch(context,candidates,launch = launch).opened?.action) {
            batteryRequest -> BatteryPanel.REQUEST
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS -> BatteryPanel.APP_DETAILS
            Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS -> BatteryPanel.LIST
            else -> BatteryPanel.UNAVAILABLE
        }
    }

    fun supportsOemAutoStart(context: Context): Boolean {
        return getOemAutoStartIntents().isNotEmpty() ||
            context.packageManager.hasSystemFeature("com.samsung.feature.samsung_experience_mobile")
    }

    fun openAutoStartSettings(context: Context, launch: (Intent) -> Unit): Boolean =
        dispatch(context,getOemAutoStartIntents(),launch = { launch(it); true }).opened?.component != null

    fun openAppInfo(context: Context) = safeStartActivity(context,appInfoIntent(context),null)

    fun openUsageAccessSettings(context: Context): Boolean {
        val withPackage = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
        }
        return safeStartActivity(
            context,
            withPackage,
            fallbackIntent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
        )
    }

    fun openOverlayPermissionSettings(context: Context): Boolean {
        val overlayIntent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        )
        return safeStartActivity(context, overlayIntent, fallbackIntent = appInfoIntent(context))
    }

    private fun appInfoIntent(context: Context): Intent =
        Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${context.packageName}")
        )

    internal fun safeStartActivity(
        context: Context, intent: Intent, fallbackIntent: Intent? = appInfoIntent(context)
    ) = dispatch(context,listOfNotNull(intent,fallbackIntent)).outcome == Outcome.OPENED

    private fun getOemAutoStartIntents(): List<Intent> {
        val brand = "${Build.BRAND} ${Build.MANUFACTURER}".lowercase()
        val list = mutableListOf<Intent>()

        if ("xiaomi" in brand || "redmi" in brand || "poco" in brand) {
            list +=
                    Intent().setComponent(
                                    ComponentName(
                                            "com.miui.securitycenter",
                                            "com.miui.permcenter.autostart.AutoStartManagementActivity"
                                    )
                            )
        }
        if ("oppo" in brand || "realme" in brand || "oneplus" in brand) {
            list +=
                    Intent().setComponent(
                                    ComponentName(
                                            "com.coloros.safecenter",
                                            "com.coloros.safecenter.permission.startup.StartupAppListActivity"
                                    )
                            )
            list +=
                    Intent().setComponent(
                                    ComponentName(
                                            "com.oplus.safecenter",
                                            "com.oplus.safecenter.permission.startup.StartupAppListActivity"
                                    )
                            )
        }
        if ("vivo" in brand || "iqoo" in brand) {
            list +=
                    Intent().setComponent(
                                    ComponentName(
                                            "com.vivo.permissionmanager",
                                            "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"
                                    )
                            )
            list +=
                    Intent().setComponent(
                                    ComponentName(
                                            "com.iqoo.secure",
                                            "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity"
                                    )
                            )
        }
        if ("oneplus" in brand) {
            list +=
                    Intent().setComponent(
                                    ComponentName(
                                            "com.oneplus.security",
                                            "com.oneplus.security.chainlaunch.view.ChainLaunchAppListActivity"
                                    )
                            )
        }
        if ("tecno" in brand || "infinix" in brand || "itel" in brand) {
            list +=
                    Intent().setComponent(
                                    ComponentName(
                                            "com.transsion.phonemaster",
                                            "com.cyin.himgr.autostart.AutoStartActivity"
                                    )
                            )
        }
        if ("samsung" in brand) list += Intent().setComponent(ComponentName(
            "com.samsung.android.lool","com.samsung.android.sm.battery.ui.BatteryActivity"))
        return list
    }
}
