package io.github.orioneee

import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import io.github.orioneee.internal.AxerPermissions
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

    private val permissionsRequest =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {}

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
        // Once per opening: not repeated when the activity is recreated, e.g. on rotation.
        if (savedInstanceState == null) {
            val missing = AxerPermissions.missing(this)
            if (missing.isNotEmpty()) permissionsRequest.launch(missing.toTypedArray())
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
}
