package com.vidbay.player.ui.player.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.vidbay.player.ui.common.Formatters
import com.vidbay.player.ui.common.VidbayIcons
import kotlin.math.abs
import kotlin.math.roundToInt

sealed interface GestureFeedback {
    data object None : GestureFeedback
    data class Brightness(val fraction: Float) : GestureFeedback
    data class Volume(val fraction: Float) : GestureFeedback
    data class HorizontalSeek(
        val targetPositionMs: Long,
        val deltaMs: Long,
        val durationMs: Long
    ) : GestureFeedback

    data class DoubleTapSeek(
        val isForward: Boolean,
        val accumulatedSeconds: Int
    ) : GestureFeedback

    data class InfoBanner(val text: String) : GestureFeedback
}

@Composable
fun GestureHudOverlay(
    feedback: GestureFeedback,
    modifier: Modifier = Modifier
) {
    if (feedback is GestureFeedback.None) return

    Box(modifier = modifier.fillMaxSize()) {
        when (feedback) {
            is GestureFeedback.Brightness -> {
                LevelHudCard(
                    icon = VidbayIcons.Brightness,
                    label = "${(feedback.fraction * 100f).roundToInt().coerceIn(0, 100)}%",
                    fraction = feedback.fraction,
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            is GestureFeedback.Volume -> {
                val pct = (feedback.fraction * 100f).roundToInt().coerceIn(0, 100)
                LevelHudCard(
                    icon = if (pct == 0) VidbayIcons.VolumeOff else VidbayIcons.VolumeUp,
                    label = "$pct%",
                    fraction = feedback.fraction,
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            is GestureFeedback.HorizontalSeek -> {
                SeekHudCard(
                    targetPositionMs = feedback.targetPositionMs,
                    deltaMs = feedback.deltaMs,
                    durationMs = feedback.durationMs,
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            is GestureFeedback.DoubleTapSeek -> {
                DoubleTapBadge(
                    isForward = feedback.isForward,
                    seconds = feedback.accumulatedSeconds,
                    modifier = Modifier
                        .align(if (feedback.isForward) Alignment.CenterEnd else Alignment.CenterStart)
                        .padding(horizontal = 44.dp)
                )
            }

            is GestureFeedback.InfoBanner -> {
                Text(
                    text = feedback.text,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .background(
                            color = Color.Black.copy(alpha = 0.72f),
                            shape = RoundedCornerShape(10.dp)
                        )
                        .padding(horizontal = 18.dp, vertical = 9.dp)
                )
            }

            GestureFeedback.None -> Unit
        }
    }
}

@Composable
private fun LevelHudCard(
    icon: ImageVector,
    label: String,
    fraction: Float,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .background(
                color = Color.Black.copy(alpha = 0.74f),
                shape = RoundedCornerShape(14.dp)
            )
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Box(
            modifier = Modifier
                .width(116.dp)
                .height(5.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(Color.White.copy(alpha = 0.25f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction.coerceIn(0f, 1f))
                    .height(5.dp)
                    .background(MaterialTheme.colorScheme.primary)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = Color.White
        )
    }
}

@Composable
private fun SeekHudCard(
    targetPositionMs: Long,
    deltaMs: Long,
    durationMs: Long,
    modifier: Modifier = Modifier
) {
    val sign = if (deltaMs >= 0L) "+" else "-"
    val deltaFormatted = Formatters.formatDuration(abs(deltaMs))
    val progress = if (durationMs > 0L) {
        (targetPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    Column(
        modifier = modifier
            .background(
                color = Color.Black.copy(alpha = 0.76f),
                shape = RoundedCornerShape(14.dp)
            )
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "${Formatters.formatDuration(targetPositionMs)} / ${Formatters.formatDuration(durationMs)}",
            style = MaterialTheme.typography.titleMedium,
            color = Color.White
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = "($sign$deltaFormatted)",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.height(10.dp))
        Box(
            modifier = Modifier
                .width(156.dp)
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(Color.White.copy(alpha = 0.25f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress)
                    .height(4.dp)
                    .background(MaterialTheme.colorScheme.primary)
            )
        }
    }
}

@Composable
private fun DoubleTapBadge(
    isForward: Boolean,
    seconds: Int,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .background(
                color = Color.Black.copy(alpha = 0.68f),
                shape = RoundedCornerShape(18.dp)
            )
            .padding(horizontal = 18.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = if (isForward) VidbayIcons.FastForward else VidbayIcons.FastRewind,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(28.dp)
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = if (isForward) "+${seconds}d" else "-${seconds}d",
            style = MaterialTheme.typography.labelMedium,
            color = Color.White
        )
    }
}
