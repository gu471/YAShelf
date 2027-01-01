// YAShelf – Gradle project. Build it with ../build (sets Java, SDK and cache folder).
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
        // only for text recognition on the phone, nothing else may come from there
        exclusiveContent { forRepository { maven("https://jitpack.io") }; filter { includeGroup("cz.adaptech.tesseract4android") } }
    }
}

rootProject.name = "yashelf"
include(":core", ":ui", ":desktop", ":android")
