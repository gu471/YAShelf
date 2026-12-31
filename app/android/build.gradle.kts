// Handy-App. Bauen und installieren: ../bau installieren
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Eigener Signaturschlüssel über die Umgebung (siehe README). Ohne ihn wird mit dem Debug-Schlüssel dieses Rechners signiert: zum Ausprobieren gut,
// aber ein Update von einem anderen Rechner geht dann nur mit Deinstallieren, und die Daten auf dem Handy wären weg.
val signaturDatei: String? = System.getenv("YASHELF_SIGNATUR_DATEI")?.takeIf { it.isNotBlank() }
val signaturPasswort: String? = System.getenv("YASHELF_SIGNATUR_PW")
if (signaturDatei != null && (!file(signaturDatei).exists() || signaturPasswort.isNullOrEmpty())) throw GradleException("YASHELF_SIGNATUR_DATEI ist gesetzt, aber die Datei oder YASHELF_SIGNATUR_PW fehlt")

android {
    namespace = "de.gu471.yashelf"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    defaultConfig {
        applicationId = "de.gu471.yashelf"
        minSdk = 30
        targetSdk = 36
        versionCode = 1
        versionName = "0.1"
        ndk { abiFilters += "arm64-v8a" }
    }
    signingConfigs {
        if (signaturDatei != null) create("fest") {
            storeFile = file(signaturDatei); storeType = "pkcs12"; keyAlias = System.getenv("YASHELF_SIGNATUR_ALIAS") ?: "yashelf"
            storePassword = signaturPasswort; keyPassword = signaturPasswort
        }
    }
    buildTypes {
        // Ohne Debug: rund 3–4× schneller
        getByName("release") { signingConfig = signingConfigs.getByName(if (signaturDatei != null) "fest" else "debug"); isMinifyEnabled = false }
        // Zweite App „YAShelf-Test“ (src/fototest): gleiche Kamera, eigener Speicher, schickt Fotos an ../fototest auf dem Rechner
        create("fototest") { initWith(getByName("release")); applicationIdSuffix = ".fototest"; matchingFallbacks += "release" }
    }
    buildFeatures { compose = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}

dependencies {
    implementation(project(":oberflaeche"))
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.camera:camera-camera2:1.7.0")
    implementation("androidx.camera:camera-lifecycle:1.7.0")
    implementation("androidx.camera:camera-view:1.7.0")
    implementation("io.github.zxing-cpp:android:3.2.3")   // Barcodes, offline, Apache-Lizenz
}
