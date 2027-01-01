// Versions looked up on 2026-11-30 (Google Maven and Maven Central): AGP 9.5.3, Kotlin 2.4.21,
// Compose Multiplatform 1.12.2.
plugins {
    id("com.android.application") version "9.5.3" apply false
    id("com.android.kotlin.multiplatform.library") version "9.5.3" apply false
    id("org.jetbrains.kotlin.multiplatform") version "2.4.21" apply false
    id("org.jetbrains.kotlin.jvm") version "2.4.21" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21" apply false
    id("org.jetbrains.compose") version "1.12.2" apply false
}

// Build output goes to the cache, not into the project folder (which may be synchronised); change the place with YASHELF_CACHE.
val outputRoot = System.getenv("YASHELF_CACHE")?.takeIf { it.isNotBlank() } ?: "${System.getProperty("user.home")}/.cache/yashelf"
allprojects {
    layout.buildDirectory.set(file("$outputRoot/build/${project.name}"))
}
