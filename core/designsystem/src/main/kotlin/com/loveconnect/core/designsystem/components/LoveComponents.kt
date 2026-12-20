package com.loveconnect.core.designsystem.components

import androidx.annotation.DrawableRes
import android.content.res.Configuration
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.loveconnect.core.common.model.SurfaceSlot
import com.loveconnect.core.designsystem.icons.LoveIcons
import com.loveconnect.core.designsystem.theme.LoveTheme
import com.loveconnect.core.designsystem.tokens.LoveMotion
import com.loveconnect.core.designsystem.tokens.LoveRadius
import com.loveconnect.core.designsystem.tokens.LoveSpacing

/**
 * App-wide tactile tap feedback hook (haptics + customizable SFX click) automatically triggered
 * by LoveButton, clickable LoveCard, LoveSegmentedControl, and LoveSelectChip.
 */
val LocalLoveTapFeedback = compositionLocalOf<() -> Unit> { {} }

/**
 * App-wide clock display preference (false = 12-hour AM/PM default, true = 24-hour).
 */
val LocalUse24HourTime = compositionLocalOf { false }

@Composable
fun LoveIcon(
    @DrawableRes iconRes: Int,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LoveTheme.colors.iconDefault,
    size: Dp = 20.dp,
) {
    Icon(
        painter = painterResource(id = iconRes),
        contentDescription = contentDescription,
        tint = tint,
        modifier = modifier.size(size),
    )
}

/**
 * Full-screen adaptive canvas supporting per-surface custom background images
 * with user-tuned blur and safe readability scrim (zero background gradients).
 */
@Composable
fun LoveBackgroundCanvas(
    slot: SurfaceSlot,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = LoveTheme.colors
    val spec = LoveTheme.spec
    val wallpaper = spec.wallpapers[slot] ?: spec.wallpapers[SurfaceSlot.GLOBAL]
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.canvas),
    ) {
        if (wallpaper?.localUri != null) {
            AsyncImage(
                model = wallpaper.localUri,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .let { m ->
                        if (wallpaper.blurDp > 0.5f) m.blur(wallpaper.blurDp.dp) else m
                    },
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.scrimBase.copy(alpha = wallpaper.scrimOpacity.coerceIn(0.45f, 0.92f))),
            )
        }
        if (isLandscape) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxHeight()
                    .widthIn(max = 760.dp)
                    .fillMaxWidth()
                    .displayCutoutPadding(),
                content = content,
            )
        } else {
            content()
        }
    }
}

/**
 * Flat tactile card with full-perimeter 1dp border (2dp visible focus ring when focused),
 * >= 48dp minimum touch target when clickable, and reduced-motion color feedback.
 */
@Composable
fun LoveCard(
    modifier: Modifier = Modifier,
    containerColor: Color = LoveTheme.colors.surfacePrimary,
    borderColor: Color = LoveTheme.colors.borderPrimary,
    outerRadius: Dp = LoveRadius.R16,
    contentPadding: PaddingValues = PaddingValues(LoveSpacing.Space200),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = LoveTheme.colors
    val tapFeedback = LocalLoveTapFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val focused by interaction.collectIsFocusedAsState()
    val reducedMotion = LoveTheme.reducedMotion

    val scale by animateFloatAsState(
        targetValue = if (pressed && onClick != null && !reducedMotion) 0.97f else 1f,
        animationSpec = if (reducedMotion) tween(0) else spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "card_press_scale",
    )
    val resolvedBg by animateColorAsState(
        targetValue = if (pressed && onClick != null) colors.surfaceSecondary else containerColor,
        animationSpec = tween(durationMillis = LoveMotion.FastFeedbackMs, easing = LoveMotion.WeightedCurve),
        label = "card_press_bg",
    )
    val resolvedBorder by animateColorAsState(
        targetValue = when {
            focused -> colors.borderAction
            pressed && onClick != null -> colors.borderAction
            else -> borderColor
        },
        animationSpec = tween(durationMillis = LoveMotion.FastFeedbackMs, easing = LoveMotion.WeightedCurve),
        label = "card_press_border",
    )

    val shape = RoundedCornerShape(outerRadius)
    Surface(
        modifier = modifier
            .let { m ->
                if (onClick != null) m.defaultMinSize(minWidth = LoveSpacing.MinTouchTarget, minHeight = LoveSpacing.MinTouchTarget)
                else m
            }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .let { base ->
                if (onClick != null) {
                    base.clickable(
                        interactionSource = interaction,
                        indication = ripple(bounded = true, color = colors.textAccent),
                        role = Role.Button,
                        onClick = {
                            tapFeedback()
                            onClick()
                        },
                    )
                } else {
                    base
                }
            },
        shape = shape,
        color = resolvedBg,
        border = BorderStroke(if (focused) 2.dp else 1.dp, resolvedBorder),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Column(modifier = Modifier.padding(contentPadding), content = content)
    }
}

enum class LoveButtonVariant {
    Primary,
    Secondary,
    Tertiary,
    Danger,
}

/**
 * Accessible button enforcing >= 48dp touch target (Fitts's Law), visible 2dp focus ring,
 * physical scale(0.98) + pressed surface color (works under reduced motion), and WCAG AA contrast.
 */
@Composable
fun LoveButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: LoveButtonVariant = LoveButtonVariant.Primary,
    @DrawableRes leadingIcon: Int? = null,
    enabled: Boolean = true,
) {
    val colors = LoveTheme.colors
    val tapFeedback = LocalLoveTapFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val focused by interaction.collectIsFocusedAsState()
    val reducedMotion = LoveTheme.reducedMotion

    val targetBg = when (variant) {
        LoveButtonVariant.Primary -> if (pressed) colors.actionPrimaryPressed else colors.actionPrimary
        LoveButtonVariant.Secondary -> if (pressed) colors.actionSecondaryPressed else colors.actionSecondary
        LoveButtonVariant.Tertiary -> if (pressed) colors.surfaceSecondary else Color.Transparent
        LoveButtonVariant.Danger -> if (pressed) colors.errorPressed else colors.error
    }.let { if (enabled) it else it.copy(alpha = 0.45f) }

    val bgColor by animateColorAsState(
        targetValue = targetBg,
        animationSpec = tween(durationMillis = LoveMotion.ColorDurationMs, easing = LoveMotion.WeightedCurve),
        label = "btn_bg",
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled && !reducedMotion) 0.95f else 1f,
        animationSpec = if (reducedMotion) tween(0) else spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "btn_scale",
    )
    val iconScale by animateFloatAsState(
        targetValue = if (pressed && enabled && !reducedMotion) 1.14f else 1f,
        animationSpec = if (reducedMotion) tween(0) else spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "btn_icon_scale",
    )

    val textColor = when (variant) {
        LoveButtonVariant.Primary -> colors.textOnAction
        LoveButtonVariant.Secondary -> colors.textPrimary
        LoveButtonVariant.Tertiary -> colors.textAccent
        LoveButtonVariant.Danger -> colors.textOnError
    }.let { if (enabled) it else it.copy(alpha = 0.65f) }

    val borderStroke = when {
        focused -> BorderStroke(2.dp, colors.borderAction)
        variant == LoveButtonVariant.Secondary -> BorderStroke(1.dp, colors.borderPrimary)
        variant == LoveButtonVariant.Tertiary -> BorderStroke(1.dp, colors.borderPrimary)
        else -> null
    }

    val shape = RoundedCornerShape(LoveRadius.R16)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .defaultMinSize(minWidth = LoveSpacing.MinTouchTarget, minHeight = LoveSpacing.MinTouchTarget)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(bgColor)
            .let { if (borderStroke != null) it.border(borderStroke, shape) else it }
            .clickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = ripple(bounded = true, color = textColor),
                role = Role.Button,
                onClick = {
                    tapFeedback()
                    onClick()
                },
            )
            .padding(horizontal = LoveSpacing.Space200, vertical = LoveSpacing.Space100),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (leadingIcon != null) {
                LoveIcon(
                    iconRes = leadingIcon,
                    contentDescription = null,
                    tint = textColor,
                    size = 18.dp,
                    modifier = Modifier.graphicsLayer {
                        scaleX = iconScale
                        scaleY = iconScale
                    },
                )
                Spacer(modifier = Modifier.width(LoveSpacing.Space75))
            }
            Text(
                text = text,
                style = LoveTheme.type.buttonMd,
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Status pill that ALWAYS pairs a Phosphor icon with a clear label (never color-only state).
 */
@Composable
fun LoveStatusPill(
    label: String,
    @DrawableRes iconRes: Int,
    tone: Color = LoveTheme.colors.textAccent,
    modifier: Modifier = Modifier,
) {
    val colors = LoveTheme.colors
    val shape = RoundedCornerShape(LoveRadius.Full)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .clip(shape)
            .background(colors.surfaceSecondary)
            .border(1.dp, colors.borderPrimary, shape)
            .padding(horizontal = LoveSpacing.Space100, vertical = LoveSpacing.Space50),
    ) {
        LoveIcon(iconRes = iconRes, contentDescription = null, tint = tone, size = 14.dp)
        Spacer(modifier = Modifier.width(LoveSpacing.Space50))
        Text(
            text = label,
            style = LoveTheme.type.caption4,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun LoveSkeletonBlock(
    height: Dp,
    modifier: Modifier = Modifier,
    radius: Dp = LoveRadius.R12,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(radius))
            .background(LoveTheme.colors.surfaceSecondary)
            .semantics { contentDescription = "Loading" },
    )
}

@Composable
fun LoveEmptyState(
    @DrawableRes iconRes: Int,
    title: String,
    description: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colors = LoveTheme.colors
    LoveCard(modifier = modifier.fillMaxWidth()) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = LoveSpacing.Space200),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(LoveRadius.R12))
                    .background(colors.surfaceAccentSubtle),
            ) {
                LoveIcon(iconRes = iconRes, contentDescription = null, tint = colors.iconAccent, size = 24.dp)
            }
            Spacer(modifier = Modifier.height(LoveSpacing.Space100))
            Text(text = title, style = LoveTheme.type.title2, color = colors.textPrimary)
            Spacer(modifier = Modifier.height(LoveSpacing.Space50))
            Text(text = description, style = LoveTheme.type.body6, color = colors.textSecondary)
            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.height(LoveSpacing.Space200))
                LoveButton(text = actionLabel, onClick = onAction, variant = LoveButtonVariant.Primary)
            }
        }
    }
}

@Composable
fun LoveInlineError(
    message: String,
    retryLabel: String? = null,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colors = LoveTheme.colors
    LoveCard(
        modifier = modifier
            .fillMaxWidth()
            .semantics { liveRegion = LiveRegionMode.Polite },
        borderColor = colors.error,
        contentPadding = PaddingValues(LoveSpacing.Space100),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            LoveIcon(iconRes = LoveIcons.Warning, contentDescription = "Error", tint = colors.error, size = 20.dp)
            Spacer(modifier = Modifier.width(LoveSpacing.Space100))
            Text(
                text = message,
                style = LoveTheme.type.body5,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f),
            )
            if (retryLabel != null && onRetry != null) {
                Spacer(modifier = Modifier.width(LoveSpacing.Space75))
                LoveButton(text = retryLabel, onClick = onRetry, variant = LoveButtonVariant.Secondary)
            }
        }
    }
}

/**
 * Zero-truncation 3-segment control (safe on 360dp up to 1.25x font scale).
 */
@Composable
fun <T> LoveSegmentedControl(
    options: List<Triple<T, String, Int?>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = LoveTheme.colors
    val tapFeedback = LocalLoveTapFeedback.current
    val outerShape = RoundedCornerShape(LoveRadius.R16)
    val innerShape = RoundedCornerShape(LoveRadius.R12)
    Row(
        horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space50),
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = if (enabled) 1f else 0.72f }
            .clip(outerShape)
            .background(colors.surfaceSecondary)
            .border(1.dp, colors.borderPrimary, outerShape)
            .padding(LoveSpacing.Space50),
    ) {
        options.forEach { (value, label, iconRes) ->
            val isSelected = value == selected
            val reducedMotion = LoveTheme.reducedMotion
            val interaction = remember { MutableInteractionSource() }
            val pressed by interaction.collectIsPressedAsState()
            val bg by animateColorAsState(
                targetValue = if (isSelected) colors.actionPrimary else Color.Transparent,
                animationSpec = tween(LoveMotion.FastFeedbackMs, easing = LoveMotion.WeightedCurve),
                label = "seg_bg_$label",
            )
            val segScale by animateFloatAsState(
                targetValue = when {
                    reducedMotion -> 1f
                    pressed -> 0.94f
                    isSelected -> 1.02f
                    else -> 1f
                },
                animationSpec = if (reducedMotion) tween(0) else spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium,
                ),
                label = "seg_scale_$label",
            )
            val fg = if (isSelected) colors.textOnAction else colors.textSecondary
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 44.dp)
                    .graphicsLayer {
                        scaleX = segScale
                        scaleY = segScale
                    }
                    .clip(innerShape)
                    .background(bg)
                    .clickable(
                        enabled = enabled,
                        interactionSource = interaction,
                        indication = ripple(bounded = true, color = fg),
                        onClick = {
                            tapFeedback()
                            onSelect(value)
                        },
                    )
                    .padding(horizontal = LoveSpacing.Space50, vertical = LoveSpacing.Space50),
            ) {
                if (iconRes != null) {
                    LoveIcon(iconRes = iconRes, contentDescription = null, tint = fg, size = 14.dp)
                    Spacer(modifier = Modifier.width(LoveSpacing.Space50))
                }
                Text(
                    text = label,
                    style = LoveTheme.type.buttonXsm,
                    color = fg,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Icon-paired rounded chip for FlowRow grids (never color-only, never right-edge clipped).
 */
@Composable
fun LoveSelectChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes iconRes: Int? = null,
    tone: Color = LoveTheme.colors.textAccent,
    enabled: Boolean = true,
) {
    val colors = LoveTheme.colors
    val tapFeedback = LocalLoveTapFeedback.current
    val reducedMotion = LoveTheme.reducedMotion
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val chipScale by animateFloatAsState(
        targetValue = when {
            reducedMotion -> 1f
            pressed -> 0.92f
            selected -> 1.03f
            else -> 1f
        },
        animationSpec = if (reducedMotion) tween(0) else spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "chip_scale_$label",
    )
    val chipBg by animateColorAsState(
        targetValue = if (selected) tone.copy(alpha = 0.20f) else colors.surfaceSecondary,
        animationSpec = tween(LoveMotion.FastFeedbackMs, easing = LoveMotion.WeightedCurve),
        label = "chip_bg_$label",
    )
    val chipBorder by animateColorAsState(
        targetValue = if (selected) tone else colors.borderPrimary,
        animationSpec = tween(LoveMotion.FastFeedbackMs, easing = LoveMotion.WeightedCurve),
        label = "chip_border_$label",
    )
    val shape = RoundedCornerShape(LoveRadius.Full)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .defaultMinSize(minHeight = 42.dp)
            .graphicsLayer {
                scaleX = chipScale
                scaleY = chipScale
                alpha = if (enabled) 1f else 0.72f
            }
            .clip(shape)
            .background(chipBg)
            .border(if (selected) 1.5.dp else 1.dp, chipBorder, shape)
            .clickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = ripple(bounded = true, color = tone),
                onClick = {
                    tapFeedback()
                    onClick()
                },
            )
            .padding(horizontal = LoveSpacing.Space100, vertical = LoveSpacing.Space75),
    ) {
        if (iconRes != null) {
            LoveIcon(
                iconRes = iconRes,
                contentDescription = null,
                tint = if (selected) tone else colors.iconSubtle,
                size = 15.dp,
            )
            Spacer(modifier = Modifier.width(LoveSpacing.Space50))
        }
        Text(
            text = label,
            style = LoveTheme.type.caption4,
            color = if (selected) colors.textPrimary else colors.textSecondary,
            maxLines = 1,
            softWrap = false,
        )
    }
}

data class NavTabItem(
    val route: String,
    val label: String,
    @DrawableRes val iconRes: Int,
    val badgeCount: Int = 0,
)

/**
 * Smooth rolling odometer counter (`tnum` tabular figures so digits never jitter horizontally).
 */
@Composable
fun LoveOdometerText(
    value: Int,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    suffix: String = "",
) {
    val reducedMotion = LoveTheme.reducedMotion
    val text = value.toString()
    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier) {
        text.forEachIndexed { index, ch ->
            val placeFromOnes = text.length - 1 - index
            key(placeFromOnes) {
                if (reducedMotion) {
                    Text(
                        text = ch.toString(),
                        style = style.copy(fontFeatureSettings = "tnum"),
                        color = color,
                        maxLines = 1,
                    )
                } else {
                    AnimatedContent(
                        targetState = ch,
                        transitionSpec = {
                            val up = targetState >= initialState
                            val enter = slideInVertically(tween(220)) { if (up) it else -it } + fadeIn(tween(180))
                            val exit = slideOutVertically(tween(180)) { if (up) -it else it } + fadeOut(tween(140))
                            (enter togetherWith exit).using(SizeTransform(clip = false))
                        },
                        label = "odometer_digit_$placeFromOnes",
                        modifier = Modifier.graphicsLayer { clip = true },
                    ) { digit ->
                        Text(
                            text = digit.toString(),
                            style = style.copy(fontFeatureSettings = "tnum"),
                            color = color,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        if (suffix.isNotEmpty()) {
            Text(text = suffix, style = style, color = color, maxLines = 1)
        }
    }
}

/**
 * Floating 4-tab thumb-zone navigation bar (Hick's Law + Fitts's Law + clean TalkBack selectableGroup semantics).
 */
@Composable
fun LoveFloatingBottomBar(
    items: List<NavTabItem>,
    selectedRoute: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LoveTheme.colors
    val reducedMotion = LoveTheme.reducedMotion
    val outerRadius = LoveRadius.R24
    val innerRadius = LoveRadius.nestedRadius(outerRadius, LoveSpacing.Space75)
    val hasUnreadBadge = items.any { it.badgeCount > 0 && it.route != selectedRoute }
    val badgePulse = if (reducedMotion || !hasUnreadBadge) {
        1f
    } else {
        val infinite = rememberInfiniteTransition(label = "nav_badge_pulse")
        infinite.animateFloat(
            initialValue = 0.85f,
            targetValue = 1.22f,
            animationSpec = infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "nav_badge_scale",
        ).value
    }

    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(
                horizontal = LoveSpacing.Space200,
                vertical = if (isLandscape) 6.dp else LoveSpacing.Space100,
            ),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space50),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .widthIn(max = if (isLandscape) 520.dp else 560.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(outerRadius))
                .background(colors.surfacePrimary.copy(alpha = 0.96f))
                .border(1.dp, colors.borderPrimary, RoundedCornerShape(outerRadius))
                .selectableGroup()
                .padding(if (isLandscape) 6.dp else LoveSpacing.Space75),
        ) {
            items.forEach { item ->
                val isSelected = item.route == selectedRoute
                val bg by animateColorAsState(
                    targetValue = if (isSelected) colors.surfaceAccentSubtle else Color.Transparent,
                    animationSpec = tween(LoveMotion.ColorDurationMs, easing = LoveMotion.WeightedCurve),
                    label = "tab_bg_${item.route}",
                )
                val tabIconScale by animateFloatAsState(
                    targetValue = if (isSelected && !reducedMotion) 1.15f else 1f,
                    animationSpec = if (reducedMotion) tween(0) else spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium,
                    ),
                    label = "tab_icon_${item.route}",
                )
                val fg = if (isSelected) colors.textAccent else colors.textSecondary
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = LoveSpacing.MinTouchTarget)
                        .clip(RoundedCornerShape(innerRadius))
                        .background(bg)
                        .selectable(
                            selected = isSelected,
                            role = Role.Tab,
                            onClick = { onSelect(item.route) },
                        )
                        .padding(vertical = LoveSpacing.Space50),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        LoveIcon(
                            iconRes = item.iconRes,
                            contentDescription = if (item.badgeCount > 0) "${item.label}, ${item.badgeCount} new" else null,
                            tint = fg,
                            size = 20.dp,
                            modifier = Modifier.graphicsLayer {
                                scaleX = tabIconScale
                                scaleY = tabIconScale
                            },
                        )
                        if (item.badgeCount > 0 && !isSelected) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(start = 14.dp)
                                    .size(9.dp)
                                    .graphicsLayer {
                                        scaleX = badgePulse
                                        scaleY = badgePulse
                                    }
                                    .clip(CircleShape)
                                    .background(colors.actionPrimary)
                                    .border(1.5.dp, colors.surfacePrimary, CircleShape),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(LoveSpacing.Space25))
                    Text(
                        text = item.label,
                        style = LoveTheme.type.caption4,
                        color = fg,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
