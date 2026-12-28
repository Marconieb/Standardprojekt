package com.example.playlistsync.ui

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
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
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.playlistsync.R
import com.example.playlistsync.model.ALL_SONGS_PLAYLIST_ID
import com.example.playlistsync.model.AudioFormat
import com.example.playlistsync.player.PlaybackState
import com.example.playlistsync.ui.detail.PlaylistDetailScreen
import com.example.playlistsync.ui.home.AppTab
import com.example.playlistsync.ui.home.HomeFeedScreen
import com.example.playlistsync.ui.home.HomeViewModel
import com.example.playlistsync.ui.library.LibraryScreen
import com.example.playlistsync.ui.menu.SideMenu
import com.example.playlistsync.ui.player.AddToQueueDialog
import com.example.playlistsync.ui.player.PlayerScreen
import com.example.playlistsync.ui.player.QueueScreen
import com.example.playlistsync.ui.profile.ProfileScreen
import com.example.playlistsync.ui.search.SearchScreen
import com.example.playlistsync.ui.settings.SettingsScreen
import com.example.playlistsync.ui.theme.CoverThumb

/** App-Huelle: Profil oben links, Inhalt, Mini-Player, Bottom-Nav, Player/Queue. */
@Composable
fun AppRoot(viewModel: HomeViewModel) {
    val state by viewModel.uiState.collectAsState()
    val playback by viewModel.playbackState.collectAsState()
    var menuOpen by remember { mutableStateOf(false) }
    var showLicense by remember { mutableStateOf(false) }
    var showAddTrackDialog by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    // Kurze Hinweise (z. B. fehlende Datei, Playlist erstellt) als Snackbar.
    LaunchedEffect(state.transientMessage) {
        val message = state.transientMessage
        if (message != null) {
            snackbarHostState.showSnackbar(message)
        }
    }

    // Rueckgaengig-Hinweis (Entfernen aus Playlist/Warteschlange).
    LaunchedEffect(state.undoPrompt) {
        val message = state.undoPrompt ?: return@LaunchedEffect
        val result = snackbarHostState.showSnackbar(
            message = message,
            actionLabel = "Rückgängig",
            withDismissAction = true,
            duration = SnackbarDuration.Long
        )
        if (result == SnackbarResult.ActionPerformed) viewModel.onUndo()
        else viewModel.onUndoPromptDismissed()
    }

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? -> if (uri != null) viewModel.onStorageFolderPicked(uri) }

    // Standardordner Music/PlaylistSync lesen: Audiodatei-Berechtigung (Android 10-12
    // bzw. 13+). Eigene SAF-Ordner brauchen keine zusaetzliche Berechtigung.
    val context = LocalContext.current

    // Android-Systemdialog zum Loeschen von Dateien, die nicht der App gehoeren.
    val systemDeleteLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        viewModel.onSystemDeleteResult(result.resultCode == android.app.Activity.RESULT_OK)
    }
    LaunchedEffect(state.pendingSystemDelete) {
        val pending = state.pendingSystemDelete ?: return@LaunchedEffect
        Log.d("DeleteFlow", "launch system delete for ${pending.filename} uris=${pending.uris}")
        val pendingIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                MediaStore.createDeleteRequest(context.contentResolver, pending.uris)
            }.getOrNull()
        } else {
            null
        }
        Log.d("DeleteFlow", "createDeleteRequest=${pendingIntent != null}")
        if (pendingIntent != null) {
            runCatching {
                @Suppress("DEPRECATION")
                systemDeleteLauncher.launch(
                    androidx.activity.result.IntentSenderRequest.Builder(pendingIntent).build()
                )
            }.onFailure { viewModel.onSystemDeleteResult(false) }
        } else {
            viewModel.onSystemDeleteResult(false)
        }
    }
    val audioPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }
    fun hasAudioPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED

    var notificationPromptReady by remember { mutableStateOf(false) }
    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) viewModel.onAudioPermissionGranted() else viewModel.onAudioPermissionDenied()
        notificationPromptReady = true
    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { }
    val onRescanRequested: () -> Unit = {
        if (state.storageIsCustom || hasAudioPermission()) viewModel.onRescanClicked()
        else audioPermissionLauncher.launch(audioPermission)
    }
    // Erst Audiodatei-Zugriff klaeren, danach (auf Android 13+) einmalig die
    // Notification-Berechtigung anfragen. Zwei gleichzeitige Systemdialoge
    // wuerden den zweiten Request verwerfen und den Scan ohne Rechte starten.
    LaunchedEffect(state.storageIsCustom) {
        if (state.storageIsCustom || hasAudioPermission()) {
            notificationPromptReady = true
        } else {
            audioPermissionLauncher.launch(audioPermission)
        }
    }
    LaunchedEffect(notificationPromptReady) {
        if (!notificationPromptReady || Build.VERSION.SDK_INT < 33) return@LaunchedEffect
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    BackHandler(
        enabled = state.showQueue || state.showPlayer || state.showAllSongs ||
            state.detailPlaylist != null ||
            menuOpen || state.tab == AppTab.PROFILE || state.tab == AppTab.SETTINGS
    ) {
        when {
            state.showQueue -> viewModel.onCloseQueue(returnToPlayer = true)
            state.showPlayer -> viewModel.onShowPlayer(false)
            state.showAllSongs -> viewModel.closeAllSongs()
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
            AppHeader(profileName = state.profileName, onProfileClick = { menuOpen = true })

            Box(modifier = Modifier.weight(1f)) {
                val detail = state.detailPlaylist
                if (state.showQueue) {
                    // Warteschlange als eigene Seite: Mini-Player bleibt darunter sichtbar.
                    QueueScreen(
                        playback = playback,
                        onBack = { viewModel.onCloseQueue(returnToPlayer = true) },
                        onAddTrack = { showAddTrackDialog = true },
                        onMove = viewModel::onQueueMove,
                        onRemove = viewModel::onQueueRemove,
                        onPlayAt = viewModel::onQueuePlay
                    )
                } else if (state.showAllSongs) {
                    PlaylistDetailScreen(
                        playlist = state.allSongsPlaylist,
                        localTracks = state.localTracks,
                        isBusy = state.isBusy,
                        progressCurrent = state.progressCurrent,
                        progressTotal = state.progressTotal,
                        currentSong = state.currentSong,
                        statusLines = emptyList(),
                        errorMessage = state.errorMessage,
                        playingFilename = playback.track?.filename,
                        isPlaying = playback.isPlaying,
                        isAllSongs = true,
                        onBack = viewModel::closeAllSongs,
                        onPlayTrack = { index ->
                            viewModel.playPlaylistTrack(ALL_SONGS_PLAYLIST_ID, index)
                        },
                        onRemoveTrack = { index ->
                            viewModel.removeTrackFromPlaylist(ALL_SONGS_PLAYLIST_ID, index)
                        },
                        onRemoveTracks = { indices ->
                            indices.forEach { index ->
                                viewModel.removeTrackFromPlaylist(ALL_SONGS_PLAYLIST_ID, index)
                            }
                        },
                        onMoveTrack = { _, _ -> },
                        onMoveSelected = { _, _ -> },
                        onAddLocalTrack = { },
                        onRename = { },
                        onDelete = { },
                        onSyncPlaylist = { }
                    )
                } else if (detail != null) {
                    PlaylistDetailScreen(
                        playlist = detail,
                        localTracks = state.localTracks,
                        isBusy = state.isBusy,
                        progressCurrent = state.progressCurrent,
                        progressTotal = state.progressTotal,
                        currentSong = state.currentSong,
                        statusLines = state.statusLines,
                        errorMessage = state.errorMessage,
                        playingFilename = playback.track?.filename,
                        isPlaying = playback.isPlaying,
                        onBack = viewModel::closeDetail,
                        onPlayTrack = { index -> viewModel.playPlaylistTrack(detail.id, index) },
                        onRemoveTrack = { index -> viewModel.removeTrackFromPlaylist(detail.id, index) },
                        onRemoveTracks = { indices ->
                            viewModel.removeTracksFromPlaylist(detail.id, indices)
                        },
                        onMoveTrack = { from, to -> viewModel.moveTrackInPlaylist(detail.id, from, to) },
                        onMoveSelected = { indices, direction ->
                            viewModel.moveSelectedTracksInPlaylist(detail.id, indices, direction)
                        },
                        onAddLocalTrack = { filename -> viewModel.addLocalTrackToPlaylist(detail.id, filename) },
                        onRename = { name -> viewModel.renamePlaylist(detail.id, name) },
                        onDelete = {
                            viewModel.deletePlaylist(detail.id)
                            viewModel.closeDetail()
                        },
                        onSyncPlaylist = { viewModel.onSyncPlaylist(detail) }
                    )
                } else {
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
                                onPlayLastPlayed = viewModel::playLastPlayed,
                                onCreatePlaylist = viewModel::createPlaylist
                            )
                            AppTab.SEARCH -> SearchScreen(
                                state = state,
                                onQueryChanged = viewModel::onSongQueryChanged,
                                onSearchClicked = viewModel::onSearchSongsClicked,
                                onHistoryClicked = { query ->
                                    viewModel.onSongQueryChanged(query)
                                    viewModel.onSearchSongsClicked()
                                },
                                onDownloadCandidate = viewModel::downloadCandidate,
                                onCancelSync = viewModel::cancelSync,
                                onDismissError = viewModel::onDismissError,
                                onPlayLocalTrack = viewModel::playLocalTrack,
                                onAddLocalTrackToPlaylist = viewModel::addDownloadedTrackToPlaylist,
                                onToggleSearchSelection = viewModel::onToggleSearchSelection,
                                onClearSearchSelection = viewModel::onClearSearchSelection,
                                onDownloadSelected = viewModel::downloadSelectedCandidates,
                                onRetryFailedDownloads = viewModel::retryFailedDownloads,
                                onRemoveDownloadItem = viewModel::removeDownloadItem,
                                onClearDownloadQueue = viewModel::clearDownloadQueue,
                                onResumeDownloadQueue = viewModel::resumeDownloadQueue
                            )
                            AppTab.LIBRARY -> LibraryScreen(
                                state = state,
                                onOpenPlaylist = viewModel::openPlaylist,
                                onCreatePlaylist = viewModel::createPlaylist,
                                onOpenAllSongs = viewModel::openAllSongs,
                                onDeleteLocalTrack = viewModel::deleteLocalTrack,
                                onPlayLocalTrack = viewModel::playLocalTrack
                            )
                            AppTab.PROFILE -> ProfileScreen(viewModel = viewModel)
                            AppTab.SETTINGS -> SettingsScreen(
                                viewModel = viewModel,
                                onPickStorageFolder = { folderPicker.launch(null) },
                                onRescan = onRescanRequested
                            )
                        }
                    }
                }
            }

            // Mini-Player: ueberall sichtbar ausser im Vollbild-Player.
            AnimatedVisibility(
                visible = playback.track != null && !state.showPlayer,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut()
            ) {
                MiniPlayer(
                    playback = playback,
                    onOpen = { viewModel.onShowPlayer(true) },
                    onPlayPause = viewModel.playback::togglePlayPause,
                    onNext = viewModel.playback::next,
                    onPrevious = viewModel.playback::previous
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
                onOpenQueue = { viewModel.onOpenQueue() },
                onOpenPlaylist = { viewModel.onOpenPlaylistFromPlayer() },
                playlists = state.playlists,
                onAddToPlaylist = viewModel::addCurrentTrackToPlaylist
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

        // Titelauswahl fuer die Warteschlange ("+" in der Queue; im Player oeffnet
        // "+" stattdessen "Hinzufügen zu Playlist")
        if (showAddTrackDialog) {
            AddToQueueDialog(
                localTracks = state.localTracks,
                queueSize = playback.queue.size,
                currentIndex = playback.queueIndex,
                onDismiss = { showAddTrackDialog = false },
                onAdd = { track, index ->
                    showAddTrackDialog = false
                    viewModel.onQueueInsert(track, index)
                }
            )
        }

        // Format-Dialog: nur wenn in den Einstellungen "Keines" als
        // Standardformat eingestellt ist. Einmal pro Download-Vorgang.
        if (state.pendingImport != null || state.pendingSingleDownload != null ||
            state.pendingMultiDownload != null
        ) {
            AlertDialog(
                onDismissRequest = { viewModel.onDownloadFormatDismissed() },
                title = { Text("Format wählen") },
                text = {
                    Column {
                        AudioFormat.entries.forEach { format ->
                            TextButton(
                                onClick = { viewModel.onDownloadFormatChosen(format) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(format.label)
                            }
                        }
                    }
                },
                confirmButton = { },
                dismissButton = {
                    TextButton(onClick = { viewModel.onDownloadFormatDismissed() }) {
                        Text("Abbrechen")
                    }
                }
            )
        }

        if (showLicense) {
            AlertDialog(
                onDismissRequest = { showLicense = false },
                title = { Text("Lizenz & Hinweise") },
                text = {
                    Text(
                        "OnSpot – private App für Freunde, Offline-Player ohne Konto und Cloud.\n\n" +
                            "Songs werden über yt-dlp (GPLv3) von YouTube geladen und per " +
                            "FFmpegKit (LGPLv3) konvertiert. Python via Chaquopy (Apache 2.0).\n\n" +
                            "Wiedergabe nur lokaler Dateien aus deinem Musikordner. " +
                            "Nur für den privaten, nicht-kommerziellen Gebrauch."
                    )
                },
                confirmButton = {
                    TextButton(onClick = { showLicense = false }) { Text("Schliessen") }
                }
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 84.dp)
        )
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
            contentDescription = "OnSpot",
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
    onNext: () -> Unit,
    onPrevious: () -> Unit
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
            IconButton(onClick = onPrevious) { Icon(Icons.Filled.SkipPrevious, contentDescription = "Vorheriger Song") }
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
            label = { Text("Playlists") }
        )
    }
}
