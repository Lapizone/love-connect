package com.loveconnect.app.feature.health

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import com.loveconnect.app.data.LoveRepository
import com.loveconnect.core.network.push.LoveNotificationManager
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.Calendar
import javax.inject.Inject

@AndroidEntryPoint
class PillAlarmReceiver : BroadcastReceiver() {

    @Inject
    lateinit var repository: LoveRepository
    override fun onReceive(context: Context, intent: Intent) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        when (intent.action) {
            ACTION_MARK_TAKEN -> {
                manager.cancel(NOTIF_ID)
                val pending = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    runCatching { repository.togglePillIntake(LocalDate.now().toString(), true) }
                    pending.finish()
                }
                return
            }
            ACTION_SNOOZE -> {
                manager.cancel(NOTIF_ID)
                val snoozeMin = intent.getIntExtra(EXTRA_SNOOZE_MIN, prefs.getInt(KEY_SNOOZE_MIN, 15)).coerceIn(5, 60)
                val title = intent.getStringExtra(EXTRA_PILL_NAME) ?: prefs.getString(KEY_NAME, "Daily pill") ?: "Daily pill"
                val urgent = intent.getBooleanExtra(EXTRA_URGENT, prefs.getBoolean(KEY_URGENT, false))
                val discreet = intent.getBooleanExtra(EXTRA_DISCREET, prefs.getBoolean(KEY_DISCREET, false))
                scheduleSnooze(context, snoozeMin, title, urgent, discreet)
                return
            }
            ACTION_DISMISS -> {
                manager.cancel(NOTIF_ID)
                return
            }
        }

        val urgent = intent.getBooleanExtra(EXTRA_URGENT, prefs.getBoolean(KEY_URGENT, false))
        val discreet = intent.getBooleanExtra(EXTRA_DISCREET, prefs.getBoolean(KEY_DISCREET, false))
        val snoozeMin = intent.getIntExtra(EXTRA_SNOOZE_MIN, prefs.getInt(KEY_SNOOZE_MIN, 15))
        val pillTitle = intent.getStringExtra(EXTRA_PILL_NAME) ?: prefs.getString(KEY_NAME, "Daily pill") ?: "Daily pill"

        val channelId = if (urgent) LoveNotificationManager.CHANNEL_PILL_URGENT else "love_connect_pill_reminders"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (urgent) {
                val alarmAttrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                manager.createNotificationChannel(
                    NotificationChannel(channelId, "Urgent Pill Alarm", NotificationManager.IMPORTANCE_HIGH).apply {
                        description = "Priority alarm reminder for daily pill intake"
                        enableVibration(true)
                        vibrationPattern = longArrayOf(0, 450, 220, 450, 220, 600)
                        setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM), alarmAttrs)
                        setBypassDnd(true)
                    },
                )
            } else {
                manager.createNotificationChannel(
                    NotificationChannel(channelId, "Daily Pill Reminders", NotificationManager.IMPORTANCE_HIGH).apply {
                        enableVibration(true)
                    },
                )
            }
        }

        val openHealthIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)?.apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("lc_route", "health")
        }
        val openPi = openHealthIntent?.let {
            PendingIntent.getActivity(context, 6202, it, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }

        val alarmActivityIntent = Intent(context, PillAlarmActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_PILL_NAME, pillTitle)
            putExtra(EXTRA_URGENT, urgent)
            putExtra(EXTRA_SNOOZE_MIN, snoozeMin)
            putExtra(EXTRA_DISCREET, discreet)
        }
        val alarmActivityPi = PendingIntent.getActivity(
            context,
            6205,
            alarmActivityIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val markTakenIntent = Intent(context, PillAlarmReceiver::class.java).apply {
            action = ACTION_MARK_TAKEN
        }
        val markTakenPi = PendingIntent.getBroadcast(
            context,
            6206,
            markTakenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val snoozeIntent = Intent(context, PillAlarmReceiver::class.java).apply {
            action = ACTION_SNOOZE
            putExtra(EXTRA_PILL_NAME, pillTitle)
            putExtra(EXTRA_URGENT, urgent)
            putExtra(EXTRA_DISCREET, discreet)
            putExtra(EXTRA_SNOOZE_MIN, snoozeMin)
        }
        val snoozePi = PendingIntent.getBroadcast(
            context,
            6203,
            snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val dismissIntent = Intent(context, PillAlarmReceiver::class.java).apply {
            action = ACTION_DISMISS
        }
        val dismissPi = PendingIntent.getBroadcast(
            context,
            6204,
            dismissIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val displayTitle = if (discreet) "Daily check-in" else if (urgent) "Priority reminder: $pillTitle" else pillTitle
        val displayBody = if (discreet) {
            "Tap Love Connect to mark today's check-in."
        } else if (urgent) {
            "Time for today's pill — tap to log it right away."
        } else {
            "Tap Love Connect to log today's pill in your pack."
        }

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(displayTitle)
            .setContentText(displayBody)
            .setPriority(if (urgent) NotificationCompat.PRIORITY_MAX else NotificationCompat.PRIORITY_HIGH)
            .setCategory(if (urgent) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(if (discreet) NotificationCompat.VISIBILITY_PRIVATE else NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(urgent)
            .setAutoCancel(!urgent)
            .setContentIntent(alarmActivityPi)
            .addAction(0, "Mark taken", markTakenPi)
            .addAction(0, "Snooze ${snoozeMin}m", snoozePi)
            .addAction(0, "Dismiss", dismissPi)

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE || manager.canUseFullScreenIntent()) {
            builder.setFullScreenIntent(alarmActivityPi, true)
        }
        manager.notify(NOTIF_ID, builder.build())

        // Reschedule the next day's exact alarm so daily reminders never silently stop after firing once
        if (prefs.getBoolean(KEY_ENABLED, false) && !intent.getBooleanExtra(EXTRA_IS_SNOOZE, false)) {
            val hour = intent.getIntExtra(EXTRA_HOUR, prefs.getInt(KEY_HOUR, 21))
            val minute = intent.getIntExtra(EXTRA_MINUTE, prefs.getInt(KEY_MINUTE, 0))
            scheduleDailyReminder(
                context = context,
                hour = hour,
                minute = minute,
                pillName = pillTitle,
                urgentAlarm = urgent,
                snoozeMinutes = snoozeMin,
                discreet = discreet,
                forceNextDay = true,
            )
        }
    }

    companion object {
        const val NOTIF_ID = 6201
        private const val PREFS_NAME = "lc_pill_alarm_schedule"
        private const val KEY_ENABLED = "enabled"
        private const val KEY_HOUR = "hour"
        private const val KEY_MINUTE = "minute"
        private const val KEY_NAME = "pill_name"
        private const val KEY_URGENT = "urgent"
        private const val KEY_SNOOZE_MIN = "snooze_min"
        private const val KEY_DISCREET = "discreet"
        const val EXTRA_PILL_NAME = "pill_name"
        private const val EXTRA_HOUR = "pill_hour"
        private const val EXTRA_MINUTE = "pill_minute"
        const val EXTRA_URGENT = "pill_urgent"
        const val EXTRA_SNOOZE_MIN = "pill_snooze_min"
        const val EXTRA_DISCREET = "pill_discreet"
        private const val EXTRA_IS_SNOOZE = "pill_is_snooze"
        const val ACTION_MARK_TAKEN = "com.loveconnect.app.PILL_MARK_TAKEN"
        const val ACTION_SNOOZE = "com.loveconnect.app.PILL_SNOOZE"
        const val ACTION_DISMISS = "com.loveconnect.app.PILL_DISMISS"

        fun cancelActiveAlarmNotification(context: Context) {
            runCatching {
                context.getSystemService(NotificationManager::class.java)?.cancel(NOTIF_ID)
            }
        }

        fun triggerTestAlarmNow(
            context: Context,
            pillName: String,
            snoozeMinutes: Int = 15,
            urgent: Boolean = true,
            discreet: Boolean = false,
        ) {
            val intent = Intent(context, PillAlarmReceiver::class.java).apply {
                putExtra(EXTRA_PILL_NAME, pillName.ifBlank { "Daily pill" })
                putExtra(EXTRA_URGENT, urgent)
                putExtra(EXTRA_SNOOZE_MIN, snoozeMinutes.coerceIn(5, 60))
                putExtra(EXTRA_DISCREET, discreet)
                putExtra(EXTRA_IS_SNOOZE, true)
            }
            context.sendBroadcast(intent)
        }

        fun scheduleDailyReminder(
            context: Context,
            hour: Int,
            minute: Int,
            pillName: String,
            urgentAlarm: Boolean = false,
            snoozeMinutes: Int = 15,
            discreet: Boolean = false,
            forceNextDay: Boolean = false,
        ) {
            val safeHour = hour.coerceIn(0, 23)
            val safeMinute = minute.coerceIn(0, 59)
            val safeName = pillName.ifBlank { "Daily pill reminder" }
            val safeSnooze = snoozeMinutes.coerceIn(5, 60)
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                .putBoolean(KEY_ENABLED, true)
                .putInt(KEY_HOUR, safeHour)
                .putInt(KEY_MINUTE, safeMinute)
                .putString(KEY_NAME, safeName)
                .putBoolean(KEY_URGENT, urgentAlarm)
                .putInt(KEY_SNOOZE_MIN, safeSnooze)
                .putBoolean(KEY_DISCREET, discreet)
                .apply()

            runCatching {
                val alarmMgr = context.getSystemService(AlarmManager::class.java) ?: return
                val intent = Intent(context, PillAlarmReceiver::class.java).apply {
                    putExtra(EXTRA_PILL_NAME, safeName)
                    putExtra(EXTRA_HOUR, safeHour)
                    putExtra(EXTRA_MINUTE, safeMinute)
                    putExtra(EXTRA_URGENT, urgentAlarm)
                    putExtra(EXTRA_SNOOZE_MIN, safeSnooze)
                    putExtra(EXTRA_DISCREET, discreet)
                }
                val pi = PendingIntent.getBroadcast(
                    context,
                    NOTIF_ID,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                val cal = Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, safeHour)
                    set(Calendar.MINUTE, safeMinute)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                    if (forceNextDay || timeInMillis <= System.currentTimeMillis() + 5_000L) {
                        add(Calendar.DAY_OF_YEAR, 1)
                    }
                }
                val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmMgr.canScheduleExactAlarms()
                if (urgentAlarm && canExact) {
                    val showIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
                        PendingIntent.getActivity(context, 6209, it, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                    }
                    alarmMgr.setAlarmClock(AlarmManager.AlarmClockInfo(cal.timeInMillis, showIntent), pi)
                } else if (canExact) {
                    alarmMgr.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi)
                } else {
                    alarmMgr.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi)
                }
            }
        }

        private fun scheduleSnooze(
            context: Context,
            snoozeMinutes: Int,
            pillName: String,
            urgentAlarm: Boolean,
            discreet: Boolean,
        ) {
            runCatching {
                val alarmMgr = context.getSystemService(AlarmManager::class.java) ?: return
                val intent = Intent(context, PillAlarmReceiver::class.java).apply {
                    putExtra(EXTRA_PILL_NAME, pillName)
                    putExtra(EXTRA_URGENT, urgentAlarm)
                    putExtra(EXTRA_SNOOZE_MIN, snoozeMinutes)
                    putExtra(EXTRA_DISCREET, discreet)
                    putExtra(EXTRA_IS_SNOOZE, true)
                }
                val pi = PendingIntent.getBroadcast(
                    context,
                    6210,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                val triggerAt = System.currentTimeMillis() + snoozeMinutes * 60_000L
                val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmMgr.canScheduleExactAlarms()
                if (canExact) {
                    alarmMgr.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
                } else {
                    alarmMgr.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
                }
            }
        }

        fun reschedulePersistedIfAny(context: Context) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            if (!prefs.getBoolean(KEY_ENABLED, false)) return
            val hour = prefs.getInt(KEY_HOUR, 21)
            val minute = prefs.getInt(KEY_MINUTE, 0)
            val name = prefs.getString(KEY_NAME, "Daily pill reminder") ?: "Daily pill reminder"
            val urgent = prefs.getBoolean(KEY_URGENT, false)
            val snooze = prefs.getInt(KEY_SNOOZE_MIN, 15)
            val discreet = prefs.getBoolean(KEY_DISCREET, false)
            scheduleDailyReminder(context, hour, minute, name, urgent, snooze, discreet, forceNextDay = false)
        }
    }
}
