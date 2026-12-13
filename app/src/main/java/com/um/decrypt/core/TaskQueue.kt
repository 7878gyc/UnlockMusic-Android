package com.um.decrypt.core

import android.net.Uri
import com.um.decrypt.model.DecryptTask
import com.um.decrypt.model.TaskState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * 串行任务队列（PRD §5.3）。
 *
 * - 并发固定 1
 * - 单任务失败不阻塞后续
 * - 每次状态变化立即持久化
 * - 进程被杀后重启只恢复清单，需用户点"继续"，不自动续跑
 */
class TaskQueue(
    private val store: TaskStore,
    private val engine: DecryptEngine,
    private val scope: CoroutineScope,
) {

    private val _tasks = MutableStateFlow(store.load())
    val tasks: StateFlow<List<DecryptTask>> = _tasks.asStateFlow()

    private val _running = MutableStateFlow(false)
    val running: StateFlow<Boolean> = _running.asStateFlow()

    private var job: Job? = null

    fun add(newTasks: List<DecryptTask>) {
        _tasks.value = _tasks.value + newTasks
        persist()
    }

    fun retryFailed() {
        _tasks.value = _tasks.value.map {
            if (it.state == TaskState.FAILED) {
                it.copy(state = TaskState.PENDING, errorCode = null, errorMessage = null)
            } else {
                it
            }
        }
        persist()
    }

    fun clearFinished() {
        _tasks.value = _tasks.value.filterNot { it.isFinished }
        persist()
    }

    /** 只清失败项；失败任务通常需要重新导入（授权已失效），留着只会污染队列。 */
    fun clearFailed() {
        _tasks.value = _tasks.value.filterNot { it.state == TaskState.FAILED }
        persist()
    }

    fun removeAll() {
        _tasks.value = emptyList()
        persist()
    }

    /** 从第一个未完成任务开始串行处理。重复调用无副作用。 */
    fun resume(treeUri: Uri) {
        if (job?.isActive == true) return
        job = scope.launch {
            _running.value = true
            try {
                while (true) {
                    val next = _tasks.value.firstOrNull {
                        it.state == TaskState.PENDING || it.state == TaskState.RUNNING
                    } ?: break
                    update(next.id) { it.copy(state = TaskState.RUNNING) }
                    TaskLog.add("INFO", "-", "开始处理 ${next.displayName}")
                    val result = engine.process(next, treeUri) { }
                    if (result.state == TaskState.SUCCESS) {
                        TaskLog.add(
                            "INFO",
                            "-",
                            "${result.displayName} -> ${result.outputName} (${result.durationMs}ms)",
                        )
                    } else {
                        TaskLog.add(
                            "ERROR",
                            result.errorCode.orEmpty(),
                            "${result.displayName}: ${result.errorMessage.orEmpty()}",
                        )
                    }
                    update(next.id) { result }
                }
            } finally {
                _running.value = false
            }
        }
    }

    fun cancel() {
        job?.cancel()
        job = null
        _running.value = false
    }

    private fun update(id: String, transform: (DecryptTask) -> DecryptTask) {
        _tasks.value = _tasks.value.map { if (it.id == id) transform(it) else it }
        persist()
    }

    private fun persist() {
        store.save(_tasks.value)
    }
}
