package io.github.orioneee.internal.presentation.navigation.requests

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import androidx.savedstate.read
import io.github.orioneee.internal.presentation.navigation.Routes
import io.github.orioneee.internal.presentation.screens.requests.mock.MockRuleScreen
import io.github.orioneee.internal.presentation.screens.requests.mock.MocksScreen

/** The rule list and the rule editor, the same in the narrow and the wide layout. */
internal fun NavGraphBuilder.mockDestinations(navController: NavHostController) {
    composable(Routes.MOCKS.route) {
        MocksScreen(
            onBack = { navController.popBackStack() },
            onOpenRule = { navController.navigateToMockRule(ruleId = it?.id) },
        )
    }
    composable(
        route = Routes.MOCK_RULE.route + "?ruleId={ruleId}&requestId={requestId}",
        arguments = listOf("ruleId", "requestId").map { name ->
            navArgument(name) {
                type = NavType.StringType
                nullable = true
                defaultValue = null
            }
        },
    ) {
        val (ruleId, requestId) = it.arguments?.read { getStringOrNull("ruleId") to getStringOrNull("requestId") } ?: (null to null)
        MockRuleScreen(ruleId, requestId?.toLongOrNull(), onClose = { navController.popBackStack() })
    }
}

/** Opens a rule, a new one like the request [requestId], or an empty one. */
internal fun NavHostController.navigateToMockRule(ruleId: String? = null, requestId: Long? = null) {
    val arguments = listOfNotNull(ruleId?.let { "ruleId=$it" }, requestId?.let { "requestId=$it" })
    navigate(Routes.MOCK_RULE.route + if (arguments.isEmpty()) "" else arguments.joinToString("&", prefix = "?"))
}
