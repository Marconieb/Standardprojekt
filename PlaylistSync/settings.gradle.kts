pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
        maven("https://chaquo.com/maven") // Chaquopy-Gradle-Plugin
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven("https://chaquo.com/maven") // Chaquopy-Pakete (Python-Pip-Wheels für Android)
    }
}

rootProject.name = "PlaylistSync"
include(":app")
