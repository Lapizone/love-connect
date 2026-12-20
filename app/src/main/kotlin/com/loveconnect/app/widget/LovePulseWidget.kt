package com.loveconnect.app.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.loveconnect.app.MainActivity
import com.loveconnect.core.common.time.MonthsaryCalculator
import com.loveconnect.core.database.prefs.LovePreferencesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate

/**
 * Revamped 4x2 Couple Dashboard Widget:
 *  - High-DPI Canvas-rendered atmospheric backdrop respecting 5 customizable styles
 *    (`VELVET_BANNER`, `GLASS_SPLIT`, `POLAROID_DUO`, `MINIMAL_DARK`, `MATCH_THEME`)
 *  - Circular partner avatar, hero days-together counter, monthsary progress bar, live mood chip
 *  - Interactive 1-tap Glance actions: Snap Photo (Widget Camera) & Open Love Connect
 */
class LovePulseWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val prefsRepo = LovePreferencesRepository(context)
        val profile = prefsRepo.profileFlow.first()
        val themeSpec = prefsRepo.themeSpecFlow.first()

        val start = runCatching { LocalDate.parse(profile.relationshipStartIso) }.getOrElse { LocalDate.now().minusMonths(8) }
        val today = LocalDate.now()
        val duration = MonthsaryCalculator.durationBetween(start, today)
        val next = MonthsaryCalculator.nextMonthsary(start, today, profile.monthEndPolicy)
        val monthProgress = ((30 - next.daysRemaining.coerceIn(0, 30)).toFloat() / 30f).coerceIn(0.08f, 1f)

        val accentColorInt = runCatching {
            val hex = profile.widgetAccentHex.ifBlank {
                if (profile.widget4x2Style == "MATCH_THEME") themeSpec.primarySeedHex else "#E5987E"
            }
            android.graphics.Color.parseColor(hex)
        }.getOrDefault(android.graphics.Color.parseColor("#E5987E"))

        val backdropBmp = withContext(Dispatchers.IO) {
            render4x2Backdrop(
                style = profile.widget4x2Style,
                accentColor = accentColorInt,
                progress = monthProgress,
                showBar = profile.widgetShowMonthsary,
            )
        }
        val avatarBmp = withContext(Dispatchers.IO) {
            loadCircularAvatar(profile.partnerAvatarPath, 112, accentColorInt)
        }

        val openHome = actionStartActivity<MainActivity>(
            actionParametersOf(ActionParameters.Key<String>("lc_route") to "home"),
        )
        val openCam = actionStartActivity<MainActivity>(
            actionParametersOf(ActionParameters.Key<String>("lc_route") to "camera_widget"),
        )

        val accentCompose = Color(accentColorInt)
        val textPrimary = if (profile.widget4x2Style == "POLAROID_DUO") Color(0xFF231D1F) else Color(0xFFFAF6F5)
        val textSub = if (profile.widget4x2Style == "POLAROID_DUO") Color(0xFF6B5D61) else Color(0xFFCBBFC3)

        provideContent {
            Box(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .cornerRadius(24.dp)
                    .clickable(openHome),
            ) {
                Image(
                    provider = ImageProvider(backdropBmp),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = GlanceModifier.fillMaxSize().cornerRadius(24.dp),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    if (avatarBmp != null) {
                        Image(
                            provider = ImageProvider(avatarBmp),
                            contentDescription = profile.partnerName,
                            contentScale = ContentScale.Fit,
                            modifier = GlanceModifier.size(54.dp).clickable(openHome),
                        )
                        Spacer(modifier = GlanceModifier.width(12.dp))
                    }

                    Column(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = GlanceModifier.defaultWeight(),
                    ) {
                        Text(
                            text = "${profile.myName} & ${profile.partnerName}",
                            style = TextStyle(
                                color = ColorProvider(accentCompose),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            maxLines = 1,
                        )
                        if (profile.widgetShowDays) {
                            Spacer(modifier = GlanceModifier.height(1.dp))
                            Text(
                                text = "${duration.totalDays} days together",
                                style = TextStyle(
                                    color = ColorProvider(textPrimary),
                                    fontSize = 19.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                                maxLines = 1,
                            )
                        }
                        if (profile.widgetShowMonthsary) {
                            Text(
                                text = "${next.title} in ${next.daysRemaining}d",
                                style = TextStyle(
                                    color = ColorProvider(textSub),
                                    fontSize = 11.sp,
                                ),
                                maxLines = 1,
                            )
                        }
                        if (profile.widgetShowMood && profile.partnerMood.isNotBlank()) {
                            Spacer(modifier = GlanceModifier.height(2.dp))
                            Text(
                                text = "${profile.partnerName}: ${profile.partnerMood}",
                                style = TextStyle(
                                    color = ColorProvider(textPrimary.copy(alpha = 0.88f)),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                ),
                                maxLines = 1,
                            )
                        }
                    }

                    if (profile.widgetShowQuickActions) {
                        Spacer(modifier = GlanceModifier.width(8.dp))
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = GlanceModifier
                                    .cornerRadius(14.dp)
                                    .background(accentCompose)
                                    .clickable(openCam)
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                            ) {
                                Text(
                                    text = "Snap",
                                    style = TextStyle(
                                        color = ColorProvider(Color(0xFF161215)),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                )
                            }
                            Spacer(modifier = GlanceModifier.height(6.dp))
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = GlanceModifier
                                    .cornerRadius(14.dp)
                                    .background(Color(0x33FFFFFF))
                                    .clickable(actionRunCallback<RefreshPulseWidgetAction>())
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Text(
                                    text = "Sync",
                                    style = TextStyle(
                                        color = ColorProvider(textPrimary),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Medium,
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    private fun render4x2Backdrop(
        style: String,
        accentColor: Int,
        progress: Float,
        showBar: Boolean,
    ): Bitmap {
        val w = 720
        val h = 300
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val r = 48f
        val rect = RectF(0f, 0f, w.toFloat(), h.toFloat())
        val clip = Path().apply { addRoundRect(rect, r, r, Path.Direction.CW) }
        c.clipPath(clip)

        val basePaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val (c1, c2) = when (style) {
            "GLASS_SPLIT" -> android.graphics.Color.parseColor("#242031") to android.graphics.Color.parseColor("#14121B")
            "POLAROID_DUO" -> android.graphics.Color.parseColor("#FFF8F2") to android.graphics.Color.parseColor("#F5EAE0")
            "MINIMAL_DARK" -> android.graphics.Color.parseColor("#131113") to android.graphics.Color.parseColor("#1B181B")
            else -> android.graphics.Color.parseColor("#23191D") to android.graphics.Color.parseColor("#141013")
        }
        basePaint.shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), c1, c2, Shader.TileMode.CLAMP)
        c.drawRect(rect, basePaint)

        // Subtle accent glow orb
        val orbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(
                if (style == "POLAROID_DUO") 45 else 55,
                android.graphics.Color.red(accentColor),
                android.graphics.Color.green(accentColor),
                android.graphics.Color.blue(accentColor),
            )
        }
        c.drawCircle(w * 0.86f, h * 0.18f, 175f, orbPaint)
        orbPaint.alpha = 28
        c.drawCircle(w * 0.12f, h * 0.92f, 130f, orbPaint)

        // Subtle hairline perimeter border
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.style = Paint.Style.STROKE
            strokeWidth = 3f
            color = android.graphics.Color.argb(
                110,
                android.graphics.Color.red(accentColor),
                android.graphics.Color.green(accentColor),
                android.graphics.Color.blue(accentColor),
            )
        }
        c.drawRoundRect(RectF(2f, 2f, w - 2f, h - 2f), r, r, borderPaint)

        // Integrated bottom monthsary progress bar
        if (showBar) {
            val barLeft = 40f
            val barRight = w - 40f
            val barY = h - 24f
            val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (style == "POLAROID_DUO") android.graphics.Color.argb(35, 35, 29, 31) else android.graphics.Color.argb(45, 255, 255, 255)
            }
            c.drawRoundRect(RectF(barLeft, barY - 4f, barRight, barY + 4f), 8f, 8f, trackPaint)
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentColor }
            val fillRight = barLeft + (barRight - barLeft) * progress
            c.drawRoundRect(RectF(barLeft, barY - 4f, fillRight, barY + 4f), 8f, 8f, fillPaint)
        }

        return bmp
    }

    private fun loadCircularAvatar(path: String, sizePx: Int, ringColor: Int): Bitmap? {
        if (path.isBlank()) return null
        val f = File(path)
        if (!f.exists() || f.length() == 0L) return null
        return runCatching {
            val raw = BitmapFactory.decodeFile(f.absolutePath) ?: return@runCatching null
            val scaled = Bitmap.createScaledBitmap(raw, sizePx, sizePx, true)
            val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            val c = Canvas(out)
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            c.drawCircle(sizePx / 2f, sizePx / 2f, sizePx / 2f - 4f, p)
            p.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
            c.drawBitmap(scaled, Rect(0, 0, sizePx, sizePx), Rect(0, 0, sizePx, sizePx), p)
            p.xfermode = null
            p.style = Paint.Style.STROKE
            p.strokeWidth = 5f
            p.color = ringColor
            c.drawCircle(sizePx / 2f, sizePx / 2f, sizePx / 2f - 3f, p)
            if (scaled !== raw) scaled.recycle()
            raw.recycle()
            out
        }.getOrNull()
    }
}

class RefreshPulseWidgetAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        LovePulseWidget().updateAll(context)
    }
}

class LovePulseWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = LovePulseWidget()
}
