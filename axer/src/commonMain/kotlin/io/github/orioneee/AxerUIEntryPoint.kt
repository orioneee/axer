package io.github.orioneee

import io.github.orioneee.internal.presentation.components.LocalOpenRemote
import io.github.orioneee.internal.presentation.navigation.Routes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.Snackbar
import androidx.compose.foundation.shape.RoundedCornerShape
import io.github.orioneee.internal.presentation.design.AxerDesign
import io.github.orioneee.internal.presentation.design.AxerRadius
import io.github.orioneee.internal.presentation.navigation.AxerNavigationFrame
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import io.github.orioneee.axer.generated.resources.Res
import io.github.orioneee.axer.generated.resources.no_available_options
import io.github.orioneee.internal.AxerDataProvider
import io.github.orioneee.internal.domain.other.EnabledFeathers
import io.github.orioneee.internal.extentions.navigateSaveState
import io.github.orioneee.internal.extentions.successData
import io.github.orioneee.internal.koin.IsolatedContext
import io.github.orioneee.internal.presentation.components.AxerTheme
import io.github.orioneee.internal.presentation.navigation.FlowDestinations
import io.github.orioneee.internal.presentation.navigation.MainNavigation
import io.github.orioneee.internal.snackbarProcessor.SnackBarEvent
import io.github.orioneee.internal.snackbarProcessor.snackbarEvents
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.KoinIsolatedContext
import kotlin.uuid.ExperimentalUuidApi

internal val LocalAxerDataProvider = compositionLocalOf<AxerDataProvider> {
    error("AxerDataProvider not provided")
}

/**
 * The provider over this device's own database, released when it leaves the composition.
 * Not available on web, which only shows a remote device.
 */
@Composable
internal expect fun rememberOnDeviceDataProvider(): AxerDataProvider

class AxerUIEntryPoint {

    /**
     * @suppress
     */
    @Composable
    fun Screen(provider: AxerDataProvider) {
        KoinIsolatedContext(IsolatedContext.koinApp) {
            CompositionLocalProvider(
                LocalAxerDataProvider provides provider
            ) {
                Content()
            }
        }
    }

    @Composable
    fun Screen() {
        KoinIsolatedContext(IsolatedContext.koinApp) {
            Screen(rememberOnDeviceDataProvider())
        }
    }

    @OptIn(ExperimentalUuidApi::class)
    @Composable
    internal fun Content() {
        AxerTheme.ProvideTheme {
            val navController = rememberNavController()
            val currentBackStack by navController.currentBackStackEntryAsState()
            val currentRoute = currentBackStack?.destination?.route
            val dataProvider = LocalAxerDataProvider.current
            val enabledFeathers by dataProvider.getEnabledFeatures()
                .successData()
                .filterNotNull()
                .collectAsStateWithLifecycle(initialValue = EnabledFeathers.Default)

            val availableDestinations = remember(
                enabledFeathers,
            ) {
                val destinations = mutableListOf<FlowDestinations>()
                if (enabledFeathers.isEnabledRequests) {
                    destinations.add(FlowDestinations.REQUESTS_FLOW)
                }
                if (enabledFeathers.isEnabledExceptions) {
                    destinations.add(FlowDestinations.EXCEPTIONS_FLOW)
                }
                if (enabledFeathers.isEnabledLogs) {
                    destinations.add(FlowDestinations.LOG_VIEW)
                }
                if (enabledFeathers.isEnabledDatabase) {
                    destinations.add(FlowDestinations.DATABASE_FLOW)
                }
                if (enabledFeathers.isEnabledStorage) {
                    destinations.add(FlowDestinations.STORAGE_FLOW)
                }
                destinations.toList()
            }
            val snackbarHostState = remember { SnackbarHostState() }
            LaunchedEffect(Unit) {
                for(snackbarEvent in snackbarEvents) {
                    launch {
                        when (snackbarEvent) {
                            is SnackBarEvent.Message -> {
                                snackbarHostState.currentSnackbarData?.dismiss()
                                snackbarHostState.showSnackbar(
                                    message = snackbarEvent.text,
                                    duration = snackbarEvent.duration,
                                    withDismissAction = true
                                )
                            }

                            is SnackBarEvent.Dismiss -> {
                                snackbarHostState.currentSnackbarData?.dismiss()
                            }
                        }
                    }
                }
            }


            Surface {
                if (availableDestinations.isNotEmpty()) {
                    LaunchedEffect(availableDestinations, currentRoute) {
                        if (currentRoute == null) return@LaunchedEffect
                        val isCurrentRouteAvailable = currentRoute == Routes.REMOTE.route ||
                            availableDestinations.any { it.route == currentRoute }
                        if (!isCurrentRouteAvailable) {
                            val firstAvailable = availableDestinations.first()
                            navController.navigateSaveState(firstAvailable.route)
                        }
                    }
                    AxerNavigationFrame(
                        destinations = availableDestinations,
                        currentRoute = currentRoute,
                        onSelect = { navController.navigateSaveState(it.route) },
                    ) {
                        Box(Modifier.fillMaxSize()) {
                            CompositionLocalProvider(
                                LocalOpenRemote provides {
                                    if (currentRoute != Routes.REMOTE.route) navController.navigate(Routes.REMOTE.route)
                                }
                            ) {
                                MainNavigation().Host(
                                    startRoute = availableDestinations.first(),
                                    navController = navController
                                )
                            }
                            SnackbarHost(
                                hostState = snackbarHostState,
                                modifier = Modifier.align(Alignment.BottomCenter),
                            ) { data ->
                                Snackbar(
                                    snackbarData = data,
                                    shape = RoundedCornerShape(AxerRadius.m),
                                    containerColor = AxerDesign.colors.ink,
                                    contentColor = AxerDesign.colors.surface,
                                    actionColor = AxerDesign.colors.accent,
                                    dismissActionContentColor = AxerDesign.colors.surface,
                                )
                            }
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            stringResource(Res.string.no_available_options),
                            style = AxerDesign.type.body,
                            color = AxerDesign.colors.inkMuted,
                        )
                    }
                }
            }
        }
    }
}