// Android version: the game of ../src/main/java, with its own screen, sound and touch controls.
//   ../gradlew -p android assembleDebug      (Android SDK: ANDROID_HOME or android/local.properties)

pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "citadel-android"

// The studio's shared library for the ports (ports/amiga-port-kit), built along with the game.
includeBuild("../../../amiga-port-kit")
