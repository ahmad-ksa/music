package com.ahmadksa.music.playback

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.Metadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.metadata.id3.BinaryFrame
import androidx.media3.extractor.metadata.id3.TextInformationFrame
import androidx.media3.extractor.metadata.vorbis.VorbisComment
import androidx.media3.inspector.MetadataRetriever
import com.ahmadksa.music.data.LrcParser
import com.ahmadksa.music.data.Lyrics
import com.ahmadksa.music.data.Song
import com.ahmadksa.music.data.UserLibrary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.withContext
import java.nio.charset.Charset

/** Lyrics the user added win over the ones embedded in the file. */
class LyricsRepository(private val context: Context, private val user: UserLibrary) {

    fun lyrics(song: Song): Flow<Lyrics?> = user.savedLyrics(song.id)
        .map { saved -> (saved ?: embedded(song.uri))?.let(LrcParser::parse) }
        .flowOn(Dispatchers.Default)

    suspend fun rawText(song: Song): String? =
        withContext(Dispatchers.Default) { embedded(song.uri) }

    suspend fun readFile(uri: Uri): String? = withContext(Dispatchers.IO) {
        context.contentResolver.openInputStream(uri)?.use { input ->
            val buffer = ByteArray(MAX_FILE_BYTES)
            var size = 0
            while (size < buffer.size) {
                val read = input.read(buffer, size, buffer.size - size)
                if (read < 0) break
                size += read
            }
            decodeText(buffer.copyOf(size))
        }
    }

    @OptIn(UnstableApi::class)
    private suspend fun embedded(uri: Uri): String? = try {
        withContext(Dispatchers.Main) {
            MetadataRetriever.Builder(context, MediaItem.fromUri(uri)).build().use { retriever ->
                val groups = retriever.retrieveTrackGroups().await()
                (0 until groups.length).asSequence()
                    .flatMap { g -> (0 until groups[g].length).asSequence().map { groups[g].getFormat(it) } }
                    .mapNotNull { it.metadata }
                    .firstNotNullOfOrNull(::findLyrics)
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        // Unreadable or unsupported file: it simply has no embedded lyrics.
        null
    }

    @OptIn(UnstableApi::class)
    private fun findLyrics(metadata: Metadata): String? {
        for (i in 0 until metadata.length()) {
            val text = when (val entry = metadata[i]) {
                is BinaryFrame -> if (entry.id == "USLT" || entry.id == "ULT") Id3Lyrics.decode(entry.data) else null
                is TextInformationFrame -> if (entry.id == "USLT") entry.values.firstOrNull() else null
                is VorbisComment ->
                    if (entry.key.uppercase() in setOf("LYRICS", "UNSYNCEDLYRICS", "SYNCEDLYRICS")) entry.value else null
                else -> null
            }
            if (!text.isNullOrBlank()) return text
        }
        return null
    }

    private companion object {
        const val MAX_FILE_BYTES = 512 * 1024
    }
}

/** Arabic .lrc files are often saved as Windows-1256, so fall back to it when UTF-8 does not fit. */
fun decodeText(bytes: ByteArray): String = when {
    bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte() -> String(bytes, Charsets.UTF_16)
    bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte() -> String(bytes, Charsets.UTF_16)
    else -> {
        val utf8 = String(bytes, Charsets.UTF_8)
        if ('\uFFFD' in utf8 && Charset.isSupported("windows-1256")) {
            String(bytes, Charset.forName("windows-1256"))
        } else {
            utf8
        }
    }
}

/** Decodes the body of an ID3v2 USLT frame: encoding byte, 3-letter language, description, text. */
object Id3Lyrics {
    fun decode(data: ByteArray): String? {
        if (data.size < 5) return null
        val (charset, wide) = when (data[0].toInt()) {
            1 -> Charsets.UTF_16 to true
            2 -> Charsets.UTF_16BE to true
            3 -> Charsets.UTF_8 to false
            else -> Charsets.ISO_8859_1 to false
        }
        var i = 4
        if (wide) {
            while (i + 1 < data.size && !(data[i] == 0.toByte() && data[i + 1] == 0.toByte())) i += 2
            i += 2
        } else {
            while (i < data.size && data[i] != 0.toByte()) i++
            i++
        }
        if (i >= data.size) return null
        return String(data, i, data.size - i, charset).trimEnd('\u0000').takeIf { it.isNotBlank() }
    }
}
