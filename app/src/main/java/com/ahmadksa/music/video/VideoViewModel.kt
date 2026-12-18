package com.ahmadksa.music.video

import android.app.Application
import android.net.Uri
import androidx.annotation.OptIn
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.text.Cue
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.session.MediaSession
import com.ahmadksa.music.container
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

@Immutable
data class TrackOption(val group: Tracks.Group, val index: Int, val label: String?, val selected: Boolean)

@Immutable
data class VideoUiState(
    val title: String = "",
    val isPlaying: Boolean = false,
    val buffering: Boolean = true,
    val ended: Boolean = false,
    val failed: Boolean = false,
    val durationMs: Long = 0,
    val speed: Float = 1f,
    val audioTracks: List<TrackOption> = emptyList(),
    val textTracks: List<TrackOption> = emptyList(),
    val cues: List<Cue> = emptyList(),
    /** Set when playback picked up an earlier position, so the user can choose to start over. */
    val resumedAtMs: Long = 0,
)

@OptIn(UnstableApi::class)
class VideoViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application.container
    private var videoId: Long? = null
    private var openUri: Uri? = null

    val player: ExoPlayer = ExoPlayer.Builder(
        application,
        // Falls back to another decoder when the phone's first choice fails.
        DefaultRenderersFactory(application).setEnableDecoderFallback(true),
    )
        .setAudioAttributes(
            AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),
            /* handleAudioFocus= */ true,
        )
        .setHandleAudioBecomingNoisy(true)
        .build()

    private val session = MediaSession.Builder(application, player).setId("video").build()

    private val _state = MutableStateFlow(VideoUiState())
    val state: StateFlow<VideoUiState> = _state.asStateFlow()

    init {
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setPreferredTextLanguage(application.resources.configuration.locales[0].language)
            .build()
        player.addListener(object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                _state.update {
                    it.copy(
                        isPlaying = player.isPlaying || (player.playWhenReady && player.playbackState == Player.STATE_BUFFERING),
                        buffering = player.playbackState == Player.STATE_BUFFERING,
                        ended = player.playbackState == Player.STATE_ENDED,
                        durationMs = player.duration.takeIf { d -> d != C.TIME_UNSET } ?: it.durationMs,
                        speed = player.playbackParameters.speed,
                        failed = player.playerError != null,
                    )
                }
            }

            override fun onPlayerError(error: PlaybackException) = saveProgress()

            override fun onTracksChanged(tracks: Tracks) {
                _state.update {
                    it.copy(audioTracks = tracks.options(C.TRACK_TYPE_AUDIO), textTracks = tracks.options(C.TRACK_TYPE_TEXT))
                }
            }

            override fun onCues(cueGroup: CueGroup) = _state.update { it.copy(cues = cueGroup.cues) }
        })
    }

    private fun Tracks.options(type: Int): List<TrackOption> = groups.filter { it.type == type }.flatMap { group ->
        (0 until group.length).filter { group.isTrackSupported(it) }.map { i ->
            val format = group.getTrackFormat(i)
            val language = format.language?.takeIf { it != C.LANGUAGE_UNDETERMINED }
                ?.let { Locale.forLanguageTag(it).displayLanguage }
            TrackOption(
                group, i,
                listOfNotNull(language, format.label).distinct().joinToString(" · ").ifEmpty { null },
                group.isTrackSelected(i),
            )
        }
    }

    suspend fun open(uri: Uri, title: String, id: Long?, resume: Boolean) {
        if (uri == openUri) return
        if (openUri != null) saveProgress()
        openUri = uri
        videoId = id
        val start = if (resume && id != null) app.user.videoPosition(id) else 0
        _state.value = VideoUiState(title = title, resumedAtMs = start)
        player.setMediaItem(
            MediaItem.Builder()
                .setUri(uri)
                .setMediaMetadata(MediaMetadata.Builder().setTitle(title).build())
                .build(),
            start,
        )
        player.prepare()
        player.play()
    }

    fun togglePlay() {
        when {
            player.isPlaying -> player.pause()
            player.playbackState == Player.STATE_ENDED -> {
                player.seekTo(0)
                player.play()
            }
            else -> player.play()
        }
    }

    fun retry() {
        player.prepare()
        player.play()
    }

    fun restart() {
        _state.update { it.copy(resumedAtMs = 0) }
        player.seekTo(0)
    }

    fun dismissResume() = _state.update { it.copy(resumedAtMs = 0) }

    fun seekBy(deltaMs: Long) {
        val end = player.duration.takeIf { it != C.TIME_UNSET } ?: Long.MAX_VALUE
        player.seekTo((player.currentPosition + deltaMs).coerceIn(0, end))
    }

    /** While scrubbing, jumps between key frames so the picture keeps up with the finger. */
    fun scrubTo(positionMs: Long) {
        player.setSeekParameters(SeekParameters.CLOSEST_SYNC)
        player.seekTo(positionMs)
    }

    fun finishScrub(positionMs: Long) {
        player.setSeekParameters(SeekParameters.EXACT)
        player.seekTo(positionMs)
    }

    fun setSpeed(speed: Float) = player.setPlaybackSpeed(speed)

    fun select(type: Int, option: TrackOption?) {
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(type)
            .setTrackTypeDisabled(type, option == null)
            .apply { if (option != null) setOverrideForType(TrackSelectionOverride(option.group.mediaTrackGroup, option.index)) }
            .build()
    }

    fun addSubtitle(uri: Uri, name: String) {
        val item = player.currentMediaItem ?: return
        val mime = when (name.substringAfterLast('.').lowercase()) {
            "vtt" -> MimeTypes.TEXT_VTT
            "ass", "ssa" -> MimeTypes.TEXT_SSA
            "ttml", "xml", "dfxp" -> MimeTypes.APPLICATION_TTML
            else -> MimeTypes.APPLICATION_SUBRIP
        }
        val subtitle = MediaItem.SubtitleConfiguration.Builder(uri)
            .setMimeType(mime)
            .setLabel(name.substringBeforeLast('.'))
            .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
            .build()
        val position = player.currentPosition
        val existing = item.localConfiguration?.subtitleConfigurations.orEmpty()
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .build()
        player.setMediaItem(item.buildUpon().setSubtitleConfigurations(existing + subtitle).build(), position)
        player.prepare()
        player.play()
    }

    fun saveProgress() {
        val id = videoId ?: return
        val position = player.currentPosition
        val duration = player.duration
        if (duration == C.TIME_UNSET) return
        app.scope.launch { app.user.saveVideoPosition(id, position, duration) }
    }

    override fun onCleared() {
        saveProgress()
        session.release()
        player.release()
    }
}
