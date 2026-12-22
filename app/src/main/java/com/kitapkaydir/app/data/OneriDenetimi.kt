package com.kitapkaydir.app.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * V9.2 "Öneri denetimi" (kör liste): okur o anki ilk [BOYUT] öneriyi karışık sırada, nedenleri gizli görür ve her
 * birini işaretler. Sonuçlar cihazda (ayarlar) ve yedekte (`oneriDenetimi` alanı) saklanır; motorun okur gözünde
 * nasıl gittiğinin ölçüsüdür (KARARLAR #86).
 */
object OneriDenetimi {

    const val BOYUT = 20

    /** T = tanıyorum, O = okudum, İ = ilgimi çeker, A = alakasız. */
    enum class Isaret(val kod: String) { TANIYORUM("T"), OKUDUM("O"), ILGIMI_CEKER("İ"), ALAKASIZ("A");
        companion object { fun of(kod: String): Isaret? = entries.firstOrNull { it.kod == kod } }
    }

    data class Kayit(
        val bookId: String,
        val baslik: String,
        val yazar: String,
        /** Önerideki sırası (1 = en üst); ekranda gösterilmez. */
        val sira: Int,
        val isaret: Isaret,
    )

    data class Tur(val zaman: Long, val kayitlar: List<Kayit>) {
        fun say(i: Isaret): Int = kayitlar.count { it.isaret == i }

        /** Alakasız oranı (0–1). */
        val alakasizOrani: Double get() = if (kayitlar.isEmpty()) 0.0 else say(Isaret.ALAKASIZ).toDouble() / kayitlar.size

        /** İlk 10 öneride alakasız oranı (sıra gizli tutulsa da kaydedilir). */
        val ilk10Alakasiz: Double get() = kayitlar.filter { it.sira <= 10 }.let { l ->
            if (l.isEmpty()) 0.0 else l.count { it.isaret == Isaret.ALAKASIZ }.toDouble() / l.size
        }
    }

    /** Kör sıra: önerilerin ilk [BOYUT]'u, tohuma bağlı karışık sırada. Okur sırayı ve nedeni görmez. */
    fun <T> korSira(oneriler: List<T>, tohum: Long): List<Pair<Int, T>> =
        oneriler.take(BOYUT).mapIndexed { i, r -> (i + 1) to r }.shuffled(java.util.Random(tohum))

    fun toJson(turlar: List<Tur>): JSONArray = JSONArray().apply {
        turlar.forEach { t ->
            put(
                JSONObject().apply {
                    put("zaman", t.zaman)
                    put(
                        "kayitlar",
                        JSONArray().apply {
                            t.kayitlar.forEach { k ->
                                put(
                                    JSONObject().apply {
                                        put("bookId", k.bookId); put("baslik", k.baslik); put("yazar", k.yazar)
                                        put("sira", k.sira); put("isaret", k.isaret.kod)
                                    },
                                )
                            }
                        },
                    )
                },
            )
        }
    }

    fun fromJson(arr: JSONArray?): List<Tur> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val ks = o.optJSONArray("kayitlar") ?: JSONArray()
            val kayitlar = (0 until ks.length()).mapNotNull { j ->
                val k = ks.optJSONObject(j) ?: return@mapNotNull null
                val isaret = Isaret.of(k.optString("isaret")) ?: return@mapNotNull null
                Kayit(k.optString("bookId"), k.optString("baslik"), k.optString("yazar"), k.optInt("sira", 0), isaret)
            }
            if (kayitlar.isEmpty()) null else Tur(o.optLong("zaman", 0L), kayitlar)
        }
    }

    fun parse(text: String?): List<Tur> =
        if (text.isNullOrBlank()) emptyList() else runCatching { fromJson(JSONArray(text)) }.getOrDefault(emptyList())

    /** İçe aktarmada birleştirme: aynı zamanlı tur bir kez, zamana göre sıralı. */
    fun birlestir(a: List<Tur>, b: List<Tur>): List<Tur> =
        (a + b).distinctBy { it.zaman }.sortedBy { it.zaman }
}
