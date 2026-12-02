package id.confie.rekam

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.WindowManager
import android.widget.EditText
import android.widget.Toast
import java.io.File

/** One recording: transcribe it, name the speakers, export the PDF and audio. */
class SessionActivity : Activity() {
    private val h = Handler(Looper.getMainLooper())
    private lateinit var dir: File

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        dir = File(intent.getStringExtra("dir") ?: return finish())
        render()
    }

    override fun onDestroy() {
        h.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private fun render() {
        h.removeCallbacksAndMessages(null)
        val m = Store.readMeta(dir)
        val mode = Store.mode(m)
        val busy = Processor.busyDir == dir.path
        val saving = RecorderService.dir?.path == dir.path
        if (busy) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        page {
            text(Store.title(m), 22f, bold = true)
            text("${mode.label} · ${Store.date(m)} · ${fmtTime(Store.duration(dir))}", 13f)

            when {
                saving -> {
                    text("Menyimpan rekaman…", top = 16)
                    h.postDelayed({ render() }, 500)
                    return@page
                }
                busy -> {
                    val p = text(Processor.progress, 16f, bold = true, top = 16)
                    text("Proses berjalan di HP tanpa internet dan bisa lama (kira-kira sama dengan durasi rekaman, " +
                        "tergantung HP). Biarkan layar ini terbuka.", 12f)
                    val tick = object : Runnable {
                        override fun run() {
                            if (Processor.busyDir != dir.path) return render()
                            p.text = Processor.progress
                            h.postDelayed(this, 500)
                        }
                    }
                    h.postDelayed(tick, 500)
                    return@page
                }
            }

            Processor.error?.takeIf { it.first == dir.path }?.let { text("Gagal memproses: ${it.second}", 13f, top = 12) }
            button("Simpan audio (WAV) ke Download") { exportAudio(m) }

            val tr = Store.loadTranscript(dir)
            if (tr == null) {
                text("Belum ada transkrip.", top = 16)
                button("Proses Transkrip") { Processor.start(this@SessionActivity, dir); render() }
                return@page
            }

            val (turns, names) = tr
            text("Nama pembicara", 18f, bold = true, top = 20)
            text("Dengarkan contoh kalimatnya lalu perbaiki nama jika tertukar. " +
                "Beri nama yang sama jika satu orang terdeteksi sebagai dua pembicara.", 12f)
            val edits = mutableMapOf<Int, EditText>()
            for (id in speakersInOrder(turns)) {
                val sample = turns.first { it.speaker == id }
                text("[${fmtTime(sample.start)}] \"${sample.text.take(90)}${if (sample.text.length > 90) "…" else ""}\"", 12f, top = 10)
                edits[id] = edit("Nama", names[id] ?: "")
            }
            fun currentNames() = edits.mapValues { it.value.text.toString().trim() }

            button("Buat PDF") { makePdf(m, turns, currentNames()) }
            button("Proses ulang transkrip") { Processor.start(this@SessionActivity, dir); render() }

            text("Pratinjau", 18f, bold = true, top = 20)
            text(namedTurns(turns, names).joinToString("\n\n") { (n, t) -> "$n  [${fmtTime(t.start)}]\n${t.text}" }, 14f)
        }
    }

    private fun exportAudio(m: org.json.JSONObject) {
        try {
            Store.export(this, Store.audio(dir), Store.safeName(Store.title(m)) + ".wav", "audio/wav")
            toast("Audio disimpan di Download/RekamPercakapan")
        } catch (e: Exception) {
            toast("Gagal menyimpan audio: ${e.message}")
        }
    }

    private fun makePdf(m: org.json.JSONObject, turns: List<Turn>, names: Map<Int, String>) {
        Store.saveTranscript(dir, turns, names)
        toast("Membuat PDF…")
        Thread {
            try {
                PdfMaker.make(
                    Store.pdf(dir), Store.title(m), Store.mode(m), Store.date(m), Store.duration(dir),
                    Store.names(m), turns, names,
                )
                val uri = Store.export(this, Store.pdf(dir), Store.safeName(Store.title(m)) + ".pdf", "application/pdf")
                runOnUiThread {
                    toast("PDF disimpan di Download/RekamPercakapan")
                    try {
                        startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/pdf")
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                    } catch (_: Exception) { /* no PDF viewer installed; the file is still saved */ }
                }
            } catch (e: Exception) {
                runOnUiThread { toast("Gagal membuat PDF: ${e.message}") }
            }
        }.start()
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()
}
