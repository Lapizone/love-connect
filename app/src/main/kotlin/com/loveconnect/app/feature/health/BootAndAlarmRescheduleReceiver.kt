package com.loveconnect.app.feature.health

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Restores the daily pill reminder alarm after device reboot, package update,
 * or exact-alarm permission toggle on Android 12-16.
 */
class BootAndAlarmRescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val allowed = action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED ||
            action == AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED
        if (!allowed) return
        PillAlarmReceiver.reschedulePersistedIfAny(context)
    }
}
