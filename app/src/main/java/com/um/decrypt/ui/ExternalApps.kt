package com.um.decrypt.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast

/**
 * 对已解密文件的四个外部动作。
 *
 * 全部使用系统 Intent（原生 API），不引入任何第三方 SDK：
 * - 播放：ACTION_VIEW + 指定 SaltPlayer 包名，未安装则回退到系统选择器
 * - Lyrico / MusicTag：ACTION_VIEW + 指定包名，未安装则回退到该 App 的启动入口
 * - 分享：ACTION_SEND + EXTRA_STREAM
 */
object ExternalApps {

    private const val SALT_PLAYER = "com.salt.music"
    private const val LYRICO = "com.lonx.lyrico"
    private const val MUSIC_TAG = "com.xjcheng.musictageditor"

    fun play(context: Context, uri: Uri, mime: String) {
        val intent = viewIntent(uri, mime)
        if (startTargeted(context, intent, SALT_PLAYER)) return

        val chooser = Intent.createChooser(intent, "播放方式")
        runCatching { context.startActivity(chooser) }
            .onFailure { toast(context, "没有可用的播放器") }
    }

    fun editTags(context: Context, uri: Uri, mime: String, target: TagEditor) {
        val intent = viewIntent(uri, mime)
        if (startTargeted(context, intent, target.packageName)) return

        if (launchMain(context, target.packageName)) {
            toast(context, "已打开${target.label}，请在其中选择文件")
            return
        }
        toast(context, "未安装${target.label}")
    }

    fun share(context: Context, uri: Uri, mime: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching { context.startActivity(Intent.createChooser(intent, "分享")) }
            .onFailure { toast(context, "没有可用的分享目标") }
    }

    private fun viewIntent(uri: Uri, mime: String): Intent =
        Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

    /** 先尝试锁定目标包名；目标不存在时返回 false，由调用方回退。 */
    private fun startTargeted(context: Context, baseIntent: Intent, packageName: String): Boolean {
        val targeted = Intent(baseIntent).setPackage(packageName)
        if (context.packageManager.resolveActivity(targeted, 0) == null) return false
        return runCatching {
            context.startActivity(targeted)
            true
        }.getOrDefault(false)
    }

    private fun launchMain(context: Context, packageName: String): Boolean {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    private fun toast(context: Context, message: String) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    enum class TagEditor(val label: String, val packageName: String) {
        LYRICO("Lyrico", ExternalApps.LYRICO),
        MUSIC_TAG("MusicTag", ExternalApps.MUSIC_TAG),
    }
}
