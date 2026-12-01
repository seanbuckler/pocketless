package app.pocketless.phone.crypto

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test
import java.security.GeneralSecurityException
import javax.crypto.KeyGenerator

class AesGcmCodecTest {

    private val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    private val codec = AesGcmCodec { key }
    private val aad = "pocketless:test".encodeToByteArray()
    private val secret = "sk-ant-api03-example-not-a-real-key".encodeToByteArray()

    @Test
    fun roundTrips() {
        assertArrayEquals(secret, codec.decrypt(codec.encrypt(secret, aad), aad))
    }

    @Test
    fun ciphertextDoesNotContainPlaintext() {
        val blob = codec.encrypt(secret, aad)
        assertFalse(String(blob, Charsets.ISO_8859_1).contains("sk-ant"))
    }

    @Test
    fun usesFreshIvEachTime() {
        assertFalse(codec.encrypt(secret, aad).contentEquals(codec.encrypt(secret, aad)))
    }

    @Test
    fun detectsTampering() {
        val blob = codec.encrypt(secret, aad)
        blob[blob.size - 1] = (blob[blob.size - 1].toInt() xor 1).toByte()
        assertThrows(GeneralSecurityException::class.java) { codec.decrypt(blob, aad) }
    }

    @Test
    fun rejectsWrongAssociatedData() {
        val blob = codec.encrypt(secret, aad)
        assertThrows(GeneralSecurityException::class.java) {
            codec.decrypt(blob, "pocketless:other".encodeToByteArray())
        }
    }

    @Test
    fun rejectsWrongKey() {
        val blob = codec.encrypt(secret, aad)
        val otherKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        assertThrows(GeneralSecurityException::class.java) { AesGcmCodec { otherKey }.decrypt(blob, aad) }
    }

    @Test
    fun rejectsTruncatedAndUnknownFormats() {
        assertThrows(GeneralSecurityException::class.java) { codec.decrypt(ByteArray(0), aad) }
        assertThrows(GeneralSecurityException::class.java) { codec.decrypt(byteArrayOf(9, 12), aad) }
        assertThrows(GeneralSecurityException::class.java) { codec.decrypt(byteArrayOf(1, 12, 0, 0), aad) }
    }
}
