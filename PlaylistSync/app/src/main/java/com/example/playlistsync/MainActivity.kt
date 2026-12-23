package com.example.playlistsync

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.playlistsync.ui.home.HomeScreen
import com.example.playlistsync.ui.home.HomeViewModel
import com.example.playlistsync.ui.theme.PlaylistSyncTheme

class MainActivity : ComponentActivity() {

    // Fuer die Fortschritts-Notification des Sync-Foreground-Service.
    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    /** Aus anderen Apps geteilter Spotify-Link (ACTION_SEND), von Compose übernommen. */
    private val sharedLink = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        sharedLink.value = extractSharedLink(intent)
        enableEdgeToEdge()
        setContent {
            PlaylistSyncTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    val viewModel: HomeViewModel = viewModel()
                    val incoming = sharedLink.value
                    LaunchedEffect(incoming) {
                        if (incoming != null) {
                            viewModel.onLinkChanged(incoming)
                            sharedLink.value = null
                        }
                    }
                    HomeScreen(viewModel)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        sharedLink.value = extractSharedLink(intent)
    }

    /** Holt den Spotify-Link aus geteiltem Text (z. B. "https://open.spotify.com/playlist/..."). */
    private fun extractSharedLink(intent: Intent?): String? {
        if (intent?.action != Intent.ACTION_SEND || intent.type != "text/plain") return null
        val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()?.trim() ?: return null
        return Regex("""https?://open\.spotify\.com/\S+""").find(text)?.value ?: text.takeIf { it.isNotEmpty() }
    }
}
