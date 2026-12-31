package com.um.decrypt.decrypt.kuwo

import com.um.decrypt.core.ErrorCode
import com.um.decrypt.core.UmException
import com.um.decrypt.keys.KuwoKeyRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class KuwoHeaderTest {

    @Test
    fun `parses v2 header with rid and quality`() {
        val header = buildHeader(version = 2, resourceId = 12345, formatName = "2000")
        val parsed = KuwoHeader.parse(header)
        assertEquals(2, parsed.version)
        assertEquals(12345L, parsed.resourceId)
        assertEquals("2000", parsed.quality)
    }

    @Test
    fun `parses v1 header without numeric quality`() {
        val header = buildHeader(version = 1, resourceId = 7, formatName = "flac")
        val parsed = KuwoHeader.parse(header)
        assertEquals(1, parsed.version)
        assertNull(parsed.quality)
    }

    @Test
    fun `rejects unsupported version`() {
        val header = buildHeader(version = 3, resourceId = 1, formatName = "2000")
        try {
            KuwoHeader.parse(header)
            fail("expected UmException")
        } catch (e: UmException) {
            assertEquals(ErrorCode.UNSUPPORTED_VARIANT, e.errorCode)
        }
    }

    @Test
    fun `rejects bad magic`() {
        val header = buildHeader(version = 2, resourceId = 1, formatName = "2000")
        header[0] = 0x00
        assertTrue(!KuwoHeader.looksLikeKuwo(header))
        try {
            KuwoHeader.parse(header)
            fail("expected UmException")
        } catch (e: UmException) {
            assertEquals(ErrorCode.HEADER_CHECK_FAILED, e.errorCode)
        }
    }

    private fun buildHeader(version: Int, resourceId: Int, formatName: String): ByteArray {
        val header = ByteArray(KuwoHeader.HEADER_SIZE)
        System.arraycopy(KuwoHeader.MAGIC_V1, 0, header, 0, 16)
        writeUInt32LE(header, 0x10, version)
        writeUInt32LE(header, 0x18, resourceId)
        val name = formatName.toByteArray(Charsets.US_ASCII)
        System.arraycopy(name, 0, header, 0x30, minOf(name.size, 12))
        return header
    }

    private fun writeUInt32LE(target: ByteArray, offset: Int, value: Int) {
        target[offset] = value.toByte()
        target[offset + 1] = (value ushr 8).toByte()
        target[offset + 2] = (value ushr 16).toByte()
        target[offset + 3] = (value ushr 24).toByte()
    }
}

class KuwoKeyMatcherTest {

    @Test
    fun `matches exact rid and quality first`() {
        val map = mapOf(
            "sec_ekey#12345-2000" to "exact",
            "sec_ekey#12345-3000" to "other",
        )
        assertEquals("exact", KuwoKeyRepository.findKey(map, 12345, "2000"))
    }

    @Test
    fun `falls back to rid prefix when quality differs`() {
        val map = mapOf("sec_ekey#12345-3000" to "fallback")
        assertEquals("fallback", KuwoKeyRepository.findKey(map, 12345, "2000"))
    }

    @Test
    fun `returns null when rid missing`() {
        val map = mapOf("sec_ekey#1-2000" to "x")
        assertNull(KuwoKeyRepository.findKey(map, 999, "2000"))
    }
}
