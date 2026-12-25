package sample.app

import io.github.orioneee.Axer
import io.github.orioneee.registerPreferences
import java.io.File
import java.util.prefs.Preferences
import kotlin.random.Random

private val node: Preferences by lazy { Preferences.userRoot().node("io/github/orioneee/axer/sample") }

internal actual fun dataStorePath(fileName: String): String =
    File(System.getProperty("user.home"), ".axer-sample").apply { mkdirs() }.resolve(fileName).absolutePath

internal actual val platformStorageTitle = "java.util.prefs"

// java.util.prefs is shared by every Java app, so Axer shows only registered nodes.
internal actual fun registerPlatformStores() = Axer.registerPreferences("Sample prefs", node)

internal actual fun platformStorageActions(): List<StorageAction> = listOf(
    StorageAction("Prefs: all types") {
        node.put("user_name", randomName())
        node.putInt("launch_count", node.getInt("launch_count", 0) + 1)
        node.putLong("last_opened", nowMs())
        node.putDouble("volume", Random.nextDouble())
        node.putBoolean("notifications", Random.nextBoolean())
        node.flush()
    },
    StorageAction("Prefs: toggle") {
        node.putBoolean("notifications", !node.getBoolean("notifications", false))
        node.flush()
    },
    StorageAction("Prefs: burst 20") {
        repeat(20) { node.putInt("counter", node.getInt("counter", 0) + 1) }
        node.flush()
    },
    StorageAction("Prefs: remove") {
        node.remove("user_name")
        node.flush()
    },
)
