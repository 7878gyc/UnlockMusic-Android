package com.um.decrypt.output

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract

/**
 * 解密成功后可选择删除源文件（PRD v1.7 新增选项，默认关闭）。
 *
 * 只在**解密并写入成功之后**调用；失败时永不删除。
 * 这是本应用唯一的破坏性操作，必须由用户显式开启并二次确认。
 */
object SourceDeleter {

    fun delete(context: Context, uriString: String): Boolean {
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return false
        val resolver = context.contentResolver
        return runCatching {
            if (uri.authority == EXTERNAL_STORAGE_AUTHORITY) {
                DocumentsContract.deleteDocument(resolver, uri)
            } else {
                resolver.delete(uri, null, null) > 0
            }
        }.getOrDefault(false)
    }

    private const val EXTERNAL_STORAGE_AUTHORITY = "com.android.externalstorage.documents"
}
