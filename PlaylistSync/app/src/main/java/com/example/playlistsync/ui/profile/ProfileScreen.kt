package com.example.playlistsync.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialException
import com.example.playlistsync.BuildConfig
import com.example.playlistsync.player.AudioFx
import com.example.playlistsync.ui.home.HomeViewModel
import com.example.playlistsync.ui.theme.AppleButton
import com.example.playlistsync.ui.theme.AppleButtonStyle
import com.example.playlistsync.ui.theme.AppleSectionHeader
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Profil-Tab: Google-Anmeldung (Credential Manager) oder lokales Profil.
 *
 * Hinweis: Sign in with Google braucht eine Web-Client-ID aus der Google
 * Cloud Console (Eintrag "google.webClientId" in local.properties). Ohne
 * Client-ID bleibt die Anmeldung deaktiviert und es wird eine Erklaerung
 * angezeigt - die App funktioniert trotzdem mit lokalem Profil.
 */
@Composable
fun ProfileScreen(
    viewModel: HomeViewModel,
    onPickStorageFolder: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsState()
    val fx by AudioFx.state.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var localName by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var isRegister by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Spacer(Modifier.height(8.dp))
        AppleSectionHeader("Profil")

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val name = state.profileName
                if (name != null) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            name.take(1).uppercase(),
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(name, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                    state.profileEmail?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    AppleButton(
                        text = "Abmelden",
                        onClick = viewModel::signOut,
                        style = AppleButtonStyle.Secondary
                    )
                } else {
                    Text(
                        "Mit Google anmelden",
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Das Profil wird nur lokal auf diesem Gerät gespeichert – kein Server, keine Datenweitergabe.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(12.dp))
                    AppleButton(
                        text = "Mit Google anmelden",
                        onClick = {
                            if (BuildConfig.GOOGLE_WEB_CLIENT_ID.isBlank()) {
                                viewModel.onProfileError(
                                    "Google-Anmeldung braucht eine Web-Client-ID: " +
                                        "google.webClientId in local.properties eintragen."
                                )
                            } else {
                                scope.launch {
                                    try {
                                        val credentialManager = CredentialManager.create(context)
                                        val option = GetGoogleIdOption.Builder()
                                            .setFilterByAuthorizedAccounts(false)
                                            .setServerClientId(BuildConfig.GOOGLE_WEB_CLIENT_ID)
                                            .build()
                                        val request = GetCredentialRequest.Builder()
                                            .addCredentialOption(option)
                                            .build()
                                        val result = credentialManager.getCredential(
                                            context = context,
                                            request = request
                                        )
                                        val credential = result.credential
                                        if (credential is CustomCredential &&
                                            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                                        ) {
                                            val google = GoogleIdTokenCredential.createFrom(credential.data)
                                            viewModel.saveGoogleProfile(
                                                name = google.displayName ?: "Google-Nutzer",
                                                email = google.id,
                                                picture = google.profilePictureUri?.toString()
                                            )
                                        } else {
                                            viewModel.onProfileError("Unerwartete Anmelde-Antwort.")
                                        }
                                    } catch (e: GetCredentialException) {
                                        viewModel.onProfileError(e.message ?: "Google-Anmeldung fehlgeschlagen.")
                                    } catch (e: GoogleIdTokenParsingException) {
                                        viewModel.onProfileError("Google-Antwort konnte nicht gelesen werden.")
                                    } catch (e: Exception) {
                                        viewModel.onProfileError(e.message ?: "Google-Anmeldung fehlgeschlagen.")
                                    }
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(Modifier.height(12.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(Modifier.height(12.dp))

                    Text("Oder mit E-Mail-Adresse:", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.Center, modifier = Modifier.fillMaxWidth()) {
                        FilterChip(
                            selected = !isRegister,
                            onClick = { isRegister = false },
                            label = { Text("Anmelden") }
                        )
                        Spacer(Modifier.width(8.dp))
                        FilterChip(
                            selected = isRegister,
                            onClick = { isRegister = true },
                            label = { Text("Konto erstellen") }
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text("E-Mail-Adresse") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.Email
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Passwort") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.Password
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (isRegister) {
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = localName,
                            onValueChange = { localName = it },
                            label = { Text("Name (optional)") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    AppleButton(
                        text = if (isRegister) "Konto erstellen" else "Anmelden",
                        onClick = {
                            if (isRegister) viewModel.registerAccount(email, password, localName)
                            else viewModel.loginAccount(email, password)
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                state.profileError?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        it,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        // --- Einstellungen ------------------------------------------------
        AppleSectionHeader("Einstellungen")

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                // Speicherort (nur ändern, wenn er stört)
                Text("Speicherort", style = MaterialTheme.typography.labelLarge)
                Text(
                    state.storageFolder ?: "App-Musikordner (automatisch)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onPickStorageFolder,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Speicherort ändern")
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Überblendung", style = MaterialTheme.typography.labelLarge)
                        Text(
                            if (state.fadeEnabled) "Songs blenden ${state.fadeSeconds} s ineinander über."
                            else "Aus – Songs wechseln direkt.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = state.fadeEnabled, onCheckedChange = viewModel::onFadeEnabled)
                }
                if (state.fadeEnabled) {
                    Slider(
                        value = state.fadeSeconds.toFloat(),
                        onValueChange = { viewModel.onFadeChanged(it.roundToInt()) },
                        valueRange = 0f..10f,
                        steps = 9
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Equalizer", style = MaterialTheme.typography.labelLarge)
                        Text(
                            if (fx.enabled && !fx.attached) "Wird beim Abspielen eines Songs aktiv."
                            else "10-Band-EQ + Bassverstärkung.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = fx.enabled, onCheckedChange = viewModel::onEqEnabled)
                }

                if (fx.enabled) {
                    Spacer(Modifier.height(8.dp))
                    // 10-Band-EQ: beliebige Bandzahl des Geraetes (meist 5 oder 10)
                    val bands = fx.bandLevels
                    if (bands.isNotEmpty()) {
                        bands.forEachIndexed { band, level ->
                            Text(
                                "Band ${band + 1} · ${level / 100} dB",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Slider(
                                value = level.toFloat(),
                                onValueChange = { viewModel.onEqBandChanged(band, it.roundToInt().toShort()) },
                                valueRange = fx.minLevel.toFloat()..fx.maxLevel.toFloat()
                            )
                        }
                    } else {
                        Text(
                            "Equalizer wird beim Abspielen eines Songs verfügbar.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Bassverstärkung: ${fx.bassStrength / 10} %",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Slider(
                        value = fx.bassStrength.toFloat(),
                        onValueChange = { viewModel.onBassChanged(it.roundToInt()) },
                        valueRange = 0f..1000f
                    )
                }
            }
        }

        Text(
            "Hinweis: Die Google-Anmeldung nutzt den Credential Manager von Android. " +
                "Ohne eingerichtete Web-Client-ID (google.webClientId in local.properties) " +
                "ist nur das lokale Profil verfügbar.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(16.dp))
    }
}
