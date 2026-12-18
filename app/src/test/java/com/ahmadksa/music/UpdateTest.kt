package com.ahmadksa.music

import com.ahmadksa.music.update.UpdateInfo
import com.ahmadksa.music.update.sha256
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class UpdateTest {
    @Test
    fun readsManifest() {
        val info = UpdateInfo.parse(
            """{"versionCode":12,"versionName":"1.0.12","url":"https://x/y.apk","sizeBytes":5,"sha256":"AB","future":1,
                "notes":{"ar":["جديد"],"en":["New"]}}""",
        )
        assertEquals(12L, info.versionCode)
        assertEquals(listOf("جديد"), info.notesFor("ar"))
        assertEquals(listOf("New"), info.notesFor("fr"))
    }

    @Test
    fun hashesFiles() {
        val file = File.createTempFile("hash", null).apply { writeText("abc"); deleteOnExit() }
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", file.sha256())
    }
}
