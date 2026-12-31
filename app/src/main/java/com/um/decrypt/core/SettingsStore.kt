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

    /** 并发解密任务数，1..3，默认 1。 */
    var concurrency: Int
        get() = prefs.getInt(KEY_CONCURRENCY, 1).coerceIn(1, MAX_CONCURRENCY)
        set(value) = prefs.edit().putInt(KEY_CONCURRENCY, value.coerceIn(1, MAX_CONCURRENCY)).apply()

    /** 酷狗客户端：auto / standard / lite（PRD §5.6）。 */
    var kugouClient: String
        get() = prefs.getString(KEY_KUGOU_CLIENT, "auto") ?: "auto"
        set(value) = prefs.edit().putString(KEY_KUGOU_CLIENT, value).apply()

    /** 自动去掉文件名末尾的音质后缀 _SQ / _MQ / _HQ，默认关闭。 */
    var autoStripQualitySuffix: Boolean
        get() = prefs.getBoolean(KEY_STRIP_QUALITY, false)
        set(value) = prefs.edit().putBoolean(KEY_STRIP_QUALITY, value).apply()

    /** 密钥加密落盘开关，默认关闭（PRD §5.6）。 */
    var allowKeyDiskCache: Boolean
        get() = prefs.getBoolean(KEY_KEY_DISK, false)
        set(value) = prefs.edit().putBoolean(KEY_KEY_DISK, value).apply()

    /** 选择目录时递归扫描所有子目录，默认关闭（PRD §5.1 第一层不递归）。 */
    var recursiveScan: Boolean
        get() = prefs.getBoolean(KEY_RECURSIVE_SCAN, false)
        set(value) = prefs.edit().putBoolean(KEY_RECURSIVE_SCAN, value).apply()

    /** 在源文件所在目录输出并覆盖默认输出路径，默认关闭。 */
    var outputInSourceDir: Boolean
        get() = prefs.getBoolean(KEY_OUTPUT_IN_SOURCE_DIR, false)
        set(value) = prefs.edit().putBoolean(KEY_OUTPUT_IN_SOURCE_DIR, value).apply()

    private companion object {
        const val PREFS_NAME = "um_settings"
        const val KEY_OUTPUT_TREE = "output_tree_uri"
        const val KEY_REDACT = "redact_logs"
        const val KEY_KEY_DISK = "allow_key_disk_cache"
        const val KEY_CONCURRENCY = "concurrency"
        const val MAX_CONCURRENCY = 3
        const val KEY_KUGOU_CLIENT = "kugou_client"
        const val KEY_STRIP_QUALITY = "auto_strip_quality_suffix"
        const val KEY_RECURSIVE_SCAN = "recursive_scan"
        const val KEY_OUTPUT_IN_SOURCE_DIR = "output_in_source_dir"
    }
}
