package com.kitapkaydir.app.domain

import com.kitapkaydir.app.ui.L
import org.json.JSONObject

/**
 * Tema sözlüğü (src/main/resources/themes.json). Katalog hattı (tools/catalog/themes.py) aynı dosyayı ve
 * aynı eşleştirme kuralını kullanır: etiket küçük harfe çevrilir, anahtar kelime kelime sınırında aranır,
 * 'exclude' parçalarından birini içeren etiket o temaya sayılmaz.
 */
object Themes {

    data class Theme(
        val id: String,
        val tr: String,
        val en: String,
        val olQuery: String,
        internal val patterns: List<Regex>,
        internal val exclude: List<String>,
    ) {
        val label: String get() = L.t(tr, en)
    }

    const val MAX_THEMES = 6

    val all: List<Theme> by lazy { load() }
    private val byId: Map<String, Theme> by lazy { all.associateBy { it.id } }

    fun get(id: String): Theme? = byId[id]

    fun label(id: String): String = get(id)?.label ?: id

    /** Konu/tür etiketlerinden en fazla 6 tema kimliği; en çok eşleşen önce. */
    fun forSubjects(labels: List<String>): List<String> {
        if (labels.isEmpty()) return emptyList()
        val lower = labels.map { it.lowercase().trim() }.filter { it.isNotEmpty() }
        // Kurmaca eserde kurgu dışı temalar (tarih, bilim, felsefe…) gürültüdür: "Cesur Yeni Dünya #bilim #tarih".
        val fictionWork = lower.any { "fiction" in it || "novel" in it }
        val counts = LinkedHashMap<String, Int>()
        for (t in all) {
            if (fictionWork && "fiction" in t.exclude) continue
            val n = lower.count { s -> t.exclude.none { it in s } && t.patterns.any { p -> p.containsMatchIn(s) } }
            if (n > 0) counts[t.id] = n
        }
        // Eşitlikte sözlükteki sıra korunur (sortedByDescending kararlıdır).
        return counts.entries.sortedByDescending { it.value }.take(MAX_THEMES).map { it.key }
    }

    private fun load(): List<Theme> {
        val text = Themes::class.java.getResourceAsStream("/themes.json")
            ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            ?: return emptyList()
        val arr = JSONObject(text).getJSONArray("themes")
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val kw = o.getJSONArray("keywords")
            val ex = o.optJSONArray("exclude")
            Theme(
                id = o.getString("id"),
                tr = o.getString("tr"),
                en = o.getString("en"),
                olQuery = o.getString("ol"),
                patterns = (0 until kw.length()).map { k ->
                    Regex("(?<![a-zçğıöşü])" + Regex.escape(kw.getString(k).lowercase()) + "(?![a-zçğıöşü])")
                },
                exclude = if (ex == null) emptyList() else (0 until ex.length()).map { ex.getString(it).lowercase() },
            )
        }
    }
}
