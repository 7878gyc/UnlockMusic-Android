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
     * 先创建文档再写；写入失败时删除半成品，避免留下 0 字节文件。
     */
    fun write(treeUri: Uri, displayName: String, mimeType: String, source: File): Uri {
        val parentId = DocumentsContract.getTreeDocumentId(treeUri)
        val parentDocument = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentId)
        val documentUri = try {
            DocumentsContract.createDocument(resolver, parentDocument, mimeType, displayName)
        } catch (e: Exception) {
            throw IOException("createDocument failed: $displayName", e)
        } ?: throw IOException("createDocument returned null: $displayName")

        try {
            resolver.openOutputStream(documentUri, "w")?.use { out ->
                source.inputStream().use { input -> input.copyTo(out, DEFAULT_BUFFER) }
                out.flush()
            } ?: throw IOException("openOutputStream returned null: $displayName")
        } catch (e: Exception) {
            runCatching { DocumentsContract.deleteDocument(resolver, documentUri) }
            throw e
        }
        return documentUri
    }

    private companion object {
        const val DEFAULT_BUFFER = 64 * 1024
    }
}
