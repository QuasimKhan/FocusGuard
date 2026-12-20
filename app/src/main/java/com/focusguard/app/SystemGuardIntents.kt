package com.focusguard.app

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.view.accessibility.AccessibilityManager

object SystemGuardIntents {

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

    fun openAccessibilitySettings(context: Context): Boolean =
        safeStartActivity(
            context,
            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),
            fallbackIntent = Intent(Settings.ACTION_SETTINGS)
        )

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

    private fun startSystemPanel(context: Context, intent: Intent): Boolean = try {
        // Starting an activity can succeed even when package visibility filters resolveActivity.
        if (context !is android.app.Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        true
    } catch (_: RuntimeException) {
        false
    }

    enum class BatteryPanel { REQUEST, APP_DETAILS, LIST, UNAVAILABLE }

    fun openUnrestrictedBatterySettings(context: Context): BatteryPanel {
        val granted = runCatching { isBatteryUnrestricted(context) }.getOrDefault(false)
        return chooseBatteryPanel(context, granted) { startSystemPanel(context,it) }
    }

    internal fun chooseBatteryPanel(context: Context, granted: Boolean, launch: (Intent) -> Boolean): BatteryPanel {
        if (!granted && launch(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                Uri.fromParts("package", context.packageName, null)))) return BatteryPanel.REQUEST
        if (launch(appInfoIntent(context))) return BatteryPanel.APP_DETAILS
        if (launch(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))) return BatteryPanel.LIST
        return BatteryPanel.UNAVAILABLE
    }

    fun supportsOemAutoStart(context: Context): Boolean {
        return getOemAutoStartIntents().isNotEmpty() ||
            context.packageManager.hasSystemFeature("com.samsung.feature.samsung_experience_mobile")
    }

    fun openAutoStartSettings(context: Context) {
        for (intent in getOemAutoStartIntents()) {
            try {
                if (context.packageManager.resolveActivity(
                                intent,
                                PackageManager.MATCH_DEFAULT_ONLY
                        ) != null
                ) {
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(intent)
                    return
                }
            } catch (_: Exception) {}
        }
        openAppInfo(context)
    }

    fun openAppInfo(context: Context) {
        safeStartActivity(context, appInfoIntent(context), fallbackIntent = Intent(Settings.ACTION_SETTINGS))
    }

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
        context: Context,
        intent: Intent,
        fallbackIntent: Intent? = appInfoIntent(context)
    ): Boolean {
        val prepared = Intent(intent).apply {
            if (context !is android.app.Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            if (prepared.resolveActivity(context.packageManager) != null) {
                context.startActivity(prepared)
                return true
            }
        } catch (_: Exception) {}

        if (fallbackIntent != null) {
            val fallbackPrepared = Intent(fallbackIntent).apply {
                if (context !is android.app.Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                if (fallbackPrepared.resolveActivity(context.packageManager) != null) {
                    context.startActivity(fallbackPrepared)
                    return true
                }
            } catch (_: Exception) {}
        }
        return false
    }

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
