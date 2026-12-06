package com.vidbay.player.data.repository

import com.vidbay.player.data.local.db.PlaybackHistoryDao
import com.vidbay.player.data.local.db.PlaybackHistoryEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class PlaybackHistoryRepository(
    private val dao: PlaybackHistoryDao,
    private val applicationScope: CoroutineScope
) {

    fun observeProgressFractions(): Flow<Map<String, Float>> =
        dao.observeAll().map { entries ->
            buildMap(entries.size) {
                for (entry in entries) {
                    if (entry.durationMs > 0L && entry.positionMs > MIN_RESUME_THRESHOLD_MS) {
                        val fraction = (entry.positionMs.toFloat() / entry.durationMs.toFloat())
                            .coerceIn(0f, 1f)
                        if (fraction < COMPLETED_THRESHOLD_RATIO) {
                            put(entry.mediaKey, fraction)
                        }
                    }
                }
            }
        }

    suspend fun getResumePosition(mediaKey: String): Long = withContext(Dispatchers.IO) {
        val entry = dao.getByMediaKey(mediaKey) ?: return@withContext 0L
        if (entry.positionMs < MIN_RESUME_THRESHOLD_MS) return@withContext 0L
        if (isCompleted(entry.positionMs, entry.durationMs)) return@withContext 0L
        entry.positionMs
    }

    suspend fun saveProgress(
        mediaKey: String,
        positionMs: Long,
        durationMs: Long
    ) = withContext(Dispatchers.IO) {
        if (mediaKey.isBlank() || durationMs <= 0L) return@withContext
        val clampedPos = positionMs.coerceIn(0L, durationMs)
        if (clampedPos < MIN_RESUME_THRESHOLD_MS || isCompleted(clampedPos, durationMs)) {
            dao.deleteByMediaKey(mediaKey)
        } else {
            dao.upsert(
                PlaybackHistoryEntity(
                    mediaKey = mediaKey,
                    positionMs = clampedPos,
                    durationMs = durationMs,
                    lastPlayedAt = System.currentTimeMillis()
                )
            )
            dao.pruneOldEntries(MAX_HISTORY_ENTRIES)
        }
    }

    /**
     * Fire-and-forget persistence on [applicationScope] so MIUI/HyperOS lifecycle
     * kills during onPause()/onStop() do not cancel the Room write.
     */
    fun saveProgressAsync(
        mediaKey: String,
        positionMs: Long,
        durationMs: Long
    ) {
        if (mediaKey.isBlank() || durationMs <= 0L) return
        applicationScope.launch {
            saveProgress(mediaKey, positionMs, durationMs)
        }
    }

    private fun isCompleted(positionMs: Long, durationMs: Long): Boolean {
        if (durationMs <= 0L) return false
        val remainingMs = durationMs - positionMs
        val ratio = positionMs.toFloat() / durationMs.toFloat()
        return ratio >= COMPLETED_THRESHOLD_RATIO || (durationMs > 15_000L && remainingMs <= END_MARGIN_MS)
    }

    companion object {
        private const val MIN_RESUME_THRESHOLD_MS = 1_500L
        private const val END_MARGIN_MS = 3_000L
        private const val COMPLETED_THRESHOLD_RATIO = 0.96f
        private const val MAX_HISTORY_ENTRIES = 500
    }
}
