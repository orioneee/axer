import androidx.compose.ui.window.ComposeUIViewController
import io.github.orioneee.Axer
import io.github.orioneee.installErrorHandler
import org.koin.core.context.startKoin
import platform.UIKit.UIViewController
import sample.app.App
import sample.app.createKtorClient
import sample.app.installStorageRecording
import sample.app.NativeMapFactory
import sample.app.nativeMapFactory
import sample.app.koin.KoinModules
import kotlin.experimental.ExperimentalNativeApi


@OptIn(ExperimentalNativeApi::class)
fun MainViewController(mapFactory: NativeMapFactory): UIViewController {
    nativeMapFactory = mapFactory
    Axer.installErrorHandler()
    installStorageRecording()
    startKoin {
        modules(KoinModules.module)
    }
    val client = createKtorClient()
    return ComposeUIViewController { App(client) }
}