package com.um.decrypt.decrypt.kgg

import com.um.decrypt.core.ErrorCode
import com.um.decrypt.core.UmException

/**
 * QMC2 流密码（KGG v5 音频段）。
 *
 * 移植自 OpenConverter（MIT）的 QMC2 实现，见仓库根目录 NOTICE。
 *
 * 按密钥长度二选一：
 * - ≤ 300 字节：MapCipher，纯 XOR，掩码由 (offset, key) 推导
 * - > 300 字节：Rc4Cipher，按 5120 字节分段的 RC4 变体
 */
interface Qmc2Cipher {

    /** 原地解密 [buffer] 的前 [length] 字节，[absoluteOffset] 是本块在音频中的绝对偏移。 */
    fun apply(buffer: ByteArray, length: Int, absoluteOffset: Long)

    companion object {
        private const val MAP_THRESHOLD = 300

        fun make(key: ByteArray): Qmc2Cipher {
            if (key.isEmpty()) throw UmException(ErrorCode.KEY_PARSE_FAILED, "QMC2 密钥为空")
            return if (key.size <= MAP_THRESHOLD) MapCipher(key) else Rc4Cipher(key)
        }
    }
}

internal class MapCipher(private val key: ByteArray) : Qmc2Cipher {

    override fun apply(buffer: ByteArray, length: Int, absoluteOffset: Long) {
        require(length in 0..buffer.size)
        require(absoluteOffset >= 0)
        val keyLen = key.size
        for (i in 0 until length) {
            var offset = absoluteOffset + i
            if (offset > MAP_OFFSET_BOUNDARY) offset %= MAP_OFFSET_BOUNDARY
            val keyIndex = ((offset * offset + MAP_INDEX_OFFSET) % keyLen).toInt()
            val value = key[keyIndex].toInt() and 0xff
            val shift = ((keyIndex and 7) + 4) % 8
            val shifted = if (shift == 0) {
                value
            } else {
                ((value shl shift) or (value ushr (8 - shift))) and 0xff
            }
            buffer[i] = (buffer[i].toInt() xor shifted).toByte()
        }
    }

    private companion object {
        const val MAP_OFFSET_BOUNDARY = 0x7fffL
        const val MAP_INDEX_OFFSET = 71214L
    }
}

internal class Rc4Cipher(private val key: ByteArray) : Qmc2Cipher {

    private val box: ByteArray = ByteArray(key.size) { it.toByte() }
    private val hash: Long

    init {
        var swapIndex = 0
        for (i in key.indices) {
            swapIndex = (swapIndex + (box[i].toInt() and 0xff) + (key[i].toInt() and 0xff)) % key.size
            val t = box[i]
            box[i] = box[swapIndex]
            box[swapIndex] = t
        }

        var product = 1L
        for (b in key) {
            val u = (b.toInt() and 0xff).toLong()
            if (u == 0L) continue
            val next = (product * u) and 0xffffffffL
            if (next == 0L || next <= product) break
            product = next
        }
        hash = product
    }

    override fun apply(buffer: ByteArray, length: Int, absoluteOffset: Long) {
        require(length in 0..buffer.size)
        require(absoluteOffset >= 0)

        var offset = absoluteOffset
        var processed = 0
        var remaining = length

        if (offset < FIRST_SEGMENT_SIZE) {
            val count = minOf(remaining.toLong(), FIRST_SEGMENT_SIZE - offset).toInt()
            for (i in 0 until count) {
                val keyIndex = segmentSkip(offset + i)
                buffer[processed + i] = (buffer[processed + i].toInt() xor (key[keyIndex].toInt() and 0xff)).toByte()
            }
            offset += count
            processed += count
            remaining -= count
        }

        if (remaining > 0 && offset % SEGMENT_SIZE != 0L) {
            val toBoundary = (SEGMENT_SIZE - (offset % SEGMENT_SIZE)).toInt()
            val count = minOf(remaining, toBoundary)
            applySegment(buffer, processed, count, offset)
            offset += count
            processed += count
            remaining -= count
        }

        while (remaining > SEGMENT_SIZE) {
            applySegment(buffer, processed, SEGMENT_SIZE.toInt(), offset)
            offset += SEGMENT_SIZE
            processed += SEGMENT_SIZE.toInt()
            remaining -= SEGMENT_SIZE.toInt()
        }

        if (remaining > 0) {
            applySegment(buffer, processed, remaining, offset)
        }
    }

    private fun applySegment(buffer: ByteArray, start: Int, segLen: Int, segOffset: Long) {
        val state = box.copyOf()
        var j = 0
        var kIdx = 0
        val skip = ((segOffset % SEGMENT_SIZE) + segmentSkip(segOffset / SEGMENT_SIZE)).toInt()
        var step = 0
        while (step < skip + segLen) {
            j = (j + 1) % state.size
            kIdx = ((state[j].toInt() and 0xff) + kIdx) % state.size
            val tmp = state[j]
            state[j] = state[kIdx]
            state[kIdx] = tmp
            if (step >= skip) {
                val streamIndex = ((state[j].toInt() and 0xff) + (state[kIdx].toInt() and 0xff)) % state.size
                val index = start + step - skip
                buffer[index] = (buffer[index].toInt() xor (state[streamIndex].toInt() and 0xff)).toByte()
            }
            step++
        }
    }

    private fun segmentSkip(segmentId: Long): Int {
        val keyLen = key.size.toLong()
        val index = ((segmentId % keyLen) + keyLen) % keyLen
        val seed = (key[index.toInt()].toInt() and 0xff).toLong()
        if (seed == 0L) return 0
        val denominator = (segmentId + 1) * seed
        val idx = ((hash.toDouble() / denominator.toDouble()) * 100.0).toLong()
        return (((idx % keyLen) + keyLen) % keyLen).toInt()
    }

    private companion object {
        const val FIRST_SEGMENT_SIZE = 128L
        const val SEGMENT_SIZE = 5120L
    }
}
