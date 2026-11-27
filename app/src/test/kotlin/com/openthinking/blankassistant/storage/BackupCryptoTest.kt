package com.openthinking.blankassistant.storage

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.random.Random

class BackupCryptoTest {

    private val password = "correct-horse-battery-staple".toCharArray()
    private val sealed = BackupCrypto.CHUNK + BackupCrypto.TAG_BYTES

    private fun encrypt(data: ByteArray, pw: CharArray = password): ByteArray {
        val out = ByteArrayOutputStream()
        BackupCrypto.encrypting(out, pw.copyOf()).use { it.write(data) }
        return out.toByteArray()
    }

    /** Decrypts into [out] so a test can see what was released before a failure. */
    private fun decrypt(data: ByteArray, pw: CharArray = password, out: ByteArrayOutputStream = ByteArrayOutputStream()): ByteArray {
        BackupCrypto.decrypting(ByteArrayInputStream(data), pw.copyOf()).use { it.copyTo(out) }
        return out.toByteArray()
    }

    private fun assertRejected(data: ByteArray, pw: CharArray = password, out: ByteArrayOutputStream = ByteArrayOutputStream()) {
        try {
            decrypt(data, pw, out)
            fail("Expected BackupException")
        } catch (e: BackupException) {
            assertEquals("Wrong password or not a Thinking Space backup", e.message)
        }
    }

    // Several MB with a partial last chunk.
    private val big = Random(7).nextBytes(3 * 1024 * 1024 + 1234)

    @Test
    fun smallRoundTrip() {
        val original = "Thinking Space backup crypto test data".toByteArray()
        assertArrayEquals(original, decrypt(encrypt(original)))
    }

    @Test
    fun emptyRoundTrip() {
        assertArrayEquals(ByteArray(0), decrypt(encrypt(ByteArray(0))))
    }

    @Test
    fun multiChunkRoundTrip() {
        val enc = encrypt(big)
        val chunks = (big.size + BackupCrypto.CHUNK - 1) / BackupCrypto.CHUNK
        assertEquals(BackupCrypto.HEADER_BYTES + big.size + chunks * BackupCrypto.TAG_BYTES, enc.size)
        assertArrayEquals(big, decrypt(enc))
    }

    @Test
    fun exactChunkMultipleRoundTrip() {
        val data = big.copyOf(4 * BackupCrypto.CHUNK)
        assertArrayEquals(data, decrypt(encrypt(data)))
    }

    @Test
    fun wrongPasswordFails() {
        assertRejected(encrypt(big), "wrong-password".toCharArray())
    }

    @Test
    fun flippedByteInMiddleChunkFails() {
        val enc = encrypt(big)
        enc[BackupCrypto.HEADER_BYTES + 10 * sealed + 100] = (enc[BackupCrypto.HEADER_BYTES + 10 * sealed + 100].toInt() xor 1).toByte()
        val out = ByteArrayOutputStream()
        assertRejected(enc, out = out)
        // Only the ten good chunks before it came out, nothing from the bad one.
        assertEquals(10 * BackupCrypto.CHUNK, out.size())
    }

    @Test
    fun droppedLastChunkFails() {
        val enc = encrypt(big)
        val fullChunks = big.size / BackupCrypto.CHUNK
        assertTrue(enc.size > BackupCrypto.HEADER_BYTES + fullChunks * sealed)
        assertRejected(enc.copyOf(BackupCrypto.HEADER_BYTES + fullChunks * sealed))
    }

    @Test
    fun cutMidChunkFails() {
        val enc = encrypt(big)
        assertRejected(enc.copyOf(enc.size - 500))
    }

    @Test
    fun invalidMagicFails() {
        val enc = encrypt("Test data".toByteArray())
        enc[0] = 'X'.code.toByte()
        assertRejected(enc)
    }
}
