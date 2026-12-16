package io.github.orioneee.internal.presentation.screens.requests

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.orioneee.axer.generated.resources.Res
import io.github.orioneee.axer.generated.resources.nothing_found
import io.github.orioneee.axer.generated.resources.see_docs
import io.github.orioneee.internal.presentation.design.AxerDesign
import io.github.orioneee.internal.presentation.design.AxerRadius
import io.github.orioneee.internal.presentation.design.AxerSpace
import io.github.orioneee.internal.presentation.design.AxerTextButton
import org.jetbrains.compose.resources.stringResource

class EmptyScreen {
    @Composable
    fun Screen(
        modifier: Modifier = Modifier,
        image: Painter,
        title: @Composable () -> Unit,
        description: @Composable () -> Unit,
        actionText: String? = null,
        onActionClick: (() -> Unit)? = null
    ) {
        val colors = AxerDesign.colors
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(AxerSpace.xl),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(AxerRadius.l))
                        .background(colors.surfaceRaised),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = image,
                        contentDescription = null,
                        tint = colors.inkMuted,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(Modifier.height(AxerSpace.l))
                Column(
                    modifier = Modifier.widthIn(max = 360.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    title()
                    description()
                }
                if (actionText != null && onActionClick != null) {
                    Spacer(Modifier.height(AxerSpace.m))
                    AxerTextButton(text = actionText, onClick = onActionClick)
                }
            }
        }
    }

    @Composable
    fun Screen(
        image: Painter,
        title: String = stringResource(Res.string.nothing_found),
        description: String,
    ) {
        val uriHandler = LocalUriHandler.current
        val colors = AxerDesign.colors
        Screen(
            image = image,
            title = {
                Text(
                    text = title,
                    style = AxerDesign.type.heading,
                    textAlign = TextAlign.Center,
                    color = colors.ink
                )
            },
            description = {
                Text(
                    text = description,
                    style = AxerDesign.type.body,
                    textAlign = TextAlign.Center,
                    color = colors.inkMuted
                )
            },
            actionText = stringResource(Res.string.see_docs),
            onActionClick = {
                uriHandler.openUri("https://github.com/orioneee/Axer")
            }
        )
    }
}
