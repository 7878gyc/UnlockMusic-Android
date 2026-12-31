package com.um.decrypt.core

import com.um.decrypt.model.EncryptedFormat

/** SAF 目录中的一个子项（纯数据，便于 JVM 单测）。 */
data class SafChild(
    val documentId: String,
    val displayName: String,
    val isDirectory: Boolean,
)

/** 命中可解密格式的子项。 */
data class SafMatch(
    val documentId: String,
    val displayName: String,
)

data class SafScanResult(
    val matched: List<SafMatch> = emptyList(),
    val skippedFiles: Int = 0,
    val skippedDirs: Int = 0,
    val truncated: Boolean = false,
)

/**
 * SAF 目录导入扫描（纯逻辑）。
 *
 * `recursive = false` 时只列根目录第一层（PRD §5.1）；`true` 时 BFS 遍历所有子目录。
 * 用 visited 集合防止 provider 返回环路，并限制目录/文件数量避免超大目录树卡死 UI。
 */
class SafDirectoryScanner(
    private val listChildren: (String) -> List<SafChild>,
    private val isSupported: (String) -> Boolean = { EncryptedFormat.fromFileName(it) != null },
) {

    fun scan(
        rootId: String,
        recursive: Boolean,
        maxDirs: Int = DEFAULT_MAX_DIRS,
        maxFiles: Int = DEFAULT_MAX_FILES,
    ): SafScanResult {
        if (rootId.isBlank()) return SafScanResult()

        val visited = HashSet<String>()
        val queue = ArrayDeque<String>()
        queue.addLast(rootId)
        val matched = ArrayList<SafMatch>()
        var skippedFiles = 0
        var skippedDirs = 0
        var dirsVisited = 0
        var truncated = false

        while (queue.isNotEmpty()) {
            val dirId = queue.removeFirst()
            if (!visited.add(dirId)) continue
            if (dirsVisited >= maxDirs) {
                truncated = true
                skippedDirs += queue.size + 1
                queue.clear()
                break
            }
            dirsVisited++

            val children = runCatching { listChildren(dirId) }.getOrDefault(emptyList())
            for (child in children) {
                if (child.documentId.isBlank()) continue
                if (child.isDirectory) {
                    if (recursive) {
                        if (child.documentId !in visited) queue.addLast(child.documentId)
                    } else {
                        skippedDirs++
                    }
                } else if (isSupported(child.displayName)) {
                    if (matched.size >= maxFiles) {
                        truncated = true
                    } else {
                        matched.add(SafMatch(child.documentId, child.displayName))
                    }
                } else {
                    skippedFiles++
                }
            }
        }

        return SafScanResult(matched, skippedFiles, skippedDirs, truncated)
    }

    private companion object {
        const val DEFAULT_MAX_DIRS = 500
        const val DEFAULT_MAX_FILES = 5000
    }
}
