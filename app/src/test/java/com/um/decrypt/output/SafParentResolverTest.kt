package com.um.decrypt.output

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SafParentResolverTest {

    @Test
    fun `resolves nested external storage document id`() {
        assertEquals(
            "primary:Download/Music",
            SafParentResolver.parentDocumentIdOf("primary:Download/Music/song.kgg"),
        )
        assertEquals("primary", SafParentResolver.volumeOf("primary:Download/Music/song.kgg"))
    }

    @Test
    fun `resolves root level file to volume root`() {
        assertEquals("primary:", SafParentResolver.parentDocumentIdOf("primary:song.ncm"))
    }

    @Test
    fun `non external storage ids are rejected`() {
        assertNull(SafParentResolver.parentDocumentIdOf("12345"))
        assertNull(SafParentResolver.volumeOf("12345"))
        assertNull(SafParentResolver.parentDocumentIdOf(":Download/a.ncm"))
    }
}
