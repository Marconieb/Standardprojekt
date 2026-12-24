package com.example.playlistsync.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.playlistsync.R
import com.example.playlistsync.player.PlaybackState
import com.example.playlistsync.ui.detail.PlaylistDetailScreen
import com.example.playlistsync.ui.home.AppTab
import com.example.playlistsync.ui.home.HomeFeedScreen
import com.example.playlistsync.ui.home.HomeViewModel
import com.example.playlistsync.ui.library.LibraryScreen
import com.example.playlistsync.ui.menu.SideMenu
import com.example.playlistsync.ui.player.PlayerScreen
import com.example.playlistsync.ui.profile.ProfileScreen
import com.example.playlistsync.ui.search.SearchScreen
import com.example.playlistsync.ui.settings.SettingsScreen
import com.example.playlistsync.ui.theme.CoverThumb

/** Spotify-artige App-Huelle: Profil oben links, Inhalt, Mini-Player, Bottom-Nav. */
@Composable
fun AppRoot(viewModel: HomeViewModel) {
    val state by viewModel.uiState.collectAsState()
    val playback by viewModel.playbackState.collectAsState()
    var menuOpen by remember { mutableStateOf(false) }
    var showLicense by remember { mutableStateOf(false) }

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? -> if (uri != null) viewModel.onStorageFolderPicked(uri) }

    BackHandler(
        enabled = state.showPlayer || state.detailPlaylist != null || menuOpen ||
            state.tab == AppTab.PROFILE || state.tab == AppTab.SETTINGS
    ) {
        when {
            state.showPlayer -> viewModel.onShowPlayer(false)
            state.detailPlaylist != null -> viewModel.closeDetail()
            menuOpen -> menuOpen = false
            state.tab == AppTab.PROFILE || state.tab == AppTab.SETTINGS ->
                viewModel.onTabSelected(AppTab.START)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            AppHeader(
                profileName = state.profileName,
                onProfileClick = { menuOpen = true }
            )

            Box(modifier = Modifier.weight(1f)) {
                AnimatedContent(
                    targetState = state.tab,
                    transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) },
                    label = "tab"
                ) { tab ->
                    when (tab) {
                        AppTab.START -> HomeFeedScreen(
                            state = state,
                            onOpenPlaylist = viewModel::openPlaylist,
                            onOpenSearch = { viewModel.onTabSelected(AppTab.SEARCH) },
                            onRefreshSuggestions = viewModel::loadHomeSuggestions,
                            onPlayRecommendation = viewModel::onPlayRecommendation,
                            onDownloadRecommendation = viewModel::onDownloadRecommendation
                        )
                        AppTab.SEARCH -> SearchScreen(
                            state = state,
                            onQueryChanged = viewModel::onSongQueryChanged,
                            onSearchClicked = viewModel::onSearchSongsClicked,
                            onFilterSelected = viewModel::onSearchFilterSelected,
                            onHistoryClicked = { query ->
                                viewModel.onSongQueryChanged(query)
                                viewModel.onSearchSongsClicked()
                            },
                            onDownloadCandidate = viewModel::onDownloadCandidate,
                            onPlayOnline = viewModel::onPlayOnlineCandidate,
                            onOpenPlaylist = viewModel::openPlaylist,
                            onArtistClicked = { artist ->
                                viewModel.onSongQueryChanged(artist)
                                viewModel.onSearchSongsClicked()
                            },
                            onPlaylistSummaryClicked = viewModel::onPlaylistSummaryClicked,
                            onCancelSync = viewModel::cancelSync
                        )
                        AppTab.LIBRARY -> LibraryScreen(
                            state = state,
                            onFilterChanged = viewModel::onFilterChanged,
                            onOpen = viewModel::openPlaylist,
                            onUpdate = { id, src -> viewModel.onUpdateClicked(id, src) },
                            onDelete = viewModel::deletePlaylist,
                            onUpdateAll = viewModel::onUpdateAllClicked,
                            onPickFolder = { folderPicker.launch(null) }
                        )
                        AppTab.PROFILE -> ProfileScreen(viewModel = viewModel)
                        AppTab.SETTINGS -> SettingsScreen(
                            viewModel = viewModel,
                            onPickStorageFolder = { folderPicker.launch(null) }
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = playback.track != null && !state.showPlayer,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut()
            ) {
                MiniPlayer(
                    playback = playback,
                    onOpen = { viewModel.onShowPlayer(true) },
                    onPlayPause = viewModel.playback::togglePlayPause,
                    onNext = viewModel.playback::next
                )
            }

            BottomNav(
                current = state.tab,
                onSelect = { tab ->
                    viewModel.closeDetail()
                    viewModel.onTabSelected(tab)
                }
            )
        }

        // Detail-Ansicht
        AnimatedVisibility(
            visible = state.detailPlaylist != null,
            enter = slideInHorizontally(tween(260)) { it } + fadeIn(tween(200)),
            exit = slideOutHorizontally(tween(220)) { it } + fadeOut(tween(160))
        ) {
            state.detailPlaylist?.let { detail ->
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    PlaylistDetailScreen(
                        detail = detail,
                        isBusy = state.isBusy,
                        selectedFormat = state.selectedFormat,
                        progressCurrent = state.progressCurrent,
                        progressTotal = state.progressTotal,
                        currentSong = state.currentSong,
                        statusLines = state.statusLines,
                        errorMessage = state.errorMessage,
                        playingTrackId = playback.track?.spotifyTrackId,
                        isPlaying = playback.isPlaying,
                        onBack = viewModel::closeDetail,
                        onRetryTrack = viewModel::onRetryTrack,
                        onSyncMissing = { viewModel.onUpdateClicked(detail.spotifyPlaylistId, detail.source) },
                        onPlayTrack = viewModel::onPlayTrack,
                        onDeletePlaylist = { viewModel.deletePlaylist(detail.folderName); viewModel.closeDetail() }
                    )
                }
            }
        }

        // Vollbild-Player
        AnimatedVisibility(
            visible = state.showPlayer && playback.track != null,
            enter = slideInVertically { it },
            exit = slideOutVertically { it }
        ) {
            PlayerScreen(
                playback = playback,
                controller = viewModel.playback,
                onClose = { viewModel.onShowPlayer(false) },
                onDownloadCurrent = viewModel::onDownloadCurrentTrack
            )
        }

        // Von links aufploppendes Menue
        SideMenu(
            visible = menuOpen,
            profileName = state.profileName,
            onClose = { menuOpen = false },
            onNavigate = viewModel::onTabSelected,
            onOpenLicense = { showLicense = true }
        )

        if (showLicense) {
            AlertDialog(
                onDismissRequest = { showLicense = false },
                title = { Text("Lizenz & Hinweise") },
                text = {
                    Text(
                        "PlaylistSync – private Testversion für Freunde.\n\n" +
                            "Audio wird über yt-dlp (GPLv3) von YouTube gesucht und per " +
                            "FFmpegKit (LGPLv3) konvertiert. Python via Chaquopy (Apache 2.0).\n\n" +
                            "Kein Spotify-Login, keine Client-ID, keine Server. " +
                            "Nur für den privaten, nicht-kommerziellen Gebrauch."
                    )
                },
                confirmButton = {
                    TextButton(onClick = { showLicense = false }) { Text("Schliessen") }
                }
            )
        }
    }
}

/** Profil-Knopf oben links im Eck. */
@Composable
private fun AppHeader(profileName: String?, onProfileClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onProfileClick) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    (profileName?.take(1) ?: "P").uppercase(),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onPrimary
                )
            }
        }
        Spacer(Modifier.weight(1f))
        Icon(
            painterResource(R.drawable.ic_notification),
            contentDescription = "Playlist Sync",
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(24.dp)
        )
    }
}

@Composable
private fun MiniPlayer(
    playback: PlaybackState,
    onOpen: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit
) {
    val track = playback.track ?: return
    Column(modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant)) {
        val fraction = if (playback.durationMs > 0)
            (playback.positionMs.toFloat() / playback.durationMs).coerceIn(0f, 1f) else 0f
        LinearProgressIndicator(
            progress = { fraction },
            modifier = Modifier.fillMaxWidth(),
            trackColor = MaterialTheme.colorScheme.surfaceVariant
        )
        Row(
            modifier = Modifier.fillMaxWidth().clickable(onClick = onOpen)
                .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CoverThumb(track.coverUrl, size = 40.dp)
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(track.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    track.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onPlayPause) {
                Icon(
                    if (playback.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (playback.isPlaying) "Pause" else "Abspielen"
                )
            }
            IconButton(onClick = onNext) { Icon(Icons.Filled.SkipNext, contentDescription = "Nächster Song") }
        }
    }
}

@Composable
private fun BottomNav(current: AppTab, onSelect: (AppTab) -> Unit) {
    NavigationBar {
        NavigationBarItem(
            selected = current == AppTab.START,
            onClick = { onSelect(AppTab.START) },
            icon = { Icon(Icons.Filled.Home, contentDescription = null) },
            label = { Text("Home") }
        )
        NavigationBarItem(
            selected = current == AppTab.SEARCH,
            onClick = { onSelect(AppTab.SEARCH) },
            icon = { Icon(Icons.Filled.Search, contentDescription = null) },
            label = { Text("Suche") }
        )
        NavigationBarItem(
            selected = current == AppTab.LIBRARY,
            onClick = { onSelect(AppTab.LIBRARY) },
            icon = { Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = null) },
            label = { Text("Bibliothek") }
        )
    }
}
