package com.um.decrypt.output

import android.net.Uri
import android.provider.DocumentsContract

/**
 * 解析源文件所在目录的 SAF URI，用于「在同目录输出」。
 *
 * 优先用 `DocumentsContract.getParentDocumentId`；不支持时回退到 ExternalStorageProvider
 * 的 `volume:relative/path` 字符串切分。任何一步失败都返回 [fallbackTreeUri]，
 * 由调用方记录日志并使用默认输出目录，避免任务直接失败。
 */
class OutputDirectoryResolver {

    fun resolve(sourceUri: Uri, fallbackTreeUri: Uri): Uri {
        val authority = sourceUri.authority ?: return fallbackTreeUri
        val treeId = runCatching { DocumentsContract.getTreeDocumentId(sourceUri) }.getOrNull()
        val parentId = runCatching { DocumentsContract.getParentDocumentId(sourceUri) }.getOrNull()
            ?: runCatching { DocumentsContract.getDocumentId(sourceUri) }.getOrNull()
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
