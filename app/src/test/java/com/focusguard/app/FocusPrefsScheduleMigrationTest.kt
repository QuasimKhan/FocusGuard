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
@Config(sdk = [34],application = Application::class)

class FocusPrefsScheduleMigrationTest {
    private val app = RuntimeEnvironment.getApplication()
    private fun store(name: String) = app.getSharedPreferences("focus_guard_$name",Context.MODE_PRIVATE)
    private fun read() = LegacyImport.load(app,noon)
    @Test fun primaryUpgrade() {
        store("prefs").edit().putBoolean("schedule_enabled",true).putInt("schedule_start_min",321)
            .putStringSet("scheduled_packages",setOf("a")).commit()
        val schedule = read().settings.windows.single()
        assertEquals(321,schedule.startMinute)
        assertEquals(setOf("a"),schedule.packages)
        assertEquals(read(),read())
    }
    @Test fun weekdayMigration() {
        store("prefs").edit().putBoolean("schedule_enabled",true).commit()
        store("student_planner").edit().putBoolean("schedule_slots_migrated",true).putString("schedule_slots_json",
            """[{"id":"x","label":"Exam","start":720,"end":780,"days":31,"enabled":true,"pkgs":["news"]}]""").commit()
        assertEquals(31,read().settings.windows.single().daysOfWeekMask)
    }
    @Test fun malformedSlotsAbort() {
        store("student_planner").edit().putBoolean("schedule_slots_migrated",true).putString("schedule_slots_json","[").commit()
        assertTrue(runCatching { read() }.isFailure)
    }
    @Test fun missingSection() = assertTrue(read().settings.windows.isEmpty())
    @Test fun conflictingRules() {
        store("prefs").edit().putStringSet("paused_packages",setOf("a")).putStringSet("blocked_packages",setOf("a")).commit()
        assertEquals(LockAction.BLOCK,read().settings.modes["a"])
    }
    @Test fun legacyHistory() {
        store("stats").edit().putString("day_2026-12-01","""{"sessions":1,"focusedMins":25,"blocks":2,"apps":{"a":5000}}""").commit()
        val day = read().days.values.single()
        assertEquals(2,day.totalAttempts)
        assertEquals(5000L,day.screenMs)
    }
    @Test fun profileAndLiveUpgrade() {
        store("personalization").edit().putString("display_name","Ada").commit()
        store("prefs").edit().putBoolean("onboarding_completed",true).putLong("pomo_end_wall_ms",noon.later(10).wall)
            .putStringSet("blocked_domains",setOf("a.org")).commit()
        val state = read()
        assertEquals("Ada",state.settings.profile.displayName)
        assertTrue(state.runtime.ready)
        assertEquals(600000L,state.runtime.session?.timer?.remaining(noon))
        assertTrue("a.org" in state.settings.domains)
    }

    @Test fun migratedStrictLockCanRequestUnlockBeforeSetup() {
        store("prefs").edit().putInt("lock_state",1).putBoolean("onboarding_completed",false).commit()
        val state = read()
        assertFalse(state.runtime.ready)
        assertTrue(state.modes(noon).strict)
        assertFalse(state.requestUnlock(noon).modes(noon.later(60)).strict)
    }

}
