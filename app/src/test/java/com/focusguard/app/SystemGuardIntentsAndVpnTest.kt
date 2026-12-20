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
@org.robolectric.annotation.Config(sdk = [34])
class SystemGuardIntentsAndVpnTest {
    private lateinit var context: Context
    private fun setPolicy(master: Boolean = true,strict: Boolean = false) = kotlinx.coroutines.runBlocking {
        context.repo.initialize().join()
        context.repo.transact { s,_ -> s.copy(settings=SettingsData(master=master,web=true),runtime=RuntimeData(strict=strict)) }
    }

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        context.getSystemService(android.app.AppOpsManager::class.java)
        context.getSharedPreferences("focus_guard_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    @After
    fun tearDown() {
        context.finishServiceWork()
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
        GuardRuntime.connected.value = false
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
        setPolicy(strict = true)


        val controller = Robolectric.buildService(DnsVpnService::class.java)
        val service = controller.create().get()
        service.onRevoke()

        assertFalse(DnsVpnService.isTunnelActive)
        assertTrue(context.repo.state.value!!.settings.web)
    }

    @Test
    fun masterPauseStopsVpnWithoutClearingConfiguredPreference() {

        setPolicy(master = false)

        val controller = Robolectric.buildService(DnsVpnService::class.java)
        val service = controller.create().get()
        service.onStartCommand(Intent(context, DnsVpnService::class.java).apply {
            action = DnsVpnService.ACTION_MASTER_PAUSE
        }, 0, 1)

        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        assertFalse(DnsVpnService.isTunnelActive)
        assertTrue(context.repo.state.value!!.settings.web)
        assertTrue(shadowOf(notificationManager).allNotifications.isEmpty())
    }

    @Test
    fun vpnServiceRejectsNormalStartWhileMasterIsOff() {

        setPolicy(master = false)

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
        assertTrue(context.repo.state.value!!.settings.web)
        assertTrue(shadowOf(notificationManager).allNotifications.isEmpty())
    }

    @Test fun batteryRequestTargetsOnlyFocusGuard() {
        assertEquals(SystemGuardIntents.BatteryPanel.REQUEST,SystemGuardIntents.openUnrestrictedBatterySettings(context))
        val intent = shadowOf(RuntimeEnvironment.getApplication()).nextStartedActivity
        assertEquals(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,intent.action)
        assertEquals("package:${context.packageName}",intent.dataString)
    }

    @Test fun unavailableBatteryRequestFallsBackToAppDetails() {
        val attempts = mutableListOf<Intent>()
        val panel = SystemGuardIntents.chooseBatteryPanel(context,false) {
            attempts += it
            it.action != Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS
        }
        assertEquals(SystemGuardIntents.BatteryPanel.APP_DETAILS,panel)
        val intent = attempts.last()
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,intent.action)
        assertEquals("package:${context.packageName}",intent.dataString)
    }

    @Test fun adminRequiresExplicitActivationAndCannotBeRemovedInAppDuringLocks() = kotlinx.coroutines.runBlocking {
        setPolicy(strict=true)
        val manager = context.getSystemService(android.app.admin.DevicePolicyManager::class.java)
        val component = android.content.ComponentName(context,FocusDeviceAdminReceiver::class.java)
        val request = SystemGuardIntents.deviceAdminIntent(context)
        assertEquals(0,request.flags and Intent.FLAG_ACTIVITY_NEW_TASK)
        assertEquals(android.app.admin.DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN,request.action)
        assertFalse(UninstallProtection.active(context))
        shadowOf(manager).setActiveAdmin(component)
        UninstallProtection.remove(context).join()
        assertTrue(UninstallProtection.active(context))
        context.repo.transact { s,t -> s.copy(runtime = RuntimeData()).start(t,"Test") }
        UninstallProtection.remove(context).join()
        assertTrue(UninstallProtection.active(context))
        context.repo.transact { s,_ -> s.copy(runtime = RuntimeData()) }
        UninstallProtection.remove(context).join()
        assertFalse(UninstallProtection.active(context))
    }
}
