package com.um.decrypt.core

import android.content.Context
import com.um.decrypt.model.BatchMeta
import com.um.decrypt.model.DecryptTask
import com.um.decrypt.model.TaskState
import java.net.URLDecoder
import java.net.URLEncoder

/**
 * 任务清单持久化。
 *
 * 用 SharedPreferences 存行分隔文本，避免引入序列化依赖。每行以类型开头：
 * - `B` 批次元信息：id / createdAt / skipped
 * - `T` 任务：所有可见字段
 *
 * 旧版本（无批次）的行会被当作 legacy 批次的任务读取，不会丢历史。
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
            when {
                line.startsWith("B$SEP") -> decodeBatch(line)?.let { batches.add(it) }
                line.startsWith("T$SEP") -> decodeTask(line.removePrefix("T"))?.let { tasks.add(it) }
                else -> decodeTask(line)?.let { tasks.add(it) }
            }
        }
        return Snapshot(tasks, batches)
    }

    fun save(tasks: List<DecryptTask>, batches: List<BatchMeta>) {
        val lines = ArrayList<String>(batches.size + tasks.size)
        for (batch in batches) {
            lines.add(
                listOf("B", batch.id, batch.createdAt.toString(), batch.skipped.toString())
                    .joinToString(SEP),
            )
        }
        for (task in tasks) {
            lines.add("T" + SEP + encode(task))
        }
        prefs.edit().putString(KEY_TASKS, lines.joinToString("\n")).apply()
    }

    private fun encode(task: DecryptTask): String = listOf(
        task.id,
        task.uri,
        task.displayName,
        task.batchId,
        task.batchCreatedAt.toString(),
        if (task.overwrite) "1" else "0",
        if (task.deleteSource) "1" else "0",
        task.state.name,
        task.errorCode.orEmpty(),
        task.errorMessage.orEmpty(),
        task.outputName.orEmpty(),
        task.bytesWritten.toString(),
        task.durationMs.toString(),
    ).joinToString(SEP) { enc(it) }

    private fun decodeBatch(line: String): BatchMeta? {
        val parts = line.split(SEP)
        if (parts.size < 4) return null
        return runCatching {
            BatchMeta(parts[1], parts[2].toLong(), parts[3].toInt())
        }.getOrNull()
    }

    private fun decodeTask(line: String): DecryptTask? {
        val parts = line.split(SEP)
        // 旧格式：id, uri, name, state, code, message, output, bytes, duration（9 段）
        if (parts.size == 9) {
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
        if (parts.size < 13) return null
        return runCatching {
            DecryptTask(
                id = dec(parts[0]),
                uri = dec(parts[1]),
                displayName = dec(parts[2]),
                batchId = dec(parts[3]),
                batchCreatedAt = dec(parts[4]).toLongOrNull() ?: 0L,
                overwrite = dec(parts[5]) == "1",
                deleteSource = dec(parts[6]) == "1",
                state = TaskState.valueOf(dec(parts[7])),
                errorCode = dec(parts[8]).ifEmpty { null },
                errorMessage = dec(parts[9]).ifEmpty { null },
                outputName = dec(parts[10]).ifEmpty { null },
                bytesWritten = dec(parts[11]).toLongOrNull() ?: 0L,
                durationMs = dec(parts[12]).toLongOrNull() ?: 0L,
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
