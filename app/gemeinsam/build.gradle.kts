// Datenmodell, Suche, Einlesen und Speichern (ohne Oberfläche)
plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("com.android.kotlin.multiplatform.library")
}

kotlin {
    jvmToolchain(21)
    // Quellordner jvmGemeinsamMain: Android + Desktop gemeinsam, darf java.io nutzen
    @OptIn(org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi::class)
    applyDefaultHierarchyTemplate {
        common {
            group("jvmGemeinsam") {
                withCompilations {
                    it.target.platformType in setOf(
                        org.jetbrains.kotlin.gradle.plugin.KotlinPlatformType.jvm,
                        org.jetbrains.kotlin.gradle.plugin.KotlinPlatformType.androidJvm,
                    )
                }
            }
        }
    }
    jvm("desktop")
    android {
        withHostTest {}
        namespace = "de.gu471.yashelf.gemeinsam"
        compileSdk = 37
        minSdk = 30
    }
    sourceSets {
        commonMain.dependencies { implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0") }
        commonTest.dependencies { implementation(kotlin("test")) }
    }
}
