package io.github.orioneee.internal.presentation.navigation

import io.github.orioneee.internal.presentation.screens.remote.RemoteScreen
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import io.github.orioneee.internal.presentation.navigation.database.DatabaseMobileNavigation
import io.github.orioneee.internal.presentation.screens.ExceptionEntryPoint
import io.github.orioneee.internal.presentation.screens.RequestsEntryPoint
import io.github.orioneee.internal.presentation.screens.logView.LogViewScreen
import io.github.orioneee.internal.presentation.screens.storage.StorageEntryPoint

internal class MainNavigation {
    @Composable
    fun Host(
        startRoute: FlowDestinations,
        navController: NavHostController,
    ) {
        NavHost(
            navController = navController,
            startDestination = startRoute.route,
            exitTransition = { fadeOut(tween(300)) },
            popEnterTransition = { fadeIn(tween(300)) },
            enterTransition = { fadeIn(tween(300)) },
            popExitTransition = { fadeOut(tween(300)) },
            // No predictive back: the back gesture just goes back, without previewing the screen below.
            predictivePopEnterTransition = { EnterTransition.None },
            predictivePopExitTransition = { ExitTransition.None }
        ) {
            composable(Routes.REQUESTS_FLOW.route) {
                RequestsEntryPoint.RequestContent()
            }
            composable(Routes.EXCEPTIONS_FLOW.route) {
                ExceptionEntryPoint.ExceptionsContent()
            }
            composable(Routes.LOG_VIEW.route) {
                LogViewScreen().Screen()
            }
            composable(Routes.DATABASE_FLOW.route) {
                DatabaseMobileNavigation().Host(rememberNavController())
            }
            composable(Routes.STORAGE_FLOW.route) {
                StorageEntryPoint.Content()
            }
            composable(Routes.REMOTE.route) {
                RemoteScreen(onBack = { navController.popBackStack() })
            }
        }
    }
}