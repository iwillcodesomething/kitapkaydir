package com.kitapkaydir.app.domain

/**
 * V6: ISBN-10 / ISBN-13 doğrulama ve dönüşümü (cihazda, ağsız). Elle yazılan ISBN-10 ile katalogdaki ISBN-13
 * aynı kitabı bulur; yanlış yazılmış (sağlama basamağı tutmayan) numara "geçersiz" sayılır.
 */
object Isbn {
    /** Rakam ve X dışını atar; 10 ya da 13 haneli değilse null. */
    fun clean(raw: String): String? {
        val s = raw.filter { it.isDigit() || it == 'X' || it == 'x' }.uppercase()
        return s.takeIf { it.length == 10 || it.length == 13 }
    }

    fun isValid10(s: String): Boolean {
        if (s.length != 10 || !s.substring(0, 9).all { it.isDigit() }) return false
        val last = s[9]
        if (!(last.isDigit() || last == 'X')) return false
        var sum = 0
        for (i in 0 until 10) {
            val v = if (s[i] == 'X') 10 else s[i] - '0'
            sum += v * (10 - i)
        }
        return sum % 11 == 0
    }

    fun isValid13(s: String): Boolean {
        if (s.length != 13 || !s.all { it.isDigit() }) return false
        val sum = s.mapIndexed { i, c -> (c - '0') * if (i % 2 == 0) 1 else 3 }.sum()
        return sum % 10 == 0
    }

    fun to13(isbn10: String): String {
        val core = "978" + isbn10.substring(0, 9)
        val sum = core.mapIndexed { i, c -> (c - '0') * if (i % 2 == 0) 1 else 3 }.sum()
        return core + ((10 - sum % 10) % 10)
    }

    /** Yalnızca 978 önekli ISBN-13 için ISBN-10 karşılığı vardır. */
    fun to10(isbn13: String): String? {
        if (!isbn13.startsWith("978")) return null
        val core = isbn13.substring(3, 12)
        val sum = core.mapIndexed { i, c -> (c - '0') * (10 - i) }.sum()
        val check = (11 - sum % 11) % 11
        return core + if (check == 10) "X" else check.toString()
    }

    /** Geçerli bir ISBN'in aranacak tüm biçimleri (kendisi + diğer uzunluktaki karşılığı); geçersizse boş. */
    fun forms(raw: String): List<String> {
        val s = clean(raw) ?: return emptyList()
        return when {
            s.length == 10 && isValid10(s) -> listOf(s, to13(s))
            s.length == 13 && isValid13(s) -> listOfNotNull(s, to10(s))
            else -> emptyList()
        }
    }

    /** Bir kitabın `isbns` alanındaki numaralar (virgül/boşluk/| ile ayrılmış). */
    fun tokens(field: String?): List<String> =
        field.orEmpty().split(',', ' ', '|', ';').map { t -> t.filter { it.isDigit() || it == 'X' || it == 'x' }.uppercase() }
            .filter { it.length == 10 || it.length == 13 }
}
