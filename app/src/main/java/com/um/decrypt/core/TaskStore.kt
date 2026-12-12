package com.um.decrypt.core

import android.content.Context
import com.um.decrypt.model.DecryptTask
import com.um.decrypt.model.TaskState
import java.net.URLDecoder
import java.net.URLEncoder

/**
 * 任务清单持久化。
 *
 * 用 SharedPreferences 存行分隔文本，避免引入序列化依赖。
 * 进程被杀后重启可以恢复"未完成任务"，但不会自动续跑（PRD §5.3）。
 */
class TaskStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): List<DecryptTask> {
        val raw = prefs.getString(KEY_TASKS, null) ?: return emptyList()
        if (raw.isBlank()) return emptyList()
        return raw.lineSequence()
            .filter { it.isNotBlank() }
            .mapNotNull { decode(it) }
            .toList()
    }

    fun save(tasks: List<DecryptTask>) {
        val encoded = tasks.joinToString("\n") { encode(it) }
        prefs.edit().putString(KEY_TASKS, encoded).apply()
    }

    private fun encode(task: DecryptTask): String = listOf(
        task.id,
        task.uri,
        task.displayName,
        task.state.name,
        task.errorCode.orEmpty(),
        task.errorMessage.orEmpty(),
        task.outputName.orEmpty(),
        task.bytesWritten.toString(),
        task.durationMs.toString(),
    ).joinToString(SEP) { enc(it) }

    private fun decode(line: String): DecryptTask? {
        val parts = line.split(SEP)
        if (parts.size < 9) return null
        return runCatching {
            DecryptTask(
                id = dec(parts[0]),
                uri = dec(parts[1]),
                displayName = dec(parts[2]),
                state = TaskState.valueOf(dec(parts[3])),
                errorCode = dec(parts[4]).ifEmpty { null },
                errorMessage = dec(parts[5]).ifEmpty { null },
                outputName = dec(parts[6]).ifEmpty { null },
                bytesWritten = dec(parts[7]).toLongOrNull() ?: 0L,
                durationMs = dec(parts[8]).toLongOrNull() ?: 0L,
            )
        }.getOrNull()
    }

    private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")

    private fun dec(value: String): String = URLDecoder.decode(value, "UTF-8")

    private companion object {
        const val PREFS_NAME = "um_tasks"
        const val KEY_TASKS = "tasks"
        const val SEP = "\u0001"
    }
}
