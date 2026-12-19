package io.github.orioneee.internal.presentation.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.savedstate.read
import io.github.orioneee.internal.presentation.components.SplitScreen
import io.github.orioneee.internal.presentation.navigation.Routes
import io.github.orioneee.internal.presentation.navigation.requests.RequestsDesktopNavigation
import io.github.orioneee.internal.presentation.navigation.requests.RequestsMobileNavigation
import io.github.orioneee.internal.presentation.screens.requests.list.RequestListScreen

internal object RequestsEntryPoint {
    @Composable
    fun RequestContent() {
        Surface (
        ){
            val navController = rememberNavController()
            val currentBackStackEntry by navController.currentBackStackEntryAsState()
            val currentSelectedID = currentBackStackEntry?.arguments?.read {
                getStringOrNull("requestId")?.toLongOrNull()
            }
            BoxWithConstraints(
                modifier = Modifier.fillMaxSize()
            ) {
                if (maxWidth > 800.dp) {
                    SplitScreen(
                        first = {
                            RequestListScreen().Screen(
                                selectedRequestId = currentSelectedID,
                                onClearRequests = {
                                    val currentRoute =
                                        navController.currentBackStackEntry?.destination?.route
                                    if (currentRoute?.startsWith(Routes.REQUEST_DETAIL.route) == true) {
                                        navController.popBackStack()
                                    }
                                },
                                onClickToRequestDetails = {
                                    navController.navigate(Routes.REQUEST_DETAIL.route + "/${it.id}") {
                                        launchSingleTop = true
                                        popUpTo(Routes.REQUESTS_LIST.route)
                                    }
                                },
                                onOpenMocks = {
                                    navController.navigate(Routes.MOCKS.route) {
                                        launchSingleTop = true
                                        popUpTo(Routes.REQUESTS_LIST.route)
                                    }
                                },
                            )
                        },
                        second = {
                            RequestsDesktopNavigation().Host(navController)
                        }
                    )
                } else {
                    RequestsMobileNavigation().Host(navController)
                }
            }
        }
    }
}