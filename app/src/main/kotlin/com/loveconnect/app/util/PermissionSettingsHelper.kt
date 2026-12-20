package com.loveconnect.app.util

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings

/**
 * OEM-resilient launchers for Android special permission screens (Transsion XOS / Infinix,
 * Xiaomi MIUI/HyperOS, Samsung One UI, OPPO ColorOS, and stock AOSP).
 * Always passes `package:<pkg>` data when required and gracefully falls back to notification
 * or app details settings if an OEM omits or hides a specific activity.
 */
object PermissionSettingsHelper {

    private fun Context.applyNewTaskIfNeeded(intent: Intent): Intent = intent.apply {
        if (this@applyNewTaskIfNeeded !is Activity) {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    private fun tryLaunch(context: Context, intent: Intent): Boolean =
        runCatching {
            context.startActivity(context.applyNewTaskIfNeeded(intent))
            true
        }.getOrDefault(false)

    fun openFullScreenIntentSettings(context: Context): Boolean {
        val pkg = context.packageName
        val pkgUri = Uri.parse("package:$pkg")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            if (tryLaunch(context, Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, pkgUri))) return true
            if (tryLaunch(context, Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT))) return true
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (tryLaunch(
                    context,
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, pkg),
                )
            ) return true
        }
        return tryLaunch(context, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkgUri))
    }

    fun openExactAlarmSettings(context: Context): Boolean {
        val pkgUri = Uri.parse("package:${context.packageName}")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (tryLaunch(context, Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, pkgUri))) return true
            if (tryLaunch(context, Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM))) return true
        }
        return tryLaunch(context, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkgUri))
    }

    fun openBatteryUnrestrictedSettings(context: Context): Boolean {
        val pkgUri = Uri.parse("package:${context.packageName}")
        if (tryLaunch(context, Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkgUri))) return true
        if (tryLaunch(context, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))) return true
        return tryLaunch(context, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkgUri))
    }
}
