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

// Sprachdaten der Texterkennung aus dem Tesseract dieses Rechners (Pakete tesseract-ocr-deu, -eng; anderer Ort: YASHELF_TESSDATA). Fehlen sie, entsteht die App ohne Textkamera.
val sprachdaten = layout.buildDirectory.dir("sprachdaten").get().asFile
val tessdata: File? = (listOfNotNull(System.getenv("YASHELF_TESSDATA")) + listOf("/usr/share/tesseract-ocr/5/tessdata", "/usr/share/tessdata", "/usr/share/tesseract/tessdata")).map(::File).firstOrNull { File(it, "eng.traineddata").isFile }
if (tessdata == null) logger.warn("Sprachdaten von Tesseract nicht gefunden: Die App entsteht ohne Textkamera (YASHELF_TESSDATA setzen)")
val sprachdatenHolen = tasks.register<Sync>("sprachdatenHolen") { tessdata?.let { from(it) { include("deu.traineddata", "eng.traineddata") } }; into(File(sprachdaten, "tessdata")) }
tasks.named("preBuild") { dependsOn(sprachdatenHolen) }

// Version steht in ../VERSION. Die Nummer für Android muss mit jeder Fassung steigen: 1.2.3 → 10203
val fassung = System.getenv("YASHELF_PROBEVERSION")?.takeIf { it.isNotBlank() } ?: rootProject.file("../VERSION").readText().trim()
val fassungTeile = fassung.split('.').map { it.toInt() }.also { require(it.size == 3 && it.all { n -> n in 0..99 }) { "VERSION muss wie 1.2.3 aussehen: $fassung" } }

android {
    sourceSets.getByName("main").assets.directories.add(sprachdaten.path)
    namespace = "de.gu471.yashelf"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    defaultConfig {
        applicationId = "de.gu471.yashelf"
        minSdk = 30
        targetSdk = 36
        versionCode = fassungTeile[0] * 10_000 + fassungTeile[1] * 100 + fassungTeile[2]
        versionName = fassung
        manifestPlaceholders["klartext"] = (System.getenv("YASHELF_UPDATE_ADRESSE").orEmpty().startsWith("http:")).toString()   // unverschlüsselt nur bei Proben im eigenen Netz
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
    implementation("cz.adaptech.tesseract4android:tesseract4android:4.9.0")   // Text lesen, offline, Apache-Lizenz
}
