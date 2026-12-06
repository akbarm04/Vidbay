package com.vidbay.player.data.model

import android.net.Uri
import androidx.compose.runtime.Immutable

@Immutable
data class VideoItem(
    val id: Long,
    val uri: Uri,
    val title: String,
    val displayName: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val dateModifiedSec: Long,
    val bucketId: String,
    val bucketName: String,
    val mimeType: String,
    val width: Int = 0,
    val height: Int = 0
)
