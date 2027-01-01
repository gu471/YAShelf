// Datenmodell, Suche, Einlesen und Speichern (ohne Oberfläche)
plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("com.android.kotlin.multiplatform.library")
}

// Version (../VERSION) und Lizenztexte (../lizenzen) als Quelltext, damit Handy und Rechner sie gleich anzeigen
val angabenSchreiben = tasks.register("angabenSchreiben") {
    val version = rootProject.file("../VERSION"); val lizenzen = rootProject.file("../lizenzen"); val ziel = layout.buildDirectory.dir("angaben")
    val zertifikat = rootProject.file("../update-zertifikat.pem")
    // nur für Proben: andere Version, anderer Ort der Updates
    val probeversion = System.getenv("YASHELF_PROBEVERSION").orEmpty(); val adresse = System.getenv("YASHELF_UPDATE_ADRESSE")?.takeIf { it.isNotBlank() } ?: "https://gitlab.com/gu471/YAShelf/-/releases"
    inputs.file(version); inputs.file(zertifikat); inputs.dir(lizenzen); inputs.property("probeversion", probeversion); inputs.property("adresse", adresse); outputs.dir(ziel)
    doLast {
        fun text(s: String) = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"").replace("$", "\\$").replace("\r", "").replace("\t", "\\t").replace("\n", "\\n") + "\""
        val liste = lizenzen.resolve("LISTE.tsv").readLines().filter { it.isNotBlank() && !it.startsWith("#") }.map { it.split('\t') }
        val dateien = liste.map { it[2] }.distinct()
        ziel.get().asFile.resolve("Angaben.kt").writeText(buildString {
            appendLine("// erzeugt aus VERSION und lizenzen/, nicht von Hand ändern\npackage de.gu471.yashelf\n")
            appendLine("const val VERSION = ${text(probeversion.ifEmpty { version.readText().trim() })}")
            appendLine("/** Veröffentlichungen, siehe Update.kt */\nconst val UPDATE_ADRESSE = ${text(adresse)}\n/** Wer Updates unterschreibt, öffentlicher Teil des Signaturschlüssels */\nconst val UPDATE_ZERTIFIKAT = ${text(zertifikat.readText())}")
            appendLine("/** Fremde Bestandteile; [wo]: beide, handy oder rechner. */\nclass Bestandteil(val name: String, val lizenz: String, val datei: String, val wo: String)")
            appendLine("val BESTANDTEILE = listOf(" + liste.joinToString { "Bestandteil(${it.joinToString { s -> text(s) }})" } + ")")
            // jede Datei eine eigene Funktion: Eine Zeichenkette darf höchstens 64 KB lang sein
            dateien.forEachIndexed { i, d -> appendLine("private fun lizenz$i() = ${text(lizenzen.resolve(d).readText())}") }
            appendLine("fun lizenztext(datei: String): String = when (datei) { ${dateien.withIndex().joinToString("; ") { (i, d) -> "${text(d)} -> lizenz$i()" }}; else -> \"\" }")
        })
    }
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
        commonMain { kotlin.srcDir(angabenSchreiben) }
        commonMain.dependencies { implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0") }
        commonTest.dependencies { implementation(kotlin("test")) }
    }
}
