package io.github.orioneee.internal.presentation.screens.storage

import androidx.compose.animation.ExitTransition
import androidx.compose.animation.EnterTransition
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.savedstate.read
import io.github.orioneee.axer.generated.resources.Res
import io.github.orioneee.axer.generated.resources.storage_pick
import io.github.orioneee.internal.presentation.components.SplitScreen
import io.github.orioneee.internal.presentation.design.AxerPanePlaceholder
import io.github.orioneee.internal.presentation.navigation.Animations
import io.github.orioneee.internal.presentation.navigation.Routes
import org.jetbrains.compose.resources.stringResource

/** Shown in place of a store: the change history of every store. */
internal const val ALL_CHANGES_ID = "__all_changes__"

/** The Storage tab: stores on the left (or first), a store's keys and history on the right (or next). */
internal object StorageEntryPoint {
    @Composable
    fun Content() {
        Surface {
            val navController = rememberNavController()
            val entry by navController.currentBackStackEntryAsState()
            val selected = entry?.arguments?.read { getStringOrNull("store") }?.let(::decodeStoreId)
            BoxWithConstraints(Modifier.fillMaxSize()) {
                if (maxWidth > 800.dp) {
                    SplitScreen(
                        first = {
                            StoreListScreen(
                                selectedId = selected,
                                onOpen = { id -> navController.openStore(id, replace = true) },
                            )
                        },
                        second = { Host(navController, isWide = true) },
                    )
                } else {
                    Host(navController, isWide = false)
                }
            }
        }
    }

    @Composable
    private fun Host(navController: NavHostController, isWide: Boolean) {
        NavHost(
            navController = navController,
            startDestination = Routes.STORAGE_LIST.route,
            exitTransition = { Animations.exitTransition },
            popEnterTransition = { Animations.popEnterTransition },
            enterTransition = { Animations.enterTransition },
            popExitTransition = { Animations.popExitTransition },
            // No predictive back: the back gesture just goes back, without previewing the screen below.
            predictivePopEnterTransition = { EnterTransition.None },
            predictivePopExitTransition = { ExitTransition.None },
        ) {
            composable(Routes.STORAGE_LIST.route) {
                if (isWide) {
                    AxerPanePlaceholder(stringResource(Res.string.storage_pick))
                } else {
                    StoreListScreen(selectedId = null, onOpen = { id -> navController.openStore(id, replace = false) })
                }
            }
            composable(Routes.STORAGE_DETAIL.route + "/{store}") {
                val id = it.arguments?.read { getStringOrNull("store") }?.let(::decodeStoreId) ?: return@composable
                val onBack: (() -> Unit)? = if (isWide) null else ({ navController.popBackStack() })
                if (id == ALL_CHANGES_ID) {
                    AllChangesScreen(onBack = onBack)
                } else {
                    StoreDetailScreen(storeId = id, onBack = onBack)
                }
            }
        }
    }

    private fun NavHostController.openStore(id: String, replace: Boolean) {
        navigate(Routes.STORAGE_DETAIL.route + "/" + encodeStoreId(id)) {
            launchSingleTop = true
            if (replace) popUpTo(Routes.STORAGE_LIST.route)
        }
    }
}

// Store ids hold ':' and '/', which a route argument can't carry as they are.
private fun encodeStoreId(id: String): String =
    id.encodeToByteArray().joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }

private fun decodeStoreId(encoded: String): String? = runCatching {
    ByteArray(encoded.length / 2) { encoded.substring(it * 2, it * 2 + 2).toInt(16).toByte() }.decodeToString()
}.getOrNull()
