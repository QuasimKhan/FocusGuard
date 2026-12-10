package com.focusguard.app

import android.content.Context
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class DomainBlocklistTest {
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences("focus_guard_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    @After
    fun tearDown() {
        context.getSharedPreferences("focus_guard_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    @Test
    fun wildcardRulesMatchSubstringsAndEscapeDotsLiterally() {
        FocusPrefs.addBlockedDomain(context, "*shorts*")
        FocusPrefs.addBlockedDomain(context, "*.desi")
        FocusPrefs.addBlockedDomain(context, "foo.bar*")

        assertTrue(DomainBlocklist.isBlocked(context, "m.youtube.shorts.example.com"))
        assertTrue(DomainBlocklist.isBlocked(context, "videos.desi"))
        assertTrue(DomainBlocklist.isBlocked(context, "foo.bar.net"))
        assertFalse(DomainBlocklist.isBlocked(context, "fooxbar.net"))
        assertFalse(DomainBlocklist.isBlocked(context, "example.com"))
    }

    @Test
    fun masterOffSuppressesDomainBlockingEvenDuringEnforcementLock() {
        FocusPrefs.addBlockedDomain(context, "distraction.example")
        FocusPrefs.setMasterActive(context, false)
        assertFalse(DomainBlocklist.isBlocked(context, "distraction.example"))

        FocusPrefs.engageStrictLock(context, cooldownMinutes = 15)
        assertFalse(DomainBlocklist.isBlocked(context, "distraction.example"))

        FocusPrefs.setMasterActive(context, true)
        assertTrue(DomainBlocklist.isBlocked(context, "distraction.example"))
    }
}
