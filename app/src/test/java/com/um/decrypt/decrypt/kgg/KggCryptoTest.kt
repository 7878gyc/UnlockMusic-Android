package com.um.decrypt.decrypt.kgg

import com.um.decrypt.core.ErrorCode
import com.um.decrypt.decrypt.KgmDecryptor
import com.um.decrypt.core.UmException
import com.um.decrypt.core.toHexString
import com.um.decrypt.core.hexToBytes
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * 黄金值由参考实现（OpenConverter，MIT）离线跑出后固化，
 * 用于防止移植时的抄写/移位错误。
 */
class KggCryptoTest {

    @Test
    fun `tea block matches reference`() {
        val block = hexToBytes("0011223344556677")
        val key = hexToBytes("000102030405060708090a0b0c0d0e0f")
        assertEquals("d0388edb0c5ef8b4", EkeyUnwrapper.teaDecryptBlock(block, key).toHexString())
    }

    @Test
    fun `map cipher matches reference at offset 0`() {
        val key = hexToBytes("00112233445566778899aabbccddeeff")
        val buffer = ByteArray(32)
        Qmc2Cipher.make(key).apply(buffer, 32, 0)
        assertEquals(
            "bbff80bebbbe80ffbbff80bebbbe80ffbbff80bebbbe80ffbbff80bebbbe80ff",
            buffer.toHexString(),
        )
    }

    @Test
    fun `map cipher matches reference at offset 100`() {
        val key = hexToBytes("00112233445566778899aabbccddeeff")
        val buffer = ByteArray(32) { 0x5a }
        Qmc2Cipher.make(key).apply(buffer, 32, 100)
        assertEquals(
            "e1e4daa5e1a5dae4e1e4daa5e1a5dae4e1e4daa5e1a5dae4e1e4daa5e1a5dae4",
            buffer.toHexString(),
        )
    }

    @Test
    fun `rc4 cipher matches reference at offset 0`() {
        val key = ByteArray(301) { i -> ((i * 7 + 3) and 0xff).toByte() }
        val buffer = ByteArray(64) { 0x11 }
        Qmc2Cipher.make(key).apply(buffer, 64, 0)
        assertEquals(
            "754f881c7296b3300d2b0e26ac7da8a9f434ee4d62063d7bd7d2fa5be9dcb56c" +
                "73fa6b88859651821c00222b98a36c4f4fb27682d22ceb497d17555a4f58df56",
            buffer.toHexString(),
        )
    }

    @Test
    fun `rc4 cipher matches reference at offset 5000`() {
        val key = ByteArray(301) { i -> ((i * 7 + 3) and 0xff).toByte() }
        val buffer = ByteArray(64) { 0x22 }
        Qmc2Cipher.make(key).apply(buffer, 64, 5000)
        assertEquals(
            "37625b4e06a1954e9c9bc1f076d282d425c06a90310ec4e2840590d2ea208602" +
                "213680fd17280c2028910ff6a3c4cef11dd7f613da00df3b36a225cb9e3de208",
            buffer.toHexString(),
        )
    }

    @Test
    fun `cipher selection switches at 300 bytes`() {
        assertTrue(Qmc2Cipher.make(ByteArray(300) { 1 }) is MapCipher)
        assertTrue(Qmc2Cipher.make(ByteArray(301) { 1 }) is Rc4Cipher)
    }

    @Test
    fun `ekey unwrap matches reference vector`() {
        // 合成向量：前缀 1122334455667788 + 30 字节 payload，用参考实现加密后得到 ekey
        val ekey = "ESIzRFVmd4h0+WdrvJYUQZDI86DLTfzNpFq/L3OGDositE0setBAdCvtcSky+5hJ"
        val expected =
            "112233445566778848656c6c6f4b75676f7556314b65792148656c6c6f4b75676f7556314b65"
        assertEquals(expected, EkeyUnwrapper.unwrap(ekey).toHexString())
    }

    @Test
    fun `ekey raw decode returns base64 bytes`() {
        val ekey = "ESIzRFVmd4h0+WdrvJYUQZDI86DLTfzNpFq/L3OGDositE0setBAdCvtcSky+5hJ"
        val raw = EkeyUnwrapper.decodeRaw(ekey)
        assertEquals(8 + 40, raw.size)
        assertEquals("1122334455667788", raw.copyOfRange(0, 8).toHexString())
    }

    @Test
    fun `kgg and legacy kgm are routed apart`() {
        val v5 = buildPrefix(version = 5, keyId = "0123456789abcdef0123456789abcdef")
        assertTrue(KggHeader.looksLikeKgg(v5))
        // 同样的魔数，但 legacy KGM 不允许被 KGG 抢走
        assertTrue(!KgmDecryptor(vpr = false).sniff(v5))

        val legacy = buildPrefix(version = 0, keyId = "0123456789abcdef0123456789abcdef")
        assertTrue(!KggHeader.looksLikeKgg(legacy))
        assertTrue(KgmDecryptor(vpr = false).sniff(legacy))
    }

    @Test
    fun `kgg header parses version 5`() {
        val id = "0123456789abcdef0123456789abcdef"
        val prefix = buildPrefix(version = 5, keyId = id)
        val parsed = KggHeader.parse(prefix)
        assertEquals(1024L, parsed.headerLength)
        assertEquals(5, parsed.cryptoVersion)
        assertEquals(id, parsed.keyId)
    }

    @Test
    fun `kgg header rejects other versions`() {
        val prefix = buildPrefix(version = 7, keyId = "abc")
        try {
            KggHeader.parse(prefix)
            fail("expected UmException")
        } catch (e: UmException) {
            assertEquals(ErrorCode.UNSUPPORTED_VARIANT, e.errorCode)
        }
    }

    @Test
    fun `kgg header rejects bad magic`() {
        val prefix = buildPrefix(version = 5, keyId = "abc").also { it[0] = 0x00 }
        try {
            KggHeader.parse(prefix)
            fail("expected UmException")
        } catch (e: UmException) {
            assertEquals(ErrorCode.HEADER_CHECK_FAILED, e.errorCode)
        }
    }

    private fun buildPrefix(version: Int, keyId: String): ByteArray {
        val prefix = ByteArray(KggHeader.PREFIX_SIZE)
        System.arraycopy(KggHeader.MAGIC, 0, prefix, 0, KggHeader.MAGIC.size)
        writeUInt32LE(prefix, 0x10, KggHeader.PREFIX_SIZE)
        writeUInt32LE(prefix, 0x14, version)
        val idBytes = keyId.toByteArray(Charsets.UTF_8)
        writeUInt32LE(prefix, 0x44, idBytes.size)
        System.arraycopy(idBytes, 0, prefix, 0x48, idBytes.size)
        return prefix
    }

    private fun writeUInt32LE(target: ByteArray, offset: Int, value: Int) {
        target[offset] = value.toByte()
        target[offset + 1] = (value ushr 8).toByte()
        target[offset + 2] = (value ushr 16).toByte()
        target[offset + 3] = (value ushr 24).toByte()
    }
}
