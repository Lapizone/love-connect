package com.loveconnect.core.designsystem.theme

import android.provider.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.loveconnect.core.common.model.CustomThemeSpec
import com.loveconnect.core.designsystem.tokens.LoveTypography

val LocalLoveColors = staticCompositionLocalOf<LoveColorSystem> {
    OklchThemeCompiler.compile(CustomThemeSpec())
}

val LocalLoveTypography = staticCompositionLocalOf { LoveTypography() }

val LocalThemeSpec = staticCompositionLocalOf { CustomThemeSpec() }

val LocalReducedMotion = staticCompositionLocalOf { false }

object LoveTheme {
    val colors: LoveColorSystem
        @Composable get() = LocalLoveColors.current

    val type: LoveTypography
        @Composable get() = LocalLoveTypography.current

    val spec: CustomThemeSpec
        @Composable get() = LocalThemeSpec.current

    val reducedMotion: Boolean
        @Composable get() = LocalReducedMotion.current
}

@Composable
fun LoveConnectTheme(
    themeSpec: CustomThemeSpec = CustomThemeSpec(),
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val colors = remember(themeSpec) { OklchThemeCompiler.compile(themeSpec) }
    val typography = remember { LoveTypography() }
    val reducedMotion = remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) == 0f
        }.getOrDefault(false)
    }

    // Bind Manrope to Material3 Typography so OutlinedTextField & inputs never fall back to Roboto
    val m3Typography = remember(typography) {
        Typography(
            displayLarge = typography.heading1,
            displayMedium = typography.heading2,
            displaySmall = typography.heading3,
            headlineLarge = typography.heading4,
            headlineMedium = typography.heading5,
            headlineSmall = typography.heading6,
            titleLarge = typography.title1,
            titleMedium = typography.title2,
            titleSmall = typography.title4,
            bodyLarge = typography.body3,
            bodyMedium = typography.body6,
            bodySmall = typography.caption2,
            labelLarge = typography.buttonMd,
            labelMedium = typography.caption4,
            labelSmall = typography.caption5,
        )
    }

    val m3Scheme = if (colors.isDark) {
        darkColorScheme(
            primary = colors.actionPrimary,
            onPrimary = colors.textOnAction,
            background = colors.canvas,
            onBackground = colors.textPrimary,
            surface = colors.surfacePrimary,
            onSurface = colors.textPrimary,
            surfaceVariant = colors.surfaceSecondary,
            onSurfaceVariant = colors.textSecondary,
            outline = colors.borderPrimary,
            error = colors.error,
            onError = colors.textOnError,
        )
    } else {
        lightColorScheme(
            primary = colors.actionPrimary,
            onPrimary = colors.textOnAction,
            background = colors.canvas,
            onBackground = colors.textPrimary,
            surface = colors.surfacePrimary,
            onSurface = colors.textPrimary,
            surfaceVariant = colors.surfaceSecondary,
            onSurfaceVariant = colors.textSecondary,
            outline = colors.borderPrimary,
            error = colors.error,
            onError = colors.textOnError,
        )
    }

    val rawDensity = LocalDensity.current
    val safeDensity = remember(rawDensity.density, rawDensity.fontScale) {
        Density(
            density = rawDensity.density,
            fontScale = rawDensity.fontScale.coerceIn(0.85f, 1.35f),
        )
    }

    CompositionLocalProvider(
        LocalDensity provides safeDensity,
        LocalLoveColors provides colors,
        LocalLoveTypography provides typography,
        LocalThemeSpec provides themeSpec,
        LocalReducedMotion provides reducedMotion,
    ) {
        MaterialTheme(
            colorScheme = m3Scheme,
            typography = m3Typography,
            content = content,
        )
    }
}
