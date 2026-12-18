package com.ahmadksa.music

import android.net.Uri
import com.ahmadksa.music.data.Library
import com.ahmadksa.music.data.LrcParser
import com.ahmadksa.music.data.Song
import com.ahmadksa.music.data.SongSort
import com.ahmadksa.music.data.foldForSearch
import com.ahmadksa.music.data.search
import com.ahmadksa.music.data.sortedBy
import com.ahmadksa.music.playback.Id3Lyrics
import com.ahmadksa.music.playback.decodeText
import com.ahmadksa.music.ui.formatDuration
import com.ahmadksa.music.ui.formatSize
import com.ahmadksa.music.ui.formatSpeed
import com.ahmadksa.music.ui.isRightToLeft
import com.ahmadksa.music.ui.joinDetails
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.Mockito.mock
import java.nio.charset.Charset

class LibraryTest {
    private fun song(id: Long, title: String, artist: String = "A", album: Long = 1, track: Int = 0, ms: Long = 60_000) =
        Song(id, uri, title, artist, artist.hashCode().toLong(), "Album $album", album, ms, track, 2020, id, 1, "Music/", "$title.mp3", "audio/mpeg")

    // Uri has no usable constructor in the stubbed android.jar.
    private val uri: Uri = mock(Uri::class.java)

    @Test
    fun parsesSyncedLyrics() {
        val lyrics = LrcParser.parse("[ti:Song]\n[00:12.50]second\n[00:01.2][00:20]first & third\n[00:05.123]<00:05.1>word")!!
        assertTrue(lyrics.synced)
        assertEquals(listOf(1200L, 5123L, 12500L, 20000L), lyrics.lines.map { it.timeMs })
        assertEquals("word", lyrics.lines[1].text)
        assertEquals(-1, lyrics.lineAt(0))
        assertEquals(0, lyrics.lineAt(1200))
        assertEquals(3, lyrics.lineAt(99_000))
    }

    @Test
    fun appliesOffsetAndPlainText() {
        assertEquals(500L, LrcParser.parse("[offset:500]\n[00:01.00]x")!!.lines.single().timeMs)
        val plain = LrcParser.parse("\n\nline one\n\nline two\n")!!
        assertFalse(plain.synced)
        assertEquals(3, plain.lines.size)
        assertNull(LrcParser.parse("  \n "))
    }

    @Test
    fun foldsArabicAndLatin() {
        assertEquals("احمد", "أَحْمَد".foldForSearch())
        assertEquals("اغنيه", "أُغنية".foldForSearch())
        assertEquals("مني", "منى".foldForSearch())
        assertEquals("beyonce", "Beyoncé".foldForSearch())
    }

    @Test
    fun searchesAcrossFields() {
        val library = Library.from(listOf(song(1, "أغنية الصباح", "فيروز"), song(2, "Night Drive", "Neon", 2)), emptyList())
        assertEquals(listOf(1L), library.search("اغنيه فيروز").songs.map { it.id })
        assertEquals(listOf(2L), library.search("neon night").songs.map { it.id })
        assertTrue(library.search("zzz").isEmpty)
        assertTrue(library.search("  ").isEmpty)
    }

    @Test
    fun groupsAndSorts() {
        val songs = listOf(song(1, "b", track = 2), song(2, "a", track = 1), song(3, "c", "B", 2, ms = 10))
        val library = Library.from(songs, emptyList())
        assertEquals(listOf(2L, 1L), library.albums.first { it.id == 1L }.songs.map { it.id })
        assertEquals(2, library.artists.size)
        assertEquals(listOf(2L, 1L, 3L), songs.sortedBy(SongSort.TITLE, false).map { it.id })
        assertEquals(3L, songs.sortedBy(SongSort.DURATION, false).first().id)
        assertEquals(3L, songs.sortedBy(SongSort.DATE_ADDED, true).first().id)
    }

    @Test
    fun decodesId3AndLegacyArabic() {
        val utf8 = byteArrayOf(3) + "ara".toByteArray() + byteArrayOf(0) + "كلمات".toByteArray()
        assertEquals("كلمات", Id3Lyrics.decode(utf8))
        val utf16 = byteArrayOf(1) + "ara".toByteArray() + byteArrayOf(0xFF.toByte(), 0xFE.toByte(), 0, 0) +
            byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + "نغم".toByteArray(Charsets.UTF_16LE)
        assertEquals("نغم", Id3Lyrics.decode(utf16))
        assertNull(Id3Lyrics.decode(byteArrayOf(0, 1)))
        assertEquals("مرحبا", decodeText("مرحبا".toByteArray(Charset.forName("windows-1256"))))
        assertEquals("مرحبا", decodeText("مرحبا".toByteArray()))
    }

    @Test
    fun formats() {
        assertEquals("0:05", formatDuration(5_900))
        assertEquals("1:01:01", formatDuration(3_661_000))
        assertEquals("1.25", formatSpeed(1.25f))
        assertEquals("1", formatSpeed(1f))
        assertEquals("\u20666.7 MB\u2069", formatSize(6_727_168))
        assertEquals("\u2068فيروز\u2069 · \u20682:40\u2069", joinDetails(listOf("فيروز", "2:40")))
        assertTrue("(1) كل شارع".isRightToLeft())
        assertFalse("24 Hours".isRightToLeft())
    }
}

class EqualizerPresetTest {
    @Test
    fun fitsAnyBandLayout() {
        val bass = com.ahmadksa.music.playback.EqualizerPreset.BASS
        assertEquals(listOf(600, 400, 0, 0, 100), bass.levels(listOf(60, 230, 910, 3600, 14000), -1500, 1500))
        val wide = bass.levels(listOf(31, 125, 20000), -1500, 1500)
        assertEquals(600, wide.first())
        assertTrue(wide[1] in 401..599)
        assertEquals(100, wide.last())
        assertEquals(200, bass.levels(listOf(60), -200, 200).single())
    }
}
