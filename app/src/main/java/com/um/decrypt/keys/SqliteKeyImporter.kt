package com.um.decrypt.keys

import com.um.decrypt.core.ErrorCode
import com.um.decrypt.core.TaskLog
import com.um.decrypt.core.UmException
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.UUID

/** 从 SQLite 数据库读取 `audio_file_ekey_table(file_path, ekey)` 的映射。 */
fun interface SqliteDbReader {
    fun readEkeyPairs(dbFile: File): Map<String, String>
}

/**
 * SQLite 密钥库导入器（PRD §5.6）。
 *
 * 严格遵守：
 * - 先把主库与 `-wal` / `-shm` 伴随文件复制到 `cacheDir/keys/<uuid>/` 再解析；
 * - 伴随文件缺失或不可复制时报 `E2006`（导入库不完整或已损坏）；
 * - 解析完成后立即删除临时副本，密钥不落盘；
 * - 源文件只读，不修改、不移动、不删除。
 */
class SqliteKeyImporter(
    private val tempRoot: File,
    private val reader: SqliteDbReader,
) {

    fun import(source: KeyImportSource): Map<String, String> {
        val baseName = source.displayName().substringAfterLast('/').ifBlank { "player_process_db" }
        val dir = File(tempRoot, UUID.randomUUID().toString()).apply { mkdirs() }
        try {
            val mainFile = File(dir, baseName)
            val mainBytes = copyLimited(source, "", mainFile)
            if (mainBytes == 0L) {
                throw UmException(ErrorCode.IMPORT_LIB_INCOMPLETE, "SQLite 文件为空")
            }

            val header = ByteArray(100)
            val read = mainFile.inputStream().use { it.read(header) }
            if (read < 100 || !SQLITE_MAGIC.contentEquals(header.copyOfRange(0, SQLITE_MAGIC.size))) {
                throw UmException(
                    ErrorCode.IMPORT_LIB_INCOMPLETE,
                    "不是有效的 SQLite 数据库（应包含 audio_file_ekey_table）",
                )
            }
            val walMode = header[18].toInt() == 2 && header[19].toInt() == 2
            if (walMode && !source.supportsSiblings()) {
                throw UmException(
                    ErrorCode.IMPORT_LIB_INCOMPLETE,
                    "数据库处于 WAL 模式，无法从当前位置读取 -wal 伴随文件；请直接从本机文件目录选择数据库",
                )
            }

            for (suffix in listOf("-wal", "-shm")) {
                val sibling = File(dir, baseName + suffix)
                if (copyLimited(source, suffix, sibling) > 0L) {
                    TaskLog.add("INFO", "-", "已一并复制 SQLite 伴随文件：$suffix")
                }
            }

            val pairs = reader.readEkeyPairs(mainFile)
            if (pairs.isEmpty()) {
                throw UmException(ErrorCode.KEY_PARSE_FAILED, "audio_file_ekey_table 中没有可用密钥")
            }
            TaskLog.add("INFO", "-", "手动导入 SQLite 密钥 ${pairs.size} 条（$baseName）")
            return pairs
        } finally {
            dir.deleteRecursively()
        }
    }

    private fun copyLimited(source: KeyImportSource, suffix: String, dest: File): Long {
        val input: InputStream = source.open(suffix)
            ?: if (suffix.isEmpty()) {
                throw UmException(ErrorCode.READ_FAILED, "无法打开所选密钥文件")
            } else {
                return 0L
            }
        var total = 0L
        input.use { stream ->
            FileOutputStream(dest).use { out ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val n = stream.read(buffer)
                    if (n < 0) break
                    total += n
                    if (total > MAX_KEY_FILE) {
                        throw UmException(ErrorCode.KEY_PARSE_FAILED, "密钥文件超过 32 MB 上限")
                    }
                    out.write(buffer, 0, n)
                }
                out.flush()
            }
        }
        return total
    }

    private companion object {
        val SQLITE_MAGIC = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)
        const val MAX_KEY_FILE = 32L * 1024 * 1024
    }
}
