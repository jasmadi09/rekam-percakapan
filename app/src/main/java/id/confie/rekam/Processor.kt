package id.confie.rekam

import android.content.Context
import android.content.res.AssetManager
import com.k2fsa.sherpa.onnx.FastClusteringConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineSpeakerDiarization
import com.k2fsa.sherpa.onnx.OfflineSpeakerDiarizationConfig
import com.k2fsa.sherpa.onnx.OfflineSpeakerSegmentationModelConfig
import com.k2fsa.sherpa.onnx.OfflineSpeakerSegmentationPyannoteModelConfig
import com.k2fsa.sherpa.onnx.OfflineWhisperModelConfig
import com.k2fsa.sherpa.onnx.SpeakerEmbeddingExtractorConfig
import java.io.File

/**
 * Offline pipeline: who spoke when (pyannote + speaker embeddings), then what was said (Whisper small, Indonesian).
 * State lives here, not in the Activity, so a screen rotation or reopening the screen does not lose progress.
 */
object Processor {
    @Volatile var busyDir: String? = null
    @Volatile var progress = ""
    @Volatile var error: Pair<String, String>? = null // dir to message

    private var sd: OfflineSpeakerDiarization? = null
    private var asr: OfflineRecognizer? = null
    private const val THREADS = 4

    fun start(ctx: Context, dir: File) {
        if (busyDir != null) return
        busyDir = dir.path
        error = null
        progress = "Membaca audio…"
        val am = ctx.applicationContext.assets
        Thread {
            try {
                run(am, dir)
            } catch (e: Throwable) {
                error = dir.path to (e.message ?: e.toString())
            } finally {
                busyDir = null
            }
        }.start()
    }

    private fun run(am: AssetManager, dir: File) {
        val meta = Store.readMeta(dir)
        val samples = Wav.read(Store.audio(dir))
        require(samples.size > Wav.RATE) { "Rekaman terlalu pendek atau kosong" }

        progress = "Memuat model pengenal pembicara…"
        val d = sd ?: OfflineSpeakerDiarization(
            am, OfflineSpeakerDiarizationConfig(
                segmentation = OfflineSpeakerSegmentationModelConfig(
                    pyannote = OfflineSpeakerSegmentationPyannoteModelConfig(model = "segmentation.onnx"),
                    numThreads = THREADS,
                ),
                embedding = SpeakerEmbeddingExtractorConfig(model = "embedding.onnx", numThreads = THREADS),
                clustering = FastClusteringConfig(numClusters = -1, threshold = 0.5f),
                minDurationOn = 0.2f,
                minDurationOff = 0.5f,
            )
        ).also { sd = it }
        d.setConfig(d.config.copy(clustering = FastClusteringConfig(numClusters = meta.optInt("speakers", -1), threshold = 0.5f)))

        val segs = d.processWithCallback(samples, { done, total, _ ->
            progress = "Mengenali pembicara… ${done * 100 / maxOf(total, 1)}%"
            0
        }).map { Seg(it.start, it.end, it.speaker) }
            .sortedBy { it.start }
            .ifEmpty { listOf(Seg(0f, samples.size.toFloat() / Wav.RATE, 0)) }

        progress = "Memuat model transkripsi…"
        val r = asr ?: OfflineRecognizer(
            am, OfflineRecognizerConfig(
                modelConfig = OfflineModelConfig(
                    whisper = OfflineWhisperModelConfig(
                        encoder = "whisper/small-encoder.int8.onnx",
                        decoder = "whisper/small-decoder.int8.onnx",
                        language = "id",
                    ),
                    tokens = "whisper/small-tokens.txt",
                    modelType = "whisper",
                    numThreads = THREADS,
                )
            )
        ).also { asr = it }

        val total = segs.sumOf { (it.end - it.start).toDouble() }.coerceAtLeast(1.0)
        var done = 0.0
        val turns = mutableListOf<Turn>()
        for (s in segs) for ((a, b) in splitRange(s.start, s.end)) {
            done += b - a
            progress = "Menulis transkrip… ${(done * 100 / total).toInt()}%"
            val from = (a * Wav.RATE).toInt().coerceIn(0, samples.size)
            val to = (b * Wav.RATE).toInt().coerceIn(from, samples.size)
            if (to - from < Wav.RATE * 3 / 10) continue // under 0.3 s: Whisper only hallucinates on these
            val st = r.createStream()
            st.acceptWaveform(samples.copyOfRange(from, to), Wav.RATE)
            r.decode(st)
            val text = r.getResult(st).text.trim()
            st.release()
            turns += Turn(s.speaker, a, b, text)
        }
        val merged = mergeTurns(turns)
        Store.saveTranscript(dir, merged, defaultNames(speakersInOrder(merged), Store.names(meta)))
    }
}
