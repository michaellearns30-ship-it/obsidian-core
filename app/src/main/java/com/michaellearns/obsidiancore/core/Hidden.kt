package com.michaellearns.obsidiancore.core

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** One stored PIN record: a salted hash and its salt, never the digits. */
data class PinRecord(val hash: String, val salt: String)

/** Wrong-try state for the hidden list PIN pad. */
data class PinLock(val fails: Int = 0, val lockedUntil: Long = 0L)

/**
 * Hidden apps with a PIN (v0.9.0): pure rules, no Android code.
 *
 * This hides apps from this launcher and asks for a PIN before the hidden list
 * opens. It is NOT encryption and NOT a system app lock.
 */
object Hidden {
    const val MIN_PIN = 4
    const val MAX_PIN = 8

    /** Hash settings for PBKDF2 with HMAC-SHA256 (JDK and Android API 26+ built in). */
    const val HASH_ITERATIONS = 20000
    const val HASH_BYTES = 32
    const val SALT_BYTES = 16

    const val NO_PIN_MESSAGE = "No PIN set. Anyone can open this list."
    const val PLAIN_NOTE =
        "This hides apps from this launcher and asks for a PIN. It is not encryption and not a system app lock."

    /** No wait for the first wrong tries, then a wait that grows to at most one minute. */
    const val FREE_TRIES = 5
    const val BASE_WAIT_MS = 5_000L
    const val MAX_WAIT_MS = 60_000L

    /** A PIN is 4 to 8 digits and nothing else. */
    fun validPin(pin: String?): Boolean {
        val p = pin ?: return false
        if (p.length < MIN_PIN || p.length > MAX_PIN) return false
        return p.all { it in '0'..'9' }
    }

    fun newSalt(random: SecureRandom = SecureRandom()): String {
        val b = ByteArray(SALT_BYTES)
        random.nextBytes(b)
        return hex(b)
    }

    /** Salted hash of the PIN as hex text. Empty when the salt is not valid hex. */
    fun hash(pin: String, saltHex: String): String {
        val salt = unhex(saltHex) ?: return ""
        if (!validPin(pin)) return ""
        val spec = PBEKeySpec(pin.toCharArray(), salt, HASH_ITERATIONS, HASH_BYTES * 8)
        return try {
            val key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            hex(key)
        } catch (e: Exception) {
            ""
        } finally {
            spec.clearPassword()
        }
    }

    /** Make a record for a valid PIN with a fresh salt. Null when the PIN is not 4 to 8 digits. */
    fun make(pin: String?, salt: String = newSalt()): PinRecord? {
        if (!validPin(pin)) return null
        val h = hash(pin!!, salt)
        if (h.isEmpty()) return null
        return PinRecord(h, salt)
    }

    /** True when the record has the right shape: hex hash of 32 bytes and hex salt of 16 bytes. */
    fun validRecord(record: PinRecord?): Boolean {
        if (record == null) return false
        if (record.hash.length != HASH_BYTES * 2 || record.salt.length != SALT_BYTES * 2) return false
        return isHex(record.hash) && isHex(record.salt)
    }

    /** Check a typed PIN against a stored record. Never throws on a bad record. */
    fun verify(pin: String?, record: PinRecord?): Boolean {
        if (!validPin(pin) || !validRecord(record)) return false
        val got = hash(pin!!, record!!.salt)
        if (got.isEmpty()) return false
        return MessageDigest.isEqual(got.toByteArray(Charsets.US_ASCII), record.hash.toByteArray(Charsets.US_ASCII))
    }

    /**
     * Wait in milliseconds after this many wrong tries in a row.
     * 0 for fewer than five tries, then 5 s, 10 s, 20 s, 40 s, and 60 s at most.
     */
    fun waitMs(fails: Int): Long {
        if (fails < FREE_TRIES) return 0L
        val steps = (fails - FREE_TRIES).coerceIn(0, 16)
        val wait = BASE_WAIT_MS shl steps
        return if (wait <= 0L || wait > MAX_WAIT_MS) MAX_WAIT_MS else wait
    }

    private fun hex(b: ByteArray): String {
        val sb = StringBuilder(b.size * 2)
        for (x in b) sb.append(String.format("%02x", x.toInt() and 0xff))
        return sb.toString()
    }

    private fun unhex(s: String): ByteArray? {
        if (!isHex(s) || s.length % 2 != 0) return null
        val out = ByteArray(s.length / 2)
        for (i in out.indices) {
            out[i] = s.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
        return out
    }

    private fun isHex(s: String): Boolean = s.isNotEmpty() && s.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }
}

/** Pure wrong-try rules for the PIN pad: no permanent lockout, only a short growing wait. */
object PinTries {
    /** Count one wrong try at [now] and return the new state with its wait. */
    fun wrong(state: PinLock, now: Long): PinLock {
        val fails = state.fails + 1
        val wait = Hidden.waitMs(fails)
        return PinLock(fails, if (wait > 0L) now + wait else 0L)
    }

    fun canTry(state: PinLock, now: Long): Boolean = now >= state.lockedUntil

    /** Whole seconds still to wait at [now]; 0 when a try is allowed. */
    fun secondsLeft(state: PinLock, now: Long): Int {
        val left = state.lockedUntil - now
        if (left <= 0L) return 0
        return ((left + 999L) / 1000L).toInt()
    }

    fun reset(): PinLock = PinLock(0, 0L)
}

/** Pure rules for which apps are hidden and which lists show them. */
object HiddenApps {
    /** Drop hidden packages from a list of installed apps (drawer, search, gesture picker, grid). */
    fun filter(apps: List<AppInfo>, hidden: Set<String>): List<AppInfo> =
        if (hidden.isEmpty()) apps else apps.filter { it.pkg !in hidden }

    /** Installed apps that are hidden, A to Z, for the hidden list only. */
    fun listed(apps: List<AppInfo>, hidden: Set<String>): List<AppInfo> =
        if (hidden.isEmpty()) emptyList()
        else apps.filter { it.pkg in hidden }.sortedBy { it.label.lowercase() }

    fun isHidden(pkg: String, hidden: Set<String>): Boolean = pkg in hidden
}
