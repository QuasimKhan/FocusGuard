package com.focusguard.app

import android.app.Service
import android.content.Context
import android.content.Intent
import android.provider.Settings
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class SystemGuardIntentsAndVpnTest {
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences("focus_guard_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    @After
    fun tearDown() {
        context.getSharedPreferences("focus_guard_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    @Test
    fun safeStartActivityDoesNotThrowWhenNoActivityResolves() {
        val unresolvable = Intent("com.focusguard.app.NON_EXISTENT_ACTION")
        assertFalse(SystemGuardIntents.safeStartActivity(context, unresolvable, fallbackIntent = null))
    }

    @Test
    fun accessibilitySystemCheckDetectsSecureSettingEvenBeforeServiceBind() {
        FocusAccessibilityService.isConnected = false
        assertFalse(SystemGuardIntents.isAccessibilityEnabledInSystem(context))

        val component = "${context.packageName}/${FocusAccessibilityService::class.java.name}"
        Settings.Secure.putString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            component
        )
        assertTrue(SystemGuardIntents.isAccessibilityEnabledInSystem(context))
    }

    @Test
    fun dnsVpnServiceStopsCleanlyWhenEstablishReturnsNull() {
        val controller = Robolectric.buildService(DnsVpnService::class.java)
        val service = controller.create().get()
        service.finishStartWithInterface(null)

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        assertFalse(DnsVpnService.isTunnelActive)
        assertTrue(shadowOf(nm).allNotifications.isEmpty())
    }

    @Test
    fun dnsVpnRevokeLeavesLockedPreferenceUntouchedWhileTunnelBecomesInactive() {
        FocusPrefs.engageStrictLock(context, cooldownMinutes = 30)
        FocusPrefs.setVpnEnabled(context, true)

        val controller = Robolectric.buildService(DnsVpnService::class.java)
        val service = controller.create().get()
        service.onRevoke()

        assertFalse(DnsVpnService.isTunnelActive)
        assertTrue(FocusPrefs.isVpnEnabled(context))
    }

    @Test
    fun masterPauseStopsVpnWithoutClearingConfiguredPreference() {
        FocusPrefs.setVpnEnabled(context, true)
        FocusPrefs.setMasterActive(context, false)

        val controller = Robolectric.buildService(DnsVpnService::class.java)
        val service = controller.create().get()
        service.onStartCommand(Intent(context, DnsVpnService::class.java).apply {
            action = DnsVpnService.ACTION_MASTER_PAUSE
        }, 0, 1)

        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        assertFalse(DnsVpnService.isTunnelActive)
        assertTrue(FocusPrefs.isVpnEnabled(context))
        assertTrue(shadowOf(notificationManager).allNotifications.isEmpty())
    }

    @Test
    fun vpnServiceRejectsNormalStartWhileMasterIsOff() {
        FocusPrefs.setVpnEnabled(context, true)
        FocusPrefs.setMasterActive(context, false)

        val controller = Robolectric.buildService(DnsVpnService::class.java)
        val service = controller.create().get()
        val result = service.onStartCommand(
            Intent(context, DnsVpnService::class.java),
            0,
            1
        )

        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        assertEquals(Service.START_NOT_STICKY, result)
        assertFalse(DnsVpnService.isTunnelActive)
        assertTrue(FocusPrefs.isVpnEnabled(context))
        assertTrue(shadowOf(notificationManager).allNotifications.isEmpty())
    }
}
