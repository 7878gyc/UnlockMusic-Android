package com.um.decrypt.decrypt

import com.um.decrypt.core.ErrorCode
import com.um.decrypt.core.UmException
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
 * 文件头里的 `keyId` 去酷狗 MMKV 密钥表里查 ekey，解包成 16 字节 key，
 * 再用 QMC2 流密码解密音频段。
 *
 * 与 `.kgm` 等旧格式的区别：这里**必须有密钥**，否则报 E2005。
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
                "该歌曲在本机密钥表中没有 ekey（keyId=${header.keyId}）；请确认是在当前客户端下载过",
            )

        val v1Key = EkeyUnwrapper.unwrap(ekey)
        val cipher = Qmc2Cipher.make(v1Key)

        val buffer = ByteArray(BUFFER_SIZE)
        var position = 0L
        var total = 0L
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

    private fun readPrefix(source: InputStream): ByteArray {
        val buffer = ByteArray(KggHeader.PREFIX_SIZE)
        var read = 0
        while (read < buffer.size) {
            val n = source.read(buffer, read, buffer.size - read)
            if (n < 0) break
            read += n
        }
        if (read < 0x48) throw UmException(ErrorCode.CORRUPT_HEADER, "KGG 文件过小")
        return buffer.copyOf(read)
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
