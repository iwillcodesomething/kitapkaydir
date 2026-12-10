package com.kitapkaydir.app.domain

import org.json.JSONObject

/**
 * Kaynaklı okuma listeleri (V3.5, resources/canon_lists.json): MEB 100 temel eser, yayınevi klasik dizileri, tür
 * ödülleri (Hugo, Nebula, World Fantasy, Edgar…), "yüzyılın kitapları" seçkileri, çok satan listeleri. Dosyayı
 * katalog hattı üretir (tools/catalog/kanon/kanon.py); her liste kaynağını (adres + erişim tarihi) taşır, üyelikler
 * eser kimliğidir. Uydurma üyelik yoktur: eşlenemeyen liste satırı dışarıda kalır. Çalışma zamanında ağ kullanılmaz.
 */
object CanonLists {

    /** Liste türü: okul, dizi, odul, kanon, cok_satan, kiyas. */
    data class CanonList(val id: String, val name: String, val kind: String, val source: String, val members: List<String>)

    val all: List<CanonList> by lazy { load() }

    private val byBook: Map<String, List<CanonList>> by lazy {
        val m = HashMap<String, MutableList<CanonList>>()
        for (l in all) for (id in l.members) m.getOrPut(id) { ArrayList(2) }.add(l)
        m
    }

    /** Eserin geçtiği listeler (yoksa boş). Projenin kendi kıyas listesi motora sinyal olarak verilmez. */
    fun of(bookId: String): List<CanonList> = byBook[bookId].orEmpty()

    /** Okul/MEB listesi kökenli mi (tür personası ölçütü: okul listesi kökenli kart oranı). */
    fun isSchoolList(bookId: String): Boolean = of(bookId).any { it.kind == "okul" }

    private fun load(): List<CanonList> {
        val text = CanonLists::class.java.getResourceAsStream("/canon_lists.json")
            ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: return emptyList()
        val arr = JSONObject(text).getJSONArray("lists")
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val ms = o.getJSONArray("members")
            CanonList(o.getString("id"), o.getString("name"), o.getString("kind"), o.getString("source"),
                (0 until ms.length()).map { ms.getString(it) })
        }
    }
}
