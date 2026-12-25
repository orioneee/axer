import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.multiplatform)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.compose)
    alias(libs.plugins.android.application)
    id("io.github.orioneee.axer")
}

kotlin {
    jvmToolchain(21)

    androidTarget()
    jvm()

    sourceSets {
        commonMain.dependencies {
            implementation(project(":sample:sample-core"))
        }
        androidMain.dependencies {
            implementation(project(":axer-mapbox"))
        }
        jvmMain.dependencies {
            implementation(compose.desktop.currentOs)
            implementation(libs.kotlinx.coroutines.swing)
        }
    }
}

android {
    namespace = "sample.plugin"
    compileSdk {
        version = release(libs.versions.compileSdk.get().toInt()) {
            minorApiLevel = libs.versions.compileSdkMinor.get().toInt()
        }
    }

    defaultConfig {
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.compileSdk.get().toInt()

        applicationId = "sample.app.plugin"
        versionCode = 1
        versionName = "1.0.0"
    }
    buildTypes {
        debug {
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            isMinifyEnabled = false
            isDebuggable = false
        }
    }
}

compose.desktop {
    application {
        mainClass = "MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            packageName = "Axer Sample Plugin"
            packageVersion = "1.0.0"
        }
    }
}

axer {
    buildTypes = setOf("debug")

    okHttp = true
    ktor = true
    cronet = true

    errorHandler = true

    room = true
    dataStore = true
    preferences = true
    encryptedPreferences = false

    accessToken = ""
    server {
        enabled = true
        port = 53214
        readOnly = false
        sendInfoMessages = true
    }
    mcp {
        enabled = true
        port = 53215
        readOnly = false
        sendInfoMessages = true
    }
}
