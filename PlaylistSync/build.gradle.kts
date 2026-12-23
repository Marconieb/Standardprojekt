// WICHTIG: Versionsnummern wurden im Dezember 2026 recherchiert, können sich
// aber schnell ändern. Falls Android Studio beim Öffnen ein Update vorschlägt
// oder der Sync fehlschlägt, dem Vorschlag folgen bzw. unten prüfen:
// - AGP:      https://developer.android.com/studio/releases/gradle-plugin
// - Kotlin:   https://kotlinlang.org/docs/releases.html
// - Chaquopy: https://chaquo.com/chaquopy/doc/current/android.html
//
// Geprüfte Kombination (Dezember 2026):
// - AGP 8.13.2 (max. API 36.1, benötigt Gradle 8.13 + JDK 17, unterstützt Kotlin 2.3)
// - Kotlin 2.3.21 + Compose-Compiler-Plugin 2.3.21
// - Chaquopy 17.2.0 (unterstützt AGP 7.3–9.5, Python 3.10–3.15, compileSdk unabhängig)

plugins {
    id("com.android.application") version "8.13.2" apply false
    id("org.jetbrains.kotlin.android") version "2.3.21" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.3.21" apply false
    id("com.chaquo.python") version "17.2.0" apply false
}
