package com.um.decrypt.output

/**
 * 从 Android ExternalStorageProvider 的 documentId 解析父目录（纯逻辑，便于单测）。
 *
 * 形如 `primary:Download/Music/a.ncm` → `primary:Download/Music`；
 * `primary:a.ncm` → `primary:`（卷根）。其他 provider 的纯数字 id 返回 null，
 * 由上层改用 `DocumentsContract.getParentDocumentId`。
 */
object SafParentResolver {

    fun parentDocumentIdOf(documentId: String): String? {
        val separator = documentId.indexOf(':')
        if (separator <= 0) return null
        val volume = documentId.substring(0, separator)
        val relative = documentId.substring(separator + 1).trim('/')
        val lastSlash = relative.lastIndexOf('/')
        val parent = if (lastSlash < 0) "" else relative.substring(0, lastSlash)
        return "$volume:$parent"
    }

    fun volumeOf(documentId: String): String? {
        val separator = documentId.indexOf(':')
        return if (separator > 0) documentId.substring(0, separator) else null
    }
}
