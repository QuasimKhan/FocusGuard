package com.focusguard.app

import android.app.Application
import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import androidx.room.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString

@Entity(tableName = "records")
data class Record(@PrimaryKey val name: String, val value: String)

@Dao
interface Records {
    @Query("SELECT * FROM records") fun read(): List<Record>
    @Insert(onConflict = OnConflictStrategy.REPLACE) fun write(entries: List<Record>)
    @Query("DELETE FROM records") fun clear()
}

@Database(entities = [Record::class], version = 1)
abstract class FocusDatabase : RoomDatabase() {
    abstract fun records(): Records
}

class FocusApplication : Application() {
    val repository by lazy { FocusRepository(this) }
    val intervention by lazy { InterventionOverlayController() }
}

val Context.intervention get() = (applicationContext as FocusApplication).intervention
val Context.repo get() = (applicationContext as FocusApplication).repository

class FocusRepository(private val app: Context) {
    private val database = lazy { Room.databaseBuilder(app, FocusDatabase::class.java, "focus.db").build() }
    private val db by database
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    init {
        // All repository-owned writers must finish before Room releases its connection pool.
        scope.coroutineContext.job.invokeOnCompletion { if (database.isInitialized()) db.close() }
    }

    private val mutex = Mutex()
    private val data = MutableStateFlow<FocusState?>(null)
    val state = data.asStateFlow()
    val error = MutableStateFlow<String?>(null)
    val backup = BackupManager(app)
    private val boot by lazy { Settings.Global.getInt(app.contentResolver, Settings.Global.BOOT_COUNT, -1) }
    fun now() = Now(SystemClock.elapsedRealtime(), System.currentTimeMillis(), boot)

    fun initialize() = scope.launch {
        try {
            mutex.withLock {
                if (data.value != null) return@launch
                ProtectedApps.refresh(app)
                val rows = db.records().read().associate { it.name to it.value }
                val initial = if (rows.isEmpty()) {
                    val restored = backup.systemSnapshot()
                    if (restored != null) FocusState(restored.settings, days = restored.days)
                    else LegacyImport.load(app, now())
                } else FocusState(
                    Snapshot.json.decodeFromString(rows.getValue("settings")),
                    Snapshot.json.decodeFromString(rows.getValue("runtime")),
                    rows.filterKeys { it.startsWith("day/") }.mapKeys { it.key.removePrefix("day/") }
                        .mapValues { Snapshot.json.decodeFromString<Day>(it.value) },
                    rows.getValue("revision").toLong()
                )
                val sanitized = initial.copy(settings = ProtectedApps.sanitize(initial.settings),
                    days = initial.days.mapValues { (_, day) -> day.copy(
                        screen = day.screen.filterKeys { !ProtectedApps.contains(it) },
                        attempts = day.attempts.filterKeys { !ProtectedApps.contains(it) }) })
                Snapshot.from(sanitized).validate()
                val next = if (rows.isEmpty() || sanitized != initial) persist(null, sanitized) else initial
                DomainBlocklist.prepare(next.settings.domains)
                data.value = next
                error.value = null
                backup.resume(next)
            }
            reconcile()
            ScheduleCoordinator.arm(app, data.value!!)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            error.value = "Could not load saved data. Your original files are intact."
        }
    }

    private fun persist(before: FocusState?, after: FocusState): FocusState {
        val next = after.copy(revision = after.revision + 1)
        val changes = buildList {
            add(Record("revision", next.revision.toString()))
            if (before?.settings != next.settings) add(Record("settings", Snapshot.json.encodeToString(next.settings)))
            if (before?.runtime != next.runtime) add(Record("runtime", Snapshot.json.encodeToString(next.runtime)))
            if (before?.days !== next.days) next.days.forEach { (date, day) ->
                if (before?.days?.get(date) != day) add(Record("day/$date", Snapshot.json.encodeToString(day)))
            }
        }
        db.runInTransaction {
            if (before == null) db.records().clear()
            db.records().write(changes)
        }
        return next
    }

    suspend fun transact(replace: Boolean = false, change: (FocusState, Now) -> FocusState) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val old = data.value ?: error("Storage is unavailable")
            val clock = now()
            val updated = change(old, clock)
            if (old == updated) return@withLock old
            val next = persist(if (replace) null else old, updated.copy(revision = old.revision))
            if (next.settings.domains != old.settings.domains) DomainBlocklist.prepare(next.settings.domains)
            data.value = next
            if (old.settings != next.settings || old.days !== next.days) backup.changed(next,old.settings != next.settings || old.runtime.session != next.runtime.session)
            if (old.runtime != next.runtime || old.settings != next.settings) {
                runCatching { ScheduleCoordinator.changed(app, old, next, clock) }
                    .onFailure { error.value = "Check alerts and timing in Settings." }
            }
            next
        }
    }

    suspend fun reconcile() = transact { current, time -> current.reconcile(time) }

    fun update(change: (FocusState, Now) -> FocusState) = scope.launch {
        try {
            transact(change = change)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            error.value = "Could not save that change. Please retry."
        }
    }

    fun settings(change: (SettingsData) -> SettingsData) = update { state, now ->
        val next = ProtectedApps.sanitize(change(state.settings))
        val result = state.changeSettings(next, now)
        if (result.settings != next) error.value = "Finish the active lock before making this change."
        result
    }

    suspend fun restore(snapshot: Snapshot, reviewed: SettingsData) {
        snapshot.validate()
        transact(replace = true) { old, now ->
            require(!old.locked(now) && old.runtime.session == null && old.settings == reviewed)
            val portable = snapshot.copy(settings = ProtectedApps.sanitize(snapshot.settings))
            val days = portable.days.mapValues { (_, d) -> d.copy(
                screen = d.screen.filterKeys { !ProtectedApps.contains(it) },
                attempts = d.attempts.filterKeys { !ProtectedApps.contains(it) }) }
            val conflicts = old.days.keys.any { date ->
                val live = old.days.getValue(date)
                val incoming = days[date]
                live != incoming && live != Day()
            }
            if (conflicts) backup.preserve(old)
            FocusState(portable.settings, RuntimeData(ready = old.runtime.ready), days)
        }
        GuardRuntime.passes.clear()
        GuardRuntime.refresh(app)
    }
}
