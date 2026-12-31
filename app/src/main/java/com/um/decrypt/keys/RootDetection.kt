package com.um.decrypt.keys

/** 已识别的 root 管理器类型（用于引导页与设置页展示，不参与功能差异）。 */
enum class RootManager(val label: String) {
    KERNELSU("KernelSU"),
    SUKISU("SukiSU"),
    MAGISK("Magisk / 面具"),
    UNKNOWN("未识别的 root 管理器"),
}

/** Root 授权检测结果（纯数据，便于单测与 UI 展示）。 */
sealed interface RootDetection {
    data class Granted(val manager: RootManager, val detail: String) : RootDetection
    data class Denied(val reason: RootFailureReason, val detail: String) : RootDetection
}

/**
 * 根据 root shell 的探测输出识别管理器（纯逻辑）。
 *
 * 判定顺序 SukiSU → KernelSU → Magisk：SukiSU 基于 KernelSU，输出里常同时出现两者。
 */
object RootManagerClassifier {

    fun classify(output: String): RootManager {
        val text = output.lowercase()
        return when {
            text.contains("sukisu") -> RootManager.SUKISU
            text.contains("kernelsu") || text.contains("ksu") -> RootManager.KERNELSU
            text.contains("magisk") -> RootManager.MAGISK
            else -> RootManager.UNKNOWN
        }
    }
}

/** 把 root 失败原因转成面向用户的说明。 */
fun RootFailureReason.describe(): String = when (this) {
    RootFailureReason.DENIED -> "未获得 root 授权，或设备未安装可用的 su"
    RootFailureReason.PATH_MISSING -> "找不到 su 或相关路径"
    RootFailureReason.UNREADABLE -> "root 授权可用，但探测命令执行失败"
    RootFailureReason.TIMEOUT -> "等待 root 授权超时，请查看弹窗是否被遮挡后重试"
}
