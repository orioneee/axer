package io.github.orioneee.gradle

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Classpath
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault
import java.util.zip.ZipFile

@DisableCachingByDefault(because = "Module paths are absolute")
abstract class AxerClientsTask : DefaultTask() {
    @get:Input
    abstract val appModule: Property<String>

    @get:Input
    abstract val modules: MapProperty<String, String>

    @get:Classpath
    abstract val jars: ConfigurableFileCollection

    @get:OutputDirectory
    abstract val output: DirectoryProperty

    @TaskAction
    fun generate() {
        var hasAxer = false
        val names = modules.get()
        val lines = sortedSetOf<String>()
        for (jar in jars.files.filter { it.isFile }) ZipFile(jar).use { zip ->
            if (zip.getEntry("$HOOKS.class") != null) hasAxer = true
            for (entry in zip.entries()) {
                val name = entry.name.removeSuffix(".class")
                if (name == entry.name || !isAppClass(name.replace('/', '.'))) continue
                val text = zip.getInputStream(entry).use { it.readBytes() }.toString(Charsets.ISO_8859_1)
                if (CLIENTS.any { it in text }) lines += "${name.replace('/', '.')}\t${names[jar.path] ?: jar.name}"
            }
        }
        if (!hasAxer) throw GradleException("Axer plugin: add io.github.orioneee:axer to this build type")
        output.get().file("axer_clients.txt").asFile
            .writeText((listOf("*\t${appModule.get()}") + lines).joinToString("\n"))
    }

    private companion object {
        val CLIENTS = listOf("okhttp3/OkHttpClient", "io/ktor/client/HttpClient", "org/chromium/net/CronetEngine")
    }
}
