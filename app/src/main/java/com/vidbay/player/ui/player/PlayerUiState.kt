package com.vidbay.player.ui.player

import android.net.Uri
import androidx.compose.runtime.Immutable
import com.vidbay.player.data.model.AspectRatioMode

@Immutable
data class SubtitleTrackOption(
    val id: String,
    val label: String,
    val groupIndex: Int = -1,
    val trackIndex: Int = -1,
    val isSelected: Boolean = false,
    val isOffOption: Boolean = false
)

@Immutable
data class PlayerUiState(
    val videoUri: Uri? = null,
    val title: String = "",
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = true,
    val isEnded: Boolean = false,
    val currentPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val aspectRatioMode: AspectRatioMode = AspectRatioMode.FIT,
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    val isScreenLocked: Boolean = false,
    val subtitleTracks: List<SubtitleTrackOption> = emptyList(),
    val externalSubtitleLabel: String? = null,
    val resumedFromMs: Long = 0L,
    val errorMessage: String? = null
) {
    companion object {
        val PLAYBACK_SPEEDS: List<Float> = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
    }
}
