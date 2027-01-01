package com.um.decrypt.core

/** 从 CHANGELOG.md 中提取当前版本对应的段落，供「关于」页展示。 */
fun currentVersionNotes(changelog: String, version: String): String {
    val heading = "## $version"
    var found = false
    val out = StringBuilder()
    for (line in changelog.lineSequence()) {
        if (!found) {
            val trimmed = line.trim()
            if (trimmed == heading || trimmed.startsWith("$heading ")) found = true
            continue
        }
        if (line.startsWith("## ")) break
        out.append(line).append('\n')
    }
    return out.toString().trim()
}
