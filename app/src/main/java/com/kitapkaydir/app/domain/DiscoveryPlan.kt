package com.kitapkaydir.app.domain

import com.kitapkaydir.app.data.Category

/**
 * Keşfet destesi azaldığında internetten NE aranacağı (Faz 5).
 *
 * Eskiden yalnızca kategoriye göre aranıyordu. Artık okur profilinden sorgu planı çıkarılır:
 * sevilen temalar, sevilen yazarlar ve en çok okunan kategoriler sırayla (iç içe) sorgulanır.
 * Gelen eserler destede yine okur profiline göre sıralanır.
 */
object DiscoveryPlan {

    data class Item(
        /** Sayfalama ve "tükendi" takibi için sabit anahtar. */
        val key: String,
        /** Open Library sorgusu ("language:tur" sonradan eklenir). */
        val query: String,
        /** Eserin kendi etiketlerinden kategori çıkmazsa kullanılacak kategori. */
        val fallback: Category,
    )

    fun build(
        taste: TasteProfile,
        preferred: List<Category>,
        category: Category?,
        /** Sevilen yazarların kitaplarının en çok görüldüğü kategori. */
        authorCategory: Map<String, Category>,
        subjectQuery: (Category) -> String,
        yearFilter: (Category) -> String,
    ): List<Item> {
        val themes = taste.likedThemes.take(4).mapNotNull { (id, _) -> Themes.get(id) }
        val authors = taste.topAuthors.take(3)

        fun authorItem(a: String) = Item(
            key = "a:$a",
            query = "author:\"${a.replace("\"", "")}\"",
            fallback = authorCategory[a] ?: Category.ROMAN,
        )

        if (category != null) {
            val catQ = "(${subjectQuery(category)})"
            val out = ArrayList<Item>()
            themes.take(3).forEach { t ->
                out += Item("c:${category.id}|t:${t.id}", "$catQ AND (${t.olQuery})${yearFilter(category)}", category)
            }
            authors.filter { authorCategory[it] == category }.forEach { out += authorItem(it).copy(fallback = category) }
            out += Item("c:${category.id}", "$catQ${yearFilter(category)}", category)
            return out
        }

        val likedCats = taste.categories.entries.filter { it.value > 0.5 }.sortedByDescending { it.value }
            .mapNotNull { e -> Category.entries.firstOrNull { it.id == e.key } }
        val cats = (likedCats + preferred).distinct().ifEmpty { Category.entries.toList() }.take(4)
        val catItems = cats.map { Item("c:${it.id}", "(${subjectQuery(it)})${yearFilter(it)}", it) }
        val themeItems = themes.map { t ->
            // Temanın en çok göründüğü kategori bilinmediğinden roman varsayılır; sınıflandırma etiketlerden yapılır.
            Item("t:${t.id}", "(${t.olQuery})", likedCats.firstOrNull() ?: Category.ROMAN)
        }
        val authorItems = authors.map { authorItem(it) }

        // İç içe sıra: tema, yazar, tema, kategori, ... (profil yoksa yalnızca kategoriler).
        val out = ArrayList<Item>()
        val t = ArrayDeque(themeItems)
        val a = ArrayDeque(authorItems)
        val c = ArrayDeque(catItems)
        while (t.isNotEmpty() || a.isNotEmpty() || c.isNotEmpty()) {
            t.removeFirstOrNull()?.let { out += it }
            a.removeFirstOrNull()?.let { out += it }
            t.removeFirstOrNull()?.let { out += it }
            c.removeFirstOrNull()?.let { out += it }
        }
        return out.distinctBy { it.key }
    }
}
