import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.navigation.compose.rememberNavController
import io.github.orioneee.axer.generated.resources.Res
import io.github.orioneee.axer.generated.resources.logo_circle
import io.github.orioneee.internal.presentation.components.AxerTheme
import io.github.orioneee.navigation.NavigationClass
import org.jetbrains.compose.resources.painterResource
import java.io.File

fun main() = application {
    Thread.setDefaultUncaughtExceptionHandler { _, e ->
        e.printStackTrace()
        // Next to the user's other data, not in whatever the working directory is
        // (for a packaged app that can be "/" or the install folder).
        runCatching {
            val file = File(System.getProperty("java.io.tmpdir"), "axer-debugger-error.txt")
            file.writeText(e.stackTraceToString())
            System.err.println("Crash log written to ${file.absolutePath}")
        }
    }
    val painter = painterResource(Res.drawable.logo_circle)
    Window(
        icon = painter,
        title = "Axer Desktop",
        onCloseRequest = ::exitApplication,
    ) {
        window.minimumSize = java.awt.Dimension(350, 600)
        AxerTheme.ProvideTheme {
            Surface(
                modifier = Modifier.fillMaxSize()
            ) {
                NavigationClass().Host(rememberNavController())
            }
        }
    }
}