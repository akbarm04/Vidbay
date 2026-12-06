package com.vidbay.player.data.model

import android.net.Uri
import androidx.compose.runtime.Immutable

@Immutable
data class VideoFolder(
    val bucketId: String,
    val name: String,
    val videoCount: Int,
    val totalSizeBytes: Long,
    val latestModifiedSec: Long,
    val previewVideoId: Long,
    val previewVideoUri: Uri
)
