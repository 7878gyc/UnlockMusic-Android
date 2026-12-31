package com.um.decrypt.decrypt.kuwo

import com.um.decrypt.core.ErrorCode
import com.um.decrypt.core.UmException
import com.um.decrypt.core.readUInt32LE

/**
 * 酷我 KWM 头解析。
 *
 * 布局（小端）：
 * ```
 *   0x00..0x10  magic "yeelion-kuwo-tme" / "yeelion-kuwo\0\0\0\0"
 *   0x10..0x14  uint32 version（1=旧版、2=至臻/TME QMCv2）
 *   0x14..0x18  unknown
 *   0x18..0x1C  uint32 resourceId（与 MMKV 的 sec_ekey#<rid>-<quality> 对应）
 *   0x1C..0x30  unknown
 *   0x30..0x3C  format name（前导数字即位深/音质 id）
 *   0x400..     音频
 * ```
 */
object KuwoHeader {

    data class Parsed(
        val version: Int,
        val resourceId: Long,
        val quality: String?,
    )

    val MAGIC_V1 = byteArrayOf(
        0x79, 0x65, 0x65, 0x6C, 0x69, 0x6F, 0x6E, 0x2D,
        0x6B, 0x75, 0x77, 0x6F, 0x2D, 0x74, 0x6D, 0x65,
    )

    val MAGIC_V2 = byteArrayOf(
        0x79, 0x65, 0x65, 0x6C, 0x69, 0x6F, 0x6E, 0x2D,
        0x6B, 0x75, 0x77, 0x6F, 0x00, 0x00, 0x00, 0x00,
    )

    const val HEADER_SIZE = 0x400
    const val DATA_START = 0x400

    fun looksLikeKuwo(head: ByteArray): Boolean {
        if (head.size < 0x10) return false
        val magic = head.copyOfRange(0, 16)
        return MAGIC_V1.contentEquals(magic) || MAGIC_V2.contentEquals(magic)
    }

    fun parse(head: ByteArray): Parsed {
        if (head.size < HEADER_SIZE) throw UmException(ErrorCode.CORRUPT_HEADER, "KWM 头长度不足")
        if (!looksLikeKuwo(head)) throw UmException(ErrorCode.HEADER_CHECK_FAILED, "KWM magic 不匹配")

        val version = head.readUInt32LE(0x10).toInt()
        if (version != 1 && version != 2) {
            throw UmException(ErrorCode.UNSUPPORTED_VARIANT, "KWM 版本 $version 不受支持")
        }
        val resourceId = head.readUInt32LE(0x18)

        val formatName = buildString {
            for (i in 0x30 until 0x3C) {
                val b = head[i].toInt() and 0xff
                if (b == 0) break
                append(b.toChar())
            }
        }
        val quality = formatName.takeWhile { it.isDigit() }.ifEmpty { null }

        return Parsed(version, resourceId, quality)
    }
}
