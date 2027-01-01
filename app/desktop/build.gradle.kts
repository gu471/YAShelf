// Linux app (JVM). Start it: ../build :desktop:run
plugins {
    id("org.jetbrains.kotlin.jvm")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.compose")
}

kotlin { jvmToolchain(21) }

dependencies {
    implementation(project(":ui"))
    implementation("org.jetbrains.compose.desktop:desktop-jvm-linux-x64:1.12.2")
    implementation("com.google.zxing:core:3.6.0")   // draws the pairing code, Apache licence
    testImplementation(kotlin("test"))
}

compose.desktop {
    application {
        mainClass = "de.gu471.yashelf.desktop.MainKt"
        jvmArgs += listOf("--add-opens", "java.desktop/sun.awt.X11=ALL-UNNAMED")   // own window class, see Main.kt
    }
}

// Program and libraries into one folder, called by "../build release"
tasks.register<Sync>("bundle") {
    from(tasks.named("jar"))
    from(sourceSets["main"].runtimeClasspath.filter { it.isFile })
    into(providers.gradleProperty("target").orElse("bundle-target-missing"))
}

// Helper calls without a window: ../build :desktop:tool -Parguments="--screenshots|/path"
tasks.register<JavaExec>("tool") {
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set("de.gu471.yashelf.desktop.MainKt")
    args((providers.gradleProperty("arguments").orNull ?: "--screenshots|/tmp").split("|"))
}
