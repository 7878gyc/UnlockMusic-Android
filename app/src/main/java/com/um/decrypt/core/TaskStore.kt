package com.um.decrypt.core

import android.content.Context
import com.um.decrypt.model.BatchMeta
import com.um.decrypt.model.DecryptTask

/**
 * 任务清单持久化（任务 + 批次元信息），格式见 [TaskCodec]。
 */
class TaskStore(context: Context) {

    data class Snapshot(val tasks: List<DecryptTask>, val batches: List<BatchMeta>)

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): Snapshot {
        val raw = prefs.getString(KEY_TASKS, null) ?: return Snapshot(emptyList(), emptyList())
        if (raw.isBlank()) return Snapshot(emptyList(), emptyList())

        val tasks = ArrayList<DecryptTask>()
        val batches = ArrayList<BatchMeta>()
        for (line in raw.lineSequence()) {
            if (line.isBlank()) continue
            val batch = TaskCodec.decodeBatch(line)
            if (batch != null) {
                batches.add(batch)
                continue
            }
            TaskCodec.decodeTask(line)?.let { tasks.add(it) }
        }
        return Snapshot(tasks, batches)
    }

    fun save(tasks: List<DecryptTask>, batches: List<BatchMeta>) {
        val lines = ArrayList<String>(batches.size + tasks.size)
        for (batch in batches) lines.add(TaskCodec.encodeBatch(batch))
        for (task in tasks) lines.add(TaskCodec.encodeTask(task))
        prefs.edit().putString(KEY_TASKS, lines.joinToString("\n")).apply()
    }

    private companion object {
        const val PREFS_NAME = "um_tasks"
        const val KEY_TASKS = "tasks"
    }
}
