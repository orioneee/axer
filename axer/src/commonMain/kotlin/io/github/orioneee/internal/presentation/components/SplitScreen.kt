package io.github.orioneee.internal.presentation.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.orioneee.internal.presentation.design.AxerDesign
import io.github.orioneee.internal.presentation.design.AxerVerticalHairline

@Composable
internal fun SplitScreen(
    first: @Composable () -> Unit,
    second: @Composable () -> Unit,
    firstWeight: Float = 0.35f,
) {
    Row(
        modifier = Modifier
            .fillMaxSize()
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(firstWeight)
        ) {
            first()
        }
        AxerVerticalHairline(color = AxerDesign.colors.lineStrong)
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth()
        ) {
            second()
        }
    }
}
