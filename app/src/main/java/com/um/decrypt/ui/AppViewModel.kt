package com.um.decrypt.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import com.um.decrypt.UmApp
import com.um.decrypt.core.LogExporter
import com.um.decrypt.core.TaskLog
import com.um.decrypt.core.UmException
import com.um.decrypt.model.DecryptTask
import com.um.decrypt.model.EncryptedFormat
import com.um.decrypt.service.DecryptService
import kotlinx.coroutines.flow.StateFlow
import java.util.UUID

class AppViewModel(application: Application) : AndroidViewModel(application) {

    private val container = (application as UmApp).container

    val tasks: StateFlow<List<DecryptTask>> = container.queue.tasks
    val running: StateFlow<Boolean> = container.queue.running

    var outputTreeUri: String? by mutableStateOf(container.settings.outputTreeUri)
        private set

    var lastSkippedCount: Int by mutableStateOf(0)
        private set

    var redactLogs: Boolean by mutableStateOf(container.settings.redactLogs)
        private set

    var allowKeyDiskCache: Boolean by mutableStateOf(container.settings.allowKeyDiskCache)
        private set

    var kugouClient: String by mutableStateOf(container.settings.kugouClient)
        private set

    var keyCount: Int by mutableStateOf(container.kugouKeys.cachedCount())
        private set

    var keyStatus: String by mutableStateOf("尚未读取密钥")
        private set

    var kuwoKeyCount: Int by mutableStateOf(container.kuwoKeys.cachedCount())
        private set

    var kuwoKeyStatus: String by mutableStateOf("尚未读取酷我密钥")
        private set

    var rootStatus: String by mutableStateOf("未检测")
        private set

    fun setOutputTree(uri: Uri) {
        container.settings.outputTreeUri = uri.toString()
        outputTreeUri = uri.toString()
    }

    fun importDocuments(uris: List<Uri>) {
        val app = getApplication<Application>()
        val resolver = app.contentResolver
        var skipped = 0
        val newTasks = uris.mapNotNull { uri ->
            // 队列会持久化任务，必须同时持久化读权限，否则进程重启后旧任务会 Permission Denial
            runCatching {
                resolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            val name = displayName(uri.toString()) ?: return@mapNotNull null
            val format = EncryptedFormat.fromFileName(name)
            if (format == null) {
                skipped++
                null
            } else {
                DecryptTask(id = UUID.randomUUID().toString(), uri = uri.toString(), displayName = name)
            }
        }
        lastSkippedCount = skipped
        if (newTasks.isNotEmpty()) container.queue.add(newTasks)
    }

    fun resume() {
        val tree = outputTreeUri?.let { Uri.parse(it) } ?: return
        val context = getApplication<Application>()
        runCatching {
            ContextCompat.startForegroundService(context, Intent(context, DecryptService::class.java))
        }
        container.queue.resume(tree)
    }

    fun cancel() {
        container.queue.cancel()
        getApplication<Application>().stopService(Intent(getApplication(), DecryptService::class.java))
    }

    fun retryFailed() = container.queue.retryFailed()

    fun clearFinished() = container.queue.clearFinished()

    fun clearFailed() = container.queue.clearFailed()

    fun removeAll() = container.queue.removeAll()

    fun exportLogs(target: Uri) {
        val context = getApplication<Application>()
        val snapshot = tasks.value
        val entries = TaskLog.snapshot()
        runCatching {
            context.contentResolver.openOutputStream(target, "w")?.use { out ->
                LogExporter.writeZip(out, snapshot, entries, redactLogs)
            }
        }
    }

    fun updateRedactLogs(value: Boolean) {
        container.settings.redactLogs = value
        redactLogs = value
    }

    fun updateAllowKeyDiskCache(value: Boolean) {
        container.settings.allowKeyDiskCache = value
        allowKeyDiskCache = value
    }

    fun updateKugouClient(value: String) {
        container.settings.kugouClient = value
        kugouClient = value
        keyStatus = "已切换客户端，密钥缓存已清空"
        container.kugouKeys.clearCache()
        keyCount = 0
    }

    /** 通过 SAF 导入 MMKV（只读源文件，复制到应用缓存后解析）。 */
    fun importKeys(uri: Uri) {
        val context = getApplication<Application>()
        runCatching {
            val name = displayName(uri.toString()) ?: "mmkv"
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: throw UmException(com.um.decrypt.core.ErrorCode.READ_FAILED, "无法打开所选文件")
            if (bytes.size > MAX_KEY_FILE) {
                throw UmException(com.um.decrypt.core.ErrorCode.KEY_PARSE_FAILED, "密钥文件过大")
            }
            val count = container.kugouKeys.importMmkv(bytes, name)
            keyCount = count
            keyStatus = "已导入 $count 条密钥"
        }.onFailure {
            keyStatus = describe(it)
        }
    }

    fun importKuwoKeys(uri: Uri) {
        val context = getApplication<Application>()
        runCatching {
            val name = displayName(uri.toString()) ?: "mmkv"
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: throw UmException(com.um.decrypt.core.ErrorCode.READ_FAILED, "无法打开所选文件")
            if (bytes.size > MAX_KEY_FILE) {
                throw UmException(com.um.decrypt.core.ErrorCode.KEY_PARSE_FAILED, "密钥文件过大")
            }
            val count = container.kuwoKeys.importMmkv(bytes, name)
            kuwoKeyCount = count
            kuwoKeyStatus = "已导入 $count 条酷我密钥"
        }.onFailure { kuwoKeyStatus = describe(it) }
    }

    fun refreshRootStatus() {
        rootStatus = if (container.rootReader.probe()) {
            "已授权（su -M 可用）"
        } else {
            "未授权或不可用"
        }
    }

    fun refreshKuwoKeys() {
        runCatching { container.kuwoKeys.refresh() }
            .onSuccess {
                kuwoKeyCount = container.kuwoKeys.cachedCount()
                kuwoKeyStatus = "已读取：${it.describe()}（${container.kuwoKeys.sourceLabel() ?: "未知来源"}）"
            }
            .onFailure { kuwoKeyStatus = describe(it) }
    }

    /** 主动尝试 root 读取；UI 上来一次，便于用户看到真实状态。 */
    fun refreshKeys() {
        runCatching { container.kugouKeys.refresh() }
            .onSuccess {
                keyCount = container.kugouKeys.cachedCount()
                keyStatus = "已读取：${it.describe()}（${container.kugouKeys.sourceLabel() ?: "未知来源"}）"
            }
            .onFailure { keyStatus = describe(it) }
    }

    private fun describe(t: Throwable): String = when (t) {
        is UmException -> "${t.errorCode.code} ${t.message}"
        else -> t.message ?: "未知错误"
    }

    private fun displayName(uriString: String): String? {
        val uri = Uri.parse(uriString)
        val resolver = getApplication<Application>().contentResolver
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0) return cursor.getString(index)
            }
        }
        return uri.lastPathSegment
    }

    private companion object {
        const val MAX_KEY_FILE = 32 * 1024 * 1024
    }
}
