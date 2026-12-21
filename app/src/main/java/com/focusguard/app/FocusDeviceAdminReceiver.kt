package com.focusguard.app

import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent

object UninstallProtection {
    const val explanation = "Device admin adds a deactivation step before uninstall and stays active between sessions. Android Settings can still open FocusGuard’s App info. Your phone may still allow Force stop, clearing data or removal."

    private fun component(context: Context) = ComponentName(context, FocusDeviceAdminReceiver::class.java)

    fun status(context: Context): Boolean? = context.repo.observeAdmin(runCatching {
        context.getSystemService(DevicePolicyManager::class.java).isAdminActive(component(context))
    }.getOrNull())

    fun active(context: Context) = status(context) == true

    internal fun remove(context: Context, review: ManagementReview? = context.repo.review()) =
        context.repo.removeAdmin(review) {
            context.getSystemService(DevicePolicyManager::class.java).removeActiveAdmin(component(context))
        }

    fun warning(state: FocusState?, now: Now): String {
        val current = state
        val reasons = current?.activeLockLabels(now).orEmpty()
        if (reasons.isNotEmpty()) return reasons.joinToString("\n") +
            "\nDeactivating device admin removes the extra step before uninstall."
        return if (current == null) "Review any active session in FocusGuard. You can still deactivate device admin here."
            else "Check your local backup before uninstalling. Deactivation removes the extra step before uninstall."
    }
}

class FocusDeviceAdminReceiver : DeviceAdminReceiver() {
    override fun onEnabled(context: Context, intent: Intent) { context.repo.observeAdmin(true) }
    override fun onDisabled(context: Context, intent: Intent) { context.repo.observeAdmin(false) }

    override fun onDisableRequested(context: Context, intent: Intent): CharSequence =
        UninstallProtection.warning(context.repo.state.value, context.repo.now())
}
