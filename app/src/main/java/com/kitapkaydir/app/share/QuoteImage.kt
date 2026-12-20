package com.kitapkaydir.app.share

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import androidx.core.content.FileProvider
import com.kitapkaydir.app.ui.L
import java.io.File

/**
 * V6: alıntının paylaşılabilir görseli. Cihazda Canvas ile çizilir; ağ yok. Uzun alıntıda yazı boyutu küçülür,
 * yine sığmazsa satır sonu "…" ile kısaltılır, böylece metin hiçbir zaman görselin dışına taşmaz.
 */
object QuoteImage {
    const val WIDTH = 1080
    const val HEIGHT = 1350
    const val FILE_NAME = "alinti.png"
    private const val PAD = 96f
    private const val TEXT_TOP = 300f
    private const val TEXT_BOTTOM = 1080f
    private val SIZES = floatArrayOf(72f, 64f, 56f, 48f, 42f, 36f)

    data class Layout(val textSize: Float, val lines: List<String>, val truncated: Boolean) {
        val lineHeight: Float get() = textSize * 1.35f
        val height: Float get() = lines.size * lineHeight
    }

    private fun quotePaint(size: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF22262A.toInt()
        textSize = size
        typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC)
    }

    fun wrap(text: String, width: Float, p: Paint): List<String> {
        val out = ArrayList<String>()
        for (paragraph in text.trim().split('\n')) {
            var line = ""
            for (word in paragraph.split(' ').filter { it.isNotEmpty() }) {
                val next = if (line.isEmpty()) word else "$line $word"
                if (p.measureText(next) > width && line.isNotEmpty()) {
                    out += line
                    line = word
                } else {
                    line = next
                }
                // Tek kelime bile sığmıyorsa harf harf böl.
                while (p.measureText(line) > width && line.length > 1) {
                    var cut = line.length - 1
                    while (cut > 1 && p.measureText(line.substring(0, cut)) > width) cut--
                    out += line.substring(0, cut)
                    line = line.substring(cut)
                }
            }
            out += line
        }
        return out
    }

    /** Alıntı için yazı boyutu ve satırlar; metin alanına sığar. */
    fun layout(quote: String): Layout {
        val width = WIDTH - PAD * 2
        val text = "“" + quote.trim() + "”"
        for (size in SIZES) {
            val lines = wrap(text, width, quotePaint(size))
            if (lines.size * size * 1.35f <= TEXT_BOTTOM - TEXT_TOP) return Layout(size, lines, false)
        }
        val size = SIZES.last()
        val p = quotePaint(size)
        val max = ((TEXT_BOTTOM - TEXT_TOP) / (size * 1.35f)).toInt()
        val lines = wrap(text, width, p).take(max).toMutableList()
        var last = lines.last().trimEnd('”') + "…”"
        while (p.measureText(last) > width && last.length > 2) last = last.dropLast(3).trimEnd() + "…”"
        lines[lines.size - 1] = last
        return Layout(size, lines, true)
    }

    fun render(quote: String, page: Int?, title: String, author: String): Bitmap {
        val bmp = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(0xFFFBF6EE.toInt())
        val ink = 0xFF1F4E5F.toInt()
        val muted = 0xFF6B6F73.toInt()
        fun paint(color: Int, size: Float, bold: Boolean = false) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            textSize = size
            typeface = if (bold) Typeface.create(Typeface.SERIF, Typeface.BOLD) else Typeface.SERIF
        }
        c.drawText("KitapKaydır", PAD, 170f, paint(ink, 56f, bold = true))
        val l = layout(quote)
        val p = quotePaint(l.textSize)
        // Kısa alıntılar alanın ortasında durur.
        var y = TEXT_TOP + ((TEXT_BOTTOM - TEXT_TOP) - l.height) / 2 + l.textSize
        l.lines.forEach { c.drawText(it, PAD, y, p); y += l.lineHeight }
        val sourceSize = 40f
        val source = paint(muted, sourceSize)
        val titleLine = fit(title + (page?.let { L.t(", s. $it", ", p. $it") } ?: ""), WIDTH - PAD * 2, paint(ink, 44f, bold = true))
        c.drawText(titleLine, PAD, HEIGHT - 170f, paint(ink, 44f, bold = true))
        c.drawText(fit(author, WIDTH - PAD * 2, source), PAD, HEIGHT - 110f, source)
        return bmp
    }

    private fun fit(text: String, width: Float, p: Paint): String {
        if (p.measureText(text) <= width) return text
        var t = text
        while (t.length > 1 && p.measureText("$t…") > width) t = t.dropLast(1)
        return t.trimEnd() + "…"
    }

    fun save(context: Context, quote: String, page: Int?, title: String, author: String): File {
        val dir = File(context.cacheDir, "paylasim").apply { mkdirs() }
        val file = File(dir, FILE_NAME)
        file.outputStream().use { render(quote, page, title, author).compress(Bitmap.CompressFormat.PNG, 100, it) }
        return file
    }

    fun shareIntent(context: Context, quote: String, page: Int?, title: String, author: String): Intent {
        val file = save(context, quote, page, title, author)
        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
        val text = "“${quote.trim()}” — $title, $author"
        val send = Intent(Intent.ACTION_SEND)
            .setType("image/png")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_TEXT, text)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        return Intent.createChooser(send, L.t("Alıntıyı paylaş", "Share quote"))
    }
}
