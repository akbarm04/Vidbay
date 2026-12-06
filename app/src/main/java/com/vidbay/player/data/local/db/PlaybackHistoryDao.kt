package com.vidbay.player.data.local.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface PlaybackHistoryDao {

    @Query("SELECT * FROM playback_history WHERE media_key = :mediaKey LIMIT 1")
    suspend fun getByMediaKey(mediaKey: String): PlaybackHistoryEntity?

    @Query("SELECT * FROM playback_history")
    fun observeAll(): Flow<List<PlaybackHistoryEntity>>

    @Upsert
    suspend fun upsert(entry: PlaybackHistoryEntity)

    @Query("DELETE FROM playback_history WHERE media_key = :mediaKey")
    suspend fun deleteByMediaKey(mediaKey: String)

    @Query(
        """
        DELETE FROM playback_history
        WHERE media_key NOT IN (
            SELECT media_key FROM playback_history
            ORDER BY last_played_at DESC
            LIMIT :keepLimit
        )
        """
    )
    suspend fun pruneOldEntries(keepLimit: Int = 500)
}
