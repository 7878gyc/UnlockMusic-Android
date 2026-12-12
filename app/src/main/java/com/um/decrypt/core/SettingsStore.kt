package com.um.decrypt.core

import android.content.Context

/** 设置项（PRD §5.9）。M1 只有输出目录与日志相关开关。 */
class SettingsStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var outputTreeUri: String?
        get() = prefs.getString(KEY_OUTPUT_TREE, null)
        set(value) = prefs.edit().putString(KEY_OUTPUT_TREE, value).apply()

    /** 日志导出默认脱敏（PRD §5.7）。 */
    var redactLogs: Boolean
        get() = prefs.getBoolean(KEY_REDACT, true)
        set(value) = prefs.edit().putBoolean(KEY_REDACT, value).apply()

    /** 酷狗客户端：auto / standard / lite（PRD §5.6）。 */
    var kugouClient: String
        get() = prefs.getString(KEY_KUGOU_CLIENT, "auto") ?: "auto"
        set(value) = prefs.edit().putString(KEY_KUGOU_CLIENT, value).apply()

    /** 密钥加密落盘开关，默认关闭（PRD §5.6）。 */
    var allowKeyDiskCache: Boolean
        get() = prefs.getBoolean(KEY_KEY_DISK, false)
        set(value) = prefs.edit().putBoolean(KEY_KEY_DISK, value).apply()

    private companion object {
        const val PREFS_NAME = "um_settings"
        const val KEY_OUTPUT_TREE = "output_tree_uri"
        const val KEY_REDACT = "redact_logs"
        const val KEY_KEY_DISK = "allow_key_disk_cache"
        const val KEY_KUGOU_CLIENT = "kugou_client"
    }
}
