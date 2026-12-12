package com.um.decrypt.core

import java.io.EOFException
import java.io.InputStream

private const val HEX_CHARS = "0123456789abcdef"

fun hexToBytes(hex: String): ByteArray {
    val clean = hex.filterNot { it.isWhitespace() }
    require(clean.length % 2 == 0) { "hex string must have even length" }
    return ByteArray(clean.length / 2) { i ->
        clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
    }
}

fun ByteArray.toHexString(): String = buildString(size * 2) {
    for (b in this@toHexString) {
        val v = b.toInt() and 0xff
        append(HEX_CHARS[v ushr 4])
        append(HEX_CHARS[v and 0x0f])
    }
}

fun ByteArray.readUInt32LE(offset: Int): Long =
    (this[offset].toLong() and 0xff) or
        ((this[offset + 1].toLong() and 0xff) shl 8) or
        ((this[offset + 2].toLong() and 0xff) shl 16) or
        ((this[offset + 3].toLong() and 0xff) shl 24)

fun ByteArray.readULongLE(offset: Int): ULong {
    var value = 0UL
    for (i in 7 downTo 0) {
        value = (value shl 8) or (this[offset + i].toInt() and 0xff).toULong()
    }
    return value
}

fun InputStream.readFully(count: Int): ByteArray {
    val buffer = ByteArray(count)
    var read = 0
    while (read < count) {
        val n = read(buffer, read, count - read)
        if (n < 0) throw EOFException("unexpected end of stream")
        read += n
    }
    return buffer
}

fun InputStream.skipFully(count: Long) {
    var remaining = count
    while (remaining > 0) {
        val skipped = skip(remaining)
        if (skipped > 0) {
            remaining -= skipped
            continue
        }
        if (read() < 0) throw EOFException("unexpected end of stream")
        remaining -= 1
    }
}
