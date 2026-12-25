import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.multiplatform)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.compose)
    alias(libs.plugins.android.application)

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
            export(project(":sample:sample-core"))
        }
    }

    sourceSets {
        commonMain.dependencies {
            api(project(":sample:sample-core"))
        }

        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation("io.github.classgraph:classgraph:4.8.201")
            implementation(kotlin("reflect"))
            implementation(project(":axer"))
            implementation(files(relocatedNoOpJar.get().archiveFile))
        }

       val  androidUnitTest by getting {
           dependsOn(commonTest.get())
            dependencies {
                implementation(kotlin("test"))
                implementation("io.github.classgraph:classgraph:4.8.201")
                implementation(kotlin("reflect"))
                implementation(project(":axer"))
                implementation(files(relocatedNoOpJar.get().archiveFile))
            }
        }


        val androidAndJvm by creating {
            dependsOn(commonMain.get())
        }

        val androidMain by getting {
            dependsOn(androidAndJvm)
            dependencies {
                implementation(project(":axer-mapbox"))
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
                api(project(":axer-mapbox"))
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
    namespace = "sample.lib"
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


compose.desktop {
    application {
        mainClass = "MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            packageName = "Axer Sample Lib"
            packageVersion = "1.0.0"
        }
    }
}
