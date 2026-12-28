// Android version: the game of ../src/main/java, with its own screen, sound and touch controls.
//   ./gradlew -p android assembleDebug      (Android SDK: ANDROID_HOME or android/local.properties)
//   ./gradlew -p android assembleRelease    (signed when android/keystore.properties exists)
//
// The APK holds no game data: the kit's launcher finds the player's five disks on the phone.

import java.util.Properties

plugins {
    id("com.android.application") version "9.5.3"
}

val signing = Properties()
val signingFile = file("keystore.properties")
if (signingFile.exists()) signingFile.inputStream().use { signing.load(it) }

android {
    namespace = "fr.eloane.citadel.android"
    compileSdk = 36

    defaultConfig {
        applicationId = "fr.eloane.port.citadel"
        minSdk = 26          // java.nio.file, used by the kit to read the disks
        targetSdk = 36
        versionCode = 130
        versionName = "1.3.0"
    }

    // the game shared by every platform
    sourceSets {
        getByName("main") {
            java.directories.add("../src/main/java")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
        isCoreLibraryDesugaringEnabled = true
    }

    signingConfigs {
        if (signingFile.exists()) {
            create("release") {
                storeFile = file(signing.getProperty("storeFile"))
                storePassword = signing.getProperty("storePassword")
                keyAlias = signing.getProperty("keyAlias")
                keyPassword = signing.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"   // beside the published version
        }
        release {
            isMinifyEnabled = false
            if (signingFile.exists()) signingConfig = signingConfigs.getByName("release")
        }
    }

    lint {
        fatal.add("NewApi")
        abortOnError = true
    }
}

dependencies {
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs_nio:2.1.5")
    // the studio's kit: launcher (logo, disks, options), game screen (OpenGL ES, renderings, touch
    // pad, gamepads), disks and saves folder, and the sound output, stepped after each step of the game
    implementation("fr.eloane.kit:kit-display-android:1.0.0")
    implementation("fr.eloane.kit:kit-adf:1.0.0")
    implementation("fr.eloane.kit:kit-amiga:1.0.0")
    implementation("fr.eloane.kit:kit-data:1.0.0")
    implementation("fr.eloane.kit:kit-audio:1.0.0")
    implementation("fr.eloane.kit:kit-audio-android:1.0.0")
}

/** Copies config_adf.json (root of the repository) into the assets, where the studio's launcher reads it. */
abstract class PortConfigAsset : DefaultTask() {
    @get:InputFile
    abstract val config: RegularFileProperty

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun copy() {
        val out = outputDir.get().asFile
        out.mkdirs()
        config.get().asFile.copyTo(File(out, "config_adf.json"), overwrite = true)
    }
}

val portConfigAsset = tasks.register<PortConfigAsset>("portConfigAsset") {
    config.set(layout.projectDirectory.file("../config_adf.json"))
}

androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(portConfigAsset, PortConfigAsset::outputDir)
    }
}
