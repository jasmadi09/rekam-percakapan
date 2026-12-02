package id.confie.rekam

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.PowerManager
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

/** Foreground service so recording keeps going with the screen off. */
class RecorderService : Service() {
    companion object {
        @Volatile var dir: File? = null
        @Volatile var startedAt = 0L
        @Volatile var level = 0
        @Volatile var failed: String? = null

        fun start(ctx: Context, d: File) {
            dir = d; startedAt = System.currentTimeMillis(); failed = null
            ctx.startForegroundService(Intent(ctx, RecorderService::class.java).putExtra("dir", d.path))
        }

        fun stop(ctx: Context) = ctx.stopService(Intent(ctx, RecorderService::class.java))
    }

    @Volatile private var running = false
    private var thread: Thread? = null
    private var wake: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val path = intent?.getStringExtra("dir")
        if (path == null || running) return START_NOT_STICKY
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("rec", "Rekaman", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, RecordActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val n = Notification.Builder(this, "rec")
            .setContentTitle("Sedang merekam percakapan")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentIntent(open)
            .setOngoing(true)
            .build()
        startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        wake = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "rekam:rec").apply { acquire(6 * 3600 * 1000L) }
        running = true
        thread = Thread { record(Store.audio(File(path))) }.apply { start() }
        return START_NOT_STICKY
    }

    @SuppressLint("MissingPermission") // RecordActivity asks for RECORD_AUDIO before starting us
    private fun record(f: File) {
        val min = AudioRecord.getMinBufferSize(Wav.RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val rec = AudioRecord(
            MediaRecorder.AudioSource.MIC, Wav.RATE, AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT, maxOf(min, Wav.RATE * 2)
        )
        if (rec.state != AudioRecord.STATE_INITIALIZED) {
            failed = "Mikrofon tidak bisa dibuka"
            rec.release()
            stopSelf()
            return
        }
        val buf = ShortArray(Wav.RATE / 10)
        val bytes = ByteBuffer.allocate(buf.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        f.outputStream().buffered().use { out ->
            out.write(Wav.header(0))
            rec.startRecording()
            while (running) {
                val n = rec.read(buf, 0, buf.size)
                if (n < 0) { failed = "Mikrofon berhenti (kode $n)"; break }
                bytes.clear()
                var peak = 0
                for (i in 0 until n) { bytes.putShort(buf[i]); peak = maxOf(peak, abs(buf[i].toInt())) }
                out.write(bytes.array(), 0, n * 2)
                level = peak
            }
            rec.stop()
            rec.release()
        }
        Wav.fixHeader(f)
    }

    override fun onDestroy() {
        running = false
        thread?.join()
        wake?.let { if (it.isHeld) it.release() }
        dir = null
        level = 0
        super.onDestroy()
    }
}
