package com.um.decrypt.decrypt

import com.um.decrypt.core.ErrorCode
import com.um.decrypt.core.UmException

/**
 * 从音频字节流头部识别真实容器格式。
 * 解密器只去壳，不转码，因此输出扩展名完全由这里决定。
 */
object AudioSniff {

    /** 返回不带点的扩展名；无法识别返回 null。 */
    fun extensionOf(head: ByteArray): String? {
        fun at(i: Int): Int = head[i].toInt() and 0xff

        if (head.size >= 4 && at(0) == 0x66 && at(1) == 0x4C && at(2) == 0x61 && at(3) == 0x43) return "flac"
        if (head.size >= 4 && at(0) == 0x4F && at(1) == 0x67 && at(2) == 0x67 && at(3) == 0x53) return "ogg"
        if (head.size >= 4 && at(0) == 0x52 && at(1) == 0x49 && at(2) == 0x46 && at(3) == 0x46) return "wav"
        if (head.size >= 8 && at(4) == 0x66 && at(5) == 0x74 && at(6) == 0x79 && at(7) == 0x70) return "m4a"
        if (head.size >= 3 && at(0) == 0x49 && at(1) == 0x44 && at(2) == 0x33) return "mp3"
        if (head.size >= 2 && at(0) == 0xFF && (at(1) and 0xE0) == 0xE0) return "mp3"
        if (head.size >= 2 && at(0) == 0xFF && at(1) == 0xF1) return "aac"
        return null
    }

    fun extensionOrThrow(head: ByteArray): String =
        extensionOf(head) ?: throw UmException(ErrorCode.MAGIC_MISMATCH)
}
