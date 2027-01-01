package com.um.decrypt.core

import org.junit.Assert.assertEquals
import org.junit.Test

class ChangelogNotesTest {

    @Test
    fun `extracts current version section only`() {
        val changelog = """
            # 更新日志

            ## 1.0.0 (2027-01-01)

            ### 功能介绍

            - 多格式解密

            ## 0.9.0 (2026-12-01)

            - 旧版本
        """.trimIndent()
        val notes = currentVersionNotes(changelog, "1.0.0")
        assertEquals("### 功能介绍\n\n- 多格式解密", notes)
    }

    @Test
    fun `returns empty when version missing`() {
        assertEquals("", currentVersionNotes("## 1.0.0\n内容", "2.0.0"))
    }

    @Test
    fun `last section runs to end of file`() {
        val notes = currentVersionNotes("## 1.0.0\n第一行\n\n第二行", "1.0.0")
        assertEquals("第一行\n\n第二行", notes)
    }
}
