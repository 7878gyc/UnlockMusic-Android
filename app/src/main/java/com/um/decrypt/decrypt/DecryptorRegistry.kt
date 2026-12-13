package com.um.decrypt.decrypt

/**
 * 解密器注册表。新增格式在这里加一行即可，核心 UI 不需要改动。
 *
 * 需要注入密钥仓库的解密器（KGG / KWM v2）由 AppContainer 作为 extra 传入。
 */
class DecryptorRegistry(extra: List<Decryptor> = emptyList()) {

    private val decryptors: List<Decryptor> = extra + listOf(
        NcmDecryptor(),
        KgmDecryptor(vpr = false),
        KgmDecryptor(vpr = true),
    )

    /** 按文件头找解密器；返回 null 表示格式不受支持。 */
    fun find(head: ByteArray): Decryptor? = decryptors.firstOrNull { it.sniff(head) }

    /** 当前注册的全部解密器（用于设置页展示能力）。 */
    fun all(): List<Decryptor> = decryptors
}
