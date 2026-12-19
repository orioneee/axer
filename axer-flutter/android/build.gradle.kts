group = "io.github.orioneee.axer_flutter"
version = "1.0"

// The plugin and the Axer release it uses have the same version.
val axerVersion = file("../pubspec.yaml").readLines().first { it.startsWith("version:") }.substringAfter(":").trim()

buildscript {
    repositories {
        google()
        mavenCentral()
    }
    dependencies {
        classpath("com.android.tools.build:gradle:9.3.1")
    }
}

allprojects {
    repositories {
        google()
        mavenCentral()
    }
}

plugins {
    id("com.android.library")
}

// Java, not Kotlin: Kotlin sources here would be compiled with the app's Kotlin version, and an older one
// can't read Axer's classes.
android {
    namespace = "io.github.orioneee.axer_flutter"
    compileSdk { version = release(37) { minorApiLevel = 2 } }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    defaultConfig {
        minSdk = 24
    }
}

dependencies {
    // Only src/debug uses it: profile and release builds have no Axer in them.
    debugImplementation("io.github.orioneee:axer:$axerVersion")
}
