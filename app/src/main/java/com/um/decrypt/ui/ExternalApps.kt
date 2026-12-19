package com.um.decrypt.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast

/**
 * 对已解密文件的四个外部动作。
 *
 * 全部使用系统 Intent（原生 API），不引入任何第三方 SDK：
 * - 播放：ACTION_VIEW + 指定 SaltPlayer 包名，未安装则回退到系统选择器
 * - Lyrico / MusicTag：ACTION_VIEW（编辑需写权限）→ ACTION_SEND → 启动主界面
 * - 分享：ACTION_SEND + EXTRA_STREAM
 *
 * 注意：Android 11+ 包可见性过滤会让 `resolveActivity` / `getLaunchIntentForPackage`
 * 对未在 `<queries>` 声明的包返回 null，所以这里**不做预检**，直接 startActivity 并捕获
 * ActivityNotFoundException；同时 manifest 已声明三个包与 VIEW/SEND 意图。
 */
object ExternalApps {

    private const val SALT_PLAYER_PKG = "com.salt.music"
    private const val LYRICO_PKG = "com.lonx.lyrico"
    private const val MUSIC_TAG_PKG = "com.xjcheng.musictageditor"

    fun play(context: Context, uri: Uri, mime: String) {
        val intent = viewIntent(uri, mime, grantWrite = false)
        if (tryStart(context, Intent(intent).setPackage(SALT_PLAYER_PKG))) return
        if (tryStartChooser(context, intent, "播放方式")) return
        toast(context, "没有可用的播放器")
    }

    fun editTags(context: Context, uri: Uri, mime: String, target: TagEditor) {
        // 标签编辑需要回写文件，必须同时授予写权限
        val view = viewIntent(uri, mime, grantWrite = true)
        if (tryStart(context, Intent(view).setPackage(target.packageName))) return

        val send = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }
        if (tryStart(context, Intent(send).setPackage(target.packageName))) return

        if (launchMain(context, target.packageName)) {
            toast(context, "已打开${target.label}，请在应用内选择文件")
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
        if (!tryStartChooser(context, intent, "分享")) {
            toast(context, "没有可用的分享目标")
        }
    }

    private fun viewIntent(uri: Uri, mime: String, grantWrite: Boolean): Intent =
        Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (grantWrite) addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }

    private fun tryStart(context: Context, intent: Intent): Boolean = try {
        context.startActivity(intent)
        true
    } catch (e: ActivityNotFoundException) {
        false
    } catch (e: SecurityException) {
        false
    }

    private fun tryStartChooser(context: Context, intent: Intent, title: String): Boolean = try {
        context.startActivity(Intent.createChooser(intent, title))
        true
    } catch (e: ActivityNotFoundException) {
        false
    } catch (e: SecurityException) {
        false
    }

    private fun launchMain(context: Context, packageName: String): Boolean {
        val intent = runCatching { context.packageManager.getLaunchIntentForPackage(packageName) }
            .getOrNull() ?: return false
        return tryStart(context, intent)
    }

    private fun toast(context: Context, message: String) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    enum class TagEditor(val label: String, val packageName: String) {
        LYRICO("Lyrico", LYRICO_PKG),
        MUSIC_TAG("MusicTag", MUSIC_TAG_PKG),
    }
}
