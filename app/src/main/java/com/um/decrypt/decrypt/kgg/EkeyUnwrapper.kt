package com.um.decrypt.decrypt.kgg

import com.um.decrypt.core.ErrorCode
import com.um.decrypt.core.UmException
import java.util.Base64

/**
 * KGG ekey 解包。
 *
 * 移植自 OpenConverter（MIT）的 KGG ekey 实现，见仓库根目录 NOTICE。
 *
 * 两层间接：
 * 1. 若 base64 解出的内容以 `QQMusic EncV2,Key:` 开头，剥掉前缀后连续跑两轮
 *    腾讯 TEA（固定 V2 密钥），再 base64 解码一次；
 * 2. 真正的 ekey 走 V1 派生：前 8 字节作前缀，与固定 simpleKey 交织成 16 字节 TEA 密钥，
 *    对其余密文跑自定义 CBC 式 TEA。
 *
 * 输出 16 字节 v1 key，交给 QMC2 流密码。
 */
object EkeyUnwrapper {

    private val V2_PREFIX = "QQMusic EncV2,Key:".toByteArray(Charsets.US_ASCII)

    private val SIMPLE_KEY = byteArrayOf(
        0x69, 0x56, 0x46, 0x38, 0x2b, 0x20, 0x15, 0x0b,
    )

    private val V2_KEY_1 = byteArrayOf(
        0x33, 0x38, 0x36, 0x5a, 0x4a, 0x59, 0x21, 0x40,
        0x23, 0x2a, 0x24, 0x25, 0x5e, 0x26, 0x29, 0x28,
    )

    private val V2_KEY_2 = byteArrayOf(
        0x2a, 0x2a, 0x23, 0x21, 0x28, 0x23, 0x24, 0x25,
        0x26, 0x5e, 0x61, 0x31, 0x63, 0x5a, 0x2c, 0x54,
    )

    private const val MASK = 0xffffffffL
    private const val TEA_DELTA = 0x9e3779b9L
    private const val TEA_CYCLES = 16

    /** 仅 base64 解码，不做 TEA 解包；用于兼容"客户端直接下发最终密钥"的变体。 */
    fun decodeRaw(encoded: String): ByteArray {
        return try {
            Base64.getDecoder().decode(encoded.trim())
        } catch (e: IllegalArgumentException) {
            throw UmException(ErrorCode.KEY_PARSE_FAILED, "ekey 不是合法 base64", e)
        }
    }

    fun unwrap(encoded: String): ByteArray {
        var raw = try {
            Base64.getDecoder().decode(encoded.trim())
        } catch (e: IllegalArgumentException) {
            throw UmException(ErrorCode.KEY_PARSE_FAILED, "ekey 不是合法 base64", e)
        }

        if (raw.size > V2_PREFIX.size && V2_PREFIX.contentEquals(raw.copyOfRange(0, V2_PREFIX.size))) {
            raw = raw.copyOfRange(V2_PREFIX.size, raw.size)
            raw = decryptTencentTea(raw, V2_KEY_1)
            raw = decryptTencentTea(raw, V2_KEY_2)
            val inner = String(raw, Charsets.US_ASCII)
            raw = try {
                Base64.getDecoder().decode(inner)
            } catch (e: IllegalArgumentException) {
                throw UmException(ErrorCode.KEY_PARSE_FAILED, "V2 ekey 内层不是合法 base64", e)
            }
        }
        return deriveV1(raw)
    }

    fun deriveV1(raw: ByteArray): ByteArray {
        if (raw.size < 16) throw UmException(ErrorCode.KEY_PARSE_FAILED, "ekey 太短")
        val teaKey = ByteArray(16)
        for (i in 0 until 8) {
            teaKey[i * 2] = SIMPLE_KEY[i]
            teaKey[i * 2 + 1] = raw[i]
        }
        val suffix = decryptTencentTea(raw.copyOfRange(8, raw.size), teaKey)
        return raw.copyOfRange(0, 8) + suffix
    }

    /** 单块 8 字节 TEA 解密（大端字序）。 */
    fun teaDecryptBlock(block: ByteArray, key: ByteArray): ByteArray {
        require(block.size == 8) { "TEA block must be 8 bytes" }
        require(key.size == 16) { "TEA key must be 16 bytes" }

        val k0 = readUInt32BE(key, 0)
        val k1 = readUInt32BE(key, 4)
        val k2 = readUInt32BE(key, 8)
        val k3 = readUInt32BE(key, 12)

        var v0 = readUInt32BE(block, 0)
        var v1 = readUInt32BE(block, 4)
        var sum = (TEA_DELTA * TEA_CYCLES) and MASK

        repeat(TEA_CYCLES) {
            v1 = (v1 - ((((v0 shl 4) + k2) xor (v0 + sum) xor ((v0 ushr 5) + k3)))) and MASK
            v0 = (v0 - ((((v1 shl 4) + k0) xor (v1 + sum) xor ((v1 ushr 5) + k1)))) and MASK
            sum = (sum - TEA_DELTA) and MASK
        }

        val out = ByteArray(8)
        writeUInt32BE(out, 0, v0)
        writeUInt32BE(out, 4, v1)
        return out
    }

    /**
     * 自定义 CBC 式 TEA：首块单独解，后续块与前一块密文混合。
     *
     * 解密后布局：`[padding(1)] [skip 2] [payload] [7 个 0]`，padding 取首字节低 3 位。
     */
    fun decryptTencentTea(input: ByteArray, key: ByteArray): ByteArray {
        if (input.size < 16) throw UmException(ErrorCode.KEY_PARSE_FAILED, "TEA 密文太短")
        if (input.size % 8 != 0) throw UmException(ErrorCode.KEY_PARSE_FAILED, "TEA 密文未按块对齐")
        if (key.size != 16) throw UmException(ErrorCode.KEY_PARSE_FAILED, "TEA 密钥长度必须为 16")

        var decrypted = teaDecryptBlock(input.copyOfRange(0, 8), key)
        val padding = decrypted[0].toInt() and 0x07
        val outputLength = input.size - 1 - padding - 2 - 7
        if (outputLength < 0) throw UmException(ErrorCode.KEY_PARSE_FAILED, "TEA padding 非法")

        var previousCipher = ByteArray(8)
        var currentCipher = input.copyOfRange(0, 8)
        var inputOffset = 8
        var decryptedOffset = 1 + padding

        fun decryptNextBlock() {
            if (inputOffset + 8 > input.size) {
                throw UmException(ErrorCode.KEY_PARSE_FAILED, "TEA 密文被截断")
            }
            previousCipher = currentCipher
            currentCipher = input.copyOfRange(inputOffset, inputOffset + 8)
            val mixed = ByteArray(8) { i -> (decrypted[i].toInt() xor currentCipher[i].toInt()).toByte() }
            decrypted = teaDecryptBlock(mixed, key)
            inputOffset += 8
            decryptedOffset = 0
        }

        repeat(2) {
            if (decryptedOffset == 8) decryptNextBlock()
            decryptedOffset++
        }

        val out = ByteArray(outputLength)
        for (i in 0 until outputLength) {
            if (decryptedOffset == 8) decryptNextBlock()
            out[i] = (decrypted[decryptedOffset].toInt() xor previousCipher[decryptedOffset].toInt()).toByte()
            decryptedOffset++
        }

        repeat(7) {
            if (decryptedOffset == 8) decryptNextBlock()
            if ((decrypted[decryptedOffset].toInt() xor previousCipher[decryptedOffset].toInt()) != 0) {
                throw UmException(ErrorCode.KEY_PARSE_FAILED, "TEA 零填充校验失败")
            }
            decryptedOffset++
        }

        return out
    }

    private fun readUInt32BE(data: ByteArray, offset: Int): Long =
        ((data[offset].toLong() and 0xff) shl 24) or
            ((data[offset + 1].toLong() and 0xff) shl 16) or
            ((data[offset + 2].toLong() and 0xff) shl 8) or
            (data[offset + 3].toLong() and 0xff)

    private fun writeUInt32BE(target: ByteArray, offset: Int, value: Long) {
        target[offset] = (value ushr 24).toByte()
        target[offset + 1] = (value ushr 16).toByte()
        target[offset + 2] = (value ushr 8).toByte()
        target[offset + 3] = value.toByte()
    }
}
