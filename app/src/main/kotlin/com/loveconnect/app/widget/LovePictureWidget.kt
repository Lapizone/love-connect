package com.loveconnect.app.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.os.Build
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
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
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.loveconnect.app.MainActivity
import com.loveconnect.core.common.time.LoveTimeFormatter
import com.loveconnect.core.database.prefs.LovePreferencesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Live Home Screen Picture Widget (Locket / NoteIt style, 100% E2EE synced):
 *  - Displays the latest filtered/edited photo your partner sent directly to your home screen.
 *  - Downsamples strictly to <= 540px RGB_565 so RemoteViews NEVER hits TransactionTooLargeException.
 *  - Supports 2x2 square hero, 4x2 split banner, and 4x4 large photo frame responsively.
 *  - Tapping launches directly into the in-app filtered Widget Camera so you can snap right back!
 */
class LovePictureWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val profile = LovePreferencesRepository(context).profileFlow.first()
        val photoFile = profile.widgetPhotoPath.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
        val needsManualClip = Build.VERSION.SDK_INT < Build.VERSION_CODES.S
        val safeDim = if (needsManualClip) 360 else 440
        val widgetBitmap = withContext(Dispatchers.IO) {
            photoFile?.let { loadSafeWidgetBitmap(it, maxDim = safeDim, applyCornerClip = needsManualClip) }
        }
        val sender = profile.widgetPhotoSender.ifBlank { profile.partnerName }
        val caption = profile.widgetPhotoCaption
        val timeLabel = LoveTimeFormatter.formatEpochTime(profile.widgetPhotoUpdatedAtMs, profile.use24HourTime)

        val openWidgetCam = actionStartActivity<MainActivity>(
            actionParametersOf(ActionParameters.Key<String>("lc_route") to "camera_widget"),
        )

        provideContent {
            val size = LocalSize.current
            val isWideSplit = size.width >= 230.dp && size.height < 210.dp

            if (widgetBitmap == null) {
                // Warm empty frame inviting first partner snap
                Column(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .cornerRadius(24.dp)
                        .background(Color(0xFF1A1719))
                        .clickable(openWidgetCam)
                        .padding(14.dp),
                ) {
                    Text(
                        text = "${profile.myName} & ${profile.partnerName}",
                        style = TextStyle(
                            color = ColorProvider(Color(0xFFD98B9A)),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                    )
                    Spacer(modifier = GlanceModifier.height(6.dp))
                    Text(
                        text = "Snap to widget",
                        style = TextStyle(
                            color = ColorProvider(Color(0xFFFAF6F5)),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                    Spacer(modifier = GlanceModifier.height(4.dp))
                    Text(
                        text = "Tap to send a live photo",
                        style = TextStyle(
                            color = ColorProvider(Color(0xFFB5ACB0)),
                            fontSize = 11.sp,
                        ),
                    )
                }
            } else if (isWideSplit) {
                // 4x2 Couple Banner: Square photo left + live caption, mood & sender right
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .cornerRadius(24.dp)
                        .background(Color(0xFF1A1719))
                        .clickable(openWidgetCam)
                        .padding(10.dp),
                ) {
                    Image(
                        provider = ImageProvider(widgetBitmap),
                        contentDescription = "Partner widget photo",
                        contentScale = ContentScale.Crop,
                        modifier = GlanceModifier
                            .width(104.dp)
                            .height(104.dp)
                            .cornerRadius(16.dp),
                    )
                    Spacer(modifier = GlanceModifier.width(12.dp))
                    Column(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = GlanceModifier.defaultWeight(),
                    ) {
                        Text(
                            text = if (timeLabel.isNotBlank()) "$sender · $timeLabel" else sender,
                            style = TextStyle(
                                color = ColorProvider(Color(0xFFD98B9A)),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            maxLines = 1,
                        )
                        Spacer(modifier = GlanceModifier.height(4.dp))
                        Text(
                            text = caption.ifBlank { profile.partnerMood.ifBlank { "Tap to snap back" } },
                            style = TextStyle(
                                color = ColorProvider(Color(0xFFFAF6F5)),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                            maxLines = 2,
                        )
                        Spacer(modifier = GlanceModifier.height(6.dp))
                        Text(
                            text = "Tap to snap back",
                            style = TextStyle(
                                color = ColorProvider(Color(0xFFA89EA2)),
                                fontSize = 11.sp,
                            ),
                            maxLines = 1,
                        )
                    }
                }
            } else {
                // 2x2 or 4x4 Full-Bleed Locket-Style Photo Frame with sleek frosted caption pill
                Box(
                    contentAlignment = Alignment.BottomStart,
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .cornerRadius(24.dp)
                        .background(Color(0xFF1A1719))
                        .clickable(openWidgetCam),
                ) {
                    Image(
                        provider = ImageProvider(widgetBitmap),
                        contentDescription = "Partner widget photo",
                        contentScale = ContentScale.Crop,
                        modifier = GlanceModifier
                            .fillMaxSize()
                            .cornerRadius(24.dp),
                    )
                    Column(
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .padding(8.dp),
                    ) {
                        Column(
                            modifier = GlanceModifier
                                .cornerRadius(14.dp)
                                .background(Color(0xB8141214))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = if (timeLabel.isNotBlank()) "$sender · $timeLabel" else sender,
                                style = TextStyle(
                                    color = ColorProvider(Color(0xFFE6C9A8)),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                                maxLines = 1,
                            )
                            if (caption.isNotBlank()) {
                                Text(
                                    text = caption,
                                    style = TextStyle(
                                        color = ColorProvider(Color(0xFFFAF6F5)),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                    ),
                                    maxLines = 2,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    companion object {
        suspend fun refreshAll(context: Context) {
            runCatching { LovePictureWidget().updateAll(context.applicationContext) }
            runCatching { LovePulseWidget().updateAll(context.applicationContext) }
        }

        private fun loadSafeWidgetBitmap(file: File, maxDim: Int, applyCornerClip: Boolean): Bitmap? = runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
            var sample = 1
            val srcMax = maxOf(bounds.outWidth, bounds.outHeight)
            while (srcMax / (sample * 2) >= maxDim) {
                sample *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = if (applyCornerClip) Bitmap.Config.ARGB_8888 else Bitmap.Config.RGB_565
            }
            val raw = BitmapFactory.decodeFile(file.absolutePath, decodeOpts) ?: return@runCatching null
            val scale = minOf(1f, maxDim.toFloat() / maxOf(raw.width, raw.height).coerceAtLeast(1))
            val scaled = if (scale < 1f) {
                Bitmap.createScaledBitmap(
                    raw,
                    (raw.width * scale).toInt().coerceAtLeast(1),
                    (raw.height * scale).toInt().coerceAtLeast(1),
                    true,
                ).also { if (it !== raw) raw.recycle() }
            } else raw

            if (!applyCornerClip) return@runCatching scaled
            val output = Bitmap.createBitmap(scaled.width, scaled.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(output)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            val rect = Rect(0, 0, scaled.width, scaled.height)
            val radius = (minOf(scaled.width, scaled.height) * 0.12f)
            canvas.drawRoundRect(RectF(rect), radius, radius, paint)
            paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
            canvas.drawBitmap(scaled, rect, rect, paint)
            scaled.recycle()
            output
        }.getOrNull()
    }
}

class LovePictureWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = LovePictureWidget()
}
