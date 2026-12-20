package com.loveconnect.app.push

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.loveconnect.app.MainActivity
import com.loveconnect.app.data.LoveRepository
import com.loveconnect.core.network.push.LoveNotificationManager
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Handles Accept & Decline actions directly from Android's CallStyle incoming call notification.
 */
@AndroidEntryPoint
class CallActionReceiver : BroadcastReceiver() {

    @Inject
    lateinit var repository: LoveRepository

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val notifMgr = LoveNotificationManager(context)
        when (action) {
            LoveNotificationManager.ACTION_CALL_DECLINE -> {
                notifMgr.cancelIncomingCallNotification()
                repository.sfx.stopCallRinging()
                val pending = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    runCatching { repository.endOrDeclineCall() }
                    pending.finish()
                }
            }
            LoveNotificationManager.ACTION_CALL_ACCEPT -> {
                notifMgr.cancelIncomingCallNotification()
                repository.sfx.stopCallRinging()
                val launch = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra("lc_route", "home")
                    putExtra("lc_call_action", "accept")
                }
                context.startActivity(launch)
            }
        }
    }
}
