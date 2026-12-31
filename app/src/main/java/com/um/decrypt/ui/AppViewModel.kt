package com.um.decrypt.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import com.um.decrypt.UmApp
import com.um.decrypt.core.ErrorCode
import com.um.decrypt.core.LogExporter
import com.um.decrypt.core.TaskLog
import com.um.decrypt.core.UmException
import com.um.decrypt.keys.SafKeySource
import com.um.decrypt.model.BatchMeta
import com.um.decrypt.model.DecryptTask
import com.um.decrypt.model.EncryptedFormat
import com.um.decrypt.model.newBatchId
import com.um.decrypt.output.SafPath
import com.um.decrypt.service.DecryptService
import kotlinx.coroutines.flow.StateFlow
import java.util.UUID

/** 配置页里已挑选但尚未开始的文件。 */
data class StagedFile(
    val uri: String,
    val displayName: String,
    val path: String,
)

class AppViewModel(application: Application) : AndroidViewModel(application) {

    private val container = (application as UmApp).container

    val tasks: StateFlow<List<DecryptTask>> = container.queue.tasks
    val batches: StateFlow<List<BatchMeta>> = container.queue.batches
    val running: StateFlow<Boolean> = container.queue.running

    var outputTreeUri: String? by mutableStateOf(container.settings.outputTreeUri)
        private set

    var outputPathLabel: String? by mutableStateOf(
        SafPath.displayTree(application, container.settings.outputTreeUri),
    )
        private set

    var stagedFiles: List<StagedFile> by mutableStateOf(emptyList())
        private set

    var stagedSkipped: Int by mutableStateOf(0)
        private set

    var stagedSkippedDirs: Int by mutableStateOf(0)
        private set

    /** 导入阶段的提示（如 E1004 所选目录内无可处理文件）。 */
    var importNotice: String? by mutableStateOf(null)
        private set

    var overwriteExisting: Boolean by mutableStateOf(false)
        private set

    var deleteSourceFile: Boolean by mutableStateOf(false)
        private set

    var redactLogs: Boolean by mutableStateOf(container.settings.redactLogs)
        private set

    var autoStripQualitySuffix: Boolean by mutableStateOf(container.settings.autoStripQualitySuffix)
        private set

    var allowKeyDiskCache: Boolean by mutableStateOf(container.settings.allowKeyDiskCache)
        private set

    var concurrency: Int by mutableStateOf(container.settings.concurrency)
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

    var sqliteKeyCount: Int by mutableStateOf(container.sqliteKeys.cachedCount())
        private set

    var sqliteKeyStatus: String by mutableStateOf("尚未导入 SQLite 密钥库")
        private set

    var rootStatus: String by mutableStateOf("未检测")
        private set

    // ---- 输出与选择 ----

    fun setOutputTree(uri: Uri) {
        container.settings.outputTreeUri = uri.toString()
        outputTreeUri = uri.toString()
        outputPathLabel = SafPath.displayTree(getApplication(), uri.toString())
    }

    fun stageFiles(uris: List<Uri>) {
        val app = getApplication<Application>()
        val resolver = app.contentResolver
        var skipped = stagedSkipped
        val existing = stagedFiles.map { it.uri }.toMutableSet()
        val added = ArrayList<StagedFile>(uris.size)

        for (uri in uris) {
            persistReadPermission(uri)
            val name = SafKeySource(app, uri).displayName()
            if (EncryptedFormat.fromFileName(name) == null) {
                skipped++
                continue
            }
            if (!existing.add(uri.toString())) continue
            added.add(
                StagedFile(
                    uri = uri.toString(),
                    displayName = name,
                    path = SafPath.display(app, uri.toString()),
                ),
            )
        }
        stagedSkipped = skipped
        stagedFiles = stagedFiles + added
        importNotice = if (stagedFiles.isEmpty()) {
            TaskLog.add("WARN", ErrorCode.NO_FILES_IN_DIR.code, "所选文件中无可处理格式（跳过 $skipped 个）")
            "${ErrorCode.NO_FILES_IN_DIR.code} ${ErrorCode.NO_FILES_IN_DIR.message}"
        } else {
            null
        }
    }

    /** 从 SAF 目录导入第一层文件；子目录只计数不递归（PRD §5.1）。 */
    fun stageDirectory(treeUri: Uri) {
        val app = getApplication<Application>()
        val resolver = app.contentResolver
        persistReadPermission(treeUri)

        val treeId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull() ?: return
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeId)
        val existing = stagedFiles.map { it.uri }.toMutableSet()
        val added = ArrayList<StagedFile>()
        var skippedFiles = 0
        var skippedDirs = 0

        resolver.query(
            childrenUri,
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
            ),
            null,
            null,
            null,
        )?.use { cursor ->
            val idIndex = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameIndex = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeIndex = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
            while (cursor.moveToNext()) {
                if (idIndex < 0 || nameIndex < 0) continue
                val mime = if (mimeIndex >= 0) cursor.getString(mimeIndex) else null
                if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                    skippedDirs++
                    continue
                }
                val name = cursor.getString(nameIndex) ?: continue
                if (EncryptedFormat.fromFileName(name) == null) {
                    skippedFiles++
                    continue
                }
                val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, cursor.getString(idIndex))
                if (!existing.add(docUri.toString())) continue
                added.add(
                    StagedFile(
                        uri = docUri.toString(),
                        displayName = name,
                        path = SafPath.display(app, docUri.toString()),
                    ),
                )
            }
        }
        stagedSkipped += skippedFiles
        stagedSkippedDirs += skippedDirs
        stagedFiles = stagedFiles + added
        importNotice = if (stagedFiles.isEmpty()) {
            TaskLog.add(
                "WARN",
                ErrorCode.NO_FILES_IN_DIR.code,
                "所选目录内无可处理文件（跳过 $skippedDirs 个子目录、$skippedFiles 个不支持文件）",
            )
            "${ErrorCode.NO_FILES_IN_DIR.code} ${ErrorCode.NO_FILES_IN_DIR.message}"
        } else {
            null
        }
    }

    fun removeStaged(uri: String) {
        stagedFiles = stagedFiles.filterNot { it.uri == uri }
    }

    fun clearStaged() {
        stagedFiles = emptyList()
        stagedSkipped = 0
        stagedSkippedDirs = 0
        importNotice = null
    }

    private fun persistReadPermission(uri: Uri) {
        runCatching {
            getApplication<Application>().contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }.onFailure {
            TaskLog.add(
                "WARN",
                ErrorCode.SAF_PERMISSION_LOST.code,
                "SAF 读权限持久化失败：${SafPath.display(getApplication(), uri.toString())}",
            )
        }
    }

    fun updateOverwriteExisting(value: Boolean) {
        overwriteExisting = value
    }

    fun updateDeleteSourceFile(value: Boolean) {
        deleteSourceFile = value
    }

    // ---- 批次 ----

    /**
     * 把当前配置固化为一个批次并开始解密。
     *
     * @return 新批次 id；缺少输出目录或文件时返回 null
     */
    fun startBatch(): String? {
        val tree = outputTreeUri ?: return null
        val files = stagedFiles
        if (files.isEmpty()) return null

        val batchId = newBatchId()
        val now = System.currentTimeMillis()
        val tasks = files.map { file ->
            DecryptTask(
                id = UUID.randomUUID().toString(),
                uri = file.uri,
                displayName = file.displayName,
                batchId = batchId,
                batchCreatedAt = now,
                overwrite = overwriteExisting,
                deleteSource = deleteSourceFile,
            )
        }

        container.queue.addBatch(BatchMeta(batchId, now, stagedSkipped), tasks)

        val context = getApplication<Application>()
        runCatching {
            ContextCompat.startForegroundService(context, Intent(context, DecryptService::class.java))
        }
        container.queue.resume(Uri.parse(tree), concurrency)

        stagedFiles = emptyList()
        stagedSkipped = 0
        stagedSkippedDirs = 0
        importNotice = null
        return batchId
    }

    fun retryPending() {
        val tree = outputTreeUri?.let { Uri.parse(it) } ?: return
        container.queue.resume(tree, concurrency)
    }

    fun updateConcurrency(value: Int) {
        val clamped = value.coerceIn(1, 3)
        container.settings.concurrency = clamped
        concurrency = clamped
    }

    // ---- 密钥与设置 ----

    fun updateRedactLogs(value: Boolean) {
        container.settings.redactLogs = value
        redactLogs = value
    }

    fun updateAutoStripQualitySuffix(value: Boolean) {
        container.settings.autoStripQualitySuffix = value
        autoStripQualitySuffix = value
    }

    fun updateAllowKeyDiskCache(value: Boolean) {
        container.settings.allowKeyDiskCache = value
        allowKeyDiskCache = value
        if (!value) {
            // 关闭落盘时立即清除已加密文件（工单 11 验收 #6）
            container.kugouKeys.clearCache()
            container.kuwoKeys.clearCache()
            container.sqliteKeys.clearCache()
            keyCount = 0
            kuwoKeyCount = 0
            sqliteKeyCount = 0
        }
    }

    fun updateKugouClient(value: String) {
        container.settings.kugouClient = value
        kugouClient = value
        keyStatus = "已切换客户端，密钥缓存已清空"
        container.kugouKeys.clearCache()
        keyCount = 0
    }

    fun importKeys(uri: Uri) {
        importMmkv(uri) { bytes, name ->
            val count = container.kugouKeys.importMmkv(bytes, name)
            keyCount = container.kugouKeys.cachedCount()
            keyStatus = "已导入：$count 条（已与现有密钥合并）"
        }.onFailure { keyStatus = describe(it) }
    }

    fun importKuwoKeys(uri: Uri) {
        importMmkv(uri) { bytes, name ->
            val count = container.kuwoKeys.importMmkv(bytes, name)
            kuwoKeyCount = container.kuwoKeys.cachedCount()
            kuwoKeyStatus = "已导入：$count 条（已与现有密钥合并）"
        }.onFailure { kuwoKeyStatus = describe(it) }
    }

    fun importSqliteKeys(uri: Uri) {
        val context = getApplication<Application>()
        runCatching {
            val count = container.sqliteKeys.import(SafKeySource(context, uri))
            sqliteKeyCount = container.sqliteKeys.cachedCount()
            sqliteKeyStatus = "已导入：$count 条（含 -wal/-shm 一并复制，临时副本已清理）"
        }.onFailure { sqliteKeyStatus = describe(it) }
    }

    fun refreshKeys() {
        runCatching { container.kugouKeys.refresh() }
            .onSuccess {
                keyCount = container.kugouKeys.cachedCount()
                keyStatus = "已读取：${it.describe()}"
            }
            .onFailure { keyStatus = describe(it) }
    }

    fun refreshKuwoKeys() {
        runCatching { container.kuwoKeys.refresh() }
            .onSuccess {
                kuwoKeyCount = container.kuwoKeys.cachedCount()
                kuwoKeyStatus = "已读取：${it.describe()}"
            }
            .onFailure { kuwoKeyStatus = describe(it) }
    }

    fun refreshRootStatus() {
        rootStatus = if (container.rootReader.probe()) {
            "已授权（su -M 可用）"
        } else {
            "未授权或不可用"
        }
    }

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

    private fun importMmkv(uri: Uri, block: (ByteArray, String) -> Unit): Result<Unit> {
        val source = SafKeySource(getApplication(), uri)
        return runCatching {
            val bytes = source.open("")?.use { it.readBytes() }
                ?: throw UmException(ErrorCode.READ_FAILED, "无法打开所选文件")
            if (bytes.size > MAX_KEY_FILE) {
                throw UmException(ErrorCode.KEY_PARSE_FAILED, "密钥文件超过 32 MB 上限")
            }
            block(bytes, source.displayName())
        }
    }

    private fun describe(t: Throwable): String = when (t) {
        is UmException -> "${t.errorCode.code} ${t.message}"
        else -> t.message ?: "未知错误"
    }

    private companion object {
        const val MAX_KEY_FILE = 32 * 1024 * 1024
    }
}
