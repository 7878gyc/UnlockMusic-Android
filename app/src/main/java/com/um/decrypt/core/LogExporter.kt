package com.um.decrypt.core

import com.um.decrypt.model.DecryptTask
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * 导出诊断包（PRD §5.7）。
 *
 * 产物是一个 zip，内含：
 * - `logs.txt`：按时间排列的日志
 * - `tasks.tsv`：任务清单（文件名、状态、错误码、耗时）
 *
 * 脱敏开关打开时，所有 URI/路径都会变成 `<dir>/<hash8>/<文件名>`。
 */
object LogExporter {

    fun writeZip(
        output: OutputStream,
        tasks: List<DecryptTask>,
        entries: List<LogEntry>,
        redact: Boolean,
    ) {
        ZipOutputStream(output).use { zip ->
            zip.putNextEntry(ZipEntry("logs.txt"))
            zip.write(buildLogs(entries, redact).toByteArray(Charsets.UTF_8))
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("tasks.tsv"))
            zip.write(buildTasks(tasks, redact).toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
    }

    private fun buildLogs(entries: List<LogEntry>, redact: Boolean): String = buildString {
        appendLine("# UM-Android 诊断日志")
        appendLine("# 生成时间: ${now()}")
        appendLine("# 脱敏: ${if (redact) "开" else "关"}")
        appendLine("# 格式: 时间 级别 错误码 信息")
        appendLine()
        entries.forEach { appendLine(TaskLog.format(it, redact)) }
    }

    private fun buildTasks(tasks: List<DecryptTask>, redact: Boolean): String = buildString {
        appendLine("文件名\t状态\t错误码\t输出名\t字节数\t耗时ms")
        tasks.forEach { task ->
            val name = if (redact) TaskLog.redactPath(task.uri) else task.uri
            appendLine(
                listOf(
                    name,
                    task.state.name,
                    task.errorCode.orEmpty(),
                    task.outputName.orEmpty(),
                    task.bytesWritten.toString(),
                    task.durationMs.toString(),
                ).joinToString("\t"),
            )
        }
    }

    private fun now(): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
}
