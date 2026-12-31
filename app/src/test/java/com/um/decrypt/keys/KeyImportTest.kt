package com.um.decrypt.keys

import com.um.decrypt.core.ErrorCode
import com.um.decrypt.core.UmException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.nio.file.Files

class RootFailureClassifierTest {

    @Test
    fun `su denial maps to E2001 cause`() {
        assertEquals(
            RootFailureReason.DENIED,
            RootFailureClassifier.classify(1, "", "su: Permission denied", false),
        )
    }

    @Test
    fun `cat permission denied maps to unreadable`() {
        assertEquals(
            RootFailureReason.UNREADABLE,
            RootFailureClassifier.classify(
                1,
                "",
                "cat: /data/data/com.kugou.android/files/mmkv/mggkey_multi_process: Permission denied",
                false,
            ),
        )
    }

    @Test
    fun `missing file maps to path missing`() {
        assertEquals(
            RootFailureReason.PATH_MISSING,
            RootFailureClassifier.classify(1, "", "cat: /data/data/pkg/x: No such file or directory", false),
        )
    }

    @Test
    fun `timeout wins over stderr`() {
        assertEquals(
            RootFailureReason.TIMEOUT,
            RootFailureClassifier.classify(1, "", "su: Permission denied", true),
        )
    }

    @Test
    fun `empty output is unreadable`() {
        assertEquals(
            RootFailureReason.UNREADABLE,
            RootFailureClassifier.classify(0, "", "", false),
        )
    }
}

class SqliteKeyImporterTest {

    private fun sourceDir(): File = Files.createTempDirectory("um-sqlite-test").toFile()

    private fun sqliteBytes(walMode: Boolean = false): ByteArray {
        val bytes = ByteArray(100)
        "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII).copyInto(bytes, 0)
        if (walMode) {
            bytes[18] = 2
            bytes[19] = 2
        }
        return bytes
    }

    private fun expectUmCode(code: ErrorCode, block: () -> Unit) {
        try {
            block()
            fail("expected UmException($code)")
        } catch (e: UmException) {
            assertEquals(code, e.errorCode)
        }
    }

    private class FakeSource(
        private val dir: File,
        private val name: String = "player_process_db",
        private val canResolveSiblings: Boolean = true,
        private val failWal: Boolean = false,
        private val hugeFile: Boolean = false,
    ) : KeyImportSource {
        override fun displayName(): String = name
        override fun supportsSiblings(): Boolean = canResolveSiblings

        override fun open(suffix: String): InputStream? {
            if (suffix == "-wal" && failWal) {
                throw UmException(ErrorCode.IMPORT_LIB_INCOMPLETE, "无法读取 -wal")
            }
            if (hugeFile && suffix.isEmpty()) {
                return object : InputStream() {
                    private var remaining = 32L * 1024 * 1024 + 1
                    override fun read(): Int {
                        if (remaining <= 0) return -1
                        remaining--
                        return 0
                    }
                    override fun read(b: ByteArray, off: Int, len: Int): Int {
                        if (remaining <= 0) return -1
                        val n = minOf(len.toLong(), remaining).toInt()
                        remaining -= n
                        return n
                    }
                }
            }
            val file = File(dir, name + suffix)
            return if (file.exists()) FileInputStream(file) else null
        }
    }

    @Test
    fun `copies wal and shm then cleans temp dir`() {
        val source = sourceDir()
        val tempRoot = sourceDir()
        File(source, "player_process_db").writeBytes(sqliteBytes(walMode = true))
        File(source, "player_process_db-wal").writeText("wal-content")
        File(source, "player_process_db-shm").writeText("shm-content")
        var observed: Map<String, String> = emptyMap()
        var tempDirs: List<File> = emptyList()
        val reader = SqliteDbReader { dbFile ->
            assertEquals("wal-content", File(dbFile.parentFile, "player_process_db-wal").readText())
            assertEquals("shm-content", File(dbFile.parentFile, "player_process_db-shm").readText())
            tempDirs = listOf(dbFile.parentFile!!)
            observed = mapOf("song.mgg" to "ekey-1")
            observed
        }

        val result = SqliteKeyImporter(tempRoot, reader).import(FakeSource(source))

        assertEquals(observed, result)
        assertFalse(tempDirs.first().exists())
        // 源文件不被修改
        assertEquals("wal-content", File(source, "player_process_db-wal").readText())
    }

    @Test
    fun `rejects non sqlite file with E2006`() {
        val source = sourceDir()
        val tempRoot = sourceDir()
        File(source, "player_process_db").writeText("not a database")
        val importer = SqliteKeyImporter(tempRoot, SqliteDbReader { emptyMap() })
        expectUmCode(ErrorCode.IMPORT_LIB_INCOMPLETE) { importer.import(FakeSource(source)) }
        assertEquals(0, tempRoot.listFiles()?.size ?: 0)
    }

    @Test
    fun `rejects wal mode without sibling support`() {
        val source = sourceDir()
        val tempRoot = sourceDir()
        File(source, "player_process_db").writeBytes(sqliteBytes(walMode = true))
        val importer = SqliteKeyImporter(tempRoot, SqliteDbReader { mapOf("a" to "b") })
        expectUmCode(ErrorCode.IMPORT_LIB_INCOMPLETE) {
            importer.import(FakeSource(source, canResolveSiblings = false))
        }
        assertEquals(0, tempRoot.listFiles()?.size ?: 0)
    }

    @Test
    fun `wal copy failure maps to E2006`() {
        val source = sourceDir()
        val tempRoot = sourceDir()
        File(source, "player_process_db").writeBytes(sqliteBytes(walMode = true))
        val importer = SqliteKeyImporter(tempRoot, SqliteDbReader { mapOf("a" to "b") })
        expectUmCode(ErrorCode.IMPORT_LIB_INCOMPLETE) {
            importer.import(FakeSource(source, failWal = true))
        }
        assertEquals(0, tempRoot.listFiles()?.size ?: 0)
    }

    @Test
    fun `empty key table maps to E2004`() {
        val source = sourceDir()
        val tempRoot = sourceDir()
        File(source, "player_process_db").writeBytes(sqliteBytes())
        val importer = SqliteKeyImporter(tempRoot, SqliteDbReader { emptyMap() })
        expectUmCode(ErrorCode.KEY_PARSE_FAILED) { importer.import(FakeSource(source)) }
    }

    @Test
    fun `oversized file maps to E2004`() {
        val source = sourceDir()
        val tempRoot = sourceDir()
        val importer = SqliteKeyImporter(tempRoot, SqliteDbReader { mapOf("a" to "b") })
        expectUmCode(ErrorCode.KEY_PARSE_FAILED) {
            importer.import(FakeSource(source, hugeFile = true))
        }
        assertEquals(0, tempRoot.listFiles()?.size ?: 0)
    }

    @Test
    fun `store matches by full path or file name`() {
        val store = SqliteKeyStore(
            allowKeyDiskCache = { false },
            importer = SqliteKeyImporter(sourceDir(), SqliteDbReader {
                mapOf("/sdcard/Music/foo.mgg" to "ekey-foo")
            }),
        )
        store.import(FakeSource(sourceDir().also { File(it, "player_process_db").writeBytes(sqliteBytes()) }))
        assertEquals(1, store.cachedCount())
        assertEquals("ekey-foo", store.ekeyFor("/any/path/foo.mgg"))
        assertEquals("ekey-foo", store.ekeyFor("foo.mgg"))
        store.clearCache()
        assertEquals(0, store.cachedCount())
    }
}
