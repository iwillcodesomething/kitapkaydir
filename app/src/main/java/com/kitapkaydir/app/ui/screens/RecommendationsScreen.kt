package com.kitapkaydir.app.ui.screens

import com.kitapkaydir.app.ui.theme.Bosluk

import com.kitapkaydir.app.ui.L
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.kitapkaydir.app.data.categoryEnum
import com.kitapkaydir.app.data.themeIds
import com.kitapkaydir.app.domain.Themes
import com.kitapkaydir.app.domain.ZevkGeriBildirimi
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kitapkaydir.app.data.Book
import com.kitapkaydir.app.ui.AppViewModel
import com.kitapkaydir.app.ui.components.BookTile
import com.kitapkaydir.app.ui.components.EmptyState
import com.kitapkaydir.app.ui.components.SectionTitle

@Composable
fun RecommendationsScreen(
    vm: AppViewModel,
    onOpenBook: (String) -> Unit,
    onDiscover: () -> Unit,
    onAudit: () -> Unit = {},
) {
    val state by vm.recommendations.collectAsStateWithLifecycle()
    // V9.2: "Bana göre değil" nedeni sorulan kitap.
    var nedenSor by remember { mutableStateOf<Book?>(null) }
    nedenSor?.let { b ->
        NedenDialog(
            book = b,
            onPick = { neden, tema -> vm.banaGoreDegil(b.id, neden, tema); nedenSor = null },
            onDismiss = { nedenSor = null },
        )
    }
    val taste by vm.taste.collectAsStateWithLifecycle()
    val analysis by vm.analysis.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = Bosluk.xxl),
    ) {
        item {
            Column(Modifier.padding(start = Bosluk.kenar, end = Bosluk.kenar, top = Bosluk.xl, bottom = Bosluk.s)) {
                Text(L.t("Önerilenler", "For you"), style = MaterialTheme.typography.displaySmall)
                Text(
                    L.t("Kaydırdıkça seni daha iyi tanıyoruz. Her önerinin yanında nedenini görürsün.", "We get to know you as you swipe. Each suggestion shows why."),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item {
            com.kitapkaydir.app.ui.components.TasteCard(
                taste = taste,
                analyzing = analysis.running,
                onlineEnabled = settings.onlineDiscovery,
                modifier = Modifier.padding(horizontal = Bosluk.kenar, vertical = Bosluk.s),
            )
        }

        if (state.wantList.isNotEmpty()) {
            item {
                Shelf(
                    title = L.t("Okuma listen", "Your reading list"),
                    subtitle = L.t("Okumak istediğin kitaplar", "Books you want to read"),
                    books = state.wantList.map { it to null },
                    onOpen = onOpenBook,
                )
            }
        }

        if (state.starters.isNotEmpty()) {
            item {
                Shelf(
                    title = L.t("Başlangıç için", "To get started"),
                    subtitle = L.t("Kısa sürede içine çeken, giriş kolay kitaplar", "Easy-to-enter books that pull you in quickly"),
                    books = state.starters.map { it.book to it.reason },
                    onOpen = onOpenBook,
                )
            }
        }

        if (state.starters.isNotEmpty() || state.wantList.isNotEmpty()) {
            item { com.kitapkaydir.app.ads.AdBanner(Modifier.padding(top = Bosluk.s)) }
        }

        if (state.forYou.isNotEmpty()) {
            item {
                Shelf(
                    title = L.t("Senin için", "Picked for you"),
                    subtitle = L.t("Kaydırma ve okuma geçmişine göre", "Based on your swipes and reading"),
                    books = state.forYou.map { it.book to it.reason },
                    onOpen = onOpenBook,
                    onNotForMe = { nedenSor = it },
                    onWant = { vm.ilgimiCeker(it.id) },
                )
            }
            item {
                TextButton(onClick = onAudit, modifier = Modifier.padding(start = Bosluk.m, top = Bosluk.s)) {
                    Icon(Icons.Filled.TaskAlt, contentDescription = null)
                    Spacer(Modifier.width(Bosluk.s))
                    Text(L.t("Önerileri denetle", "Check your suggestions"))
                }
            }
        }

        if (state.forYou.isEmpty() && state.starters.isEmpty() && state.wantList.isEmpty()) {
            item {
                EmptyState(
                    icon = Icons.Filled.AutoAwesome,
                    title = L.t("Önerilerin hazırlanıyor", "Your suggestions are on the way"),
                    body = L.t("Birkaç kitap kaydırdığında sana özel raflar burada belirecek.", "Swipe a few books and personal shelves will appear here."),
                    action = { OutlinedButton(onClick = onDiscover) { Text(L.t("Keşfetmeye başla", "Start discovering")) } },
                )
            }
        }
    }
}

@Composable
private fun Shelf(
    title: String,
    subtitle: String,
    books: List<Pair<Book, String?>>,
    onOpen: (String) -> Unit,
    onNotForMe: ((Book) -> Unit)? = null,
    onWant: ((Book) -> Unit)? = null,
) {
    Column(Modifier.padding(top = Bosluk.kenar)) {
        SectionTitle(title, subtitle)
        Spacer(Modifier.height(Bosluk.m))
        LazyRow(
            contentPadding = PaddingValues(horizontal = Bosluk.kenar),
            horizontalArrangement = Arrangement.spacedBy(Bosluk.m),
        ) {
            items(books, key = { it.first.id }) { (book, reason) ->
                Column(Modifier.width(124.dp)) {
                    BookTile(
                        book = book,
                        caption = reason,
                        modifier = Modifier
                            .width(124.dp)
                            .clickable { onOpen(book.id) },
                    )
                    if (onNotForMe != null && onWant != null) {
                        // V9.2: iki hızlı yanıt; 48dp dokunma alanı.
                        Row {
                            IconButton(onClick = { onWant(book) }) {
                                Icon(Icons.Filled.BookmarkAdd, contentDescription = L.t("İlgimi çeker: ${book.title}", "Interested: ${book.title}"), tint = MaterialTheme.colorScheme.primary)
                            }
                            IconButton(onClick = { onNotForMe(book) }) {
                                Icon(Icons.Filled.ThumbDown, contentDescription = L.t("Bana göre değil: ${book.title}", "Not for me: ${book.title}"), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** V9.2: "Bana göre değil" nedeni. Yazar seçilirse o yazar önerilerden çıkar; tür ve konu geri itilir. */
@Composable
private fun NedenDialog(
    book: Book,
    onPick: (ZevkGeriBildirimi.Neden, String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val tema = book.themeIds.firstOrNull()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(L.t("Neden sana göre değil?", "Why isn't it for you?")) },
        text = {
            Column {
                Text(
                    L.t("Seçtiğin neden önerilerini değiştirir. Sonradan o yazardan ya da türden sevdiğin bir kitap okursan bu yanıt kendiliğinden yumuşar.",
                        "Your answer changes your suggestions. If you later love a book by that author or in that genre, it softens by itself."),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(Bosluk.s))
                NedenSecenek(L.t("Yazarı: ${book.author}", "The author: ${book.author}")) { onPick(ZevkGeriBildirimi.Neden.YAZAR, null) }
                NedenSecenek(L.t("Türü: ${book.categoryEnum.label}", "The genre: ${book.categoryEnum.label}")) { onPick(ZevkGeriBildirimi.Neden.TUR, null) }
                if (tema != null) {
                    NedenSecenek(L.t("Konusu: ${Themes.label(tema).lowercase(L.locale)}", "The subject: ${Themes.label(tema).lowercase(L.locale)}")) { onPick(ZevkGeriBildirimi.Neden.KONU, tema) }
                }
                NedenSecenek(L.t("Yalnızca bu kitap", "Just this book")) { onPick(ZevkGeriBildirimi.Neden.KITAP, null) }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(L.t("Vazgeç", "Cancel")) } },
    )
}

@Composable
private fun NedenSecenek(text: String, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Text(text, modifier = Modifier.fillMaxWidth(), maxLines = 2)
    }
}
