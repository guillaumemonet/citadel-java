// Citadel in Java: src/main is the game, with nothing that belongs to a computer (shared with
// android/); src/desktop is the start-up, the window and the sound output on a PC.

plugins {
    application
}

group = "fr.eloane.citadel"
version = (findProperty("releaseVersion") as String?) ?: "1.3.0"

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(21))
    }
}

sourceSets {
    main {
        java.srcDir("src/desktop/java")
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
}

repositories {
    mavenCentral()
}

val kit = "1.0.0"

dependencies {
    // the studio's kit (ports/amiga-port-kit): start-up screen, disks, window, renderings, gamepads, sound
    implementation("fr.eloane.kit:kit-launcher-desktop:$kit")
    implementation("fr.eloane.kit:kit-display-desktop:$kit")
    implementation("fr.eloane.kit:kit-adf:$kit")
    implementation("fr.eloane.kit:kit-amiga:$kit")
    implementation("fr.eloane.kit:kit-data:$kit")
    implementation("fr.eloane.kit:kit-audio:$kit")
    implementation("fr.eloane.kit:kit-audio-desktop:$kit")

    testImplementation(platform("org.junit:junit-bom:5.13.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    // AdfBuilder: synthetic disks for the tests, without the game's
    testImplementation(testFixtures("fr.eloane.kit:kit-adf:$kit"))
}

// config_adf.json, at the root of the repository, describes the disks for the launcher
tasks.processResources {
    from("config_adf.json")
}

// The five original disks: ../adf, ~/.amiga-ports/citadel/adf, or -Padf=<folder>
val disks: File = file((findProperty("adf") as String?) ?: "../adf")

application {
    mainClass.set("fr.eloane.citadel.game.Main")
}

tasks.test {
    useJUnitPlatform()
    // the tests that read the disks are skipped when they are missing
    systemProperty("citadel.adf", disks.absolutePath)
}

tasks.withType<JavaExec>().configureEach {
    workingDir = projectDir
    // the kit's own switches, such as -Dkit.screenshot=f.png -Dkit.screenshot.after=300
    System.getProperties().stringPropertyNames().filter { it.startsWith("kit.") }
        .forEach { systemProperty(it, System.getProperty(it)) }
    systemProperty("citadel.adf", disks.absolutePath)
    // ./gradlew run -Ppace=20  to try a different game speed
    (findProperty("pace") as String?)?.let { systemProperty("citadel.pace", it) }
}

// ./gradlew shot  renders one frame to build/shots/<level or screen>.png and exits:
// -Plevel=LEVEL03C, -Pscreen=title|hangar|slots|credits|map|endlevel|dead|gameover|victory|epilogue,
// -Pat=x,y,angle, -Pcheat=HOTKISS, -Pframe=N (the 20th by default)
tasks.register<JavaExec>("shot") {
    group = "application"
    description = "Renders one frame of a level or a screen to build/shots, then exits."
    mainClass.set("fr.eloane.citadel.game.Main")
    classpath = sourceSets["main"].runtimeClasspath
    val level = (findProperty("level") as String?) ?: "LEVEL01A"
    val name = (findProperty("screen") as String?) ?: level
    systemProperty("kit.screenshot", file("build/shots/$name.png").absolutePath)
    systemProperty("kit.screenshot.after", (findProperty("frame") as String?) ?: "20")
    doFirst { file("build/shots").mkdirs() }
    listOf("screen", "walk", "cam", "at", "cheat", "hurt").forEach { p ->
        (findProperty(p) as String?)?.let { systemProperty("citadel.$p", it) }
    }
    if (findProperty("screen") == null) {
        args(level)
    }
}

// ---------------------------------------------------------------- packaging
//
// ./gradlew appImage     a folder holding the game and the Java it needs (jpackage)
// ./gradlew packageApp   that folder archived for a release, in build/distributions
//
// The package holds no game data: on start-up the kit's launcher looks for the disks and offers to
// import them (config_adf.json).

val isWindows = System.getProperty("os.name").lowercase().contains("windows")
val appName = "citadel-java"
val appDir = layout.buildDirectory.dir("jpackage")

tasks.register<Exec>("appImage") {
    group = "distribution"
    description = "Builds a folder holding the game and the Java it needs, with jpackage."
    dependsOn("installDist")
    val jpackage = javaToolchains.launcherFor { languageVersion.set(JavaLanguageVersion.of(21)) }
        .get().metadata.installationPath.file(if (isWindows) "bin/jpackage.exe" else "bin/jpackage").asFile
    val lib = layout.buildDirectory.dir("install/${project.name}/lib").get().asFile
    inputs.dir(lib)
    outputs.dir(appDir)
    doFirst { delete(appDir) }
    commandLine(
        jpackage, "--type", "app-image", "--name", appName,
        "--app-version", version.toString().replace(Regex("[^0-9.]"), ""),
        "--description", "Citadel, the 1995 Amiga game, rewritten in Java", "--vendor", "Eloane Studio",
        "--input", lib, "--main-jar", tasks.named<Jar>("jar").get().archiveFileName.get(),
        "--main-class", "fr.eloane.citadel.game.Main", "--java-options", "-Xmx1g",
        // java.desktop: the launcher's Swing screen; jdk.unsupported: what LWJGL wants
        "--add-modules", "java.base,java.desktop,java.logging,java.management,jdk.unsupported,jdk.crypto.ec",
        "--dest", appDir.get().asFile
    )
}

tasks.register<Zip>("packageApp") {
    group = "distribution"
    description = "Archives the folder made by appImage, for a release."
    dependsOn("appImage")
    from(appDir) { include("$appName/**") }
    from(projectDir) { include("README*.md", "LICENSE"); into(appName) }
    exclude("**/*.adf", "**/*.adz", "**/*.ipf", "**/Savegame.DAT")
    archiveFileName.set("$appName-$version-${if (isWindows) "windows" else "linux"}.zip")
    destinationDirectory.set(layout.buildDirectory.dir("distributions"))
}
