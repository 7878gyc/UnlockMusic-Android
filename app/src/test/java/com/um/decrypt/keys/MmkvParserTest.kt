package com.um.decrypt.keys

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayOutputStream

class MmkvParserTest {

    @Test
    fun `parses audio hash to ekey pairs`() {
        val hash = "0123456789abcdef0123456789abcdef"
        val bytes = buildMmkv(
            listOf(
                hash to "aGVsbG8td29ybGQ=",
                "ffffffffffffffffffffffffffffffff" to "c2Vjb25kLWtleQ==",
            ),
        )

        val pairs = MmkvParser(bytes).readStringPairs().toMap()

        assertEquals(2, pairs.size)
        assertEquals("aGVsbG8td29ybGQ=", pairs[hash])
        assertEquals("c2Vjb25kLWtleQ==", pairs["ffffffffffffffffffffffffffffffff"])
    }

    @Test
    fun `skips null values`() {
        val out = ByteArrayOutputStream()
        val payload = ByteArrayOutputStream()
        writeString(payload, "unused")
        writeString(payload, "key-1")
        writeVarint(payload, 0) // null container

        val body = payload.toByteArray()
        writeUInt32LE(out, body.size)
        out.write(body)

        val pairs = MmkvParser(out.toByteArray()).readStringPairs()
        assertEquals(0, pairs.size)
    }

    private fun buildMmkv(pairs: List<Pair<String, String>>): ByteArray {
        val payload = ByteArrayOutputStream()
        writeString(payload, "unused")
        for ((key, value) in pairs) {
            writeString(payload, key)
            val encodedValue = ByteArrayOutputStream().also { writeString(it, value) }.toByteArray()
            writeVarint(payload, encodedValue.size)
            payload.write(encodedValue)
        }
        val body = payload.toByteArray()
        val out = ByteArrayOutputStream()
        writeUInt32LE(out, body.size)
        out.write(body)
        return out.toByteArray()
    }

    private fun writeString(target: ByteArrayOutputStream, value: String) {
        val bytes = value.toByteArray(Charsets.UTF_8)
        writeVarint(target, bytes.size)
        target.write(bytes)
    }

    private fun writeVarint(target: ByteArrayOutputStream, value: Int) {
        var v = value
        do {
            var b = v and 0x7f
            v = v ushr 7
            if (v != 0) b = b or 0x80
            target.write(b)
        } while (v != 0)
    }

    private fun writeUInt32LE(target: ByteArrayOutputStream, value: Int) {
        target.write(value and 0xff)
        target.write((value ushr 8) and 0xff)
        target.write((value ushr 16) and 0xff)
        target.write((value ushr 24) and 0xff)
    }
}
