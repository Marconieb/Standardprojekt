package com.example.playlistsync.ui.menu

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.playlistsync.ui.home.AppTab

/**
 * Von links aufploppendes Menue: getrennte Seiten fuer Profil und
 * Einstellungen sowie Lizenz. Kein Konto/Login (private Freunde-App).
 */
@Composable
fun SideMenu(
    visible: Boolean,
    profileName: String?,
    onClose: () -> Unit,
    onNavigate: (AppTab) -> Unit,
    onOpenLicense: () -> Unit
) {
    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = visible,
            enter = slideInHorizontally { -it },
            exit = slideOutHorizontally { -it }
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Abdunkelung ausserhalb des Menues
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.5f))
                        .clickable(onClick = onClose)
                )
                Surface(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(280.dp),
                    color = MaterialTheme.colorScheme.surface
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                profileName ?: "Profil",
                                style = MaterialTheme.typography.titleLarge,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = onClose) {
                                Icon(Icons.Filled.Close, contentDescription = "Schließen")
                            }
                        }
                        HorizontalDivider()
                        Spacer(Modifier.height(12.dp))
                        MenuEntry(Icons.Filled.Person, "Profil") {
                            onNavigate(AppTab.PROFILE)
                            onClose()
                        }
                        MenuEntry(Icons.Filled.Settings, "Einstellungen") {
                            onNavigate(AppTab.SETTINGS)
                            onClose()
                        }
                        MenuEntry(Icons.Filled.Info, "Lizenz") {
                            onOpenLicense()
                            onClose()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MenuEntry(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(14.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}
