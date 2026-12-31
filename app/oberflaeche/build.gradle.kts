// Gemeinsame Oberfläche (Compose Multiplatform)
plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("com.android.kotlin.multiplatform.library")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.compose")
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
        namespace = "de.gu471.yashelf.oberflaeche"
        compileSdk = 37
        minSdk = 30
    }
    sourceSets {
        commonMain.dependencies {
            api(project(":gemeinsam"))
            api("org.jetbrains.compose.runtime:runtime:1.12.2")
            api("org.jetbrains.compose.foundation:foundation:1.12.2")
            api("org.jetbrains.compose.ui:ui:1.12.2")
        }
        named("desktopTest") {
            dependencies {
                implementation(kotlin("test"))
                implementation("org.jetbrains.compose.ui:ui-test:1.12.2")
                implementation("org.jetbrains.compose.desktop:desktop-jvm-linux-x64:1.12.2")
            }
        }
    }
}
