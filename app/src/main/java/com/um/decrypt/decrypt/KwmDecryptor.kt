package com.um.decrypt.decrypt

import com.um.decrypt.core.ErrorCode
import com.um.decrypt.core.UmException
import com.um.decrypt.core.readFully
import com.um.decrypt.core.readULongLE
import com.um.decrypt.core.skipFully
import com.um.decrypt.model.EncryptedFormat
import java.io.InputStream
import java.io.OutputStream

/**
 * 酷我 .kwm 免密钥解密器。
 *
 * 移植自 unlock-music（MIT）的 KWM 实现，见仓库根目录 NOTICE。
 *
 * 文件布局：
 * ```
 *   0x00..0x10  magic "yeelion-kuwo-tme" 或 "yeelion-kuwo\0\0\0\0"
 *   0x18..0x20  8 字节文件 key（小端 uint64，转十进制字符串后参与掩码）
 *   0x400..     加密音频
 * ```
 *
 * 注意：只有"至臻全景声/至臻母带"才需要额外密钥；普通音质走本解密器。
 * 解密失败（魔数不符）时由上层判定为至臻，报 E3002。
 */
class KwmDecryptor : Decryptor {

    override val format: EncryptedFormat = EncryptedFormat.KWM

    override fun sniff(head: ByteArray): Boolean {
        if (head.size < 16) return false
        val first16 = head.copyOfRange(0, 16)
        return MAGIC_V1.contentEquals(first16) || MAGIC_V2.contentEquals(first16)
    }

    override fun decrypt(source: InputStream, sink: OutputStream, onBytes: (Long) -> Unit): Long {
        val head = source.readFully(16)
        if (!MAGIC_V1.contentEquals(head) && !MAGIC_V2.contentEquals(head)) {
            throw UmException(ErrorCode.CORRUPT_HEADER)
        }

        source.skipFully(0x08) // 0x10..0x18
        val keyBytes = source.readFully(8)
        val mask = maskFromKey(keyBytes)

        source.skipFully(AUDIO_OFFSET - 0x20)

        val buffer = ByteArray(BUFFER_SIZE)
        var position = 0L
        var total = 0L
        while (true) {
            val n = source.read(buffer)
            if (n < 0) break
            for (i in 0 until n) {
                val m = mask[((position + i) % 32L).toInt()].toInt() and 0xff
                buffer[i] = (buffer[i].toInt() xor m).toByte()
            }
            sink.write(buffer, 0, n)
            position += n
            total += n
            onBytes(total)
        }
        sink.flush()
        return total
    }

    companion object {
        private const val AUDIO_OFFSET = 0x400L
        private const val BUFFER_SIZE = 64 * 1024

        internal val MAGIC_V1 = byteArrayOf(
            0x79, 0x65, 0x65, 0x6C, 0x69, 0x6F, 0x6E, 0x2D,
            0x6B, 0x75, 0x77, 0x6F, 0x2D, 0x74, 0x6D, 0x65,
        )

        internal val MAGIC_V2 = byteArrayOf(
            0x79, 0x65, 0x65, 0x6C, 0x69, 0x6F, 0x6E, 0x2D,
            0x6B, 0x75, 0x77, 0x6F, 0x00, 0x00, 0x00, 0x00,
        )

        /** 32 字节固定前缀密钥。 */
        internal const val PRE_DEFINED_KEY = "MoOtOiTvINGwd2E6n0E1i7L5t2IoOoNk"

        /**
         * 由 8 字节文件 key 生成 32 字节掩码。
         *
         * 步骤：小端 uint64 → 十进制字符串 → 截断/循环填充到 32 字符 → 与固定密钥逐字符异或。
         */
        internal fun maskFromKey(keyBytes: ByteArray): ByteArray {
            val raw = keyBytes.readULongLE(0).toString()
            val trimmed = when {
                raw.length > 32 -> raw.substring(0, 32)
                raw.length < 32 -> repeatTo32(raw)
                else -> raw
            }
            return ByteArray(32) { i ->
                (PRE_DEFINED_KEY[i].code xor trimmed[i].code).toByte()
            }
        }

        /** 等价于 JS 的 `str.padEnd(32, str)`：整串循环填充到 32 字符。 */
        private fun repeatTo32(value: String): String {
            require(value.isNotEmpty())
            val sb = StringBuilder(32)
            var i = 0
            while (sb.length < 32) {
                sb.append(value[i % value.length])
                i++
            }
            return sb.toString()
        }
    }
}
