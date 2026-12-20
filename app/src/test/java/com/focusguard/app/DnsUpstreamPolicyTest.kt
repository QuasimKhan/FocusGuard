package com.focusguard.app

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.net.InetAddress
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [34])
class DnsUpstreamPolicyTest {
    @Test
    fun resolverOrderFallsBackToSystemDnsAndDeduplicatesSecondary() {
        val primary = InetAddress.getByName("1.1.1.1")
        val systemDns = InetAddress.getByName("192.0.2.53")
        val secondary = InetAddress.getByName("9.9.9.9")

        assertEquals(
            listOf(primary, systemDns, secondary),
            DnsVpnService.resolveUpstreamCandidates(
                primary,
                listOf(systemDns, primary, secondary),
                secondary
            )
        )
    }
}
