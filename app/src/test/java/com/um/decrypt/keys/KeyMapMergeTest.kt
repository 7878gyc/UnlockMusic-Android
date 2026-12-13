package com.um.decrypt.keys

import org.junit.Assert.assertEquals
import org.junit.Test

class KeyMapMergeTest {

    @Test
    fun `merges new entries and counts added`() {
        val old = mapOf("a" to "1", "b" to "2")
        val fresh = mapOf("c" to "3")
        val (merged, result) = KeyMapMerge.merge(old, fresh)

        assertEquals(3, merged.size)
        assertEquals(1, result.added)
        assertEquals(0, result.overwritten)
        assertEquals(3, result.total)
        assertEquals("3", merged["c"])
    }

    @Test
    fun `overwrites changed value and counts it`() {
        val old = mapOf("a" to "1", "b" to "2")
        val fresh = mapOf("a" to "9")
        val (merged, result) = KeyMapMerge.merge(old, fresh)

        assertEquals("9", merged["a"])
        assertEquals("2", merged["b"])
        assertEquals(0, result.added)
        assertEquals(1, result.overwritten)
        assertEquals(2, result.total)
    }

    @Test
    fun `keeps old entries that are missing from fresh read`() {
        val old = mapOf("old-only" to "x")
        val fresh = mapOf("new" to "y")
        val (merged, _) = KeyMapMerge.merge(old, fresh)

        assertEquals(2, merged.size)
        assertEquals("x", merged["old-only"])
        assertEquals("y", merged["new"])
    }

    @Test
    fun `identical value is not counted as changed`() {
        val old = mapOf("a" to "1")
        val fresh = mapOf("a" to "1")
        val (_, result) = KeyMapMerge.merge(old, fresh)

        assertEquals(0, result.added)
        assertEquals(0, result.overwritten)
        assertEquals(1, result.total)
    }

    @Test
    fun `handles null previous cache`() {
        val (merged, result) = KeyMapMerge.merge(null, mapOf("a" to "1"))
        assertEquals(1, merged.size)
        assertEquals(1, result.added)
    }

    @Test
    fun `describe is human readable`() {
        assertEquals("无变化，共 2 条", KeyMergeResult(0, 0, 2).describe())
        assertEquals("新增 1 条，共 3 条", KeyMergeResult(1, 0, 3).describe())
        assertEquals("更新 2 条，共 3 条", KeyMergeResult(0, 2, 3).describe())
        assertEquals("新增 1 条、更新 2 条，共 5 条", KeyMergeResult(1, 2, 5).describe())
    }
}
