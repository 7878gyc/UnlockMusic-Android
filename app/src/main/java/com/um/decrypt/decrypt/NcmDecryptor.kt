package com.um.decrypt.decrypt

import com.um.decrypt.core.ErrorCode
import com.um.decrypt.core.UmException
import com.um.decrypt.core.hexToBytes
import com.um.decrypt.core.readFully
import com.um.decrypt.core.readUInt32LE
import com.um.decrypt.core.skipFully
import com.um.decrypt.model.EncryptedFormat
import java.io.InputStream
import java.io.OutputStream
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

/**
 * 网易云 .ncm 解密器。
 *
 * 移植自 unlock-music（MIT）的 NCM 实现，见仓库根目录 NOTICE。
 *
 * 文件布局：
 * ```
 *   0x00..0x08  magic "CTENFDAM"
 *   0x08..0x0A  gap
 *   0x0A..0x0E  uint32 keyLen
 *             key 密文（每字节 ^0x64），AES-128-ECB 解出后去掉 17 字节前缀
 *             uint32 metaLen（跳过；M1 不写标签）
 *             crc(4) + 1 + imageSize(4) + image + 4
 *             音频区
 * ```
 */
class NcmDecryptor : Decryptor {

    override val format: EncryptedFormat = EncryptedFormat.NCM

    override fun sniff(head: ByteArray): Boolean =
        head.size >= MAGIC.size && MAGIC.contentEquals(head.copyOfRange(0, MAGIC.size))

    override fun decrypt(source: InputStream, sink: OutputStream, onBytes: (Long) -> Unit): Long {
        val magic = source.readFully(MAGIC.size)
        if (!MAGIC.contentEquals(magic)) throw UmException(ErrorCode.HEADER_CHECK_FAILED)

        source.skipFully(2)

        val keyLen = source.readFully(4).readUInt32LE(0)
        if (keyLen <= 0L || keyLen > MAX_KEY_LEN) throw UmException(ErrorCode.CORRUPT_HEADER)
        val cipherKey = source.readFully(keyLen.toInt())
        for (i in cipherKey.indices) {
            cipherKey[i] = (cipherKey[i].toInt() xor 0x64).toByte()
        }

        val plainKey = try {
            aesEcbDecrypt(cipherKey, CORE_KEY)
        } catch (t: Throwable) {
            throw UmException(ErrorCode.KEY_PARSE_FAILED, cause = t)
        }
        if (plainKey.size <= KEY_PREFIX.size) throw UmException(ErrorCode.KEY_PARSE_FAILED)
        val key = plainKey.copyOfRange(KEY_PREFIX.size, plainKey.size)
        val keyBox = buildKeyBox(key)

        val metaLen = source.readFully(4).readUInt32LE(0)
        if (metaLen < 0L || metaLen > MAX_META_LEN) throw UmException(ErrorCode.CORRUPT_HEADER)
        source.skipFully(metaLen)

        val tail = source.readFully(9)
        val imageSize = tail.readUInt32LE(5)
        if (imageSize < 0L || imageSize > MAX_IMAGE_LEN) throw UmException(ErrorCode.CORRUPT_HEADER)
        source.skipFully(imageSize)
        source.skipFully(4)

        val buffer = ByteArray(BUFFER_SIZE)
        var position = 0L
        var total = 0L
        while (true) {
            val n = source.read(buffer)
            if (n < 0) break
            for (i in 0 until n) {
                val mask = keyBox[(position + i).toInt() and 0xff].toInt() and 0xff
                buffer[i] = (buffer[i].toInt() xor mask).toByte()
            }
            sink.write(buffer, 0, n)
            position += n
            total += n
            onBytes(total)
        }
        sink.flush()
        return total
    }

    private fun aesEcbDecrypt(data: ByteArray, key: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/ECB/PKCS5Padding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"))
        return cipher.doFinal(data)
    }

    companion object {
        private val MAGIC = byteArrayOf(0x43, 0x54, 0x45, 0x4E, 0x46, 0x44, 0x41, 0x4D)
        private val CORE_KEY = hexToBytes("687a4852416d736f356b496e62617857")
        private val KEY_PREFIX = "neteasecloudmusic".toByteArray(Charsets.UTF_8)
        private const val MAX_KEY_LEN = 64L * 1024
        private const val MAX_META_LEN = 4L * 1024 * 1024
        private const val MAX_IMAGE_LEN = 32L * 1024 * 1024
        private const val BUFFER_SIZE = 64 * 1024

        /**
         * 构造 RC4 变体的掩码表。
         *
         * 前 256 步是标准 KSA，随后把 256 个位置预计算成"下一次异或要用的字节"，
         * 因此音频区可以直接按 `keyBox[pos % 256]` 取掩码。
         */
        internal fun buildKeyBox(key: ByteArray): ByteArray {
            require(key.isNotEmpty()) { "key must not be empty" }
            val box = IntArray(256) { it }
            var j = 0
            for (i in 0 until 256) {
                j = (box[i] + j + (key[i % key.size].toInt() and 0xff)) and 0xff
                val t = box[i]
                box[i] = box[j]
                box[j] = t
            }
            val out = ByteArray(256)
            for (i in 0 until 256) {
                val i1 = (i + 1) and 0xff
                val si = box[i1]
                val sj = box[(i1 + si) and 0xff]
                out[i] = box[(si + sj) and 0xff].toByte()
            }
            return out
        }
    }
}
