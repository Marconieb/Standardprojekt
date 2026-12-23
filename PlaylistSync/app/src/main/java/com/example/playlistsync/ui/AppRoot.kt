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
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.playlistsync.R
import com.example.playlistsync.player.PlaybackState
import com.example.playlistsync.ui.detail.PlaylistDetailScreen
import com.example.playlistsync.ui.home.AppTab
import com.example.playlistsync.ui.home.HomeViewModel
import com.example.playlistsync.ui.home.StartTab
import com.example.playlistsync.ui.library.LibraryScreen
import com.example.playlistsync.ui.player.PlayerScreen
import com.example.playlistsync.ui.profile.ProfileScreen
import com.example.playlistsync.ui.theme.CoverThumb

/**
 * App-Huelle: Logo oben, Inhalt, Mini-Player und Bottom-Navigation
 * (Start / Bibliothek / Profil) - Aufbau aehnlich Spotify.
 */
@Composable
fun AppRoot(viewModel: HomeViewModel) {
    val state by viewModel.uiState.collectAsState()
    val playback by viewModel.playbackState.collectAsState()

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) viewModel.onStorageFolderPicked(uri)
    }

    BackHandler(enabled = state.showPlayer || state.detailPlaylist != null) {
        if (state.showPlayer) viewModel.onShowPlayer(false) else viewModel.closeDetail()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            AppHeader()

            Box(modifier = Modifier.weight(1f)) {
                AnimatedContent(
                    targetState = state.tab,
                    transitionSpec = {
                        fadeIn(tween(220)) togetherWith fadeOut(tween(160))
                    },
                    label = "tab"
                ) { tab ->
                    when (tab) {
                        AppTab.START -> StartTab(
                            state = state,
                            onPickFolder = { folderPicker.launch(null) },
                            onLinkChanged = viewModel::onLinkChanged,
                            onFormatSelected = viewModel::onFormatSelected,
                            onDownloadClicked = viewModel::onDownloadClicked,
                            onCancelSync = viewModel::cancelSync,
                            onSongQueryChanged = viewModel::onSongQueryChanged,
                            onSearchSongsClicked = viewModel::onSearchSongsClicked,
                            onDownloadCandidate = viewModel::onDownloadCandidate,
                            onOpenPlaylist = viewModel::openPlaylist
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
                        AppTab.PROFILE -> ProfileScreen(viewModel)
                    }
                }
            }

            // Mini-Player ueber der Navigation (wie bei Spotify).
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

        // Detail-Ansicht als Vollbild-Overlay (slide von rechts).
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
                        playingTrackId = playback.track?.spotifyTrackId,
                        isPlaying = playback.isPlaying,
                        onBack = viewModel::closeDetail,
                        onRetryTrack = viewModel::onRetryTrack,
                        onSyncMissing = { viewModel.onUpdateClicked(detail.spotifyPlaylistId, detail.source) },
                        onPlayTrack = viewModel::onPlayTrack
                    )
                }
            }
        }

        // Vollbild-Player als Overlay.
        AnimatedVisibility(
            visible = state.showPlayer && playback.track != null,
            enter = slideInVertically { it },
            exit = slideOutVertically { it }
        ) {
            PlayerScreen(
                playback = playback,
                controller = viewModel.playback,
                onClose = { viewModel.onShowPlayer(false) }
            )
        }
    }
}

/** Oben nur das Logo - keine Textueberschrift. */
@Composable
private fun AppHeader() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painterResource(R.drawable.ic_notification),
                contentDescription = "Playlist Sync",
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(20.dp)
            )
        }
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
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant)
    ) {
        // Duenne Fortschrittslinie wie bei Spotify.
        val fraction = if (playback.durationMs > 0)
            (playback.positionMs.toFloat() / playback.durationMs).coerceIn(0f, 1f) else 0f
        LinearProgressIndicator(
            progress = { fraction },
            modifier = Modifier.fillMaxWidth(),
            trackColor = MaterialTheme.colorScheme.surfaceVariant
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpen)
                .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CoverThumb(track.coverUrl, size = 40.dp)
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    track.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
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
            IconButton(onClick = onNext) {
                Icon(Icons.Filled.SkipNext, contentDescription = "Nächster Song")
            }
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
            label = { Text(AppTab.START.label) }
        )
        NavigationBarItem(
            selected = current == AppTab.LIBRARY,
            onClick = { onSelect(AppTab.LIBRARY) },
            icon = { Icon(Icons.Filled.QueueMusic, contentDescription = null) },
            label = { Text(AppTab.LIBRARY.label) }
        )
        NavigationBarItem(
            selected = current == AppTab.PROFILE,
            onClick = { onSelect(AppTab.PROFILE) },
            icon = { Icon(Icons.Filled.Person, contentDescription = null) },
            label = { Text(AppTab.PROFILE.label) }
        )
    }
}
