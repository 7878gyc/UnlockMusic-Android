package com.um.decrypt.decrypt

import com.um.decrypt.core.ErrorCode
import com.um.decrypt.core.TaskLog
import com.um.decrypt.core.UmException
import com.um.decrypt.core.readFully
import com.um.decrypt.core.toHexString
import com.um.decrypt.decrypt.kgg.EkeyUnwrapper
import com.um.decrypt.decrypt.kgg.KggHeader
import com.um.decrypt.decrypt.kgg.Qmc2Cipher
import com.um.decrypt.keys.KugouKeyRepository
import com.um.decrypt.model.EncryptedFormat
import java.io.InputStream
import java.io.OutputStream

/**
 * 酷狗 `.kgg` / `.kgg.flac` 解密器（M2）。
 *
 * 文件头里的 `keyId` 去酷狗 MMKV 密钥表里查 ekey，解出 QMC2 密钥后流式解密。
 *
 * 密钥有两种解释方式，因为服务端下发的 ekey 与桌面端数据库里的可能不同：
 * 1. **unwrap**：base64 → （可选 V2 前缀 + 双轮 TEA）→ V1 派生（标准形态）
 * 2. **raw**：base64 直接就是最终密钥（概念版可能如此）
 *
 * 因为格式会漂移，这里用「解密后首 16 字节是否命中已知容器魔数」来判定，
 * 命中哪个用哪个；两个都不命中才报 E3002，并把两种候选的头部摘要写进日志。
 */
class KugouKggDecryptor(
    private val keyRepository: KugouKeyRepository,
) : Decryptor {

    override val format: EncryptedFormat = EncryptedFormat.KGG

    override fun sniff(head: ByteArray): Boolean =
        head.size >= KggHeader.MAGIC.size &&
            KggHeader.MAGIC.contentEquals(head.copyOfRange(0, KggHeader.MAGIC.size))

    override fun decrypt(source: InputStream, sink: OutputStream, onBytes: (Long) -> Unit): Long {
        val prefix = readPrefix(source)
        val header = KggHeader.parse(prefix)

        var consumed = prefix.size.toLong()
        if (header.headerLength < consumed) throw UmException(ErrorCode.CORRUPT_HEADER)
        skipFully(source, header.headerLength - consumed)
        consumed = header.headerLength

        val keys = keyRepository.keys()
        val ekey = keys[header.keyId]
            ?: throw UmException(
                ErrorCode.KEY_MISMATCH,
                "该歌曲在本机密钥表中没有 ekey（keyId=${header.keyId.take(8)}…）",
            )

        TaskLog.add(
            "INFO",
            "-",
            "KGG 头：headerLength=${header.headerLength} keyId=${header.keyId.take(8)}… " +
                "密钥表=${keys.size} 条 ekey长度=${ekey.length}",
        )

        val candidates = buildCandidates(ekey)

        val first = ByteArray(BUFFER_SIZE)
        val firstRead = readAtMost(source, first)
        if (firstRead < 16) throw UmException(ErrorCode.CORRUPT_HEADER, "KGG 音频段过短")

        var chosen: Pair<String, Qmc2Cipher>? = null
        val diagnostics = StringBuilder()
        for ((name, key) in candidates) {
            val cipher = runCatching { Qmc2Cipher.make(key) }.getOrNull() ?: continue
            val probe = first.copyOf(firstRead)
            cipher.apply(probe, firstRead, 0)
            val ext = AudioSniff.extensionOf(probe.copyOfRange(0, minOf(16, probe.size)))
            diagnostics.append("$name(len=${key.size})→${ext ?: "未识别"} ")
            if (ext != null && chosen == null) {
                chosen = name to cipher
            }
        }

        TaskLog.add("INFO", "-", "KGG 候选密钥：${diagnostics.toString().trim()}")

        val (name, cipher) = chosen
            ?: throw UmException(
                ErrorCode.MAGIC_MISMATCH,
                "解密后魔数不符（候选密钥均未命中容器）",
            )

        TaskLog.add("INFO", "-", "KGG 采用候选：$name")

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

    private fun buildCandidates(ekey: String): List<Pair<String, ByteArray>> {
        val result = ArrayList<Pair<String, ByteArray>>(2)
        runCatching { EkeyUnwrapper.unwrap(ekey) }
            .onSuccess { result.add("unwrap" to it) }
            .onFailure { TaskLog.add("WARN", "E2004", "unwrap 失败：${it.message}") }
        runCatching { EkeyUnwrapper.decodeRaw(ekey) }
            .onSuccess { result.add("raw-base64" to it) }
            .onFailure { TaskLog.add("WARN", "E2004", "raw base64 失败：${it.message}") }
        return result
    }

    private fun readPrefix(source: InputStream): ByteArray {
        val buffer = ByteArray(KggHeader.PREFIX_SIZE)
        val read = readAtMost(source, buffer)
        if (read < 0x48) throw UmException(ErrorCode.CORRUPT_HEADER, "KGG 文件过小")
        return buffer.copyOf(read)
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

    private fun skipFully(source: InputStream, count: Long) {
        var remaining = count
        while (remaining > 0) {
            val skipped = source.skip(remaining)
            if (skipped > 0) {
                remaining -= skipped
                continue
            }
            if (source.read() < 0) throw UmException(ErrorCode.CORRUPT_HEADER, "KGG 音频段缺失")
            remaining--
        }
    }

    private companion object {
        const val BUFFER_SIZE = 64 * 1024
    }
}
