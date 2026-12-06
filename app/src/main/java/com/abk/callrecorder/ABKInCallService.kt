package com.abk.callrecorder

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.telecom.Call
import android.telecom.InCallService

class ABKInCallService : InCallService() {
    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        activeCall = call
        val details = call.details
        val number = details?.handle?.schemeSpecificPart ?: "رقم غير معروف"
        val incoming = call.state == Call.STATE_RINGING
        val channelId = "abk_calls"
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(NotificationChannel(channelId, "مكالمات أبو الأكبر", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "تنبيهات المكالمات الواردة"
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            })
        }
        val open = PendingIntent.getActivity(this, 1, Intent(this, InCallActivity::class.java).putExtra("number", number), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val builder = Notification.Builder(this, channelId)
            .setSmallIcon(android.R.drawable.sym_action_call)
            .setContentTitle(if (incoming) "مكالمة واردة" else "مكالمة نشطة")
            .setContentText(number)
            .setCategory(Notification.CATEGORY_CALL)
            .setOngoing(true)
            .setFullScreenIntent(open, true)
            .setContentIntent(open)
        manager.notify(2101, builder.build())
        try { startActivity(Intent(this, InCallActivity::class.java).putExtra("number", number).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)) } catch (_: Exception) { }
    }

    override fun onCallRemoved(call: Call) {
        if (activeCall === call) activeCall = null
        getSystemService(NotificationManager::class.java).cancel(2101)
        super.onCallRemoved(call)
    }

    companion object {
        @Volatile var activeCall: Call? = null
            private set
        fun answer() { activeCall?.answer(0) }
        fun reject() { activeCall?.reject(false, null) }
        fun end() { activeCall?.disconnect() }
    }
}