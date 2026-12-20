package com.focusguard.app

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import android.provider.Telephony
import android.telecom.TelecomManager

object ProtectedApps {
    private val builtIn = BuiltInCompatibilityPackages.packages + setOf(
        "com.focusguard.app", "android", "com.android.sdksetup", "com.google.android.setupwizard", "com.android.settings", "com.android.systemui",
        "com.android.phone", "com.android.server.telecom", "com.android.emergency",
        "com.google.android.apps.safetyhub", "com.android.dialer", "com.google.android.dialer",
        "com.android.incallui", "com.samsung.android.incallui", "com.samsung.android.dialer",
        "com.android.contacts", "com.google.android.contacts", "com.samsung.android.app.contacts",
        "com.android.deskclock", "com.google.android.deskclock", "com.sec.android.app.clockpackage",
        "com.android.camera", "com.android.camera2", "com.google.android.GoogleCamera",
        "com.sec.android.app.camera", "com.google.android.permissioncontroller",
        "com.android.permissioncontroller", "com.android.packageinstaller", "com.google.android.packageinstaller",
        "com.miui.securitycenter", "com.samsung.android.settings", "com.android.launcher3",
        "com.google.android.apps.nexuslauncher", "com.sec.android.app.launcher", "com.miui.home"
    )
    @Volatile private var resolved = builtIn
    fun contains(pkg: String) = pkg in resolved
    fun refresh(context: Context) {
        val pm = context.packageManager
        val found = builtIn.toMutableSet()
        found.add(context.packageName)
        runCatching { context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage }.getOrNull()?.let(found::add)
        runCatching { Telephony.Sms.getDefaultSmsPackage(context) }.getOrNull()?.let(found::add)
        listOf(Intent(Intent.ACTION_DIAL), Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CONTACTS),
            Intent(Intent.ACTION_VIEW, ContactsContract.Contacts.CONTENT_URI),
            Intent(AlarmClock.ACTION_SHOW_ALARMS), Intent(AlarmClock.ACTION_SET_ALARM),
            Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA), Intent(MediaStore.ACTION_IMAGE_CAPTURE),
            Intent(Settings.ACTION_SETTINGS), Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        ).forEach { intent ->
            runCatching {
                pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName?.let(found::add)
                pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)
                    .filter { it.activityInfo.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM != 0 }
                    .forEach { found.add(it.activityInfo.packageName) }
            }
        }
        resolved = found
    }

    fun sanitize(settings: SettingsData) = settings.copy(
        modes = settings.modes.filterKeys { !contains(it) },
        windows = settings.windows.map { it.copy(packages = it.packages.filterNot(::contains).toSet()) }
    )
}
