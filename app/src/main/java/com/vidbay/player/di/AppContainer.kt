package com.vidbay.player.di

import android.content.Context
import com.vidbay.player.data.local.db.VidbayDatabase
import com.vidbay.player.data.local.prefs.UserPreferencesRepository
import com.vidbay.player.data.repository.MediaStoreRepository
import com.vidbay.player.data.repository.PlaybackHistoryRepository
import kotlinx.coroutines.CoroutineScope

/**
 * Lightweight manual DI container with lazy initialization so cold start stays fast
 * and direct ACTION_VIEW launches skip MediaStoreRepository entirely.
 */
class AppContainer(
    val appContext: Context,
    val applicationScope: CoroutineScope
) {
    val database: VidbayDatabase by lazy {
        VidbayDatabase.create(appContext)
    }

    val playbackHistoryRepository: PlaybackHistoryRepository by lazy {
        PlaybackHistoryRepository(
            dao = database.playbackHistoryDao(),
            applicationScope = applicationScope
        )
    }

    val userPreferencesRepository: UserPreferencesRepository by lazy {
        UserPreferencesRepository(appContext)
    }

    val mediaStoreRepository: MediaStoreRepository by lazy {
        MediaStoreRepository(appContext)
    }
}
