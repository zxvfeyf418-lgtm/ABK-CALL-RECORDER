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
    private var activeCallback: Call.Callback? = null

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        activeCall = call
        val callback = object : Call.Callback() {
            override fun onStateChanged(changedCall: Call, state: Int) {
                when (state) {
                    Call.STATE_ACTIVE -> startCallCapture(changedCall)
                    Call.STATE_DISCONNECTED -> ABKShizukuCapture.stop()
                }
            }
        }
        activeCallback = callback
        call.registerCallback(callback)
        if (call.state == Call.STATE_ACTIVE) startCallCapture(call)

        val number = call.details?.handle?.schemeSpecificPart ?: "رقم غير معروف"
        val incoming = call.state == Call.STATE_RINGING
        val channelId = "abk_calls"
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(NotificationChannel(channelId, "مكالمات أبو الأكبر", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "تنبيهات المكالمات ومؤشر التسجيل"
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            })
        }
        val open = PendingIntent.getActivity(this, 1, Intent(this, InCallActivity::class.java).putExtra("number", number), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = Notification.Builder(this, channelId)
            .setSmallIcon(android.R.drawable.sym_action_call)
            .setContentTitle(if (incoming) "مكالمة واردة" else "مكالمة نشطة")
            .setContentText(number)
            .setCategory(Notification.CATEGORY_CALL)
            .setOngoing(true)
            .setContentIntent(open)
            .setFullScreenIntent(open, true)
            .build()
        manager.notify(2101, notification)
        try { startActivity(Intent(this, InCallActivity::class.java).putExtra("number", number).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)) } catch (_: Exception) { }
    }

    private fun startCallCapture(call: Call) {
        val number = call.details?.handle?.schemeSpecificPart ?: "رقم غير معروف"
        // Recording only starts after explicit Shizuku authorization and protected call-audio checks.
        val started = ABKShizukuCapture.start(this, number)
        val manager = getSystemService(NotificationManager::class.java)
        val channelId = "abk_calls"
        val text = if (started) "التسجيل جارٍ · $number" else "المكالمة نشطة · التسجيل غير متاح"
        val notification = Notification.Builder(this, channelId)
            .setSmallIcon(android.R.drawable.sym_action_call)
            .setContentTitle(if (started) "تسجيل المكالمة جارٍ" else "تعذر بدء التسجيل")
            .setContentText(text)
            .setCategory(Notification.CATEGORY_CALL)
            .setOngoing(true)
            .build()
        manager.notify(2101, notification)
    }

    override fun onCallRemoved(call: Call) {
        runCatching { activeCallback?.let { call.unregisterCallback(it) } }
        ABKShizukuCapture.stop()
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
