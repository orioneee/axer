import com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    kotlin("jvm")
    id("com.gradleup.shadow") version "9.6.1"
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions { jvmTarget = JvmTarget.JVM_17 }
}

val bundled by configurations.creating

dependencies {
    compileOnly(libs.asm)
    bundled(libs.asm)
}

tasks.named<ShadowJar>("shadowJar") {
    archiveFileName = "axer-agent.jar"
    configurations = listOf(bundled)
    relocate("org.objectweb.asm", "io.github.orioneee.gradle.asm")
    exclude("META-INF/versions/**", "module-info.class")
    manifest { attributes("Premain-Class" to "io.github.orioneee.gradle.AxerAgent") }
}
