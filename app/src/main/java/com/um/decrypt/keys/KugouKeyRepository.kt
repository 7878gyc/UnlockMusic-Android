package com.um.decrypt.keys

import com.um.decrypt.core.ErrorCode
import com.um.decrypt.core.SettingsStore
import com.um.decrypt.core.TaskLog
import com.um.decrypt.core.UmException

/**
 * 酷狗密钥仓库（PRD §5.6）。
 *
 * 获取顺序：内存缓存 → 加密落盘（若开启）→ root 读取 → 失败报错。
 *
 * 重复读取采用**先比对再覆盖**（[KeyMapMerge]）：新条目覆盖同名旧条目、旧表独有条目保留，
 * 这样客户端新下载的歌曲能补进来，而暂时读不到的旧密钥也不会丢。
 *
 * 任何路径都**只读**：root 只执行 `cat`，读到的字节只存在于内存中，不落盘（除非显式开启加密缓存）。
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
     * 取密钥表，必要时读取一次。失败时抛 [UmException]。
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

        val fresh = readFromRoot()
            ?: throw UmException(
                ErrorCode.KEY_PATH_MISSING,
                missingMessage(),
            )

        applyMerged(fresh.first, fresh.second)
        return cached ?: emptyMap()
    }

    /**
     * 强制重新读取并合并，供"尝试读取"按钮使用。
     *
     * 与 [keys] 的区别：永远重新读源，不吃内存缓存。
     */
    fun refresh(): KeyMergeResult {
        val fresh = readFromRoot()
            ?: throw UmException(ErrorCode.KEY_PATH_MISSING, missingMessage())
        return applyMerged(fresh.first, fresh.second)
    }

    /** 单曲查 key；未命中时自动刷新一次（客户端刚下的歌会出现在新表里）。 */
    fun keyFor(keyId: String): String? {
        val map = keys()
        map[keyId]?.let { return it }

        TaskLog.add("INFO", "-", "密钥表中没有 keyId=${keyId.take(8)}…，尝试重新读取")
        runCatching { refresh() }
        return cached?.get(keyId)
    }

    /** 手动导入 MMKV 字节；返回本次导入的条目数（与已有表合并）。 */
    fun importMmkv(bytes: ByteArray, label: String): Int {
        val map = parseOrNull(bytes)
            ?: throw UmException(ErrorCode.KEY_PARSE_FAILED, "MMKV 解析失败")
        if (map.isEmpty()) throw UmException(ErrorCode.KEY_PARSE_FAILED, "MMKV 中没有可用密钥")
        applyMerged(map, "手动导入 · $label")
        TaskLog.add("INFO", "-", "手动导入 ${map.size} 条酷狗密钥（$label）")
        return map.size
    }

    fun clearCache() {
        cached = null
        source = null
        runCatching { vault?.clear() }
    }

    private fun applyMerged(fresh: Map<String, String>, label: String): KeyMergeResult {
        val (merged, result) = KeyMapMerge.merge(cached, fresh)
        cached = merged
        source = label
        if (settings.allowKeyDiskCache) {
            runCatching { vault?.save(merged) }
        }
        TaskLog.add("INFO", "-", "酷狗密钥：${result.describe()}（$label）")
        return result
    }

    private fun readFromRoot(): Pair<Map<String, String>, String>? {
        val locked = KugouClient.fromSetting(settings.kugouClient)
        val candidates = locked?.let { listOf(it) } ?: KugouClient.AUTO_ORDER

        for (variant in candidates) {
            val result = rootReader.read(variant) ?: continue
            val map = parseOrNull(result.bytes) ?: continue
            if (map.isEmpty()) continue
            return map to "root 读取 · ${variant.name}"
        }
        return null
    }

    private fun missingMessage(): String {
        val locked = KugouClient.fromSetting(settings.kugouClient)
        return if (locked != null) {
            "未读到 ${locked.name} 的密钥文件；请确认该版本已安装并下载过歌曲"
        } else {
            "未读到任何酷狗密钥；请确认已授权 root 并安装酷狗（标准版或概念版）"
        }
    }

    private fun parseOrNull(bytes: ByteArray): Map<String, String>? = runCatching {
        MmkvParser(bytes).readStringPairs().toMap()
    }.getOrNull()
}
