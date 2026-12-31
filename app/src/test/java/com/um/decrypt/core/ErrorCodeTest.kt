package com.um.decrypt.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class ErrorCodeTest {

    @Test
    fun `all 21 codes are stable`() {
        assertEquals(21, ErrorCode.entries.size)
        assertTrue(ErrorCode.entries.map { it.code }.containsAll(
            listOf("E1004", "E1005", "E2001", "E2003", "E2006", "E3001", "E4001", "E4002", "E4003"),
        ))
    }

    @Test
    fun `output failure maps to E4001 E4002 E4003`() {
        assertEquals(
            ErrorCode.NO_SPACE,
            ErrorCode.fromOutputFailure(IOException("No space left on device")).errorCode,
        )
        assertEquals(
            ErrorCode.NAME_CONFLICT,
            ErrorCode.fromOutputFailure(IOException("File already exists")).errorCode,
        )
        assertEquals(
            ErrorCode.OUTPUT_NOT_WRITABLE,
            ErrorCode.fromOutputFailure(SecurityException("Permission denied")).errorCode,
        )
        assertEquals(
            ErrorCode.OUTPUT_NOT_WRITABLE,
            ErrorCode.fromOutputFailure(IOException("createDocument failed")).errorCode,
        )
    }

    @Test
    fun `existing UmException passes through`() {
        val original = UmException(ErrorCode.CORRUPT_HEADER, "bad header")
        assertEquals(original, ErrorCode.fromOutputFailure(original))
    }
}
