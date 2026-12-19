package io.github.orioneee.internal.presentation.navigation.requests

import androidx.compose.animation.ExitTransition
import androidx.compose.animation.EnterTransition
import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.savedstate.read
import io.github.orioneee.internal.presentation.navigation.Animations
import io.github.orioneee.internal.presentation.navigation.Routes
import io.github.orioneee.internal.presentation.screens.requests.details.RequestDetailsScreen
import io.github.orioneee.internal.presentation.screens.requests.list.RequestListScreen

internal class RequestsMobileNavigation {
    @Composable
    fun Host(
        navController: NavHostController,
    ) {
        NavHost(
            navController = navController,
            startDestination = Routes.REQUESTS_LIST.route,
            exitTransition = { Animations.exitTransition },
            popEnterTransition = { Animations.popEnterTransition },
            enterTransition = { Animations.enterTransition },
            popExitTransition = { Animations.popExitTransition },
            // No predictive back: the back gesture just goes back, without previewing the screen below.
            predictivePopEnterTransition = { EnterTransition.None },
            predictivePopExitTransition = { ExitTransition.None }
        ) {
            composable(
                Routes.REQUESTS_LIST.route
            ) {
                RequestListScreen().Screen(
                    onClickToRequestDetails = {
                        navController.navigate("request_detail/${it.id}")
                    },
                    onClearRequests = {

                    },
                    onOpenMocks = { navController.navigate(Routes.MOCKS.route) },
                )
            }
            composable(
                Routes.REQUEST_DETAIL.route + "/{requestId}"
            ) {
                val requestId = it.arguments?.read {
                    getString("requestId").toLongOrNull()
                }
                if (requestId != null) {
                    RequestDetailsScreen().Screen(navController, requestId)
                }
            }
            mockDestinations(navController)
        }
    }
}