package com.um.decrypt.output

import org.junit.Assert.assertEquals
import org.junit.Test

class OutputNamingTest {

    @Test
    fun `strips single encrypted suffix`() {
        assertEquals("夜曲", OutputNaming.baseNameOf("夜曲.ncm"))
        assertEquals("song", OutputNaming.baseNameOf("song.kgm"))
        assertEquals("song", OutputNaming.baseNameOf("song.KGMA"))
        assertEquals("song", OutputNaming.baseNameOf("song.vpr"))
        assertEquals("song", OutputNaming.baseNameOf("song.kge"))
    }

    @Test
    fun `strips double encrypted suffix`() {
        assertEquals("song", OutputNaming.baseNameOf("song.kgm.flac"))
        assertEquals("song", OutputNaming.baseNameOf("song.kgg.flac"))
    }

    @Test
    fun `keeps plain name without known suffix`() {
        assertEquals("song", OutputNaming.baseNameOf("song.mp3"))
        assertEquals("noext", OutputNaming.baseNameOf("noext"))
    }

    @Test
    fun `first candidate when nothing exists`() {
        val name = OutputNaming.resolve("song", "mp3", exists = { false })
        assertEquals("song.mp3", name)
    }

    @Test
    fun `appends counter when name taken`() {
        val taken = setOf("song.mp3", "song (1).mp3")
        val name = OutputNaming.resolve("song", "mp3", exists = { it in taken })
        assertEquals("song (2).mp3", name)
    }

    @Test
    fun `counter considers extension`() {
        val taken = setOf("song.flac")
        val name = OutputNaming.resolve("song", "mp3", exists = { it in taken })
        assertEquals("song.mp3", name)
    }

    @Test
    fun `blank base falls back to untitled`() {
        val name = OutputNaming.resolve("   ", "mp3", exists = { false })
        assertEquals("untitled.mp3", name)
    }

    @Test
    fun `quality suffix is kept by default`() {
        assertEquals("陈奕迅 - 十年_SQ", OutputNaming.baseNameOf("陈奕迅 - 十年_SQ.kgg.flac"))
        assertEquals("song_MQ", OutputNaming.baseNameOf("song_MQ.ncm"))
    }

    @Test
    fun `quality suffix is stripped when enabled`() {
        assertEquals("陈奕迅 - 十年", OutputNaming.baseNameOf("陈奕迅 - 十年_SQ.kgg.flac", stripQualitySuffix = true))
        assertEquals("song", OutputNaming.baseNameOf("song_MQ.ncm", stripQualitySuffix = true))
        assertEquals("song", OutputNaming.baseNameOf("song_HQ.kgm", stripQualitySuffix = true))
    }

    @Test
    fun `quality suffix match is case insensitive`() {
        assertEquals("song", OutputNaming.baseNameOf("song_sq.kgg", stripQualitySuffix = true))
        assertEquals("song", OutputNaming.baseNameOf("song_Mq.ncm", stripQualitySuffix = true))
    }

    @Test
    fun `quality suffix inside name is not touched`() {
        assertEquals("a_SQ_b", OutputNaming.baseNameOf("a_SQ_b.ncm", stripQualitySuffix = true))
        assertEquals("song_SQ2", OutputNaming.baseNameOf("song_SQ2.ncm", stripQualitySuffix = true))
    }

    @Test
    fun `quality suffix stripping keeps other suffixes intact`() {
        assertEquals("artist - title", OutputNaming.baseNameOf("artist - title_HQ.kwm", stripQualitySuffix = true))
    }
}
