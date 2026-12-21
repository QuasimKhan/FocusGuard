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

    @Test fun packagedDomainIndexHasExactlyTheSourceCoverage() {
        val index = app.assets.open("domains.idx").use(DomainIndex::read)
        val source = java.io.File("src/main/assets/blocked_domains.txt").useLines { lines ->
            lines.map { it.trim().lowercase() }.filter { it.isNotBlank() && !it.startsWith('#') }
                .map { it.removePrefix("www.").trimEnd('.') }.toSet()
        }
        assertTrue(source.containsAll(index))
        for (host in source) {
            var suffix = host
            while (suffix !in index && '.' in suffix.substringAfter('.', "")) {
                suffix = suffix.substringAfter('.')
            }
            assertTrue("Rule missing for $host", suffix in index)
        }
        assertFalse("example.invalid" in index)
        assertFalse("00000.uno.invalid" in index)
        assertFalse("例子.invalid" in index)
    }

    @Test fun damagedIndexIsRejectedBeforeUse() {
        val bytes = app.assets.open("domains.idx").use { it.readBytes() }
        assertTrue(runCatching { DomainIndex.read(bytes.inputStream(0, bytes.size - 1)) }.isFailure)
        bytes[bytes.lastIndex] = (bytes.last().toInt() xor 1).toByte()
        assertTrue(runCatching { DomainIndex.read(bytes.inputStream()) }.isFailure)
    }

    @Test fun bundledDomainsDoNotRequireVpn() = runBlocking {
        repo.initialize().join()
        assertTrue(DomainBlocklist.ensureLoaded(app) > 0)
        val listed = "sub.00000.uno"
        repo.settings { it.copy(browserAdult=true,web=false,domains=setOf("example.org")) }.join()
        assertTrue(DomainBlocklist.isBlocked(app,listed,browser=true))
        assertTrue(DomainBlocklist.isBlocked(app,"https://www.1-1ads.com/path",browser=true))
        assertFalse(DomainBlocklist.isBlocked(app,listed))
        repo.settings { it.copy(browserAdult=false,web=true) }.join()
        assertFalse(DomainBlocklist.isBlocked(app,listed,browser=true))
        assertTrue(DomainBlocklist.isBlocked(app,listed))
        assertTrue(DomainBlocklist.isBlocked(app,"example.org",browser=true))
    }

    @Test fun deniedAccessDoesNotCommitProtectedOperations() = runBlocking {
        repo.initialize().join()
        repo.finishSetup().join()
        assertFalse(repo.state.value!!.runtime.ready)
        repo.beginProtected { state,t -> state.start(t,"Focus") }.join()
        assertNull(repo.state.value!!.runtime.session)
        repo.settings { it.copy(windows=listOf(allDay)) }.join()
        assertTrue(repo.state.value!!.settings.windows.isEmpty())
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
