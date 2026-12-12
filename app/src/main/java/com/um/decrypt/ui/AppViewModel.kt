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

    fun setOutputTree(uri: Uri) {
        container.settings.outputTreeUri = uri.toString()
        outputTreeUri = uri.toString()
    }

    fun importDocuments(uris: List<Uri>) {
        val context = getApplication<Application>()
        val resolver = context.contentResolver
        var skipped = 0
        val newTasks = uris.mapNotNull { uri ->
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
}
