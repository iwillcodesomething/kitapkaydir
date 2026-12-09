package com.kitapkaydir.app.share

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.content.FileProvider
import com.kitapkaydir.app.ui.L
import com.kitapkaydir.app.ui.components.LoopTexts
import com.kitapkaydir.habit.WeeklyReport
import java.io.File

/**
 * Haftalık özetin paylaşılabilir görseli (V3, madde 5). Tamamen cihazda, Android Canvas ile çizilir;
 * ağ, sunucu ya da API yoktur. Paylaşım sistem paylaşım sayfasıyla yapılır.
 */
object SummaryImage {
    const val WIDTH = 1080
    const val HEIGHT = 1350
    const val FILE_NAME = "haftalik-ozet.png"

    fun render(report: WeeklyReport): Bitmap {
        val bmp = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(0xFFFBF6EE.toInt())
        val ink = 0xFF1F4E5F.toInt()
        val terracotta = 0xFFC8664A.toInt()
        val charcoal = 0xFF22262A.toInt()
        val muted = 0xFF6B6F73.toInt()
        fun paint(color: Int, size: Float, bold: Boolean = false) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            textSize = size
            typeface = if (bold) Typeface.create(Typeface.SERIF, Typeface.BOLD) else Typeface.SERIF
        }
        val pad = 96f
        c.drawText("KitapKaydır", pad, 170f, paint(ink, 64f, bold = true))
        c.drawText(L.t("Geçen haftam", "My last week"), pad, 270f, paint(charcoal, 72f, bold = true))
        c.drawText(LoopTexts.range(report), pad, 340f, paint(muted, 40f))

        val stats = listOf(
            "${report.minutes}" to L.t("dakika", "minutes"),
            "${report.pages}" to L.t("sayfa", "pages"),
            "${report.readingDays}/${report.weeklyGoal}" to L.t("okuma günü", "reading days"),
            "${report.streakWeeks}" to L.t("haftalık seri", "week streak"),
        )
        val boxW = (WIDTH - pad * 2 - 40f) / 2
        val boxH = 260f
        stats.forEachIndexed { i, (value, label) ->
            val x = pad + (i % 2) * (boxW + 40f)
            val y = 420f + (i / 2) * (boxH + 40f)
            val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (i % 3 == 0) 0xFFD5E6EC.toInt() else 0xFFF6DDD3.toInt() }
            c.drawRoundRect(RectF(x, y, x + boxW, y + boxH), 36f, 36f, bg)
            c.drawText(value, x + 40f, y + 140f, paint(if (i % 3 == 0) ink else terracotta, 104f, bold = true))
            c.drawText(label, x + 40f, y + 210f, paint(charcoal, 40f))
        }
        val tipTop = 420f + 2 * (boxH + 40f) + 40f
        c.drawText(L.t("Bu hafta için tek öneri", "One tip for this week"), pad, tipTop, paint(muted, 38f))
        drawWrapped(c, LoopTexts.tip(report.tip), pad, tipTop + 70f, WIDTH - pad * 2, paint(charcoal, 48f))
        c.drawText(L.t("Her gün birkaç sayfa.", "A few pages a day."), pad, HEIGHT - 90f, paint(ink, 40f, bold = true))
        return bmp
    }

    private fun drawWrapped(c: Canvas, text: String, x: Float, y: Float, width: Float, p: Paint) {
        var line = ""
        var yy = y
        for (word in text.split(' ')) {
            val next = if (line.isEmpty()) word else "$line $word"
            if (p.measureText(next) > width && line.isNotEmpty()) {
                c.drawText(line, x, yy, p)
                yy += p.textSize * 1.3f
                line = word
            } else {
                line = next
            }
        }
        if (line.isNotEmpty()) c.drawText(line, x, yy, p)
    }

    /** Görseli uygulamanın önbelleğine yazar (paylaşım klasörü). */
    fun save(context: Context, report: WeeklyReport): File {
        val dir = File(context.cacheDir, "paylasim").apply { mkdirs() }
        val file = File(dir, FILE_NAME)
        file.outputStream().use { render(report).compress(Bitmap.CompressFormat.PNG, 100, it) }
        return file
    }

    /** Sistem paylaşım sayfası için Intent (görsel FileProvider ile geçici izinle verilir). */
    fun shareIntent(context: Context, report: WeeklyReport): Intent {
        val file = save(context, report)
        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
        val send = Intent(Intent.ACTION_SEND)
            .setType("image/png")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_TEXT, L.t("KitapKaydır ile geçen haftam", "My last week with KitapKaydır"))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        return Intent.createChooser(send, L.t("Haftalık özeti paylaş", "Share weekly summary"))
    }
}
