package com.um.decrypt.core

import com.um.decrypt.model.BatchMeta
import com.um.decrypt.model.DecryptTask
import com.um.decrypt.model.TaskState
import java.net.URLDecoder
import java.net.URLEncoder

/**
 * 任务清单的行编解码（纯函数，便于单测）。
 *
 * 行格式：
 * - `B` + SEP + id + SEP + createdAt + SEP + skipped
 * - `T` + SEP + 任务字段…
 * - 旧版本行：无前缀，9 个字段，按 legacy 批次读取
 */
internal object TaskCodec {

    const val SEP = '\u0001'

    fun encodeTask(task: DecryptTask): String = buildString {
        append('T').append(SEP)
        append(
            listOf(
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
                task.outputUri.orEmpty(),
                if (task.outputInSourceDir) "1" else "0",
            ).joinToString(SEP.toString()) { enc(it) },
        )
    }

    fun encodeBatch(batch: BatchMeta): String =
        listOf("B", batch.id, batch.createdAt.toString(), batch.skipped.toString())
            .joinToString(SEP.toString()) { enc(it) }

    fun decodeTask(line: String): DecryptTask? {
        if (!line.startsWith("T$SEP")) return decodeLegacyTask(line)
        val fields = line.removePrefix("T$SEP").split(SEP)
        if (fields.size < 13) return null
        return runCatching {
            DecryptTask(
                id = dec(fields[0]),
                uri = dec(fields[1]),
                displayName = dec(fields[2]),
                batchId = dec(fields[3]),
                batchCreatedAt = dec(fields[4]).toLongOrNull() ?: 0L,
                overwrite = dec(fields[5]) == "1",
                deleteSource = dec(fields[6]) == "1",
                state = TaskState.valueOf(dec(fields[7])),
                errorCode = dec(fields[8]).ifEmpty { null },
                errorMessage = dec(fields[9]).ifEmpty { null },
                outputName = dec(fields[10]).ifEmpty { null },
                bytesWritten = dec(fields[11]).toLongOrNull() ?: 0L,
                durationMs = dec(fields[12]).toLongOrNull() ?: 0L,
                outputUri = if (fields.size >= 14) dec(fields[13]).ifEmpty { null } else null,
                outputInSourceDir = fields.size >= 15 && dec(fields[14]) == "1",
            )
        }.getOrNull()
    }

    fun decodeBatch(line: String): BatchMeta? {
        if (!line.startsWith("B$SEP")) return null
        val fields = line.removePrefix("B$SEP").split(SEP)
        if (fields.size < 3) return null
        return runCatching {
            BatchMeta(
                id = dec(fields[0]),
                createdAt = dec(fields[1]).toLong(),
                skipped = dec(fields[2]).toInt(),
            )
        }.getOrNull()
    }

    /** 旧格式：id, uri, name, state, code, message, output, bytes, duration（9 段，无前缀）。 */
    private fun decodeLegacyTask(line: String): DecryptTask? {
        val fields = line.split(SEP)
        if (fields.size != 9) return null
        return runCatching {
            DecryptTask(
                id = dec(fields[0]),
                uri = dec(fields[1]),
                displayName = dec(fields[2]),
                state = TaskState.valueOf(dec(fields[3])),
                errorCode = dec(fields[4]).ifEmpty { null },
                errorMessage = dec(fields[5]).ifEmpty { null },
                outputName = dec(fields[6]).ifEmpty { null },
                bytesWritten = dec(fields[7]).toLongOrNull() ?: 0L,
                durationMs = dec(fields[8]).toLongOrNull() ?: 0L,
            )
        }.getOrNull()
    }

    private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")

    private fun dec(value: String): String = URLDecoder.decode(value, "UTF-8")
}
