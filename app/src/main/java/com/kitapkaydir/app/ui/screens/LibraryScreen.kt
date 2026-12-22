package com.kitapkaydir.app.ui.screens

import com.kitapkaydir.app.ui.theme.Bosluk

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import com.kitapkaydir.app.ui.L
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.LocalLibrary
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kitapkaydir.app.data.ReadingStatus
import com.kitapkaydir.app.ui.AppViewModel
import com.kitapkaydir.app.ui.LibraryStats
import com.kitapkaydir.app.ui.components.BookTile
import com.kitapkaydir.app.ui.components.EmptyState
import com.kitapkaydir.app.domain.Search as CatalogSearch
import java.text.Collator
import java.util.Locale

private val tabs get() = listOf(
    ReadingStatus.READ to L.t("Okuduklarım", "Read"),
    ReadingStatus.READING to L.t("Okuyorum", "Reading"),
    ReadingStatus.WANT to L.t("Okuma listem", "Reading list"),
    ReadingStatus.UNSURE to L.t("Sonra bakarım", "Maybe later"),
    ReadingStatus.DROPPED to L.t("Bıraktıklarım", "Dropped"),
)

@Composable
fun LibraryScreen(
    vm: AppViewModel,
    onOpenBook: (String) -> Unit,
    onAddBook: () -> Unit,
    onOpenStats: () -> Unit = {},
) {
    val library by vm.library.collectAsStateWithLifecycle()
    val stats by vm.stats.collectAsStateWithLifecycle()
    var selected by rememberSaveable { mutableIntStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    // V6: kullanıcının rafları. Bir raf seçiliyken sekmeden bağımsız olarak o raftaki kitaplar görünür.
    val userShelves by vm.shelves.collectAsStateWithLifecycle()
    val membership by vm.shelfMembership.collectAsStateWithLifecycle()
    var shelfId by rememberSaveable { mutableStateOf<Long?>(null) }
    var renaming by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val activeShelf = userShelves.firstOrNull { it.id == shelfId }

    val trCollator = Collator.getInstance(Locale.forLanguageTag("tr-TR"))
    val status = tabs[selected].first
    val shelf = if (activeShelf != null) {
        library.filter { activeShelf.id in membership[it.book.id].orEmpty() }
    } else {
        library.filter { it.status == status }
    }
    val filtered = if (query.isBlank()) {
        shelf.sortedWith { a, b -> trCollator.compare(a.book.title, b.book.title) }
    } else {
        CatalogSearch.rank(shelf, query) { it.book }
    }

    Box(Modifier.fillMaxSize()) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 108.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = Bosluk.kenar, end = Bosluk.kenar, bottom = 96.dp),
        horizontalArrangement = Arrangement.spacedBy(Bosluk.m),
        verticalArrangement = Arrangement.spacedBy(Bosluk.kenar),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.padding(top = Bosluk.xl)) {
                Text(L.t("Kütüphanem", "Library"), style = MaterialTheme.typography.displaySmall)
                Spacer(Modifier.height(Bosluk.m))
                IdentityCard(stats, onClick = onOpenStats)
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                ScrollableTabRow(
                    selectedTabIndex = selected,
                    edgePadding = 0.dp,
                    containerColor = MaterialTheme.colorScheme.background,
                ) {
                    tabs.forEachIndexed { i, (s, label) ->
                        val count = library.count { it.status == s }
                        Tab(
                            selected = i == selected,
                            onClick = { selected = i },
                            text = { Text(if (count > 0) "$label ($count)" else label) },
                        )
                    }
                }
                Spacer(Modifier.height(Bosluk.m))
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Filled.Search, null) },
                    placeholder = { Text(L.t("Kitap ya da yazar ara", "Search books or authors")) },
                    shape = MaterialTheme.shapes.medium,
                )
                if (userShelves.isNotEmpty()) {
                    Spacer(Modifier.height(Bosluk.s))
                    androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(Bosluk.s)) {
                        items(userShelves.size) { i ->
                            val sh = userShelves[i]
                            androidx.compose.material3.FilterChip(
                                selected = sh.id == shelfId,
                                onClick = { shelfId = if (sh.id == shelfId) null else sh.id },
                                label = { Text("${sh.name} (${membership.count { sh.id in it.value }})") },
                            )
                        }
                    }
                    if (activeShelf != null) {
                        Row {
                            androidx.compose.material3.TextButton(onClick = { renaming = true }) { Text(L.t("Adını değiştir", "Rename")) }
                            androidx.compose.material3.TextButton(onClick = { confirmDelete = true }) { Text(L.t("Rafı sil", "Delete shelf")) }
                        }
                    }
                }
            }
        }
        if (filtered.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                EmptyState(
                    icon = Icons.Filled.LocalLibrary,
                    title = if (query.isBlank()) L.t("Bu raf henüz boş", "This shelf is empty for now") else L.t("Sonuç bulunamadı", "No results"),
                    body = when {
                        query.isNotBlank() -> L.t("Farklı bir kelimeyle aramayı dene.", "Try a different word.")
                        activeShelf != null -> L.t("Bir kitabın ayrıntısındaki \"Raflarım\" bölümünden bu rafa ekleyebilirsin.", "Add books to this shelf from \"My shelves\" on a book's page.")
                        status == ReadingStatus.READ -> L.t("Keşfet'teki \"Okuduklarımı ekle\" ile geçmişte okuduğun kitapları hızlıca kaydedebilirsin.", "Use \"Add books I've read\" in Discover to log past reads quickly.")
                        status == ReadingStatus.DROPPED -> L.t("Bıraktığın kitaplar burada durur. Bir kitabı bırakmak başarısızlık değil, doğru kitabı aramaktır.", "Books you drop live here. Dropping a book isn't failure; it's looking for the right one.")
                        else -> L.t("Keşfet ekranında kaydırdıkça burası dolacak.", "This fills up as you swipe in Discover.")
                    },
                )
            }
        } else {
            items(filtered, key = { it.book.id }) { item ->
                BookTile(
                    book = item.book,
                    caption = item.user?.rating?.let { "★".repeat(it) },
                    modifier = Modifier.clickable { onOpenBook(item.book.id) },
                )
            }
            // Liste sonunda tek afiş; altındaki boşluk "Kitap ekle" düğmesiyle çakışmayı önler.
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    com.kitapkaydir.app.ads.AdBanner()
                    Spacer(Modifier.height(72.dp))
                }
            }
        }
    }
    if (renaming && activeShelf != null) {
        NameDialog(
            title = L.t("Rafın adı", "Shelf name"),
            initial = activeShelf.name,
            onDismiss = { renaming = false },
            onSave = { vm.renameShelf(activeShelf.id, it); renaming = false },
        )
    }
    if (confirmDelete && activeShelf != null) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(L.t("\"${activeShelf.name}\" silinsin mi?", "Delete \"${activeShelf.name}\"?")) },
            text = { Text(L.t("Yalnızca raf silinir; kitapların ve durumları kütüphanende kalır.", "Only the shelf is deleted; your books and their statuses stay.")) },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { vm.deleteShelf(activeShelf.id); shelfId = null; confirmDelete = false }) {
                    Text(L.t("Sil", "Delete"))
                }
            },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { confirmDelete = false }) { Text(L.t("Vazgeç", "Cancel")) } },
        )
    }
    val addLabel = L.t("Kitap ekle", "Add a book")
    ExtendedFloatingActionButton(
        onClick = onAddBook,
        icon = { Icon(Icons.Filled.Add, null) },
        text = { Text(L.t("Kitap ekle", "Add a book")) },
        modifier = Modifier
            .align(Alignment.BottomEnd)
            .padding(Bosluk.kenar)
            // Ekran okuyucu düğmeyi tek etiketle okur (V4 erişilebilirlik taraması).
            .clearAndSetSemantics {
                contentDescription = addLabel
                role = Role.Button
                onClick(label = addLabel) { onAddBook(); true }
            },
    )
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun IdentityCard(stats: LibraryStats, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(Bosluk.kenar)) {
            Text(
                L.t("Okur kimliğin · ayrıntılar", "Your reader identity · details"),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
            )
            Spacer(Modifier.height(Bosluk.s))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                Stat(stats.readCount.toString(), L.t("kitap okudun", "books read"))
                Stat(stats.readingDays.toString(), L.t("okuma günü", "reading days"))
                Stat(formatHours(stats.totalMinutes), L.t("kitapla geçen", "with books"))
            }
        }
    }
}

private fun formatHours(minutes: Int): String =
    if (minutes < 60) L.t("$minutes dk", "$minutes min") else L.t("${minutes / 60} sa", "${minutes / 60} h")

@Composable
private fun Stat(value: String, label: String) {
    Column {
        Text(value, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f))
    }
}
