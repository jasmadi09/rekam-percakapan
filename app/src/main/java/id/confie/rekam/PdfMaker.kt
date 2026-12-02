package id.confie.rekam

import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import java.io.File

/** A4 script: header block, then one block per speaker turn: "NAME · Role  [hh:mm:ss]" and the paragraph. */
object PdfMaker {
    private const val W = 595
    private const val H = 842
    private const val M = 50f
    private val COLORS = intArrayOf(
        Color.rgb(0x1F, 0x4E, 0x9A), Color.rgb(0xB0, 0x3A, 0x2E), Color.rgb(0x1E, 0x7B, 0x4B),
        Color.rgb(0x8E, 0x44, 0xAD), Color.rgb(0xC0, 0x6C, 0x00), Color.rgb(0x16, 0x7D, 0x8C),
    )

    fun make(
        out: File, title: String, mode: Mode, date: String, duration: Float,
        setupNames: List<String>, turns: List<Turn>, names: Map<Int, String>,
    ) {
        val named = namedTurns(turns, names)
        val speakers = named.map { it.first }.distinctBy { it.lowercase() }
        fun label(n: String) = roleFor(mode, n, setupNames).let { if (it.isEmpty()) n else "$n ($it)" }
        fun color(n: String) = COLORS[speakers.indexOfFirst { it.equals(n, true) }.coerceAtLeast(0) % COLORS.size]

        val titleP = paint(18f, bold = true)
        val metaP = paint(10f).apply { color = Color.DKGRAY }
        val nameP = paint(11f, bold = true)
        val timeP = paint(9f).apply { color = Color.GRAY }
        val bodyP = paint(11f)
        val footP = paint(8f).apply { color = Color.GRAY }
        val lineP = Paint().apply { color = Color.LTGRAY; strokeWidth = 1f }
        val textW = (W - 2 * M - 14).toInt()

        val doc = PdfDocument()
        var pageNo = 0
        var page: PdfDocument.Page? = null
        var y = 0f
        fun finishPage() = page?.let {
            it.canvas.drawText("$title  ·  Halaman $pageNo", M, H - 25f, footP)
            doc.finishPage(it)
        }
        fun newPage() {
            finishPage()
            pageNo++
            page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, pageNo).create())
            y = M
        }
        // Draws a wrapped paragraph line by line so it can continue on the next page.
        fun para(text: String, p: TextPaint, x: Float, width: Int) {
            val l = StaticLayout.Builder.obtain(text, 0, text.length, p, width)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(2f, 1f).build()
            for (i in 0 until l.lineCount) {
                val top = l.getLineTop(i)
                val bottom = l.getLineBottom(i)
                if (y + (bottom - top) > H - M) newPage()
                val c = page!!.canvas
                c.save()
                c.translate(x, y - top)
                c.clipRect(0f, top.toFloat(), width.toFloat(), bottom.toFloat())
                l.draw(c)
                c.restore()
                y += bottom - top
            }
        }

        newPage()
        para(title, titleP, M, (W - 2 * M).toInt())
        y += 6
        para("Mode: ${mode.label}   ·   Tanggal: $date   ·   Durasi: ${fmtTime(duration)}", metaP, M, (W - 2 * M).toInt())
        para("Pembicara: " + speakers.joinToString(", ") { label(it) }, metaP, M, (W - 2 * M).toInt())
        y += 8
        page!!.canvas.drawLine(M, y, W - M, y, lineP)
        y += 16

        for ((name, t) in named) {
            if (y + 50 > H - M) newPage() // keep the name with at least two lines of its text
            val c = page!!.canvas
            nameP.color = color(name)
            val head = label(name).uppercase()
            c.drawText(head, M, y + 11, nameP)
            c.drawText(fmtTime(t.start), M + nameP.measureText(head) + 10, y + 11, timeP)
            y += 17
            para(t.text, bodyP, M + 14, textW)
            y += 12
        }
        if (named.isEmpty()) para("(Tidak ada ucapan yang terdeteksi.)", bodyP, M, textW)

        finishPage()
        out.outputStream().use { doc.writeTo(it) }
        doc.close()
    }

    private fun paint(size: Float, bold: Boolean = false) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        color = Color.BLACK
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }
}
