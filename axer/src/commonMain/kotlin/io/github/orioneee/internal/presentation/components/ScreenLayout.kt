package io.github.orioneee.internal.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import io.github.orioneee.axer.generated.resources.Res
import io.github.orioneee.axer.generated.resources.load_error_title
import io.github.orioneee.internal.domain.other.DataState
import io.github.orioneee.internal.presentation.design.AxerDesign
import io.github.orioneee.internal.presentation.design.AxerEmptyState
import io.github.orioneee.internal.presentation.design.AxerHairline
import io.github.orioneee.internal.presentation.design.AxerLoading
import io.github.orioneee.internal.presentation.design.AxerSpace
import io.github.orioneee.internal.presentation.design.AxerToolbar
import org.jetbrains.compose.resources.stringResource

@get:Composable
internal val LoadingContent: Unit
    get() {
        AxerLoading()
    }

@Composable
internal fun <T> ScreenLayout(
    state: DataState<T>,
    isEmpty: (T) -> Boolean,
    topAppBarTitle: String,
    navigationIcon: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    titleDetail: @Composable RowScope.() -> Unit = {},
    subheader: @Composable ColumnScope.() -> Unit = {},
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
        titleDetail = titleDetail,
        subheader = subheader,
        emptyContent = emptyContent,
        errorMessage = (state as? DataState.Error)?.message,
        content = { if (state is DataState.Success) content(state.data) }
    )
}

/**
 * Panel frame shared by every screen: toolbar, optional [subheader] (search,
 * filters), a hairline, then the body in one of its states.
 */
@Composable
internal fun ScreenLayout(
    isLoading: Boolean,
    isEmpty: Boolean,
    topAppBarTitle: String,
    navigationIcon: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    titleDetail: @Composable RowScope.() -> Unit = {},
    subheader: @Composable ColumnScope.() -> Unit = {},
    emptyContent: @Composable BoxScope.() -> Unit,
    errorMessage: String? = null,
    content: @Composable () -> Unit,
) {
    val colors = AxerDesign.colors
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.surface)
    ) {
        AxerToolbar(
            title = topAppBarTitle,
            leading = { navigationIcon() },
            detail = titleDetail,
            actions = actions,
        )
        subheader()
        AxerHairline()
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            when {
                errorMessage != null -> AxerEmptyState(
                    icon = Icons.Outlined.ErrorOutline,
                    title = stringResource(Res.string.load_error_title),
                    message = errorMessage,
                    tint = colors.danger,
                )

                isLoading -> AxerLoading()
                isEmpty -> emptyContent()
                else -> content()
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(AxerSpace.l)
            ) {
                floatingActionButton()
            }
        }
    }
}
