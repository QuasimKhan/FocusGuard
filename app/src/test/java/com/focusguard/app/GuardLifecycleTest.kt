package com.focusguard.app

import org.junit.Assert.*
import org.junit.Test
import java.time.*

import android.content.Context
import android.content.Intent
import android.app.*
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.Config
import kotlinx.coroutines.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34],application = FocusApplication::class)

class GuardLifecycleTest {
    private val app = RuntimeEnvironment.getApplication()
    private val repo = app.repo
    @org.junit.After fun stop() {
        GuardRuntime.problem.value = null
        app.finishServiceWork()
    }

    @Test fun serviceDisconnectClearsReferences() {
        repeat(3) {
            val service = Robolectric.buildService(FocusAccessibilityService::class.java).create()
            val instance = service.get()
            GuardRuntime.accessibility = instance
            GuardRuntime.connected.value = true
            instance.onInterrupt()
            instance.onUnbind(Intent())
            service.destroy()
            assertNull(GuardRuntime.accessibility)
            assertFalse(GuardRuntime.connected.value)
            assertNull(app.intervention.target)
        }
    }

    @Test fun revokedOverlayPermissionDoesNotLeaveAWindow() {
        GuardRuntime.show(app,"example.social",LockDecision(LockAction.BLOCK,LockReason.GLOBAL_BLOCK),null)
        assertNull(app.intervention.target)
        assertNotNull(GuardRuntime.problem.value)
    }

    private fun failedAdd(error: RuntimeException) {
        val type = android.view.WindowManager::class.java
        val delegate = app.getSystemService(type)
        val broken = java.lang.reflect.Proxy.newProxyInstance(type.classLoader,arrayOf(type)) { _,method,params ->
            if (method.name == "addView") throw error
            method.invoke(delegate,*params.orEmpty())
        }
        org.robolectric.shadow.api.Shadow.extract<org.robolectric.shadows.ShadowContextImpl>(app.baseContext)
            .setSystemService(Context.WINDOW_SERVICE,broken)
        app.intervention.show(app,"example.app",LockDecision(LockAction.PAUSE,LockReason.MINDFUL_PAUSE),null,null,1)
        assertNull(app.intervention.target)
        assertNull(app.intervention.domain)
        assertNotNull(GuardRuntime.problem.value)
    }

    @Test fun detachedToken() = failedAdd(android.view.WindowManager.BadTokenException())
    @Test fun securityException() = failedAdd(SecurityException())

    @Test fun domainRuleCacheFollowsEdits() = runBlocking {
        repo.initialize().join()
        repo.settings { it.copy(domains=setOf("*.example.org")) }.join()
        assertTrue(DomainBlocklist.isBlocked(app,"https://test.example.org/private"))
        repo.settings { it.copy(domains=emptySet()) }.join()
        assertFalse(DomainBlocklist.isBlocked(app,"test.example.org"))
    }

    @Test fun permissionLossIsIndependentOfBanking() {
        val state = enabled.pauseBanking(noon)
        assertNotNull(state.runtime.banking)
        assertTrue(PermissionAudit(usage=true,display=true,guard=true).rulesReady)
        assertFalse(PermissionAudit(usage=true,display=false,guard=true).rulesReady)
    }

    @Test fun inventoryInvalidatesOnDemand() = runBlocking {
        val first = LaunchableAppInventory.load(app)
        assertSame(first,LaunchableAppInventory.cachedApps())
        LaunchableAppInventory.invalidate()
        assertNull(LaunchableAppInventory.cachedApps())
    }

    @Test fun dnsTransactionIdsChangeWithoutAlteringCache() {
        val cached = byteArrayOf(1,2,3,4)
        for (offset in listOf(28,48)) {
            val query = ByteArray(offset+12)
            query[offset] = 42
            query[offset+1] = 99
            val result = DnsVpnService.patchDnsTransactionId(cached,query,offset)
            assertEquals(42,result[0].toInt())
            assertEquals(99,result[1].toInt())
            assertEquals(1,cached[0].toInt())
        }
    }
}
