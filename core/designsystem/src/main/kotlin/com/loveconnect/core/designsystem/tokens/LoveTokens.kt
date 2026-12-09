package com.loveconnect.core.designsystem.tokens

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.loveconnect.core.designsystem.R

/**
 * Exact 13-step spacing tokens (anti-slop visual contract — nothing between or outside these values).
 */
object LoveSpacing {
    val Space0: Dp = 0.dp
    val Space25: Dp = 2.dp
    val Space50: Dp = 4.dp
    val Space75: Dp = 8.dp
    val Space100: Dp = 12.dp
    val Space200: Dp = 16.dp
    val Space300: Dp = 24.dp
    val Space400: Dp = 32.dp
    val Space500: Dp = 40.dp
    val Space600: Dp = 48.dp
    val Space700: Dp = 64.dp
    val Space800: Dp = 80.dp
    val Space900: Dp = 96.dp

    val MinTouchTarget: Dp = 48.dp
}

/**
 * Exact Tailwind radius scale + mathematical Nested Radius Formula:
 * innerRadius = outerRadius - gap (when gap < 32dp and result > 2dp).
 */
object LoveRadius {
    val R0: Dp = 0.dp
    val R2: Dp = 2.dp
    val R4: Dp = 4.dp
    val R6: Dp = 6.dp
    val R8: Dp = 8.dp
    val R12: Dp = 12.dp
    val R16: Dp = 16.dp
    val R24: Dp = 24.dp
    val Full: Dp = 9999.dp

    private val ALLOWED = listOf(0f, 2f, 4f, 6f, 8f, 12f, 16f, 24f)

    fun nestedRadius(outer: Dp, gap: Dp): Dp {
        if (gap.value >= 32f) return outer
        val raw = outer.value - gap.value
        if (raw <= 2f) return R0
        val snapped = ALLOWED.minByOrNull { kotlin.math.abs(it - raw) } ?: raw
        return snapped.dp
    }
}

/**
 * Weighted decelerating motion curve — never linear or default ease.
 */
object LoveMotion {
    val WeightedCurve = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
    const val LayoutDurationMs = 500
    const val ColorDurationMs = 300
    const val FastFeedbackMs = 200
    const val ActivePressScale = 0.98f
}

val ManropeFontFamily = FontFamily(
    Font(R.font.manrope_regular, FontWeight.Normal),
    Font(R.font.manrope_medium, FontWeight.Medium),
    Font(R.font.manrope_semibold, FontWeight.SemiBold),
    Font(R.font.manrope_bold, FontWeight.Bold),
)

val GeistMonoFontFamily = FontFamily(
    Font(R.font.geist_mono_regular, FontWeight.Normal),
    Font(R.font.geist_mono_medium, FontWeight.Medium),
    Font(R.font.geist_mono_semibold, FontWeight.SemiBold),
    Font(R.font.geist_mono_bold, FontWeight.Bold),
)

/**
 * Named typography tokens snapped strictly to Tailwind type scale (12..60sp).
 * Zero italics, max Bold 700, Geist Mono reserved strictly for tabular numbers/codes/timers.
 */
@Immutable
data class LoveTypography(
    val heading1: TextStyle = TextStyle(fontFamily = ManropeFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 60.sp, lineHeight = 60.sp),
    val heading2: TextStyle = TextStyle(fontFamily = ManropeFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 48.sp, lineHeight = 48.sp),
    val heading3: TextStyle = TextStyle(fontFamily = ManropeFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 36.sp, lineHeight = 40.sp),
    val heading4: TextStyle = TextStyle(fontFamily = ManropeFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 30.sp, lineHeight = 36.sp),
    val heading5: TextStyle = TextStyle(fontFamily = ManropeFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 24.sp, lineHeight = 32.sp),
    val heading6: TextStyle = TextStyle(fontFamily = ManropeFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 28.sp),

    val title1: TextStyle = TextStyle(fontFamily = ManropeFontFamily, fontWeight = FontWeight.Medium, fontSize = 20.sp, lineHeight = 28.sp),
    val title2: TextStyle = TextStyle(fontFamily = ManropeFontFamily, fontWeight = FontWeight.Medium, fontSize = 18.sp, lineHeight = 28.sp),
    val title3: TextStyle = TextStyle(fontFamily = ManropeFontFamily, fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 24.sp),
    val title4: TextStyle = TextStyle(fontFamily = ManropeFontFamily, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp),
    val title5: TextStyle = TextStyle(fontFamily = ManropeFontFamily, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),

    val body1: TextStyle = TextStyle(fontFamily = ManropeFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 24.sp),
    val body2: TextStyle = TextStyle(fontFamily = ManropeFontFamily, fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 24.sp),
    val body3: TextStyle = TextStyle(fontFamily = ManropeFontFamily, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp),
    val body4: TextStyle = TextStyle(fontFamily = ManropeFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    val body5: TextStyle = TextStyle(fontFamily = ManropeFontFamily, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp),
    val body6: TextStyle = TextStyle(fontFamily = ManropeFontFamily, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),

    val buttonLg: TextStyle = TextStyle(fontFamily = ManropeFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 28.sp),
    val buttonMd: TextStyle = TextStyle(fontFamily = ManropeFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 24.sp),
    val buttonSm: TextStyle = TextStyle(fontFamily = ManropeFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    val buttonXsm: TextStyle = TextStyle(fontFamily = ManropeFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, lineHeight = 16.sp),

    val caption1: TextStyle = TextStyle(fontFamily = ManropeFontFamily, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp),
    val caption2: TextStyle = TextStyle(fontFamily = ManropeFontFamily, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
    val caption3: TextStyle = TextStyle(fontFamily = ManropeFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, lineHeight = 16.sp),
    val caption4: TextStyle = TextStyle(fontFamily = ManropeFontFamily, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
    val caption5: TextStyle = TextStyle(fontFamily = ManropeFontFamily, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp),

    // Monospace data tokens strictly for counters, timers, pairing codes, coordinates
    val monoHero: TextStyle = TextStyle(fontFamily = GeistMonoFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 36.sp, lineHeight = 40.sp, fontFeatureSettings = "tnum"),
    val monoTitle: TextStyle = TextStyle(fontFamily = GeistMonoFontFamily, fontWeight = FontWeight.Medium, fontSize = 20.sp, lineHeight = 28.sp, fontFeatureSettings = "tnum"),
    val monoBody: TextStyle = TextStyle(fontFamily = GeistMonoFontFamily, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp, fontFeatureSettings = "tnum"),
    val monoCaption: TextStyle = TextStyle(fontFamily = GeistMonoFontFamily, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp, fontFeatureSettings = "tnum"),
)
