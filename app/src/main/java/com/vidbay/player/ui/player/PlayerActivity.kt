package com.vidbay.player.ui.player

import android.content.Context
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Bundle
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import androidx.media3.ui.SubtitleView
import com.vidbay.player.VidbayApplication
import com.vidbay.player.data.model.AspectRatioMode
import com.vidbay.player.ui.common.Formatters
import com.vidbay.player.ui.player.components.GestureFeedback
import com.vidbay.player.ui.player.components.GestureHudOverlay
import com.vidbay.player.ui.player.components.PlayerControlsOverlay
import com.vidbay.player.ui.player.components.PlayerGestureLayer
import com.vidbay.player.ui.player.components.SpeedPickerSheet
import com.vidbay.player.ui.player.components.SubtitlePickerSheet
import com.vidbay.player.ui.theme.VidbayTheme
import com.vidbay.player.util.SystemUiHelper
import com.vidbay.player.util.UriMetadataHelper
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

class PlayerActivity : ComponentActivity() {

    private val playerViewModel: PlayerViewModel by lazy {
        val container = (application as VidbayApplication).container
        ViewModelProvider(
            this,
            PlayerViewModel.factory(
                appContext = applicationContext,
                playbackHistoryRepository = container.playbackHistoryRepository,
                userPreferencesRepository = container.userPreferencesRepository
            )
        )[PlayerViewModel::class.java]
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )
        SystemUiHelper.hideSystemBars(window)

        if (!handleIncomingIntent(intent)) {
            finish()
            return
        }

        setContent {
            VidbayTheme {
                PlayerRoute(
                    activity = this,
                    viewModel = playerViewModel,
                    onBack = { finish() }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            SystemUiHelper.hideSystemBars(window)
        }
    }

    override fun onPause() {
        super.onPause()
        playerViewModel.onLifecyclePause()
    }

    override fun onStop() {
        super.onStop()
        playerViewModel.onLifecycleStop()
    }

    private fun handleIncomingIntent(intent: Intent?): Boolean {
        val uri = extractVideoUri(intent) ?: return false
        val explicitTitle = intent?.getStringExtra(EXTRA_VIDEO_TITLE)
        playerViewModel.openVideo(uri = uri, explicitTitle = explicitTitle)
        return true
    }

    private fun extractVideoUri(intent: Intent?): Uri? {
        if (intent == null) return null
        intent.data?.let { return it }
        intent.getStringExtra(EXTRA_VIDEO_URI)?.takeIf { it.isNotBlank() }?.let {
            return Uri.parse(it)
        }
        val clipData = intent.clipData
        if (clipData != null && clipData.itemCount > 0) {
            clipData.getItemAt(0).uri?.let { return it }
        }
        return null
    }

    companion object {
        const val EXTRA_VIDEO_URI = "com.vidbay.player.EXTRA_VIDEO_URI"
        const val EXTRA_VIDEO_TITLE = "com.vidbay.player.EXTRA_VIDEO_TITLE"

        fun createIntent(context: Context, uri: Uri, title: String? = null): Intent =
            Intent(context, PlayerActivity::class.java).apply {
                data = uri
                putExtra(EXTRA_VIDEO_URI, uri.toString())
                if (!title.isNullOrBlank()) {
                    putExtra(EXTRA_VIDEO_TITLE, title)
                }
            }
    }
}

@Composable
private fun PlayerRoute(
    activity: ComponentActivity,
    viewModel: PlayerViewModel,
    onBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val coroutineScope = rememberCoroutineScope()

    var autoOrientedUri by remember { mutableStateOf<Uri?>(null) }
    var controlsVisible by remember { mutableStateOf(true) }
    var interactionNonce by remember { mutableIntStateOf(0) }
    var isScrubbing by remember { mutableStateOf(false) }
    var showSpeedSheet by remember { mutableStateOf(false) }
    var showSubtitleSheet by remember { mutableStateOf(false) }

    var gestureFeedback by remember { mutableStateOf<GestureFeedback>(GestureFeedback.None) }
    var transientHudJob by remember { mutableStateOf<Job?>(null) }
    var lastDoubleTapForward by remember { mutableStateOf<Boolean?>(null) }
    var doubleTapAccumSeconds by remember { mutableIntStateOf(0) }

    fun showTransientBanner(text: String) {
        transientHudJob?.cancel()
        gestureFeedback = GestureFeedback.InfoBanner(text)
        transientHudJob = coroutineScope.launch {
            delay(1_400L)
            if (gestureFeedback is GestureFeedback.InfoBanner) {
                gestureFeedback = GestureFeedback.None
            }
        }
    }

    fun triggerDoubleTapSeek(isForward: Boolean) {
        viewModel.seekBy(if (isForward) 10_000L else -10_000L)
        if (lastDoubleTapForward == isForward && gestureFeedback is GestureFeedback.DoubleTapSeek) {
            doubleTapAccumSeconds += 10
        } else {
            lastDoubleTapForward = isForward
            doubleTapAccumSeconds = 10
        }
        transientHudJob?.cancel()
        gestureFeedback = GestureFeedback.DoubleTapSeek(
            isForward = isForward,
            accumulatedSeconds = doubleTapAccumSeconds
        )
        transientHudJob = coroutineScope.launch {
            delay(750L)
            if (gestureFeedback is GestureFeedback.DoubleTapSeek) {
                gestureFeedback = GestureFeedback.None
            }
            lastDoubleTapForward = null
            doubleTapAccumSeconds = 0
        }
    }

    val subtitlePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { subtitleUri: Uri? ->
        SystemUiHelper.hideSystemBars(activity.window)
        if (subtitleUri == null) return@rememberLauncherForActivityResult
        coroutineScope.launch {
            val fileName = UriMetadataHelper.resolveRawFileName(activity, subtitleUri).orEmpty()
            val lower = fileName.lowercase(Locale.US)
            val isSupported = lower.endsWith(".srt") ||
                lower.endsWith(".vtt") ||
                lower.endsWith(".webvtt") ||
                lower.endsWith(".ass") ||
                lower.endsWith(".ssa")
            if (isSupported || fileName.isBlank()) {
                viewModel.loadExternalSubtitle(subtitleUri)
                showTransientBanner("Subtitle dimuat")
            } else {
                showTransientBanner("Format harus .srt atau .vtt")
            }
        }
    }

    // Intercept Back press while screen is locked so accidental touches don't exit playback.
    BackHandler(enabled = uiState.isScreenLocked) {
        controlsVisible = true
        interactionNonce++
    }

    // Keep screen awake only while actively playing or buffering.
    LaunchedEffect(uiState.isPlaying, uiState.isBuffering) {
        SystemUiHelper.setKeepScreenOn(
            window = activity.window,
            keepOn = uiState.isPlaying || uiState.isBuffering
        )
    }

    // Auto-orient once per video based on its natural aspect ratio.
    LaunchedEffect(uiState.videoUri, uiState.videoWidth, uiState.videoHeight) {
        val uri = uiState.videoUri
        if (uri != null && uri != autoOrientedUri && uiState.videoWidth > 0 && uiState.videoHeight > 0) {
            autoOrientedUri = uri
            SystemUiHelper.applyVideoOrientation(
                activity = activity,
                videoWidth = uiState.videoWidth,
                videoHeight = uiState.videoHeight
            )
        }
    }

    // Auto-hide controls overlay cleanly during playback or when locked.
    LaunchedEffect(
        controlsVisible,
        uiState.isPlaying,
        uiState.isScreenLocked,
        isScrubbing,
        showSpeedSheet,
        showSubtitleSheet,
        interactionNonce
    ) {
        if (!controlsVisible || isScrubbing || showSpeedSheet || showSubtitleSheet) return@LaunchedEffect
        if (uiState.isScreenLocked) {
            delay(2_800L)
            controlsVisible = false
        } else if (uiState.isPlaying) {
            delay(3_500L)
            controlsVisible = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        Media3VideoSurface(
            exoPlayer = viewModel.exoPlayer,
            aspectRatioMode = uiState.aspectRatioMode,
            modifier = Modifier.fillMaxSize()
        )

        if (uiState.errorMessage == null) {
            PlayerGestureLayer(
                activity = activity,
                isScreenLocked = uiState.isScreenLocked,
                currentPositionMs = uiState.currentPositionMs,
                durationMs = uiState.durationMs,
                onSingleTap = {
                    controlsVisible = !controlsVisible
                    if (controlsVisible) interactionNonce++
                },
                onDoubleTapSeek = { isForward ->
                    triggerDoubleTapSeek(isForward)
                },
                onDoubleTapCenter = {
                    viewModel.togglePlayPause()
                },
                onGestureFeedback = { feedback ->
                    transientHudJob?.cancel()
                    gestureFeedback = feedback
                },
                onCommitSeek = { targetPositionMs ->
                    viewModel.seekTo(targetPositionMs)
                },
                onGestureEnd = {
                    transientHudJob?.cancel()
                    gestureFeedback = GestureFeedback.None
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        if (uiState.isBuffering && uiState.errorMessage == null) {
            CircularProgressIndicator(
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        if (uiState.errorMessage == null) {
            PlayerControlsOverlay(
                uiState = uiState,
                visible = controlsVisible,
                onBack = onBack,
                onTogglePlayPause = { viewModel.togglePlayPause() },
                onSeekTo = { positionMs -> viewModel.seekTo(positionMs) },
                onRewind10s = { triggerDoubleTapSeek(isForward = false) },
                onForward10s = { triggerDoubleTapSeek(isForward = true) },
                onToggleLock = {
                    viewModel.toggleScreenLock()
                    controlsVisible = true
                    interactionNonce++
                },
                onOpenSpeedPicker = { showSpeedSheet = true },
                onOpenSubtitlePicker = { showSubtitleSheet = true },
                onCycleAspectRatio = {
                    val nextMode = viewModel.cycleAspectRatio()
                    showTransientBanner(nextMode.label)
                },
                onToggleOrientation = {
                    SystemUiHelper.toggleOrientation(activity)
                },
                onScrubbingChanged = { scrubbing ->
                    isScrubbing = scrubbing
                    if (!scrubbing) interactionNonce++
                },
                onUserInteraction = { interactionNonce++ },
                modifier = Modifier.fillMaxSize()
            )

            GestureHudOverlay(
                feedback = gestureFeedback,
                modifier = Modifier.fillMaxSize()
            )
        }

        if (uiState.resumedFromMs > 0L && uiState.errorMessage == null) {
            Text(
                text = "Dilanjutkan dari ${Formatters.formatDuration(uiState.resumedFromMs)}",
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 112.dp)
                    .background(
                        color = Color.Black.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(20.dp)
                    )
                    .padding(horizontal = 14.dp, vertical = 7.dp)
            )
        }

        val errorMessage = uiState.errorMessage
        if (errorMessage != null) {
            PlayerErrorOverlay(
                message = errorMessage,
                onRetry = { viewModel.retryCurrentVideo() },
                onBack = onBack
            )
        }
    }

    if (showSpeedSheet) {
        SpeedPickerSheet(
            currentSpeed = uiState.playbackSpeed,
            onSelectSpeed = { speed ->
                viewModel.setPlaybackSpeed(speed)
            },
            onDismiss = {
                showSpeedSheet = false
                SystemUiHelper.hideSystemBars(activity.window)
            }
        )
    }

    if (showSubtitleSheet) {
        SubtitlePickerSheet(
            tracks = uiState.subtitleTracks,
            onSelectTrack = { track ->
                viewModel.selectSubtitleTrack(track)
            },
            onPickExternalSubtitle = {
                subtitlePickerLauncher.launch(arrayOf("*/*"))
            },
            onDismiss = {
                showSubtitleSheet = false
                SystemUiHelper.hideSystemBars(activity.window)
            }
        )
    }
}

@OptIn(UnstableApi::class)
@Composable
internal fun Media3VideoSurface(
    exoPlayer: ExoPlayer,
    aspectRatioMode: AspectRatioMode,
    modifier: Modifier = Modifier
) {
    AndroidView(
        modifier = modifier,
        factory = { context ->
            PlayerView(context).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                player = exoPlayer
                useController = false
                keepScreenOn = false
                setShutterBackgroundColor(AndroidColor.BLACK)
                resizeMode = PlayerController.toResizeMode(aspectRatioMode)
                subtitleView?.apply {
                    setStyle(
                        CaptionStyleCompat(
                            AndroidColor.WHITE,
                            AndroidColor.TRANSPARENT,
                            AndroidColor.TRANSPARENT,
                            CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW,
                            AndroidColor.BLACK,
                            null
                        )
                    )
                    setFractionalTextSize(SubtitleView.DEFAULT_TEXT_SIZE_FRACTION * 1.05f)
                }
            }
        },
        update = { playerView ->
            if (playerView.player !== exoPlayer) {
                playerView.player = exoPlayer
            }
            val targetResizeMode = PlayerController.toResizeMode(aspectRatioMode)
            if (playerView.resizeMode != targetResizeMode) {
                playerView.resizeMode = targetResizeMode
            }
        },
        onRelease = { playerView ->
            playerView.player = null
        }
    )
}

@Composable
internal fun PlayerErrorOverlay(
    message: String,
    onRetry: () -> Unit,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.88f))
            .padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "Tidak Dapat Memutar Video",
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = onBack) {
                Text("Kembali")
            }
            Button(onClick = onRetry) {
                Text("Coba Lagi")
            }
        }
    }
}
