package com.kitapkaydir.app.ui.screens

import com.kitapkaydir.app.ui.theme.Bosluk

import com.kitapkaydir.app.ui.L
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.clickable
import com.kitapkaydir.app.data.themeIds
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kitapkaydir.app.data.ReadingStatus
import com.kitapkaydir.app.data.SOURCE_CATALOG
import com.kitapkaydir.app.data.SOURCE_USER
import com.kitapkaydir.app.data.categoryEnum
import com.kitapkaydir.app.ui.AppViewModel
import com.kitapkaydir.app.ui.components.BookCover
import com.kitapkaydir.app.ui.components.CoverSize
import com.kitapkaydir.app.ui.components.MetaChip
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val statusOptions = listOf(
    ReadingStatus.READ,
    ReadingStatus.READING,
    ReadingStatus.WANT,
    ReadingStatus.UNSURE,
    ReadingStatus.NOT_READ,
)

private val dropReasons get() = listOf(L.t("Sıkıcı geldi", "It bored me"), L.t("Fazla zor", "Too hard"), L.t("Çok uzun", "Too long"), L.t("Ruh halime uymadı", "Didn't fit my mood"))

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BookDetailScreen(
    vm: AppViewModel,
    bookId: String,
    onBack: () -> Unit,
    onStartSession: (String) -> Unit,
    onOpenBook: (String) -> Unit = {},
) {
    val similarFlow = remember(bookId) { vm.similarTo(bookId) }
    val similar by similarFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val itemFlow = remember(bookId) { vm.book(bookId) }
    val item by itemFlow.collectAsStateWithLifecycle()
    val sessionsFlow = remember(bookId) { vm.sessionsFor(bookId) }
    val sessions by sessionsFlow.collectAsStateWithLifecycle()
    var dropDialog by remember { mutableStateOf(false) }
    var nedenDialog by remember { mutableStateOf(false) }
    var note by remember(bookId) { mutableStateOf("") }
    var noteLoaded by remember(bookId) { mutableStateOf(false) }

    LaunchedEffect(item?.user?.note) {
        if (!noteLoaded && item != null) {
            note = item?.user?.note.orEmpty()
            noteLoaded = true
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, L.t("Geri", "Back")) }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        val current = item ?: return@Scaffold
        val book = current.book
        val status = current.status

        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Bosluk.xl)
                .padding(bottom = Bosluk.xxl),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BookCover(book, Modifier.height(260.dp), size = CoverSize.Large, elevation = 14.dp)
            Spacer(Modifier.height(Bosluk.kenar))
            Text(book.title, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
            Text(book.author, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(Bosluk.m))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Bosluk.s, Alignment.CenterHorizontally)) {
                MetaChip(book.categoryEnum.label)
                book.year?.let { MetaChip(L.t("İlk yayın $it", "First published $it")) }
                book.series?.let { s -> MetaChip(if (book.seriesIndex != null) "$s #${book.seriesIndex}" else s) }
                book.pages?.let { MetaChip(L.t("$it sayfa", "$it pages")) }
                if (book.easyEntry) MetaChip(L.t("Kolay başlangıç", "Easy start"), highlight = true)
                if (book.isSample) MetaChip(L.t("Örnek katalog", "Sample catalog"))
            }
            // Okur profilinin kullandığı temalar: önerilerin neden geldiği görünür olsun.
            val themes = book.themeIds
            if (themes.isNotEmpty()) {
                Spacer(Modifier.height(Bosluk.s))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Bosluk.s, Alignment.CenterHorizontally)) {
                    themes.forEach { MetaChip("# " + com.kitapkaydir.app.domain.Themes.label(it)) }
                }
            }
            book.description?.let {
                Spacer(Modifier.height(Bosluk.m))
                Text(
                    it,
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(Modifier.height(Bosluk.xl))
            Button(
                onClick = {
                    if (status != ReadingStatus.READING) vm.setStatus(book.id, ReadingStatus.READING)
                    onStartSession(book.id)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
            ) {
                Icon(Icons.Filled.PlayArrow, null)
                Spacer(Modifier.size(6.dp))
                Text(if (status == ReadingStatus.READING) L.t("Okumaya devam et", "Continue reading") else L.t("Bu kitabı okumaya başla", "Start reading this book"))
            }

            Spacer(Modifier.height(Bosluk.xl))
            SectionLabel(L.t("Durum", "Status"))
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Bosluk.s),
            ) {
                statusOptions.forEach { s ->
                    FilterChip(
                        selected = status == s,
                        onClick = { if (status == s) vm.clearStatus(book.id) else vm.setStatus(book.id, s) },
                        label = { Text(s.label) },
                    )
                }
            }
            if (status == ReadingStatus.READING) {
                TextButton(onClick = { dropDialog = true }, modifier = Modifier.align(Alignment.Start)) {
                    Text(L.t("Bu kitap bana göre değil", "This book isn't for me"))
                }
            } else if (status == null || status == ReadingStatus.WANT || status == ReadingStatus.UNSURE || status == ReadingStatus.NOT_READ) {
                // V9.2/V9.3: başlanmamış kitapta "bana göre değil" nedenini sorar ve önerileri ona göre değiştirir.
                TextButton(onClick = { nedenDialog = true }, modifier = Modifier.align(Alignment.Start)) {
                    Text(L.t("Bu kitap bana göre değil", "This book isn't for me"))
                }
            }
            if (status == ReadingStatus.NOT_INTERESTED) {
                val neden = com.kitapkaydir.app.domain.ZevkGeriBildirimi.coz(current.user?.dropReason)?.first
                val metin = when (neden) {
                    com.kitapkaydir.app.domain.ZevkGeriBildirimi.Neden.YAZAR -> L.t("Bu yazarın kitaplarını artık önermiyoruz.", "We no longer suggest this author's books.")
                    com.kitapkaydir.app.domain.ZevkGeriBildirimi.Neden.TUR -> L.t("Bu türü önerilerde geri plana aldık.", "We moved this genre back in your suggestions.")
                    com.kitapkaydir.app.domain.ZevkGeriBildirimi.Neden.KONU -> L.t("Bu konuyu önerilerde geri plana aldık.", "We moved this subject back in your suggestions.")
                    else -> L.t("Bu kitabı önerilerden çıkardık.", "We removed this book from your suggestions.")
                }
                Text(
                    metin + L.t(" Fikrin değişirse yukarıdan başka bir durum seç.", " If you change your mind, pick another status above."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(top = Bosluk.s),
                )
            }
            if (status == ReadingStatus.DROPPED) {
                Text(
                    L.t("Bıraktın", "You dropped it") + (current.user?.dropReason?.let { ": $it" } ?: "") +
                        L.t(". Bırakmak başarısızlık değil; sana uygun kitabı bulmanın bir parçası.", ". Dropping a book isn't failure; it's part of finding the right one for you."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(top = Bosluk.s),
                )
            }

            if (status == ReadingStatus.READ) {
                Spacer(Modifier.height(Bosluk.kenar))
                SectionLabel(L.t("Puanın", "Your rating"))
                Row(Modifier.fillMaxWidth()) {
                    (1..5).forEach { r ->
                        val rating = current.user?.rating ?: 0
                        IconButton(onClick = { vm.setRating(book.id, if (rating == r) null else r) }) {
                            Icon(
                                if (r <= rating) Icons.Filled.Star else Icons.Filled.StarBorder,
                                contentDescription = L.t("$r yıldız", "$r stars"),
                                tint = MaterialTheme.colorScheme.secondary,
                            )
                        }
                    }
                }
            }

            if (status != null) {
                Spacer(Modifier.height(Bosluk.kenar))
                SectionLabel(L.t("Notun", "Your note"))
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                    placeholder = { Text(L.t("Bu kitapla ilgili aklında kalan…", "What stayed with you from this book…")) },
                    shape = MaterialTheme.shapes.medium,
                )
                if (note != current.user?.note.orEmpty()) {
                    TextButton(onClick = { vm.setNote(book.id, note) }, modifier = Modifier.align(Alignment.End)) {
                        Text(L.t("Notu kaydet", "Save note"))
                    }
                }
            }

            // V6: raflar, alıntılar, okuma tarihleri.
            if (status != null) PersonalLibrarySections(vm, book, status)

            val notes = sessions.filter { it.note != null }
            if (notes.isNotEmpty()) {
                Spacer(Modifier.height(Bosluk.kenar))
                SectionLabel(L.t("Kaldığın yerler", "Where you left off"))
                val fmt = DateTimeFormatter.ofPattern("d MMMM", L.locale)
                notes.take(10).forEach { s ->
                    Column(Modifier.fillMaxWidth().padding(vertical = Bosluk.s)) {
                        Text(
                            Instant.ofEpochMilli(s.startedAt).atZone(ZoneId.systemDefault()).toLocalDate().format(fmt) +
                                (s.endPage?.let { L.t(" · sayfa $it", " · page $it") } ?: ""),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                        Text("“${s.note}”", style = MaterialTheme.typography.bodyMedium, fontStyle = FontStyle.Italic)
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }

            if (similar.isNotEmpty()) {
                Spacer(Modifier.height(Bosluk.xl))
                SectionLabel(L.t("Buna benzer kitaplar", "Books like this"))
                androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(Bosluk.m)) {
                    items(similar.size) { i ->
                        val r = similar[i]
                        com.kitapkaydir.app.ui.components.BookTile(
                            r.book,
                            Modifier.width(120.dp).clickable { onOpenBook(r.book.id) },
                            caption = r.reason,
                        )
                    }
                }
            }

            Spacer(Modifier.height(Bosluk.xl))
            Text(
                when (book.source) {
                    SOURCE_CATALOG -> L.t("Kaynak: Wikidata (CC0) ve Open Library / Internet Archive", "Source: Wikidata (CC0) and Open Library / Internet Archive") +
                        (book.isbns?.let { "\nISBN: ${it.split(',').first()}" } ?: "")
                    SOURCE_USER -> L.t("Bu kitabı sen ekledin; yalnızca senin kütüphanende görünür.", "You added this book; it's visible only in your library.")
                    com.kitapkaydir.app.data.SOURCE_ONLINE -> L.t("Kaynak: Open Library / Internet Archive", "Source: Open Library / Internet Archive") +
                        (book.isbns?.let { "\nISBN: ${it.split(',').first()}" } ?: "")
                    else -> L.t("Örnek katalog kaydı.", "Sample catalog entry.")
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    val nedenKitap = item?.book
    if (nedenDialog && nedenKitap != null) {
        com.kitapkaydir.app.ui.components.BanaGoreDegilDialog(
            book = nedenKitap,
            onPick = { neden, tema -> vm.banaGoreDegil(nedenKitap.id, neden, tema); nedenDialog = false },
            onDismiss = { nedenDialog = false },
        )
    }

    if (dropDialog) {
        AlertDialog(
            onDismissRequest = { dropDialog = false },
            title = { Text(L.t("Sorun değil", "That's okay")) },
            text = {
                Column {
                    Text(L.t("Her kitap herkese göre değil. Nedenini seçersen sana daha uygun kitaplar öneririz.", "Not every book is for everyone. Tell us why and we'll suggest better ones."))
                    Spacer(Modifier.height(Bosluk.m))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(Bosluk.s)) {
                        dropReasons.forEach { r ->
                            FilterChip(
                                selected = false,
                                onClick = {
                                    vm.drop(bookId, r)
                                    dropDialog = false
                                },
                                label = { Text(r) },
                            )
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { dropDialog = false }) { Text(L.t("Vazgeç", "Cancel")) } },
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = Bosluk.s),
    )
}
