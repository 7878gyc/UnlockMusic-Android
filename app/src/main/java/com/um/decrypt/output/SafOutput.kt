package com.um.decrypt.output

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import java.io.File
import java.io.IOException

/**
 * SAF 输出目录写入（PRD §5.5）。
 *
 * 明确不用 `DocumentFile`：它每次 exists/create 都是一次 ContentProvider IPC，
 * 批量写会慢 6–7 倍。这里直接走 `DocumentsContract` + `openOutputStream`。
 *
 * [directoryUri] 接受 SAF 目录树 URI 或目录文档 URI：
 * 默认输出目录传树 URI；「在同目录输出」传源文件父目录的文档 URI。
 */
class SafOutput(private val context: Context) {

    private val resolver: ContentResolver get() = context.contentResolver

    /** 列出目标目录第一层的文件名，用于重名查重。 */
    fun existingNames(directoryUri: Uri): Set<String> {
        val (treeUri, dirId) = directoryParts(directoryUri)
        val names = mutableSetOf<String>()
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, dirId)
        resolver.query(
            childrenUri,
            arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
            null,
            null,
            null,
        )?.use { cursor ->
            val index = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            while (cursor.moveToNext()) {
                if (index >= 0) names.add(cursor.getString(index))
            }
        }
        return names
    }

    /**
     * 把 [source] 写进 SAF 目录。
     *
     * @param overwrite true 时若同名文件已存在则直接覆盖，否则新建（调用方应已处理重名）
     */
    fun write(directoryUri: Uri, displayName: String, mimeType: String, source: File, overwrite: Boolean): Uri {
        val (treeUri, dirId) = directoryParts(directoryUri)
        val existing = if (overwrite) findDocument(treeUri, dirId, displayName) else null
        val documentUri = existing ?: createDocument(treeUri, dirId, displayName, mimeType)

        try {
            val mode = if (existing != null) "wt" else "w"
            resolver.openOutputStream(documentUri, mode)?.use { out ->
                source.inputStream().use { input -> input.copyTo(out, DEFAULT_BUFFER) }
                out.flush()
            } ?: throw IOException("openOutputStream returned null: $displayName")
        } catch (e: Exception) {
            if (existing == null) {
                runCatching { DocumentsContract.deleteDocument(resolver, documentUri) }
            }
            throw e
        }
        return documentUri
    }

    private fun directoryParts(directoryUri: Uri): Pair<Uri, String> {
        val documentId = runCatching { DocumentsContract.getDocumentId(directoryUri) }.getOrNull()
        val treeUri = if (directoryUri.pathSegments.contains(SEGMENT_TREE)) {
            directoryUri
        } else {
            val authority = directoryUri.authority
                ?: throw IOException("无法解析 SAF 目录 URI：$directoryUri")
            val rootId = SafParentResolver.volumeOf(documentId.orEmpty()) ?: documentId.orEmpty()
            DocumentsContract.buildTreeDocumentUri(authority, rootId)
        }
        val dirId = documentId
            ?: runCatching { DocumentsContract.getTreeDocumentId(directoryUri) }.getOrNull()
            ?: throw IOException("无法解析 SAF 目录 ID：$directoryUri")
        return treeUri to dirId
    }

    private fun createDocument(treeUri: Uri, dirId: String, displayName: String, mimeType: String): Uri {
        val parentDocument = DocumentsContract.buildDocumentUriUsingTree(treeUri, dirId)
        return try {
            DocumentsContract.createDocument(resolver, parentDocument, mimeType, displayName)
        } catch (e: Exception) {
            throw IOException("createDocument failed: $displayName", e)
        } ?: throw IOException("createDocument returned null: $displayName")
    }

    private fun findDocument(treeUri: Uri, dirId: String, displayName: String): Uri? {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, dirId)
        resolver.query(
            childrenUri,
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            ),
            null,
            null,
            null,
        )?.use { cursor ->
            val idIndex = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameIndex = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            while (cursor.moveToNext()) {
                if (idIndex < 0 || nameIndex < 0) continue
                if (cursor.getString(nameIndex) == displayName) {
                    val documentId = cursor.getString(idIndex)
                    return DocumentsContract.buildDocumentUriUsingTree(treeUri, documentId)
                }
            }
        }
        return null
    }

    private companion object {
        const val DEFAULT_BUFFER = 64 * 1024
        const val SEGMENT_TREE = "tree"
    }
}
