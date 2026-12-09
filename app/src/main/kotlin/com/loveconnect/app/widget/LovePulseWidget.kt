package com.loveconnect.app.widget

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.loveconnect.app.MainActivity
import com.loveconnect.core.common.time.MonthsaryCalculator
import com.loveconnect.core.database.prefs.LovePreferencesRepository
import kotlinx.coroutines.flow.first
import java.time.LocalDate

class LovePulseWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val profile = LovePreferencesRepository(context).profileFlow.first()
        val start = runCatching { LocalDate.parse(profile.relationshipStartIso) }.getOrElse { LocalDate.now().minusMonths(8) }
        val duration = MonthsaryCalculator.durationBetween(start, LocalDate.now())
        val next = MonthsaryCalculator.nextMonthsary(start, LocalDate.now(), profile.monthEndPolicy)

        provideContent {
            Column(
                verticalAlignment = Alignment.CenterVertically,
                modifier = GlanceModifier
                    .fillMaxSize()
                    .cornerRadius(20.dp)
                    .background(Color(0xFF181818))
                    .clickable(actionStartActivity<MainActivity>())
                    .padding(16.dp),
            ) {
                Text(
                    text = "${profile.myName} & ${profile.partnerName}",
                    style = TextStyle(
                        color = ColorProvider(Color(0xFFC97A82)),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                )
                Spacer(modifier = GlanceModifier.height(4.dp))
                Text(
                    text = "${duration.totalDays} days together",
                    style = TextStyle(
                        color = ColorProvider(Color(0xFFF5F3EF)),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                )
                Spacer(modifier = GlanceModifier.height(4.dp))
                Text(
                    text = "${next.title} in ${next.daysRemaining}d · Tap to poke",
                    style = TextStyle(
                        color = ColorProvider(Color(0xFFC8C3BC)),
                        fontSize = 12.sp,
                    ),
                )
            }
        }
    }
}

class LovePulseWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = LovePulseWidget()
}
