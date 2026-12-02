package id.confie.rekam

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import java.io.File

/** Home: start a new recording, or open an earlier one. */
class MainActivity : Activity() {
    override fun onResume() {
        super.onResume()
        page {
            text("Rekam Percakapan", 24f, bold = true)
            text("Rekam, transkrip offline, dan jadikan script PDF.", 14f)
            if (RecorderService.dir != null) {
                button("● Sedang merekam — buka") { startActivity(Intent(this@MainActivity, RecordActivity::class.java)) }
            } else {
                button("+ Rekaman Baru") { startActivity(Intent(this@MainActivity, RecordActivity::class.java)) }
            }
            text("Riwayat", 18f, bold = true, top = 20)
            val sessions = Store.list(this@MainActivity)
            if (sessions.isEmpty()) text("Belum ada rekaman.")
            for (dir in sessions) {
                val m = runCatching { Store.readMeta(dir) }.getOrNull() ?: continue
                val done = File(dir, "transcript.json").exists()
                val b = button(
                    "${Store.title(m)}\n${Store.mode(m).label} · ${Store.date(m)} · ${fmtTime(Store.duration(dir))}" +
                        if (done) " · ✓ transkrip" else ""
                ) { startActivity(Intent(this@MainActivity, SessionActivity::class.java).putExtra("dir", dir.path)) }
                b.textAlignment = android.view.View.TEXT_ALIGNMENT_VIEW_START
                b.setOnLongClickListener {
                    if (RecorderService.dir?.path == dir.path || Processor.busyDir == dir.path) return@setOnLongClickListener true
                    AlertDialog.Builder(this@MainActivity)
                        .setTitle("Hapus rekaman?")
                        .setMessage("\"${Store.title(m)}\" akan dihapus dari aplikasi. File yang sudah disimpan ke Download tetap ada.")
                        .setPositiveButton("Hapus") { _, _ -> dir.deleteRecursively(); onResume() }
                        .setNegativeButton("Batal", null)
                        .show()
                    true
                }
            }
            text("Tekan lama sebuah rekaman untuk menghapusnya.", 12f, top = 12)
        }
    }
}
