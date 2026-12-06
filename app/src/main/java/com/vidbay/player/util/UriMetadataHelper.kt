package com.vidbay.player.util

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Standalone lightweight URI metadata helper used by PlayerActivity so
 * direct ACTION_VIEW launches never need to initialize MediaStoreRepository.
 */
object UriMetadataHelper {

    suspend fun resolveDisplayName(context: Context, uri: Uri): String = withContext(Dispatchers.IO) {
        val resolver = context.applicationContext.contentResolver
        if (uri.scheme == ContentResolver.SCHEME_CONTENT) {
            try {
                resolver.query(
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
                // Fallback below
            }
        }

        val segment = uri.lastPathSegment
            ?.substringAfterLast('/')
            ?.substringBeforeLast('.')
        segment?.takeIf { it.isNotBlank() } ?: "Video"
    }

    suspend fun resolveRawFileName(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
        val resolver = context.applicationContext.contentResolver
        if (uri.scheme == ContentResolver.SCHEME_CONTENT) {
            try {
                resolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) {
                            return@withContext cursor.getString(idx)
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                // Fallback below
            }
        }
        uri.lastPathSegment?.substringAfterLast('/')
    }
}
