package com.focusguard.app

import org.junit.Assert.*
import org.junit.Test
import java.time.*

class PersonalizationAndStatsStoreTest {
    private val date = noon.local.toLocalDate()
    private val midnight = noon.later(720).wall
    private val active = enabled.usage("a",midnight-1000,midnight+1000,noon.zone,true)
    @Test fun midnightSplit() = assertEquals(listOf(1000L,1000L),active.days.values.map { it.screenMs })
    @Test fun hoursSplit() = assertEquals(mapOf(23 to 1000L),active.day(date).hours)
    @Test fun nonDistraction() = assertTrue(enabled.usage("b",midnight-1000,midnight,noon.zone,false).day(date).hours.isEmpty())
    @Test fun repeatedHour() {
        val from = Instant.parse("2026-11-01T05:00:00Z").toEpochMilli()
        val state = enabled.usage("a",from,from+7200000,ZoneId.of("America/New_York"),true)
        assertEquals(7200000L,state.days.values.single().hours[1])
    }
    @Test fun longStreak() {
        val streak = (1..20).fold(enabled) { s,i -> s.record(date.minusDays(i.toLong())) { it.credit(15,"a") } }
        val today = streak.record(date) { it.credit(10,"a") }
        assertEquals(20,today.streak(date))
        assertEquals(21,today.record(date) { it.credit(5,"b") }.streak(date))
        assertEquals(0,today.streak(date.plusDays(1)))
    }
    @Test fun attempts() = assertEquals(2,Day().attempt("abc").attempt("abc").attempts["abc"])
    @Test fun greeting() = assertEquals("Hello, Ada",FocusCopyCatalog.dashboardGreeting(UserPersonalization("Hello","Ada"),7))
    @Test fun profileDefault() = assertTrue(UserPersonalization().effectiveMotto.isNotBlank())
}
