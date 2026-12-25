package io.github.orioneee.gradle

import org.gradle.api.DefaultTask
import org.gradle.api.file.Directory
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.Provider
import org.gradle.api.provider.SetProperty
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.process.CommandLineArgumentProvider
import org.gradle.work.DisableCachingByDefault

private const val AGENT = "axer-agent.jar"
private const val CONFIG = "axer_modules.txt"

@DisableCachingByDefault(because = "Module paths are absolute")
abstract class AxerAgentTask : DefaultTask() {
    @get:Input
    abstract val appModule: Property<String>

    @get:Input
    abstract val features: SetProperty<Feature>

    @get:Input
    abstract val servers: Property<ServersConfig>

    @get:Input
    abstract val modules: MapProperty<String, String>

    @get:OutputDirectory
    abstract val output: DirectoryProperty

    @TaskAction
    fun prepare() {
        val directory = output.get()
        directory.file(AGENT).asFile.outputStream().use { file ->
            AxerAgentTask::class.java.getResourceAsStream("/$AGENT")!!.use { it.copyTo(file) }
        }
        val lines = modules.get().map { (path, module) -> "$path\t$module" }
        directory.file(CONFIG).asFile
            .writeText((listOf("${appModule.get()}\t${features.get().joinToString(",")}\t${servers.get().encode()}") + lines).joinToString("\n"))
    }
}

internal class AxerAgentArguments(
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    val directory: Provider<Directory>,
) : CommandLineArgumentProvider {
    override fun asArguments(): List<String> {
        val agent = directory.get()
        return listOf("-javaagent:${agent.file(AGENT).asFile}=${agent.file(CONFIG).asFile}")
    }
}
