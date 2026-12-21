package com.focusguard.app

import java.util.Base64
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.*
import java.security.SecureRandom
import java.time.LocalDate
import javax.crypto.*
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

@Serializable
data class Snapshot(val version: Int, val settings: SettingsData, val days: Map<String, Day>, val savedAt: Long) {
    fun validate(): Snapshot {
        require(version == 3 && savedAt > 0)
        fun validName(name: String) = name.isNotBlank() && name.length <= 255 && name.none(Char::isWhitespace)
        with(settings) {
            require(work in 1..180 && rest in 0..45 && cooldown in 1..10080)
            require(profile.dailyGoalMinutes in 15..720 && profile.displayName.length <= 32)
            require(profile.greeting.length <= 48 && profile.personalMotto.length <= 120)
            require(profile.studyToolboxPackages.all(::validName))
            require(modes.keys.all(::validName) && modes.values.none { it == LockAction.ALLOW })
            require(domains.all { validName(it) && ('.' in it || '*' in it) && '/' !in it })
            require(windows.map { it.id }.distinct().size == windows.size)
            windows.forEach {
                require(validName(it.id) && it.label.isNotBlank() && it.label.length <= 80)
                require(it.startMinute in 0..1439 && it.endMinute in 0..1439 && it.daysOfWeekMask in 0..127)
                require(it.packages.all(::validName))
            }
            require(subjects.isNotEmpty() && subjects.all { it.isNotBlank() && it.length <= 80 })
            require(subject.isNotBlank() && subject.length <= 80)
            require(exams.distinctBy { it.id }.size == exams.size)
            exams.forEach {
                require(validName(it.id) && it.title.isNotBlank() && it.title.length <= 80)
                LocalDate.ofEpochDay(it.targetEpochDay)
            }
        }
        days.forEach { (date, stats) ->
            require(LocalDate.parse(date).toString() == date)
            with(stats) {
                require(listOf(focused,sessions,previousAttempts,exits,dns).all { it in 0..100000000 })
                require(previousDistraction >= 0 && hours.keys.all { it in 0..23 })
                require((hours.values + screen.values).all { it in 0..172800000L })
                require((attempts.keys + screen.keys).all(::validName))
                require((subjects.values + attempts.values).all { it in 0..100000000 })
            }
        }
        return this
    }

    fun encode() = json.encodeToString(this).toByteArray().also { require(it.size <= MAX_PAYLOAD) }

    companion object {
        const val MAX_PAYLOAD = 20 * 1024 * 1024
        val json = Json { encodeDefaults = true }
        fun from(state: FocusState) = Snapshot(3,state.settings,state.days,System.currentTimeMillis())

        fun decode(raw: ByteArray): Snapshot {
            require(raw.size in 1..MAX_PAYLOAD)
            val root = json.parseToJsonElement(raw.decodeToString(throwOnInvalidSequence = true)).jsonObject
            val version = root.getValue("version").jsonPrimitive.int
            val prior = when (version) {
                1 -> {
                    // The first portable format used 'history' and had no greeting or check-ins.
                    val settings = root.getValue("settings").jsonObject
                    val person = settings.getValue("profile").jsonObject
                    JsonObject(root.minus("history") + mapOf(
                        "version" to JsonPrimitive(2), "days" to root.getValue("history"),
                        "settings" to JsonObject(settings + mapOf(
                            "checkIn" to JsonPrimitive(false),
                            "profile" to JsonObject(person + ("greeting" to JsonPrimitive("")))))))
                }
                2, 3 -> root
                else -> error("Unsupported backup version")
            }
            val obj = if (version == 3) prior else {
                val settings = prior.getValue("settings").jsonObject
                // Older installations inspected adult addresses only if the DNS shield was enabled.
                require("browserAdult" !in settings)
                JsonObject(prior + mapOf("version" to JsonPrimitive(3),
                    "settings" to JsonObject(settings + ("browserAdult" to settings.getValue("web")))))
            }
            val snapshot = json.decodeFromJsonElement<Snapshot>(obj).validate()
            // Missing fields, even those with defaults, must never erase an existing section.
            require(json.encodeToJsonElement(snapshot) == obj)
            return snapshot
        }
    }
}

@Serializable
data class EncryptedFile(val format: Int, val salt: String, val nonce: String, val payload: String)

object BackupCrypto {
    private const val ITERATIONS = 600000
    private val random = SecureRandom()
    fun randomSalt() = ByteArray(16).also(random::nextBytes)
    fun encode(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)
    fun decode(value: String): ByteArray = Base64.getDecoder().decode(value)
    fun derive(pass: CharArray, salt: ByteArray): SecretKey {
        require(salt.size == 16)
        val spec = PBEKeySpec(pass, salt, ITERATIONS, 256)
        return try {
            val raw = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            try { SecretKeySpec(raw, "AES") } finally { raw.fill(0) }
        } finally {
            spec.clearPassword()
            pass.fill(0.toChar())
        }
    }
    fun seal(data: ByteArray, key: SecretKey, salt: String): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE,key)
        cipher.updateAAD("FocusGuard/1/$salt".toByteArray())
        return Snapshot.json.encodeToString(EncryptedFile(1,salt,encode(cipher.iv),encode(cipher.doFinal(data)))).toByteArray()
    }
    fun open(data: ByteArray, key: (ByteArray) -> SecretKey): Snapshot {
        require(data.size in 1..(30 * 1024 * 1024))
        val envelope = Snapshot.json.decodeFromString<EncryptedFile>(data.decodeToString(throwOnInvalidSequence = true))
        val iv = decode(envelope.nonce)
        require(envelope.format == 1 && iv.size == 12)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE,key(decode(envelope.salt)),GCMParameterSpec(128,iv))
        cipher.updateAAD("FocusGuard/1/${envelope.salt}".toByteArray())
        return Snapshot.decode(cipher.doFinal(decode(envelope.payload)))
    }
}
