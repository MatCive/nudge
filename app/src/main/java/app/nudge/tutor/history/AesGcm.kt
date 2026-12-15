package app.nudge.tutor.history

import java.nio.ByteBuffer
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * AES-GCM encryption of history files. The key lives in the Android Keystore (see
 * [HistoryKey]); tests use an ordinary key. Format: version (1 byte), IV length (1 byte),
 * IV, ciphertext with the authentication tag.
 */
class AesGcm(private val key: SecretKey) {

    fun encrypt(plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        // The provider picks a fresh random IV (the Keystore insists on it).
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val sealed = cipher.doFinal(plain)
        return ByteBuffer.allocate(2 + iv.size + sealed.size)
            .put(VERSION)
            .put(iv.size.toByte())
            .put(iv)
            .put(sealed)
            .array()
    }

    fun decrypt(data: ByteArray): ByteArray {
        require(data.size > 2 && data[0] == VERSION) { "Unknown history file format" }
        val ivSize = data[1].toInt()
        require(ivSize in 12..16 && data.size > 2 + ivSize) { "Damaged history file" }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, data, 2, ivSize))
        return cipher.doFinal(data, 2 + ivSize, data.size - 2 - ivSize)
    }

    private companion object {
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val TAG_BITS = 128
        const val VERSION: Byte = 1
    }
}
