package com.vidbay.player.ui.library

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.vidbay.player.data.local.prefs.UserPreferencesRepository
import com.vidbay.player.data.model.SortOption
import com.vidbay.player.data.model.VideoFolder
import com.vidbay.player.data.model.VideoItem
import com.vidbay.player.data.repository.MediaStoreRepository
import com.vidbay.player.data.repository.PlaybackHistoryRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class LibraryViewModel(
    private val mediaStoreRepository: MediaStoreRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val playbackHistoryRepository: PlaybackHistoryRepository
) : ViewModel() {

    private data class NavState(
        val permissionStatus: PermissionStatus = PermissionStatus.DENIED,
        val activeTab: LibraryTab = LibraryTab.FOLDERS,
        val selectedBucketId: String? = null
    )

    private val navState = MutableStateFlow(NavState())
    private val rawVideos = MutableStateFlow<List<VideoItem>>(emptyList())
    private val isLoading = MutableStateFlow(false)
    private var loadJob: Job? = null

    val uiState: StateFlow<LibraryUiState> = combine(
        navState,
        rawVideos,
        isLoading,
        userPreferencesRepository.userPreferencesFlow,
        playbackHistoryRepository.observeProgressFractions()
    ) { nav, videos, loading, prefs, progressMap ->
        val sortOption = prefs.sortOption
        val sortedVideos = sortVideos(videos, sortOption)
        val folders = sortFolders(mediaStoreRepository.groupByFolders(videos), sortOption)

        val validBucketId = nav.selectedBucketId?.takeIf { bucketId ->
            folders.any { it.bucketId == bucketId }
        }
        val selectedFolderName = validBucketId?.let { bucketId ->
            folders.firstOrNull { it.bucketId == bucketId }?.name
        }

        val displayedVideos = when {
            validBucketId != null -> sortedVideos.filter { it.bucketId == validBucketId }
            nav.activeTab == LibraryTab.ALL_VIDEOS -> sortedVideos
            else -> emptyList()
        }

        LibraryUiState(
            permissionStatus = nav.permissionStatus,
            activeTab = nav.activeTab,
            selectedBucketId = validBucketId,
            selectedFolderName = selectedFolderName,
            sortOption = sortOption,
            isLoading = loading,
            folders = folders,
            displayedVideos = displayedVideos,
            totalVideoCount = videos.size,
            progressMap = progressMap
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = LibraryUiState()
    )

    fun onPermissionStatusChanged(status: PermissionStatus) {
        navState.update { it.copy(permissionStatus = status) }
        if (status != PermissionStatus.DENIED) {
            refreshVideos()
        } else {
            rawVideos.value = emptyList()
        }
    }

    fun refreshVideos() {
        if (navState.value.permissionStatus == PermissionStatus.DENIED) return
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            isLoading.value = true
            try {
                rawVideos.value = mediaStoreRepository.loadAllVideos()
            } finally {
                isLoading.value = false
            }
        }
    }

    fun selectTab(tab: LibraryTab) {
        navState.update {
            it.copy(
                activeTab = tab,
                selectedBucketId = null
            )
        }
    }

    fun openFolder(bucketId: String) {
        navState.update { it.copy(selectedBucketId = bucketId) }
    }

    fun navigateUpFromFolder() {
        navState.update { it.copy(selectedBucketId = null) }
    }

    fun onSortOptionSelected(option: SortOption) {
        viewModelScope.launch {
            userPreferencesRepository.setSortOption(option)
        }
    }

    fun getCachedThumbnail(videoId: Long): Bitmap? =
        mediaStoreRepository.getCachedThumbnail(videoId)

    suspend fun loadThumbnail(videoId: Long, uri: Uri): Bitmap? =
        mediaStoreRepository.loadThumbnail(videoId, uri)

    suspend fun resolveVideoTitle(uri: Uri): String =
        mediaStoreRepository.resolveDisplayName(uri)

    private fun sortVideos(videos: List<VideoItem>, option: SortOption): List<VideoItem> =
        when (option) {
            SortOption.DATE_DESC -> videos.sortedByDescending { it.dateModifiedSec }
            SortOption.NAME_ASC -> videos.sortedBy { it.title.lowercase() }
            SortOption.SIZE_DESC -> videos.sortedByDescending { it.sizeBytes }
            SortOption.DURATION_DESC -> videos.sortedByDescending { it.durationMs }
        }

    private fun sortFolders(folders: List<VideoFolder>, option: SortOption): List<VideoFolder> =
        when (option) {
            SortOption.DATE_DESC -> folders.sortedByDescending { it.latestModifiedSec }
            SortOption.NAME_ASC -> folders.sortedBy { it.name.lowercase() }
            SortOption.SIZE_DESC -> folders.sortedByDescending { it.totalSizeBytes }
            SortOption.DURATION_DESC -> folders.sortedByDescending { it.videoCount }
        }

    companion object {
        fun factory(
            mediaStoreRepository: MediaStoreRepository,
            userPreferencesRepository: UserPreferencesRepository,
            playbackHistoryRepository: PlaybackHistoryRepository
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return LibraryViewModel(
                    mediaStoreRepository = mediaStoreRepository,
                    userPreferencesRepository = userPreferencesRepository,
                    playbackHistoryRepository = playbackHistoryRepository
                ) as T
            }
        }
    }
}
