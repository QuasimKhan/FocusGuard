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

class RecoveryAndRolesTest {
    private val app = RuntimeEnvironment.getApplication()
    private val repo = app.repo
    private val manager = app.getSystemService(NotificationManager::class.java)
    @org.junit.After fun cleanUp() = app.finishServiceWork()

    @Test fun defaultDialerChangeOverridesStaleRules() {
        val telecom = Shadows.shadowOf(app.getSystemService(android.telecom.TelecomManager::class.java))
        telecom.setDefaultDialerPackage("example.phone")
        ProtectedApps.refresh(app)
        val rule = SettingsData(modes=mapOf("example.phone" to LockAction.BLOCK))
        assertTrue(ProtectedApps.sanitize(rule).modes.isEmpty())
        telecom.setDefaultDialerPackage("example.other")
        ProtectedApps.refresh(app)
        assertEquals(rule,ProtectedApps.sanitize(rule))
    }

    @Test fun channelRecreationRetainsMutedChoice() {
        val kind = FocusNotifier.Kind.BLOCK
        manager.createNotificationChannel(NotificationChannel(kind.id,"Prior alerts",NotificationManager.IMPORTANCE_NONE))
        FocusNotifier.initializeChannels(app)
        assertEquals(NotificationManager.IMPORTANCE_NONE,manager.getNotificationChannel(kind.id).importance)
    }

    @Test fun localAndSystemSnapshotsExcludeRuntime() = runBlocking {
        val source = strict.start(noon,"Private").copy(settings=SettingsData(
            windows=listOf(allDay),modes=mapOf("com.android.phone" to LockAction.BLOCK)))
        val file = java.io.File(app.filesDir,"portable.json")
        file.writeBytes(Snapshot.from(source).encode())
        repo.initialize().join()
        val initial = requireNotNull(repo.state.value)
        assertEquals(listOf(allDay),initial.settings.windows)
        assertTrue(initial.settings.modes.isEmpty())
        assertFalse(initial.runtime.ready)
        assertFalse(initial.runtime.strict)
        assertFalse(initial.active(noon))
        assertNull(initial.runtime.session)
        file.delete()
        repo.initialize().join()
        assertSame(initial,repo.state.value)
    }

    @Test fun truncatedSystemFileIsPreserved() = runBlocking {
        val file = java.io.File(app.filesDir,"portable.json")
        file.writeText("{")
        repo.initialize().join()
        assertNull(repo.state.value)
        assertNotNull(repo.error.value)
        assertEquals("{",file.readText())
    }

    @Test fun restoreDoesNotInheritMissingInstallKey() = runBlocking {
        val prefs = app.getSharedPreferences("backup_device",Context.MODE_PRIVATE)
        prefs.edit().putString("tree","content://documents/tree/test")
            .putString("wrapped","AA==").putLong("verified",100L).commit()
        assertTrue(runCatching { repo.backup.export() }.isFailure)
        assertEquals(100L,repo.backup.status.value.saved)
        assertTrue(repo.backup.status.value.message.contains("failed"))
    }

    @Test fun noPermissionCannotReadOrReplaceState() = runBlocking {
        repo.initialize().join()
        val original = requireNotNull(repo.state.value)
        val password = "Example recovery phrase".toCharArray()
        assertTrue(runCatching { repo.backup.read(android.net.Uri.parse("content://missing/file"),password) }.isFailure)
        assertTrue(password.all { it.code == 0 })
        assertSame(original,repo.state.value)
    }

    @Test fun noWorkWhileBeforeUnlock() {
        BootReceiver().onReceive(app,Intent(Intent.ACTION_LOCKED_BOOT_COMPLETED))
        assertNull(repo.state.value)
    }

    @Test fun olderRequestAdoptsCurrentScopeOnce() {
        val settings = SettingsData(windows=listOf(allDay))
        val prior = enabled.copy(settings=settings, runtime=RuntimeData(ready=true, recovering=noon.after(15)))
        val loaded = prior.reconcile(noon.later(8))
        assertEquals(420000L,loaded.runtime.recovering!!.duration)
        assertEquals(settings.windows,loaded.runtime.recoveryReview!!.windows)
        val marker = prior.copy(runtime=prior.runtime.copy(strict=true,recovering=noon.after(0)))
            .reconcile(noon.later(16))
        assertTrue(marker.runtime.recoveryReview!!.waited)
        assertFalse(marker.requestUnlock(noon.later(16)).active(noon.later(76)))
    }

    @Test fun failedDatabaseReadPreservesDataUntilNonDestructiveRetry() = runBlocking {
        val db = androidx.room.Room.databaseBuilder(app,FocusDatabase::class.java,"focus.db")
            .allowMainThreadQueries().build()
        try {
            val bad = Record("settings","truncated")
            db.records().write(listOf(bad))
            repo.initialize().join()
            assertNull(repo.state.value)
            assertNotNull(repo.error.value)
            var requests = 0
            assertFalse(repo.clearStorageAfterConfirmation(StorageAccess.AVAILABLE,null,{false}) { requests++; true })
            assertEquals(0,requests)
            assertEquals(listOf(bad),db.records().read())
            // Model a successful read after storage becomes available again.
            db.records().write(listOf(Record("revision","4"),Record("runtime","{}"),Record("settings","{}")))
            repo.initialize().join()
            assertNotNull(repo.state.value)
            assertNull(repo.error.value)
        } finally { db.close() }
    }
}
