package com.kitapkaydir.app.share

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.content.FileProvider
import com.kitapkaydir.app.data.Category
import com.kitapkaydir.app.domain.Insights
import com.kitapkaydir.app.ui.L
import java.io.File

/**
 * V7: "Yılım" paylaşım görseli. Cihazda Canvas ile çizilir, ağ yok. Açık ve koyu iki zemin; her metin satırı
 * genişliğe sığacak biçimde kısaltılır (`fit`), böylece hiçbir metin görselin dışına taşmaz.
 */
object YearImage {
    const val WIDTH = 1080
    const val HEIGHT = 1350
    const val FILE_NAME = "yilim.png"
    const val PAD = 96f

    private data class Palette(val bg: Int, val ink: Int, val accent: Int, val text: Int, val muted: Int, val box: Int)

    private val LIGHT = Palette(0xFFFBF6EE.toInt(), 0xFF1F4E5F.toInt(), 0xFFC8664A.toInt(), 0xFF22262A.toInt(), 0xFF6B6F73.toInt(), 0xFFEFE6D8.toInt())
    private val DARK = Palette(0xFF161A1D.toInt(), 0xFF9CCBDB.toInt(), 0xFFE8987F.toInt(), 0xFFF2EFEA.toInt(), 0xFFA9ADB1.toInt(), 0xFF242A2E.toInt())

    /** Çizilen tüm metin satırları (test: her biri genişliğe sığar). */
    val lastLines = mutableListOf<Pair<String, Float>>()

    fun fit(text: String, width: Float, p: Paint): String {
        if (p.measureText(text) <= width) return text
        var t = text
        while (t.length > 1 && p.measureText("$t…") > width) t = t.dropLast(1)
        return t.trimEnd() + "…"
    }

    fun render(s: Insights.YearSummary, dark: Boolean = false): Bitmap {
        val c0 = if (dark) DARK else LIGHT
        val bmp = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(c0.bg)
        lastLines.clear()
        val w = WIDTH - PAD * 2
        fun paint(color: Int, size: Float, bold: Boolean = false) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            textSize = size
            typeface = if (bold) Typeface.create(Typeface.SERIF, Typeface.BOLD) else Typeface.SERIF
        }
        fun text(t: String, x: Float, y: Float, p: Paint, maxW: Float = w) {
            val f = fit(t, maxW, p)
            lastLines += f to p.measureText(f)
            c.drawText(f, x, y, p)
        }
        text("KitapKaydır", PAD, 150f, paint(c0.ink, 52f, bold = true))
        text(L.t("${s.year} yılım", "My ${s.year}"), PAD, 250f, paint(c0.text, 84f, bold = true))

        val stats = listOf(
            "${s.finished.size}" to L.t("kitap bitirdim", "books finished"),
            "${s.pages}" to L.t("sayfa", "pages"),
            (if (s.minutes < 60) L.t("${s.minutes} dk", "${s.minutes} min") else L.t("${s.minutes / 60} sa", "${s.minutes / 60} h")) to L.t("kitapla geçti", "with books"),
            "${s.readingDays}" to L.t("okuma günü", "reading days"),
        )
        val boxW = (w - 40f) / 2
        val boxH = 210f
        stats.forEachIndexed { i, (value, label) ->
            val x = PAD + (i % 2) * (boxW + 40f)
            val y = 320f + (i / 2) * (boxH + 30f)
            c.drawRoundRect(RectF(x, y, x + boxW, y + boxH), 32f, 32f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c0.box })
            text(value, x + 36f, y + 110f, paint(if (i % 2 == 0) c0.ink else c0.accent, 84f, bold = true), boxW - 72f)
            text(label, x + 36f, y + 170f, paint(c0.text, 38f), boxW - 72f)
        }

        var y = 320f + 2 * (boxH + 30f) + 70f
        val labelP = paint(c0.muted, 34f)
        val valueP = paint(c0.text, 44f, bold = true)
        fun row(label: String, value: String) {
            text(label, PAD, y, labelP)
            text(value, PAD, y + 56f, valueP)
            y += 130f
        }
        s.favourite?.let { row(L.t("En sevdiğim", "My favourite"), "${it.book.title} · ${it.book.author}") }
        s.categories.firstOrNull()?.let { (cat, n) -> row(L.t("En çok okuduğum tür", "My top genre"), "${Category.from(cat).label} ($n)") }
        s.authors.firstOrNull()?.takeIf { it.second > 1 }?.let { (a, n) -> row(L.t("En çok okuduğum yazar", "My top author"), "$a ($n)") }
        if (s.favourite == null && s.categories.isEmpty()) {
            row(L.t("En uzun serim", "My longest streak"), L.t("${s.longestStreak} gün", "${s.longestStreak} days"))
        }
        text(L.t("Her gün birkaç sayfa.", "A few pages a day."), PAD, HEIGHT - 80f, paint(c0.ink, 38f, bold = true))
        return bmp
    }

    fun save(context: Context, s: Insights.YearSummary): File {
        val dir = File(context.cacheDir, "paylasim").apply { mkdirs() }
        val file = File(dir, FILE_NAME)
        file.outputStream().use { render(s).compress(Bitmap.CompressFormat.PNG, 100, it) }
        return file
    }

    fun shareIntent(context: Context, s: Insights.YearSummary): Intent {
        val file = save(context, s)
        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
        val send = Intent(Intent.ACTION_SEND)
            .setType("image/png")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_TEXT, L.t("KitapKaydır ile ${s.year} yılım", "My ${s.year} with KitapKaydır"))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        return Intent.createChooser(send, L.t("Yılımı paylaş", "Share my year"))
    }
}
