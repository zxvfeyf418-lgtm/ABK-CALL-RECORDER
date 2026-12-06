package com.abk.callrecorder

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.telecom.Call
import android.telecom.InCallService
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat

class ABKInCallService : InCallService() {
    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        activeCall = call
        call.registerCallback(object : Call.Callback() {
            override fun onStateChanged(changedCall: Call, state: Int) {
                if (state == Call.STATE_ACTIVE) startRecording()
                if (state == Call.STATE_DISCONNECTED) stopRecording()
            }
        })
        if (call.state == Call.STATE_ACTIVE) startRecording()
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
        stopRecording()
        if (activeCall === call) activeCall = null
        getSystemService(NotificationManager::class.java).cancel(2101)
        super.onCallRemoved(call)
    }

    companion object {
        @Volatile var recordingStatus: String = "بانتظار مكالمة"
            private set
        private var recorder: android.media.MediaRecorder? = null
        private var currentFile: java.io.File? = null
        private fun startRecording() {
            if (recorder != null) return
            if (ContextCompat.checkSelfPermission(this@ABKInCallService, android.Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) { recordingStatus = "إذن الميكروفون غير ممنوح"; return }
            try {
                val dir = java.io.File(getExternalFilesDir(null), "ABK/Recordings").apply { mkdirs() }
                val stamp = java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.US).format(java.util.Date())
                val file = java.io.File(dir, "ABK_$stamp.m4a")
                val r = if (Build.VERSION.SDK_INT >= 31) android.media.MediaRecorder(this@ABKInCallService) else @Suppress("DEPRECATION") android.media.MediaRecorder()
                r.setAudioSource(android.media.MediaRecorder.AudioSource.VOICE_CALL)
                r.setOutputFormat(android.media.MediaRecorder.OutputFormat.MPEG_4)
                r.setAudioEncoder(android.media.MediaRecorder.AudioEncoder.AAC)
                r.setOutputFile(file.absolutePath)
                r.prepare(); r.start(); recorder = r; currentFile = file; recordingStatus = "التسجيل يعمل"
            } catch (e: Exception) { try { recorder?.release() } catch (_: Exception) {}; recorder = null; recordingStatus = "تعذّر تسجيل صوت المكالمة على هذا النظام" }
        }
        private fun stopRecording() {
            try { recorder?.stop() } catch (_: Exception) { currentFile?.delete() }
            try { recorder?.release() } catch (_: Exception) {}
            recorder = null
            recordingStatus = if (currentFile?.exists() == true && (currentFile?.length() ?: 0L) > 0L) "حُفظ ملف التسجيل" else "لم يُحفظ تسجيل"
            currentFile = null
        }
        @Volatile var activeCall: Call? = null
            private set
        fun answer() { activeCall?.answer(0) }
        fun reject() { activeCall?.reject(false, null) }
        fun end() { activeCall?.disconnect() }
    }
}