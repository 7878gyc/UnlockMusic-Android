package com.um.decrypt.keys

import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import com.um.decrypt.core.ErrorCode
import com.um.decrypt.core.UmException
import java.io.File

/** 基于 Android 框架 SQLiteDatabase 的只读实现（无额外依赖）。 */
object AndroidSqliteDbReader : SqliteDbReader {

    private const val TABLE = "audio_file_ekey_table"

    override fun readEkeyPairs(dbFile: File): Map<String, String> {
        val db = try {
            SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
        } catch (e: SQLiteException) {
            throw UmException(ErrorCode.IMPORT_LIB_INCOMPLETE, "SQLite 数据库损坏或无法打开", e)
        }
        return try {
            val hasTable = db.rawQuery(
                "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = ?",
                arrayOf(TABLE),
            ).use { it.moveToFirst() }
            if (!hasTable) {
                throw UmException(
                    ErrorCode.IMPORT_LIB_INCOMPLETE,
                    "SQLite 中缺少 $TABLE 表（应为 QQ 音乐 player_process_db）",
                )
            }
            db.rawQuery("SELECT file_path, ekey FROM $TABLE", null).use { cursor ->
                val pathIndex = cursor.getColumnIndex("file_path")
                val ekeyIndex = cursor.getColumnIndex("ekey")
                if (pathIndex < 0 || ekeyIndex < 0) {
                    throw UmException(ErrorCode.IMPORT_LIB_INCOMPLETE, "$TABLE 列结构不符（需要 file_path 与 ekey）")
                }
                val result = LinkedHashMap<String, String>()
                while (cursor.moveToNext()) {
                    val path = cursor.getString(pathIndex) ?: continue
                    val ekey = cursor.getString(ekeyIndex) ?: continue
                    if (path.isNotBlank() && ekey.isNotBlank()) result[path] = ekey
                }
                result
            }
        } catch (e: SQLiteException) {
            throw UmException(ErrorCode.IMPORT_LIB_INCOMPLETE, "SQLite 数据库损坏或查询失败", e)
        } finally {
            db.close()
        }
    }
}
