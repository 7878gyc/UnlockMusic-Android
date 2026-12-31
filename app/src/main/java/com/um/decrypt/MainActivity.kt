package com.um.decrypt

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import com.um.decrypt.core.TaskLog
import com.um.decrypt.model.DecryptBatch
import com.um.decrypt.model.buildBatches
import com.um.decrypt.ui.AboutScreen
import com.um.decrypt.ui.AppViewModel
import com.um.decrypt.ui.BatchDetailScreen
import com.um.decrypt.ui.HistoryScreen
import com.um.decrypt.ui.KeyKind
import com.um.decrypt.ui.KeysScreen
import com.um.decrypt.ui.OnboardingScreen
import com.um.decrypt.ui.PrepareScreen
import com.um.decrypt.ui.SettingsScreen
import com.um.decrypt.ui.SqliteKeysScreen
import com.um.decrypt.ui.UnlockScreen
import com.um.decrypt.ui.components.BottomTab
import com.um.decrypt.ui.components.CapsuleBottomBar
import com.um.decrypt.ui.components.UmBackground
import com.um.decrypt.ui.theme.UmTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private enum class Screen { Unlock, Prepare, History, BatchDetail, Settings, KeysKugou, KeysKuwo, SqliteKeys, About }

private fun backTargetOf(screen: Screen): Screen = when (screen) {
    Screen.Prepare, Screen.History, Screen.Settings -> Screen.Unlock
    Screen.BatchDetail -> Screen.History
    Screen.KeysKugou, Screen.KeysKuwo, Screen.SqliteKeys, Screen.About -> Screen.Settings
    Screen.Unlock -> Screen.Unlock
}

class MainActivity : ComponentActivity() {

    private val viewModel: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            UmTheme {
                AppRoot(viewModel)
            }
        }
    }

    @OptIn(ExperimentalComposeUiApi::class)
    @Composable
    private fun AppRoot(vm: AppViewModel) {
        if (vm.showOnboarding) {
            UmBackground {
                OnboardingScreen(
                    mode = vm.onboardingMode,
                    rootCheckState = vm.rootCheckState,
                    onSelectMode = vm::selectOnboardingMode,
                    onCheckRoot = vm::checkRootAccess,
                    onFinish = vm::finishOnboarding,
                    onExit = { finish() },
                )
            }
            return
        }

        var screen by remember { mutableStateOf(Screen.Unlock) }
        var openedBatchId by remember { mutableStateOf<String?>(null) }
        var previewTarget by remember { mutableStateOf<Screen?>(null) }
        val backProgress = remember { Animatable(0f) }
        val resetScope = rememberCoroutineScope()

        val tasks by vm.tasks.collectAsState()
        val batchMetas by vm.batches.collectAsState()
        val batches = remember(tasks, batchMetas) { buildBatches(tasks, batchMetas) }

        val pickFiles = rememberLauncherForActivityResult(
            ActivityResultContracts.OpenMultipleDocuments(),
        ) { uris ->
            if (uris.isNotEmpty()) vm.stageFiles(uris)
        }

        val pickInputDirectory = rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocumentTree(),
        ) { uri -> if (uri != null) vm.stageDirectory(uri) }

        val pickDirectory = rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocumentTree(),
        ) { uri ->
            if (uri != null) {
                runCatching {
                    contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                    )
                }
                vm.setOutputTree(uri)
            }
        }

        val importKugouKeys = rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocument(),
        ) { uri -> if (uri != null) vm.importKeys(uri) }

        val importKuwoKeys = rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocument(),
        ) { uri -> if (uri != null) vm.importKuwoKeys(uri) }

        val importSqliteKeys = rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocument(),
        ) { uri -> if (uri != null) vm.importSqliteKeys(uri) }

        val exportLogs = rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("application/zip"),
        ) { uri -> if (uri != null) vm.exportLogs(uri) }

        // 预测性返回（按设备能力分两条路）：
        // - 收到真实手势进度：下层渲染目标页作为预览，当前页跟随进度右移、缩小、淡出；
        // - 系统不派发进度事件，或进度恒为 0：不做任何动画，直接切换页面。
        PredictiveBackHandler(enabled = screen != Screen.Unlock) { progressEvents ->
            val target = backTargetOf(screen)
            var previewActive = false
            var maxProgress = 0f
            var eventCount = 0

            try {
                progressEvents.collect { event ->
                    val p = event.progress.coerceIn(0f, 1f)
                    eventCount++
                    maxProgress = maxOf(maxProgress, p)
                    if (p > 0.01f) {
                        if (!previewActive) {
                            previewActive = true
                            previewTarget = target
                        }
                        backProgress.snapTo(p)
                    }
                }

                if (previewActive) {
                    // 预览已可见：补完剩余进度后切页
                    if (backProgress.value < 0.99f) {
                        backProgress.animateTo(1f, tween(COMPLETE_TWEEN_MS))
                    }
                    TaskLog.add(
                        "INFO",
                        "predictive-back",
                        "返回完成（预览）：事件=$eventCount 最大进度=${"%.2f".format(maxProgress)}",
                    )
                    screen = target
                    previewTarget = null
                    backProgress.snapTo(0f)
                } else {
                    // 没有可用手势进度：无动画直接切换
                    TaskLog.add(
                        "INFO",
                        "predictive-back",
                        "返回完成（无进度事件，直接切换）：事件=$eventCount 最大进度=${"%.2f".format(maxProgress)}",
                    )
                    screen = target
                    previewTarget = null
                    backProgress.snapTo(0f)
                }
            } catch (e: CancellationException) {
                TaskLog.add(
                    "INFO",
                    "predictive-back",
                    "返回取消：事件=$eventCount 最大进度=${"%.2f".format(maxProgress)}",
                )
                if (previewActive) {
                    // 此协程已被取消，用独立 scope 做回弹动画
                    resetScope.launch {
                        backProgress.animateTo(0f, tween(CANCEL_TWEEN_MS))
                        previewTarget = null
                    }
                } else {
                    previewTarget = null
                }
                throw e
            }
        }

        LaunchedEffect(screen) {
            if (screen == Screen.Settings) vm.refreshRootStatus()
        }

        val historySubtitle = if (batches.isEmpty()) "未找到任务历史" else "共 ${batches.size} 次转换"

        val host: @Composable (Screen) -> Unit = { target ->
            ScreenHost(
                vm = vm,
                screen = target,
                batches = batches,
                openedBatchId = openedBatchId,
                historySubtitle = historySubtitle,
                onNavigate = { screen = it },
                onOpenBatch = { id ->
                    openedBatchId = id
                    screen = Screen.BatchDetail
                },
                onPickFiles = { pickFiles.launch(arrayOf("*/*")) },
                onPickInputDirectory = { pickInputDirectory.launch(null) },
                onPickOutput = { pickDirectory.launch(null) },
                onImportKugouKeys = { importKugouKeys.launch(arrayOf("*/*")) },
                onImportKuwoKeys = { importKuwoKeys.launch(arrayOf("*/*")) },
                onImportSqliteKeys = { importSqliteKeys.launch(arrayOf("*/*")) },
                onExportLogs = { exportLogs.launch("um-android-logs.zip") },
            )
        }

        UmBackground {
            Box(modifier = Modifier.fillMaxSize()) {
                previewTarget?.let { target ->
                    Box(
                        modifier = Modifier.fillMaxSize().graphicsLayer {
                            val p = backProgress.value
                            scaleX = 0.94f + 0.06f * p
                            scaleY = 0.94f + 0.06f * p
                            alpha = 0.35f + 0.65f * p
                        },
                    ) {
                        host(target)
                    }
                }
                Box(
                    modifier = Modifier.fillMaxSize().graphicsLayer {
                        val p = backProgress.value
                        translationX = p * size.width * 0.35f
                        scaleX = 1f - 0.06f * p
                        scaleY = 1f - 0.06f * p
                        alpha = 1f - 0.45f * p
                    },
                ) {
                    host(screen)
                }
            }
        }
    }

    @Composable
    private fun ScreenHost(
        vm: AppViewModel,
        screen: Screen,
        batches: List<DecryptBatch>,
        openedBatchId: String?,
        historySubtitle: String,
        onNavigate: (Screen) -> Unit,
        onOpenBatch: (String) -> Unit,
        onPickFiles: () -> Unit,
        onPickInputDirectory: () -> Unit,
        onPickOutput: () -> Unit,
        onImportKugouKeys: () -> Unit,
        onImportKuwoKeys: () -> Unit,
        onImportSqliteKeys: () -> Unit,
        onExportLogs: () -> Unit,
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onSurface,
            bottomBar = {
                if (screen == Screen.Unlock || screen == Screen.Settings) {
                    CapsuleBottomBar(
                        items = listOf(
                            BottomTab(
                                label = "解锁",
                                icon = Icons.Rounded.LockOpen,
                                selected = screen == Screen.Unlock,
                                onClick = { onNavigate(Screen.Unlock) },
                            ),
                            BottomTab(
                                label = "设置",
                                icon = Icons.Rounded.Settings,
                                selected = screen == Screen.Settings,
                                onClick = { onNavigate(Screen.Settings) },
                            ),
                        ),
                    )
                }
            },
        ) { padding ->
            Box(modifier = Modifier.fillMaxSize().padding(padding)) {
                when (screen) {
                    Screen.Unlock -> UnlockScreen(
                        outputLabel = vm.outputPathLabel,
                        historySubtitle = historySubtitle,
                        pendingCount = batches.sumOf { it.pending },
                        onStartConversion = {
                            vm.resetSessionOverrides()
                            onNavigate(Screen.Prepare)
                        },
                        onResumePending = {
                            vm.retryPending()
                            onNavigate(Screen.History)
                        },
                        onOpenHistory = { onNavigate(Screen.History) },
                        onOpenSettings = { onNavigate(Screen.Settings) },
                    )

                    Screen.Prepare -> PrepareScreen(
                        files = vm.stagedFiles,
                        skipped = vm.stagedSkipped,
                        skippedDirs = vm.stagedSkippedDirs,
                        importNotice = vm.importNotice,
                        outputPath = vm.outputPathLabel,
                        overwriteExisting = vm.overwriteExisting,
                        deleteSourceFile = vm.deleteSourceFile,
                        recursiveScan = vm.sessionRecursiveScan,
                        outputInSourceDir = vm.sessionOutputInSourceDir,
                        globalRecursiveScan = vm.recursiveScan,
                        globalOutputInSourceDir = vm.outputInSourceDir,
                        onRecursiveScanChange = vm::updateSessionRecursiveScan,
                        onOutputInSourceDirChange = vm::updateSessionOutputInSourceDir,
                        onBack = { onNavigate(Screen.Unlock) },
                        onPickFiles = onPickFiles,
                        onPickDirectory = onPickInputDirectory,
                        onPickOutput = onPickOutput,
                        onRemoveFile = vm::removeStaged,
                        onClearFiles = vm::clearStaged,
                        onOverwriteChange = vm::updateOverwriteExisting,
                        onDeleteSourceChange = vm::updateDeleteSourceFile,
                        onStart = {
                            if (vm.startBatch() != null) onNavigate(Screen.History)
                        },
                    )

                    Screen.History -> HistoryScreen(
                        batches = batches,
                        onBack = { onNavigate(Screen.Unlock) },
                        onOpenBatch = onOpenBatch,
                    )

                    Screen.BatchDetail -> BatchDetailScreen(
                        batch = batches.firstOrNull { it.id == openedBatchId },
                        onBack = { onNavigate(Screen.History) },
                    )

                    Screen.Settings -> SettingsScreen(
                        outputLabel = vm.outputPathLabel,
                        rootStatus = vm.rootStatus,
                        concurrency = vm.concurrency,
                        kugouClient = vm.kugouClient,
                        kugouKeyCount = vm.keyCount,
                        kuwoKeyCount = vm.kuwoKeyCount,
                        sqliteKeyCount = vm.sqliteKeyCount,
                        allowKeyDiskCache = vm.allowKeyDiskCache,
                        redactLogs = vm.redactLogs,
                        autoStripQualitySuffix = vm.autoStripQualitySuffix,
                        recursiveScan = vm.recursiveScan,
                        outputInSourceDir = vm.outputInSourceDir,
                        onPickOutputDir = onPickOutput,
                        onRecursiveScanChange = vm::updateRecursiveScan,
                        onOutputInSourceDirChange = vm::updateOutputInSourceDir,
                        onRefreshRoot = vm::refreshRootStatus,
                        onConcurrencyChange = vm::updateConcurrency,
                        onKugouClientChange = vm::updateKugouClient,
                        onOpenKugouKeys = { onNavigate(Screen.KeysKugou) },
                        onOpenKuwoKeys = { onNavigate(Screen.KeysKuwo) },
                        onOpenSqliteKeys = { onNavigate(Screen.SqliteKeys) },
                        onAllowKeyDiskCacheChange = vm::updateAllowKeyDiskCache,
                        onRedactLogsChange = vm::updateRedactLogs,
                        onAutoStripQualitySuffixChange = vm::updateAutoStripQualitySuffix,
                        onExportLogs = onExportLogs,
                        onOpenAbout = { onNavigate(Screen.About) },
                    )

                    Screen.KeysKugou -> KeysScreen(
                        kind = KeyKind.KUGOU,
                        status = vm.keyStatus,
                        count = vm.keyCount,
                        kugouClientLabel = clientLabel(vm.kugouClient),
                        onImport = onImportKugouKeys,
                        onRefresh = vm::refreshKeys,
                        onBack = { onNavigate(Screen.Settings) },
                    )

                    Screen.KeysKuwo -> KeysScreen(
                        kind = KeyKind.KUWO,
                        status = vm.kuwoKeyStatus,
                        count = vm.kuwoKeyCount,
                        kugouClientLabel = null,
                        onImport = onImportKuwoKeys,
                        onRefresh = vm::refreshKuwoKeys,
                        onBack = { onNavigate(Screen.Settings) },
                    )

                    Screen.SqliteKeys -> SqliteKeysScreen(
                        status = vm.sqliteKeyStatus,
                        count = vm.sqliteKeyCount,
                        onImport = onImportSqliteKeys,
                        onBack = { onNavigate(Screen.Settings) },
                    )

                    Screen.About -> AboutScreen(onBack = { onNavigate(Screen.Settings) })
                }
            }
        }
    }
}

private const val COMPLETE_TWEEN_MS = 120
private const val CANCEL_TWEEN_MS = 160

private fun clientLabel(value: String): String = when (value) {
    "standard" -> "标准版"
    "lite" -> "概念版"
    else -> "自动探测"
}
