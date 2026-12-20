package com.focusguard.app

import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent

object UninstallProtection {
    const val explanation = "Android will ask you to deactivate FocusGuard before uninstalling it. This stays on after a session until you remove it in Settings."

    private fun component(context: Context) = ComponentName(context, FocusDeviceAdminReceiver::class.java)

    fun active(context: Context): Boolean = runCatching {
        context.getSystemService(DevicePolicyManager::class.java).isAdminActive(component(context))
    }.getOrDefault(false)

    fun remove(context: Context): kotlinx.coroutines.Job {
        val app = context.applicationContext
        // Serialize a user-confirmed removal with simultaneous lock changes.
        return app.repo.update { state, now ->
            if (state.locked(now)) {
                app.repo.error.value = "Finish your locks first, or manage device admin in Android Settings."
            } else if (active(app)) {
                runCatching { app.getSystemService(DevicePolicyManager::class.java).removeActiveAdmin(component(app)) }
                    .onFailure { app.repo.error.value = "Use Device admin apps in Android Settings to deactivate." }
            }
            state
        }
    }

    fun warning(state: FocusState?, now: Now): String {
        val current = state?.reconcile(now)
        val reason = when {
            current?.runtime?.strict == true -> "Strict Lock is active. You can request unlock in FocusGuard Settings."
            current?.runtime?.session?.locked == true -> "A locked focus session is still running."
            current?.active(now) == true -> "Your study hours are active."
            else -> "Check your local backup before uninstalling."
        }
        return "$reason Deactivating removes the uninstall safeguard."
    }
}

class FocusDeviceAdminReceiver : DeviceAdminReceiver() {
    override fun onDisableRequested(context: Context, intent: Intent): CharSequence =
        UninstallProtection.warning(context.repo.state.value, context.repo.now())
}
