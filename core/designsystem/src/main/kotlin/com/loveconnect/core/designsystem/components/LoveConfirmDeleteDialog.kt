package com.loveconnect.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.loveconnect.core.designsystem.icons.LoveIcons
import com.loveconnect.core.designsystem.theme.LoveTheme
import com.loveconnect.core.designsystem.tokens.LoveRadius
import com.loveconnect.core.designsystem.tokens.LoveSpacing

/**
 * Universal destructive action confirmation modal used across Vault, Notes,
 * Calendar, Atlas, Rituals, Theme Studio, and Settings.
 */
@Composable
fun LoveConfirmDeleteDialog(
    title: String,
    message: String,
    confirmLabel: String = "Delete",
    cancelLabel: String = "Cancel",
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LoveTheme.colors
    val tapFeedback = LocalLoveTapFeedback.current
    val cardShape = RoundedCornerShape(LoveRadius.R24)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = LoveSpacing.Space200)
                .clip(cardShape)
                .background(colors.surfacePrimary)
                .border(1.dp, colors.borderPrimary, cardShape)
                .padding(LoveSpacing.Space200),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(colors.error.copy(alpha = 0.14f))
                        .border(1.dp, colors.error.copy(alpha = 0.45f), CircleShape),
                ) {
                    LoveIcon(
                        iconRes = LoveIcons.Trash,
                        contentDescription = null,
                        tint = colors.error,
                        size = 22.dp,
                    )
                }

                Spacer(modifier = Modifier.height(LoveSpacing.Space100))

                Text(
                    text = title,
                    style = LoveTheme.type.heading5,
                    color = colors.textPrimary,
                    textAlign = TextAlign.Center,
                )

                Spacer(modifier = Modifier.height(LoveSpacing.Space75))

                Text(
                    text = message,
                    style = LoveTheme.type.body5,
                    color = colors.textSecondary,
                    textAlign = TextAlign.Center,
                )

                Spacer(modifier = Modifier.height(LoveSpacing.Space200))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space100),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    LoveButton(
                        text = cancelLabel,
                        variant = LoveButtonVariant.Secondary,
                        onClick = {
                            tapFeedback()
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f),
                    )
                    LoveButton(
                        text = confirmLabel,
                        leadingIcon = LoveIcons.Trash,
                        variant = LoveButtonVariant.Danger,
                        onClick = {
                            tapFeedback()
                            onConfirm()
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}
