package com.abk.callrecorder

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import android.os.ParcelFileDescriptor
import rikka.shizuku.Shizuku
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Explicit Shizuku capture controller. It never falls back to microphone recording:
 * a file is finalized only after a privileged VOICE_CALL session was accepted and stopped.
 */
object ABKShizukuCapture {
    @Volatile private var remote: IABKPrivilegedRecorder? = null
    @Volatile private var connection: ServiceConnection? = null
    @Volatile private var readEnd: ParcelFileDescriptor? = null
    @Volatile private var copyThread: Thread? = null
    @Volatile private var activeFile: File? = null
    @Volatile var status: String = "Shizuku غير متصل"
        private set
    @Volatile var lastSavedFile: File? = null
        private set
    private val io = Executors.newSingleThreadExecutor()
    private val args by lazy {
        Shizuku.UserServiceArgs(ComponentName(contextRef!!, ABKPrivilegedRecorder::class.java))
            .daemon(false).processNameSuffix("abk-call-recorder").version(1)
    }
    @Volatile private var contextRef: Context? = null
    private const val REQUEST = 7412

    private val permissionListener = Shizuku.OnRequestPermissionResultListener { code, result ->
        if (code == REQUEST) {
            if (result == PackageManager.PERMISSION_GRANTED) bind()
            else status = "تم رفض صلاحية Shizuku"
        }
    }

    fun connect(context: Context) {
        contextRef = context.applicationContext
        runCatching { Shizuku.addRequestPermissionResultListener(permissionListener) }
        if (!runCatching { Shizuku.pingBinder() }.getOrDefault(false)) {
            status = "افتح Shizuku وشغّله أولاً"
            return
        }
        if (runCatching { Shizuku.checkSelfPermission() }.getOrDefault(PackageManager.PERMISSION_DENIED) != PackageManager.PERMISSION_GRANTED) {
            status = "بانتظار موافقة Shizuku"
            Shizuku.requestPermission(REQUEST)
        } else bind()
    }

    private fun bind() {
        val ctx = contextRef ?: return
        if (remote != null || connection != null) return
        status = "جارٍ الاتصال بخدمة التسجيل"
        val conn = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                val api = binder?.let { IABKPrivilegedRecorder.Stub.asInterface(it) }
                if (api == null) { status = "تعذر الاتصال بخدمة التسجيل"; connection = null; return }
                remote = api
                val uid = runCatching { api.hostUid }.getOrDefault(-1)
                status = when {
                    uid != 0 && uid != 2000 -> "هوية Shizuku غير موثوقة"
                    !runCatching { api.isReady }.getOrDefault(false) -> "Shizuku متصل لكن النظام لا يمنح صلاحية صوت المكالمة"
                    else -> "Shizuku جاهز لتجربة تسجيل المكالمات"
                }
            }
            override fun onServiceDisconnected(name: ComponentName?) {
                remote = null
                connection = null
                status = "انقطع اتصال Shizuku"
                abortUnconfirmed()
            }
        }
        connection = conn
        runCatching { Shizuku.bindUserService(args, conn) }.onFailure {
            connection = null
            status = "فشل ربط Shizuku: ${it.message}"
        }
    }

    fun start(context: Context, callLabel: String): Boolean {
        if (remote == null) connect(context)
        val api = remote ?: run { status = "اربط Shizuku وامنحه الصلاحية أولاً"; return false }
        if (!runCatching { api.isReady }.getOrDefault(false)) {
            status = "الجهاز لا يسمح بالتقاط صوت المكالمة عبر Shizuku"
            return false
        }
        if (readEnd != null) return true
        val dir = File(context.getExternalFilesDir(null), "ABK/Recordings").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val target = File(dir, "ABK_CALL_$stamp.wav")
        val pipe = ParcelFileDescriptor.createPipe()
        val accepted = try { api.startCapture(pipe[1], 16000) } catch (t: Throwable) {
            runCatching { pipe[0].close() }; runCatching { pipe[1].close() }
            status = "رفض محرك التسجيل: ${t.message}"
            return false
        }
        runCatching { pipe[1].close() }
        if (accepted != 1) {
            runCatching { pipe[0].close() }
            status = runCatching { api.lastError }.getOrNull()?.ifBlank { "تعذر بدء تسجيل صوت الطرفين" } ?: "تعذر بدء التسجيل"
            return false
        }
        readEnd = pipe[0]
        activeFile = target
        status = "جارٍ تسجيل المكالمة · $callLabel"
        val reader = pipe[0]
        copyThread = Thread({
            try {
                ParcelFileDescriptor.AutoCloseInputStream(reader).use { input ->
                    RandomAccessFile(target, "rw").use { out ->
                        out.setLength(0)
                        out.write(ByteArray(44))
                        val buffer = ByteArray(8192)
                        var total = 0L
                        while (true) {
                            val n = input.read(buffer)
                            if (n < 0) break
                            if (n > 0) { out.write(buffer, 0, n); total += n }
                        }
                        if (total > 0) {
                            out.seek(0)
                            writeWavHeader(out, total, 16000, 1)
                            out.fd.sync()
                            lastSavedFile = target
                            status = "تم حفظ ملف الصوت الخام للمكالمة"
                        } else {
                            target.delete()
                            status = "لم يصل صوت من النظام"
                        }
                    }
                }
            } catch (t: Throwable) {
                target.delete()
                status = "فشل حفظ التسجيل: ${t.message}"
            } finally {
                readEnd = null
                activeFile = null
            }
        }, "ABK-WAV-Writer").apply { isDaemon = true; start() }
        return true
    }

    fun stop() {
        val api = remote
        runCatching { api?.stopCapture() }
        // Let the remote writer close the pipe so the WAV writer can finalize cleanly.
        val thread = copyThread
        io.execute {
            runCatching { thread?.join(3000) }
            if (thread?.isAlive == true) {
                activeFile?.delete()
                status = "لم يكتمل إغلاق التسجيل بأمان"
            }
            copyThread = null
            readEnd = null
        }
    }

    private fun abortUnconfirmed() {
        runCatching { readEnd?.close() }
        activeFile?.delete()
        readEnd = null
        activeFile = null
        copyThread = null
    }

    private fun writeWavHeader(file: RandomAccessFile, dataSize: Long, rate: Int, channels: Int) {
        val byteRate = rate * channels * 2
        file.writeBytes("RIFF")
        file.writeInt(Integer.reverseBytes((36 + dataSize).toInt()))
        file.writeBytes("WAVEfmt ")
        file.writeInt(Integer.reverseBytes(16))
        file.writeShort(java.lang.Short.reverseBytes(1.toShort()).toInt())
        file.writeShort(java.lang.Short.reverseBytes(channels.toShort()).toInt())
        file.writeInt(Integer.reverseBytes(rate))
        file.writeInt(Integer.reverseBytes(byteRate))
        file.writeShort(java.lang.Short.reverseBytes((channels * 2).toShort()).toInt())
        file.writeShort(java.lang.Short.reverseBytes(16.toShort()).toInt())
        file.writeBytes("data")
        file.writeInt(Integer.reverseBytes(dataSize.toInt()))
    }
}