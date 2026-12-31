package com.um.decrypt.model

import java.util.UUID

enum class TaskState {
    PENDING,
    RUNNING,
    SUCCESS,
    FAILED,
    CANCELLED,
}

/**
 * 队列中的一条解密任务。
 *
 * `batchId` 把同一批导入的文件归为一组，历史页按批次展示。
 * `overwrite` / `deleteSource` / `outputInSourceDir` 是批次级选项，随任务持久化以保证重跑行为一致。
 */
data class DecryptTask(
    val id: String,
    val uri: String,
    val displayName: String,
    val batchId: String = LEGACY_BATCH_ID,
    val batchCreatedAt: Long = 0L,
    val overwrite: Boolean = false,
    val deleteSource: Boolean = false,
    val outputInSourceDir: Boolean = false,
    val state: TaskState = TaskState.PENDING,
    val errorCode: String? = null,
    val errorMessage: String? = null,
    val outputName: String? = null,
    val outputUri: String? = null,
    val bytesWritten: Long = 0L,
    val durationMs: Long = 0L,
) {
    val isFinished: Boolean
        get() = state == TaskState.SUCCESS || state == TaskState.CANCELLED
}

/** 一次性导入（一次"启动转换器"）形成的批次。 */
data class DecryptBatch(
    val id: String,
    val createdAt: Long,
    val skipped: Int,
    val tasks: List<DecryptTask>,
) {
    val total: Int get() = tasks.size
    val success: Int get() = tasks.count { it.state == TaskState.SUCCESS }
    val failed: Int get() = tasks.count { it.state == TaskState.FAILED }
    val pending: Int get() = tasks.count { it.state == TaskState.PENDING || it.state == TaskState.RUNNING }
}

internal fun newBatchId(): String = UUID.randomUUID().toString()

const val LEGACY_BATCH_ID = "legacy"
