package com.um.decrypt.core

import android.content.Context
import android.net.Uri
import com.um.decrypt.decrypt.AudioSniff
import com.um.decrypt.decrypt.DecryptorRegistry
import com.um.decrypt.model.DecryptTask
import com.um.decrypt.model.TaskState
import com.um.decrypt.output.OutputDirectoryResolver
import com.um.decrypt.output.OutputNaming
import com.um.decrypt.output.SafOutput
import com.um.decrypt.output.SourceDeleter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * 单任务执行器：识别 → 解密到临时文件 → 嗅探真实容器 → 写入 SAF。
 *
 * 解密先落 app 内部临时文件再做格式嗅探，是为了在创建输出文档之前就知道
 * 真实扩展名；临时文件在 finally 中删除，绝不留残。
 */
class DecryptEngine(
    private val context: Context,
    private val output: SafOutput,
    private val registry: DecryptorRegistry,
    private val settings: SettingsStore,
    private val outputDirResolver: OutputDirectoryResolver = OutputDirectoryResolver(),
) {

    private val outputLock = kotlinx.coroutines.sync.Mutex()

    suspend fun process(task: DecryptTask, treeUri: Uri, onProgress: (Long) -> Unit): DecryptTask =
        withContext(Dispatchers.IO) {
            val startedAt = System.currentTimeMillis()
            val inputUri = Uri.parse(task.uri)
            var temp: File? = null
            try {
                val head = readHead(inputUri, SNIFF_BYTES)
                    ?: throw UmException(ErrorCode.READ_FAILED)
                if (head.size < MIN_HEADER_BYTES) {
                    throw UmException(ErrorCode.CORRUPT_HEADER, "文件头为空或过短：${task.displayName}")
                }
                val decryptor = registry.find(head)
                    ?: throw UmException(
                        ErrorCode.UNSUPPORTED_FORMAT,
                        "不支持的格式：${task.displayName}",
                    )

                temp = File.createTempFile("um-decrypt-", ".part", context.cacheDir)
                var bytes = 0L
                context.contentResolver.openInputStream(inputUri)?.use { input ->
                    FileOutputStream(temp).use { out ->
                        bytes = decryptor.decrypt(input, out, onProgress)
                    }
                } ?: throw UmException(ErrorCode.READ_FAILED)

                val directoryUri = if (task.outputInSourceDir) {
                    val resolved = outputDirResolver.resolve(inputUri, treeUri)
                    if (resolved == Uri.EMPTY || (resolved == treeUri && treeUri == Uri.EMPTY)) {
                        throw UmException(
                            ErrorCode.OUTPUT_NOT_WRITABLE,
                            "无法解析源文件所在目录，且未设置默认输出目录：${task.displayName}",
                        )
                    }
                    if (resolved == treeUri) {
                        TaskLog.add(
                            "WARN",
                            ErrorCode.OUTPUT_NOT_WRITABLE.code,
                            "未能解析源文件所在目录，回退默认输出目录：${task.displayName}",
                        )
                    }
                    resolved
                } else {
                    treeUri
                }

                val extension = AudioSniff.extensionOrThrow(readHeadFromFile(temp, 16))
                val baseName = OutputNaming.baseNameOf(
                    task.displayName,
                    stripQualitySuffix = settings.autoStripQualitySuffix,
                )
                // 并发解密时，命名与写入必须串行，否则两个任务可能解析出同一个输出名
                val (finalName, outputUri) = try {
                    outputLock.withLock {
                        val existing = output.existingNames(directoryUri)
                        val name = if (task.overwrite) {
                            "$baseName.$extension"
                        } else {
                            OutputNaming.resolve(baseName, extension) { it in existing }
                        }
                        val uri = output.write(directoryUri, name, mimeOf(extension), temp, task.overwrite)
                        name to uri
                    }
                } catch (e: Exception) {
                    throw ErrorCode.fromOutputFailure(e)
                }

                if (task.deleteSource) {
                    val deleted = SourceDeleter.delete(context, task.uri)
                    TaskLog.add(
                        if (deleted) "INFO" else "WARN",
                        if (deleted) "-" else ErrorCode.OUTPUT_NOT_WRITABLE.code,
                        if (deleted) "已删除源文件：${task.displayName}" else "源文件删除失败：${task.displayName}",
                    )
                }

                task.copy(
                    state = TaskState.SUCCESS,
                    errorCode = null,
                    errorMessage = null,
                    outputName = finalName,
                    outputUri = outputUri.toString(),
                    bytesWritten = bytes,
                    durationMs = System.currentTimeMillis() - startedAt,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: UmException) {
                task.copy(
                    state = TaskState.FAILED,
                    errorCode = e.errorCode.code,
                    errorMessage = e.message,
                    durationMs = System.currentTimeMillis() - startedAt,
                )
            } catch (e: Exception) {
                val code = ErrorCode.fromThrowable(e)
                task.copy(
                    state = TaskState.FAILED,
                    errorCode = code.code,
                    errorMessage = if (e is SecurityException) {
                        "SAF 授权已失效，请重新导入该文件"
                    } else {
                        e.message ?: code.message
                    },
                    durationMs = System.currentTimeMillis() - startedAt,
                )
            } finally {
                temp?.delete()
            }
        }

    private fun readHead(uri: Uri, count: Int): ByteArray? =
        context.contentResolver.openInputStream(uri)?.use { input ->
            val buffer = ByteArray(count)
            var read = 0
            while (read < count) {
                val n = input.read(buffer, read, count - read)
                if (n < 0) break
                read += n
            }
            if (read == 0) null else buffer.copyOf(read)
        }

    private fun readHeadFromFile(file: File, count: Int): ByteArray =
        file.inputStream().use { input ->
            val buffer = ByteArray(count)
            var read = 0
            while (read < count) {
                val n = input.read(buffer, read, count - read)
                if (n < 0) break
                read += n
            }
            buffer.copyOf(read)
        }

    private fun mimeOf(extension: String): String = when (extension) {
        "mp3" -> "audio/mpeg"
        "flac" -> "audio/flac"
        "ogg" -> "audio/ogg"
        "wav" -> "audio/wav"
        "m4a" -> "audio/mp4"
        "aac" -> "audio/aac"
        else -> "application/octet-stream"
    }

    private companion object {
        // 必须 >= 0x4C：KGG 判定要读 0x44 的 idLength，64 字节不够会误判成"不支持"。
        const val SNIFF_BYTES = 1024
        const val MIN_HEADER_BYTES = 8
    }
}
