package com.vidbay.player.ui.player

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import com.vidbay.player.data.model.AspectRatioMode
import java.util.Locale

/**
 * Encapsulates AndroidX Media3 ExoPlayer configured specifically for ultra-lightweight
 * local offline video playback:
 * - Hardware MediaCodec decoders prioritized first with safe fallback.
 * - Compact local-storage LoadControl buffer to keep RAM below 100 MB on 1080p video
 *   and achieve sub-400 ms time-to-first-frame.
 */
@OptIn(UnstableApi::class)
class PlayerController(context: Context) {

    private val appContext = context.applicationContext

    val exoPlayer: ExoPlayer = buildLocalExoPlayer(appContext)

    private fun buildLocalExoPlayer(context: Context): ExoPlayer {
        val renderersFactory = DefaultRenderersFactory(context)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF)
            .setEnableDecoderFallback(true)

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                LOCAL_MIN_BUFFER_MS,
                LOCAL_MAX_BUFFER_MS,
                LOCAL_BUFFER_FOR_PLAYBACK_MS,
                LOCAL_BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS
            )
            .setTargetBufferBytes(LOCAL_TARGET_BUFFER_BYTES)
            .setPrioritizeTimeOverSizeThresholds(false)
            .build()

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        return ExoPlayer.Builder(context, renderersFactory)
            .setLoadControl(loadControl)
            .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(true)
            .setSeekBackIncrementMs(DEFAULT_SEEK_INCREMENT_MS)
            .setSeekForwardIncrementMs(DEFAULT_SEEK_INCREMENT_MS)
            .build()
    }

    fun addListener(listener: Player.Listener) {
        exoPlayer.addListener(listener)
    }

    fun removeListener(listener: Player.Listener) {
        exoPlayer.removeListener(listener)
    }

    fun loadMedia(
        uri: Uri,
        startPositionMs: Long,
        playbackSpeed: Float,
        playWhenReady: Boolean = true,
        externalSubtitleUri: Uri? = null,
        externalSubtitleName: String? = null
    ) {
        val itemBuilder = MediaItem.Builder().setUri(uri)

        if (externalSubtitleUri != null) {
            val mimeType = resolveSubtitleMimeType(externalSubtitleUri, externalSubtitleName)
            val subtitleConfig = MediaItem.SubtitleConfiguration.Builder(externalSubtitleUri)
                .setMimeType(mimeType)
                .setLabel(externalSubtitleName?.substringBeforeLast('.') ?: "Subtitle Eksternal")
                .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                .build()
            itemBuilder.setSubtitleConfigurations(listOf(subtitleConfig))

            // Ensure text tracks are re-enabled so the newly loaded external subtitle renders immediately.
            exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                .buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                .build()
        }

        val safeStartPos = startPositionMs.coerceAtLeast(0L)
        exoPlayer.setMediaItem(itemBuilder.build(), safeStartPos)
        exoPlayer.setPlaybackSpeed(playbackSpeed.coerceIn(0.5f, 2.0f))
        exoPlayer.playWhenReady = playWhenReady
        exoPlayer.prepare()
    }

    fun togglePlayPause() {
        if (exoPlayer.playbackState == Player.STATE_ENDED) {
            exoPlayer.seekTo(0L)
            exoPlayer.playWhenReady = true
            exoPlayer.play()
        } else if (exoPlayer.isPlaying) {
            exoPlayer.pause()
        } else {
            exoPlayer.play()
        }
    }

    fun pause() {
        exoPlayer.pause()
    }

    fun seekTo(positionMs: Long) {
        val duration = exoPlayer.duration
        val target = if (duration > 0L && duration != C.TIME_UNSET) {
            positionMs.coerceIn(0L, duration)
        } else {
            positionMs.coerceAtLeast(0L)
        }
        exoPlayer.seekTo(target)
    }

    fun seekBy(deltaMs: Long): Long {
        val target = exoPlayer.currentPosition + deltaMs
        seekTo(target)
        return exoPlayer.currentPosition
    }

    fun setPlaybackSpeed(speed: Float) {
        exoPlayer.setPlaybackSpeed(speed.coerceIn(0.5f, 2.0f))
    }

    fun currentPositionMs(): Long = exoPlayer.currentPosition.coerceAtLeast(0L)

    fun durationMs(): Long {
        val raw = exoPlayer.duration
        return if (raw == C.TIME_UNSET || raw < 0L) 0L else raw
    }

    fun extractSubtitleTracks(tracks: Tracks): List<SubtitleTrackOption> {
        val options = mutableListOf<SubtitleTrackOption>()
        var anySelected = false
        var trackCounter = 0

        tracks.groups.forEachIndexed { groupIndex, group ->
            if (group.type != C.TRACK_TYPE_TEXT) return@forEachIndexed
            for (trackIndex in 0 until group.length) {
                if (!group.isTrackSupported(trackIndex)) continue
                trackCounter++
                val format = group.getTrackFormat(trackIndex)
                val selected = group.isTrackSelected(trackIndex)
                if (selected) anySelected = true

                val label = buildSubtitleLabel(format.label, format.language, trackCounter)
                options.add(
                    SubtitleTrackOption(
                        id = "${groupIndex}_${trackIndex}",
                        label = label,
                        groupIndex = groupIndex,
                        trackIndex = trackIndex,
                        isSelected = selected,
                        isOffOption = false
                    )
                )
            }
        }

        val offOption = SubtitleTrackOption(
            id = "off",
            label = "Nonaktif",
            isSelected = !anySelected,
            isOffOption = true
        )
        return listOf(offOption) + options
    }

    fun selectSubtitleTrack(option: SubtitleTrackOption) {
        if (option.isOffOption) {
            exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                .buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                .build()
            return
        }

        val group = exoPlayer.currentTracks.groups.getOrNull(option.groupIndex) ?: return
        if (group.type != C.TRACK_TYPE_TEXT || option.trackIndex !in 0 until group.length) return

        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
            .addOverride(TrackSelectionOverride(group.mediaTrackGroup, option.trackIndex))
            .build()
    }

    fun release() {
        exoPlayer.release()
    }

    private fun buildSubtitleLabel(label: String?, language: String?, index: Int): String {
        val cleanLabel = label?.trim().orEmpty()
        val cleanLang = language?.trim()?.takeIf {
            it.isNotEmpty() && !it.equals(C.LANGUAGE_UNDETERMINED, ignoreCase = true)
        }?.let { code ->
            Locale.forLanguageTag(code).getDisplayLanguage(Locale.getDefault())
                .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() }
        }.orEmpty()

        return when {
            cleanLabel.isNotEmpty() && cleanLang.isNotEmpty() && !cleanLabel.contains(cleanLang, ignoreCase = true) ->
                "$cleanLabel ($cleanLang)"
            cleanLabel.isNotEmpty() -> cleanLabel
            cleanLang.isNotEmpty() -> "$cleanLang #$index"
            else -> "Track Subtitle $index"
        }
    }

    private fun resolveSubtitleMimeType(uri: Uri, fileName: String?): String {
        val nameLower = (fileName ?: uri.lastPathSegment ?: "").lowercase(Locale.US)
        return when {
            nameLower.endsWith(".vtt") || nameLower.endsWith(".webvtt") -> MimeTypes.TEXT_VTT
            nameLower.endsWith(".srt") -> MimeTypes.APPLICATION_SUBRIP
            nameLower.endsWith(".ass") || nameLower.endsWith(".ssa") -> MimeTypes.TEXT_SSA
            else -> {
                val resolverType = appContext.contentResolver.getType(uri)?.lowercase(Locale.US)
                when {
                    resolverType?.contains("vtt") == true -> MimeTypes.TEXT_VTT
                    resolverType?.contains("subrip") == true || resolverType?.contains("srt") == true ->
                        MimeTypes.APPLICATION_SUBRIP
                    else -> MimeTypes.APPLICATION_SUBRIP
                }
            }
        }
    }

    companion object {
        private const val LOCAL_MIN_BUFFER_MS = 4_000
        private const val LOCAL_MAX_BUFFER_MS = 12_000
        private const val LOCAL_BUFFER_FOR_PLAYBACK_MS = 500
        private const val LOCAL_BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS = 1_000
        private const val LOCAL_TARGET_BUFFER_BYTES = 16 * 1024 * 1024 // 16 MB cap
        private const val DEFAULT_SEEK_INCREMENT_MS = 10_000L

        fun toResizeMode(mode: AspectRatioMode): Int = when (mode) {
            AspectRatioMode.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
            AspectRatioMode.FILL_CROP -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            AspectRatioMode.STRETCH -> AspectRatioFrameLayout.RESIZE_MODE_FILL
        }
    }
}
