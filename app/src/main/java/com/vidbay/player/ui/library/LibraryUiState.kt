package com.vidbay.player.ui.library

import androidx.compose.runtime.Immutable
import com.vidbay.player.data.model.SortOption
import com.vidbay.player.data.model.VideoFolder
import com.vidbay.player.data.model.VideoItem

enum class LibraryTab(val label: String) {
    FOLDERS("Folder"),
    ALL_VIDEOS("Semua Video")
}

@Immutable
data class LibraryUiState(
    val permissionStatus: PermissionStatus = PermissionStatus.DENIED,
    val activeTab: LibraryTab = LibraryTab.FOLDERS,
    val selectedBucketId: String? = null,
    val selectedFolderName: String? = null,
    val sortOption: SortOption = SortOption.DATE_DESC,
    val isLoading: Boolean = false,
    val folders: List<VideoFolder> = emptyList(),
    val displayedVideos: List<VideoItem> = emptyList(),
    val totalVideoCount: Int = 0,
    val progressMap: Map<String, Float> = emptyMap()
)
