package com.um.decrypt.keys

/** 酷狗客户端变体（PRD §4.3）。 */
enum class KugouClient(val packageName: String) {
    STANDARD("com.kugou.android"),
    LITE("com.kugou.android.lite"),
    ;

    val mmkvPath: String
        get() = "/data/data/$packageName/files/mmkv/mggkey_multi_process"

    /** 挂载命名空间被遮蔽时使用的镜像路径。 */
    val mirrorMmkvPath: String
        get() = "/data_mirror/data_ce/null/0/$packageName/files/mmkv/mggkey_multi_process"

    companion object {
        fun fromSetting(value: String?): KugouClient? = when (value) {
            "standard" -> STANDARD
            "lite" -> LITE
            else -> null
        }

        /** 自动模式下按顺序尝试的顺序。 */
        val AUTO_ORDER: List<KugouClient> = listOf(STANDARD, LITE)
    }
}
