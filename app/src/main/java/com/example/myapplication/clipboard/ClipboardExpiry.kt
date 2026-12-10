package com.example.myapplication.clipboard

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Inexact wake-up needs no exact-alarm permission. Reads also enforce expiry immediately. */
class ClipboardExpiry : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) { ClipboardHistory(context).records() }
    companion object {
        fun schedule(context: Context, deadline: Long?) {
            val alarm = context.getSystemService(AlarmManager::class.java) ?: return
            val pending = PendingIntent.getBroadcast(context, 7, Intent(context, ClipboardExpiry::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            if (deadline == null) alarm.cancel(pending)
            else alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, deadline.coerceAtLeast(System.currentTimeMillis() + 1000), pending)
        }
    }
}
