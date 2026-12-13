package com.um.decrypt.core

import android.net.Uri
import com.um.decrypt.model.BatchMeta
import com.um.decrypt.model.DecryptTask
import com.um.decrypt.model.TaskState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 串行任务队列（PRD §5.3）。
 *
 * - 并发固定 1
 * - 单任务失败不阻塞后续
 * - 每次状态变化立即持久化（任务 + 批次元信息）
 * - 进程被杀后重启只恢复清单，需用户再次启动，不自动续跑
 */
class TaskQueue(
    private val store: TaskStore,
    private val engine: DecryptEngine,
    private val scope: CoroutineScope,
) {

    private val initial = store.load()

    private val _tasks = MutableStateFlow(initial.tasks)
    val tasks: StateFlow<List<DecryptTask>> = _tasks.asStateFlow()

    private val _batches = MutableStateFlow(initial.batches)
    val batches: StateFlow<List<BatchMeta>> = _batches.asStateFlow()

    private val _running = MutableStateFlow(false)
    val running: StateFlow<Boolean> = _running.asStateFlow()

    private var job: Job? = null
    private val claimMutex = Mutex()
    private val claimedIds = mutableSetOf<String>()

    /** 新增一个批次（一次"启动转换器"）。 */
    fun addBatch(meta: BatchMeta, newTasks: List<DecryptTask>) {
        _batches.value = _batches.value + meta
        _tasks.value = _tasks.value + newTasks
        persist()
    }

    fun removeAll() {
        _tasks.value = emptyList()
        _batches.value = emptyList()
        persist()
    }

    /**
     * 从第一个未完成任务开始处理。
     *
     * @param concurrency 同时解密的任务数（1..3）；重复调用无副作用
     */
    fun resume(treeUri: Uri, concurrency: Int = 1) {
        if (job?.isActive == true) return
        val workers = concurrency.coerceIn(1, MAX_CONCURRENCY)
        claimedIds.clear()

        job = scope.launch {
            _running.value = true
            try {
                coroutineScope {
                    repeat(workers) {
                        launch { workerLoop(treeUri) }
                    }
                }
            } finally {
                _running.value = false
            }
        }
    }

    private suspend fun workerLoop(treeUri: Uri) {
        while (true) {
            val next = claimNext() ?: return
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
    }

    /**
     * 原子领取下一个任务。
     *
     * RUNNING 状态的任务在重启后也允许领取（崩溃恢复），但同一次运行内
     * 由 [claimedIds] 防止被两个 worker 重复领取。
     */
    private suspend fun claimNext(): DecryptTask? = claimMutex.withLock {
        val candidate = _tasks.value.firstOrNull {
            (it.state == TaskState.PENDING || it.state == TaskState.RUNNING) && it.id !in claimedIds
        } ?: return@withLock null

        claimedIds.add(candidate.id)
        _tasks.value = _tasks.value.map {
            if (it.id == candidate.id) it.copy(state = TaskState.RUNNING) else it
        }
        persist()
        candidate.copy(state = TaskState.RUNNING)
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
        store.save(_tasks.value, _batches.value)
    }

    private companion object {
        const val MAX_CONCURRENCY = 3
    }
}
