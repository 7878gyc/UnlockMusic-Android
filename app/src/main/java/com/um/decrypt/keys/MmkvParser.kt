package com.um.decrypt.keys

/**
 * 酷狗 Android 端 MMKV 文件解析器（`mggkey_multi_process`）。
 *
 * 移植自 unlock-music 生态的 MMKVParser（MIT），见仓库根目录 NOTICE。
 *
 * 文件布局：
 * ```
 *   0..4        uint32 LE payload 长度
 *   payload     [unused string][entry]*
 *   entry       key(string) + value(container<string>)
 *   string      varint 长度 + UTF-8 字节
 *   container   varint 长度 + 内容（长度为 0 表示 null）
 * ```
 *
 * 只读解析，不修改任何文件。
 */
class MmkvParser(private val bytes: ByteArray) {

    private var offset = 4
    private val length: Int

    init {
        require(bytes.size >= 4) { "MMKV file is too small" }
        val payload = readUInt32LE(0)
        require(payload > 0 && payload < MAX_PAYLOAD) { "MMKV payload length is invalid: $payload" }
        length = 4 + payload.toInt()
        require(length <= bytes.size) { "MMKV payload exceeds file size" }
        // 跳过开头的 unused string
        readInt()
    }

    val eof: Boolean
        get() = offset >= length

    /** 读取全部 `audioHash -> ekey` 键值对，跳过非字符串值。 */
    fun readStringPairs(): List<Pair<String, String>> {
        val result = ArrayList<Pair<String, String>>()
        while (!eof) {
            val key = readString()
            val value = readStringValue() ?: continue
            if (key.isNotEmpty() && value.isNotEmpty()) {
                result.add(key to value)
            }
        }
        return result
    }

    private fun readByte(): Int {
        require(offset < length) { "MMKV read past end" }
        return bytes[offset++].toInt() and 0xff
    }

    /** protobuf 风格 varint。 */
    private fun readRawVarint(): Long {
        var value = 0L
        var shift = 0
        while (true) {
            val b = readByte()
            value = value or ((b and 0x7f).toLong() shl shift)
            if (b and 0x80 == 0) break
            shift += 7
            require(shift <= 63) { "MMKV varint is too long" }
        }
        return value
    }

    private fun readInt(): Int {
        val value = readRawVarint()
        require(value in 0..Int.MAX_VALUE.toLong()) { "MMKV int is out of range: $value" }
        return value.toInt()
    }

    private fun readString(): String {
        val size = readInt()
        require(size >= 0 && offset + size <= length) { "MMKV string length is invalid: $size" }
        val text = String(bytes, offset, size, Charsets.UTF_8)
        offset += size
        return text
    }

    private fun readStringValue(): String? {
        val containerLen = readInt()
        if (containerLen == 0) return null
        val expectedEnd = offset + containerLen
        require(expectedEnd <= length) { "MMKV container exceeds payload" }
        val value = readString()
        require(offset == expectedEnd) { "MMKV container offset mismatch" }
        return value
    }

    private fun readUInt32LE(at: Int): Long =
        (bytes[at].toLong() and 0xff) or
            ((bytes[at + 1].toLong() and 0xff) shl 8) or
            ((bytes[at + 2].toLong() and 0xff) shl 16) or
            ((bytes[at + 3].toLong() and 0xff) shl 24)

    private companion object {
        const val MAX_PAYLOAD = 256L * 1024 * 1024
    }
}
