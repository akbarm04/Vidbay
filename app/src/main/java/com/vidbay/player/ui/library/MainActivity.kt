package com.vidbay.player.ui.library

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vidbay.player.VidbayApplication
import com.vidbay.player.ui.common.VidbayIcons
import com.vidbay.player.ui.library.components.EmptyVideosView
import com.vidbay.player.ui.library.components.FolderList
import com.vidbay.player.ui.library.components.PartialPermissionBanner
import com.vidbay.player.ui.library.components.PermissionDeniedView
import com.vidbay.player.ui.library.components.SortBottomSheet
import com.vidbay.player.ui.library.components.VideoList
import com.vidbay.player.ui.player.PlayerActivity
import com.vidbay.player.ui.theme.VidbayTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val libraryViewModel: LibraryViewModel by lazy {
        val container = (application as VidbayApplication).container
        ViewModelProvider(
            this,
            LibraryViewModel.factory(
                mediaStoreRepository = container.mediaStoreRepository,
                userPreferencesRepository = container.userPreferencesRepository,
                playbackHistoryRepository = container.playbackHistoryRepository
            )
        )[LibraryViewModel::class.java]
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )

        setContent {
            VidbayTheme {
                LibraryRoute(
                    activity = this,
                    viewModel = libraryViewModel,
                    onPlayVideo = { uri, title ->
                        launchPlayer(uri, title)
                    }
                )
            }
        }
    }

    private fun launchPlayer(uri: Uri, title: String?) {
        val intent = PlayerActivity.createIntent(this, uri, title).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(intent)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LibraryRoute(
    activity: ComponentActivity,
    viewModel: LibraryViewModel,
    onPlayVideo: (Uri, String?) -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val coroutineScope = rememberCoroutineScope()

    var showSortSheet by remember { mutableStateOf(false) }
    var hasRequestedPermissionOnce by remember { mutableStateOf(false) }
    var permanentlyDenied by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        hasRequestedPermissionOnce = true
        val status = PermissionHelper.checkVideoPermission(activity)
        viewModel.onPermissionStatusChanged(status)
        if (status == PermissionStatus.DENIED) {
            val permissions = PermissionHelper.requiredVideoPermissions()
            val canAskAgain = permissions.any { perm ->
                ActivityCompat.shouldShowRequestPermissionRationale(activity, perm)
            }
            permanentlyDenied = !canAskAgain
        } else {
            permanentlyDenied = false
        }
    }

    val safPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                activity.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: SecurityException) {
                // Transient read permission still works via FLAG_GRANT_READ_URI_PERMISSION
            }
            coroutineScope.launch {
                val title = viewModel.resolveVideoTitle(uri)
                onPlayVideo(uri, title)
            }
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        val status = PermissionHelper.checkVideoPermission(activity)
        viewModel.onPermissionStatusChanged(status)
        if (status != PermissionStatus.DENIED) {
            permanentlyDenied = false
        } else if (!hasRequestedPermissionOnce) {
            hasRequestedPermissionOnce = true
            permissionLauncher.launch(PermissionHelper.requiredVideoPermissions())
        }
    }

    BackHandler(enabled = uiState.selectedBucketId != null) {
        viewModel.navigateUpFromFolder()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    navigationIconContentColor = MaterialTheme.colorScheme.onBackground,
                    actionIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                ),
                navigationIcon = {
                    if (uiState.selectedBucketId != null) {
                        IconButton(onClick = { viewModel.navigateUpFromFolder() }) {
                            Icon(
                                imageVector = VidbayIcons.ArrowBack,
                                contentDescription = "Kembali"
                            )
                        }
                    }
                },
                title = {
                    Column {
                        Text(
                            text = uiState.selectedFolderName ?: "Vidbay",
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (uiState.permissionStatus != PermissionStatus.DENIED && uiState.totalVideoCount > 0) {
                            val subtitle = if (uiState.selectedBucketId != null) {
                                "${uiState.displayedVideos.size} video"
                            } else {
                                "${uiState.totalVideoCount} video lokal"
                            }
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = { safPickerLauncher.launch(arrayOf("video/*")) }) {
                        Icon(
                            imageVector = VidbayIcons.FolderOpen,
                            contentDescription = "Buka File Video"
                        )
                    }
                    if (uiState.permissionStatus != PermissionStatus.DENIED) {
                        IconButton(onClick = { showSortSheet = true }) {
                            Icon(
                                imageVector = VidbayIcons.Sort,
                                contentDescription = "Urutkan"
                            )
                        }
                        IconButton(onClick = { viewModel.refreshVideos() }) {
                            Icon(
                                imageVector = VidbayIcons.Refresh,
                                contentDescription = "Muat Ulang"
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (uiState.permissionStatus == PermissionStatus.DENIED) {
                PermissionDeniedView(
                    permanentlyDenied = permanentlyDenied,
                    onRequestPermission = {
                        permissionLauncher.launch(PermissionHelper.requiredVideoPermissions())
                    },
                    onOpenSettings = {
                        PermissionHelper.openAppSettings(activity)
                    },
                    onOpenFilePicker = {
                        safPickerLauncher.launch(arrayOf("video/*"))
                    }
                )
            } else {
                if (uiState.permissionStatus == PermissionStatus.PARTIAL) {
                    PartialPermissionBanner(
                        onManageAccess = {
                            permissionLauncher.launch(PermissionHelper.requiredVideoPermissions())
                        }
                    )
                }

                if (uiState.selectedBucketId == null) {
                    LibraryTabBar(
                        activeTab = uiState.activeTab,
                        onTabSelected = { viewModel.selectTab(it) }
                    )
                }

                when {
                    uiState.isLoading && uiState.totalVideoCount == 0 -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        }
                    }

                    uiState.totalVideoCount == 0 -> {
                        EmptyVideosView(
                            onRefresh = { viewModel.refreshVideos() },
                            onOpenFilePicker = { safPickerLauncher.launch(arrayOf("video/*")) }
                        )
                    }

                    uiState.selectedBucketId != null -> {
                        VideoList(
                            videos = uiState.displayedVideos,
                            progressMap = uiState.progressMap,
                            showFolderName = false,
                            getCachedThumbnail = viewModel::getCachedThumbnail,
                            loadThumbnail = viewModel::loadThumbnail,
                            onVideoClick = { video -> onPlayVideo(video.uri, video.title) }
                        )
                    }

                    uiState.activeTab == LibraryTab.FOLDERS -> {
                        FolderList(
                            folders = uiState.folders,
                            getCachedThumbnail = viewModel::getCachedThumbnail,
                            loadThumbnail = viewModel::loadThumbnail,
                            onFolderClick = { folder -> viewModel.openFolder(folder.bucketId) }
                        )
                    }

                    else -> {
                        VideoList(
                            videos = uiState.displayedVideos,
                            progressMap = uiState.progressMap,
                            showFolderName = true,
                            getCachedThumbnail = viewModel::getCachedThumbnail,
                            loadThumbnail = viewModel::loadThumbnail,
                            onVideoClick = { video -> onPlayVideo(video.uri, video.title) }
                        )
                    }
                }
            }
        }
    }

    if (showSortSheet) {
        SortBottomSheet(
            currentOption = uiState.sortOption,
            onSelect = { viewModel.onSortOptionSelected(it) },
            onDismiss = { showSortSheet = false }
        )
    }
}

@Composable
private fun LibraryTabBar(
    activeTab: LibraryTab,
    onTabSelected: (LibraryTab) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        LibraryTab.entries.forEach { tab ->
            val selected = tab == activeTab
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        if (selected) {
                            MaterialTheme.colorScheme.surfaceVariant
                        } else {
                            MaterialTheme.colorScheme.surface
                        }
                    )
                    .clickable { onTabSelected(tab) }
                    .padding(vertical = 9.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = tab.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
        }
    }
}
