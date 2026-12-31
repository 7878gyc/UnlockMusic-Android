package com.um.decrypt.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SafDirectoryScannerTest {

    private val tree = mapOf(
        "root" to listOf(
            SafChild("root/a.ncm", "a.ncm", false),
            SafChild("root/readme.txt", "readme.txt", false),
            SafChild("root/sub1", "sub1", true),
            SafChild("root/sub2", "sub2", true),
        ),
        "root/sub1" to listOf(
            SafChild("root/sub1/b.kgg", "b.kgg", false),
            SafChild("root/sub1/deep", "deep", true),
        ),
        "root/sub1/deep" to listOf(
            SafChild("root/sub1/deep/c.kwm", "c.kwm", false),
        ),
        "root/sub2" to listOf(
            SafChild("root/sub2/d.flac", "d.flac", false),
        ),
    )

    private fun scanner() = SafDirectoryScanner(listChildren = { tree[it].orEmpty() })

    @Test
    fun `non recursive scans only first level`() {
        val result = scanner().scan("root", recursive = false)

        assertEquals(listOf("root/a.ncm"), result.matched.map { it.documentId })
        assertEquals(1, result.skippedFiles)
        assertEquals(2, result.skippedDirs)
        assertFalse(result.truncated)
    }

    @Test
    fun `recursive scans all nested directories`() {
        val result = scanner().scan("root", recursive = true)

        assertEquals(
            listOf("root/a.ncm", "root/sub1/b.kgg", "root/sub2/d.flac", "root/sub1/deep/c.kwm"),
            result.matched.map { it.documentId },
        )
        assertEquals(1, result.skippedFiles)
        assertEquals(0, result.skippedDirs)
        assertFalse(result.truncated)
    }

    @Test
    fun `cycle in directory graph does not loop forever`() {
        val cyclic = mapOf(
            "root" to listOf(SafChild("root/sub", "sub", true), SafChild("root/a.ncm", "a.ncm", false)),
            "root/sub" to listOf(SafChild("root", "root", true), SafChild("root/sub/b.kgg", "b.kgg", false)),
        )
        val result = SafDirectoryScanner(listChildren = { cyclic[it].orEmpty() }).scan("root", recursive = true)

        assertEquals(listOf("root/a.ncm", "root/sub/b.kgg"), result.matched.map { it.documentId })
        assertFalse(result.truncated)
    }

    @Test
    fun `max dirs and max files truncate safely`() {
        val dirLimit = scanner().scan("root", recursive = true, maxDirs = 2)
        assertTrue(dirLimit.truncated)
        assertTrue(dirLimit.matched.size < 4)

        val fileLimit = scanner().scan("root", recursive = true, maxFiles = 2)
        assertTrue(fileLimit.truncated)
        assertEquals(2, fileLimit.matched.size)
    }
}
