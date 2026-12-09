package com.loveconnect.core.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.loveconnect.core.common.model.CustomThemeSpec
import com.loveconnect.core.common.model.ThemePresetId
import java.util.Locale
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Layer 2 Semantic Color System bound dynamically from any arbitrary user seed hex color.
 * Mathematically enforces WCAG 2.2 AA contrast (>= 4.5:1 body, >= 4.5:1 buttons/danger/pills, >= 3.0:1 UI)
 * while maintaining monotonic elevation and visible borders across all approved dark bases.
 */
@Immutable
data class LoveColorSystem(
    val isDark: Boolean,
    // Surfaces (Flat — zero background gradients!)
    val canvas: Color,
    val surfacePrimary: Color,
    val surfaceSecondary: Color,
    val surfaceSubtle: Color,
    val surfaceElevated: Color,
    val surfaceAccentSubtle: Color,
    // Full-perimeter borders (never single-sided)
    val borderPrimary: Color,
    val borderSubtle: Color,
    val borderAction: Color,
    // Text
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val textOnAction: Color,
    val textOnError: Color,
    val textOnPill: Color,
    val textAccent: Color,
    // Actions
    val actionPrimary: Color,
    val actionPrimaryPressed: Color,
    val actionSecondary: Color,
    val actionSecondaryPressed: Color,
    // Icons
    val iconDefault: Color,
    val iconSubtle: Color,
    val iconAccent: Color,
    // Overlays
    val scrimBase: Color,
    // Domain semantics (never used alone — always paired with Phosphor icon + label)
    val success: Color,
    val warning: Color,
    val error: Color,
    val errorPressed: Color,
    val periodTone: Color,
    val fertileTone: Color,
    val pillTone: Color,
    val intimacyTone: Color,
)

enum class ReadabilityBadge(val label: String) {
    AAA_CRISP("AAA crisp"),
    AA_CLEAR("AA clear"),
    LOW_CONTRAST("Increase scrim"),
}

data class OklchColor(val l: Double, val c: Double, val hDeg: Double)

object OklchThemeCompiler {

    // Approved dark base surfaces (monotonic canvas -> elevated surfaces & visible borders)
    val ALLOWED_DARK_BASES = listOf("#000000", "#131209", "#181818", "#1F1F1F")
    private val STRICT_HEX_RE = Regex("^[0-9A-Fa-f]{6}([0-9A-Fa-f]{2})?$")

    private val DARK_INK = Color(0xFF181818)
    private val LIGHT_INK = Color(0xFFFAF8F5)

    fun compile(spec: CustomThemeSpec): LoveColorSystem {
        val seedColor = parseHexOrDefault(spec.primarySeedHex, Color(0xFFC97A82))
        val seedOklch = srgbToOklch(seedColor)
        // Preserve achromatic neutral picks instead of injecting arbitrary atan2 hue noise
        val isAchromatic = seedOklch.c < 0.005
        val safeChroma = if (isAchromatic) 0.0 else seedOklch.c.coerceIn(0.03, 0.16)
        val hue = if (isAchromatic) 0.0 else seedOklch.hDeg

        return if (spec.isDark) {
            compileDark(spec, hue, safeChroma)
        } else {
            compileLight(hue, safeChroma)
        }
    }

    private fun compileDark(spec: CustomThemeSpec, hue: Double, chroma: Double): LoveColorSystem {
        val baseHex = if (spec.darkSurfaceBaseHex.uppercase(Locale.US) in ALLOWED_DARK_BASES) {
            spec.darkSurfaceBaseHex.uppercase(Locale.US)
        } else {
            "#181818"
        }
        val canvas = parseHexOrDefault(baseHex, Color(0xFF181818))
        val surfacePrimary = when (baseHex) {
            "#000000" -> Color(0xFF181818)
            "#131209" -> Color(0xFF1D1C13)
            "#181818" -> Color(0xFF1F1F1F)
            else -> Color(0xFF272727) // #1F1F1F canvas -> #272727 cards
        }
        val surfaceSecondary = when (baseHex) {
            "#1F1F1F" -> Color(0xFF313131)
            else -> Color(0xFF272727)
        }
        val surfaceSubtle = canvas
        val surfaceElevated = Color(0xFF313131)
        val surfaceAccentSubtle = oklchToColor(OklchColor(0.26, min(chroma * 0.45, 0.06), hue))

        val borderPrimary = when (baseHex) {
            "#1F1F1F" -> Color(0xFF3D3D3D)
            else -> Color(0xFF353535)
        }
        val borderSubtle = when (baseHex) {
            "#1F1F1F" -> Color(0xFF313131)
            else -> Color(0xFF2B2B2B)
        }

        val textPrimary = Color(0xFFF5F3EF)
        val textSecondary = Color(0xFFC8C3BC)
        // >= 4.9:1 on #313131 surfaceElevated and >= 6.4:1 on #1F1F1F surfacePrimary
        val textTertiary = Color(0xFFA6A19A)

        val (actionPrimary, textOnAction, resolvedL) = resolveAccessibleActionPair(
            targetLightness = 0.72,
            chroma = chroma,
            hue = hue,
        )
        val actionPrimaryPressed = oklchToColor(OklchColor((resolvedL - 0.08).coerceIn(0.20, 0.90), chroma, hue))

        val textAccent = ensureContrastAgainst(
            candidateL = 0.78,
            chroma = min(chroma, 0.13),
            hue = hue,
            background = surfacePrimary,
            minRatio = 4.5,
            preferLighter = true,
        )

        // Dark mode Danger: #B83D3D with #FAF8F5 -> 5.4:1 (passes WCAG AA cleanly!)
        val errorBg = Color(0xFFB83D3D)
        val errorPressed = Color(0xFF993030)
        val textOnError = LIGHT_INK

        return LoveColorSystem(
            isDark = true,
            canvas = canvas,
            surfacePrimary = surfacePrimary,
            surfaceSecondary = surfaceSecondary,
            surfaceSubtle = surfaceSubtle,
            surfaceElevated = surfaceElevated,
            surfaceAccentSubtle = surfaceAccentSubtle,
            borderPrimary = borderPrimary,
            borderSubtle = borderSubtle,
            borderAction = textAccent,
            textPrimary = textPrimary,
            textSecondary = textSecondary,
            textTertiary = textTertiary,
            textOnAction = textOnAction,
            textOnError = textOnError,
            textOnPill = DARK_INK,
            textAccent = textAccent,
            actionPrimary = actionPrimary,
            actionPrimaryPressed = actionPrimaryPressed,
            actionSecondary = surfaceSecondary,
            actionSecondaryPressed = surfaceElevated,
            iconDefault = textPrimary,
            iconSubtle = textSecondary,
            iconAccent = textAccent,
            scrimBase = canvas,
            success = Color(0xFF6FB98F),
            warning = Color(0xFFE0B45C),
            error = errorBg,
            errorPressed = errorPressed,
            periodTone = Color(0xFFD97C86),
            fertileTone = Color(0xFF7CB89B),
            pillTone = Color(0xFF8CAAD8),
            intimacyTone = textAccent,
        )
    }

    private fun compileLight(hue: Double, chroma: Double): LoveColorSystem {
        val canvas = oklchToColor(OklchColor(0.975, min(chroma * 0.10, 0.012), hue))
        val surfacePrimary = Color(0xFFFFFFFF)
        val surfaceSecondary = oklchToColor(OklchColor(0.945, min(chroma * 0.12, 0.016), hue))
        val surfaceSubtle = oklchToColor(OklchColor(0.96, min(chroma * 0.10, 0.014), hue))
        val surfaceElevated = Color(0xFFFFFFFF)
        val surfaceAccentSubtle = oklchToColor(OklchColor(0.92, min(chroma * 0.35, 0.045), hue))

        val textPrimary = Color(0xFF181818)
        val textSecondary = Color(0xFF4F4B47)
        // >= 4.9:1 on surfaceAccentSubtle (L=0.92) and >= 6.4:1 on #FFFFFF
        val textTertiary = Color(0xFF605B55)

        val (actionPrimary, textOnAction, resolvedL) = resolveAccessibleActionPair(
            targetLightness = 0.48,
            chroma = chroma,
            hue = hue,
        )
        val actionPrimaryPressed = oklchToColor(OklchColor((resolvedL - 0.07).coerceIn(0.18, 0.88), chroma, hue))

        val textAccent = ensureContrastAgainst(
            candidateL = 0.44,
            chroma = min(chroma, 0.14),
            hue = hue,
            background = surfacePrimary,
            minRatio = 4.5,
            preferLighter = false,
        )

        val errorBg = Color(0xFFB53B3B)
        val errorPressed = Color(0xFF942D2D)

        return LoveColorSystem(
            isDark = false,
            canvas = canvas,
            surfacePrimary = surfacePrimary,
            surfaceSecondary = surfaceSecondary,
            surfaceSubtle = surfaceSubtle,
            surfaceElevated = surfaceElevated,
            surfaceAccentSubtle = surfaceAccentSubtle,
            borderPrimary = Color(0xFFDCD6CE),
            borderSubtle = Color(0xFFEAE5DE),
            borderAction = textAccent,
            textPrimary = textPrimary,
            textSecondary = textSecondary,
            textTertiary = textTertiary,
            textOnAction = textOnAction,
            textOnError = LIGHT_INK,
            textOnPill = LIGHT_INK,
            textAccent = textAccent,
            actionPrimary = actionPrimary,
            actionPrimaryPressed = actionPrimaryPressed,
            actionSecondary = surfaceSecondary,
            actionSecondaryPressed = Color(0xFFE3DDD5),
            iconDefault = textPrimary,
            iconSubtle = textSecondary,
            iconAccent = textAccent,
            scrimBase = Color(0xFFFAF6F0),
            success = Color(0xFF2D7A52),
            warning = Color(0xFF9A6612),
            error = errorBg,
            errorPressed = errorPressed,
            periodTone = Color(0xFFB34452),
            fertileTone = Color(0xFF2F7D5B),
            pillTone = Color(0xFF3A629B),
            intimacyTone = textAccent,
        )
    }

    private fun resolveAccessibleActionPair(
        targetLightness: Double,
        chroma: Double,
        hue: Double,
    ): Triple<Color, Color, Double> {
        var l = targetLightness
        var bg = oklchToColor(OklchColor(l, chroma, hue))
        val cLight = contrastRatio(LIGHT_INK, bg)
        val cDark = contrastRatio(DARK_INK, bg)

        if (max(cLight, cDark) >= 4.5) {
            return Triple(bg, if (cDark >= cLight) DARK_INK else LIGHT_INK, l)
        }

        val preferDarkInk = cDark >= cLight
        repeat(24) {
            l = if (preferDarkInk) min(0.92, l + 0.03) else max(0.20, l - 0.03)
            bg = oklchToColor(OklchColor(l, chroma, hue))
            val ink = if (preferDarkInk) DARK_INK else LIGHT_INK
            if (contrastRatio(ink, bg) >= 4.6) return Triple(bg, ink, l)
        }
        val ink = if (contrastRatio(DARK_INK, bg) >= contrastRatio(LIGHT_INK, bg)) DARK_INK else LIGHT_INK
        return Triple(bg, ink, l)
    }

    private fun ensureContrastAgainst(
        candidateL: Double,
        chroma: Double,
        hue: Double,
        background: Color,
        minRatio: Double,
        preferLighter: Boolean,
    ): Color {
        var l = candidateL
        repeat(28) {
            val c = oklchToColor(OklchColor(l, chroma, hue))
            if (contrastRatio(c, background) >= minRatio) return c
            l = if (preferLighter) min(0.96, l + 0.025) else max(0.18, l - 0.025)
        }
        return if (preferLighter) LIGHT_INK else DARK_INK
    }

    /**
     * Honest worst-case WCAG scrim evaluation over bright/high-contrast photos.
     * Blur softens edges visually but does not reduce luminance, so readability is strictly scrim-governed.
     */
    fun evaluateWallpaperReadability(scrimOpacity: Float): ReadabilityBadge {
        return when {
            scrimOpacity >= 0.78f -> ReadabilityBadge.AAA_CRISP
            scrimOpacity >= 0.64f -> ReadabilityBadge.AA_CLEAR
            else -> ReadabilityBadge.LOW_CONTRAST
        }
    }

    fun presetSpec(preset: ThemePresetId): CustomThemeSpec {
        return when (preset) {
            ThemePresetId.WARM_PARCHMENT -> CustomThemeSpec(
                presetId = preset,
                primarySeedHex = "#B85A4A",
                secondarySeedHex = "#7E6454",
                isDark = false,
            )
            ThemePresetId.MIDNIGHT_VELVET -> CustomThemeSpec(
                presetId = preset,
                primarySeedHex = "#C97A82",
                secondarySeedHex = "#8B6F5C",
                isDark = true,
                darkSurfaceBaseHex = "#181818",
            )
            ThemePresetId.MATCHA_LINEN -> CustomThemeSpec(
                presetId = preset,
                primarySeedHex = "#4D6B53",
                secondarySeedHex = "#7A7365",
                isDark = false,
            )
            ThemePresetId.CANDLELIT_ESPRESSO -> CustomThemeSpec(
                presetId = preset,
                primarySeedHex = "#C68B49",
                secondarySeedHex = "#7C6450",
                isDark = true,
                darkSurfaceBaseHex = "#131209",
            )
            ThemePresetId.CUSTOM_STUDIO -> CustomThemeSpec(
                presetId = preset,
                primarySeedHex = "#8C5E83",
                secondarySeedHex = "#6D6875",
                isDark = true,
                darkSurfaceBaseHex = "#181818",
            )
        }
    }

    fun parseHexOrDefault(hex: String, fallback: Color): Color {
        val cleaned = hex.trim().removePrefix("#")
        if (!STRICT_HEX_RE.matches(cleaned)) return fallback
        return try {
            val rgb = when (cleaned.length) {
                6 -> 0xFF000000L or cleaned.toLong(16)
                8 -> cleaned.toLong(16)
                else -> return fallback
            }
            Color(rgb)
        } catch (_: NumberFormatException) {
            fallback
        }
    }

    fun colorToHex(color: Color): String {
        val r = (color.red * 255f).roundToInt().coerceIn(0, 255)
        val g = (color.green * 255f).roundToInt().coerceIn(0, 255)
        val b = (color.blue * 255f).roundToInt().coerceIn(0, 255)
        return String.format(Locale.US, "#%02X%02X%02X", r, g, b)
    }

    // --- WCAG 2.2 Relative Luminance & Contrast Ratio ---

    fun contrastRatio(fg: Color, bg: Color): Double {
        val l1 = relativeLuminance(fg)
        val l2 = relativeLuminance(bg)
        val lighter = max(l1, l2)
        val darker = min(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }

    private fun relativeLuminance(c: Color): Double {
        val r = srgbToLinear(c.red.toDouble())
        val g = srgbToLinear(c.green.toDouble())
        val b = srgbToLinear(c.blue.toDouble())
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    // --- Björn Ottosson OKLab / OKLCH Perceptual Color Space Math ---

    fun srgbToOklch(color: Color): OklchColor {
        val r = srgbToLinear(color.red.toDouble())
        val g = srgbToLinear(color.green.toDouble())
        val b = srgbToLinear(color.blue.toDouble())

        val l = 0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b
        val m = 0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b
        val s = 0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b

        val lCube = cbrt(l)
        val mCube = cbrt(m)
        val sCube = cbrt(s)

        val okL = 0.2104542553 * lCube + 0.7936177850 * mCube - 0.0040720468 * sCube
        val okA = 1.9779984951 * lCube - 2.4285922050 * mCube + 0.4505937099 * sCube
        val okB = 0.0259040371 * lCube + 0.7827717662 * mCube - 0.8086757660 * sCube

        val c = sqrt(okA * okA + okB * okB)
        var h = atan2(okB, okA) * 180.0 / PI
        if (h < 0) h += 360.0
        return OklchColor(okL.coerceIn(0.0, 1.0), c, h)
    }

    fun oklchToColor(oklch: OklchColor): Color {
        val rad = oklch.hDeg * PI / 180.0
        val okA = oklch.c * cos(rad)
        val okB = oklch.c * sin(rad)

        val lCube = oklch.l + 0.3963377774 * okA + 0.2158037573 * okB
        val mCube = oklch.l - 0.1055613458 * okA - 0.0638541728 * okB
        val sCube = oklch.l - 0.0894841775 * okA - 1.2914855480 * okB

        val l = lCube * lCube * lCube
        val m = mCube * mCube * mCube
        val s = sCube * sCube * sCube

        val rLin = +4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s
        val gLin = -1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s
        val bLin = -0.0041960863 * l - 0.7034186147 * m + 1.7076147010 * s

        return Color(
            red = linearToSrgb(rLin).toFloat().coerceIn(0f, 1f),
            green = linearToSrgb(gLin).toFloat().coerceIn(0f, 1f),
            blue = linearToSrgb(bLin).toFloat().coerceIn(0f, 1f),
            alpha = 1f,
        )
    }

    private fun srgbToLinear(c: Double): Double =
        if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)

    private fun linearToSrgb(c: Double): Double {
        val clamped = c.coerceIn(0.0, 1.0)
        return if (clamped <= 0.0031308) 12.92 * clamped else 1.055 * clamped.pow(1.0 / 2.4) - 0.055
    }
}
