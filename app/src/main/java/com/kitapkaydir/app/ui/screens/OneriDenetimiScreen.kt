package com.kitapkaydir.app.ui.screens

import com.kitapkaydir.app.ui.theme.Bosluk

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kitapkaydir.app.data.Book
import com.kitapkaydir.app.data.OneriDenetimi
import com.kitapkaydir.app.data.OneriDenetimi.Isaret
import com.kitapkaydir.app.ui.AppViewModel
import com.kitapkaydir.app.ui.L
import com.kitapkaydir.app.ui.components.BookCover
import com.kitapkaydir.app.ui.components.CoverSize
import com.kitapkaydir.app.ui.components.WholeWordText
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt

/**
 * V9.2 "Öneri denetimi": şu anki 20 öneri karışık sırada ve nedenleri gizli gösterilir; okur her birini okudum /
 * tanıyorum / ilgimi çeker / alakasız diye işaretler. Sonuç cihazda ve yedekte saklanır (KARARLAR #86).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OneriDenetimiScreen(vm: AppViewModel, onBack: () -> Unit) {
    val gecmis by vm.denetimler.collectAsStateWithLifecycle()
    var liste by remember { mutableStateOf<List<Pair<Int, Book>>?>(null) }
    var basladi by remember { mutableStateOf(false) }
    val isaretler = remember { mutableStateListOf<Isaret>() }
    var bitti by remember { mutableStateOf<OneriDenetimi.Tur?>(null) }
    LaunchedEffect(basladi) { if (basladi && liste == null) liste = vm.denetimListesi() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(L.t("Öneri denetimi", "Suggestion check")) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, L.t("Geri", "Back")) } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Bosluk.kenar)
                .padding(bottom = Bosluk.xxl),
            verticalArrangement = Arrangement.spacedBy(Bosluk.l),
        ) {
            val l = liste
            val sonuc = bitti
            when {
                sonuc != null -> Sonuc(sonuc, gecmis, onBack)
                !basladi -> Giris(gecmis) { basladi = true }
                l == null -> Text(L.t("Öneriler hazırlanıyor…", "Preparing suggestions…"), style = MaterialTheme.typography.bodyLarge)
                l.isEmpty() -> Text(
                    L.t("Henüz denetlenecek öneri yok. Birkaç kitap kaydırınca tekrar dene.", "No suggestions to check yet. Swipe a few books and try again."),
                    style = MaterialTheme.typography.bodyLarge,
                )
                else -> {
                    val i = isaretler.size
                    LinearProgressIndicator(progress = { i / l.size.toFloat() }, modifier = Modifier.fillMaxWidth())
                    Text(L.t("${i + 1} / ${l.size}", "${i + 1} of ${l.size}"), style = MaterialTheme.typography.labelLarge)
                    val book = l[i].second
                    Kart(book) { isaret ->
                        isaretler += isaret
                        if (isaretler.size == l.size) {
                            val tur = OneriDenetimi.Tur(
                                zaman = System.currentTimeMillis(),
                                kayitlar = l.mapIndexed { k, (sira, b) -> OneriDenetimi.Kayit(b.id, b.title, b.author, sira, isaretler[k]) },
                            )
                            vm.denetimiKaydet(tur)
                            bitti = tur
                        }
                    }
                    if (i > 0) {
                        TextButton(onClick = { isaretler.removeAt(isaretler.lastIndex) }, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text(L.t("Öncekini değiştir", "Change the previous one"))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Giris(gecmis: List<OneriDenetimi.Tur>, onBasla: () -> Unit) {
    Text(
        L.t(
            "Sana şu an önerdiğimiz 20 kitabı karışık sırayla, nedenlerini göstermeden soracağız. Her biri için dürüstçe seç: okudun mu, tanıyor musun, ilgini çekiyor mu, yoksa sana alakasız mı?",
            "We'll show the 20 books we currently suggest, shuffled and without reasons. For each, pick honestly: have you read it, do you know it, does it interest you, or is it unrelated to you?",
        ),
        style = MaterialTheme.typography.bodyLarge,
    )
    Text(
        L.t(
            "\"İlgimi çeker\" dediklerin okuma listene girer, \"Okudum\" dediklerin okuduklarına. \"Alakasız\" dediklerin yalnızca önerilerden kalkar. Sonuçlar bu telefonda ve yedeğinde saklanır.",
            "Books you mark \"Interested\" go to your reading list, \"Read\" ones to your reads. \"Unrelated\" ones are only removed from suggestions. Results stay on this phone and in your backup.",
        ),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Button(onClick = onBasla, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(L.t("Başla", "Start")) }
    Gecmis(gecmis)
}

@Composable
private fun Kart(book: Book, onIsaret: (Isaret) -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(Bosluk.l), horizontalAlignment = Alignment.CenterHorizontally) {
            BookCover(book, Modifier.width(120.dp), size = CoverSize.Medium)
            Spacer(Modifier.height(Bosluk.m))
            WholeWordText(book.title, style = MaterialTheme.typography.titleLarge, maxLines = 3)
            Text(book.author, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
    }
    // 2×2 düğme; her biri en az 48dp yüksek.
    Row(horizontalArrangement = Arrangement.spacedBy(Bosluk.m)) {
        OutlinedButton(onClick = { onIsaret(Isaret.OKUDUM) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text(L.t("Okudum", "Read it")) }
        OutlinedButton(onClick = { onIsaret(Isaret.TANIYORUM) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text(L.t("Tanıyorum", "I know it")) }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(Bosluk.m)) {
        Button(onClick = { onIsaret(Isaret.ILGIMI_CEKER) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text(L.t("İlgimi çeker", "Interested")) }
        OutlinedButton(onClick = { onIsaret(Isaret.ALAKASIZ) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text(L.t("Alakasız", "Unrelated")) }
    }
}

@Composable
private fun Sonuc(tur: OneriDenetimi.Tur, gecmis: List<OneriDenetimi.Tur>, onBitti: () -> Unit) {
    val yuzde = (tur.alakasizOrani * 100).roundToInt()
    Text(L.t("Teşekkürler!", "Thank you!"), style = MaterialTheme.typography.headlineSmall)
    Text(
        L.t(
            "20 önerinin ${tur.say(Isaret.ALAKASIZ)} tanesi sana alakasız geldi (%$yuzde). ${tur.say(Isaret.ILGIMI_CEKER)} kitap okuma listene, ${tur.say(Isaret.OKUDUM)} kitap okuduklarına eklendi; ${tur.say(Isaret.TANIYORUM)} kitabı tanıyorsun.",
            "${tur.say(Isaret.ALAKASIZ)} of 20 suggestions felt unrelated ($yuzde%). ${tur.say(Isaret.ILGIMI_CEKER)} went to your reading list, ${tur.say(Isaret.OKUDUM)} to your reads; you know ${tur.say(Isaret.TANIYORUM)}.",
        ),
        style = MaterialTheme.typography.bodyLarge,
    )
    Button(onClick = onBitti, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(L.t("Bitti", "Done")) }
    Gecmis(gecmis)
}

@Composable
private fun Gecmis(gecmis: List<OneriDenetimi.Tur>) {
    if (gecmis.isEmpty()) return
    Text(L.t("Önceki denetimler", "Earlier checks"), style = MaterialTheme.typography.titleMedium)
    val df = DateFormat.getDateInstance(DateFormat.MEDIUM, L.locale)
    gecmis.sortedByDescending { it.zaman }.take(10).forEach { t ->
        Text(
            L.t(
                "${df.format(Date(t.zaman))}: alakasız %${(t.alakasizOrani * 100).roundToInt()}, ilgimi çeker ${t.say(Isaret.ILGIMI_CEKER)}, okudum ${t.say(Isaret.OKUDUM)}",
                "${df.format(Date(t.zaman))}: unrelated ${(t.alakasizOrani * 100).roundToInt()}%, interested ${t.say(Isaret.ILGIMI_CEKER)}, read ${t.say(Isaret.OKUDUM)}",
            ),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}
