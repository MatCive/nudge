package app.nudge.tutor.parent

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** Hashes the parent PIN with PBKDF2 and a random salt, so the PIN is never stored. */
object PinHasher {
    private const val ITERATIONS = 120_000
    private const val KEY_BITS = 256

    const val MIN_LENGTH = 4
    const val MAX_LENGTH = 8

    fun isValidPin(pin: String): Boolean = pin.length in MIN_LENGTH..MAX_LENGTH && pin.all { it in '0'..'9' }

    fun newSalt(): ByteArray = ByteArray(16).also { SecureRandom().nextBytes(it) }

    fun hash(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, ITERATIONS, KEY_BITS)
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    fun matches(pin: String, salt: ByteArray, expected: ByteArray): Boolean =
        MessageDigest.isEqual(hash(pin, salt), expected)

    /**
     * Wait after [failures] wrong PINs in a row: none for the first 4, then 30 s doubling up to
     * 15 minutes. Slows down a student trying every PIN.
     */
    fun lockoutMillis(failures: Int): Long {
        if (failures < 5) return 0
        val doublings = (failures - 5).coerceAtMost(5)
        return (30_000L shl doublings).coerceAtMost(15 * 60_000L)
    }
}
