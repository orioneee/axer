package io.github.orioneee.internal.presentation.navigation.requests

import androidx.compose.animation.ExitTransition
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.text.style.TextAlign
import io.github.orioneee.axer.generated.resources.Res
import io.github.orioneee.axer.generated.resources.select_request_hint
import io.github.orioneee.internal.presentation.design.AxerDesign
import io.github.orioneee.internal.presentation.design.AxerSpace
import org.jetbrains.compose.resources.stringResource
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.savedstate.read
import io.github.orioneee.internal.presentation.navigation.Routes
import io.github.orioneee.internal.presentation.screens.requests.details.RequestDetailsScreen

internal class RequestsDesktopNavigation {
    @Composable
    fun Host(
        navController: NavHostController,
    ) {
        NavHost(
            navController = navController,
            startDestination = Routes.REQUESTS_LIST.route,
            exitTransition = { fadeOut(tween(300)) },
            popEnterTransition = { fadeIn(tween(300)) },
            enterTransition = { fadeIn(tween(300)) },
            popExitTransition = { fadeOut(tween(300)) },
            // No predictive back: the back gesture just goes back, without previewing the screen below.
            predictivePopEnterTransition = { EnterTransition.None },
            predictivePopExitTransition = { ExitTransition.None }
        ) {
            composable(
                Routes.REQUESTS_LIST.route
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(AxerDesign.colors.canvas)
                        .padding(AxerSpace.xl),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(Res.string.select_request_hint),
                        style = AxerDesign.type.body,
                        color = AxerDesign.colors.inkFaint,
                        textAlign = TextAlign.Center,
                    )
                }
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