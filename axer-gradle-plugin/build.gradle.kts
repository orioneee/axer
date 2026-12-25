import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    `kotlin-dsl`
}

group = "io.github.orioneee"

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions { jvmTarget = JvmTarget.JVM_17 }
}

dependencies {
    implementation(project(":agent"))
    compileOnly("org.jetbrains.kotlin:kotlin-gradle-plugin:${libs.versions.kotlin.get()}")
    compileOnly("com.android.tools.build:gradle-api:${libs.versions.agp.get()}")
}

tasks.processResources {
    from(project(":agent").tasks.named("shadowJar"))
}

gradlePlugin {
    plugins {
        create("axer") {
            id = "io.github.orioneee.axer"
            implementationClass = "io.github.orioneee.gradle.AxerGradlePlugin"
        }
    }
}
