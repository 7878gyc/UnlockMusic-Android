package com.um.decrypt.keys

import com.um.decrypt.core.ErrorCode
import com.um.decrypt.core.SettingsStore
import com.um.decrypt.core.TaskLog
import com.um.decrypt.core.UmException

/**
 * 酷狗密钥仓库（PRD §5.6）。
 *
 * 获取顺序：内存缓存 → 加密落盘（若开启）→ root 读取 → 失败报错。
 * 手动导入的 MMKV 也写进同一份内存缓存。
 *
 * 任何路径都**只读**：root 只执行 `cat`，导入的原始文件只复制到应用缓存后解析，
 * 从不修改或删除源文件。
 */
class KugouKeyRepository(
    private val settings: SettingsStore,
    private val rootReader: RootKeyReader = RootKeyReader(),
    private val vault: KeyVault? = null,
) {

    private var cached: Map<String, String>? = null
    private var source: String? = null

    fun cachedCount(): Int = cached?.size ?: 0

    fun sourceLabel(): String? = source

    fun cachedKeys(): Map<String, String>? = cached

    /**
     * 取密钥表。失败时抛 [UmException]，错误码对应 PRD 附录 B。
     */
    fun keys(): Map<String, String> {
        cached?.let { return it }

        if (settings.allowKeyDiskCache) {
            vault?.load()?.takeIf { it.isNotEmpty() }?.let {
                cached = it
                source = "磁盘缓存（Keystore 加密）"
                TaskLog.add("INFO", "-", "从加密磁盘缓存加载 ${it.size} 条酷狗密钥")
                return it
            }
        }

        val locked = KugouClient.fromSetting(settings.kugouClient)
        val candidates = locked?.let { listOf(it) } ?: KugouClient.AUTO_ORDER

        for (variant in candidates) {
            val result = rootReader.read(variant) ?: continue
            val map = parseOrNull(result.bytes) ?: continue
            if (map.isEmpty()) continue
            cached = map
            source = "root 读取 · ${variant.name}"
            if (settings.allowKeyDiskCache) {
                runCatching { vault?.save(map) }
            }
            return map
        }

        if (locked != null) {
            throw UmException(
                ErrorCode.KEY_PATH_MISSING,
                "未读到 ${locked.name} 的密钥文件；请确认该版本已安装并下载过歌曲",
            )
        }
        throw UmException(
            ErrorCode.KEY_PATH_MISSING,
            "未读到任何酷狗密钥；请确认已授权 root 并安装酷狗（标准版或概念版）",
        )
    }

    /** 手动导入 MMKV 字节；返回解析到的条目数。 */
    fun importMmkv(bytes: ByteArray, label: String): Int {
        val map = parseOrNull(bytes)
            ?: throw UmException(ErrorCode.KEY_PARSE_FAILED, "MMKV 解析失败")
        if (map.isEmpty()) throw UmException(ErrorCode.KEY_PARSE_FAILED, "MMKV 中没有可用密钥")
        cached = map
        source = "手动导入 · $label"
        if (settings.allowKeyDiskCache) {
            runCatching { vault?.save(map) }
        }
        TaskLog.add("INFO", "-", "手动导入 ${map.size} 条酷狗密钥（$label）")
        return map.size
    }

    fun clearCache() {
        cached = null
        source = null
        runCatching { vault?.clear() }
    }

    private fun parseOrNull(bytes: ByteArray): Map<String, String>? = runCatching {
        MmkvParser(bytes).readStringPairs().toMap()
    }.getOrNull()
}
