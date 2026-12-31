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
import com.um.decrypt.core.ONBOARDING_MODE_NON_ROOT
import com.um.decrypt.core.ONBOARDING_MODE_ROOT
import com.um.decrypt.core.OnboardingPolicy
import com.um.decrypt.core.SafChild
import com.um.decrypt.core.SafDirectoryScanner
import com.um.decrypt.core.TaskLog
import com.um.decrypt.core.UmException
import com.um.decrypt.keys.RootDetection
import com.um.decrypt.keys.RootFailureReason
import com.um.decrypt.keys.SafKeySource
import com.um.decrypt.keys.describe
import com.um.decrypt.model.BatchMeta
import com.um.decrypt.model.DecryptTask
import com.um.decrypt.model.EncryptedFormat
import com.um.decrypt.model.newBatchId
import com.um.decrypt.output.SafPath
import com.um.decrypt.service.DecryptService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

/** 配置页里已挑选但尚未开始的文件。 */
data class StagedFile(
    val uri: String,
    val displayName: String,
    val path: String,
    val fromDirectory: Boolean = false,
)

/** 引导页 root 授权检测状态。 */
sealed interface RootCheckState {
    data object Idle : RootCheckState
    data object Checking : RootCheckState
    data class Granted(val managerLabel: String, val detail: String) : RootCheckState
    data class Denied(val message: String, val detail: String) : RootCheckState
}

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

    /** 全局默认：选择目录时递归扫描子目录。 */
    var recursiveScan: Boolean by mutableStateOf(container.settings.recursiveScan)
        private set

    /** 全局默认：在源文件所在目录输出，覆盖默认输出路径。 */
    var outputInSourceDir: Boolean by mutableStateOf(container.settings.outputInSourceDir)
        private set

    /** 单次会话覆盖：仅本次「新建转换」生效，启动后重置为全局默认。 */
    var sessionRecursiveScan: Boolean by mutableStateOf(container.settings.recursiveScan)
        private set

    /** 单次会话覆盖：仅本次「新建转换」生效，启动后重置为全局默认。 */
    var sessionOutputInSourceDir: Boolean by mutableStateOf(container.settings.outputInSourceDir)
        private set

    private var lastInputTreeUri: Uri? = null
    private var lastDirectorySkippedFiles = 0
    private var lastDirectorySkippedDirs = 0
    private var lastDirectoryTruncated = false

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

    // ---- 首次启动引导 ----

    /** 仅全新安装且未完成引导时为 true；升级/覆盖安装不展示。 */
    var showOnboarding: Boolean by mutableStateOf(
        OnboardingPolicy.shouldShow(
            onboardingDone = container.settings.onboardingDone,
            upgraded = container.settings.isUpgradedInstall,
            hasLegacySettings = container.settings.hasLegacySettings,
        ),
    )
        private set

    var onboardingMode: String by mutableStateOf(ONBOARDING_MODE_NON_ROOT)
        private set

    var rootCheckState: RootCheckState by mutableStateOf(RootCheckState.Idle)
        private set

    init {
        // 升级/覆盖安装：静默固化完成标记，之后与新用户行为一致
        if (!showOnboarding) {
            container.settings.markOnboardingDone()
        }
    }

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

    /**
     * 从 SAF 目录导入文件。
     *
     * 递归与否由 [sessionRecursiveScan] 决定；重新扫描时替换上次目录扫描的结果，
     * 保留手动单选的文件。同时静默尝试持久化写权限，供「同目录输出」使用。
     */
    fun stageDirectory(treeUri: Uri) {
        val app = getApplication<Application>()
        val resolver = app.contentResolver
        persistReadPermission(treeUri, alsoWrite = true)

        val treeId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull() ?: return
        val scanner = SafDirectoryScanner(
            listChildren = { dirId ->
                val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, dirId)
                val children = ArrayList<SafChild>()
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
                        val id = cursor.getString(idIndex) ?: continue
                        val name = cursor.getString(nameIndex) ?: continue
                        val mime = if (mimeIndex >= 0) cursor.getString(mimeIndex) else null
                        children.add(SafChild(id, name, mime == DocumentsContract.Document.MIME_TYPE_DIR))
                    }
                }
                children
            },
        )
        val result = scanner.scan(treeId, recursive = sessionRecursiveScan)

        val manual = stagedFiles.filterNot { it.fromDirectory }
        val existing = manual.map { it.uri }.toMutableSet()
        val added = ArrayList<StagedFile>(result.matched.size)
        for (match in result.matched) {
            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, match.documentId)
            if (!existing.add(docUri.toString())) continue
            added.add(
                StagedFile(
                    uri = docUri.toString(),
                    displayName = match.displayName,
                    path = SafPath.display(app, docUri.toString()),
                    fromDirectory = true,
                ),
            )
        }

        stagedSkipped = stagedSkipped - lastDirectorySkippedFiles + result.skippedFiles
        stagedSkippedDirs = stagedSkippedDirs - lastDirectorySkippedDirs + result.skippedDirs
        lastDirectorySkippedFiles = result.skippedFiles
        lastDirectorySkippedDirs = result.skippedDirs
        lastDirectoryTruncated = result.truncated
        lastInputTreeUri = treeUri
        stagedFiles = manual + added
        importNotice = if (stagedFiles.isEmpty()) {
            TaskLog.add(
                "WARN",
                ErrorCode.NO_FILES_IN_DIR.code,
                "所选目录内无可处理文件（跳过 $stagedSkippedDirs 个子目录、$stagedSkipped 个不支持文件）" +
                    if (lastDirectoryTruncated) "（目录过大，已截断）" else "",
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
        lastInputTreeUri = null
        lastDirectorySkippedFiles = 0
        lastDirectorySkippedDirs = 0
        lastDirectoryTruncated = false
        importNotice = null
    }

    private fun persistReadPermission(uri: Uri, alsoWrite: Boolean = false) {
        val app = getApplication<Application>()
        runCatching {
            app.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }.onFailure {
            TaskLog.add(
                "WARN",
                ErrorCode.SAF_PERMISSION_LOST.code,
                "SAF 读权限持久化失败：${SafPath.display(app, uri.toString())}",
            )
        }
        // 写权限可能不被 provider 授予；静默尝试，真正写入失败时由 E4001 反馈。
        if (alsoWrite) {
            runCatching {
                app.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
        }
    }

    fun updateOverwriteExisting(value: Boolean) {
        overwriteExisting = value
    }

    fun updateDeleteSourceFile(value: Boolean) {
        deleteSourceFile = value
    }

    /** 全局默认：递归扫描子目录（同时作为当前会话默认值）。 */
    fun updateRecursiveScan(value: Boolean) {
        container.settings.recursiveScan = value
        recursiveScan = value
        sessionRecursiveScan = value
    }

    /** 全局默认：同目录输出（同时作为当前会话默认值）。 */
    fun updateOutputInSourceDir(value: Boolean) {
        container.settings.outputInSourceDir = value
        outputInSourceDir = value
        sessionOutputInSourceDir = value
    }

    /** 单次覆盖：递归扫描，仅本次生效；切换后立即重扫上次选择的目录。 */
    fun updateSessionRecursiveScan(value: Boolean) {
        if (sessionRecursiveScan == value) return
        sessionRecursiveScan = value
        lastInputTreeUri?.let { stageDirectory(it) }
    }

    /** 单次覆盖：同目录输出，仅本次生效。 */
    fun updateSessionOutputInSourceDir(value: Boolean) {
        sessionOutputInSourceDir = value
    }

    /** 进入「新建转换」页时把会话覆盖重置为全局默认。 */
    fun resetSessionOverrides() {
        sessionRecursiveScan = container.settings.recursiveScan
        sessionOutputInSourceDir = container.settings.outputInSourceDir
    }

    // ---- 批次 ----

    /**
     * 把当前配置固化为一个批次并开始解密。
     *
     * @return 新批次 id；缺少文件或既无默认输出目录又未启用同目录输出时返回 null
     */
    fun startBatch(): String? {
        val files = stagedFiles
        if (files.isEmpty()) return null
        val tree = outputTreeUri
        if (tree == null && !sessionOutputInSourceDir) return null

        val batchId = newBatchId()
        val now = System.currentTimeMillis()
        val outputInSourceDir = sessionOutputInSourceDir
        val tasks = files.map { file ->
            DecryptTask(
                id = UUID.randomUUID().toString(),
                uri = file.uri,
                displayName = file.displayName,
                batchId = batchId,
                batchCreatedAt = now,
                overwrite = overwriteExisting,
                deleteSource = deleteSourceFile,
                outputInSourceDir = outputInSourceDir,
            )
        }

        container.queue.addBatch(BatchMeta(batchId, now, stagedSkipped), tasks)

        val context = getApplication<Application>()
        runCatching {
            ContextCompat.startForegroundService(context, Intent(context, DecryptService::class.java))
        }
        container.queue.resume(tree?.let { Uri.parse(it) } ?: Uri.EMPTY, concurrency)

        clearStaged()
        resetSessionOverrides()
        return batchId
    }

    fun retryPending() {
        val tree = outputTreeUri?.let { Uri.parse(it) } ?: Uri.EMPTY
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
        container.scope.launch {
            val status = when (val detection = runCatching { container.rootReader.detectRoot() }.getOrNull()) {
                is RootDetection.Granted -> "已授权 · ${detection.manager.label}"
                is RootDetection.Denied -> "不可用（${detection.reason.describe()}）"
                null -> "检测失败"
            }
            withContext(Dispatchers.Main.immediate) { rootStatus = status }
        }
    }

    // ---- 首次启动引导 ----

    fun selectOnboardingMode(mode: String) {
        onboardingMode = if (mode == ONBOARDING_MODE_ROOT) ONBOARDING_MODE_ROOT else ONBOARDING_MODE_NON_ROOT
    }

    /** 在后台线程执行 root 授权检测（兼容 KernelSU / Magisk / SukiSU）。 */
    fun checkRootAccess() {
        if (rootCheckState == RootCheckState.Checking) return
        rootCheckState = RootCheckState.Checking
        container.scope.launch {
            val detection = runCatching { container.rootReader.detectRoot() }
                .getOrElse {
                    RootDetection.Denied(
                        RootFailureReason.UNREADABLE,
                        it.message ?: it.javaClass.simpleName,
                    )
                }
            val next = when (detection) {
                is RootDetection.Granted -> RootCheckState.Granted(detection.manager.label, detection.detail)
                is RootDetection.Denied -> RootCheckState.Denied(detection.reason.describe(), detection.detail)
            }
            withContext(Dispatchers.Main.immediate) { rootCheckState = next }
        }
    }

    /** 完成引导：保存模式与检测结果，关闭引导界面并进入主界面。 */
    fun finishOnboarding() {
        container.settings.preferredRootMode = onboardingMode
        (rootCheckState as? RootCheckState.Granted)?.let {
            container.settings.detectedRootManager = it.managerLabel
        }
        container.settings.markOnboardingDone()
        showOnboarding = false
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
