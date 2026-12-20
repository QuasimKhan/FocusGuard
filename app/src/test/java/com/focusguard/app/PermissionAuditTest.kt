package com.focusguard.app

import org.junit.Assert.*
import org.junit.Test
import java.time.*

class PermissionAuditTest {
    private val working = PermissionAudit(usage=true,guard=true,display=true)
    @Test fun displayOnly() = assertFalse(PermissionAudit(display=true).rulesReady)
    @Test fun accessibilityOnly() = assertFalse(PermissionAudit(connected=true).rulesReady)
    @Test fun serviceMissing() = assertFalse(working.copy(guard=false).rulesReady)
    @Test fun optionalAccessibility() = assertTrue(working.rulesReady)
    @Test fun accessibilityHost() = assertTrue(working.copy(connected=true,display=false).rulesReady)
    @Test fun connecting() = assertFalse(working.copy(accessibility=true,display=false).rulesReady)
    @Test fun adminDoesNotImplyBattery() = assertFalse(working.copy(admin=true).battery)
    @Test fun independentStartup() = assertTrue(PermissionAudit(admin=true,battery=true,hasOem=true).hasOem)
}
