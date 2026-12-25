package io.github.orioneee.gradle

import com.android.build.api.instrumentation.FramesComputationMode
import com.android.build.api.instrumentation.InstrumentationScope
import com.android.build.api.variant.ApplicationAndroidComponentsExtension
import com.android.build.api.variant.ApplicationVariant
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.artifacts.component.ComponentIdentifier
import org.gradle.api.artifacts.component.ModuleComponentIdentifier
import org.gradle.api.artifacts.component.ProjectComponentIdentifier
import org.gradle.api.artifacts.result.ResolvedArtifactResult
import org.gradle.api.artifacts.type.ArtifactTypeDefinition
import org.gradle.api.provider.Provider
import org.gradle.api.tasks.JavaExec
import org.gradle.kotlin.dsl.create
import org.gradle.kotlin.dsl.getByType
import org.gradle.kotlin.dsl.named
import org.gradle.kotlin.dsl.register
import org.gradle.kotlin.dsl.withType
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.targets.jvm.KotlinJvmTarget

private const val AGENT_TASK = "prepareAxerAgent"

class AxerGradlePlugin : Plugin<Project> {
    override fun apply(project: Project) {
        val extension = project.extensions.create<AxerExtension>("axer").apply {
            buildTypes.convention(setOf("debug"))
            okHttp.convention(true)
            ktor.convention(true)
            cronet.convention(true)
            errorHandler.convention(true)
            room.convention(true)
            preferences.convention(true)
            encryptedPreferences.convention(false)
            dataStore.convention(true)
            accessToken.convention("")
            server.setDefaults(port = 53214)
            mcp.setDefaults(port = 53215)
        }
        project.pluginManager.withPlugin("com.android.application") {
            project.extensions.getByType<ApplicationAndroidComponentsExtension>().onVariants { variant ->
                if (variant.buildType in extension.buildTypes.get()) project.instrument(variant, extension)
            }
        }
        project.pluginManager.withPlugin("org.jetbrains.kotlin.jvm") {
            project.instrumentRuns("runtimeClasspath", extension)
        }
        project.pluginManager.withPlugin("org.jetbrains.kotlin.multiplatform") {
            project.extensions.getByType<KotlinMultiplatformExtension>().targets.withType<KotlinJvmTarget>().all {
                project.instrumentRuns("${name}RuntimeClasspath", extension)
            }
        }
    }

    private fun Project.instrumentRuns(classpath: String, extension: AxerExtension) {
        val dependencies = configurations.named(classpath).map { it.incoming.artifacts }
        val isRegistered = AGENT_TASK in tasks.names
        val agent = if (isRegistered) tasks.named<AxerAgentTask>(AGENT_TASK) else tasks.register<AxerAgentTask>(AGENT_TASK)
        agent.configure { modules.putAll(dependencies.flatMap { it.resolvedArtifacts }.map { it.byPath() }) }
        if (isRegistered) return
        agent.configure {
            appModule.set(project.path)
            features.set(extension.features(Feature.Cronet, Feature.RoomBuilder, Feature.EncryptedPreferences))
            servers.set(extension.servers())
            output.set(layout.buildDirectory.dir("axer/agent"))
        }
        tasks.withType<JavaExec>().configureEach {
            if (name != "runRelease") jvmArgumentProviders.add(AxerAgentArguments(agent.flatMap { it.output }))
        }
    }

    private fun Project.instrument(variant: ApplicationVariant, extension: AxerExtension) {
        val dependencies = variant.runtimeConfiguration.incoming.resolutionResult
        val hasMapbox = provider { dependencies.allComponents.any { it.id.isAxer("axer-mapbox") } }
        val hasDataStore = provider { dependencies.allComponents.any { it.id.isAxer("axer-datastore") } }
        variant.instrumentation.transformClassesWith(AxerClassVisitorFactory::class.java, InstrumentationScope.ALL) {
            it.features.set(extension.features(Feature.Preferences, Feature.DataStore))
            it.servers.set(extension.servers())
            it.features.addAll(hasMapbox.map { found -> if (found) setOf(Feature.Mapbox) else emptySet() })
            it.features.addAll(extension.dataStore.zip(hasDataStore) { enabled, found ->
                if (enabled && found) setOf(Feature.DataStore) else emptySet()
            })
        }
        variant.instrumentation.setAsmFramesComputationMode(FramesComputationMode.COPY_FRAMES)

        val classes = variant.runtimeConfiguration.incoming.artifactView {
            attributes.attribute(ArtifactTypeDefinition.ARTIFACT_TYPE_ATTRIBUTE, "android-classes-jar")
        }.artifacts
        val name = variant.name.replaceFirstChar { it.uppercase() }
        val clients = tasks.register<AxerClientsTask>("generate${name}AxerClients") {
            appModule.set(project.path)
            jars.from(classes.artifactFiles)
            modules.set(classes.resolvedArtifacts.map { it.byPath() })
        }
        variant.sources.assets?.addGeneratedSourceDirectory(clients, AxerClientsTask::output)
    }
}

private fun Set<ResolvedArtifactResult>.byPath() =
    associate { it.file.path to it.id.componentIdentifier.label() }

private fun AxerServerOptions.setDefaults(port: Int) {
    enabled.convention(false)
    this.port.convention(port)
    readOnly.convention(false)
    sendInfoMessages.convention(true)
}

private fun AxerExtension.servers(): Provider<ServersConfig> =
    accessToken.map { ServersConfig(it.trim(), server.config(), mcp.config()) }

private fun AxerServerOptions.config() = ServerConfig(enabled.get(), port.get(), readOnly.get(), sendInfoMessages.get())

private fun AxerExtension.features(vararg except: Feature): Provider<Set<Feature>> {
    val switches = listOf(
        Feature.OkHttp to okHttp,
        Feature.Ktor to ktor,
        Feature.Cronet to cronet,
        Feature.Room to room,
        Feature.RoomBuilder to room,
        Feature.DataStore to dataStore,
        Feature.Preferences to preferences,
        Feature.EncryptedPreferences to encryptedPreferences,
        Feature.ErrorHandler to errorHandler,
    ).filter { it.first !in except }
    return switches.fold(okHttp.map { emptySet<Feature>() }) { features, (feature, switch) ->
        features.zip(switch) { all, enabled -> if (enabled) all + feature else all }
    }
}

private fun ComponentIdentifier.isAxer(name: String) = when (this) {
    is ProjectComponentIdentifier -> projectName == name
    is ModuleComponentIdentifier -> group == "io.github.orioneee" && module.removeSuffix("-android") == name
    else -> false
}

private fun ComponentIdentifier.label() = when (this) {
    is ProjectComponentIdentifier -> projectPath
    is ModuleComponentIdentifier -> "$group:$module"
    else -> displayName
}
