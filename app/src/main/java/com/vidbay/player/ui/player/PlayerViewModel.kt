package com.vidbay.player.ui.player

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import com.vidbay.player.data.local.prefs.UserPreferencesRepository
import com.vidbay.player.data.model.AspectRatioMode
import com.vidbay.player.data.repository.PlaybackHistoryRepository
import com.vidbay.player.util.UriMetadataHelper
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class PlayerViewModel(
    private val appContext: Context,
    private val playbackHistoryRepository: PlaybackHistoryRepository,
    private val userPreferencesRepository: UserPreferencesRepository
) : ViewModel() {

    private val controller = PlayerController(appContext)
    val exoPlayer: ExoPlayer
        get() = controller.exoPlayer

    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    private var currentMediaKey: String? = null
    private var openJob: Job? = null
    private var progressTickerJob: Job? = null
    private var resumeBadgeJob: Job? = null
    private var isReleased = false

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _uiState.update {
                it.copy(
                    isPlaying = isPlaying,
                    currentPositionMs = controller.currentPositionMs(),
                    durationMs = controller.durationMs().takeIf { d -> d > 0L } ?: it.durationMs
                )
            }
            if (isPlaying) {
                startProgressTicker()
            } else {
                stopProgressTicker()
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val duration = controller.durationMs()
            val position = controller.currentPositionMs()
            when (playbackState) {
                Player.STATE_BUFFERING -> {
                    _uiState.update { it.copy(isBuffering = true) }
                }
                Player.STATE_READY -> {
                    _uiState.update {
                        it.copy(
                            isBuffering = false,
                            isEnded = false,
                            durationMs = duration.takeIf { d -> d > 0L } ?: it.durationMs,
                            currentPositionMs = position,
                            errorMessage = null
                        )
                    }
                }
                Player.STATE_ENDED -> {
                    _uiState.update {
                        it.copy(
                            isBuffering = false,
                            isPlaying = false,
                            isEnded = true,
                            currentPositionMs = duration.takeIf { d -> d > 0L } ?: position
                        )
                    }
                    persistCurrentProgress(forceDurationMs = duration)
                }
                Player.STATE_IDLE -> {
                    _uiState.update { it.copy(isBuffering = false) }
                }
            }
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            if (videoSize.width > 0 && videoSize.height > 0) {
                _uiState.update {
                    it.copy(
                        videoWidth = videoSize.width,
                        videoHeight = videoSize.height
                    )
                }
            }
        }

        override fun onTracksChanged(tracks: Tracks) {
            val subtitleOptions = controller.extractSubtitleTracks(tracks)
            _uiState.update { it.copy(subtitleTracks = subtitleOptions) }
        }

        override fun onPlayerError(error: PlaybackException) {
            val message = when (error.errorCode) {
                PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
                PlaybackException.ERROR_CODE_IO_NO_PERMISSION ->
                    "File video tidak dapat diakses atau tidak ditemukan."
                PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
                PlaybackException.ERROR_CODE_DECODING_FAILED ->
                    "Codec video/audio tidak didukung oleh perangkat ini."
                PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
                PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED ->
                    "Format video rusak atau tidak didukung."
                else ->
                    "Gagal memutar video (${error.errorCodeName})."
            }
            _uiState.update {
                it.copy(
                    isBuffering = false,
                    isPlaying = false,
                    errorMessage = message
                )
            }
        }
    }

    init {
        controller.addListener(playerListener)
    }

    fun openVideo(uri: Uri, explicitTitle: String?) {
        val mediaKey = uri.toString()
        if (currentMediaKey == mediaKey && _uiState.value.errorMessage == null) {
            return
        }

        // Persist previous video's position before switching (e.g. via onNewIntent).
        if (currentMediaKey != null && currentMediaKey != mediaKey) {
            persistCurrentProgress()
        }

        currentMediaKey = mediaKey
        openJob?.cancel()
        resumeBadgeJob?.cancel()

        _uiState.update {
            it.copy(
                videoUri = uri,
                title = explicitTitle?.takeIf { t -> t.isNotBlank() } ?: "",
                isBuffering = true,
                isEnded = false,
                currentPositionMs = 0L,
                durationMs = 0L,
                videoWidth = 0,
                videoHeight = 0,
                subtitleTracks = emptyList(),
                externalSubtitleLabel = null,
                resumedFromMs = 0L,
                errorMessage = null
            )
        }

        openJob = viewModelScope.launch {
            val (prefs, resumePos, resolvedTitle) = coroutineScope {
                val prefsDeferred = async { userPreferencesRepository.userPreferencesFlow.first() }
                val resumeDeferred = async { playbackHistoryRepository.getResumePosition(mediaKey) }
                val titleDeferred = async {
                    explicitTitle?.takeIf { it.isNotBlank() }
                        ?: UriMetadataHelper.resolveDisplayName(appContext, uri)
                }
                Triple(prefsDeferred.await(), resumeDeferred.await(), titleDeferred.await())
            }

            _uiState.update {
                it.copy(
                    title = resolvedTitle,
                    playbackSpeed = prefs.defaultPlaybackSpeed,
                    aspectRatioMode = prefs.defaultAspectRatio,
                    currentPositionMs = resumePos,
                    resumedFromMs = resumePos
                )
            }

            controller.loadMedia(
                uri = uri,
                startPositionMs = resumePos,
                playbackSpeed = prefs.defaultPlaybackSpeed,
                playWhenReady = true
            )

            if (resumePos > 0L) {
                resumeBadgeJob = viewModelScope.launch {
                    delay(3_200L)
                    _uiState.update { it.copy(resumedFromMs = 0L) }
                }
            }
        }
    }

    fun togglePlayPause() {
        controller.togglePlayPause()
    }

    fun seekTo(positionMs: Long) {
        controller.seekTo(positionMs)
        _uiState.update {
            it.copy(
                currentPositionMs = controller.currentPositionMs(),
                isEnded = false
            )
        }
    }

    fun seekBy(deltaMs: Long): Long {
        val newPos = controller.seekBy(deltaMs)
        _uiState.update {
            it.copy(
                currentPositionMs = newPos,
                isEnded = false
            )
        }
        return newPos
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.0f)
        controller.setPlaybackSpeed(clamped)
        _uiState.update { it.copy(playbackSpeed = clamped) }
        viewModelScope.launch {
            userPreferencesRepository.setDefaultPlaybackSpeed(clamped)
        }
    }

    fun cycleAspectRatio(): AspectRatioMode {
        val nextMode = _uiState.value.aspectRatioMode.next()
        setAspectRatio(nextMode)
        return nextMode
    }

    fun setAspectRatio(mode: AspectRatioMode) {
        _uiState.update { it.copy(aspectRatioMode = mode) }
        viewModelScope.launch {
            userPreferencesRepository.setDefaultAspectRatio(mode)
        }
    }

    fun toggleScreenLock() {
        _uiState.update { it.copy(isScreenLocked = !it.isScreenLocked) }
    }

    fun selectSubtitleTrack(option: SubtitleTrackOption) {
        controller.selectSubtitleTrack(option)
        _uiState.update { state ->
            state.copy(
                subtitleTracks = state.subtitleTracks.map {
                    it.copy(isSelected = it.id == option.id)
                }
            )
        }
    }

    fun loadExternalSubtitle(subtitleUri: Uri) {
        val videoUri = _uiState.value.videoUri ?: return
        val resumePos = controller.currentPositionMs()
        val wasPlaying = _uiState.value.isPlaying
        val speed = _uiState.value.playbackSpeed

        viewModelScope.launch {
            val fileName = UriMetadataHelper.resolveRawFileName(appContext, subtitleUri)
            _uiState.update {
                it.copy(externalSubtitleLabel = fileName ?: "Subtitle Eksternal")
            }
            controller.loadMedia(
                uri = videoUri,
                startPositionMs = resumePos,
                playbackSpeed = speed,
                playWhenReady = wasPlaying,
                externalSubtitleUri = subtitleUri,
                externalSubtitleName = fileName
            )
        }
    }

    fun retryCurrentVideo() {
        val uri = _uiState.value.videoUri ?: return
        val title = _uiState.value.title
        currentMediaKey = null
        openVideo(uri, title)
    }

    fun onLifecyclePause() {
        persistCurrentProgress()
        if (!isReleased) {
            controller.pause()
        }
    }

    fun onLifecycleStop() {
        persistCurrentProgress()
    }

    private fun persistCurrentProgress(forceDurationMs: Long? = null) {
        if (isReleased) return
        val mediaKey = currentMediaKey ?: return
        val duration = forceDurationMs ?: controller.durationMs().takeIf { it > 0L } ?: _uiState.value.durationMs
        if (duration <= 0L) return
        val position = if (forceDurationMs != null && _uiState.value.isEnded) {
            duration
        } else {
            controller.currentPositionMs()
        }
        playbackHistoryRepository.saveProgressAsync(
            mediaKey = mediaKey,
            positionMs = position,
            durationMs = duration
        )
    }

    private fun startProgressTicker() {
        progressTickerJob?.cancel()
        progressTickerJob = viewModelScope.launch {
            var tickCount = 0
            while (isActive) {
                val position = controller.currentPositionMs()
                val duration = controller.durationMs()
                _uiState.update { state ->
                    state.copy(
                        currentPositionMs = position,
                        durationMs = duration.takeIf { it > 0L } ?: state.durationMs
                    )
                }
                tickCount++
                if (tickCount % CHECKPOINT_TICK_INTERVAL == 0) {
                    persistCurrentProgress()
                }
                delay(PROGRESS_TICK_MS)
            }
        }
    }

    private fun stopProgressTicker() {
        progressTickerJob?.cancel()
        progressTickerJob = null
    }

    override fun onCleared() {
        persistCurrentProgress()
        stopProgressTicker()
        isReleased = true
        controller.removeListener(playerListener)
        controller.release()
        super.onCleared()
    }

    companion object {
        private const val PROGRESS_TICK_MS = 250L
        private const val CHECKPOINT_TICK_INTERVAL = 40 // ~10s periodic backup

        fun factory(
            appContext: Context,
            playbackHistoryRepository: PlaybackHistoryRepository,
            userPreferencesRepository: UserPreferencesRepository
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return PlayerViewModel(
                    appContext = appContext.applicationContext,
                    playbackHistoryRepository = playbackHistoryRepository,
                    userPreferencesRepository = userPreferencesRepository
                ) as T
            }
        }
    }
}
