import org.jetbrains.kotlin.gradle.plugin.mpp.apple.XCFramework

// The Kotlin half of the Swift package (see Package.swift in the repository root): AxerCore.xcframework,
// a small Objective-C API over :axer. The Swift half, which apps import as `Axer`, is in axer-ios/swift.
plugins {
    alias(libs.plugins.multiplatform)
    alias(libs.plugins.compose)
    alias(libs.plugins.compose.compiler)
}

val axerVersion: String by project
version = axerVersion

kotlin {
    jvmToolchain(21)

    val xcframework = XCFramework("AxerCore")
    listOf(iosArm64(), iosSimulatorArm64()).forEach { target ->
        target.binaries.framework {
            baseName = "AxerCore"
            binaryOption("bundleId", "io.github.orioneee.AxerCore")
            binaryOption("bundleShortVersionString", axerVersion.substringBefore('-'))
            // The framework carries its own SQLite, libpng, libjpeg and more. If it exported them, the app
            // would link to these copies and not to the system ones. Only a dynamic framework can hide them.
            isStatic = false
            for (kind in listOf("CLASS", "METACLASS")) {
                linkerOpts("-exported_symbol", "_OBJC_${kind}_\$_AxerCore*")
            }
            xcframework.add(this)
        }
    }

    sourceSets {
        val iosMain by creating {
            dependsOn(commonMain.get())
            dependencies {
                // Not exported: Swift sees only what AxerBridge declares.
                implementation(project(":axer"))
                implementation(libs.kotlinx.coroutines.core)
                implementation(libs.napier)
            }
        }
        val iosArm64Main by getting { dependsOn(iosMain) }
        val iosSimulatorArm64Main by getting { dependsOn(iosMain) }
    }
}

// Each of these links needs most of the Gradle daemon's memory: together they spend it on garbage collection.
tasks.matching { it.name == "linkReleaseFrameworkIosSimulatorArm64" }.configureEach {
    mustRunAfter("linkReleaseFrameworkIosArm64")
}

/** What Package.swift points at: the release framework, zipped. Its checksum goes into Package.swift. */
val zipXCFramework by tasks.registering(Zip::class) {
    dependsOn("assembleAxerCoreReleaseXCFramework")
    from(layout.buildDirectory.dir("XCFrameworks/release"))
    include("AxerCore.xcframework/**")
    archiveFileName = "AxerCore.xcframework.zip"
    destinationDirectory = layout.buildDirectory.dir("spm")
    isPreserveFileTimestamps = false
    isReproducibleFileOrder = true
}
