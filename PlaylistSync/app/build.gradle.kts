import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

// Release-Signatur kommt aus local.properties (gitignored) - siehe local.properties.example.
val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.chaquo.python")
}

android {
    namespace = "com.example.playlistsync"

    // Geprüft gegen die verwendeten AndroidX-Bibliotheken (Stand Dezember 2026):
    // Compose 1.11.x / material3 1.4.0 / lifecycle 2.10.0 brauchen mind. compileSdk 35,
    // activity 1.12.4 braucht compileSdk 36. AGP 8.13.2 unterstützt bis API 36.1.
    // Höhere Compose-Versionen (1.12+) verlangen compileSdk 37 + AGP 9.1+.
    compileSdk = 36

    defaultConfig {
        applicationId = "com.example.playlistsync" // vor Play-Store-Veröffentlichung ändern
        minSdk = 29
        targetSdk = 36
        versionCode = 4
        versionName = "1.3.0"

        ndk {
            // arm64-v8a für echte Geräte, x86_64 für den Emulator (in Android
            // Studio) – beide werden von Chaquopy 17.2 (Python 3.14) und
            // ffmpeg-kit-audio 8.1.9 unterstützt (im AAR verifiziert).
            abiFilters += listOf("arm64-v8a", "x86_64")
        }
    }

    buildFeatures {
        compose = true
        // Google-Client-ID kommt aus local.properties (leer = nur lokales Profil).
        buildConfig = true
    }

    defaultConfig {
        buildConfigField(
            "String", "GOOGLE_WEB_CLIENT_ID",
            "\"" + (localProps.getProperty("google.webClientId") ?: "") + "\""
        )
        // Optionaler Mail-Endpunkt (POST {to, code}) fuer die Code-Mail bei der
        // Konto-Erstellung - z. B. ein kleiner Server mit SMTP oder ein Mail-Dienst.
        buildConfigField(
            "String", "MAIL_ENDPOINT",
            "\"" + (localProps.getProperty("mail.endpoint") ?: "") + "\""
        )
    }

    signingConfigs {
        val storePath = localProps.getProperty("release.storeFile")
        if (storePath != null) {
            create("release") {
                storeFile = file(storePath)
                storePassword = localProps.getProperty("release.storePassword")
                keyAlias = localProps.getProperty("release.keyAlias")
                keyPassword = localProps.getProperty("release.keyPassword")
            }
        }
    }

    buildTypes {
        release {
            // R8 aktiv: Code-Obfuskation/-Shrinking fuer eine verteilbare APK.
            // Keep-Regeln fuer Gson liegen in proguard-rules.pro.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Signiert nur, wenn local.properties die Keystore-Angaben enthaelt.
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        resources {
            // Nur Lizenz-/Metadaten-Dateien ausschließen. WICHTIG: "META-INF/*"
            // pauschal zu verbieten würde auch META-INF/services entfernen –
            // dort registriert kotlinx-coroutines seinen Android-Main-Dispatcher,
            // ohne den Dispatchers.Main zur Laufzeit abstürzt.
            excludes += listOf(
                "META-INF/LICENSE", "META-INF/LICENSE.txt", "META-INF/LICENSE.md",
                "META-INF/NOTICE", "META-INF/NOTICE.txt", "META-INF/NOTICE.md",
                "META-INF/DEPENDENCIES", "META-INF/INDEX.LIST"
            )
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

// Chaquopy 17.x: eigener Top-Level-Block (der frühere Block "python {}" innerhalb
// von android.defaultConfig ist deprecated und funktioniert nur noch in Groovy).
// Doku: https://chaquo.com/chaquopy/doc/current/android.html
chaquopy {
    defaultConfig {
        // Muss der Python-Version auf dem Build-Rechner entsprechen (Major.Minor).
        // Lokal ist Python 3.14 installiert; Chaquopy 17.2 unterstützt 3.10–3.15.
        // yt-dlp benötigt mindestens Python 3.11.
        // Falls auf dem Build-Rechner eine andere 3.1x-Version installiert ist,
        // hier anpassen und ggf. buildPython("C:/pfad/zu/python.exe") setzen.
        version = "3.14"
        pip {
            // yt-dlp ist reines Python (Wheel py3-none-any) und hat keine
            // zwingenden Laufzeit-Abhängigkeiten. Version gepinnt (Lieferkette /
            // reproduzierbare Builds); zum Aktualisieren bewusst anheben.
            install("yt-dlp==2026.12.12")
        }
    }
}

dependencies {
    // Compose BOM 2026.06.01 -> Compose UI 1.11.4, material3 1.4.0 (max. compileSdk 35).
    // Compose 1.12+ würde compileSdk 37 / AGP 9.1+ verlangen.
    // Aktuelle BOM-Liste: https://developer.android.com/jetpack/androidx/compose-bom/repo
    implementation(platform("androidx.compose:compose-bom:2026.06.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")
    implementation("androidx.compose.material3:material3")
    // Nur die Standard-Icons (Refresh/Delete/PlayArrow/List) - wird per R8 auf die
    // tatsaechlich genutzten reduziert.
    implementation("androidx.compose.material:material-icons-core")
    // Player-Icons (Pause, SkipNext, Repeat, Shuffle, ...); R8 entfernt Ungenutztes.
    implementation("androidx.compose.material:material-icons-extended")

    // Sign in with Google (Credential Manager).
    implementation("androidx.credentials:credentials:1.6.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.6.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.2.1")

    implementation("androidx.activity:activity-compose:1.12.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.10.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.10.0")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.documentfile:documentfile:1.0.1")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    // In-App-Wiedergabe der heruntergeladenen Songs (Detail-Ansicht).
    implementation("androidx.media3:media3-exoplayer:1.11.2")
    // Hintergrund-Wiedergabe mit Media-Session und Benachrichtigung.
    implementation("androidx.media3:media3-session:1.11.2")

    // Gson für die Python-Bridge und playlist_index.json.
    // Kein Retrofit/OkHttp nötig: Playlist-Daten kommen aus dem öffentlichen
    // Spotify-Embed-HTML (siehe spotify/SpotifyRepository.kt).
    implementation("com.google.code.gson:gson:2.11.0")

    // FFmpeg für MP3/WAV/FLAC-Konvertierung.
    // Das Original "ffmpeg-kit" (arthenica) wurde im April 2025 eingestellt.
    // "ffmpeg-kit-audio" 8.1.9 (dev.ffmpegkit-maintained, Maven Central) ist ein
    // gepflegter Drop-in-Ersatz mit identischer Java-API
    // (com.arthenica.ffmpegkit.*), 16-KB-Page-Alignment und – im Gegensatz zu
    // "ffmpeg-kit-free" – mit libmp3lame (MP3-Encoder), FLAC und PCM.
    implementation("dev.ffmpegkit-maintained:ffmpeg-kit-audio:8.1.9")
}
