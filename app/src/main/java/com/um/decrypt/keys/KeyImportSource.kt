package com.um.decrypt.keys

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import com.um.decrypt.core.ErrorCode
import com.um.decrypt.core.UmException
import java.io.FileNotFoundException
import java.io.InputStream

/**
 * 手动导入的密钥文件来源。
 *
 * [open] 的 `suffix` 为 "" 时读取主文件，为 "-wal" / "-shm" 时读取同目录伴随文件；
 * 伴随文件不存在时返回 null。
 */
interface KeyImportSource {
    fun displayName(): String

    /** 是否能可靠地解析同目录伴随文件（需要 SAF externalstorage provider）。 */
    fun supportsSiblings(): Boolean

    fun open(suffix: String): InputStream?
}

/** SAF `content://` 上的密钥文件来源，只读、不修改源文件。 */
class SafKeySource(
    private val context: Context,
    private val uri: Uri,
) : KeyImportSource {

    override fun displayName(): String {
        context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0) return cursor.getString(index) ?: "keys"
            }
        }
        return uri.lastPathSegment ?: "keys"
    }

    override fun supportsSiblings(): Boolean {
        if (uri.scheme != ContentResolver.SCHEME_CONTENT ||
            uri.authority != EXTERNAL_STORAGE_AUTHORITY
        ) {
            return false
        }
        val id = runCatching { DocumentsContract.getDocumentId(uri) }.getOrNull() ?: return false
        return id.contains('/')
    }

    override fun open(suffix: String): InputStream? {
        val target = if (suffix.isEmpty()) uri else siblingUri(suffix) ?: return null
        return try {
            context.contentResolver.openInputStream(target)
        } catch (e: FileNotFoundException) {
            null
        } catch (e: SecurityException) {
            if (suffix.isEmpty()) {
                throw UmException(ErrorCode.READ_FAILED, "无法打开所选密钥文件", e)
            }
            throw UmException(
                ErrorCode.IMPORT_LIB_INCOMPLETE,
                "无法读取 SQLite 伴随文件（$suffix），请先关闭源应用后重新导出",
                e,
            )
        }
    }

    private fun siblingUri(suffix: String): Uri? {
        if (!supportsSiblings()) return null
        val id = DocumentsContract.getDocumentId(uri)
        val slash = id.lastIndexOf('/')
        if (slash < 0) return null
        val siblingId = "${id.substring(0, slash)}/${id.substring(slash + 1)}$suffix"
        return DocumentsContract.buildDocumentUri(uri.authority, siblingId)
    }

    private companion object {
        const val EXTERNAL_STORAGE_AUTHORITY = "com.android.externalstorage.documents"
    }
}
