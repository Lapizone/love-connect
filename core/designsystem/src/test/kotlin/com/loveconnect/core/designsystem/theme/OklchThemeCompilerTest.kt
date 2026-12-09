package com.loveconnect.core.designsystem.theme

import androidx.compose.ui.unit.dp
import com.loveconnect.core.common.model.CustomThemeSpec
import com.loveconnect.core.common.model.ThemePresetId
import com.loveconnect.core.designsystem.tokens.LoveRadius
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OklchThemeCompilerTest {

    private val extremeHexPalette = listOf(
        "#FFFFFF", "#000000", "#FFFF00", "#00FFFF", "#FF00AA",
        "#FFE4EC", "#B85A4A", "#C97A82", "#4D6B53", "#C68B49",
        "#1E3A8A", "#FF4500", "#98FB98", "#808080", "#E6E6FA",
    )

    @Test
    fun `every arbitrary user color satisfies WCAG AA across body, tertiary, action, danger, and pill surfaces`() {
        for (hex in extremeHexPalette) {
            for (isDark in listOf(true, false)) {
                val compiled = OklchThemeCompiler.compile(
                    CustomThemeSpec(
                        presetId = ThemePresetId.CUSTOM_STUDIO,
                        primarySeedHex = hex,
                        isDark = isDark,
                    ),
                )

                val bodyContrast = OklchThemeCompiler.contrastRatio(compiled.textPrimary, compiled.surfacePrimary)
                val secondaryContrast = OklchThemeCompiler.contrastRatio(compiled.textSecondary, compiled.surfacePrimary)
                val tertiaryOnAccent = OklchThemeCompiler.contrastRatio(compiled.textTertiary, compiled.surfaceAccentSubtle)
                val tertiaryOnElevated = OklchThemeCompiler.contrastRatio(compiled.textTertiary, compiled.surfaceElevated)
                val actionContrast = OklchThemeCompiler.contrastRatio(compiled.textOnAction, compiled.actionPrimary)
                val dangerContrast = OklchThemeCompiler.contrastRatio(compiled.textOnError, compiled.error)
                val pillContrast = OklchThemeCompiler.contrastRatio(compiled.textOnPill, compiled.pillTone)
                val accentTextContrast = OklchThemeCompiler.contrastRatio(compiled.textAccent, compiled.surfacePrimary)

                assertTrue("Primary text contrast failed for $hex (dark=$isDark): $bodyContrast", bodyContrast >= 7.0)
                assertTrue("Secondary text contrast failed for $hex (dark=$isDark): $secondaryContrast", secondaryContrast >= 4.5)
                assertTrue("Tertiary on accent contrast failed for $hex (dark=$isDark): $tertiaryOnAccent", tertiaryOnAccent >= 4.5)
                assertTrue("Tertiary on elevated contrast failed for $hex (dark=$isDark): $tertiaryOnElevated", tertiaryOnElevated >= 4.5)
                assertTrue("Action button contrast failed for $hex (dark=$isDark): $actionContrast", actionContrast >= 4.5)
                assertTrue("Danger button contrast failed for $hex (dark=$isDark): $dangerContrast", dangerContrast >= 4.5)
                assertTrue("Pill contrast failed for $hex (dark=$isDark): $pillContrast", pillContrast >= 4.5)
                assertTrue("Accent text contrast failed for $hex (dark=$isDark): $accentTextContrast", accentTextContrast >= 4.5)
            }
        }
    }

    @Test
    fun `dark bases maintain distinct borders and honest readability scrims`() {
        for (base in OklchThemeCompiler.ALLOWED_DARK_BASES) {
            val compiled = OklchThemeCompiler.compile(
                CustomThemeSpec(isDark = true, darkSurfaceBaseHex = base),
            )
            assertTrue(
                "Border must remain visibly distinct from canvas for $base",
                OklchThemeCompiler.contrastRatio(compiled.borderPrimary, compiled.canvas) > 1.2,
            )
        }
        assertEquals(ReadabilityBadge.AAA_CRISP, OklchThemeCompiler.evaluateWallpaperReadability(0.80f))
        assertEquals(ReadabilityBadge.AA_CLEAR, OklchThemeCompiler.evaluateWallpaperReadability(0.68f))
        assertEquals(ReadabilityBadge.LOW_CONTRAST, OklchThemeCompiler.evaluateWallpaperReadability(0.50f))
    }

    @Test
    fun `nested radius formula matches exact design contract`() {
        assertEquals(8.dp, LoveRadius.nestedRadius(outer = 16.dp, gap = 8.dp))
        assertEquals(16.dp, LoveRadius.nestedRadius(outer = 24.dp, gap = 8.dp))
        assertEquals(0.dp, LoveRadius.nestedRadius(outer = 8.dp, gap = 8.dp))
    }
}
