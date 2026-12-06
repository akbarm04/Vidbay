package com.vidbay.player.ui.library.components

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vidbay.player.data.model.VideoItem
import com.vidbay.player.ui.common.Formatters

@Composable
fun VideoList(
    videos: List<VideoItem>,
    progressMap: Map<String, Float>,
    showFolderName: Boolean,
    getCachedThumbnail: (Long) -> Bitmap?,
    loadThumbnail: suspend (Long, Uri) -> Bitmap?,
    onVideoClick: (VideoItem) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 6.dp)
    ) {
        items(
            items = videos,
            key = { it.id },
            contentType = { "video" }
        ) { video ->
            VideoRow(
                video = video,
                progressFraction = progressMap[video.uri.toString()] ?: 0f,
                showFolderName = showFolderName,
                getCachedThumbnail = getCachedThumbnail,
                loadThumbnail = loadThumbnail,
                onClick = { onVideoClick(video) }
            )
        }
    }
}

@Composable
private fun VideoRow(
    video: VideoItem,
    progressFraction: Float,
    showFolderName: Boolean,
    getCachedThumbnail: (Long) -> Bitmap?,
    loadThumbnail: suspend (Long, Uri) -> Bitmap?,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        VideoThumbnail(
            videoId = video.id,
            uri = video.uri,
            durationMs = video.durationMs,
            progressFraction = progressFraction,
            getCachedThumbnail = getCachedThumbnail,
            loadThumbnail = loadThumbnail,
            modifier = Modifier.size(width = 124.dp, height = 70.dp)
        )

        Spacer(modifier = Modifier.width(14.dp))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = video.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
            val subtitle = buildString {
                append(Formatters.formatFileSize(video.sizeBytes))
                if (video.width > 0 && video.height > 0) {
                    append(" • ")
                    append("${minOf(video.width, video.height)}p")
                }
                if (showFolderName && video.bucketName.isNotBlank()) {
                    append(" • ")
                    append(video.bucketName)
                }
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
