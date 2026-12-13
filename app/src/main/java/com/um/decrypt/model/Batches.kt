package com.um.decrypt.model

/** 批次元信息：一次"启动转换器"产生的导入。 */
data class BatchMeta(
    val id: String,
    val createdAt: Long,
    val skipped: Int,
)

/** 把任务按批次聚合，历史页按创建时间倒序展示。 */
fun buildBatches(tasks: List<DecryptTask>, metas: List<BatchMeta>): List<DecryptBatch> {
    val metaById = metas.associateBy { it.id }
    val grouped = tasks.groupBy { it.batchId }

    val ids = LinkedHashSet<String>()
    ids.addAll(metas.map { it.id })
    ids.addAll(grouped.keys)

    return ids.mapNotNull { id ->
        val items = grouped[id].orEmpty()
        val meta = metaById[id]
        if (items.isEmpty() && meta == null) return@mapNotNull null
        val createdAt = meta?.createdAt
            ?: items.firstOrNull()?.batchCreatedAt
            ?: 0L
        DecryptBatch(
            id = id,
            createdAt = createdAt,
            skipped = meta?.skipped ?: 0,
            tasks = items.sortedBy { it.displayName },
        )
    }.sortedByDescending { it.createdAt }
}
