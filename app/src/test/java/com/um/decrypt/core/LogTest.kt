package com.um.decrypt.core

import com.um.decrypt.model.DecryptTask
import com.um.decrypt.model.TaskState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream

class LogTest {

    @Test
    fun `redact path keeps file name and hides directory`() {
        assertEquals(
            "<dir>/<hash8>/song.ncm",
            TaskLog.redactPath("content://com.android.externalstorage.documents/tree/primary%3AMusic/document/primary%3AMusic%2Fsong.ncm"),
        )
        assertEquals("<dir>/<hash8>/a.mp3", TaskLog.redactPath("/storage/emulated/0/Music/a.mp3"))
    }

    @Test
    fun `log buffer keeps newest entries`() {
        TaskLog.clear()
        repeat(5) { TaskLog.add("INFO", "-", "item-$it") }
        val snapshot = TaskLog.snapshot()
        assertEquals(5, snapshot.size)
        assertEquals("item-4", snapshot.last().message)
        TaskLog.clear()
        assertTrue(TaskLog.snapshot().isEmpty())
    }

    @Test
    fun `export zip contains logs and tasks`() {
        TaskLog.clear()
        TaskLog.add("INFO", "-", "content://x/y/song.ncm")

        val tasks = listOf(
            DecryptTask(
                id = "1",
                uri = "content://x/y/song.ncm",
                displayName = "song.ncm",
                state = TaskState.SUCCESS,
                outputName = "song.mp3",
                bytesWritten = 1024,
                durationMs = 42,
            ),
        )

        val redacted = readZip(export(tasks, redact = true))
        assertTrue(redacted.containsKey("logs.txt"))
        assertTrue(redacted.containsKey("tasks.tsv"))
        assertFalse(redacted.getValue("logs.txt").contains("content://"))
        assertTrue(redacted.getValue("logs.txt").contains("song.ncm"))
        assertFalse(redacted.getValue("tasks.tsv").contains("content://"))

        val plain = readZip(export(tasks, redact = false))
        assertTrue(plain.getValue("logs.txt").contains("content://x/y/song.ncm"))
    }

    private fun export(tasks: List<DecryptTask>, redact: Boolean): ByteArray {
        val out = ByteArrayOutputStream()
        LogExporter.writeZip(out, tasks, TaskLog.snapshot(), redact)
        return out.toByteArray()
    }

    private fun readZip(bytes: ByteArray): Map<String, String> {
        val result = mutableMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                result[entry.name] = zip.readBytes().toString(Charsets.UTF_8)
            }
        }
        return result
    }
}
