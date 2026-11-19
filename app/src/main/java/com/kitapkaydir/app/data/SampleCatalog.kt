package com.kitapkaydir.app.data

/**
 * TEST AMAÇLI ÖRNEK KATALOG (Faz 1).
 *
 * Yönerge v2, Bölüm 12: Faz 1'de yalnızca açıkça etiketlenmiş küçük bir örnek katalog kullanılır.
 * Gerçek katalog Faz 2'de `tools/catalog/` veri hattıyla (Wikidata + Open Library) üretilecek.
 *
 * Yalnızca eser adı, yazar, ilk yayın yılı ve seri bilgisi girilmiştir. Sayfa sayısı ve tanıtım
 * metni baskıya göre değiştiği ve doğrulanmadığı için bilinçli olarak boş bırakılmıştır.
 * "Giriş kolaylığı" işareti editoryal bir başlangıç değeridir.
 */
object SampleCatalog {

    private fun b(
        id: String,
        title: String,
        author: String,
        year: Int?,
        category: Category,
        easy: Boolean = false,
        series: String? = null,
        seriesIndex: Int? = null,
    ) = Book(
        id = id,
        title = title,
        author = author,
        year = year,
        category = category.id,
        pages = null,
        description = null,
        coverId = null,
        series = series,
        seriesIndex = seriesIndex,
        easyEntry = easy,
        isSample = true,
    )

    val books: List<Book> = listOf(
        // Türk edebiyatı
        b("kurk-mantolu-madonna", "Kürk Mantolu Madonna", "Sabahattin Ali", 1943, Category.TURK, easy = true),
        b("icimizdeki-seytan", "İçimizdeki Şeytan", "Sabahattin Ali", 1940, Category.TURK),
        b("kuyucakli-yusuf", "Kuyucaklı Yusuf", "Sabahattin Ali", 1937, Category.TURK),
        b("tutunamayanlar", "Tutunamayanlar", "Oğuz Atay", 1971, Category.TURK),
        b("tehlikeli-oyunlar", "Tehlikeli Oyunlar", "Oğuz Atay", 1973, Category.TURK),
        b("saatleri-ayarlama", "Saatleri Ayarlama Enstitüsü", "Ahmet Hamdi Tanpınar", 1961, Category.TURK),
        b("huzur", "Huzur", "Ahmet Hamdi Tanpınar", 1949, Category.TURK),
        b("ince-memed", "İnce Memed", "Yaşar Kemal", 1955, Category.TURK),
        b("ask-i-memnu", "Aşk-ı Memnu", "Halit Ziya Uşaklıgil", 1900, Category.TURK),
        b("mai-ve-siyah", "Mai ve Siyah", "Halit Ziya Uşaklıgil", 1897, Category.TURK),
        b("calikusu", "Çalıkuşu", "Reşat Nuri Güntekin", 1922, Category.TURK, easy = true),
        b("kiralik-konak", "Kiralık Konak", "Yakup Kadri Karaosmanoğlu", 1922, Category.TURK),
        b("yaban", "Yaban", "Yakup Kadri Karaosmanoğlu", 1932, Category.TURK),
        b("sinekli-bakkal", "Sinekli Bakkal", "Halide Edib Adıvar", 1936, Category.TURK),
        b("fatih-harbiye", "Fatih-Harbiye", "Peyami Safa", 1931, Category.TURK, easy = true),
        b("dokuzuncu-hariciye", "Dokuzuncu Hariciye Koğuşu", "Peyami Safa", 1930, Category.TURK, easy = true),
        b("benim-adim-kirmizi", "Benim Adım Kırmızı", "Orhan Pamuk", 1998, Category.TURK),
        b("masumiyet-muzesi", "Masumiyet Müzesi", "Orhan Pamuk", 2008, Category.ROMAN),
        b("bir-dugun-gecesi", "Bir Düğün Gecesi", "Adalet Ağaoğlu", 1979, Category.TURK),

        // Dünya klasikleri
        b("suc-ve-ceza", "Suç ve Ceza", "Fyodor Dostoyevski", 1866, Category.KLASIK),
        b("sefiller", "Sefiller", "Victor Hugo", 1862, Category.KLASIK),
        b("anna-karenina", "Anna Karenina", "Lev Tolstoy", 1877, Category.KLASIK),
        b("donusum", "Dönüşüm", "Franz Kafka", 1915, Category.KLASIK, easy = true),
        b("yabanci", "Yabancı", "Albert Camus", 1942, Category.KLASIK, easy = true),
        b("fareler-ve-insanlar", "Fareler ve İnsanlar", "John Steinbeck", 1937, Category.KLASIK, easy = true),
        b("hayvan-ciftligi", "Hayvan Çiftliği", "George Orwell", 1945, Category.KLASIK, easy = true),
        b("gurur-ve-onyargi", "Gurur ve Önyargı", "Jane Austen", 1813, Category.KLASIK),
        b("don-kisot", "Don Kişot", "Miguel de Cervantes", 1605, Category.KLASIK),
        b("simyaci", "Simyacı", "Paulo Coelho", 1988, Category.ROMAN, easy = true),

        // Çocukluk ve gençlik
        b("kucuk-prens", "Küçük Prens", "Antoine de Saint-Exupéry", 1943, Category.COCUK, easy = true),
        b("seker-portakali", "Şeker Portakalı", "José Mauro de Vasconcelos", 1968, Category.COCUK, easy = true),
        b("momo", "Momo", "Michael Ende", 1973, Category.COCUK, easy = true),
        b("pal-sokagi", "Pal Sokağı Çocukları", "Ferenc Molnár", 1906, Category.COCUK, easy = true),
        b("cikolata-fabrikasi", "Charlie'nin Çikolata Fabrikası", "Roald Dahl", 1964, Category.COCUK, easy = true),

        // Bilim kurgu
        b("bin-dokuz-yuz-seksen-dort", "1984", "George Orwell", 1949, Category.BILIMKURGU),
        b("cesur-yeni-dunya", "Cesur Yeni Dünya", "Aldous Huxley", 1932, Category.BILIMKURGU),
        b("fahrenheit-451", "Fahrenheit 451", "Ray Bradbury", 1953, Category.BILIMKURGU, easy = true),
        b("dune", "Dune", "Frank Herbert", 1965, Category.BILIMKURGU),
        b("vakif", "Vakıf", "Isaac Asimov", 1951, Category.BILIMKURGU),

        // Fantastik
        b("hobbit", "Hobbit", "J. R. R. Tolkien", 1937, Category.FANTASTIK, easy = true),
        b("yuzuk-kardesligi", "Yüzük Kardeşliği", "J. R. R. Tolkien", 1954, Category.FANTASTIK, series = "Yüzüklerin Efendisi", seriesIndex = 1),
        b("iki-kule", "İki Kule", "J. R. R. Tolkien", 1954, Category.FANTASTIK, series = "Yüzüklerin Efendisi", seriesIndex = 2),
        b("kralin-donusu", "Kralın Dönüşü", "J. R. R. Tolkien", 1955, Category.FANTASTIK, series = "Yüzüklerin Efendisi", seriesIndex = 3),
        b("hp-felsefe-tasi", "Harry Potter ve Felsefe Taşı", "J. K. Rowling", 1997, Category.FANTASTIK, easy = true, series = "Harry Potter", seriesIndex = 1),
        b("hp-sirlar-odasi", "Harry Potter ve Sırlar Odası", "J. K. Rowling", 1998, Category.FANTASTIK, series = "Harry Potter", seriesIndex = 2),
        b("hp-azkaban", "Harry Potter ve Azkaban Tutsağı", "J. K. Rowling", 1999, Category.FANTASTIK, series = "Harry Potter", seriesIndex = 3),

        // Polisiye
        b("dogu-ekspresi", "Doğu Ekspresinde Cinayet", "Agatha Christie", 1934, Category.POLISIYE, easy = true),
        b("ve-sonra-hic-kimse", "Ve Sonra Hiç Kimse Kalmadı", "Agatha Christie", 1939, Category.POLISIYE, easy = true),
        b("baskervillerin-kopegi", "Baskervillerin Köpeği", "Arthur Conan Doyle", 1902, Category.POLISIYE, easy = true),
        b("gulun-adi", "Gülün Adı", "Umberto Eco", 1980, Category.POLISIYE),

        // Tarih
        b("sapiens", "Sapiens", "Yuval Noah Harari", 2011, Category.TARIH),
        b("nutuk", "Nutuk", "Mustafa Kemal Atatürk", 1927, Category.TARIH),

        // Felsefe
        b("sofienin-dunyasi", "Sofie'nin Dünyası", "Jostein Gaarder", 1991, Category.FELSEFE),
        b("devlet", "Devlet", "Platon", null, Category.FELSEFE),
        b("boyle-buyurdu-zerdust", "Böyle Buyurdu Zerdüşt", "Friedrich Nietzsche", 1883, Category.FELSEFE),

        // Bilim ve popüler bilim
        b("zamanin-kisa-tarihi", "Zamanın Kısa Tarihi", "Stephen Hawking", 1988, Category.BILIM),
        b("kozmos", "Kozmos", "Carl Sagan", 1980, Category.BILIM),
        b("gen-bencildir", "Gen Bencildir", "Richard Dawkins", 1976, Category.BILIM),

        // Kişisel gelişim
        b("atomik-aliskanliklar", "Atomik Alışkanlıklar", "James Clear", 2018, Category.GELISIM, easy = true),
        b("insanin-anlam-arayisi", "İnsanın Anlam Arayışı", "Viktor E. Frankl", 1946, Category.GELISIM, easy = true),
        b("akis", "Akış", "Mihaly Csikszentmihalyi", 1990, Category.GELISIM),
    )
}
