package com.um.decrypt.keys

import com.um.decrypt.core.ErrorCode
import com.um.decrypt.core.SettingsStore
import com.um.decrypt.core.TaskLog
import com.um.decrypt.core.UmException

/**
 * 酷我至臻（KWM v2）密钥仓库。
 *
 * MMKV 文件：`/data/data/cn.kuwo.player/files/mmkv/cn.kuwo.player.mmkv.defaultconfig`
 * 条目形如 `sec_ekey#<rid>-<quality>` → ekey。
 *
 * 与酷狗一样：只读源文件、默认仅内存、可选 Keystore 加密落盘、重复读取按 [KeyMapMerge] 合并。
 */
class KuwoKeyRepository(
    private val settings: SettingsStore,
    private val rootReader: RootKeyReader = RootKeyReader(),
    private val vault: KeyVault? = null,
) {

    private var cached: Map<String, String>? = null
    private var source: String? = null

    fun cachedCount(): Int = cached?.size ?: 0

    fun sourceLabel(): String? = source

    fun keys(): Map<String, String> {
        cached?.let { return it }

        if (settings.allowKeyDiskCache) {
            vault?.load()?.takeIf { it.isNotEmpty() }?.let {
                cached = it
                source = "磁盘缓存（Keystore 加密）"
                TaskLog.add("INFO", "-", "从加密磁盘缓存加载 ${it.size} 条酷我密钥")
                return it
            }
        }

        val fresh = readFromRoot()
        applyMerged(fresh.first, fresh.second)
        return cached ?: emptyMap()
    }

    fun refresh(): KeyMergeResult {
        val fresh = readFromRoot()
        return applyMerged(fresh.first, fresh.second)
    }

    /** 按 rid + 音质匹配；未命中时自动刷新一次。 */
    fun ekeyFor(resourceId: Long, quality: String?): String? {
        val map = keys()
        findKey(map, resourceId, quality)?.let { return it }

        TaskLog.add("INFO", "-", "密钥表中没有 rid=$resourceId，尝试重新读取")
        runCatching { refresh() }
        return findKey(cached ?: emptyMap(), resourceId, quality)
    }

    fun importMmkv(bytes: ByteArray, label: String): Int {
        val map = runCatching { MmkvParser(bytes).readStringPairs().toMap() }
            .getOrElse { throw UmException(ErrorCode.KEY_PARSE_FAILED, "MMKV 解析失败", it) }
        if (map.isEmpty()) throw UmException(ErrorCode.KEY_PARSE_FAILED, "MMKV 中没有可用密钥")
        applyMerged(map, "手动导入 · $label")
        TaskLog.add("INFO", "-", "手动导入 ${map.size} 条酷我密钥（$label）")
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
        TaskLog.add("INFO", "-", "酷我密钥：${result.describe()}（$label）")
        return result
    }

    private fun readFromRoot(): Pair<Map<String, String>, String> {
        val probeFailure = rootReader.probeDetailed()
        if (probeFailure != null) {
            throw UmException(
                ErrorCode.ROOT_DENIED,
                "未获得 root 授权（su -M 不可用，${probeFailure.name}）；请授权 KernelSU 或手动导入 MMKV",
            )
        }

        return when (val outcome = rootReader.readDetailed(MMKV_PATH, MIRROR_MMKV_PATH, "酷我")) {
            is RootReadOutcome.Ok -> {
                val map = runCatching { MmkvParser(outcome.result.bytes).readStringPairs().toMap() }
                    .getOrElse { throw UmException(ErrorCode.KEY_PARSE_FAILED, "酷我 MMKV 解析失败", it) }
                if (map.isEmpty()) {
                    throw UmException(ErrorCode.KEY_UNREADABLE, "酷我密钥文件为空或不可读")
                }
                map to "root 读取 · ${outcome.result.method}"
            }
            is RootReadOutcome.Err -> throw when (outcome.reason) {
                RootFailureReason.UNREADABLE, RootFailureReason.TIMEOUT ->
                    UmException(ErrorCode.KEY_UNREADABLE, "酷我密钥文件不可读（SELinux/权限或超时）：${outcome.detail}")
                else -> UmException(
                    ErrorCode.KEY_PATH_MISSING,
                    "未读到酷我密钥文件（$MMKV_PATH）；请确认已安装酷我并下载过至臻音质，或手动导入 MMKV；${outcome.detail}",
                )
            }
        }
    }

    companion object {
        /** 纯匹配逻辑：先精确 rid+quality，再退化为 rid 前缀。 */
        internal fun findKey(map: Map<String, String>, resourceId: Long, quality: String?): String? {
            if (quality != null) {
                map["sec_ekey#$resourceId-$quality"]?.let { return it }
            }
            val prefix = "sec_ekey#$resourceId-"
            return map.entries.firstOrNull { it.key.startsWith(prefix) }?.value
        }

        private const val PACKAGE = "cn.kuwo.player"
        const val MMKV_PATH = "/data/data/$PACKAGE/files/mmkv/$PACKAGE.mmkv.defaultconfig"
        const val MIRROR_MMKV_PATH = "/data_mirror/data_ce/null/0/$PACKAGE/files/mmkv/$PACKAGE.mmkv.defaultconfig"
    }
}
