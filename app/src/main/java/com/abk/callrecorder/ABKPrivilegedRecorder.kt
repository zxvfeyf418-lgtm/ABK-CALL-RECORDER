package com.abk.callrecorder

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Binder
import android.os.ParcelFileDescriptor
import android.os.Process
import android.os.SystemClock
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Shizuku UserService. AudioRecord runs under the explicitly authorized shell/root identity.
 * The service fails closed unless Android grants protected call-audio capture permissions.
 */
class ABKPrivilegedRecorder : IABKPrivilegedRecorder.Stub() {
    @Volatile private var recorder: AudioRecord? = null
    @Volatile private var writer: Thread? = null
    @Volatile private var sink: ParcelFileDescriptor? = null
    @Volatile private var stopping = AtomicBoolean(false)
    @Volatile private var lastError = ""

    override fun getHostUid(): Int = Process.myUid()
    override fun getLastError(): String = lastError

    override fun isReady(): Boolean {
        val uid = Process.myUid()
        if (uid == 0) return true
        if (uid != 2000) return false
        val context = currentContext() ?: return false
        return hasPermission(context, "android.permission.CAPTURE_AUDIO_OUTPUT") ||
            hasPermission(context, "android.permission.CALL_AUDIO_INTERCEPTION")
    }

    @SuppressLint("MissingPermission")
    override fun startCapture(output: ParcelFileDescriptor, sampleRate: Int): Int {
        val identity = Binder.clearCallingIdentity()
        try {
            synchronized(this) {
                if (recorder != null) {
                    output.close()
                    lastError = "يوجد تسجيل قيد التشغيل"
                    return 0
                }
                if (!isReady()) {
                    output.close()
                    error = "النظام لا يمنح Shizuku صلاحية التقاط صوت المكالمة"
                    return 0
                }
                if (sampleRate !in 8000..48000) {
                    output.close()
                    error = "معدل الصوت غير مدعوم"
                    return 0
                }
                val context = currentContext()
                if (context == null || !hasPermission(context, Manifest.permission.RECORD_AUDIO)) {
                    output.close()
                    error = "صلاحية الصوت غير متاحة لعملية Shizuku"
                    return 0
                }
                val min = AudioRecord.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
                if (min <= 0) {
                    output.close()
                    error = "تعذر تهيئة مخزن الصوت"
                    return 0
                }
                val audio = try {
                    AudioRecord(MediaRecorder.AudioSource.VOICE_CALL, sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min * 4, sampleRate))
                } catch (t: Throwable) {
                    output.close()
                    error = "رفض النظام مصدر VOICE_CALL: ${t.javaClass.simpleName}: ${t.message}"
                    return 0
                }
                if (audio.state != AudioRecord.STATE_INITIALIZED) {
                    audio.release()
                    output.close()
                    error = "مصدر VOICE_CALL غير متاح على هذا الجهاز"
                    return 0
                }
                try {
                    audio.startRecording()
                    if (audio.recordingState != AudioRecord.RECORDSTATE_RECORDING) error("لم يبدأ التقاط الصوت")
                } catch (t: Throwable) {
                    audio.release()
                    output.close()
                    error = "فشل بدء التقاط المكالمة: ${t.message}"
                    return 0
                }
                recorder = audio
                sink = ParcelFileDescriptor.dup(output.fileDescriptor)
                output.close()
                stopping = AtomicBoolean(false)
                error = ""
                writer = Thread({
                    val buffer = ByteArray(8192)
                    try {
                        ParcelFileDescriptor.AutoCloseOutputStream(sink).use { stream ->
                            while (!stopping.get()) {
                                val count = audio.read(buffer, 0, buffer.size, AudioRecord.READ_BLOCKING)
                                if (count > 0) stream.write(buffer, 0, count)
                                else if (count < 0 && !stopping.get()) {
                                    error = "توقف مصدر الصوت برمز $count"
                                    break
                                }
                            }
                            stream.flush()
                        }
                    } catch (t: Throwable) {
                        if (!stopping.get()) lastError = "انقطع مسار الصوت: ${t.message}"
                    } finally {
                        runCatching { if (audio.recordingState == AudioRecord.RECORDSTATE_RECORDING) audio.stop() }
                        runCatching { audio.release() }
                        recorder = null
                        sink = null
                    }
                }, "ABK-Call-Audio").apply { isDaemon = true; start() }
                return 1
            }
        } finally {
            Binder.restoreCallingIdentity(identity)
        }
    }

    override fun stopCapture() {
        val identity = Binder.clearCallingIdentity()
        try {
            stopping.set(true)
            runCatching { recorder?.stop() }
            runCatching { sink?.close() }
            runCatching { writer?.join(2500) }
            if (writer?.isAlive == true) error = "لم يتأكد إغلاق مسار التسجيل"
            writer = null
            recorder = null
            sink = null
        } finally {
            Binder.restoreCallingIdentity(identity)
        }
    }

    private fun currentContext(): Context? = runCatching {
        val c = Class.forName("android.app.ActivityThread")
        val thread = c.getMethod("currentActivityThread").invoke(null)
        c.getMethod("getSystemContext").invoke(thread) as? Context
    }.getOrNull()

    private fun hasPermission(context: Context, permission: String): Boolean =
        runCatching { context.checkPermission(permission, Process.myPid(), Process.myUid()) == PackageManager.PERMISSION_GRANTED }.getOrDefault(false)

    override fun destroy() {
        stopCapture()
    }
}