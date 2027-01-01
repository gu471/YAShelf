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
        // nur für die Texterkennung am Handy, alles andere darf von dort nicht kommen
        exclusiveContent { forRepository { maven("https://jitpack.io") }; filter { includeGroup("cz.adaptech.tesseract4android") } }
    }
}

rootProject.name = "yashelf"
include(":gemeinsam", ":oberflaeche", ":desktop", ":android")
