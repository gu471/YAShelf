// Versionen nachgeschlagen am 30.11.2026 (Google-Maven bzw. Maven Central): AGP 9.5.3, Kotlin 2.4.21,
// Compose Multiplatform 1.12.2.
plugins {
    id("com.android.application") version "9.5.3" apply false
    id("com.android.kotlin.multiplatform.library") version "9.5.3" apply false
    id("org.jetbrains.kotlin.multiplatform") version "2.4.21" apply false
    id("org.jetbrains.kotlin.jvm") version "2.4.21" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21" apply false
    id("org.jetbrains.compose") version "1.12.2" apply false
}

// Bauergebnisse nicht im Projektordner (er kann synchronisiert sein), sondern im Cache; Ort änderbar mit YASHELF_CACHE.
val ablage = System.getenv("YASHELF_CACHE")?.takeIf { it.isNotBlank() } ?: "${System.getProperty("user.home")}/.cache/yashelf"
allprojects {
    layout.buildDirectory.set(file("$ablage/build/${project.name}"))
}
