package com.um.decrypt.model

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
 * 只保存可持久化的最小字段：URI 字符串、显示名、状态、错误码、输出名。
 */
data class DecryptTask(
    val id: String,
    val uri: String,
    val displayName: String,
    val state: TaskState = TaskState.PENDING,
    val errorCode: String? = null,
    val errorMessage: String? = null,
    val outputName: String? = null,
    val bytesWritten: Long = 0L,
    val durationMs: Long = 0L,
) {
    val isFinished: Boolean
        get() = state == TaskState.SUCCESS || state == TaskState.CANCELLED
}
