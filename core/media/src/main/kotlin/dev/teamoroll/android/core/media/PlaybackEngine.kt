package dev.teamoroll.android.core.media

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.teamoroll.android.core.downloads.OfflineDownloadManager
import dev.teamoroll.android.domain.playback.TrackChoice
import dev.teamoroll.android.domain.playback.TrackMatcher
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

data class VideoQualityOption(
    val id: String,
    val label: String,
    val height: Int?,
    val width: Int?,
    val bitrate: Int?,
    val groupIndex: Int,
    val trackIndex: Int,
)

data class AudioTrackOption(
    val id: String,
    val label: String,
    val language: String?,
    val groupIndex: Int,
    val trackIndex: Int,
)

data class TextTrackOption(
    val id: String,
    val label: String,
    val language: String?,
    val groupIndex: Int,
    val trackIndex: Int,
)

/**
 * Single managed ExoPlayer instance for the whole app.
 *
 * Streaming uses only the player's bounded memory buffer. No permanent offline
 * copy is created during playback. Completed Type B (managed) downloads are
 * read through the shared Media3 cache data source, while ordinary HTTP sources
 * simply use ordinary buffering.
 */
@Singleton
class PlaybackEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val offlineDownloads: OfflineDownloadManager,
) {
    private var exoPlayer: ExoPlayer? = null

    val player: ExoPlayer
        get() = exoPlayer ?: buildPlayer().also { exoPlayer = it }

    fun hasPlayer(): Boolean = exoPlayer != null

    @OptIn(UnstableApi::class)
    private fun buildPlayer(): ExoPlayer {
        val mediaSourceFactory = DefaultMediaSourceFactory(offlineDownloads.playbackDataSourceFactory)
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(15_000, 30_000, 1_500, 3_000)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()
        return ExoPlayer.Builder(context.applicationContext)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(loadControl)
            .build()
            .apply {
                setAudioAttributes(audioAttributes, true)
                setHandleAudioBecomingNoisy(true)
            }
    }

    /**
     * Loads a new media source into the existing player without recreating it.
     * This is how episode changes keep one player session.
     */
    fun setSource(
        uri: String,
        mimeType: String?,
        mediaId: String,
        startPositionMs: Long,
        playWhenReady: Boolean,
        maxVideoHeight: Int?,
    ) {
        val p = player
        val builder = MediaItem.Builder().setUri(uri).setMediaId(mediaId)
        if (!mimeType.isNullOrBlank()) builder.setMimeType(mimeType)
        p.trackSelectionParameters = baseTrackParameters(maxVideoHeight)
        p.setMediaItem(builder.build(), startPositionMs.coerceAtLeast(0L))
        p.prepare()
        p.playWhenReady = playWhenReady
    }

    fun baseTrackParameters(maxVideoHeight: Int?): TrackSelectionParameters {
        val builder = TrackSelectionParameters.Builder(context)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
        if (maxVideoHeight != null && maxVideoHeight > 0) {
            builder.setMaxVideoSize(Int.MAX_VALUE, maxVideoHeight)
        }
        return builder.build()
    }

    fun addListener(listener: Player.Listener) {
        if (exoPlayer != null) exoPlayer?.addListener(listener)
    }

    fun play() {
        exoPlayer?.play()
    }

    fun pause() {
        exoPlayer?.pause()
    }

    fun setPlayWhenReady(play: Boolean) {
        exoPlayer?.playWhenReady = play
    }

    fun seekTo(positionMs: Long) {
        val p = exoPlayer ?: return
        val duration = p.duration.takeIf { it > 0L }
        val target = if (duration != null) positionMs.coerceIn(0L, duration) else positionMs.coerceAtLeast(0L)
        p.seekTo(target)
    }

    fun seekBy(deltaMs: Long) {
        val p = exoPlayer ?: return
        seekTo(p.currentPosition + deltaMs)
    }

    fun setSpeed(speed: Float) {
        exoPlayer?.setPlaybackSpeed(speed.coerceIn(0.25f, 3.0f))
    }

    fun currentPosition(): Long = exoPlayer?.currentPosition?.coerceAtLeast(0L) ?: 0L

    fun duration(): Long = exoPlayer?.duration?.takeIf { it > 0L } ?: 0L

    fun isPlaying(): Boolean = exoPlayer?.isPlaying == true

    fun isBuffering(): Boolean = exoPlayer?.playbackState == Player.STATE_BUFFERING

    fun release() {
        exoPlayer?.release()
        exoPlayer = null
    }

    @androidx.media3.common.util.UnstableApi
    fun videoQualities(): List<VideoQualityOption> {
        val p = exoPlayer ?: return emptyList()
        val result = mutableListOf<VideoQualityOption>()
        p.currentTracks.groups.forEachIndexed { groupIndex, group ->
            if (group.type != C.TRACK_TYPE_VIDEO) return@forEachIndexed
            for (trackIndex in 0 until group.length) {
                val format = group.getTrackFormat(trackIndex)
                val height = format.height.takeIf { it > 0 }
                val width = format.width.takeIf { it > 0 }
                val bitrate = format.bitrate.takeIf { it > 0 }
                if (height == null && format.label == null) continue
                val label = buildString {
                    append(height?.let { "${it}p" } ?: format.label ?: "Video track")
                    if (bitrate != null && height != null) {
                        append(" • ")
                        append(String.format(Locale.US, "%.1f Mbps", bitrate / 1_000_000.0))
                    }
                }
                if (result.none { it.label == label && it.groupIndex == groupIndex }) {
                    result += VideoQualityOption(
                        id = "g$groupIndex:t$trackIndex",
                        label = label,
                        height = height,
                        width = width,
                        bitrate = bitrate,
                        groupIndex = groupIndex,
                        trackIndex = trackIndex,
                    )
                }
            }
        }
        return result.sortedWith(compareByDescending<VideoQualityOption> { it.height ?: 0 }.thenByDescending { it.bitrate ?: 0 })
    }

    fun audioTracks(): List<AudioTrackOption> {
        val p = exoPlayer ?: return emptyList()
        val result = mutableListOf<AudioTrackOption>()
        p.currentTracks.groups.forEachIndexed { groupIndex, group ->
            if (group.type != C.TRACK_TYPE_AUDIO) return@forEachIndexed
            for (trackIndex in 0 until group.length) {
                val format = group.getTrackFormat(trackIndex)
                val language = format.language?.takeIf { it.isNotBlank() && it != "und" }
                val languageName = language?.let { Locale.forLanguageTag(it).displayLanguage.ifBlank { it } }
                val label = format.label?.takeIf { it.isNotBlank() }
                    ?: listOfNotNull(languageName, format.channelCount.takeIf { it > 0 }?.let { channels -> "${channels}ch" })
                        .joinToString(" • ").ifBlank { "Audio ${result.size + 1}" }
                result += AudioTrackOption(
                    id = "g$groupIndex:t$trackIndex",
                    label = label,
                    language = language,
                    groupIndex = groupIndex,
                    trackIndex = trackIndex,
                )
            }
        }
        return result
    }

    fun textTracks(): List<TextTrackOption> {
        val p = exoPlayer ?: return emptyList()
        val result = mutableListOf<TextTrackOption>()
        p.currentTracks.groups.forEachIndexed { groupIndex, group ->
            if (group.type != C.TRACK_TYPE_TEXT) return@forEachIndexed
            for (trackIndex in 0 until group.length) {
                val format = group.getTrackFormat(trackIndex)
                val language = format.language?.takeIf { it.isNotBlank() && it != "und" }
                val languageName = language?.let { Locale.forLanguageTag(it).displayLanguage.ifBlank { it } }
                val label = listOfNotNull(format.label?.takeIf { it.isNotBlank() }, languageName)
                    .distinct()
                    .joinToString(" • ")
                    .ifBlank { "Subtitle ${result.size + 1}" }
                result += TextTrackOption(
                    id = "g$groupIndex:t$trackIndex",
                    label = label,
                    language = language,
                    groupIndex = groupIndex,
                    trackIndex = trackIndex,
                )
            }
        }
        return result
    }

    /** Pass null to restore automatic (adaptive) quality. */
    @androidx.media3.common.util.UnstableApi
    fun selectVideoQuality(option: VideoQualityOption?) {
        val p = exoPlayer ?: return
        val builder = p.trackSelectionParameters.buildUpon().clearOverridesOfType(C.TRACK_TYPE_VIDEO)
        if (option != null) {
            val group = p.currentTracks.groups.getOrNull(option.groupIndex)?.mediaTrackGroup ?: return
            if (option.trackIndex !in 0 until group.length) return
            builder.setOverrideForType(TrackSelectionOverride(group, option.trackIndex))
        }
        p.trackSelectionParameters = builder.build()
    }

    @androidx.media3.common.util.UnstableApi
    fun selectAudio(option: AudioTrackOption) {
        overrideTrack(C.TRACK_TYPE_AUDIO, option.groupIndex, option.trackIndex)
    }

    /** Pass null to turn subtitles off. */
    @androidx.media3.common.util.UnstableApi
    fun selectText(option: TextTrackOption?) {
        val p = exoPlayer ?: return
        val builder = p.trackSelectionParameters.buildUpon().clearOverridesOfType(C.TRACK_TYPE_TEXT)
        if (option == null) {
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
        } else {
            val group = p.currentTracks.groups.getOrNull(option.groupIndex)?.mediaTrackGroup ?: return
            if (option.trackIndex !in 0 until group.length) return
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            builder.setOverrideForType(TrackSelectionOverride(group, option.trackIndex))
        }
        p.trackSelectionParameters = builder.build()
    }

    @androidx.media3.common.util.UnstableApi
    private fun overrideTrack(type: Int, groupIndex: Int, trackIndex: Int) {
        val p = exoPlayer ?: return
        val group = p.currentTracks.groups.getOrNull(groupIndex)?.mediaTrackGroup ?: return
        if (type != p.currentTracks.groups[groupIndex].type) return
        if (trackIndex !in 0 until group.length) return
        val builder = p.trackSelectionParameters.buildUpon().clearOverridesOfType(type)
        builder.setOverrideForType(TrackSelectionOverride(group, trackIndex))
        if (type == C.TRACK_TYPE_TEXT) builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
        p.trackSelectionParameters = builder.build()
    }

    /**
     * Restores saved audio and subtitle language preferences using only the
     * tracks that the current media actually exposes.
     */
    @androidx.media3.common.util.UnstableApi
    fun applyPreferredTracks(audioLanguage: String?, subtitleLanguage: String?) {
        if (exoPlayer == null) return
        val audio = audioTracks()
        val audioChoice = TrackMatcher.findBest(
            audio.map { TrackChoice(it.id, it.language, it.label) },
            audioLanguage,
        )
        if (audioChoice != null) {
            audio.firstOrNull { it.id == audioChoice.id }?.let(::selectAudio)
        }
        if (subtitleLanguage.isNullOrBlank()) {
            selectText(null)
        } else {
            val text = textTracks()
            val textChoice = TrackMatcher.findBest(
                text.map { TrackChoice(it.id, it.language, it.label) },
                subtitleLanguage,
            )
            if (textChoice != null) {
                text.firstOrNull { it.id == textChoice.id }?.let(::selectText)
            } else {
                selectText(null)
            }
        }
    }

    fun currentTracksSnapshot(): Tracks? = exoPlayer?.currentTracks

    fun selectedAudioOption(): AudioTrackOption? {
        val p = exoPlayer ?: return null
        val options = audioTracks()
        p.currentTracks.groups.forEachIndexed { groupIndex, group ->
            if (group.type == C.TRACK_TYPE_AUDIO) {
                for (trackIndex in 0 until group.length) {
                    if (group.isTrackSelected(trackIndex)) {
                        return options.firstOrNull { it.groupIndex == groupIndex && it.trackIndex == trackIndex }
                    }
                }
            }
        }
        return null
    }

    fun selectedTextOption(): TextTrackOption? {
        val p = exoPlayer ?: return null
        val options = textTracks()
        p.currentTracks.groups.forEachIndexed { groupIndex, group ->
            if (group.type == C.TRACK_TYPE_TEXT) {
                for (trackIndex in 0 until group.length) {
                    if (group.isTrackSelected(trackIndex)) {
                        return options.firstOrNull { it.groupIndex == groupIndex && it.trackIndex == trackIndex }
                    }
                }
            }
        }
        return null
    }
}
