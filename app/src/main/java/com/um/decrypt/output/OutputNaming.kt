package com.um.decrypt.output

/**
 * 输出命名策略（PRD §5.5）。
 *
 * - 去掉加密后缀，只保留原曲名
 * - 可选去掉音质后缀（`_SQ` / `_MQ` / `_HQ`），默认关闭，由全局设置控制
 * - 默认平铺，不保留目录结构
 * - 重名时追加 ` (1)`、` (2)`……，且必须与目标目录中已存在的文件查重
 */
object OutputNaming {

    /** 双扩展名要先于单后缀判断，否则 `.kgm.flac` 会被当成 `.flac`。 */
    private val DOUBLE_SUFFIXES = listOf(".kgm.flac", ".kgg.flac", ".kwm.flac", ".mgg.flac")

    private val ENCRYPTED_SUFFIXES = listOf(
        ".ncm", ".kgm", ".kgma", ".vpr", ".kge", ".kwm", ".kgg", ".mgg", ".mflac",
    )

    /** 需要去掉的音质后缀，仅在文件名末尾匹配、忽略大小写。 */
    private val QUALITY_SUFFIXES = listOf("_SQ", "_MQ", "_HQ")

    /**
     * 从原始文件名得到输出曲名（不含扩展名）。
     *
     * @param stripQualitySuffix true 时去掉末尾的 `_SQ` / `_MQ` / `_HQ`
     */
    fun baseNameOf(fileName: String, stripQualitySuffix: Boolean = false): String {
        val lower = fileName.lowercase()
        val stripped = when {
            DOUBLE_SUFFIXES.any { lower.endsWith(it) } ->
                fileName.dropLast(DOUBLE_SUFFIXES.first { lower.endsWith(it) }.length)

            ENCRYPTED_SUFFIXES.any { lower.endsWith(it) } ->
                fileName.dropLast(ENCRYPTED_SUFFIXES.first { lower.endsWith(it) }.length)

            else -> fileName.substringBeforeLast('.', fileName)
        }
        return if (stripQualitySuffix) stripQuality(stripped) else stripped
    }

    private fun stripQuality(name: String): String {
        for (suffix in QUALITY_SUFFIXES) {
            if (name.endsWith(suffix, ignoreCase = true)) {
                return name.dropLast(suffix.length).trimEnd()
            }
        }
        return name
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
