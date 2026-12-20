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
    val web: Boolean = false,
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
)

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
    val lastNudge: Long = 0
)

data class FocusState(
    val settings: SettingsData = SettingsData(),
    val runtime: RuntimeData = RuntimeData(),
    val days: Map<String, Day> = emptyMap(),
    val revision: Long = 0
) {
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

    fun active(now: Now) = runtime.ready && settings.master && ScheduleSlotEvaluator.isAnySlotCurrentlyActive(settings.windows, now.local.toLocalDateTime())
    val fixed get() = runtime.strict || runtime.session?.locked == true
    fun locked(now: Now) = fixed || active(now)

    fun changeSettings(next: SettingsData, now: Now): FocusState {
        val old = settings
        if (fixed && old.modes.any { (pkg, mode) -> (next.modes[pkg] ?: LockAction.ALLOW).ordinal < mode.ordinal }) return this
        if (runtime.strict && old.profile.allowBankingPauseDuringStrictLock != next.profile.allowBankingPauseDuringStrictLock) return this
        if (locked(now)) {
            if (old.master && !next.master || old.feeds && !next.feeds || old.web && !next.web ||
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
        else copy(runtime = runtime.copy(unlocking = now.after(settings.cooldown)))

    fun recover(now: Now) = if (runtime.recovering != null || !active(now)) this
        else copy(runtime = runtime.copy(recovering = now.after(15)))

    fun pauseBanking(now: Now) = if (runtime.banking != null || runtime.strict && !settings.profile.allowBankingPauseDuringStrictLock) this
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
        var state = this
        var live = runtime
        fun Deadline.rebase(strict: Boolean = false): Deadline? {
            val left = remaining(now, strict)
            if (left == 0L) return null
            return if (boot != now.boot || started > now.elapsed || strict && duration - left >= 60_000L)
                checkpoint(now, strict) else this
        }
        val wait = live.unlocking?.takeIf { live.strict && it.duration <= settings.cooldown * 60_000L }?.rebase(true)
        live = live.copy(strict = live.strict && (live.unlocking == null || wait != null),
            unlocking = wait, banking = live.banking?.rebase())
        val phase = live.session?.takeIf {
            it.minutes in 1..180 && it.timer.duration in 1..(it.minutes * 60_000L) &&
                it.timer.started >= 0 && it.timer.wall > 0 && !(it.rest && it.locked)
        }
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
        live.recovering?.let {
            val left = it.takeIf { deadline -> deadline.duration <= 15 * 60_000L }?.rebase(true)
            if (left == null && !live.strict && live.session?.locked != true) {
                state = state.copy(settings = settings.copy(windows = settings.windows.map { slot -> slot.copy(enabled = false) }))
                live = live.copy(recovering = null)
            } else {
                // Preserve an elapsed recovery while another lock runs, including across reboots.
                live = live.copy(recovering = left ?: it.copy(duration = 0))
            }
        }
        return state.copy(runtime = live)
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
