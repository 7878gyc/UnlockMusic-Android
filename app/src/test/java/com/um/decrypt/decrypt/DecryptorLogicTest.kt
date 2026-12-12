package com.um.decrypt.decrypt

import com.um.decrypt.core.ErrorCode
import com.um.decrypt.model.EncryptedFormat
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 只测纯逻辑：查表、掩码、识别、错误码。
 * 音频正确性按 PRD 决策由人工用真实样本验证。
 */
class DecryptorLogicTest {

    @Test
    fun `kgm mask at position zero equals table head`() {
        assertEquals(0xB8, KgmDecryptor.getMask(0))
    }

    @Test
    fun `kgm mask is deterministic and in byte range`() {
        for (pos in longArrayOf(0, 1, 15, 16, 17, 271, 272, 4097, 1_000_000)) {
            val a = KgmDecryptor.getMask(pos)
            val b = KgmDecryptor.getMask(pos)
            assertEquals(a, b)
            assertTrue("mask out of range at $pos", a in 0..255)
        }
    }

    @Test
    fun `ncm keybox is a permutation of 256 bytes`() {
        val box = NcmDecryptor.buildKeyBox("unit-test-key".toByteArray())
        assertEquals(256, box.size)
        val distinct = box.map { it.toInt() and 0xff }.toSet()
        assertEquals(256, distinct.size)
    }

    @Test
    fun `ncm keybox differs for different keys`() {
        val a = NcmDecryptor.buildKeyBox("key-a".toByteArray())
        val b = NcmDecryptor.buildKeyBox("key-b".toByteArray())
        assertTrue(!a.contentEquals(b))
    }

    @Test
    fun `kwm mask pads single char key`() {
        val key = ByteArray(8).also { it[0] = 1 }
        val mask = KwmDecryptor.maskFromKey(key)
        val expected = ByteArray(32) { i -> (KwmDecryptor.PRE_DEFINED_KEY[i].code xor '1'.code).toByte() }
        assertArrayEquals(expected, mask)
    }

    @Test
    fun `kwm mask truncates long key string`() {
        // 0xFFFFFFFFFFFFFFFF -> 18446744073709551615（20 位），需循环填充
        val key = ByteArray(8) { 0xFF.toByte() }
        val mask = KwmDecryptor.maskFromKey(key)
        val raw = "18446744073709551615"
        val filled = buildString {
            var i = 0
            while (length < 32) { append(raw[i % raw.length]); i++ }
        }
        val expected = ByteArray(32) { i -> (KwmDecryptor.PRE_DEFINED_KEY[i].code xor filled[i].code).toByte() }
        assertArrayEquals(expected, mask)
    }

    @Test
    fun `audio sniff recognizes containers`() {
        assertEquals("flac", AudioSniff.extensionOf(byteArrayOf(0x66, 0x4C, 0x61, 0x43, 0x00)))
        assertEquals("ogg", AudioSniff.extensionOf(byteArrayOf(0x4F, 0x67, 0x67, 0x53, 0x00)))
        assertEquals("wav", AudioSniff.extensionOf(byteArrayOf(0x52, 0x49, 0x46, 0x46, 0x00)))
        assertEquals("mp3", AudioSniff.extensionOf(byteArrayOf(0x49, 0x44, 0x33, 0x04)))
        assertEquals("m4a", AudioSniff.extensionOf(ByteArray(12).also { it[4] = 0x66; it[5] = 0x74; it[6] = 0x79; it[7] = 0x70 }))
        assertNull(AudioSniff.extensionOf(byteArrayOf(0x00, 0x01, 0x02, 0x03)))
    }

    @Test
    fun `encrypted format from file name`() {
        assertEquals(EncryptedFormat.NCM, EncryptedFormat.fromFileName("a.NCM"))
        assertEquals(EncryptedFormat.KGM, EncryptedFormat.fromFileName("b.kgm"))
        assertEquals(EncryptedFormat.KGM, EncryptedFormat.fromFileName("b.kgm.flac"))
        assertEquals(EncryptedFormat.KGMA, EncryptedFormat.fromFileName("c.kgma"))
        assertEquals(EncryptedFormat.VPR, EncryptedFormat.fromFileName("d.vpr"))
        assertEquals(EncryptedFormat.KGE, EncryptedFormat.fromFileName("e.kge"))
        assertEquals(EncryptedFormat.KWM, EncryptedFormat.fromFileName("f.kwm"))
        assertNull(EncryptedFormat.fromFileName("g.mp3"))
    }

    @Test
    fun `error codes are unique and mapped`() {
        val codes = ErrorCode.entries.map { it.code }
        assertEquals(codes.size, codes.toSet().size)
        assertEquals(ErrorCode.OUT_OF_MEMORY, ErrorCode.fromThrowable(OutOfMemoryError()))
        assertEquals(ErrorCode.TASK_INTERRUPTED, ErrorCode.fromThrowable(InterruptedException()))
        assertEquals(ErrorCode.UNKNOWN, ErrorCode.fromThrowable(IllegalStateException()))
    }

    @Test
    fun `decryptor registry rejects unknown magic`() {
        val bogus = ByteArray(64) { 0x11 }
        assertNull(DecryptorRegistry.find(bogus))
    }
}
