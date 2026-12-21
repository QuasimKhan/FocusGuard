package com.focusguard.app

import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.UUID

@Serializable
data class ExamCountdown(val id: String, val title: String, val targetEpochDay: Long) {
    fun daysRemaining(today: LocalDate = LocalDate.now()) = targetEpochDay - today.toEpochDay()
}

@Serializable
data class SettingsData(
    val profile: UserPersonalization = UserPersonalization(),
    val master: Boolean = true,
    val feeds: Boolean = true,
    val web: Boolean = false, // DNS VPN only
    val browserAdult: Boolean = true,
    val modes: Map<String, LockAction> = emptyMap(),
    val domains: Set<String> = emptySet(),
    val windows: List<StudyScheduleSlot> = emptyList(),
    val subjects: List<String> = listOf("General Study", "Math", "Science", "Coding", "Reading", "Revision"),
    val subject: String = "General Study",
    val exams: List<ExamCountdown> = emptyList(),
    val work: Int = 25,
    val rest: Int = 5,
    val autoBreak: Boolean = false,
    val lockWork: Boolean = true,
    val checkIn: Boolean = false,
    val nudges: Boolean = true,
    val cooldown: Int = 60
) {
    val inspectBrowsers get() = browserAdult || domains.isNotEmpty()
}

@Serializable
data class Day(
    val focused: Int = 0,
    val sessions: Int = 0,
    val subjects: Map<String, Int> = emptyMap(),
    val attempts: Map<String, Int> = emptyMap(),
    val previousAttempts: Int = 0,
    val exits: Int = 0,
    val dns: Int = 0,
    val screen: Map<String, Long> = emptyMap(),
    val hours: Map<Int, Long> = emptyMap(),
    val previousDistraction: Long = 0
) {
    val totalAttempts get() = attempts.values.sum() + previousAttempts
    val screenMs get() = screen.values.sum()
    fun credit(minutes: Int, subject: String) = copy(
        focused = focused + minutes, sessions = sessions + 1,
        subjects = subjects + (subject to ((subjects[subject] ?: 0) + minutes))
    )
    fun attempt(pkg: String) = copy(attempts = attempts + (pkg to ((attempts[pkg] ?: 0) + 1)))
}

data class Now(val elapsed: Long, val wall: Long, val boot: Int, val zone: ZoneId = ZoneId.systemDefault()) {
    val local: ZonedDateTime get() = Instant.ofEpochMilli(wall).atZone(zone)
    fun after(minutes: Int) = Deadline(boot, elapsed, wall, minutes * 60_000L)
}

@Serializable
data class Deadline(val boot: Int, val started: Long, val wall: Long, val duration: Long) {
    fun remaining(now: Now, strict: Boolean = false): Long {
        if (duration !in 1..604800000L || started < 0 || wall <= 0) return 0
        if (boot == now.boot && now.elapsed >= started) return (duration - (now.elapsed - started)).coerceAtLeast(0)
        return if (strict) duration else (duration - (now.wall - wall).coerceAtLeast(0)).coerceAtLeast(0)
    }

    fun checkpoint(now: Now, strict: Boolean = false) =
        Deadline(now.boot, now.elapsed, now.wall, remaining(now, strict))
}

@Serializable
data class Session(
    val timer: Deadline, val minutes: Int, val subject: String, val goal: String,
    val rest: Boolean, val locked: Boolean, val id: String = UUID.randomUUID().toString(),
    val checked: Boolean = false
)

@Serializable
data class RecoveryReview(
    val windows: List<StudyScheduleSlot>,
    val id: String = UUID.randomUUID().toString(),
    val waited: Boolean = false
)

data class ActiveModes(
    val strict: Boolean, val unlockMs: Long?, val work: Session?,
    val windows: List<StudyScheduleSlot>, val recoveryMs: Long?
) {
    val fixed get() = strict || work?.locked == true
    val locked get() = fixed || windows.isNotEmpty()
    val protected get() = locked || work != null
}

@Serializable
data class RuntimeData(
    val ready: Boolean = false,
    val strict: Boolean = false,
    val unlocking: Deadline? = null,
    val recovering: Deadline? = null,
    val session: Session? = null,
    val lastFinished: Session? = null,
    val banking: Deadline? = null,
    val boundary: String = "",
    val lastRecap: String = "",
    val autoStart: Boolean = false,
    val askedAlerts: Boolean = false,
    val lastNudge: Long = 0,
    val unlockId: String? = null,
    val recoveryReview: RecoveryReview? = null
) {
    val hasDeadlines get() = session != null || unlocking != null || banking != null || recovering != null
}

data class FocusState(
    val settings: SettingsData = SettingsData(),
    val runtime: RuntimeData = RuntimeData(),
    val days: Map<String, Day> = emptyMap(),
    val revision: Long = 0,
    // Derived for this installation. Neither inventory nor authorization belongs in a backup.
    val eligibility: ScheduleEligibility = ScheduleEligibility(),
    val accessVersion: Long = 0
) {
    fun accessChanged(other: FocusState) = settings != other.settings || eligibility != other.eligibility ||
        runtime.strict != other.runtime.strict || runtime.unlockId != other.runtime.unlockId ||
        runtime.recoveryReview?.id != other.runtime.recoveryReview?.id ||
        runtime.session?.id != other.runtime.session?.id || runtime.boundary != other.runtime.boundary ||
        runtime.ready != other.runtime.ready

    fun day(date: LocalDate) = days[date.toString()] ?: Day()
    fun record(date: LocalDate, change: (Day) -> Day) =
        copy(days = days + (date.toString() to change(day(date))))

    fun streak(today: LocalDate): Int {
        var cursor = if (day(today).focused >= 15) today else today.minusDays(1)
        var count = 0
        while (day(cursor).focused >= 15) {
            count++
            cursor = cursor.minusDays(1)
        }
        return count
    }

    private fun Deadline.sane(now: Now) =
        started >= 0 && wall > 0 && (boot != now.boot || started <= now.elapsed)

    private fun validSession(now: Now) = runtime.session?.takeIf {
        it.minutes in 1..180 && it.timer.duration in 1..(it.minutes * 60_000L) &&
            it.timer.sane(now) && !(it.rest && it.locked)
    }

    private fun validUnlock(now: Now) = runtime.unlocking?.takeIf {
        runtime.strict && it.sane(now) && it.duration in 1..(settings.cooldown * 60_000L)
    }

    private fun validRecovery(now: Now): Deadline? {
        val wait = runtime.recovering ?: return null
        if (!wait.sane(now) || wait.duration !in 0..900_000L) return null
        val review = runtime.recoveryReview
        if (review != null) {
            if (review.id.isBlank() || review.windows.isEmpty() || review.waited != (wait.duration == 0L)) return null
        } else if (wait.duration == 0L) {
            // Old releases wrote zero only after a completed wait was held by another lock.
            if (!(runtime.strict || runtime.session?.locked == true) ||
                (wait.boot == now.boot && wait.started == now.elapsed)) return null
        }
        return wait
    }

    fun invalidDeadline(now: Now) = (runtime.unlocking != null && validUnlock(now) == null) ||
        (runtime.recovering != null && validRecovery(now) == null) ||
        (runtime.session != null && validSession(now) == null)

    private fun reviewedWindows() = runtime.recoveryReview?.windows ?: settings.windows.filter { it.enabled }

    fun eligibleWindows() = if (!runtime.ready || !settings.master) emptyList()
        else eligibility.effective(settings.windows)

    fun effectiveWindows(now: Now): List<StudyScheduleSlot> {
        if (runtime.recovering == null) return eligibleWindows()
        val modes = modes(now)
        return if (modes.recoveryMs == 0L && !modes.fixed) unsuspendedWindows() else eligibleWindows()
    }

    private fun unsuspendedWindows(): List<StudyScheduleSlot> {
        val reviewed = reviewedWindows().toSet()
        return eligibility.effective(settings.windows.filterNot { it in reviewed })
            .takeIf { runtime.ready && settings.master }.orEmpty()
    }

    /** Pure projection at a single instant. Only reconcile() can finish a phase or suspend windows. */
    fun modes(now: Now): ActiveModes {
        val unlock = validUnlock(now)?.remaining(now, true)?.takeIf { it > 0 }
        val strict = runtime.strict && (runtime.unlocking == null || unlock != null)
        val work = validSession(now)?.takeIf { !it.rest && it.timer.remaining(now) > 0 }
        val recovery = validRecovery(now)?.remaining(now, true)
        val suspending = recovery == 0L && !strict && work?.locked != true
        val available = if (suspending) unsuspendedWindows() else eligibleWindows()
        val windows = available.filter { ScheduleSlotEvaluator.active(it,now.local.toLocalDateTime()) }
        return ActiveModes(strict, unlock, work, windows, recovery)
    }

    fun active(now: Now) = modes(now).windows.isNotEmpty()
    fun locked(now: Now) = modes(now).locked
    fun protectingAccess(now: Now) = modes(now).protected

    fun changeSettings(next: SettingsData, now: Now): FocusState {
        val old = settings
        if (protectingAccess(now)) {
            if (old.modes.any { (pkg, mode) -> (next.modes[pkg] ?: LockAction.ALLOW).ordinal < mode.ordinal }) return this
            if (old.profile.allowBankingPauseDuringStrictLock != next.profile.allowBankingPauseDuringStrictLock) return this
            if (old.master && !next.master || old.feeds && !next.feeds || old.web && !next.web ||
                old.browserAdult && !next.browserAdult ||
                !next.domains.containsAll(old.domains) || old.cooldown != next.cooldown) return this
            for (window in old.windows) {
                val replacement = next.windows.find { it.id == window.id } ?: return this
                if (!replacement.packages.containsAll(window.packages) ||
                    window.enabled && !replacement.enabled ||
                    replacement.copy(label = window.label, packages = window.packages, enabled = window.enabled) != window) return this
            }
        }
        return copy(settings = next)
    }

    fun requestUnlock(now: Now) = if (!runtime.strict || runtime.unlocking != null) this
        else copy(runtime = runtime.copy(unlocking = now.after(settings.cooldown), unlockId = UUID.randomUUID().toString()))

    fun cancelUnlock(id: String) = if (runtime.unlockId != id) this
        else copy(runtime = runtime.copy(unlocking = null, unlockId = null))

    fun recover(now: Now, reviewed: List<StudyScheduleSlot> = settings.windows): FocusState {
        if (runtime.recovering != null || !active(now) || reviewed != settings.windows) return this
        return copy(runtime = runtime.copy(recovering = now.after(15),
            recoveryReview = RecoveryReview(reviewed.filter { it.enabled })))
    }

    fun extendRecovery(id: String, reviewed: List<StudyScheduleSlot>): FocusState {
        val previous = runtime.recoveryReview ?: return this
        if (id != previous.id || reviewed != settings.windows || runtime.recovering == null) return this
        val enabled = reviewed.filter { it.enabled }
        if (enabled.isEmpty() || enabled == previous.windows) return this
        return copy(runtime = runtime.copy(recoveryReview = RecoveryReview(enabled,waited = previous.waited)))
    }

    fun cancelRecovery(id: String) = if (runtime.recoveryReview?.id != id) this
        else copy(runtime = runtime.copy(recovering = null, recoveryReview = null))

    fun pauseBanking(now: Now) = if (runtime.banking != null || locked(now) && !settings.profile.allowBankingPauseDuringStrictLock) this
        else copy(runtime = runtime.copy(banking = now.after(15)))

    fun start(now: Now, goal: String, rest: Boolean = false): FocusState {
        if (runtime.session != null || rest && settings.rest == 0) return this
        val minutes = if (rest) settings.rest else settings.work
        if (minutes !in 1..180) return this
        val phase = Session(now.after(minutes), minutes, settings.subject, goal.trim().take(80), rest, !rest && settings.lockWork)
        return copy(runtime = runtime.copy(session = phase, lastFinished = null))
    }

    fun end(id: String): FocusState {
        val session = runtime.session ?: return this
        return if (session.id == id && !session.locked) copy(runtime = runtime.copy(session = null)) else this
    }

    fun reconcile(now: Now): FocusState {
        if (!runtime.hasDeadlines) return this
        var state = this
        var live = runtime
        fun Deadline.rebase(strict: Boolean = false): Deadline? {
            val left = remaining(now, strict)
            if (left == 0L) return null
            return if (boot != now.boot || started > now.elapsed || duration - left >= 60_000L)
                checkpoint(now, strict) else this
        }
        val wait = validUnlock(now)?.rebase(true)
        live = live.copy(strict = live.strict && (live.unlocking == null || wait != null),
            unlocking = wait, banking = live.banking?.rebase(),
            unlockId = if (wait == null) null else live.unlockId ?: UUID.randomUUID().toString())
        val phase = validSession(now)
        if (phase == null) live = live.copy(session = null)
        else {
            val clock = phase.timer.rebase()
            if (clock == null) {
                val late = if (phase.timer.boot == now.boot) now.elapsed - phase.timer.started - phase.timer.duration
                    else now.wall - phase.timer.wall - phase.timer.duration
                val ended = now.wall - late.coerceAtLeast(0)
                if (!phase.rest) {
                    state = state.record(Instant.ofEpochMilli(ended).atZone(now.zone).toLocalDate()) {
                        it.credit(phase.minutes, phase.subject)
                    }
                }
                val breakMs = settings.rest * 60_000L
                val next = if (!phase.rest && settings.autoBreak && breakMs > late.coerceAtLeast(0))
                    Session(Deadline(now.boot, now.elapsed, now.wall, breakMs - late.coerceAtLeast(0)),
                        settings.rest, phase.subject, phase.goal, rest = true, locked = false) else null
                live = live.copy(session = next, lastFinished = phase)
            } else {
                val checked = phase.checked || (!phase.rest && clock.remaining(now) <= phase.minutes * 30_000L)
                live = live.copy(session = phase.copy(timer = clock, checked = checked))
            }
        }
        if (live.recovering != null) {
            val request = validRecovery(now)
            val left = request?.rebase(true)
            val review = live.recoveryReview ?: RecoveryReview(reviewedWindows())
            live = when {
                request == null || review.windows.isEmpty() -> live.copy(recovering = null, recoveryReview = null)
                left == null && !live.strict && live.session?.locked != true -> {
                    val suspended = settings.windows.map { if (it in review.windows) it.copy(enabled = false) else it }
                    state = state.copy(settings = settings.copy(windows = suspended))
                    live.copy(recovering = null, recoveryReview = null)
                }
                else -> live.copy(recovering = left ?: request.copy(duration = 0),
                    recoveryReview = review.copy(waited = left == null))
            }
        }
        return if (state.runtime == live) state else state.copy(runtime = live)
    }

    fun usage(pkg: String, fromMs: Long, untilMs: Long, zone: ZoneId, distracting: Boolean): FocusState {
        var cursor = fromMs
        var result = this
        while (cursor < untilMs) {
            val at = Instant.ofEpochMilli(cursor).atZone(zone)
            val end = minOf(untilMs, at.withMinute(0).withSecond(0).withNano(0).plusHours(1).toInstant().toEpochMilli())
            if (end <= cursor) break
            val delta = end - cursor
            result = result.record(at.toLocalDate()) {
                it.copy(screen = it.screen + (pkg to ((it.screen[pkg] ?: 0L) + delta)),
                    hours = if (!distracting) it.hours else it.hours + (at.hour to ((it.hours[at.hour] ?: 0L) + delta)))
            }
            cursor = end
        }
        return result
    }
}
