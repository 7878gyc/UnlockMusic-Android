package com.um.decrypt

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.um.decrypt.ui.AppViewModel
import com.um.decrypt.ui.KeysScreen
import com.um.decrypt.ui.MainScreen
import com.um.decrypt.ui.SettingsScreen
import com.um.decrypt.ui.theme.UmTheme

private enum class Screen { Main, Settings, Keys }

class MainActivity : ComponentActivity() {

    private val viewModel: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            UmTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    AppRoot(viewModel)
                }
            }
        }
    }

    @Composable
    private fun AppRoot(vm: AppViewModel) {
        var screen by remember { mutableStateOf(Screen.Main) }
        val tasks by vm.tasks.collectAsState()
        val running by vm.running.collectAsState()

        val pickFiles = rememberLauncherForActivityResult(
            ActivityResultContracts.OpenMultipleDocuments(),
        ) { uris ->
            if (uris.isNotEmpty()) vm.importDocuments(uris)
        }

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

        val importKeys = rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocument(),
        ) { uri ->
            if (uri != null) vm.importKeys(uri)
        }

        val importKuwoKeys = rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocument(),
        ) { uri ->
            if (uri != null) vm.importKuwoKeys(uri)
        }

        val exportLogs = rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("application/zip"),
        ) { uri ->
            if (uri != null) vm.exportLogs(uri)
        }

        Scaffold(modifier = Modifier.fillMaxSize()) { padding ->
            Box(modifier = Modifier.padding(padding).fillMaxSize()) {
                when (screen) {
                    Screen.Main -> MainScreen(
                        tasks = tasks,
                        running = running,
                        outputLabel = vm.outputTreeUri,
                        lastSkippedCount = vm.lastSkippedCount,
                        onPickFiles = { pickFiles.launch(arrayOf("*/*")) },
                        onPickDirectory = { pickDirectory.launch(null) },
                        onResume = vm::resume,
                        onCancel = vm::cancel,
                        onRetryFailed = vm::retryFailed,
                        onClearFinished = vm::clearFinished,
                        onClearFailed = vm::clearFailed,
                        onOpenSettings = { screen = Screen.Settings },
                        onOpenKeys = { screen = Screen.Keys },
                    )

                    Screen.Settings -> SettingsScreen(
                        redactLogs = vm.redactLogs,
                        allowKeyDiskCache = vm.allowKeyDiskCache,
                        onRedactLogsChange = vm::updateRedactLogs,
                        onAllowKeyDiskCacheChange = vm::updateAllowKeyDiskCache,
                        kugouClient = vm.kugouClient,
                        onKugouClientChange = vm::updateKugouClient,
                        onExportLogs = { exportLogs.launch("um-android-logs.zip") },
                        onBack = { screen = Screen.Main },
                    )

                    Screen.Keys -> KeysScreen(
                        keyStatus = vm.keyStatus,
                        keyCount = vm.keyCount,
                        kugouClient = vm.kugouClient,
                        kuwoStatus = vm.kuwoKeyStatus,
                        kuwoKeyCount = vm.kuwoKeyCount,
                        onImport = { importKeys.launch(arrayOf("*/*")) },
                        onRefresh = vm::refreshKeys,
                        onImportKuwo = { importKuwoKeys.launch(arrayOf("*/*")) },
                        onRefreshKuwo = vm::refreshKuwoKeys,
                        onBack = { screen = Screen.Main },
                    )
                }
            }
        }
    }
}
