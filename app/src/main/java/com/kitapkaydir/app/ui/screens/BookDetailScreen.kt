package com.kitapkaydir.app.ui.screens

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

private val dropReasons = listOf("Sıkıcı geldi", "Fazla zor", "Çok uzun", "Ruh halime uymadı")

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BookDetailScreen(
    vm: AppViewModel,
    bookId: String,
    onBack: () -> Unit,
    onStartSession: (String) -> Unit,
) {
    val itemFlow = remember(bookId) { vm.book(bookId) }
    val item by itemFlow.collectAsStateWithLifecycle()
    val sessionsFlow = remember(bookId) { vm.sessionsFor(bookId) }
    val sessions by sessionsFlow.collectAsStateWithLifecycle()
    var dropDialog by remember { mutableStateOf(false) }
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
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri") }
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
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BookCover(book, Modifier.height(260.dp), size = CoverSize.Large, elevation = 14.dp)
            Spacer(Modifier.height(20.dp))
            Text(book.title, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
            Text(book.author, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
                MetaChip(book.categoryEnum.label)
                book.year?.let { MetaChip("İlk yayın $it") }
                book.series?.let { s -> MetaChip(if (book.seriesIndex != null) "$s #${book.seriesIndex}" else s) }
                book.pages?.let { MetaChip("$it sayfa") }
                if (book.easyEntry) MetaChip("Kolay başlangıç", highlight = true)
                if (book.isSample) MetaChip("Örnek katalog")
            }
            book.description?.let {
                Spacer(Modifier.height(14.dp))
                Text(
                    it,
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(Modifier.height(24.dp))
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
                Text(if (status == ReadingStatus.READING) "Okumaya devam et" else "Bu kitabı okumaya başla")
            }

            Spacer(Modifier.height(24.dp))
            SectionLabel("Durum")
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                statusOptions.forEach { s ->
                    FilterChip(
                        selected = status == s,
                        onClick = { if (status == s) vm.clearStatus(book.id) else vm.setStatus(book.id, s) },
                        label = { Text(s.label) },
                    )
                }
            }
            if (status == ReadingStatus.READING || status == ReadingStatus.WANT) {
                TextButton(onClick = { dropDialog = true }, modifier = Modifier.align(Alignment.Start)) {
                    Text("Bu kitap bana göre değil")
                }
            }
            if (status == ReadingStatus.DROPPED) {
                Text(
                    "Bıraktın" + (current.user?.dropReason?.let { ": $it" } ?: "") +
                        ". Bırakmak başarısızlık değil; sana uygun kitabı bulmanın bir parçası.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
            }

            if (status == ReadingStatus.READ) {
                Spacer(Modifier.height(20.dp))
                SectionLabel("Puanın")
                Row(Modifier.fillMaxWidth()) {
                    (1..5).forEach { r ->
                        val rating = current.user?.rating ?: 0
                        IconButton(onClick = { vm.setRating(book.id, if (rating == r) null else r) }) {
                            Icon(
                                if (r <= rating) Icons.Filled.Star else Icons.Filled.StarBorder,
                                contentDescription = "$r yıldız",
                                tint = MaterialTheme.colorScheme.secondary,
                            )
                        }
                    }
                }
            }

            if (status != null) {
                Spacer(Modifier.height(20.dp))
                SectionLabel("Notun")
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                    placeholder = { Text("Bu kitapla ilgili aklında kalan…") },
                    shape = MaterialTheme.shapes.medium,
                )
                if (note != current.user?.note.orEmpty()) {
                    TextButton(onClick = { vm.setNote(book.id, note) }, modifier = Modifier.align(Alignment.End)) {
                        Text("Notu kaydet")
                    }
                }
            }

            val notes = sessions.filter { it.note != null }
            if (notes.isNotEmpty()) {
                Spacer(Modifier.height(20.dp))
                SectionLabel("Kaldığın yerler")
                val fmt = DateTimeFormatter.ofPattern("d MMMM", Locale.forLanguageTag("tr"))
                notes.take(10).forEach { s ->
                    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                        Text(
                            Instant.ofEpochMilli(s.startedAt).atZone(ZoneId.systemDefault()).toLocalDate().format(fmt) +
                                (s.endPage?.let { " · sayfa $it" } ?: ""),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                        Text("“${s.note}”", style = MaterialTheme.typography.bodyMedium, fontStyle = FontStyle.Italic)
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }

            Spacer(Modifier.height(28.dp))
            Text(
                when (book.source) {
                    SOURCE_CATALOG -> "Kaynak: Wikidata (CC0) ve Open Library / Internet Archive" +
                        (book.isbns?.let { "\nISBN: ${it.split(',').first()}" } ?: "")
                    SOURCE_USER -> "Bu kitabı sen ekledin; yalnızca senin kütüphanende görünür."
                    else -> "Örnek katalog kaydı."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    if (dropDialog) {
        AlertDialog(
            onDismissRequest = { dropDialog = false },
            title = { Text("Sorun değil") },
            text = {
                Column {
                    Text("Her kitap herkese göre değil. Nedenini seçersen sana daha uygun kitaplar öneririz.")
                    Spacer(Modifier.height(12.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
            confirmButton = { TextButton(onClick = { dropDialog = false }) { Text("Vazgeç") } },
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
            .padding(bottom = 8.dp),
    )
}
