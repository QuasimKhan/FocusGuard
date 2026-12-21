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

class ScheduleCoordinatorTest {
    private val app = RuntimeEnvironment.getApplication()
    private val repo = app.repo
    @org.junit.Before fun load() { app.getSystemService(android.app.AppOpsManager::class.java); runBlocking { repo.initialize().join() } }
    @org.junit.After fun stop() = app.finishServiceWork()

    @Test fun concurrentReconcile() = runBlocking {
        // A fresh Robolectric boot hasn't accumulated 30 minutes of elapsed time.
        val now = repo.now()
        val old = now.later(-30).copy(boot = now.boot - 1, elapsed = 1000)
        repo.transact { s,_ -> s.start(old,"Test") }
        List(6) { async(Dispatchers.IO) { repo.reconcile() } }.awaitAll()
        val state = requireNotNull(repo.state.value)
        assertEquals(1,state.days.values.sumOf { it.sessions })
        assertNull(state.runtime.session)
    }
    @Test fun concurrentWriters() = runBlocking {
        List(10) { async(Dispatchers.IO) { repo.transact { s,t -> s.record(t.local.toLocalDate()) { it.attempt("a") } } } }.awaitAll()
        assertEquals(10,repo.state.value?.days?.values?.single()?.totalAttempts)
    }
    @Test fun rollback() = runBlocking {
        val initial = requireNotNull(repo.state.value)
        assertTrue(runCatching { repo.transact { _,_ -> error("interrupted") } }.isFailure)
        assertSame(initial,repo.state.value)
    }
    @Test fun restoreRejectsStaleReview() = runBlocking {
        val state = requireNotNull(repo.state.value)
        assertTrue(runCatching { repo.restore(Snapshot.from(state),state.settings.copy(work=13)) }.isFailure)
        assertSame(state,repo.state.value)
    }
    @Test fun restoreRejectsLock() = runBlocking {
        val state = repo.transact { _,_ -> strict }
        assertTrue(runCatching { repo.restore(Snapshot.from(enabled),state.settings) }.isFailure)
        assertTrue(repo.state.value!!.runtime.strict)
    }
    @Test fun restoreTwiceIsIdempotent() = runBlocking {
        val snapshot = Snapshot.from(enabled.record(noon.local.toLocalDate()) { it.credit(50,"Exam") })
        repeat(2) { repo.restore(snapshot,repo.state.value!!.settings) }
        assertEquals(snapshot.days,repo.state.value!!.days)
    }
    @Test fun resetRequiresOneFreshReviewAndKnownStatus() = runBlocking {
        val access = StorageAccess.AVAILABLE
        repo.observeAdmin(false)
        var count = 0
        val reset = { count++; true }
        val canceled = repo.review()!!
        canceled.cancel()
        assertFalse(repo.clearStorageAfterConfirmation(access,canceled,{false},reset))
        assertFalse(repo.clearStorageAfterConfirmation(access,repo.review(),{error("policy failure")},reset))
        repo.observeAdmin(false)
        val stale = repo.review()
        repo.observeAdmin(true)
        repo.observeAdmin(false)
        assertFalse(repo.clearStorageAfterConfirmation(access,stale,{false},reset))
        val previous = repo.state.value!!
        val preview = repo.review()
        val reviewed = repo.review()
        repo.transact { s,_ -> s.copy(runtime=s.runtime.copy(strict=true)) }
        repo.transact { _,_ -> previous }
        assertFalse(repo.clearStorageAfterConfirmation(access,reviewed,{false},reset))
        assertTrue(runCatching { repo.restore(Snapshot.from(previous),previous.settings,preview) }.isFailure)
        assertEquals(0,count)
        val refused = repo.review()
        assertFalse(repo.clearStorageAfterConfirmation(access,refused,{false}) { false })
        assertFalse(repo.clearStorageAfterConfirmation(access,refused,{false},reset))
        val fresh = repo.review()
        assertTrue(repo.clearStorageAfterConfirmation(access,fresh,{false},reset))
        assertFalse(repo.clearStorageAfterConfirmation(access,fresh,{false},reset))
        assertEquals(1,count)
    }

    @Test fun resetAndStartHaveOneWinner() = runBlocking {
        repo.observeAdmin(false)
        val ticket = repo.review()
        withTimeout(5000) {
            val cleared = async { repo.clearStorageAfterConfirmation(StorageAccess.AVAILABLE,ticket,{false}) { true } }
            val started = async { runCatching { repo.transact { s,t -> s.start(t,"Read") } }.isSuccess }
            assertTrue(cleared.await() xor started.await())
        }
    }

    @Test fun delayedDeactivationRequiresFreshPolicyCheck() = runBlocking {
        val policy = app.getSystemService(android.app.admin.DevicePolicyManager::class.java)
        val name = android.content.ComponentName(app,FocusDeviceAdminReceiver::class.java)
        Shadows.shadowOf(policy).setActiveAdmin(name)
        assertTrue(UninstallProtection.active(app))
        var requests = 0
        repeat(2) { repo.removeAdmin(repo.review()) { requests++ }.join() }
        assertEquals(1,requests)
        assertFalse(repo.clearStorageAfterConfirmation(StorageAccess.AVAILABLE,repo.review()) { error("still active") })
        policy.removeActiveAdmin(name)
        assertFalse(UninstallProtection.active(app))
        assertTrue(repo.clearStorageAfterConfirmation(StorageAccess.AVAILABLE,repo.review()) { true })
    }

    @Test fun ignoresWrongBroadcast() {
        val before = repo.state.value
        ScheduleBoundaryReceiver().onReceive(app,Intent("unknown"))
        assertSame(before,repo.state.value)
    }
    @Test fun lateAlarmAndOldActionsCannotFinishReplacementBreak() = runBlocking {
        val now = repo.now()
        val old = now.later(-26).copy(boot = now.boot - 1, elapsed = 1000)
        val initial = repo.transact { s,_ -> s.copy(settings=SettingsData(autoBreak=true,rest=5)).start(old,"Read") }
        val id = initial.runtime.session!!.id
        withTimeout(10000) {
            listOf(
                async { ScheduleCoordinator.check(app) },
                async { repo.reconcile() },
                async { repo.transact { s,t -> PomodoroActionReceiver.applyAction(s,t,id,"end") } }
            ).awaitAll()
        }
        val result = repo.state.value!!
        assertEquals(1,result.days.values.sumOf { it.sessions })
        assertTrue(result.runtime.session!!.rest)
        assertEquals(id,result.runtime.lastFinished?.id)
        var oldCallbacks = 0
        repo.ifCurrent(initial) { oldCallbacks++ }
        assertEquals(0,oldCallbacks)
        for (action in listOf("end","next"))
            assertEquals(result,PomodoroActionReceiver.applyAction(result,repo.now(),id,action))
    }
}

internal fun Context.finishServiceWork() {
    val job = repo.scope.coroutineContext.job
    job.cancel()
    runBlocking {
        withTimeout(5000) {
            while (!job.isCompleted) {
                Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
                delay(10)
            }
        }
    }
}
