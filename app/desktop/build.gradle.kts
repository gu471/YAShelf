// Linux-App (JVM). Starten: ../bau :desktop:run
plugins {
    id("org.jetbrains.kotlin.jvm")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.compose")
}

kotlin { jvmToolchain(21) }

dependencies {
    implementation(project(":oberflaeche"))
    implementation("org.jetbrains.compose.desktop:desktop-jvm-linux-x64:1.12.2")
    implementation("com.google.zxing:core:3.6.0")   // zeichnet den Koppelcode, Apache-Lizenz
    testImplementation(kotlin("test"))
}

compose.desktop {
    application {
        mainClass = "de.gu471.yashelf.desktop.MainKt"
        jvmArgs += listOf("--add-opens", "java.desktop/sun.awt.X11=ALL-UNNAMED")   // eigene Fensterklasse, siehe Main.kt
    }
}

// Programm + Bibliotheken in einen Ordner, aufgerufen von „../bau freigeben“
tasks.register<Sync>("freigabe") {
    from(tasks.named("jar"))
    from(sourceSets["main"].runtimeClasspath.filter { it.isFile })
    into(providers.gradleProperty("ziel").orElse("freigabe-ziel-fehlt"))
}

// Hilfsaufrufe ohne Fenster: ../bau :desktop:werkzeug -Pangaben="--bild|/pfad"
tasks.register<JavaExec>("werkzeug") {
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set("de.gu471.yashelf.desktop.MainKt")
    args((providers.gradleProperty("angaben").orNull ?: "--bild|/tmp").split("|"))
}
