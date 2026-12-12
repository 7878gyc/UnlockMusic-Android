package com.um.decrypt.decrypt

import com.um.decrypt.model.EncryptedFormat
import java.io.InputStream
import java.io.OutputStream

/**
 * 解密器契约。实现必须流式处理：内存占用不得随文件大小增长。
 *
 * 新增格式只需实现本接口并在 [DecryptorRegistry] 注册，不修改核心 UI。
 */
interface Decryptor {

    val format: EncryptedFormat

    /** 用文件头判断是否由本解密器处理。 */
    fun sniff(head: ByteArray): Boolean

    /**
     * 解密 [source] 并写入 [sink]。
     *
     * @param onBytes 已写出的字节数回调，用于进度显示
     * @return 写出的总字节数
     */
    fun decrypt(
        source: InputStream,
        sink: OutputStream,
        onBytes: (Long) -> Unit = {},
    ): Long
}
