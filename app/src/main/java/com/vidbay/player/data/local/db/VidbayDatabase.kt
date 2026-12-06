package com.vidbay.player.data.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [PlaybackHistoryEntity::class],
    version = 1,
    exportSchema = false
)
abstract class VidbayDatabase : RoomDatabase() {

    abstract fun playbackHistoryDao(): PlaybackHistoryDao

    companion object {
        private const val DATABASE_NAME = "vidbay_local.db"

        fun create(context: Context): VidbayDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                VidbayDatabase::class.java,
                DATABASE_NAME
            ).build()
    }
}
