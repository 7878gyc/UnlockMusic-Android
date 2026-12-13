package com.um.decrypt.keys

import com.um.decrypt.core.TaskLog
import java.util.concurrent.TimeUnit

/**
 * 通过 root 读取其他应用私有目录中的文件。
 *
 * 只执行**只读**命令（`cat`），绝不写入、移动或删除任何文件；
 * 读到的字节只存在于内存中，不落盘。
 *
 * Android 11+ 每个应用有独立挂载命名空间，普通 `su` 会看到被遮蔽的目录，
 * 因此按 PRD §5.6 的三级回退依次尝试：
 * 1. `su -M -c 'cat …'`（KernelSU 的 mount-master）
 * 2. `su -c 'nsenter --mount=/proc/1/ns/mnt cat …'`
 * 3. 直接读 `/data_mirror/data_ce/null/0/…`
 */
class RootKeyReader {

    data class Result(val bytes: ByteArray, val method: String)

    /** 读取任意绝对路径；返回 null 表示三条路径都失败。 */
    fun readFile(path: String, mirrorPath: String, label: String): Result? {
        val attempts = listOf(
            "su -M -c" to "cat $path",
            "su -c" to "nsenter --mount=/proc/1/ns/mnt cat $path",
            "su -M -c" to "cat $mirrorPath",
        )
        for ((suArgs, shellCommand) in attempts) {
            val bytes = runCommand(suArgs, shellCommand) ?: continue
            if (bytes.isNotEmpty()) {
                TaskLog.add("INFO", "-", "root 读取成功：$label（$suArgs）")
                return Result(bytes, suArgs)
            }
        }
        TaskLog.add("WARN", "E2003", "root 读取失败：$label")
        return null
    }

    fun read(variant: KugouClient): Result? =
        readFile(variant.mmkvPath, variant.mirrorMmkvPath, variant.name)

    /** 只读探测：`su -M -c id` 是否成功。 */
    fun probe(): Boolean {
        val bytes = runCommand("su -M -c", "id")
        return bytes != null && bytes.isNotEmpty()
    }

    private fun runCommand(suArgs: String, shellCommand: String): ByteArray? {
        return try {
            val args = suArgs.split(" ") + listOf(shellCommand)
            val process = ProcessBuilder(args).start()

            // stderr 单独抽干，避免管道写满导致子进程阻塞
            Thread {
                runCatching { process.errorStream.use { it.readBytes() } }
            }.apply {
                isDaemon = true
                start()
            }

            val watchdog = Thread {
                if (!process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                    process.destroyForcibly()
                }
            }.apply {
                isDaemon = true
                start()
            }

            val bytes = process.inputStream.use { it.readBytes() }
            watchdog.join(1_000)
            if (process.exitValue() != 0) null else bytes
        } catch (e: Exception) {
            if (e is InterruptedException) Thread.currentThread().interrupt()
            null
        }
    }

    private companion object {
        const val TIMEOUT_SECONDS = 15L
    }
}
