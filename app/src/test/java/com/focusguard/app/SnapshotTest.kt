package com.focusguard.app

import org.junit.Assert.*
import org.junit.Test
import java.time.*


class SnapshotTest {
    private val original = Snapshot.from(enabled.copy(settings=SettingsData(browserAdult=false,windows=listOf(allDay),domains=setOf("example.org")),
        days=mapOf("2026-12-01" to Day(focused=50,hours=mapOf(12 to 400L)))))
    private val raw = original.encode()
    private fun rejects(text: String) = assertTrue(runCatching { Snapshot.decode(text.toByteArray()) }.isFailure)
    @Test fun roundTrip() = assertEquals(original,Snapshot.decode(raw))
    @Test fun migration() {
        val prior = raw.decodeToString().replace("\"version\":3","\"version\":1").replace("\"days\":","\"history\":")
            .replace("\"browserAdult\":false,","")
            .replace("\"greeting\":\"\",","").replace("\"checkIn\":false,","")
        assertEquals(original,Snapshot.decode(prior.toByteArray()))
    }
    @Test fun migrateVpnChoice() {
        val old = raw.decodeToString().replace("\"version\":3","\"version\":2")
            .replace("\"browserAdult\":false,","")
        assertEquals(original,Snapshot.decode(old.toByteArray()))
        val vpn = Snapshot.decode(old.replace("\"web\":false","\"web\":true").toByteArray())
        assertTrue(vpn.settings.web && vpn.settings.browserAdult)
    }
    @Test fun missingBrowserChoice() = rejects(raw.decodeToString().replace("\"browserAdult\":false,",""))
    @Test fun missingField() = rejects(raw.decodeToString().replace("\"greeting\":\"\",",""))
    @Test fun futureVersion() = rejects(raw.decodeToString().replace("\"version\":3","\"version\":4"))
    @Test fun wrongType() = rejects(raw.decodeToString().replace("\"work\":25","\"work\":\"25\""))
    @Test fun invalidRange() = rejects(original.copy(settings=SettingsData(work=0)).encode().decodeToString())
    @Test fun truncation() = rejects(raw.decodeToString().dropLast(1))
    @Test fun oversized() = assertTrue(runCatching { raw.inputStream().readBounded(20) }.isFailure)
    @Test fun runtimeExcluded() {
        val json = Snapshot.from(strict.start(noon,"")).encode().decodeToString()
        assertFalse("unlocking" in json || "strict" in json || "banking" in json || "ready" in json)
    }
    @Test fun encryptedRecoveryAcrossInstall() {
        val salt = BackupCrypto.randomSalt()
        val secret = BackupCrypto.derive("test recovery words".toCharArray(),salt)
        val encrypted = BackupCrypto.seal(raw,secret,BackupCrypto.encode(salt))
        assertFalse(encrypted.decodeToString().contains("example.org"))
        val restored = BackupCrypto.open(encrypted) { BackupCrypto.derive("test recovery words".toCharArray(),it) }
        assertEquals(original,restored)
        assertTrue(runCatching { BackupCrypto.open(encrypted) { BackupCrypto.derive("different pass".toCharArray(),it) } }.isFailure)
        assertTrue(runCatching { BackupCrypto.open(encrypted.copyOf(encrypted.size/2)) { secret } }.isFailure)
    }

    @Test fun storageFullDuringWriteNeverPublishes() {
        var discarded = false
        var verified = false
        val full = object : java.io.OutputStream() {
            private var capacity = 8
            override fun write(value: Int) {
                if (--capacity < 0) throw java.io.IOException("ENOSPC")
            }
        }
        val error = runCatching {
            writeGeneration(raw,{ full },{ verified = true; true },{ discarded = true })
        }.exceptionOrNull()
        assertEquals("ENOSPC",error?.message)
        assertFalse(verified)
        assertTrue(discarded)
    }

    @Test fun grantRevokedDuringVerificationPreservesCause() {
        val error = runCatching {
            writeGeneration(raw,{ java.io.ByteArrayOutputStream() },{ throw SecurityException("read denied") },
                { throw SecurityException("delete denied") })
        }.exceptionOrNull()
        assertEquals("read denied",error?.message)
    }

    @Test fun recoveryAndGrantStateStayLocal() {
        val pending = strict.copy(settings=SettingsData(windows=listOf(allDay))).recover(noon).requestUnlock(noon)
        val raw = Snapshot.from(pending).encode().decodeToString()
        assertFalse("recoveryReview" in raw || "unlockId" in raw || "eligibility" in raw || "recovering" in raw)
    }

}
