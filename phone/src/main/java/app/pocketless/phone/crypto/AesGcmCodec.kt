package app.pocketless.phone.crypto

import java.security.GeneralSecurityException
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * AES-256-GCM authenticated encryption around a [SecretKey] the codec never sees
 * the bytes of. On device the key lives in the Android Keystore (see
 * [KeystoreKeys]); in unit tests a plain JCE key is used.
 *
 * Blob format: [FORMAT_VERSION][iv length][iv][ciphertext + 16-byte GCM tag]
 *
 * Associated data binds each ciphertext to its purpose, so a blob saved for one
 * field can't be swapped into another.
 */
class AesGcmCodec(private val keyProvider: () -> SecretKey) {

    fun encrypt(plaintext: ByteArray, associatedData: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        // Let the provider pick a fresh random IV. The Android Keystore requires this.
        cipher.init(Cipher.ENCRYPT_MODE, keyProvider())
        cipher.updateAAD(associatedData)
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plaintext)
        require(iv.size in 1..255)
        return byteArrayOf(FORMAT_VERSION, iv.size.toByte()) + iv + ciphertext
    }

    /** @throws GeneralSecurityException if the blob was tampered with, truncated, or the key changed. */
    fun decrypt(blob: ByteArray, associatedData: ByteArray): ByteArray {
        if (blob.size < 2 || blob[0] != FORMAT_VERSION) throw GeneralSecurityException("Unknown format")
        val ivLength = blob[1].toInt() and 0xFF
        if (ivLength == 0 || blob.size < 2 + ivLength + TAG_BYTES) throw GeneralSecurityException("Truncated")
        val iv = blob.copyOfRange(2, 2 + ivLength)
        val ciphertext = blob.copyOfRange(2 + ivLength, blob.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, keyProvider(), GCMParameterSpec(TAG_BYTES * 8, iv))
        cipher.updateAAD(associatedData)
        return cipher.doFinal(ciphertext)
    }

    private companion object {
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val FORMAT_VERSION: Byte = 1
        const val TAG_BYTES = 16
    }
}
