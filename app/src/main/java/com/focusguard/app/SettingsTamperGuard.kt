package com.focusguard.app

/** Usage events expose an activity class, not the target of a generic App Info screen. */
object SettingsTamperGuard {
    private val dedicated = setOf(
        "com.android.settings.Settings\$DateTimeSettingsActivity",
        "com.android.settings.Settings\$PrivateDnsSettingsActivity",
        "com.android.settings.datetime.DateTimeSettings",
        "com.android.settings.network.PrivateDnsSettings"
    )
    fun matches(signal: UsageSignal, state: FocusState, repairing: Boolean): Boolean =
        state.runtime.ready && state.runtime.strict && state.settings.master && !repairing &&
            signal.pkg == "com.android.settings" && signal.activity in dedicated &&
            ("Dns" !in signal.activity || state.settings.web)
}
