package io.github.orioneee.internal.presentation.components

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import io.github.orioneee.internal.presentation.design.AxerDesign
import io.github.orioneee.internal.presentation.design.AxerRadius
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.ui.window.DialogProperties

@Composable
actual fun MultiplatformAlertDialog(
    canDismissByClickOutside: Boolean,
    isShowDialog: Boolean,
    onDismiss: () -> Unit,
    title: @Composable (() -> Unit),
    cancelButton: @Composable (() -> Unit)?,
    confirmButton: @Composable (() -> Unit),
    content: @Composable (() -> Unit),
) {
    if (isShowDialog) {
        AlertDialog(
            properties = DialogProperties(
                dismissOnClickOutside = canDismissByClickOutside
            ),
            onDismissRequest = onDismiss,
            shape = RoundedCornerShape(AxerRadius.l),
            containerColor = AxerDesign.colors.surface,
            titleContentColor = AxerDesign.colors.ink,
            textContentColor = AxerDesign.colors.inkMuted,
            tonalElevation = 0.dp,
            title = title,
            text = content,
            dismissButton = cancelButton,
            confirmButton = confirmButton,
        )
    }
}