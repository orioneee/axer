package io.github.orioneee

import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import io.github.orioneee.internal.LocalNetworkAccess
import io.github.orioneee.internal.domain.other.AxerServerStatus
import kotlinx.coroutines.launch
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import io.github.orioneee.internal.domain.other.Theme
import io.github.orioneee.internal.presentation.components.AxerTheme
import io.github.orioneee.internal.storage.AxerSettings

internal class AxerActivity : ComponentActivity() {

    // Asked at most once per screen: a refusal is not repeated on every server restart.
    private var askedLocalNetwork = false
    private val localNetworkRequest = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    private fun getStatusBarStyle(
        isDark: Boolean
    ): SystemBarStyle = SystemBarStyle.run {
        val color = Color.Transparent.toArgb()
        if (isDark) {
            dark(color)
        } else {
            light(color, color)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        askedLocalNetwork = savedInstanceState?.getBoolean(ASKED_LOCAL_NETWORK) ?: false
        // Android 17: without local network access the remote debugger can't reach the server.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                isAxerServerRunning.collect { status ->
                    if (status is AxerServerStatus.Started && !askedLocalNetwork &&
                        !LocalNetworkAccess.isGranted(this@AxerActivity)
                    ) {
                        askedLocalNetwork = true
                        localNetworkRequest.launch(LocalNetworkAccess.PERMISSION)
                    }
                }
            }
        }
        setContent {
            val theme by AxerSettings.themeFlow
                .collectAsState(AxerSettings.theme.get())
            val isDark = when (theme) {
                Theme.FOLLOW_SYSTEM -> isSystemInDarkTheme()
                Theme.DARK -> true
                Theme.LIGHT -> false
            }
            LaunchedEffect(isDark) {
                enableEdgeToEdge(
                    statusBarStyle = getStatusBarStyle(isDark),
                    navigationBarStyle = getStatusBarStyle(isDark)
                )
            }
            AxerTheme.ProvideTheme {
                Surface {
                    Scaffold {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(top = it.calculateTopPadding())
                        ) {
                            AxerUIEntryPoint().Screen()
                        }
                    }
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(ASKED_LOCAL_NETWORK, askedLocalNetwork)
    }

    private companion object {
        const val ASKED_LOCAL_NETWORK = "axer_asked_local_network"
    }
}
