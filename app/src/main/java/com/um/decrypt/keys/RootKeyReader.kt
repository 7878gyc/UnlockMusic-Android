package com.um.decrypt.keys

import com.um.decrypt.core.TaskLog
import java.util.concurrent.TimeUnit

/** root 读取失败的分类，用于稳定映射 E2001 / E2002 / E2003。 */
enum class RootFailureReason {
    /** 未获得 root 授权或 su 不可用 → E2001。 */
    DENIED,

    /** 密钥路径不存在 → E2002。 */
    PATH_MISSING,

    /** 路径存在但不可读（SELinux/权限/空内容）→ E2003。 */
    UNREADABLE,

    /** 读取超时 → E2003。 */
    TIMEOUT,
}

data class RootReadResult(val bytes: ByteArray, val method: String)

sealed interface RootReadOutcome {
    data class Ok(val result: RootReadResult) : RootReadOutcome
    data class Err(val reason: RootFailureReason, val detail: String) : RootReadOutcome
}

/** 三级回退中取更严重的失败原因：DENIED > UNREADABLE > TIMEOUT > PATH_MISSING。 */
internal fun worseReason(current: RootFailureReason?, candidate: RootFailureReason): RootFailureReason {
    if (current == null) return candidate
    val rank = { r: RootFailureReason ->
        when (r) {
            RootFailureReason.DENIED -> 3
            RootFailureReason.UNREADABLE -> 2
            RootFailureReason.TIMEOUT -> 1
            RootFailureReason.PATH_MISSING -> 0
        }
    }
    return if (rank(candidate) > rank(current)) candidate else current
}

/** 把 shell 输出分类为稳定的 root 失败原因（纯逻辑，可直接单测）。 */
object RootFailureClassifier {

    fun classify(exitCode: Int, stdout: String, stderr: String, timedOut: Boolean): RootFailureReason {
        if (timedOut) return RootFailureReason.TIMEOUT
        val text = "$stderr\n$stdout".lowercase()
        val catError = text.contains("cat:")

        // su 自身失败（未授权、su 不存在、nsenter 不存在）优先判定为 E2001。
        if (text.contains("su:") ||
            text.contains("not authorized") ||
            (text.contains("permission denied") && !catError)
        ) {
            return RootFailureReason.DENIED
        }
        if (text.contains("no such file or directory") ||
            text.contains("cannot stat") ||
            text.contains("does not exist")
        ) {
            return RootFailureReason.PATH_MISSING
        }
        if ((catError && text.contains("permission denied")) ||
            text.contains("operation not permitted") ||
            text.contains("avc:") ||
            text.contains("access denied")
        ) {
            return RootFailureReason.UNREADABLE
        }
        if (exitCode == 0 && stdout.isEmpty()) return RootFailureReason.UNREADABLE
        return if (exitCode == 0) RootFailureReason.UNREADABLE else RootFailureReason.DENIED
    }
}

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
 * 3. `su -M -c 'cat /data_mirror/data_ce/null/0/…'`
 */
class RootKeyReader {

    /** 带失败原因的读取：让上层区分 E2001 / E2002 / E2003。 */
    fun readDetailed(path: String, mirrorPath: String, label: String): RootReadOutcome {
        val attempts = listOf(
            "su -M -c" to "cat $path",
            "su -c" to "nsenter --mount=/proc/1/ns/mnt cat $path",
            "su -M -c" to "cat $mirrorPath",
        )
        var worst: RootReadOutcome.Err? = null
        for ((suArgs, shellCommand) in attempts) {
            when (val outcome = runCommand(suArgs, shellCommand)) {
                is RootReadOutcome.Ok -> {
                    TaskLog.add("INFO", "-", "root 读取成功：$label（${outcome.result.method}）")
                    return outcome
                }
                is RootReadOutcome.Err -> {
                    if (worst == null || worseReason(worst.reason, outcome.reason) == outcome.reason) {
                        worst = outcome
                    }
                }
            }
        }
        val failure = worst ?: RootReadOutcome.Err(RootFailureReason.DENIED, "无可用读取路径")
        TaskLog.add("WARN", failure.reason.code, "root 读取失败：$label（${failure.detail}）")
        return failure
    }

    fun read(variant: KugouClient): RootReadOutcome =
        readDetailed(variant.mmkvPath, variant.mirrorMmkvPath, variant.name)

    /** 只读探测：`su -M -c id` 是否成功。 */
    fun probe(): Boolean = probeDetailed() == null

    /** 探测失败时返回具体原因，成功返回 null。 */
    fun probeDetailed(): RootFailureReason? =
        (runCommand("su -M -c", "id") as? RootReadOutcome.Err)?.reason

    /**
     * 引导页的 root 授权检测：只执行只读命令（id / command -v / 目录存在性检查）。
     *
     * 依次尝试 `su -M -c` 与 `su -c`，兼容 KernelSU、Magisk（面具）与 SukiSU；
     * 只有 `-M` 不被支持时才回退普通 `su -c`，避免未授权时重复弹出授权窗口。
     */
    fun detectRoot(): RootDetection {
        val script = buildString {
            append("id")
            append("; command -v magisk >/dev/null 2>&1 && echo magisk:$(magisk -v 2>/dev/null)")
            append("; command -v ksud >/dev/null 2>&1 && echo ksud:$(ksud -V 2>/dev/null)")
            append("; [ -e /data/adb/sukisu ] && echo dir:sukisu")
            append("; [ -e /data/adb/ksu ] && echo dir:ksu")
            append("; [ -e /data/adb/magisk ] && echo dir:magisk")
            append("; true")
        }
        var worst: RootReadOutcome.Err? = null
        for (suArgs in listOf("su -M -c", "su -c")) {
            when (val outcome = runCommand(suArgs, script)) {
                is RootReadOutcome.Ok -> {
                    val text = outcome.result.bytes.toString(Charsets.UTF_8)
                    if (!UID_ZERO.containsMatchIn(text)) {
                        return RootDetection.Denied(RootFailureReason.DENIED, "su 返回的 uid 不是 0")
                    }
                    return RootDetection.Granted(RootManagerClassifier.classify(text), outcome.result.method)
                }
                is RootReadOutcome.Err -> {
                    if (worst == null || worseReason(worst.reason, outcome.reason) == outcome.reason) {
                        worst = outcome
                    }
                    val flagUnsupported = outcome.detail.contains("option", ignoreCase = true) ||
                        outcome.detail.contains("usage", ignoreCase = true)
                    if (outcome.reason == RootFailureReason.DENIED && !flagUnsupported) break
                }
            }
        }
        val failure = worst ?: RootReadOutcome.Err(RootFailureReason.DENIED, "未获得 root 授权")
        TaskLog.add("WARN", failure.reason.code, "root 授权检测失败（${failure.detail}）")
        return RootDetection.Denied(failure.reason, failure.detail)
    }

    private fun runCommand(suArgs: String, shellCommand: String): RootReadOutcome {
        val process = try {
            val args = suArgs.split(" ") + listOf(shellCommand)
            ProcessBuilder(args).start()
        } catch (e: Exception) {
            val reason = if (e.message?.contains("Permission denied", true) == true) {
                RootFailureReason.DENIED
            } else {
                RootFailureReason.UNREADABLE
            }
            return RootReadOutcome.Err(reason, "启动 su 失败：${e.message ?: e.javaClass.simpleName}")
        }

        // stderr / stdout 分别抽干，避免管道写满导致子进程阻塞
        var stdout = ByteArray(0)
        var stderr = ""
        val stdoutThread = Thread {
            stdout = runCatching { process.inputStream.use { it.readBytes() } }.getOrDefault(ByteArray(0))
        }.apply { isDaemon = true }
        val stderrThread = Thread {
            stderr = runCatching {
                process.errorStream.use { it.readBytes().toString(Charsets.UTF_8) }
            }.getOrDefault("")
        }.apply { isDaemon = true }
        stdoutThread.start()
        stderrThread.start()

        val finished = try {
            process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            process.destroyForcibly()
            return RootReadOutcome.Err(RootFailureReason.TIMEOUT, "等待 su 进程中断")
        }
        if (!finished) {
            process.destroyForcibly()
            process.waitFor(2, TimeUnit.SECONDS)
            stdoutThread.join(500)
            stderrThread.join(500)
            return RootReadOutcome.Err(RootFailureReason.TIMEOUT, "root 读取超时（${TIMEOUT_SECONDS}s）")
        }
        stdoutThread.join(1_000)
        stderrThread.join(1_000)
        val exitCode = process.exitValue()
        val reason = RootFailureClassifier.classify(exitCode, stdout.toString(Charsets.UTF_8), stderr, false)
        return if (exitCode == 0 && stdout.isNotEmpty()) {
            RootReadOutcome.Ok(RootReadResult(stdout, suArgs))
        } else {
            RootReadOutcome.Err(reason, stderr.trim().ifEmpty { "exit=$exitCode" })
        }
    }

    private val RootFailureReason.code: String
        get() = when (this) {
            RootFailureReason.DENIED -> "E2001"
            RootFailureReason.PATH_MISSING -> "E2002"
            RootFailureReason.UNREADABLE, RootFailureReason.TIMEOUT -> "E2003"
        }

    private companion object {
        const val TIMEOUT_SECONDS = 15L
        val UID_ZERO = Regex("""\buid=0\b""")
    }
}
