package com.kitapkaydir.app.ui.screens

import com.kitapkaydir.app.ui.theme.Bosluk

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kitapkaydir.app.data.Book
import com.kitapkaydir.app.data.ReadingPeriod
import com.kitapkaydir.app.data.ReadingStatus
import com.kitapkaydir.app.share.QuoteImage
import com.kitapkaydir.app.ui.AppViewModel
import com.kitapkaydir.app.ui.L
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * V6 kişisel kütüphane bölümleri (kitap ayrıntısında): raflar, alıntılar, okuma tarihleri ve yeniden okuma.
 * Hepsi cihazda tutulur ve yedeğe girer.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PersonalLibrarySections(vm: AppViewModel, book: Book, status: ReadingStatus?) {
    val shelves by vm.shelves.collectAsStateWithLifecycle()
    val membership by vm.shelfMembership.collectAsStateWithLifecycle()
    val quotesFlow = remember(book.id) { vm.quotesFor(book.id) }
    val quotes by quotesFlow.collectAsStateWithLifecycle()
    val periodsFlow = remember(book.id) { vm.periodsFor(book.id) }
    val periods by periodsFlow.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val child = com.kitapkaydir.app.domain.Ages.isChild(vm.settings.collectAsStateWithLifecycle().value.ageRange)
    var newShelf by remember { mutableStateOf(false) }
    var newQuote by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<ReadingPeriod?>(null) }

    // Raflar
    Spacer(Modifier.height(Bosluk.kenar))
    V6Label(L.t("Raflarım", "My shelves"))
    val mine = membership[book.id].orEmpty()
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Bosluk.s)) {
        shelves.forEach { sh ->
            val on = sh.id in mine
            FilterChip(
                selected = on,
                onClick = { vm.setOnShelf(book.id, sh.id, !on) },
                label = { Text(sh.name) },
            )
        }
        AssistChip(
            onClick = { newShelf = true },
            label = { Text(L.t("Yeni raf", "New shelf")) },
            leadingIcon = { Icon(Icons.Filled.Add, null) },
        )
    }

    // Alıntılar
    Spacer(Modifier.height(Bosluk.kenar))
    V6Label(L.t("Alıntılar", "Quotes"))
    quotes.forEach { q ->
        Row(Modifier.fillMaxWidth().padding(vertical = Bosluk.xs), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("“${q.text}”", style = MaterialTheme.typography.bodyMedium, fontStyle = FontStyle.Italic)
                q.page?.let {
                    Text(L.t("sayfa $it", "page $it"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
                }
            }
            if (child) {
                // V8: 13 yaş altında paylaşım sayfası yerine galeriye kaydetme.
                IconButton(onClick = { saveToGallery(context, QuoteImage.render(q.text, q.page, book.title, book.author), "alinti") }) {
                    Icon(Icons.Filled.Download, L.t("Alıntıyı galeriye kaydet", "Save quote to gallery"))
                }
            } else {
                IconButton(onClick = {
                    runCatching { context.startActivity(QuoteImage.shareIntent(context, q.text, q.page, book.title, book.author)) }
                }) { Icon(Icons.Filled.Share, L.t("Alıntıyı paylaş", "Share quote")) }
            }
            IconButton(onClick = { vm.deleteQuote(q.id) }) { Icon(Icons.Filled.Delete, L.t("Alıntıyı sil", "Delete quote")) }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
    TextButton(onClick = { newQuote = true }) {
        Icon(Icons.Filled.Add, null)
        Text(L.t("Alıntı ekle", "Add quote"))
    }

    // Okuma tarihleri
    if (periods.isNotEmpty() || status == ReadingStatus.READ || status == ReadingStatus.READING) {
        Spacer(Modifier.height(Bosluk.kenar))
        V6Label(L.t("Okuma tarihleri", "Reading dates"))
        periods.forEachIndexed { i, p ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable(role = Role.Button, onClickLabel = L.t("Tarihleri düzelt", "Edit dates")) { editing = p },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        if (periods.size > 1) L.t("${periods.size - i}. okuma", "Reading ${periods.size - i}") else L.t("Okuma", "Reading"),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                    Text(periodText(p), style = MaterialTheme.typography.bodyMedium)
                }
                IconButton(onClick = { vm.deletePeriod(p.id) }) { Icon(Icons.Filled.Delete, L.t("Bu okuma kaydını sil", "Delete this reading")) }
            }
        }
        if (status == ReadingStatus.READ) {
            OutlinedButton(onClick = { vm.reread(book.id) }, modifier = Modifier.padding(top = Bosluk.s)) {
                Icon(Icons.Filled.Replay, null)
                Text(L.t(" Yeniden okuyorum", " I'm rereading it"))
            }
        }
    }

    if (newShelf) {
        NameDialog(
            title = L.t("Yeni raf", "New shelf"),
            onDismiss = { newShelf = false },
            onSave = { vm.createShelf(it, addBookId = book.id); newShelf = false },
        )
    }
    if (newQuote) {
        QuoteDialog(onDismiss = { newQuote = false }, onSave = { t, p -> vm.addQuote(book.id, t, p); newQuote = false })
    }
    editing?.let { p ->
        PeriodDialog(p, onDismiss = { editing = null }, onSave = { vm.updatePeriod(it); editing = null })
    }
}

private fun day(ms: Long): String =
    Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate().format(DateTimeFormatter.ofPattern("d MMMM yyyy", L.locale))

internal fun periodText(p: ReadingPeriod): String = when {
    p.startedAt != null && p.finishedAt != null -> "${day(p.startedAt)} → ${day(p.finishedAt)}"
    p.startedAt != null -> L.t("${day(p.startedAt)} → devam ediyor", "${day(p.startedAt)} → ongoing")
    p.finishedAt != null -> L.t("Bitirdin: ${day(p.finishedAt)}", "Finished: ${day(p.finishedAt)}")
    else -> L.t("Tarih yok", "No date")
}

@Composable
fun NameDialog(title: String, initial: String = "", onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(40) },
                singleLine = true,
                label = { Text(L.t("Raf adı", "Shelf name")) },
            )
        },
        confirmButton = { TextButton(onClick = { onSave(name) }, enabled = name.isNotBlank()) { Text(L.t("Kaydet", "Save")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(L.t("Vazgeç", "Cancel")) } },
    )
}

@Composable
private fun QuoteDialog(onDismiss: () -> Unit, onSave: (String, Int?) -> Unit) {
    var text by remember { mutableStateOf("") }
    var page by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(L.t("Alıntı ekle", "Add quote")) },
        text = {
            Column {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(2000) },
                    minLines = 3,
                    label = { Text(L.t("Alıntı", "Quote")) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(Bosluk.s))
                OutlinedTextField(
                    value = page,
                    onValueChange = { v -> page = v.filter { it.isDigit() }.take(5) },
                    singleLine = true,
                    label = { Text(L.t("Sayfa (isteğe bağlı)", "Page (optional)")) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(text, page.toIntOrNull()) }, enabled = text.isNotBlank()) { Text(L.t("Kaydet", "Save")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(L.t("Vazgeç", "Cancel")) } },
    )
}

/** DatePicker UTC gece yarısı verir; yerel saatte öğlene çevrilir ki saat dilimi günü kaydırmasın. */
internal fun pickerToLocalMs(utcMidnight: Long): Long =
    Instant.ofEpochMilli(utcMidnight).atZone(ZoneOffset.UTC).toLocalDate().atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

internal fun localMsToPicker(ms: Long): Long =
    Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PeriodDialog(period: ReadingPeriod, onDismiss: () -> Unit, onSave: (ReadingPeriod) -> Unit) {
    var draft by remember { mutableStateOf(period) }
    var picking by remember { mutableStateOf<String?>(null) }
    val invalid = draft.startedAt != null && draft.finishedAt != null && draft.finishedAt!! < draft.startedAt!!
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(L.t("Okuma tarihleri", "Reading dates")) },
        text = {
            Column {
                DateRow(L.t("Başladın", "Started"), draft.startedAt, onPick = { picking = "start" }, onClear = { draft = draft.copy(startedAt = null) })
                DateRow(L.t("Bitirdin", "Finished"), draft.finishedAt, onPick = { picking = "end" }, onClear = { draft = draft.copy(finishedAt = null) })
                if (invalid) {
                    Text(
                        L.t("Bitirme tarihi başlamadan önce olamaz.", "The finish date can't be before the start."),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(draft) }, enabled = !invalid) { Text(L.t("Kaydet", "Save")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(L.t("Vazgeç", "Cancel")) } },
    )
    picking?.let { which ->
        val initial = (if (which == "start") draft.startedAt else draft.finishedAt) ?: System.currentTimeMillis()
        val state = rememberDatePickerState(initialSelectedDateMillis = localMsToPicker(initial))
        DatePickerDialog(
            onDismissRequest = { picking = null },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { utc ->
                        val ms = pickerToLocalMs(utc)
                        draft = if (which == "start") draft.copy(startedAt = ms) else draft.copy(finishedAt = ms)
                    }
                    picking = null
                }) { Text(L.t("Tamam", "OK")) }
            },
            dismissButton = { TextButton(onClick = { picking = null }) { Text(L.t("Vazgeç", "Cancel")) } },
        ) { DatePicker(state = state) }
    }
}

@Composable
private fun DateRow(label: String, value: Long?, onPick: () -> Unit, onClear: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClickLabel = L.t("Tarih seç", "Pick a date"), onClick = onPick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
            Text(value?.let { day(it) } ?: L.t("Seçilmedi", "Not set"), style = MaterialTheme.typography.bodyLarge)
        }
        if (value != null) {
            IconButton(onClick = onClear) { Icon(Icons.Filled.Delete, L.t("$label tarihini temizle", "Clear $label date")) }
        }
    }
}

@Composable
private fun V6Label(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.fillMaxWidth().padding(bottom = Bosluk.s))
}
