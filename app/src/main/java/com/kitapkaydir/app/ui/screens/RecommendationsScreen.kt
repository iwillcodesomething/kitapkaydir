package com.kitapkaydir.app.ui.screens

import com.kitapkaydir.app.ui.L
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
) {
    val state by vm.recommendations.collectAsStateWithLifecycle()
    val taste by vm.taste.collectAsStateWithLifecycle()
    val analysis by vm.analysis.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 32.dp),
    ) {
        item {
            Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 8.dp)) {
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
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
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
            item { com.kitapkaydir.app.ads.AdBanner(Modifier.padding(top = 8.dp)) }
        }

        if (state.forYou.isNotEmpty()) {
            item {
                Shelf(
                    title = L.t("Senin için", "Picked for you"),
                    subtitle = L.t("Kaydırma ve okuma geçmişine göre", "Based on your swipes and reading"),
                    books = state.forYou.map { it.book to it.reason },
                    onOpen = onOpenBook,
                )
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
) {
    Column(Modifier.padding(top = 20.dp)) {
        SectionTitle(title, subtitle)
        Spacer(Modifier.height(12.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(books, key = { it.first.id }) { (book, reason) ->
                BookTile(
                    book = book,
                    caption = reason,
                    modifier = Modifier
                        .width(124.dp)
                        .clickable { onOpen(book.id) },
                )
            }
        }
    }
}
