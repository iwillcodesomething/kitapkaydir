package com.kitapkaydir.app.data

import org.json.JSONObject
import java.io.File
import java.time.LocalDate

/**
 * V5: cihaz üstü otomatik yedekler. Uygulamanın kendi dizininde, ağ ve izin gerektirmez.
 *  - Günlük yedek: `yedek-YYYY-MM-DD.json`; gün içinde içerik değiştikçe aynı dosya güncellenir, en yeni [KEEP] gün tutulur.
 *  - Güvenlik yedeği: "yerine koy" ile geri yüklemeden hemen önce `guvenlik-<zaman>.json`; en yeni [KEEP_SAFETY] tutulur.
 * Boş içerik (hiç durum ve oturum yok) yedeklenmez: bozulan ya da silinen veritabanı son iyi yedeğin üzerine yazmasın.
 */
object LocalBackups {
    const val DIR = "yedekler"
    const val KEEP = 7
    const val KEEP_SAFETY = 3
    private const val DAILY = "yedek-"
    private const val SAFETY = "guvenlik-"

    data class Entry(val file: File, val label: String, val safety: Boolean, val statuses: Int, val sessions: Int, val quotes: Int = 0) {
        val isEmpty: Boolean get() = statuses == 0 && sessions == 0 && quotes == 0
    }

    private val exportedAt = Regex("\"exportedAt\"\\s*:\\s*-?\\d+")

    /** `exportedAt` dışında aynı içerik mi? */
    fun sameContent(a: String, b: String): Boolean = exportedAt.replace(a, "") == exportedAt.replace(b, "")

    private fun counts(text: String): Triple<Int, Int, Int>? = runCatching {
        val o = JSONObject(text)
        Triple(o.optJSONArray("statuses")?.length() ?: 0, o.optJSONArray("sessions")?.length() ?: 0, o.optJSONArray("quotes")?.length() ?: 0)
    }.getOrNull()

    /** Bugünün yedeğini yazar. Yazıldıysa true; içerik boşsa ya da en yeni yedekle aynıysa false. */
    fun saveDaily(dir: File, today: LocalDate, content: String): Boolean {
        val (st, se, q) = counts(content) ?: return false
        if (st == 0 && se == 0 && q == 0) return false
        dir.mkdirs()
        val newest = daily(dir).firstOrNull()
        if (newest != null && runCatching { sameContent(newest.readText(), content) }.getOrDefault(false)) return false
        atomicWrite(File(dir, "$DAILY$today.json"), content)
        daily(dir).drop(KEEP).forEach { it.delete() }
        return true
    }

    /** "Yerine koy" öncesi güvenlik yedeği; boş içerik de yazılır (geri dönüş noktası her zaman olsun). */
    fun saveSafety(dir: File, nowMillis: Long, content: String): File {
        dir.mkdirs()
        val f = File(dir, "$SAFETY$nowMillis.json")
        atomicWrite(f, content)
        safety(dir).drop(KEEP_SAFETY).forEach { it.delete() }
        return f
    }

    /** Tüm yedekler, en yeni önce (önce günlükler, sonra güvenlik yedekleri kendi içinde yeniden eskiye). */
    fun list(dir: File): List<Entry> {
        val d = daily(dir).mapNotNull { f -> counts(f.readText())?.let { (a, b, q) -> Entry(f, f.name.removePrefix(DAILY).removeSuffix(".json"), false, a, b, q) } }
        val s = safety(dir).mapNotNull { f -> counts(f.readText())?.let { (a, b, q) -> Entry(f, f.name.removePrefix(SAFETY).removeSuffix(".json"), true, a, b, q) } }
        return d + s
    }

    /** Geri yüklemeye değer en yeni yedek (boş olmayan). */
    fun latestUseful(dir: File): Entry? = list(dir).firstOrNull { !it.isEmpty }

    fun deleteAll(dir: File) {
        dir.listFiles()?.forEach { it.delete() }
    }

    private fun daily(dir: File): List<File> =
        dir.listFiles { f -> f.name.startsWith(DAILY) && f.name.endsWith(".json") }.orEmpty().sortedByDescending { it.name }

    private fun safety(dir: File): List<File> =
        dir.listFiles { f -> f.name.startsWith(SAFETY) && f.name.endsWith(".json") }.orEmpty()
            .sortedByDescending { it.name.removePrefix(SAFETY).removeSuffix(".json").toLongOrNull() ?: 0L }

    /** Yarım yazılmış dosya kalmasın: geçici dosyaya yaz, sonra yeniden adlandır. */
    private fun atomicWrite(target: File, content: String) {
        val tmp = File(target.parentFile, target.name + ".tmp")
        tmp.writeText(content, Charsets.UTF_8)
        if (!tmp.renameTo(target)) {
            target.delete()
            tmp.renameTo(target)
        }
    }
}
