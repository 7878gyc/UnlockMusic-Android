package com.um.decrypt.core

import com.um.decrypt.model.BatchMeta
import com.um.decrypt.model.DecryptTask
import com.um.decrypt.model.TaskState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class TaskCodecTest {

    @Test
    fun `task roundtrip keeps every field`() {
        val task = DecryptTask(
            id = "id-1",
            uri = "content://com.android.externalstorage.documents/document/primary%3ADownload%2Fsong.kgg",
            displayName = "那英 - 默_MQ.kgg",
            batchId = "batch-1",
            batchCreatedAt = 1_700_000_000_000,
            overwrite = true,
            deleteSource = true,
            outputInSourceDir = true,
            state = TaskState.SUCCESS,
            errorCode = null,
            errorMessage = null,
            outputName = "那英 - 默_MQ.flac",
            bytesWritten = 21_724_767,
            durationMs = 274,
        )

        val decoded = TaskCodec.decodeTask(TaskCodec.encodeTask(task))

        assertNotNull(decoded)
        assertEquals(task, decoded)
    }

    @Test
    fun `batch roundtrip keeps skipped count`() {
        val batch = BatchMeta(id = "batch-1", createdAt = 123L, skipped = 3)
        val decoded = TaskCodec.decodeBatch(TaskCodec.encodeBatch(batch))
        assertEquals(batch, decoded)
    }

    @Test
    fun `legacy nine field line is still readable`() {
        // 旧版本没有批次字段，历史不能因为升级而丢
        val line = listOf(
            "old-id",
            "content%3A%2F%2Fold",
            "old.ncm",
            "SUCCESS",
            "",
            "",
            "old.mp3",
            "100",
            "5",
        ).joinToString(TaskCodec.SEP.toString())

        val decoded = TaskCodec.decodeTask(line)

        assertNotNull(decoded)
        assertEquals("old-id", decoded!!.id)
        assertEquals("old.ncm", decoded.displayName)
        assertEquals(TaskState.SUCCESS, decoded.state)
        assertEquals(0L, decoded.batchCreatedAt)
    }

    @Test
    fun `previous fourteen field line defaults output in source dir to false`() {
        val task = DecryptTask(
            id = "id-old",
            uri = "content://old/a.ncm",
            displayName = "a.ncm",
            outputUri = "content://out/a.mp3",
        )
        val line = TaskCodec.encodeTask(task).substringBeforeLast(TaskCodec.SEP)

        val decoded = TaskCodec.decodeTask(line)

        assertNotNull(decoded)
        assertEquals("content://out/a.mp3", decoded!!.outputUri)
        assertEquals(false, decoded.outputInSourceDir)
    }

    @Test
    fun `garbage line is rejected`() {
        assertNull(TaskCodec.decodeTask("not-a-task"))
        assertNull(TaskCodec.decodeBatch("not-a-batch"))
    }
}
