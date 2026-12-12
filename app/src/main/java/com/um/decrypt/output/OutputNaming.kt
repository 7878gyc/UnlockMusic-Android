package com.um.decrypt.output

/**
 * 输出命名策略（PRD §5.5）。
 *
 * - 去掉加密后缀，只保留原曲名
 * - 默认平铺，不保留目录结构
 * - 重名时追加 ` (1)`、` (2)`……，且必须与目标目录中已存在的文件查重
 */
object OutputNaming {

    /** 双扩展名要先于单后缀判断，否则 `.kgm.flac` 会被当成 `.flac`。 */
    private val DOUBLE_SUFFIXES = listOf(".kgm.flac", ".kgg.flac", ".kwm.flac", ".mgg.flac")

    private val ENCRYPTED_SUFFIXES = listOf(
        ".ncm", ".kgm", ".kgma", ".vpr", ".kge", ".kwm", ".kgg", ".mgg", ".mflac",
    )

    /** 从原始文件名得到输出曲名（不含扩展名）。 */
    fun baseNameOf(fileName: String): String {
        val lower = fileName.lowercase()
        for (suffix in DOUBLE_SUFFIXES) {
            if (lower.endsWith(suffix)) return fileName.dropLast(suffix.length)
        }
        for (suffix in ENCRYPTED_SUFFIXES) {
            if (lower.endsWith(suffix)) return fileName.dropLast(suffix.length)
        }
        return fileName.substringBeforeLast('.', fileName)
    }

    /**
     * 确定最终输出文件名。
     *
     * @param desiredBase 曲名
     * @param extension 目标容器扩展名，不带点
     * @param exists 判断目标目录中是否已存在同名文件
     */
    fun resolve(desiredBase: String, extension: String, exists: (String) -> Boolean): String {
        val base = desiredBase.trim().ifEmpty { "untitled" }
        val first = "$base.$extension"
        if (!exists(first)) return first

        var index = 1
        while (index < MAX_ATTEMPTS) {
            val candidate = "$base ($index).$extension"
            if (!exists(candidate)) return candidate
            index++
        }
        return "$base ($index).$extension"
    }

    private const val MAX_ATTEMPTS = 10_000
}
