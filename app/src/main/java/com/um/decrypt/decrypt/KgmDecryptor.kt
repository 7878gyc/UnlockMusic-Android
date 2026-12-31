package com.um.decrypt.decrypt

import com.um.decrypt.core.ErrorCode
import com.um.decrypt.core.UmException
import com.um.decrypt.core.readFully
import com.um.decrypt.core.readUInt32LE
import com.um.decrypt.core.skipFully
import com.um.decrypt.model.EncryptedFormat
import java.io.InputStream
import java.io.OutputStream

/**
 * 酷狗 .kgm / .kgma / .vpr 解密器（KGM v2/v3 免密钥算法）。
 *
 * 移植自 OpenConverter（MIT）下的 KGM 解码实现，原始算法来自 MyKgmWasm（MIT）。
 * 见仓库根目录 NOTICE。
 *
 * 文件布局：
 * ```
 *   0x00..0x10  16 字节魔数（KGM 或 VPR）
 *   0x10..0x14  uint32 headerLen
 *   0x14..0x1C  reserved
 *   0x1C..0x2C  16 字节逐文件 key，key[16] 恒为 0
 *   headerLen.. 加密音频
 * ```
 */
class KgmDecryptor(private val vpr: Boolean) : Decryptor {

    override val format: EncryptedFormat = if (vpr) EncryptedFormat.VPR else EncryptedFormat.KGM

    override fun sniff(head: ByteArray): Boolean {
        val magic = if (vpr) VPR_MAGIC else KGM_MAGIC
        if (head.size < 16 || !magic.contentEquals(head.copyOfRange(0, 16))) return false
        // `.kgg` 与 legacy `.kgm` 魔数相同，靠 0x14 的 cryptoVersion 区分：v5 归 KGG 解密器。
        if (!vpr && head.size >= 0x18 && head.readUInt32LE(0x14) == 5L) return false
        return true
    }

    override fun decrypt(source: InputStream, sink: OutputStream, onBytes: (Long) -> Unit): Long {
        val header = source.readFully(HEADER_SIZE)
        val magic = if (vpr) VPR_MAGIC else KGM_MAGIC
        if (!magic.contentEquals(header.copyOfRange(0, 16))) throw UmException(ErrorCode.HEADER_CHECK_FAILED)

        val headerLen = header.readUInt32LE(0x10)
        if (headerLen < HEADER_SIZE.toLong()) throw UmException(ErrorCode.CORRUPT_HEADER)

        val key = IntArray(17)
        for (i in 0 until 16) {
            key[i] = header[0x1C + i].toInt() and 0xff
        }
        key[16] = 0

        source.skipFully(headerLen - HEADER_SIZE)

        val buffer = ByteArray(BUFFER_SIZE)
        var position = 0L
        var total = 0L
        while (true) {
            val n = source.read(buffer)
            if (n < 0) break
            for (i in 0 until n) {
                val pos = position + i
                val keyIndex = (pos % 17L).toInt()
                var med8 = key[keyIndex] xor (buffer[i].toInt() and 0xff)
                med8 = med8 xor ((med8 and 0x0f) shl 4)
                var msk8 = getMask(pos)
                msk8 = msk8 xor ((msk8 and 0x0f) shl 4)
                var out = med8 xor msk8
                if (vpr) {
                    out = out xor KgmTables.VPR_MASK_DIFF[keyIndex]
                }
                buffer[i] = out.toByte()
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
        private const val HEADER_SIZE = 0x2C
        private const val BUFFER_SIZE = 64 * 1024

        internal val KGM_MAGIC = byteArrayOf(
            0x7C, 0xD5.toByte(), 0x32, 0xEB.toByte(), 0x86.toByte(), 0x02, 0x7F, 0x4B,
            0xA8.toByte(), 0xAF.toByte(), 0xA6.toByte(), 0x8E.toByte(), 0x0F, 0xFF.toByte(),
            0x99.toByte(), 0x14,
        )

        internal val VPR_MAGIC = byteArrayOf(
            0x05, 0x28, 0xBC.toByte(), 0x96.toByte(), 0xE9.toByte(), 0xE4.toByte(), 0x5A, 0x43,
            0x91.toByte(), 0xAA.toByte(), 0xBD.toByte(), 0xD0.toByte(), 0x7A, 0xF5.toByte(),
            0x36, 0x31,
        )

        /** 位置 [pos] 处的掩码字节。 */
        internal fun getMask(pos: Long): Int {
            var offset = pos ushr 4
            var value = 0
            while (offset >= 0x11L) {
                value = value xor KgmTables.TABLE1[(offset % 272L).toInt()]
                offset = offset ushr 4
                value = value xor KgmTables.TABLE2[(offset % 272L).toInt()]
                offset = offset ushr 4
            }
            return KgmTables.MASK_V2_PRE_DEF[(pos % 272L).toInt()] xor value
        }
    }
}
