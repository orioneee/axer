package io.github.orioneee.gradle

import org.objectweb.asm.ClassReader
import org.objectweb.asm.ClassWriter
import java.io.File
import java.lang.instrument.ClassFileTransformer
import java.lang.instrument.Instrumentation
import java.security.ProtectionDomain

object AxerAgent {
    @JvmStatic
    fun premain(config: String, instrumentation: Instrumentation) {
        if (ClassLoader.getSystemResource("$HOOKS.class") == null) {
            println("Axer plugin: io.github.orioneee:axer is not on the classpath, clients are not recorded")
            return
        }
        val lines = File(config).readLines()
        val (app, enabled, servers) = lines.first().split('\t')
        val features = enabled.split(',').filter { it.isNotEmpty() }.map(Feature::valueOf).toMutableSet()
        if (ClassLoader.getSystemResource("$DATASTORE_HOOKS.class") == null) features -= Feature.DataStore
        System.setProperty("axer.app.module", app)
        val modules = lines.drop(1).associate { it.substringBefore('\t') to it.substringAfter('\t') }
        instrumentation.addTransformer(ClientTransformer(app, modules, features))
        if (Feature.ErrorHandler in features) {
            Class.forName(ERROR_HOOKS.replace('/', '.')).getMethod("install").invoke(null)
        }
        val start = Class.forName(SERVER_HOOKS.replace('/', '.')).methods.first { it.name == "start" }
        start.invoke(null, *ServersConfig.decode(servers).values().toTypedArray())
    }
}

private val MARKERS = listOf(
    "okhttp3/", "io/ktor/client/", "androidx/room/RoomDatabase\$Builder", "java/util/prefs/Preferences", "PreferenceDataStoreFactory",
)

private class ClientTransformer(
    private val app: String,
    private val modules: Map<String, String>,
    private val features: Set<Feature>,
) : ClassFileTransformer {
    override fun transform(
        loader: ClassLoader?, name: String?, redefined: Class<*>?, domain: ProtectionDomain?, bytes: ByteArray,
    ): ByteArray? {
        val className = name?.replace('/', '.') ?: return null
        if (loader == null || !isInstrumentable(className)) return null
        return try {
            val text = String(bytes, Charsets.ISO_8859_1)
            if (MARKERS.none { it in text }) return null
            val reader = ClassReader(bytes)
            val writer = ClassWriter(reader, 0)
            reader.accept(ClientVisitor(writer, className, features, owner = moduleOf(domain)), 0)
            writer.toByteArray()
        } catch (e: Throwable) {
            println("Axer: failed to instrument $className: $e")
            null
        }
    }

    private fun moduleOf(domain: ProtectionDomain?): String {
        val location = domain?.codeSource?.location ?: return app
        return modules[runCatching { File(location.toURI()).path }.getOrNull()] ?: app
    }
}
