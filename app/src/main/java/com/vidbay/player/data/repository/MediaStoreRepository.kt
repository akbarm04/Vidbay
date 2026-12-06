package com.vidbay.player.data.repository

import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.LruCache
import android.util.Size
import com.vidbay.player.data.model.VideoFolder
import com.vidbay.player.data.model.VideoItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

class MediaStoreRepository(context: Context) {

    private val contentResolver: ContentResolver = context.applicationContext.contentResolver

    // Bounded in-memory thumbnail cache (max 10 MB or 1/16 heap) to keep RAM usage well below 100 MB.
    private val thumbnailCache: LruCache<Long, Bitmap> = run {
        val maxHeapKb = (Runtime.getRuntime().maxMemory() / 1024L).toInt()
        val cacheSizeKb = minOf(maxHeapKb / 16, 10 * 1024).coerceAtLeast(2 * 1024)
        object : LruCache<Long, Bitmap>(cacheSizeKb) {
            override fun sizeOf(key: Long, bitmap: Bitmap): Int =
                (bitmap.byteCount / 1024).coerceAtLeast(1)
        }
    }

    // Cap parallel thumbnail decodes so fast scrolling stays smooth and low-RAM.
    private val thumbnailSemaphore = Semaphore(permits = 3)

    suspend fun loadAllVideos(): List<VideoItem> = withContext(Dispatchers.IO) {
        val videos = ArrayList<VideoItem>(64)

        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }

        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.TITLE,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.DATE_MODIFIED,
            MediaStore.Video.Media.BUCKET_ID,
            MediaStore.Video.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Video.Media.MIME_TYPE,
            MediaStore.Video.Media.WIDTH,
            MediaStore.Video.Media.HEIGHT
        )

        val selection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            "${MediaStore.Video.Media.SIZE} > 0 AND ${MediaStore.Video.Media.IS_PENDING} = 0"
        } else {
            "${MediaStore.Video.Media.SIZE} > 0"
        }

        val sortOrder = "${MediaStore.Video.Media.DATE_MODIFIED} DESC"

        try {
            contentResolver.query(collection, projection, selection, null, sortOrder)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.TITLE)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                val modifiedCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_MODIFIED)
                val bucketIdCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.BUCKET_ID)
                val bucketNameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.MIME_TYPE)
                val widthCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.WIDTH)
                val heightCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.HEIGHT)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val displayName = cursor.getString(nameCol).orEmpty()
                    val rawTitle = cursor.getString(titleCol).orEmpty()
                    val title = when {
                        displayName.isNotBlank() -> displayName.substringBeforeLast('.')
                        rawTitle.isNotBlank() -> rawTitle
                        else -> "Video #$id"
                    }
                    val durationMs = cursor.getLong(durationCol).coerceAtLeast(0L)
                    val sizeBytes = cursor.getLong(sizeCol).coerceAtLeast(0L)
                    val dateModifiedSec = cursor.getLong(modifiedCol).coerceAtLeast(0L)
                    val bucketId = cursor.getString(bucketIdCol)?.takeIf { it.isNotBlank() } ?: DEFAULT_BUCKET_ID
                    val bucketName = cursor.getString(bucketNameCol)?.takeIf { it.isNotBlank() } ?: DEFAULT_BUCKET_NAME
                    val mimeType = cursor.getString(mimeCol)?.takeIf { it.isNotBlank() } ?: "video/*"
                    val width = cursor.getInt(widthCol).coerceAtLeast(0)
                    val height = cursor.getInt(heightCol).coerceAtLeast(0)

                    val uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)

                    videos.add(
                        VideoItem(
                            id = id,
                            uri = uri,
                            title = title,
                            displayName = displayName.ifBlank { title },
                            durationMs = durationMs,
                            sizeBytes = sizeBytes,
                            dateModifiedSec = dateModifiedSec,
                            bucketId = bucketId,
                            bucketName = bucketName,
                            mimeType = mimeType,
                            width = width,
                            height = height
                        )
                    )
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: SecurityException) {
            return@withContext emptyList()
        }

        videos
    }

    fun groupByFolders(videos: List<VideoItem>): List<VideoFolder> {
        if (videos.isEmpty()) return emptyList()
        return videos
            .groupBy { it.bucketId }
            .map { (bucketId, items) ->
                val newest = items.maxByOrNull { it.dateModifiedSec } ?: items.first()
                VideoFolder(
                    bucketId = bucketId,
                    name = newest.bucketName,
                    videoCount = items.size,
                    totalSizeBytes = items.sumOf { it.sizeBytes },
                    latestModifiedSec = newest.dateModifiedSec,
                    previewVideoId = newest.id,
                    previewVideoUri = newest.uri
                )
            }
    }

    fun getCachedThumbnail(videoId: Long): Bitmap? = thumbnailCache.get(videoId)

    suspend fun loadThumbnail(videoId: Long, uri: Uri): Bitmap? {
        thumbnailCache.get(videoId)?.let { return it }

        return withContext(Dispatchers.IO) {
            thumbnailSemaphore.withPermit {
                thumbnailCache.get(videoId)?.let { return@withPermit it }
                val bitmap = decodeThumbnail(videoId, uri)
                if (bitmap != null) {
                    thumbnailCache.put(videoId, bitmap)
                }
                bitmap
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun decodeThumbnail(videoId: Long, uri: Uri): Bitmap? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                contentResolver.loadThumbnail(uri, THUMBNAIL_SIZE, null)
            } else {
                MediaStore.Video.Thumbnails.getThumbnail(
                    contentResolver,
                    videoId,
                    MediaStore.Video.Thumbnails.MINI_KIND,
                    null
                )
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            null
        }
    }

    suspend fun resolveDisplayName(uri: Uri): String = withContext(Dispatchers.IO) {
        if (uri.scheme == ContentResolver.SCHEME_CONTENT) {
            try {
                contentResolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) {
                            val name = cursor.getString(idx)
                            if (!name.isNullOrBlank()) {
                                return@withContext name.substringBeforeLast('.')
                            }
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                // Fallback to URI path segment below
            }
        }
        val segment = uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.')
        segment?.takeIf { it.isNotBlank() } ?: "Video"
    }

    fun clearThumbnailCache() {
        thumbnailCache.evictAll()
    }

    companion object {
        private const val DEFAULT_BUCKET_ID = "internal_root"
        private const val DEFAULT_BUCKET_NAME = "Penyimpanan Internal"
        private val THUMBNAIL_SIZE = Size(320, 180)
    }
}
