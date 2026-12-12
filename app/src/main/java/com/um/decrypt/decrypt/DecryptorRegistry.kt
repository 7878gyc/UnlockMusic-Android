package com.um.decrypt.decrypt

/**
 * 解密器注册表。新增格式在这里加一行即可，核心 UI 不需要改动。
 *
 * M2 起 [KugouKggDecryptor] 需要注入密钥仓库，所以注册表由 AppContainer 构造。
 */
class DecryptorRegistry(extra: List<Decryptor> = emptyList()) {

    private val decryptors: List<Decryptor> = listOf(
        NcmDecryptor(),
        KgmDecryptor(vpr = false),
        KgmDecryptor(vpr = true),
        KwmDecryptor(),
    ) + extra

    /** 按文件头找解密器；返回 null 表示格式不受支持。 */
    fun find(head: ByteArray): Decryptor? = decryptors.firstOrNull { it.sniff(head) }

    /** 当前注册的全部解密器（用于设置页展示能力）。 */
    fun all(): List<Decryptor> = decryptors
}
