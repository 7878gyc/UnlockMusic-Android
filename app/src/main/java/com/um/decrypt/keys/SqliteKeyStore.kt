package com.um.decrypt.keys

import com.um.decrypt.core.TaskLog

/**
 * SQLite 密钥库（PRD §5.6；`audio_file_ekey_table` 来自 QQ 音乐 player_process_db，供 M4 使用）。
 *
 * 与酷狗/酷我密钥仓库保持一致：默认仅内存、可选 Keystore 加密落盘、重复导入按 [KeyMapMerge] 合并。
 */
class SqliteKeyStore(
    private val allowKeyDiskCache: () -> Boolean,
    private val importer: SqliteKeyImporter,
    private val vault: KeyVault? = null,
) {

    private var cached: Map<String, String>? = null

    fun cachedCount(): Int = cached?.size ?: 0

    fun keys(): Map<String, String> {
        cached?.let { return it }
        if (!allowKeyDiskCache()) return emptyMap()
        val loaded = runCatching { vault?.load() }.getOrNull()?.takeIf { it.isNotEmpty() } ?: return emptyMap()
        cached = loaded
        TaskLog.add("INFO", "-", "从加密磁盘缓存加载 ${loaded.size} 条 SQLite 密钥")
        return loaded
    }

    fun import(source: KeyImportSource): Int {
        val fresh = importer.import(source)
        val (merged, result) = KeyMapMerge.merge(cached, fresh)
        cached = merged
        if (allowKeyDiskCache()) {
            runCatching { vault?.save(merged) }
        }
        TaskLog.add("INFO", "-", "SQLite 密钥：${result.describe()}")
        return fresh.size
    }

    /** 按完整路径或文件名匹配 ekey（供 M4 QQ 解密器使用）。 */
    fun ekeyFor(filePathOrName: String): String? {
        val map = keys()
        map[filePathOrName]?.let { return it }
        val name = filePathOrName.substringAfterLast('/')
        return map.entries.firstOrNull { it.key.substringAfterLast('/') == name }?.value
    }

    fun clearCache() {
        cached = null
        runCatching { vault?.clear() }
    }
}
