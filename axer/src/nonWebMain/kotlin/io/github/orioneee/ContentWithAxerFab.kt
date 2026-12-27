package io.github.orioneee

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeContentPadding
import androidx.compose.foundation.layout.safeGesturesPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.round
import io.github.orioneee.internal.presentation.AxerFab

internal expect val isAvailableFab: Boolean

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContentWithAxerFab(
    modifier: Modifier = Modifier,
    showFAB: Boolean = isAvailableFab,
    content: @Composable () -> Unit = {},
) {
    Layout(
        contents = listOf(content, {
            if (showFAB) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .safeGesturesPadding()
                        .safeContentPadding()
                        .then(modifier)
                ) {
                    AxerFab(onClick = Axer::openAxerUI)
                }
            }
        })
    ) { (contentMeasurables, fabMeasurables), constraints ->
        val placeables = contentMeasurables.map { it.measure(constraints) }
        val width = placeables.maxOfOrNull { it.width }
            ?: if (constraints.hasBoundedWidth) constraints.maxWidth else constraints.minWidth
        val height = placeables.maxOfOrNull { it.height }
            ?: if (constraints.hasBoundedHeight) constraints.maxHeight else constraints.minHeight
        layout(width, height) {
            placeables.forEach { it.place(0, 0) }
            val self = coordinates ?: return@layout
            val root = self.findRootCoordinates()
            val origin = self.localPositionOf(root, Offset.Zero).round()
            fabMeasurables.forEach {
                it.measure(Constraints.fixed(root.size.width, root.size.height)).place(origin, zIndex = 1f)
            }
        }
    }
}
