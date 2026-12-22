import com.codingfeline.buildkonfig.compiler.FieldSpec
import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import java.util.Properties

plugins {
    alias(libs.plugins.multiplatform)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.compose)
    alias(libs.plugins.android.application)

    alias(libs.plugins.ksp)
    alias(libs.plugins.room)

    id("com.codingfeline.buildkonfig") version "0.24.1"

    // Only the ShadowJar task type is used; Shadow 9 refuses to be applied next to AGP.
    id("com.gradleup.shadow") version "9.6.1" apply false
}

val noOpJarTask = project(":axer-no-op").tasks.named<Jar>("jvmJar")
val dataStoreNoOpJarTask = project(":axer-datastore-no-op").tasks.named<Jar>("jvmJar")
val sqlDelightNoOpJarTask = project(":axer-sqldelight-no-op").tasks.named<Jar>("jvmJar")

val relocatedNoOpJar = tasks.register<com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar>("relocateNoOpJar") {
    archiveClassifier.set("no-op-relocated")
    from(noOpJarTask.map { zipTree(it.archiveFile) })
    from(dataStoreNoOpJarTask.map { zipTree(it.archiveFile) })
    from(sqlDelightNoOpJarTask.map { zipTree(it.archiveFile) })
    relocate("io.github.orioneee", "io.github.orioneee_no_op")
}

kotlin {
    jvmToolchain(21)

    androidTarget()
    jvm()
    listOf(
        iosArm64(),
        iosSimulatorArm64()
    ).forEach {
        it.binaries.framework {
            baseName = "ComposeApp"
            isStatic = true
            export(project(":axer-mapbox"))
        }
    }

    sourceSets {
        commonMain.dependencies {
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(compose.material3)
            implementation(compose.materialIconsExtended)
            implementation(libs.kotlinx.datetime)
            implementation(libs.ktor.client.core)
            implementation(libs.ktor.client.content.negotiation)
            implementation(libs.ktor.client.serialization)
            implementation(libs.ktor.serialization.json)
            implementation(libs.ktor.client.logging)

            implementation(libs.koin.core)
            implementation(libs.koin.compose)
            implementation(libs.koin.core)
            implementation(libs.koin.compose)
            implementation(libs.koin.compose.viewmodel)

            implementation(libs.androidx.room.runtime)
            implementation(libs.sqlite.bundled)
            implementation(libs.napier)

            implementation(libs.coil.compose)
            implementation(libs.coil.network.ktor3)

            implementation(project(":axer"))
            implementation(project(":axer-datastore"))
            implementation(project(":axer-sqldelight"))

        }

        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation("io.github.classgraph:classgraph:4.8.184")
            implementation(kotlin("reflect"))
            implementation(project(":axer"))
            implementation(files(relocatedNoOpJar.get().archiveFile))
        }

       val  androidUnitTest by getting {
           dependsOn(commonTest.get())
            dependencies {
                implementation(kotlin("test"))
                implementation("io.github.classgraph:classgraph:4.8.184")
                implementation(kotlin("reflect"))
                implementation(project(":axer"))
                implementation(files(relocatedNoOpJar.get().archiveFile))
            }
        }


        val androidAndJvm by creating {
            dependsOn(commonMain.get())
            dependencies {
                implementation(libs.ktor.client.okhttp)
            }
        }

        val androidMain by getting {
            dependsOn(androidAndJvm)
            dependencies {
                implementation(libs.androidx.activityCompose)
                implementation(libs.kotlinx.coroutines.android)

                implementation(libs.accompanist.permissions)
                implementation(libs.koin.android)
                implementation("com.github.chuckerteam.chucker:library:4.4.0")
                implementation(project(":axer-mapbox"))
                implementation(libs.mapbox.maps)

            }
        }

        val jvmMain by getting {
            dependsOn(androidAndJvm)
            dependencies {
                implementation(compose.desktop.currentOs)
                implementation(libs.kotlinx.coroutines.swing)
            }
        }

        val iosMain by creating {
            dependsOn(commonMain.get())
            dependencies {
                implementation(libs.ktor.client.darwin)
                api(project(":axer-mapbox"))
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

android {
    namespace = "sample.app"
    compileSdk {
        version = release(libs.versions.compileSdk.get().toInt()) {
            minorApiLevel = libs.versions.compileSdkMinor.get().toInt()
        }
    }

    defaultConfig {
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.compileSdk.get().toInt()

        applicationId = "sample.app.androidApp"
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

compose.desktop {
    application {
        mainClass = "MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            packageName = "sample"
            packageVersion = "1.0.0"
        }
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
