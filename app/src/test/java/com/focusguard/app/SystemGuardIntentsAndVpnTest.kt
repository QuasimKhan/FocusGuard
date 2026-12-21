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
        assertEquals(SystemGuardIntents.Outcome.UNAVAILABLE,SystemGuardIntents.dispatch(context,listOf(unresolvable)) {
            throw android.content.ActivityNotFoundException()
        }.outcome)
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
        setPolicy()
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

    @Test fun lockedAppInfoAndFallbackDoNotOpen() {
        setPolicy(strict=true)
        val info = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            android.net.Uri.parse("package:${context.packageName}"))
        assertFalse(SystemGuardIntents.safeStartActivity(context,info))
        assertEquals(SystemGuardIntents.Outcome.WITHHELD,SystemGuardIntents.dispatch(context,listOf(Intent("no.such.panel"),info)) {
            assertFalse(it.action == Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
            false
        }.outcome)
    }

    @Test fun staleResetSheetCannotEraseAnActiveLock() = kotlinx.coroutines.runBlocking {
        setPolicy(strict=true)
        assertFalse(context.repo.clearStorageAfterConfirmation(StorageAccess.AVAILABLE,context.repo.review()))
        assertFalse(context.repo.clearStorageAfterConfirmation(StorageAccess.PROTECTED,context.repo.review()))
        assertTrue(context.repo.state.value!!.runtime.strict)
    }

    @Test fun staleResetSheetCannotEraseAfterAdminActivation() = kotlinx.coroutines.runBlocking {
        setPolicy()
        val manager = context.getSystemService(android.app.admin.DevicePolicyManager::class.java)
        shadowOf(manager).setActiveAdmin(android.content.ComponentName(context,FocusDeviceAdminReceiver::class.java))
        assertFalse(context.repo.clearStorageAfterConfirmation(StorageAccess.AVAILABLE,context.repo.review()))
        assertTrue(UninstallProtection.active(context))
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
    @Test fun everyAttemptUsesLiveTimeAndRealLaunchResult() {
        val info = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,android.net.Uri.fromParts("package",context.packageName,null))
        val work = enabled.copy(settings = SettingsData(lockWork=false)).start(noon,"")
        val schedule = enabled.copy(settings = SettingsData(windows=listOf(allDay.copy(startMinute=721,endMinute=760))))
        val sent = mutableListOf<Intent>()
        for (mode in listOf(null, strict, strict.requestUnlock(noon), work, enabled.start(noon,""), schedule)) {
            val result = SystemGuardIntents.dispatch(context,listOf(info,Intent(Settings.ACTION_SETTINGS)),
                { mode?.protectingAccess(noon.later(1)) }) { sent += it; true }
            assertEquals(if (mode == null) SystemGuardIntents.Outcome.LOADING else SystemGuardIntents.Outcome.WITHHELD,result.outcome)
        }
        assertTrue(sent.isEmpty())
        var clock = noon
        val repair = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,info.data)
        val list = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        SystemGuardIntents.dispatch(context,listOf(repair,info,list),{ schedule.protectingAccess(clock) }) {
            sent += it
            clock = noon.later(1)
            if (it.action == repair.action) throw SecurityException()
            true
        }
        assertEquals(listOf(repair.action,list.action),sent.map { it.action })
        assertEquals(info.data,sent.first().data)
        val opened = SystemGuardIntents.dispatch(context,listOf(info),{ work.protectingAccess(noon.later(25)) }) { true }
        assertEquals(info.data,opened.opened?.data)
        assertEquals(info.action,opened.opened?.action)
    }

    @Test fun protectedRepairSkipsAllDetailsFallbacks() {
        setPolicy(strict=true)
        val actions = mutableListOf<String?>()
        val info = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
        for (action in listOf(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
            Settings.ACTION_APP_NOTIFICATION_SETTINGS, Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)) {
            SystemGuardIntents.dispatch(context,listOf(Intent(action),info)) {
                actions += it.action
                throw android.content.ActivityNotFoundException()
            }
        }
        assertFalse(SystemGuardIntents.openAppInfo(context))
        assertTrue(Settings.ACTION_MANAGE_OVERLAY_PERMISSION in actions)
        assertFalse(Settings.ACTION_APPLICATION_DETAILS_SETTINGS in actions)
        assertFalse(Settings.ACTION_SETTINGS in actions)
    }
    @Test fun manufacturerActivityRequiresAPermittedLaunchForResult() {
        val manufacturer = Intent().setComponent(android.content.ComponentName("example.vendor","Startup"))
        val seen = mutableListOf<Intent>()
        fun attempt(active: Boolean, accepted: Boolean) =
            SystemGuardIntents.dispatch(context,listOf(manufacturer),{active}) { seen += it; accepted }
        assertEquals(SystemGuardIntents.Outcome.WITHHELD,attempt(true,true).outcome)
        assertTrue(seen.isEmpty())
        assertEquals(SystemGuardIntents.Outcome.UNAVAILABLE,attempt(false,false).outcome)
        val sent = requireNotNull(attempt(false,true).opened)
        assertEquals(manufacturer.component,sent.component)
        assertEquals(0,sent.flags and Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
