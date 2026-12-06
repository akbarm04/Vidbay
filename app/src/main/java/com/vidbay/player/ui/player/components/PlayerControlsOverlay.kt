package com.vidbay.player.ui.player.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vidbay.player.ui.common.Formatters
import com.vidbay.player.ui.common.VidbayIcons
import com.vidbay.player.ui.player.PlayerUiState

@Composable
fun PlayerControlsOverlay(
    uiState: PlayerUiState,
    visible: Boolean,
    onBack: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onRewind10s: () -> Unit,
    onForward10s: () -> Unit,
    onToggleLock: () -> Unit,
    onOpenSpeedPicker: () -> Unit,
    onOpenSubtitlePicker: () -> Unit,
    onCycleAspectRatio: () -> Unit,
    onToggleOrientation: () -> Unit,
    onScrubbingChanged: (Boolean) -> Unit,
    onUserInteraction: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(animationSpec = tween(durationMillis = 140)),
        exit = fadeOut(animationSpec = tween(durationMillis = 160)),
        modifier = modifier.fillMaxSize()
    ) {
        if (uiState.isScreenLocked) {
            LockedControlsOverlay(
                onUnlock = {
                    onToggleLock()
                    onUserInteraction()
                }
            )
        } else {
            UnlockedControlsOverlay(
                uiState = uiState,
                onBack = onBack,
                onTogglePlayPause = {
                    onTogglePlayPause()
                    onUserInteraction()
                },
                onSeekTo = { pos ->
                    onSeekTo(pos)
                    onUserInteraction()
                },
                onRewind10s = {
                    onRewind10s()
                    onUserInteraction()
                },
                onForward10s = {
                    onForward10s()
                    onUserInteraction()
                },
                onToggleLock = onToggleLock,
                onOpenSpeedPicker = {
                    onUserInteraction()
                    onOpenSpeedPicker()
                },
                onOpenSubtitlePicker = {
                    onUserInteraction()
                    onOpenSubtitlePicker()
                },
                onCycleAspectRatio = {
                    onCycleAspectRatio()
                    onUserInteraction()
                },
                onToggleOrientation = {
                    onToggleOrientation()
                    onUserInteraction()
                },
                onScrubbingChanged = onScrubbingChanged
            )
        }
    }
}

@Composable
private fun LockedControlsOverlay(
    onUnlock: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .displayCutoutPadding()
            .padding(20.dp)
    ) {
        Row(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .clip(RoundedCornerShape(24.dp))
                .background(Color.Black.copy(alpha = 0.72f))
                .clickable(onClick = onUnlock)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = VidbayIcons.LockOpen,
                contentDescription = "Buka Kunci Layar",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Buka Kunci",
                style = MaterialTheme.typography.labelMedium,
                color = Color.White
            )
        }
    }
}

@Composable
private fun UnlockedControlsOverlay(
    uiState: PlayerUiState,
    onBack: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onRewind10s: () -> Unit,
    onForward10s: () -> Unit,
    onToggleLock: () -> Unit,
    onOpenSpeedPicker: () -> Unit,
    onOpenSubtitlePicker: () -> Unit,
    onCycleAspectRatio: () -> Unit,
    onToggleOrientation: () -> Unit,
    onScrubbingChanged: (Boolean) -> Unit
) {
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPositionMs by remember { mutableLongStateOf(0L) }

    val durationMs = uiState.durationMs.coerceAtLeast(0L)
    val shownPositionMs = if (isScrubbing) scrubPositionMs else uiState.currentPositionMs
    val sliderFraction = if (durationMs > 0L) {
        (shownPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    val hasActiveSubtitle = uiState.subtitleTracks.any { it.isSelected && !it.isOffOption }

    Box(modifier = Modifier.fillMaxSize()) {
        // Top gradient scrim + header bar
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.78f),
                            Color.Black.copy(alpha = 0.25f),
                            Color.Transparent
                        )
                    )
                )
                .statusBarsPadding()
                .displayCutoutPadding()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = VidbayIcons.ArrowBack,
                    contentDescription = "Kembali",
                    tint = Color.White
                )
            }

            Text(
                text = uiState.title,
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 6.dp)
            )

            // Playback speed quick pill
            Text(
                text = "${formatSpeed(uiState.playbackSpeed)}x",
                style = MaterialTheme.typography.labelMedium,
                color = if (uiState.playbackSpeed != 1.0f) {
                    MaterialTheme.colorScheme.primary
                } else {
                    Color.White
                },
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.White.copy(alpha = 0.14f))
                    .clickable(onClick = onOpenSpeedPicker)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            )

            Spacer(modifier = Modifier.width(6.dp))

            IconButton(onClick = onOpenSubtitlePicker) {
                Icon(
                    imageVector = VidbayIcons.Subtitles,
                    contentDescription = "Subtitle",
                    tint = if (hasActiveSubtitle) MaterialTheme.colorScheme.primary else Color.White
                )
            }
        }

        // Center transport controls
        Row(
            modifier = Modifier.align(Alignment.Center),
            horizontalArrangement = Arrangement.spacedBy(28.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onRewind10s,
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.48f))
            ) {
                Icon(
                    imageVector = VidbayIcons.FastRewind,
                    contentDescription = "Mundur 10 detik",
                    tint = Color.White,
                    modifier = Modifier.size(26.dp)
                )
            }

            IconButton(
                onClick = onTogglePlayPause,
                modifier = Modifier
                    .size(62.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.62f))
            ) {
                val centerIcon = when {
                    uiState.isEnded -> VidbayIcons.Replay
                    uiState.isPlaying -> VidbayIcons.Pause
                    else -> VidbayIcons.PlayArrow
                }
                Icon(
                    imageVector = centerIcon,
                    contentDescription = if (uiState.isPlaying) "Jeda" else "Putar",
                    tint = Color.White,
                    modifier = Modifier.size(34.dp)
                )
            }

            IconButton(
                onClick = onForward10s,
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.48f))
            ) {
                Icon(
                    imageVector = VidbayIcons.FastForward,
                    contentDescription = "Maju 10 detik",
                    tint = Color.White,
                    modifier = Modifier.size(26.dp)
                )
            }
        }

        // Bottom gradient scrim + seekbar + utility controls
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.35f),
                            Color.Black.copy(alpha = 0.84f)
                        )
                    )
                )
                .navigationBarsPadding()
                .displayCutoutPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            if (isScrubbing && durationMs > 0L) {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "${Formatters.formatDuration(scrubPositionMs)} / ${Formatters.formatDuration(durationMs)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        modifier = Modifier
                            .background(
                                color = Color.Black.copy(alpha = 0.78f),
                                shape = RoundedCornerShape(8.dp)
                            )
                            .padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
            }

            // Seekbar + timestamps
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = Formatters.formatDuration(shownPositionMs),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White
                )

                Slider(
                    value = sliderFraction,
                    onValueChange = { fraction ->
                        if (!isScrubbing) {
                            isScrubbing = true
                            onScrubbingChanged(true)
                        }
                        scrubPositionMs = (fraction * durationMs).toLong().coerceIn(0L, durationMs)
                    },
                    onValueChangeFinished = {
                        if (isScrubbing) {
                            val target = scrubPositionMs
                            isScrubbing = false
                            onScrubbingChanged(false)
                            onSeekTo(target)
                        }
                    },
                    enabled = durationMs > 0L,
                    colors = SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.primary,
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                        inactiveTrackColor = Color.White.copy(alpha = 0.28f)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 10.dp)
                )

                Text(
                    text = Formatters.formatDuration(durationMs),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.85f)
                )
            }

            // Bottom quick action bar (Lock | Aspect Ratio | Rotate)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                UtilityActionChip(
                    icon = VidbayIcons.Lock,
                    label = "Kunci",
                    onClick = onToggleLock
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    UtilityActionChip(
                        icon = VidbayIcons.AspectRatio,
                        label = uiState.aspectRatioMode.label,
                        onClick = onCycleAspectRatio
                    )
                    UtilityActionChip(
                        icon = VidbayIcons.ScreenRotation,
                        label = "Putar",
                        onClick = onToggleOrientation
                    )
                }
            }
        }
    }
}

@Composable
private fun UtilityActionChip(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = Color.White,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = Color.White
        )
    }
}
