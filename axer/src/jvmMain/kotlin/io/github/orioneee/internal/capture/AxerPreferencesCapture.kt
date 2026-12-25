package io.github.orioneee.internal.capture

import io.github.orioneee.internal.storage.kv.JavaPreferencesSource
import io.github.orioneee.internal.storage.kv.StorageMonitor
import java.util.prefs.Preferences

object AxerPreferencesCapture {
    private val nodes = HashMap<String, JavaPreferencesSource?>()

    @JvmStatic
    fun node(parent: Preferences, path: String): Preferences = parent.node(path).also(::register)

    @JvmStatic
    fun userNodeForPackage(type: Class<*>): Preferences = Preferences.userNodeForPackage(type).also(::register)

    @JvmStatic
    fun systemNodeForPackage(type: Class<*>): Preferences = Preferences.systemNodeForPackage(type).also(::register)

    internal fun onManual(node: Preferences) = synchronized(nodes) {
        nodes.put(key(node), null)?.let { StorageMonitor.unregister(it.id) }
        Unit
    }

    private fun register(node: Preferences) {
        try {
            val path = node.absolutePath()
            if (path == "/" || path == "/AxerSettings") return
            synchronized(nodes) {
                if (key(node) in nodes) return
                val source = JavaPreferencesSource(path.removePrefix("/"), node)
                nodes[key(node)] = source
                StorageMonitor.register(source)
            }
        } catch (e: Throwable) {
            println("Axer: failed to attach to preferences: $e")
        }
    }

    private fun key(node: Preferences) = "${node.isUserNode}:${node.absolutePath()}"
}
