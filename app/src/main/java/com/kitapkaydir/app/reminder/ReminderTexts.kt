package com.kitapkaydir.app.reminder

import com.kitapkaydir.app.ui.L
import java.time.LocalDate

/**
 * Hatırlatma metinleri (V3): kısa, sıcak, davet eden; suçlama, kayıp ya da zorunluluk dili yok.
 * 12 metin şu an okunan kitabın adını kullanır, 12 metin kitapsızdır. Her metnin Türkçe ve İngilizcesi yan yanadır.
 */
object ReminderTexts {

    /** Kitap adlı metinler; `%s` kitap adıdır. */
    val withBook: List<Pair<String, String>> = listOf(
        "“%s” seni bekliyor. 5 dakika yeter." to "“%s” is waiting for you. 5 minutes is enough.",
        "Kaldığın sayfa hazır: “%s” ile birkaç sayfaya ne dersin?" to "Your page is ready: how about a few pages of “%s”?",
        "Bir çay, bir sayfa “%s”. Ne dersin?" to "A cup of tea and a page of “%s”. How about it?",
        "“%s” içinde sırada ne var, merak ettin mi?" to "Curious what comes next in “%s”?",
        "Bugünün küçük molası: “%s”, 1 sayfa." to "Today's small break: “%s”, 1 page.",
        "“%s” için 10 dakikan var mı?" to "Do you have 10 minutes for “%s”?",
        "Okuma anın geldi. “%s” kaldığın yerde." to "It's your reading moment. “%s” is right where you left it.",
        "Hikâye devam ediyor: “%s”." to "The story goes on: “%s”.",
        "“%s” ile güne güzel bir an ekle." to "Add a lovely moment to your day with “%s”.",
        "Birkaç sayfa “%s”, sonra gününe devam." to "A few pages of “%s”, then on with your day.",
        "Ekranı bir kenara bırak; “%s” seni çağırıyor." to "Set the screen aside; “%s” is calling.",
        "“%s” bugün sana neler anlatacak?" to "What will “%s” tell you today?",
    )

    /** Kitapsız metinler. */
    val general: List<Pair<String, String>> = listOf(
        "Okuma anın geldi. 1 sayfa bile yeter." to "It's your reading moment. Even 1 page is enough.",
        "Kitabın seni bekliyor; 5 dakika yeter." to "Your book is waiting; 5 minutes is enough.",
        "Küçük bir okuma molası, günün en güzel anı olabilir." to "A small reading break can be the best moment of your day.",
        "Bugün hangi sayfada buluşalım?" to "Which page shall we meet on today?",
        "Bir sayfa, bir nefes. Hazır olduğunda buradayız." to "One page, one breath. We're here when you're ready.",
        "Rafındaki kitaplardan biri seni bekliyor." to "One of the books on your shelf is waiting for you.",
        "Bugün okumaya küçük bir yer açalım mı?" to "Shall we make a little room for reading today?",
        "5 dakikalık bir kaçamak: kitap ve sen." to "A 5-minute escape: you and a book.",
        "Okumak için kusursuz an yok; şimdi de güzel." to "There's no perfect moment to read; now is good too.",
        "Kısa bir mola, uzun bir hikâye." to "A short break, a long story.",
        "Sayfalar seni bekliyor; acele yok." to "The pages are waiting; no rush.",
        "Bugünün hikâyesi birkaç sayfa uzakta." to "Today's story is a few pages away.",
    )

    /** Kitap adı yerleştirilmiş tüm metinler (seçili dilde). */
    fun all(bookTitle: String?): List<String> {
        val book = bookTitle?.takeIf { it.isNotBlank() }
        val pairs = if (book != null) withBook.map { (tr, en) -> tr.format(book) to en.format(book) } + general else general
        return pairs.map { (tr, en) -> L.t(tr, en) }
    }

    /** Güne göre dönüşümlü seçim: aynı metin art arda iki gün gelmez. */
    fun pick(date: LocalDate, bookTitle: String?): String {
        val options = all(bookTitle)
        return options[Math.floorMod(date.toEpochDay(), options.size.toLong()).toInt()]
    }
}
