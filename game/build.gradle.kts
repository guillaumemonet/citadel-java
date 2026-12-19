plugins {
    application
}

val adfDir = rootProject.extra["adfDir"] as File

dependencies {
    implementation(project(":core"))
    // the studio's shared library (ports/amiga-port-kit): the window (OpenGL paced at 50 Hz,
    // renderings, full screen, gamepads, mouse) and its 3D mode (GlGame)
    implementation("fr.eloane.kit:kit-display-desktop:0.7.0")
    // the start-up screen: studio logo, finding, importing or downloading the disks
    implementation("fr.eloane.kit:kit-launcher-desktop:0.7.0")
}

// config_adf.json, at the root of the repository, describes the disks for the launcher
tasks.named<ProcessResources>("processResources") {
    from(rootProject.file("config_adf.json"))
}

application {
    mainClass.set("citadel.game.Main")
}

tasks.withType<JavaExec>().configureEach {
    // the kit's own switches, such as -Dkit.screenshot=f.png -Dkit.screenshot.after=300
    System.getProperties().stringPropertyNames().filter { it.startsWith("kit.") }
        .forEach { systemProperty(it, System.getProperty(it)) }
    // the original floppy images, which everything is read from, and where to save
    systemProperty("citadel.adf", adfDir.absolutePath)
    systemProperty("citadel.save", rootProject.file("build/Savegame.DAT").absolutePath)
    // ./gradlew :game:run -Ppace=20  to try a different game speed
    (project.findProperty("pace") as String?)?.let { systemProperty("citadel.pace", it) }
}

// ./gradlew :game:shot  renders one frame of a level to build/shots/<level>.png and exits;
// -Pframe=N takes it later (the default is the 20th), -Pscreen=gameover and the like shoot a
// server screen instead.
tasks.register<JavaExec>("shot") {
    group = "citadel"
    description = "Renders a screenshot of a level for verification."
    mainClass.set("citadel.game.Main")
    classpath = sourceSets["main"].runtimeClasspath
    val level = (project.findProperty("level") as String?) ?: "LEVEL01A"
    val name = (project.findProperty("screen") as String?) ?: level
    systemProperty("kit.screenshot", rootProject.file("build/shots/$name.png").absolutePath)
    systemProperty("kit.screenshot.after", (project.findProperty("frame") as String?) ?: "20")
    doFirst { rootProject.file("build/shots").mkdirs() }
    (project.findProperty("screen") as String?)?.let { systemProperty("citadel.screen", it) }
    (project.findProperty("walk") as String?)?.let { systemProperty("citadel.walk", it) }
    (project.findProperty("cam") as String?)?.let { systemProperty("citadel.cam", it) }
    (project.findProperty("at") as String?)?.let { systemProperty("citadel.at", it) }
    (project.findProperty("cheat") as String?)?.let { systemProperty("citadel.cheat", it) }
    (project.findProperty("hurt") as String?)?.let { systemProperty("citadel.hurt", it) }
    (project.findProperty("pace") as String?)?.let { systemProperty("citadel.pace", it) }
    if (project.findProperty("screen") == null) {
        args(level)
    }
}

// ---------------------------------------------------------------- packaging
//
// ./gradlew :game:jpackage            a self-contained folder under build/jpackage/Citadel
// ./gradlew :game:jpackage -Ptype=msi an installer, which needs the WiX toolset on Windows
// ./gradlew :game:packageZip         the folder, zipped for a release: build/distributions
//
// The package holds no game data. On start-up the studio's launcher looks for the five .adf disk
// images and offers to download or import them (see citadel.game.Disks and config_adf.json).

val appName = "Citadel"

/** The LWJGL native classifier for the machine this is built on. */
val nativeTag: String = run {
    val os = org.gradle.internal.os.OperatingSystem.current()
    val arm = System.getProperty("os.arch").lowercase().let { it == "aarch64" || it.startsWith("arm") }
    when {
        os.isWindows -> "natives-windows"
        os.isMacOsX -> if (arm) "natives-macos-arm64" else "natives-macos"
        else -> if (arm) "natives-linux-arm64" else "natives-linux"
    }
}

val stageDir = layout.buildDirectory.dir("jpackage/input")
val outDir = layout.buildDirectory.dir("jpackage")

/** The jars, laid out the way jpackage wants them. */
val packageInput by tasks.registering(Sync::class) {
    group = "citadel"
    description = "Stages everything jpackage needs into build/jpackage/input."
    into(stageDir)
    from(tasks.named("jar"))
    // a package is for one platform: only its LWJGL natives
    from(configurations.runtimeClasspath) {
        exclude { it.name.contains("-natives-") && !it.name.endsWith("-$nativeTag.jar") }
    }
}

tasks.register<Exec>("jpackage") {
    group = "citadel"
    description = "Builds a self-contained application with jpackage."
    dependsOn(packageInput)

    val toolchain = javaToolchains.launcherFor {
        languageVersion.set(JavaLanguageVersion.of(21))
    }
    val type = (project.findProperty("type") as String?) ?: "app-image"

    doFirst {
        val home = toolchain.get().metadata.installationPath.asFile
        val exe = listOf("bin/jpackage.exe", "bin/jpackage")
            .map { File(home, it) }
            .firstOrNull { it.isFile }
            ?: throw GradleException("no jpackage in $home; a JDK 14 or later is needed")

        val out = outDir.get().asFile
        File(out, appName).deleteRecursively()

        val options = mutableListOf(
            exe.absolutePath,
            "--type", type,
            "--name", appName,
            "--app-version", project.version.toString(),
            "--vendor", "Eloane Studio",
            "--description", "Citadel, the 1995 Amiga game, ported to Java and OpenGL",
            "--input", stageDir.get().asFile.absolutePath,
            "--dest", out.absolutePath,
            "--main-jar", tasks.named<Jar>("jar").get().archiveFileName.get(),
            "--main-class", "citadel.game.Main",
            "--java-options", "-Xmx1g",
            // without this jlink keeps the whole JDK, which is a hundred megabytes of nothing.
            // java.desktop is ImageIO, AWT and the first-start dialogs, jdk.unsupported is the
            // sun.misc.Unsafe LWJGL wants, jdk.crypto.ec the TLS the disk download needs
            "--add-modules",
            "java.base,java.desktop,java.logging,java.management,jdk.unsupported,jdk.crypto.ec",
        )
        if (org.gradle.internal.os.OperatingSystem.current().isMacOsX) {
            // LWJGL wants the main thread on macOS
            options += listOf("--java-options", "-XstartOnFirstThread")
        }
        if (type != "app-image") {
            options += listOf("--win-shortcut", "--win-menu", "--win-dir-chooser")
        }
        commandLine(options)
        logger.lifecycle("jpackage --type $type -> ${out.absolutePath}")
    }
}

/** The release archive: the self-contained folder, and never any disk image. */
tasks.register<Zip>("packageZip") {
    group = "citadel"
    description = "Zips the self-contained application for a release."
    dependsOn("jpackage")
    from(outDir) { include("$appName/**") }
    exclude("**/*.adf", "**/*.adz", "**/Savegame.DAT")
    destinationDirectory.set(layout.buildDirectory.dir("distributions"))
    val os = nativeTag.removePrefix("natives-").substringBefore('-')
    archiveFileName.set("$appName-${project.version}-$os-x64.zip")
}
