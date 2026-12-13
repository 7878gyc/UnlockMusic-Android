package com.um.decrypt.keys

/** 密钥表合并结果，用于把"读取 N 条"换成可核对的三元组。 */
data class KeyMergeResult(
    val added: Int,
    val overwritten: Int,
    val total: Int,
) {
    fun describe(): String = when {
        added == 0 && overwritten == 0 -> "无变化，共 $total 条"
        overwritten == 0 -> "新增 $added 条，共 $total 条"
        added == 0 -> "更新 $overwritten 条，共 $total 条"
        else -> "新增 $added 条、更新 $overwritten 条，共 $total 条"
    }
}

/**
 * 密钥表合并策略：**先比对再覆盖**。
 *
 * 新读到的一侧优先（同 key 覆盖），旧表里新读不到的条目保留——
 * 这样"客户端更新后旧条目暂时读不到"也不会导致已有密钥丢失。
 */
object KeyMapMerge {

    fun merge(old: Map<String, String>?, incoming: Map<String, String>): Pair<Map<String, String>, KeyMergeResult> {
        val base = old ?: emptyMap()
        var added = 0
        var overwritten = 0
        val merged = LinkedHashMap<String, String>(base.size + incoming.size)

        for ((key, value) in base) {
            merged[key] = value
        }
        for ((key, value) in incoming) {
            val previous = merged[key]
            if (previous == null) {
                added++
            } else if (previous != value) {
                overwritten++
            }
            merged[key] = value
        }

        return merged to KeyMergeResult(added, overwritten, merged.size)
    }
}
