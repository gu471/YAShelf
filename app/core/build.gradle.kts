// Data model, search, import and storage (no UI)
plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("com.android.kotlin.multiplatform.library")
}

// Version (../VERSION) and licence texts (../licenses) as source code, so that phone and computer show them alike
val writeBuildInfo = tasks.register("writeBuildInfo") {
    val version = rootProject.file("../VERSION"); val licenses = rootProject.file("../licenses"); val target = layout.buildDirectory.dir("buildinfo")
    val certificate = rootProject.file("../update-certificate.pem")
    // only for trials: another version, another place for updates
    val trialVersion = System.getenv("YASHELF_TRIAL_VERSION").orEmpty(); val url = System.getenv("YASHELF_UPDATE_URL")?.takeIf { it.isNotBlank() } ?: "https://gitlab.com/gu471/YAShelf/-/releases"
    inputs.file(version); inputs.file(certificate); inputs.dir(licenses); inputs.property("trialVersion", trialVersion); inputs.property("url", url); outputs.dir(target)
    doLast {
        fun text(s: String) = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"").replace("$", "\\$").replace("\r", "").replace("\t", "\\t").replace("\n", "\\n") + "\""
        val list = licenses.resolve("LIST.tsv").readLines().filter { it.isNotBlank() && !it.startsWith("#") }.map { it.split('\t') }
        val files = list.map { it[2] }.distinct()
        target.get().asFile.resolve("BuildInfo.kt").writeText(buildString {
            appendLine("// generated from VERSION and licenses/, do not edit by hand\npackage de.gu471.yashelf\n")
            appendLine("const val VERSION = ${text(trialVersion.ifEmpty { version.readText().trim() })}")
            appendLine("/** Releases, see Update.kt */\nconst val UPDATE_URL = ${text(url)}\n/** Who signs updates: public part of the signing key */\nconst val UPDATE_CERTIFICATE = ${text(certificate.readText())}")
            appendLine("/** Third-party components; [platform]: both, phone or computer. */\nclass Component(val name: String, val license: String, val file: String, val platform: String)")
            appendLine("val COMPONENTS = listOf(" + list.joinToString { "Component(${it.joinToString { s -> text(s) }})" } + ")")
            // one function per file: a string literal may be at most 64 KB long
            files.forEachIndexed { i, d -> appendLine("private fun license$i() = ${text(licenses.resolve(d).readText())}") }
            appendLine("fun licenseText(file: String): String = when (file) { ${files.withIndex().joinToString("; ") { (i, d) -> "${text(d)} -> license$i()" }}; else -> \"\" }")
        })
    }
}

kotlin {
    jvmToolchain(21)
    // Source folder jvmSharedMain: shared by Android and desktop, may use java.io
    @OptIn(org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi::class)
    applyDefaultHierarchyTemplate {
        common {
            group("jvmShared") {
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
        namespace = "de.gu471.yashelf.core"
        compileSdk = 37
        minSdk = 30
    }
    sourceSets {
        commonMain { kotlin.srcDir(writeBuildInfo) }
        commonMain.dependencies { implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0") }
        commonTest.dependencies { implementation(kotlin("test")) }
    }
}
