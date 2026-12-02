package id.confie.rekam

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Setup (title, mode, names) and then the live recording screen. */
class RecordActivity : Activity() {
    private val h = Handler(Looper.getMainLooper())
    private lateinit var title: EditText
    private lateinit var names: EditText
    private lateinit var modes: RadioGroup

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        if (RecorderService.dir != null) showRecording() else showForm()
    }

    override fun onDestroy() {
        h.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private fun mode() = Mode.entries[modes.checkedRadioButtonId - 1]

    private fun showForm() = page {
        text("Rekaman Baru", 22f, bold = true)
        text("Judul", top = 16)
        title = edit("mis. Wawancara dengan Pak Budi")
        text("Mode", top = 16)
        modes = RadioGroup(this@RecordActivity).also { addView(it) }
        Mode.entries.forEach { m -> modes.addView(RadioButton(this@RecordActivity).apply { text = m.label; id = m.ordinal + 1 }) }
        modes.check(1)
        val namesLabel = text("", top = 16)
        names = edit(multiline = true)
        val hint = text("", 12f)
        fun refresh() {
            when (mode()) {
                Mode.WAWANCARA -> {
                    namesLabel.text = "Nama (baris 1 host, baris 2 narasumber)"
                    names.hint = "Budi\nAni"
                    hint.text = "Aplikasi akan mencari tepat 2 pembicara."
                }
                Mode.PODCAST -> {
                    namesLabel.text = "Nama (baris 1 host, berikutnya narasumber)"
                    names.hint = "Budi\nAni\nCitra"
                    hint.text = "Jumlah pembicara = jumlah nama yang diisi. Isi semua agar hasil lebih akurat."
                }
                Mode.MEETING -> {
                    namesLabel.text = "Nama peserta, satu per baris (boleh kosong)"
                    names.hint = "Budi\nAni\nCitra\nDedi"
                    hint.text = "Jika kosong, jumlah pembicara ditebak otomatis (lebih sering salah)."
                }
            }
        }
        modes.setOnCheckedChangeListener { _, _ -> refresh() }
        refresh()
        text("Letakkan HP di tengah, di antara semua pembicara. Minta izin semua orang sebelum merekam.", 12f, top = 16)
        button("● Mulai Rekam") { askAndStart() }
    }

    private fun askAndStart() {
        val perms = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= 33) perms += Manifest.permission.POST_NOTIFICATIONS
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) begin()
        else requestPermissions(perms.toTypedArray(), 1)
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, perms, results)
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) begin()
        else Toast.makeText(this, "Izin mikrofon dibutuhkan untuk merekam", Toast.LENGTH_LONG).show()
    }

    private fun begin() {
        val m = mode()
        val list = names.text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val t = title.text.toString().trim().ifEmpty {
            "${m.label} " + SimpleDateFormat("d MMM yyyy HH.mm", Locale("id", "ID")).format(Date())
        }
        RecorderService.start(this, Store.create(this, t, m, list))
        showRecording()
    }

    private fun showRecording() {
        lateinit var clock: TextView
        lateinit var meter: ProgressBar
        val dir = RecorderService.dir ?: return finish()
        page {
            text(Store.title(Store.readMeta(dir)), 20f, bold = true)
            text("Sedang merekam…", top = 12)
            clock = text("00:00:00", 44f, bold = true, top = 12)
            meter = ProgressBar(this@RecordActivity, null, android.R.attr.progressBarStyleHorizontal).apply { max = 32768 }
            addView(meter)
            text("Rekaman tetap berjalan walau layar mati.", 12f, top = 8)
            button("■ Stop & Simpan") { stop(dir) }
        }
        val tick = object : Runnable {
            override fun run() {
                RecorderService.failed?.let {
                    Toast.makeText(this@RecordActivity, it, Toast.LENGTH_LONG).show()
                    stop(dir)
                    return
                }
                clock.text = fmtTime((System.currentTimeMillis() - RecorderService.startedAt) / 1000f)
                meter.progress = RecorderService.level
                h.postDelayed(this, 250)
            }
        }
        tick.run()
    }

    private fun stop(dir: File) {
        h.removeCallbacksAndMessages(null)
        RecorderService.stop(this)
        startActivity(Intent(this, SessionActivity::class.java).putExtra("dir", dir.path))
        finish()
    }
}
