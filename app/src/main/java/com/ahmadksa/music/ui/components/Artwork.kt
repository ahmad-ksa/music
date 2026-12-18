package com.ahmadksa.music.ui.components

import android.content.Context
import android.net.Uri
import android.util.Size
import androidx.collection.LruCache
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.graphics.scale
import androidx.palette.graphics.Palette
import coil3.ImageLoader
import coil3.asImage
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import coil3.decode.DataSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import coil3.key.Keyer
import coil3.request.ImageRequest
import coil3.request.Options
import coil3.size.pxOrElse
import com.ahmadksa.music.data.Song
import com.ahmadksa.music.data.Video
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import java.io.IOException

/** Cover of an audio file or a frame of a video, as produced by MediaStore. */
@Immutable
data class Thumbnail(val uri: Uri, val version: Long)

class ThumbnailKeyer : Keyer<Thumbnail> {
    override fun key(data: Thumbnail, options: Options) = "${data.uri}@${data.version}"
}

class ThumbnailFetcher(private val data: Thumbnail, private val options: Options) : Fetcher {
    override suspend fun fetch(): FetchResult {
        val size = Size(options.size.width.pxOrElse { 512 }, options.size.height.pxOrElse { 512 })
        val bitmap = runInterruptible(Dispatchers.IO) {
            options.context.contentResolver.loadThumbnail(data.uri, size, null)
        }
        return ImageFetchResult(bitmap.asImage(), isSampled = true, dataSource = DataSource.DISK)
    }

    class Factory : Fetcher.Factory<Thumbnail> {
        override fun create(data: Thumbnail, options: Options, imageLoader: ImageLoader) =
            ThumbnailFetcher(data, options)
    }
}

/** Colours given to songs without a cover. Picked per album so an album always looks the same. */
private val coverSeeds = listOf(
    Color(0xFFE4572E), Color(0xFF2F6FDE), Color(0xFF0E9F6E), Color(0xFFB83280),
    Color(0xFFD69E2E), Color(0xFF6B46C1), Color(0xFF0987A0), Color(0xFFC53030),
)

fun coverSeed(key: Long): Color = coverSeeds[Math.floorMod(key, coverSeeds.size.toLong()).toInt()]

@Composable
fun SongArtwork(
    song: Song?,
    modifier: Modifier = Modifier,
    shape: Shape? = null,
    contentDescription: String? = null,
    pixels: Int? = null,
) {
    Artwork(
        model = song?.let { Thumbnail(it.uri, it.dateAddedSec) },
        pixels = pixels,
        seedKey = song?.albumId ?: 0,
        modifier = modifier,
        shape = shape,
        contentDescription = contentDescription,
    )
}

@Composable
fun VideoThumbnail(video: Video, modifier: Modifier = Modifier, shape: Shape? = null) {
    Artwork(
        model = Thumbnail(video.uri, video.dateAddedSec),
        seedKey = video.id,
        modifier = modifier,
        shape = shape,
        contentDescription = null,
        isVideo = true,
    )
}

@Composable
fun Artwork(
    model: Any?,
    seedKey: Long,
    modifier: Modifier = Modifier,
    shape: Shape? = null,
    contentDescription: String?,
    isVideo: Boolean = false,
    pixels: Int? = null,
) {
    val context = LocalContext.current
    val request = remember(model, pixels) {
        if (pixels == null) model else ImageRequest.Builder(context).data(model).size(pixels).build()
    }
    var loaded by remember(model) { mutableStateOf(false) }
    Box(if (shape != null) modifier.clip(shape) else modifier) {
        if (!loaded) GeneratedCover(seedKey, isVideo)
        if (model != null) {
            AsyncImage(
                model = request,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                onState = { loaded = it is AsyncImagePainter.State.Success },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun GeneratedCover(seedKey: Long, isVideo: Boolean) {
    val seed = coverSeed(seedKey)
    val shapes = listOf(
        MaterialShapes.Cookie9Sided, MaterialShapes.Flower, MaterialShapes.Clover4Leaf, MaterialShapes.SoftBurst,
        MaterialShapes.Cookie6Sided, MaterialShapes.Sunny, MaterialShapes.Puffy, MaterialShapes.Gem,
    )
    val shape = shapes[Math.floorMod(seedKey / 3, shapes.size.toLong()).toInt()].toShape()
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(Brush.linearGradient(listOf(seed, lerpToBlack(seed, 0.45f)))),
        contentAlignment = Alignment.Center,
    ) {
        val side = minOf(maxWidth, maxHeight)
        Box(
            Modifier
                .size(side * 0.66f)
                .rotate(Math.floorMod(seedKey * 37, 90L).toFloat())
                .clip(shape)
                .background(Color.White.copy(alpha = 0.18f)),
        )
        Icon(
            if (isVideo) Icons.Rounded.Movie else Icons.Rounded.MusicNote,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size((side * 0.34f).coerceAtLeast(12.dp)),
        )
    }
}

private fun lerpToBlack(color: Color, amount: Float) =
    androidx.compose.ui.graphics.lerp(color, Color.Black, amount)

/** Picks the colour that represents a cover. */
object ArtworkColors {
    private val cache = LruCache<Long, Color>(64)

    suspend fun seedFor(context: Context, song: Song): Color {
        cache[song.albumId]?.let { return it }
        val color = withContext(Dispatchers.Default) {
            try {
                val bitmap = context.contentResolver.loadThumbnail(song.uri, Size(160, 160), null)
                val software = bitmap.copy(android.graphics.Bitmap.Config.ARGB_8888, false).scale(96, 96)
                val palette = Palette.from(software).maximumColorCount(24).generate()
                val swatch = palette.vibrantSwatch ?: palette.lightVibrantSwatch ?: palette.darkVibrantSwatch
                    ?: palette.mutedSwatch ?: palette.dominantSwatch
                swatch?.let { Color(it.rgb) }
            } catch (_: IOException) {
                null // The file has no cover.
            } catch (_: SecurityException) {
                null
            }
        } ?: coverSeed(song.albumId)
        cache.put(song.albumId, color)
        return color
    }
}
