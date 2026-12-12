package com.um.decrypt.core

import java.net.URLDecoder
import java.text.SimpleDateFormat
import java.util.ArrayDeque
import java.util.Date
import java.util.Locale

data class LogEntry(
    val timestamp: Long,
    val level: String,
    val code: String,
    val message: String,
)

/**
 * 进程内日志缓冲（PRD §5.7）。
 *
 * 只保留最近 [MAX_ENTRIES] 条，避免长批量任务把内存吃满。
 * 密钥值永不写入：调用方传进来的只能是文件名、错误码、耗时这类信息。
 */
object TaskLog {

    private const val MAX_ENTRIES = 1000
    private val entries = ArrayDeque<LogEntry>()

    @Synchronized
    fun add(level: String, code: String, message: String) {
        entries.addLast(LogEntry(System.currentTimeMillis(), level, code, message))
        while (entries.size > MAX_ENTRIES) {
            entries.removeFirst()
        }
    }

    @Synchronized
    fun snapshot(): List<LogEntry> = entries.toList()

    @Synchronized
    fun clear() = entries.clear()

    /**
     * 路径脱敏：把目录替换成 `<dir>/<hash8>`，保留文件名。
     *
     * 只对 URI/路径生效；文件名本身是排障所需信息，不抹掉。
     */
    fun redactPath(value: String): String {
        if (value.isBlank() || !looksLikePath(value)) return value
        // content:// 里的斜杠是百分号编码的，先解码再取文件名
        val decoded = runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)
        val name = decoded.substringAfterLast('/').substringAfterLast('\\')
        if (name.isBlank()) return value
        return "<dir>/<hash8>/$name"
    }

    private fun looksLikePath(value: String): Boolean =
        value.startsWith("/") || value.contains("://") || value.startsWith("file:")

    fun format(entry: LogEntry, redact: Boolean): String {
        val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(Date(entry.timestamp))
        val message = if (redact) redactPath(entry.message) else entry.message
        return "$time ${entry.level} ${entry.code} $message"
    }
}
