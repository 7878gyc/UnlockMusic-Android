package com.um.decrypt.decrypt

import com.um.decrypt.core.ErrorCode
import com.um.decrypt.core.TaskLog
import com.um.decrypt.core.UmException
import com.um.decrypt.core.readFully
import com.um.decrypt.core.readULongLE
import com.um.decrypt.decrypt.kuwo.KuwoHeader
import com.um.decrypt.keys.KuwoKeyRepository
import com.um.decrypt.model.EncryptedFormat
import java.io.InputStream
import java.io.OutputStream

/**
 * 酷我 `.kwm` 解密器，同时覆盖两个版本（PRD §4.2、M3）：
 *
 * - **v1（旧版）**：免密钥。文件头 0x18 处的 resourceId 参与构造 32 字节掩码。
 * - **v2（至臻/TME）**：需要密钥。ekey 来自 MMKV 的 `sec_ekey#<rid>-<quality>`，
 *   解包后走 QMC2 流密码——与酷狗 v5 同一套密码学。
 *
 * v2 缺密钥时报 `E2005`，不会静默产出噪声。
 */
class KuwoDecryptor(
    private val keyRepository: KuwoKeyRepository,
) : Decryptor {

    override val format: EncryptedFormat = EncryptedFormat.KWM

    override fun sniff(head: ByteArray): Boolean = KuwoHeader.looksLikeKuwo(head)

    override fun decrypt(source: InputStream, sink: OutputStream, onBytes: (Long) -> Unit): Long {
        val headerBytes = source.readFully(KuwoHeader.HEADER_SIZE)
        val header = KuwoHeader.parse(headerBytes)

        return when (header.version) {
            1 -> decryptV1(source, sink, headerBytes, onBytes)
            2 -> decryptV2(source, sink, header, onBytes)
            else -> throw UmException(ErrorCode.UNSUPPORTED_VARIANT, "KWM 版本 ${header.version}")
        }
    }

    private fun decryptV1(
        source: InputStream,
        sink: OutputStream,
        headerBytes: ByteArray,
        onBytes: (Long) -> Unit,
    ): Long {
        val mask = maskFromKey(headerBytes.copyOfRange(0x18, 0x20))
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

    private fun decryptV2(
        source: InputStream,
        sink: OutputStream,
        header: KuwoHeader.Parsed,
        onBytes: (Long) -> Unit,
    ): Long {
        val ekey = keyRepository.ekeyFor(header.resourceId, header.quality)
            ?: throw UmException(
                ErrorCode.KEY_MISMATCH,
                "未找到 rid=${header.resourceId} 音质=${header.quality ?: "?"} 的酷我密钥；" +
                    "至臻格式需要从酷我 MMKV 读取或手动导入",
            )

        TaskLog.add(
            "INFO",
            "-",
            "KWM v2：rid=${header.resourceId} quality=${header.quality ?: "?"} ekey长度=${ekey.length}",
        )

        val candidates = QmcKeyResolver.candidates(ekey)
        val first = ByteArray(BUFFER_SIZE)
        val firstRead = readAtMost(source, first)
        if (firstRead < 16) throw UmException(ErrorCode.CORRUPT_HEADER, "KWM 音频段过短")

        val (candidate, cipher) = QmcKeyResolver.choose(candidates, first.copyOf(firstRead))
            ?: throw UmException(ErrorCode.MAGIC_MISMATCH, "解密后魔数不符（候选密钥均未命中容器）")

        TaskLog.add("INFO", "-", "KWM v2 采用候选：${candidate.name}")

        cipher.apply(first, firstRead, 0)
        sink.write(first, 0, firstRead)
        onBytes(firstRead.toLong())

        val buffer = ByteArray(BUFFER_SIZE)
        var position = firstRead.toLong()
        var total = firstRead.toLong()
        while (true) {
            val n = source.read(buffer)
            if (n < 0) break
            cipher.apply(buffer, n, position)
            sink.write(buffer, 0, n)
            position += n
            total += n
            onBytes(total)
        }
        sink.flush()
        return total
    }

    private fun readAtMost(source: InputStream, buffer: ByteArray): Int {
        var read = 0
        while (read < buffer.size) {
            val n = source.read(buffer, read, buffer.size - read)
            if (n < 0) break
            read += n
        }
        return read
    }

    companion object {
        private const val BUFFER_SIZE = 64 * 1024

        /** 32 字节固定前缀密钥。 */
        internal const val PRE_DEFINED_KEY = "MoOtOiTvINGwd2E6n0E1i7L5t2IoOoNk"

        /**
         * 由 8 字节文件 key 生成 32 字节掩码（v1）。
         *
         * 小端 uint64 → 十进制字符串 → 循环填充到 32 字符 → 与固定密钥逐字符异或。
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
