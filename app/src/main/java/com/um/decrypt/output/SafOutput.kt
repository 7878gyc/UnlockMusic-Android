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
 */
class SafOutput(private val context: Context) {

    private val resolver: ContentResolver get() = context.contentResolver

    /** 列出输出目录第一层的文件名，用于重名查重。 */
    fun existingNames(treeUri: Uri): Set<String> {
        val names = mutableSetOf<String>()
        val parentId = DocumentsContract.getTreeDocumentId(treeUri)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentId)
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
    fun write(treeUri: Uri, displayName: String, mimeType: String, source: File, overwrite: Boolean): Uri {
        val existing = if (overwrite) findDocument(treeUri, displayName) else null
        val documentUri = existing ?: createDocument(treeUri, displayName, mimeType)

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

    private fun createDocument(treeUri: Uri, displayName: String, mimeType: String): Uri {
        val parentId = DocumentsContract.getTreeDocumentId(treeUri)
        val parentDocument = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentId)
        return try {
            DocumentsContract.createDocument(resolver, parentDocument, mimeType, displayName)
        } catch (e: Exception) {
            throw IOException("createDocument failed: $displayName", e)
        } ?: throw IOException("createDocument returned null: $displayName")
    }

    private fun findDocument(treeUri: Uri, displayName: String): Uri? {
        val parentId = DocumentsContract.getTreeDocumentId(treeUri)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentId)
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
    }
}
