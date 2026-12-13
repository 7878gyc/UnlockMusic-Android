package com.um.decrypt.output

import android.content.ContentResolver
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.webkit.MimeTypeMap

/**
 * 把 SAF / MediaStore 的 content:// URI 还原成用户看得懂的绝对路径。
 *
 * 只用于**显示**；读写仍然走 ContentResolver，不依赖路径权限。
 * 解析不出来时退化为解码后的文件名，绝不把 `content://…` 直接丢到界面上。
 */
object SafPath {

    fun display(context: android.content.Context, uriString: String): String {
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return uriString
        return runCatching { resolve(context, uri) }.getOrNull()
            ?: decodedFileName(uriString)
    }

    /** 输出目录只用树 URI，同样尽量还原成路径。 */
    fun displayTree(context: android.content.Context, treeUriString: String?): String? {
        if (treeUriString == null) return null
        val uri = runCatching { Uri.parse(treeUriString) }.getOrNull() ?: return treeUriString
        return runCatching {
            val docId = DocumentsContract.getTreeDocumentId(uri)
            fromDocumentId(docId) ?: decodedFileName(treeUriString)
        }.getOrNull() ?: decodedFileName(treeUriString)
    }

    private fun resolve(context: android.content.Context, uri: Uri): String? {
        when (uri.authority) {
            EXTERNAL_STORAGE_AUTHORITY -> {
                val docId = DocumentsContract.getDocumentId(uri)
                return fromDocumentId(docId)
            }

            MEDIA_AUTHORITY -> return resolveMedia(context.contentResolver, uri, uri.toString())
        }
        return null
    }

    private fun resolveMedia(resolver: ContentResolver, uri: Uri, fallback: String): String? {
        val projection = arrayOf(
            MediaStore.MediaColumns.DATA,
            MediaStore.MediaColumns.RELATIVE_PATH,
            MediaStore.MediaColumns.DISPLAY_NAME,
        )
        resolver.query(uri, projection, null, null, null)?.use { cursor ->
            if (!cursor.moveToFirst()) return null
            val dataIndex = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
            if (dataIndex >= 0 && !cursor.isNull(dataIndex)) {
                val data = cursor.getString(dataIndex)
                if (!data.isNullOrBlank() && data.startsWith("/")) return data
            }
            val relIndex = cursor.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)
            val nameIndex = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
            val relative = if (relIndex >= 0 && !cursor.isNull(relIndex)) cursor.getString(relIndex) else null
            val name = if (nameIndex >= 0 && !cursor.isNull(nameIndex)) cursor.getString(nameIndex) else null
            if (name != null) {
                return buildString {
                    append(Environment.getExternalStorageDirectory().absolutePath)
                    append('/')
                    if (!relative.isNullOrBlank()) {
                        append(relative.trimEnd('/'))
                        append('/')
                    }
                    append(name)
                }
            }
        }
        return null
    }

    /** `primary:Download/a.kgg` → `/storage/emulated/0/Download/a.kgg` */
    private fun fromDocumentId(documentId: String): String? {
        val separator = documentId.indexOf(':')
        if (separator < 0) return null
        val volume = documentId.substring(0, separator)
        val relative = documentId.substring(separator + 1)
        val root = when (volume) {
            "primary", "home" -> Environment.getExternalStorageDirectory().absolutePath
            else -> "/storage/$volume"
        }
        return if (relative.isBlank()) root else "$root/$relative"
    }

    private fun decodedFileName(uriString: String): String {
        val raw = uriString.substringAfterLast('/')
        val decoded = runCatching { Uri.decode(raw) }.getOrDefault(raw)
        return decoded.substringAfterLast(':')
    }

    private const val EXTERNAL_STORAGE_AUTHORITY = "com.android.externalstorage.documents"
    private const val MEDIA_AUTHORITY = "com.android.providers.media.documents"

    /** 仅用于按扩展名猜 MIME（导出/分享场景），保留以避免调用方重复实现。 */
    fun mimeOf(fileName: String): String =
        MimeTypeMap.getSingleton()
            .getMimeTypeFromExtension(fileName.substringAfterLast('.', "").lowercase())
            ?: "application/octet-stream"
}
