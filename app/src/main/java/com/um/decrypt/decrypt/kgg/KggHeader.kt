package com.um.decrypt.decrypt.kgg

import com.um.decrypt.core.ErrorCode
import com.um.decrypt.core.UmException
import com.um.decrypt.core.readUInt32LE

/**
 * KGG v5 文件头解析。
 *
 * 布局（小端）：
 * ```
 *   0x00..0x10  16 字节 magic（与 KGM 相同）
 *   0x10..0x14  uint32 headerLength
 *   0x14..0x18  uint32 cryptoVersion（5；3 属旧版解密器）
 *   0x44..0x48  uint32 idLength
 *   0x48..N     UTF-8 密钥 id（在密钥表中查找）
 *   headerLength..  加密音频
 * ```
 */
object KggHeader {

    data class Parsed(
        val headerLength: Long,
        val cryptoVersion: Int,
        val keyId: String,
    )

    val MAGIC = byteArrayOf(
        0x7C, 0xD5.toByte(), 0x32, 0xEB.toByte(), 0x86.toByte(), 0x02, 0x7F, 0x4B,
        0xA8.toByte(), 0xAF.toByte(), 0xA6.toByte(), 0x8E.toByte(), 0x0F, 0xFF.toByte(),
        0x99.toByte(), 0x14,
    )

    const val PREFIX_SIZE = 1024
    private const val ID_LENGTH_OFFSET = 0x44
    private const val ID_OFFSET = 0x48
    private const val MAX_ID_LENGTH = 256

    /**
     * 快速判断是否为 KGG v5。
     *
     * 必须比"魔数匹配"更严格：`.kgg` 与 legacy `.kgm` 的 16 字节魔数完全相同，
     * 只靠魔数会把 `.kgg` 误路由到 KGM 解密器。
     */
    fun looksLikeKgg(head: ByteArray): Boolean {
        if (head.size < 0x4C) return false
        if (!MAGIC.contentEquals(head.copyOfRange(0, MAGIC.size))) return false
        if (head.readUInt32LE(0x14) != 5L) return false
        val headerLength = head.readUInt32LE(0x10)
        val idLength = head.readUInt32LE(0x44)
        return headerLength >= 0x48 && idLength in 1L..256L
    }

    fun parse(prefix: ByteArray): Parsed {
        if (prefix.size < ID_OFFSET) throw UmException(ErrorCode.CORRUPT_HEADER, "KGG 头长度不足")
        if (!MAGIC.contentEquals(prefix.copyOfRange(0, MAGIC.size))) {
            throw UmException(ErrorCode.HEADER_CHECK_FAILED, "KGG magic 不匹配")
        }

        val headerLength = prefix.readUInt32LE(0x10)
        if (headerLength < ID_OFFSET || headerLength > prefix.size) {
            throw UmException(ErrorCode.CORRUPT_HEADER, "KGG 头长度非法：$headerLength")
        }

        val version = prefix.readUInt32LE(0x14).toInt()
        if (version != 5) {
            throw UmException(
                ErrorCode.UNSUPPORTED_VARIANT,
                "KGG crypto version $version 不受支持（仅支持 5）",
            )
        }

        val idLength = prefix.readUInt32LE(ID_LENGTH_OFFSET).toInt()
        if (idLength < 1 || idLength > MAX_ID_LENGTH || ID_OFFSET + idLength > headerLength) {
            throw UmException(ErrorCode.CORRUPT_HEADER, "KGG 密钥 id 长度非法：$idLength")
        }

        val id = String(prefix, ID_OFFSET, idLength, Charsets.UTF_8)
        if (id.isBlank() || id.contains('\uFFFD')) {
            throw UmException(ErrorCode.CORRUPT_HEADER, "KGG 密钥 id 不是合法 UTF-8")
        }
        return Parsed(headerLength, version, id)
    }
}
