// YAShelf – Gradle-Projekt. Gebaut wird über ../bau (setzt Java, SDK, Cache-Ordner).
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "yashelf"
include(":gemeinsam", ":oberflaeche", ":desktop", ":android")
