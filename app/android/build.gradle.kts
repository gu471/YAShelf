// Phone app. Build and install: ../build install
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Your own signing key via the environment (see README). Without it, the debug key of this computer is used: fine for trying things out,
// but an update built on another computer then needs an uninstall, and the data on the phone would be gone.
val signingFile: String? = System.getenv("YASHELF_SIGNING_FILE")?.takeIf { it.isNotBlank() }
val signingPassword: String? = System.getenv("YASHELF_SIGNING_PASSWORD")
if (signingFile != null && (!file(signingFile).exists() || signingPassword.isNullOrEmpty())) throw GradleException("YASHELF_SIGNING_FILE is set, but the file or YASHELF_SIGNING_PASSWORD is missing")

// Language data for text recognition from the Tesseract of this computer (packages tesseract-ocr-deu, -eng; other place: YASHELF_TESSDATA). Without it the app is built without the text camera.
val languageData = layout.buildDirectory.dir("languagedata").get().asFile
val tessdata: File? = (listOfNotNull(System.getenv("YASHELF_TESSDATA")) + listOf("/usr/share/tesseract-ocr/5/tessdata", "/usr/share/tessdata", "/usr/share/tesseract/tessdata")).map(::File).firstOrNull { File(it, "eng.traineddata").isFile }
if (tessdata == null) logger.warn("Tesseract language data not found: building the app without the text camera (set YASHELF_TESSDATA)")
val copyLanguageData = tasks.register<Sync>("copyLanguageData") { tessdata?.let { from(it) { include("deu.traineddata", "eng.traineddata") } }; into(File(languageData, "tessdata")) }
tasks.named("preBuild") { dependsOn(copyLanguageData) }

// The version is in ../VERSION. The number for Android has to rise with every release: 1.2.3 → 10203
val appVersion = System.getenv("YASHELF_TRIAL_VERSION")?.takeIf { it.isNotBlank() } ?: rootProject.file("../VERSION").readText().trim()
val versionParts = appVersion.split('.').map { it.toInt() }.also { require(it.size == 3 && it.all { n -> n in 0..99 }) { "VERSION must look like 1.2.3: $appVersion" } }

android {
    sourceSets.getByName("main").assets.directories.add(languageData.path)
    namespace = "de.gu471.yashelf"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    defaultConfig {
        applicationId = "de.gu471.yashelf"
        minSdk = 30
        targetSdk = 36
        versionCode = versionParts[0] * 10_000 + versionParts[1] * 100 + versionParts[2]
        versionName = appVersion
        manifestPlaceholders["cleartext"] = (System.getenv("YASHELF_UPDATE_URL").orEmpty().startsWith("http:")).toString()   // unencrypted only for trials in your own network
        ndk { abiFilters += "arm64-v8a" }
    }
    signingConfigs {
        if (signingFile != null) create("own") {
            storeFile = file(signingFile); storeType = "pkcs12"; keyAlias = System.getenv("YASHELF_SIGNING_ALIAS") ?: "yashelf"
            storePassword = signingPassword; keyPassword = signingPassword
        }
    }
    buildTypes {
        // Without debug: about 3–4× faster
        getByName("release") { signingConfig = signingConfigs.getByName(if (signingFile != null) "own" else "debug"); isMinifyEnabled = false }
        // Second app "YAShelf-Test" (src/phototest): same camera, own storage, sends photos to ../phototest on the computer
        create("phototest") { initWith(getByName("release")); applicationIdSuffix = ".phototest"; matchingFallbacks += "release" }
    }
    buildFeatures { compose = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}

dependencies {
    implementation(project(":ui"))
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.camera:camera-camera2:1.7.0")
    implementation("androidx.camera:camera-lifecycle:1.7.0")
    implementation("androidx.camera:camera-view:1.7.0")
    implementation("io.github.zxing-cpp:android:3.2.3")   // barcodes, offline, Apache licence
    implementation("cz.adaptech.tesseract4android:tesseract4android:4.9.0")   // text recognition, offline, Apache licence
}
