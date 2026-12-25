import com.codingfeline.buildkonfig.compiler.FieldSpec
import java.util.Properties

plugins {
    alias(libs.plugins.multiplatform)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.compose)
    alias(libs.plugins.android.kotlin.multiplatform.library)

    alias(libs.plugins.ksp)
    alias(libs.plugins.room)

    id("com.codingfeline.buildkonfig") version "0.24.1"
}

kotlin {
    jvmToolchain(21)

    android {
        namespace = "sample.core"
        compileSdk {
            version = release(libs.versions.compileSdk.get().toInt()) {
                minorApiLevel = libs.versions.compileSdkMinor.get().toInt()
            }
        }
        minSdk = libs.versions.minSdk.get().toInt()
    }
    jvm()
    iosArm64()
    iosSimulatorArm64()

    sourceSets {
        commonMain.dependencies {
            api(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            api(compose.material3)
            implementation(compose.materialIconsExtended)
            implementation(libs.kotlinx.datetime)
            api(libs.ktor.client.core)
            implementation(libs.ktor.client.content.negotiation)
            implementation(libs.ktor.client.serialization)
            implementation(libs.ktor.serialization.json)
            implementation(libs.ktor.client.logging)

            api(libs.koin.core)
            implementation(libs.koin.compose)
            implementation(libs.koin.compose.viewmodel)

            implementation(libs.androidx.room.runtime)
            api(libs.sqlite.bundled)
            implementation(libs.napier)

            implementation(libs.coil.compose)
            implementation(libs.coil.network.ktor3)

            api(project(":axer"))
            api(project(":axer-datastore"))
            api(project(":axer-sqldelight"))

        }

        val androidAndJvm by creating {
            dependsOn(commonMain.get())
            dependencies {
                api(libs.ktor.client.okhttp)
            }
        }

        androidMain {
            dependsOn(androidAndJvm)
            dependencies {
                api(libs.androidx.activityCompose)
                implementation(libs.kotlinx.coroutines.android)

                implementation(libs.accompanist.permissions)
                api(libs.koin.android)
                implementation("com.github.chuckerteam.chucker:library:4.4.0")
                implementation(libs.mapbox.maps)

            }
        }

        val jvmMain by getting {
            dependsOn(androidAndJvm)
            dependencies {
                implementation(compose.desktop.common)
                implementation(libs.kotlinx.coroutines.swing)
            }
        }

        val iosMain by creating {
            dependsOn(commonMain.get())
            dependencies {
                implementation(libs.ktor.client.darwin)
                implementation(libs.permissions)
                implementation(libs.permissions.notifications)
                implementation(libs.permissions.compose)
            }
        }

        val iosArm64Main by getting {
            dependsOn(iosMain)
        }
        val iosSimulatorArm64Main by getting {
            dependsOn(iosMain)
        }
    }
}


val mapboxToken = rootProject.file("local.properties").let { file ->
    Properties().apply { if (file.exists()) file.inputStream().use(::load) }.getProperty("AxerToken").orEmpty()
}

buildkonfig {
    packageName = "sample.app"
    objectName = "SampleConfig"

    defaultConfigs {
        buildConfigField(FieldSpec.Type.STRING, "MAPBOX_TOKEN", mapboxToken)
    }
}

dependencies {
    add("kspAndroid", libs.androidx.room.compiler)
    add("kspJvm", libs.androidx.room.compiler)
    add("kspIosSimulatorArm64", libs.androidx.room.compiler)
    add("kspIosArm64", libs.androidx.room.compiler)
}

room {
    schemaDirectory("$projectDir/schemas")
}
