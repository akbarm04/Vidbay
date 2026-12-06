package com.vidbay.player.ui.player.components

import android.app.Activity
import android.content.Context
import android.media.AudioManager
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.vidbay.player.util.SystemUiHelper
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

private enum class DragMode {
    UNDECIDED,
    BRIGHTNESS,
    VOLUME,
    SEEK
}

@Composable
fun PlayerGestureLayer(
    activity: Activity,
    isScreenLocked: Boolean,
    currentPositionMs: Long,
    durationMs: Long,
    onSingleTap: () -> Unit,
    onDoubleTapSeek: (isForward: Boolean) -> Unit,
    onDoubleTapCenter: () -> Unit,
    onGestureFeedback: (GestureFeedback) -> Unit,
    onCommitSeek: (Long) -> Unit,
    onGestureEnd: () -> Unit,
    modifier: Modifier = Modifier
) {
    val audioManager = remember(activity) {
        activity.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }
    val edgeMarginPx = with(LocalDensity.current) { 24.dp.toPx() }

    val lockedState by rememberUpdatedState(isScreenLocked)
    val posState by rememberUpdatedState(currentPositionMs)
    val durState by rememberUpdatedState(durationMs)
    val singleTapState by rememberUpdatedState(onSingleTap)
    val doubleTapSeekState by rememberUpdatedState(onDoubleTapSeek)
    val doubleTapCenterState by rememberUpdatedState(onDoubleTapCenter)
    val feedbackState by rememberUpdatedState(onGestureFeedback)
    val commitSeekState by rememberUpdatedState(onCommitSeek)
    val gestureEndState by rememberUpdatedState(onGestureEnd)

    Box(
        modifier = modifier
            .fillMaxSize()
            // Drag detector runs BEFORE tap detector so crossing touchSlop cleanly cancels taps.
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (lockedState) return@awaitEachGesture

                    val widthPx = size.width.toFloat().coerceAtLeast(1f)
                    val heightPx = size.height.toFloat().coerceAtLeast(1f)

                    // Avoid hijacking Android edge back / notification shade swipes.
                    val startX = down.position.x
                    val startY = down.position.y
                    if (
                        startX < edgeMarginPx ||
                        startX > widthPx - edgeMarginPx ||
                        startY < edgeMarginPx ||
                        startY > heightPx - edgeMarginPx
                    ) {
                        return@awaitEachGesture
                    }

                    val touchSlop = viewConfiguration.touchSlop
                    var dragMode = DragMode.UNDECIDED
                    var totalDx = 0f
                    var totalDy = 0f

                    var startBrightness = 0.5f
                    var maxVolume = 15
                    var startVolumeFloat = 0f
                    var lastAppliedVolume = -1
                    var startSeekPosMs = 0L
                    var activeDurationMs = 0L
                    var pendingSeekTargetMs = 0L

                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break

                            // Abort gesture if multi-touch begins.
                            if (event.changes.count { it.pressed } > 1) break

                            val delta = change.positionChange()
                            totalDx += delta.x
                            totalDy += delta.y

                            if (dragMode == DragMode.UNDECIDED) {
                                if (hypot(totalDx, totalDy) > touchSlop) {
                                    dragMode = if (abs(totalDx) > abs(totalDy)) {
                                        activeDurationMs = durState
                                        if (activeDurationMs > 0L) {
                                            startSeekPosMs = posState
                                            pendingSeekTargetMs = startSeekPosMs
                                            DragMode.SEEK
                                        } else {
                                            break
                                        }
                                    } else if (startX < widthPx * 0.5f) {
                                        startBrightness = SystemUiHelper.getCurrentBrightness(activity)
                                        DragMode.BRIGHTNESS
                                    } else {
                                        maxVolume = audioManager
                                            .getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                                            .coerceAtLeast(1)
                                        val curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                                        startVolumeFloat = curVol.toFloat()
                                        lastAppliedVolume = curVol
                                        DragMode.VOLUME
                                    }
                                }
                            }

                            if (dragMode != DragMode.UNDECIDED) {
                                change.consume()
                                when (dragMode) {
                                    DragMode.BRIGHTNESS -> {
                                        val deltaFraction = -totalDy / (heightPx * 0.65f)
                                        val newBrightness = (startBrightness + deltaFraction)
                                            .coerceIn(0.01f, 1.0f)
                                        SystemUiHelper.setWindowBrightness(activity.window, newBrightness)
                                        feedbackState(GestureFeedback.Brightness(newBrightness))
                                    }

                                    DragMode.VOLUME -> {
                                        val deltaFraction = -totalDy / (heightPx * 0.65f)
                                        val newVolFloat = (startVolumeFloat + deltaFraction * maxVolume)
                                            .coerceIn(0f, maxVolume.toFloat())
                                        val newVolInt = newVolFloat.roundToInt().coerceIn(0, maxVolume)
                                        if (newVolInt != lastAppliedVolume) {
                                            audioManager.setStreamVolume(
                                                AudioManager.STREAM_MUSIC,
                                                newVolInt,
                                                0
                                            )
                                            lastAppliedVolume = newVolInt
                                        }
                                        feedbackState(GestureFeedback.Volume(newVolFloat / maxVolume.toFloat()))
                                    }

                                    DragMode.SEEK -> {
                                        val maxSweepMs = minOf(activeDurationMs, 90_000L)
                                            .coerceAtLeast(minOf(activeDurationMs, 15_000L))
                                        val deltaMs = ((totalDx / widthPx) * maxSweepMs).toLong()
                                        pendingSeekTargetMs = (startSeekPosMs + deltaMs)
                                            .coerceIn(0L, activeDurationMs)
                                        feedbackState(
                                            GestureFeedback.HorizontalSeek(
                                                targetPositionMs = pendingSeekTargetMs,
                                                deltaMs = pendingSeekTargetMs - startSeekPosMs,
                                                durationMs = activeDurationMs
                                            )
                                        )
                                    }

                                    DragMode.UNDECIDED -> Unit
                                }
                            }
                        }
                    } finally {
                        if (dragMode == DragMode.SEEK) {
                            commitSeekState(pendingSeekTargetMs)
                        }
                        if (dragMode != DragMode.UNDECIDED) {
                            gestureEndState()
                        }
                    }
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { singleTapState() },
                    onDoubleTap = { offset ->
                        if (lockedState) return@detectTapGestures
                        val width = size.width.toFloat().coerceAtLeast(1f)
                        when {
                            offset.x < width * 0.40f -> doubleTapSeekState(false)
                            offset.x > width * 0.60f -> doubleTapSeekState(true)
                            else -> doubleTapCenterState()
                        }
                    }
                )
            }
    )
}
