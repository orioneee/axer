package io.github.orioneee.internal.presentation.components

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import io.github.orioneee.internal.domain.other.DataState
import io.github.orioneee.internal.domain.other.Theme
import io.github.orioneee.internal.presentation.components.AxerTheme.dark
import io.github.orioneee.internal.presentation.components.AxerTheme.light
import io.github.orioneee.internal.storage.AxerSettings

@get:Composable
internal val LoadingContent: Unit
    get() {
        Box(
            modifier = Modifier
                .fillMaxSize(),
            contentAlignment = Alignment.Companion.Center

        ) {
            CircularProgressIndicator()
        }
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun <T> ScreenLayout(
    state: DataState<T>,
    isEmpty: (T) -> Boolean,
    topAppBarTitle: String,
    navigationIcon: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    emptyContent: @Composable BoxScope.() -> Unit,
    content: @Composable (T) -> Unit,
) {
    val isLoading = state is DataState.Loading<T>
    val isEmptyState = when (state) {
        is DataState.Success -> isEmpty(state.data) || state.data == null
        else -> false
    }

    ScreenLayout(
        isLoading = isLoading,
        isEmpty = isEmptyState,
        topAppBarTitle = topAppBarTitle,
        navigationIcon = navigationIcon,
        actions = actions,
        floatingActionButton = floatingActionButton,
        emptyContent = emptyContent,
        errorMessage = (state as? DataState.Error)?.message,
        content = { if (state is DataState.Success) content(state.data) }
    )
}


@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ScreenLayout(
    isLoading: Boolean,
    isEmpty: Boolean,
    topAppBarTitle: String,
    navigationIcon: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    emptyContent: @Composable BoxScope.() -> Unit,
    errorMessage: String? = null,
    content: @Composable () -> Unit,
) {
    val currentTheme by AxerSettings.themeFlow.collectAsState(AxerSettings.theme.get())
    val isDark = when (currentTheme) {
        Theme.FOLLOW_SYSTEM -> isSystemInDarkTheme()
        Theme.LIGHT -> false
        Theme.DARK -> true
    }
    val scheme = if (isDark) dark else light
    val colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
        containerColor = scheme.surface,
        titleContentColor = scheme.onSurface,
        actionIconContentColor = scheme.onSurface,
        navigationIconContentColor = scheme.onSurface
    )
    Scaffold(
        floatingActionButton = {
            floatingActionButton()
        },
        topBar = {
            CenterAlignedTopAppBar(
                colors = colors,
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = {
                    Text(
                        topAppBarTitle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleSmall
                    )
                },
                actions = actions,
                navigationIcon = navigationIcon,
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.Center
        ) {
            when {
                errorMessage != null -> Text(
                    text = errorMessage,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(24.dp)
                )
                isLoading -> LoadingContent
                isEmpty -> emptyContent()
                else -> content()
            }
        }
    }
}