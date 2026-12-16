package com.loveconnect.app.feature.health

import android.app.KeyguardManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.loveconnect.app.data.LoveRepository
import com.loveconnect.core.common.time.LoveTimeFormatter
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import com.loveconnect.core.designsystem.components.LoveButton
import com.loveconnect.core.designsystem.components.LoveButtonVariant
import com.loveconnect.core.designsystem.components.LoveIcon
import com.loveconnect.core.designsystem.icons.LoveIcons
import com.loveconnect.core.designsystem.theme.LoveConnectTheme
import com.loveconnect.core.designsystem.theme.LoveTheme
import com.loveconnect.core.designsystem.tokens.LoveRadius
import com.loveconnect.core.designsystem.tokens.LoveSpacing
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * Full-screen lockscreen Pill Alarm UI with Dismiss, Snooze, and 1-tap Mark Pill Taken.
 * Stops alarm audio & vibration immediately when any action is tapped.
 */
@AndroidEntryPoint
class PillAlarmActivity : ComponentActivity() {

    @Inject
    lateinit var repository: LoveRepository

    private var ringtone: Ringtone? = null
    private var vibrator: Vibrator? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val pillName = intent.getStringExtra(PillAlarmReceiver.EXTRA_PILL_NAME)?.ifBlank { "Daily pill" } ?: "Daily pill"
        val snoozeMin = intent.getIntExtra(PillAlarmReceiver.EXTRA_SNOOZE_MIN, 15).coerceIn(5, 60)
        val urgent = intent.getBooleanExtra(PillAlarmReceiver.EXTRA_URGENT, false)
        val discreet = intent.getBooleanExtra(PillAlarmReceiver.EXTRA_DISCREET, false)

        startAlarmFeedback()
        lifecycleScope.launch {
            delay(65_000L)
            stopAlarmFeedback()
        }

        setContent {
            LoveConnectTheme {
                val colors = LoveTheme.colors
                val pulse = rememberInfiniteTransition(label = "pill_alarm_pulse")
                val scale by pulse.animateFloat(
                    initialValue = 0.94f,
                    targetValue = 1.12f,
                    animationSpec = infiniteRepeatable(tween(750), RepeatMode.Reverse),
                    label = "pill_alarm_scale",
                )
                val nowLabel = LoveTimeFormatter.formatEpochTime(System.currentTimeMillis(), use24Hour = false)

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFF120E11))
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .padding(LoveSpacing.Space300),
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .widthIn(max = 420.dp),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(116.dp)
                                .graphicsLayer { scaleX = scale; scaleY = scale }
                                .clip(CircleShape)
                                .background(colors.actionPrimary.copy(alpha = 0.22f))
                                .border(2.dp, colors.actionPrimary, CircleShape),
                        ) {
                            LoveIcon(
                                iconRes = LoveIcons.Bell,
                                contentDescription = null,
                                tint = colors.actionPrimary,
                                size = 46.dp,
                            )
                        }
                        Spacer(modifier = Modifier.height(LoveSpacing.Space200))
                        Text(
                            text = nowLabel,
                            style = LoveTheme.type.monoHero,
                            color = Color.White,
                        )
                        Spacer(modifier = Modifier.height(LoveSpacing.Space75))
                        Text(
                            text = if (discreet) "Daily check-in" else pillName,
                            style = LoveTheme.type.heading4,
                            color = Color.White,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(modifier = Modifier.height(LoveSpacing.Space50))
                        Text(
                            text = if (discreet) "Time for your scheduled Love Connect check-in." else "Time to take today's pill. Synced for both of you.",
                            style = LoveTheme.type.body4,
                            color = Color(0xFFD5C8CD),
                            textAlign = TextAlign.Center,
                        )
                    }

                    Column(
                        verticalArrangement = Arrangement.spacedBy(LoveSpacing.Space100),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .widthIn(max = 420.dp)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(LoveRadius.R24))
                            .background(Color(0xFF1D171B))
                            .border(1.dp, Color(0xFF392D34), RoundedCornerShape(LoveRadius.R24))
                            .padding(LoveSpacing.Space200),
                    ) {
                        LoveButton(
                            text = if (discreet) "Mark done" else "Mark pill taken",
                            leadingIcon = LoveIcons.CheckCircle,
                            variant = LoveButtonVariant.Primary,
                            onClick = {
                                stopAlarmFeedback()
                                dismissKeyguardIfNeeded()
                                lifecycleScope.launch {
                                    runCatching { repository.togglePillIntake(LocalDate.now().toString(), true) }
                                    finish()
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        LoveButton(
                            text = "Snooze $snoozeMin min",
                            leadingIcon = LoveIcons.Clock,
                            variant = LoveButtonVariant.Secondary,
                            onClick = {
                                stopAlarmFeedback()
                                sendBroadcast(
                                    Intent(this@PillAlarmActivity, PillAlarmReceiver::class.java).apply {
                                        action = PillAlarmReceiver.ACTION_SNOOZE
                                        putExtra(PillAlarmReceiver.EXTRA_PILL_NAME, pillName)
                                        putExtra(PillAlarmReceiver.EXTRA_SNOOZE_MIN, snoozeMin)
                                        putExtra(PillAlarmReceiver.EXTRA_URGENT, urgent)
                                        putExtra(PillAlarmReceiver.EXTRA_DISCREET, discreet)
                                    },
                                )
                                finish()
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        LoveButton(
                            text = "Dismiss",
                            leadingIcon = LoveIcons.Close,
                            variant = LoveButtonVariant.Tertiary,
                            onClick = {
                                stopAlarmFeedback()
                                PillAlarmReceiver.cancelActiveAlarmNotification(this@PillAlarmActivity)
                                finish()
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }

    private fun startAlarmFeedback() {
        runCatching {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val r = RingtoneManager.getRingtone(applicationContext, uri)
            if (r != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    r.isLooping = true
                }
                r.audioAttributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                r.play()
                ringtone = r
            }
        }
        runCatching {
            val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            vibrator = vib
            val pattern = longArrayOf(0, 500, 350, 500, 350)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib?.vibrate(VibrationEffect.createWaveform(pattern, 0))
            } else {
                @Suppress("DEPRECATION")
                vib?.vibrate(pattern, 0)
            }
        }
        getSystemService(NotificationManager::class.java)?.cancel(PillAlarmReceiver.NOTIF_ID)
    }

    private fun stopAlarmFeedback() {
        runCatching { ringtone?.stop() }
        ringtone = null
        runCatching { vibrator?.cancel() }
        vibrator = null
    }

    private fun dismissKeyguardIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                getSystemService(KeyguardManager::class.java)?.requestDismissKeyguard(this, null)
            }
        }
    }

    override fun onStop() {
        stopAlarmFeedback()
        super.onStop()
    }

    override fun onDestroy() {
        stopAlarmFeedback()
        super.onDestroy()
    }
}
