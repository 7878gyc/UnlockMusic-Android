package com.um.decrypt.output

import android.net.Uri
import android.provider.DocumentsContract

/**
 * 解析源文件所在目录的 SAF URI，用于「在同目录输出」。
 *
 * 通过公开的 `DocumentsContract.getDocumentId` 取得 `volume:relative/path`，
 * 再切分出父目录 ID；非 ExternalStorageProvider 或解析失败时返回 [fallbackTreeUri]，
 * 由调用方记录日志并使用默认输出目录，避免任务直接失败。
 */
class OutputDirectoryResolver {

    fun resolve(sourceUri: Uri, fallbackTreeUri: Uri): Uri {
        val authority = sourceUri.authority ?: return fallbackTreeUri
        val treeId = runCatching { DocumentsContract.getTreeDocumentId(sourceUri) }.getOrNull()
        val parentId = runCatching { DocumentsContract.getDocumentId(sourceUri) }.getOrNull()
            ?.let { SafParentResolver.parentDocumentIdOf(it) }
            ?: return fallbackTreeUri
        if (parentId.isBlank()) return fallbackTreeUri

        val rootId = treeId ?: SafParentResolver.volumeOf(parentId) ?: return fallbackTreeUri
        return runCatching {
            val tree = DocumentsContract.buildTreeDocumentUri(authority, rootId)
            DocumentsContract.buildDocumentUriUsingTree(tree, parentId)
        }.getOrDefault(fallbackTreeUri)
    }
}
