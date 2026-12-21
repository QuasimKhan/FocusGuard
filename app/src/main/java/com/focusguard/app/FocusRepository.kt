package com.focusguard.app

import android.app.ActivityManager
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
import kotlinx.serialization.json.jsonObject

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

/** Process-local, single-use consent. A schedule edge also expires a review between callbacks. */
internal class ManagementReview(state: FocusState, private val opened: Now, private val policy: Long) {
    private val valid = java.util.concurrent.atomic.AtomicBoolean(true)
    private val version = state.accessVersion
    private val boundary = ScheduleSlotEvaluator.nextGlobalBoundary(state.eligibleWindows(),
        java.time.Instant.ofEpochMilli(opened.wall),opened.zone)?.at?.toEpochMilli()
    fun cancel() = valid.set(false)
    fun consume(state: FocusState, now: Now, currentPolicy: Long) =
        valid.getAndSet(false) && policy == currentPolicy && version == state.accessVersion &&
            opened.boot == now.boot && opened.zone == now.zone && now.elapsed - opened.elapsed in 0..300_000 &&
            now.wall >= opened.wall && (boundary == null || now.wall < boundary)
}

class FocusRepository(private val app: Context) {
    private var resetting = false
    @Volatile private var removingAdmin = false
    private var lastAdmin: Boolean? = null
    @Volatile private var policyVersion = 0L

    @Synchronized internal fun observeAdmin(status: Boolean?): Boolean? {
        if (lastAdmin != status) policyVersion++
        lastAdmin = status
        if (status == false) removingAdmin = false
        return status
    }

    internal fun review(current: FocusState? = data.value) =
        current?.let { ManagementReview(it,now(),policyVersion) }

    private val database = lazy { Room.databaseBuilder(app, FocusDatabase::class.java, "focus.db").build() }
    private val db by database
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    init {
        // All repository-owned writers must finish before Room releases its connection pool.
        scope.coroutineContext.job.invokeOnCompletion { if (database.isInitialized()) db.close() }
    }

    private val mutex = Mutex()

    // Publish callbacks only while their originating transition is still current.
    internal suspend fun ifCurrent(expected: FocusState, action: () -> Unit) = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (data.value === expected && !resetting) action()
        }
    }
    private val data = MutableStateFlow<FocusState?>(null)
    val state = data.asStateFlow()
    val error = MutableStateFlow<String?>(null)
    val backup = BackupManager(app)
    private val boot by lazy { Settings.Global.getInt(app.contentResolver, Settings.Global.BOOT_COUNT, -1) }
    fun now() = Now(SystemClock.elapsedRealtime(), System.currentTimeMillis(), boot)

    fun initialize() = scope.launch {
        try {
            if (!app.getSystemService(android.os.UserManager::class.java).isUserUnlocked) {
                error.value = "Unlock your device and retry to read saved data."
                return@launch
            }
            mutex.withLock {
                if (data.value != null) return@launch
                val eligibility = ProtectedApps.inventory(app, ScheduleEligibility())
                val rows = db.records().read().associate { it.name to it.value }
                val initial = if (rows.isEmpty()) {
                    val restored = backup.systemSnapshot()
                    if (restored != null) FocusState(restored.settings, days = restored.days)
                    else LegacyImport.load(app, now())
                } else FocusState(
                    Snapshot.json.decodeFromString<SettingsData>(rows.getValue("settings")).let { config ->
                        if ("browserAdult" in Snapshot.json.parseToJsonElement(rows.getValue("settings")).jsonObject)
                            config else config.copy(browserAdult = config.web)
                    },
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
                val loaded = if (rows.isEmpty() || sanitized != initial) persist(null, sanitized) else initial
                val next = loaded.copy(eligibility = eligibility)
                DomainBlocklist.prepare(next.settings.domains)
                data.value = next
                error.value = null
                backup.resume(next)
            }
            reconcile()
            val loaded = requireNotNull(data.value)
            ifCurrent(loaded) { ScheduleCoordinator.arm(app,loaded) }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            error.value = "Could not load saved data. Your original files are intact."
        }
    }

    private val inventoryMutex = Mutex()

    suspend fun refreshEligibility() = withContext(Dispatchers.IO) {
        inventoryMutex.withLock {
            val previous = data.value?.eligibility ?: return@withLock
            val fresh = ProtectedApps.inventory(app, previous)
            if (fresh != previous) {
                mutex.withLock {
                    val old = requireNotNull(data.value)
                    val next = old.copy(eligibility = fresh, accessVersion = old.accessVersion + 1)
                    data.value = next
                    ScheduleCoordinator.arm(app, next)
                }
                GuardRuntime.hybrid?.wake()
            }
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
            check(!resetting) { "Reset already requested" }
            val updated = change(old, clock)
            if (old.invalidDeadline(clock) && !updated.invalidDeadline(clock))
                error.value = "An invalid timer or wait was cleared. Check your active locks."
            if (old == updated) return@withLock old
            val next = persist(if (replace) null else old, updated.copy(revision = old.revision,
                accessVersion = old.accessVersion + if (replace || old.accessChanged(updated)) 1 else 0))
            if (next.settings.domains != old.settings.domains) DomainBlocklist.prepare(next.settings.domains)
            data.value = next
            if (old.settings.web && (!next.settings.master || !next.settings.web)) {
                DnsVpnService.disconnect(app)
            }
            if (old.settings != next.settings || old.days !== next.days) backup.changed(next,old.settings != next.settings || old.runtime.session != next.runtime.session)
            if (old.runtime != next.runtime || old.settings != next.settings) {
                runCatching { ScheduleCoordinator.changed(app, old, next, clock) }
                    .onFailure { error.value = "Check alerts and timing in Settings." }
            }
            next
        }
    }

    suspend fun reconcile(): FocusState {
        // The fast path only observes immutable state. Timed transitions always use the writer mutex.
        state.value?.takeUnless { it.runtime.hasDeadlines }?.let { return it }
        return transact { latest, time -> latest.reconcile(time) }
    }

    fun update(change: (FocusState, Now) -> FocusState) = scope.launch {
        try {
            transact(change = change)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            error.value = "Could not save that change. Please retry."
        }
    }

    fun finishSetup() = update { state, _ ->
        if (PermissionAudit.read(app).appAccess) state.copy(runtime = state.runtime.copy(ready = true))
        else {
            error.value = "Allow Usage Access and a way to display app rules first."
            state
        }
    }

    // Recheck at commit, since permissions and schedules can change while a sheet is open.
    fun beginProtected(change: (FocusState, Now) -> FocusState) = update { state, now ->
        val current = state.reconcile(now)
        val missing = PermissionAudit.read(app).missingForLock(current.settings)
        if (missing == null && current.runtime.ready && !removingAdmin) change(current, now)
        else {
            error.value = missing ?: if (removingAdmin) "Waiting for Android to deactivate device admin." else "Finish setup first."
            current
        }
    }

    fun settings(change: (SettingsData) -> SettingsData) = update { previous, now ->
        val state = previous.reconcile(now)
        val next = ProtectedApps.sanitize(change(state.settings))
        val newSchedule = next.windows.any { new ->
            new.enabled && state.settings.windows.none { it.id == new.id && it.enabled }
        }
        if (newSchedule) {
            val missing = PermissionAudit.read(app).missingForLock(state.settings)
            if (missing != null || removingAdmin) {
                error.value = missing ?: "Waiting for Android to deactivate device admin."
                return@update state
            }
        }
        val result = state.changeSettings(next, now)
        if (result.settings != next) error.value = "Finish the active lock before making this change."
        result
    }

    internal fun removeAdmin(review: ManagementReview?, remove: () -> Unit) = update { old, time ->
        val current = old.reconcile(time)
        val admin = UninstallProtection.status(app)
        val at = now()
        if (admin != true || removingAdmin || current.protectingAccess(at) ||
            review?.consume(current,at,policyVersion) != true) {
            error.value = "Check device admin and active locks, then review again."
        } else {
            removingAdmin = true
            runCatching { remove() }.onFailure {
                removingAdmin = false
                error.value = "Use Device admin apps in Android Settings to deactivate."
            }
            UninstallProtection.status(app)
        }
        current
    }

    internal suspend fun clearStorageAfterConfirmation(
        reviewed: StorageAccess, review: ManagementReview?,
        admin: () -> Boolean? = { UninstallProtection.status(app) },
        reset: () -> Boolean = { app.getSystemService(ActivityManager::class.java).clearApplicationUserData() }
    ): Boolean = withContext(Dispatchers.IO) {
        mutex.withLock {
            val old = data.value ?: return@withLock false
            if (resetting || !reviewed.canErase) return@withLock false
            val policy = observeAdmin(runCatching(admin).getOrNull())
            val at = now()
            if (review?.consume(old,at,policyVersion) != true || storageAccess(old,at,policy) != reviewed)
                return@withLock false
            resetting = runCatching(reset).getOrDefault(false)
            resetting
        }
    }

    internal suspend fun restore(snapshot: Snapshot, reviewed: SettingsData, review: ManagementReview? = review()) {
        snapshot.validate()
        refreshEligibility()
        transact(replace = true) { old, now ->
            val current = old.reconcile(now)
            require(review?.consume(old,now,policyVersion) == true && !current.protectingAccess(now) &&
                current.runtime.session == null && current.settings == reviewed && !current.eligibility.uncertain)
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
            FocusState(portable.settings, RuntimeData(ready = old.runtime.ready), days, eligibility = old.eligibility)
        }
        GuardRuntime.passes.clear()
        GuardRuntime.refresh(app)
    }
}
