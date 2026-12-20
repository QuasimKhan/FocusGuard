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
    @Test fun ignoresWrongBroadcast() {
        val before = repo.state.value
        ScheduleBoundaryReceiver().onReceive(app,Intent("unknown"))
        assertSame(before,repo.state.value)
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
