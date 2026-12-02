package id.confie.rekam

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Each recording is a folder: meta.json, audio.wav, transcript.json, script.pdf. */
object Store {
    fun root(ctx: Context) = File(ctx.getExternalFilesDir(null), "sessions").apply { mkdirs() }

    fun list(ctx: Context): List<File> =
        root(ctx).listFiles()?.filter { File(it, "meta.json").exists() }?.sortedByDescending { it.name } ?: emptyList()

    fun create(ctx: Context, title: String, mode: Mode, names: List<String>): File {
        val now = System.currentTimeMillis()
        val dir = File(root(ctx), now.toString()).apply { mkdirs() }
        writeMeta(dir, JSONObject()
            .put("title", title)
            .put("mode", mode.name)
            .put("names", JSONArray(names))
            .put("speakers", speakerCount(mode, names))
            .put("created", now))
        return dir
    }

    fun readMeta(dir: File) = JSONObject(File(dir, "meta.json").readText())
    fun writeMeta(dir: File, m: JSONObject) = File(dir, "meta.json").writeText(m.toString())

    fun audio(dir: File) = File(dir, "audio.wav")
    fun pdf(dir: File) = File(dir, "script.pdf")
    fun title(m: JSONObject): String = m.getString("title")
    fun mode(m: JSONObject) = Mode.valueOf(m.getString("mode"))
    fun names(m: JSONObject): List<String> = m.getJSONArray("names").let { a -> List(a.length()) { a.getString(it) } }
    fun duration(dir: File) = ((audio(dir).length() - 44).coerceAtLeast(0) / (Wav.RATE * 2.0)).toFloat()
    fun date(m: JSONObject): String =
        SimpleDateFormat("d MMM yyyy, HH:mm", Locale("id", "ID")).format(Date(m.getLong("created")))

    fun saveTranscript(dir: File, turns: List<Turn>, names: Map<Int, String>) {
        val t = JSONArray()
        turns.forEach { t.put(JSONObject().put("s", it.speaker).put("a", it.start.toDouble()).put("b", it.end.toDouble()).put("t", it.text)) }
        val n = JSONObject()
        names.forEach { (k, v) -> n.put(k.toString(), v) }
        File(dir, "transcript.json").writeText(JSONObject().put("turns", t).put("names", n).toString())
    }

    fun loadTranscript(dir: File): Pair<List<Turn>, Map<Int, String>>? {
        val f = File(dir, "transcript.json")
        if (!f.exists()) return null
        val j = JSONObject(f.readText())
        val a = j.getJSONArray("turns")
        val turns = List(a.length()) {
            val o = a.getJSONObject(it)
            Turn(o.getInt("s"), o.getDouble("a").toFloat(), o.getDouble("b").toFloat(), o.getString("t"))
        }
        val n = j.getJSONObject("names")
        return turns to n.keys().asSequence().associate { it.toInt() to n.getString(it) }
    }

    /** Copy into Download/RekamPercakapan so the file shows up in the phone's file manager. */
    fun export(ctx: Context, src: File, name: String, mime: String): Uri {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/RekamPercakapan")
        }
        val uri = ctx.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: error("Tidak bisa membuat file di Download")
        ctx.contentResolver.openOutputStream(uri)!!.use { out -> src.inputStream().use { it.copyTo(out) } }
        return uri
    }

    fun safeName(s: String) = s.replace(Regex("[^A-Za-z0-9 _-]"), "").trim().replace(' ', '_').ifEmpty { "rekaman" }
}

/** 16 kHz mono 16-bit PCM, the format the speech models expect. */
object Wav {
    const val RATE = 16000

    fun header(dataLen: Long): ByteArray = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
        put("RIFF".toByteArray()); putInt((36 + dataLen).toInt()); put("WAVE".toByteArray())
        put("fmt ".toByteArray()); putInt(16); putShort(1); putShort(1); putInt(RATE); putInt(RATE * 2)
        putShort(2); putShort(16)
        put("data".toByteArray()); putInt(dataLen.toInt())
    }.array()

    /** Rewrite sizes from the real file length; also repairs a file cut short by a crash. */
    fun fixHeader(f: File) = RandomAccessFile(f, "rw").use { it.seek(0); it.write(header(f.length() - 44)) }

    /** Reads samples after the 44-byte header we wrote ourselves; header sizes are ignored. */
    fun read(f: File): FloatArray {
        val n = ((f.length() - 44) / 2).toInt().coerceAtLeast(0)
        val out = FloatArray(n)
        val buf = ByteArray(1 shl 16)
        f.inputStream().buffered().use { inp ->
            inp.skip(44)
            var i = 0
            while (i < n) {
                val want = minOf(buf.size, (n - i) * 2)
                var got = 0
                while (got < want) {
                    val r = inp.read(buf, got, want - got)
                    if (r < 0) break
                    got += r
                }
                if (got < 2) break
                val bb = ByteBuffer.wrap(buf, 0, got).order(ByteOrder.LITTLE_ENDIAN)
                repeat(got / 2) { out[i++] = bb.short / 32768f }
            }
        }
        return out
    }
}
