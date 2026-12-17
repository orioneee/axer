import com.codingfeline.buildkonfig.compiler.FieldSpec
import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl

/*
 * The browser debugger: Axer's UI compiled for the browser, published to GitHub Pages under
 * web/<axerVersion>/ and opened through the page each device serves (see WebUiModule.kt).
 *
 * Room has no web target, so :axer cannot have one. axer's commonMain is kept free of the
 * database (that lives in nonWebMain), and this module compiles a copy of it, with inert
 * androidx.room annotations and the web actuals from src/.
 */

plugins {
    alias(libs.plugins.multiplatform)
    alias(libs.plugins.kotlinx.serialization)
    alias(libs.plugins.compose)
    alias(libs.plugins.compose.compiler)
    id("com.codingfeline.buildkonfig") version "0.24.1"
}

val axerVersion: String by project
version = axerVersion

val axerCommonMain = rootProject.layout.projectDirectory.dir("axer/src/commonMain")

val syncAxerCommonSources by tasks.registering(Sync::class) {
    from(axerCommonMain.dir("kotlin"))
    into(layout.buildDirectory.dir("generated/axerCommonMain/kotlin"))
}

kotlin {
    compilerOptions {
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }

    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        outputModuleName = "axer-web"
        browser {
            commonWebpackConfig {
                outputFileName = "axer-web.js"
            }
            testTask { enabled = false }
        }
        binaries.executable()
    }

    sourceSets {
        commonMain {
            kotlin.srcDir(syncAxerCommonSources)
            // Keep in step with axer's commonMain dependencies (minus Room).
            dependencies {
                implementation(libs.material3)
                implementation(libs.material3.navigation)
                implementation(compose.materialIconsExtended)
                implementation(compose.components.resources)

                implementation(libs.kotlinx.coroutines.core)
                implementation(libs.kotlinx.serialization.json)
                implementation(libs.kotlinx.datetime)

                implementation(libs.ktor.client.core)
                implementation(libs.ktor.client.serialization)
                implementation(libs.ktor.serialization.json)
                implementation(libs.ktor.client.logging)
                implementation(libs.ktor.client.content.negotiation)

                implementation(libs.koin.core)
                implementation(libs.koin.compose)
                implementation(libs.koin.compose.viewmodel)

                implementation(libs.navigation.compose)
                implementation(libs.androidx.lifecycle.viewmodel)
                implementation(libs.androidx.lifecycle.runtime.compose)

                implementation(libs.coil.compose)
                implementation(libs.napier)
                implementation(libs.multiplatform.settings)
                implementation(libs.compottie)
            }
        }
        wasmJsMain.dependencies {
            implementation(libs.ktor.client.js)
            implementation(libs.multiplatform.settings.make.observable)
        }
    }
}

compose.resources {
    // axer's resources, under axer's Res class name: the copied sources refer to it.
    packageOfResClass = "io.github.orioneee.axer.generated.resources"
    customDirectory(
        sourceSetName = "commonMain",
        directoryProvider = provider { axerCommonMain.dir("composeResources") }
    )
}

buildkonfig {
    packageName = "io.github.orioneee.axer.generated.configs"
    defaultConfigs {
        buildConfigField(FieldSpec.Type.STRING, "VERSION_NAME", axerVersion)
    }
}
