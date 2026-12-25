package sample.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.ApplicationScope
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.rememberWindowState
import io.github.orioneee.Axer
import io.github.orioneee.AxerTrayWindow
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.koin.core.context.startKoin
import sample.app.koin.KoinModules
import java.awt.Dimension

@Composable
fun ApplicationScope.SampleWindow(name: String, createClient: () -> HttpClient) {
    val client = remember {
        Axer.configure { appName = name }
        SampleSetup.startServers(CoroutineScope(Dispatchers.IO))
        startKoin { modules(KoinModules.module) }
        createClient()
    }
    AxerTrayWindow()

    Window(
        title = name,
        state = rememberWindowState(width = 350.dp, height = 600.dp),
        onCloseRequest = ::exitApplication,
    ) {
        window.minimumSize = Dimension(350, 600)
        App(client)
    }
}
