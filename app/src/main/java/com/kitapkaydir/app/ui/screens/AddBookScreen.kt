package com.kitapkaydir.app.ui.screens

import com.kitapkaydir.app.ui.theme.Bosluk

import com.kitapkaydir.app.ui.L
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.kitapkaydir.app.data.Book
import com.kitapkaydir.app.data.Category
import com.kitapkaydir.app.data.categoryEnum
import com.kitapkaydir.app.ui.AppViewModel
import com.kitapkaydir.app.ui.IsbnLookup
import com.kitapkaydir.app.ui.components.BookCover
import com.kitapkaydir.app.ui.components.CoverSize
import com.kitapkaydir.app.ui.foldForSearch
import com.kitapkaydir.app.domain.Search as CatalogSearch
import kotlinx.coroutines.launch

/** Formun başlangıç değerleri (ISBN sorgusundan gelebilir). */
private data class Draft(
    val title: String = "",
    val author: String = "",
    val pages: String = "",
    val year: String = "",
    val isbn: String? = null,
    val coverId: Long? = null,
    val fromOpenLibrary: Boolean = false,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddBookScreen(
    vm: AppViewModel,
    onBack: () -> Unit,
    onOpenBook: (String) -> Unit,
) {
    val library by vm.library.collectAsStateWithLifecycle()
    val online by vm.onlineSearch.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var draft by remember { mutableStateOf<Draft?>(null) }
    var loading by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    val q = query.foldForSearch()
    // V8: yaşa uygun olmayan katalog eserleri aramada da görünmez (kullanıcının kendi kayıtları hariç).
    val age = settings.ageRange
    // Kataloğun tamamında süzme ve sıralama arka planda (yazarken dokunmalar bekletilmez). Yeni sonuç gelene kadar
    // önceki liste görünür; internet araması yalnız bu sorgunun sonucu hazırken karar verir.
    val arama by produceState(KatalogArama(), library, age, query) {
        val lib = library
        val sorgu = query
        val foldQ = q
        value = vm.hesapla {
            val visible = lib.filter { it.status != null || com.kitapkaydir.app.domain.Ages.suitable(it.book, age) }
            val sonuc = if (foldQ.length < 2) {
                // Arama yokken: henüz kütüphanede olmayan, en çok okunan eserler.
                visible.asSequence()
                    .filter { it.status == null }
                    .sortedByDescending { it.book.popularity }
                    .take(30)
                    .toList()
            } else {
                CatalogSearch.rank(visible, sorgu) { it.book }.take(60)
            }
            KatalogArama(foldQ, sonuc, visible.size, hazir = true)
        }
    }
    val results = arama.sonuclar
    val visibleCount = arama.gorunen
    val aramaHazir = arama.hazir && arama.sorgu == q

    // Katalogda az sonuç varsa internette de ara (yazmayı bırakınca).
    LaunchedEffect(q, aramaHazir, results.size >= 8) {
        if (!aramaHazir) return@LaunchedEffect
        if (q.length >= 3 && results.size < 8) vm.searchOnline(query) else vm.searchOnline("")
    }
    val onlineResults = if (online.query.foldForSearch() == q) online.results else emptyList()
    val showOnline = settings.onlineDiscovery && com.kitapkaydir.app.domain.Ages.canSearchOnline(age) && q.length >= 3 && aramaHazir && results.size < 8

    fun handleLookup(result: IsbnLookup) {
        loading = false
        when (result) {
            is IsbnLookup.InCatalog -> onOpenBook(result.bookId)
            is IsbnLookup.Found -> draft = Draft(
                title = result.result.title,
                author = result.result.author.orEmpty(),
                pages = result.result.pages?.toString().orEmpty(),
                year = result.result.year?.toString().orEmpty(),
                isbn = result.isbn,
                coverId = result.result.coverId,
                fromOpenLibrary = true,
            )
            is IsbnLookup.NotFound -> {
                draft = Draft(isbn = result.isbn)
                scope.launch { snackbar.showSnackbar(L.t("Bu ISBN için kayıt bulamadık; bilgileri sen girebilirsin.", "No record found for this ISBN; you can enter the details yourself.")) }
            }
            IsbnLookup.Invalid -> scope.launch { snackbar.showSnackbar(L.t("Geçerli bir ISBN okunamadı.", "Couldn't read a valid ISBN.")) }
            is IsbnLookup.Failed -> {
                draft = Draft(isbn = result.isbn)
                scope.launch { snackbar.showSnackbar(L.t("İnternete ulaşılamadı; bilgileri sen girebilirsin.", "No internet connection; you can enter the details yourself.")) }
            }
        }
    }

    fun scan() {
        val options = GmsBarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_EAN_13, Barcode.FORMAT_EAN_8)
            .build()
        GmsBarcodeScanning.getClient(context, options).startScan()
            .addOnSuccessListener { barcode ->
                val raw = barcode.rawValue.orEmpty()
                loading = true
                vm.lookupIsbn(raw, ::handleLookup)
            }
            .addOnFailureListener {
                scope.launch { snackbar.showSnackbar(L.t("Barkod okuyucu açılamadı. Kitabı elle ekleyebilirsin.", "Couldn't open the barcode scanner. You can add the book manually.")) }
            }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(L.t("Kitap ekle", "Add a book")) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, L.t("Geri", "Back")) } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Bosluk.kenar),
                singleLine = true,
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                placeholder = { Text(L.t("Kitap adı, yazar ya da ISBN", "Title, author or ISBN")) },
                shape = MaterialTheme.shapes.medium,
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Bosluk.kenar, vertical = Bosluk.m),
                horizontalArrangement = Arrangement.spacedBy(Bosluk.s),
            ) {
                OutlinedButton(onClick = ::scan, modifier = Modifier.weight(1f), enabled = !loading) {
                    Icon(Icons.Filled.QrCodeScanner, null)
                    Spacer(Modifier.width(Bosluk.s))
                    Text(L.t("Barkod okut", "Scan barcode"))
                }
                OutlinedButton(onClick = { draft = Draft(title = query.trim()) }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.EditNote, null)
                    Spacer(Modifier.width(Bosluk.s))
                    Text(L.t("Elle ekle", "Add manually"))
                }
            }
            if (loading) {
                Box(Modifier.fillMaxWidth().padding(Bosluk.xl), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }

            when {
                q.length >= 2 && aramaHazir && results.isEmpty() && !showOnline ->
                    Hint(L.t("Katalogda bulamadık. Barkodunu okutabilir ya da elle ekleyebilirsin.", "Not in the catalog. You can scan its barcode or add it manually."))
                else -> LazyColumn(contentPadding = PaddingValues(bottom = Bosluk.xl)) {
                    if (q.length < 2) {
                        item {
                            Hint(L.t("Katalogda $visibleCount kitap var. Adını, yazarını ya da ISBN'ini yazarak ara.", "The catalog has $visibleCount books. Search by title, author or ISBN."))
                            Text(
                                L.t("Sık okunanlar", "Widely read"),
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.padding(start = Bosluk.kenar, top = Bosluk.s, bottom = Bosluk.xs),
                            )
                        }
                    }
                    items(results, key = { it.book.id }) { item ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { onOpenBook(item.book.id) }
                                .padding(horizontal = Bosluk.kenar, vertical = Bosluk.s),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            BookCover(item.book, Modifier.width(48.dp), size = CoverSize.Small, elevation = 2.dp)
                            Spacer(Modifier.width(Bosluk.m))
                            Column(Modifier.weight(1f)) {
                                Text(item.book.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(item.book.author, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                Text(
                                    listOfNotNull(item.book.categoryEnum.label, item.book.year?.toString(), item.status?.label).joinToString(" · "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary,
                                )
                            }
                        }
                        HorizontalDivider(Modifier.padding(start = 82.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    }
                    if (showOnline) {
                        item {
                            Text(
                                L.t("İnternette bulunanlar", "Found online"),
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.padding(start = Bosluk.kenar, top = Bosluk.l, bottom = Bosluk.xs),
                            )
                            when {
                                online.loading -> Box(Modifier.fillMaxWidth().padding(Bosluk.l), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(Modifier.width(28.dp))
                                }
                                online.error -> Hint(L.t("İnternete ulaşılamadı. Barkodla ya da elle ekleyebilirsin.", "Couldn't reach the internet. You can scan or add it manually."))
                                onlineResults.isEmpty() && online.query.isNotEmpty() ->
                                    Hint(L.t("İnternette de bulamadık. Barkodunu okutabilir ya da elle ekleyebilirsin.", "Not found online either. You can scan its barcode or add it manually."))
                            }
                        }
                        items(onlineResults, key = { "online-" + it.id }) { book ->
                            OnlineRow(book) {
                                vm.saveOnlineBook(book) { id -> onOpenBook(id) }
                            }
                            HorizontalDivider(Modifier.padding(start = 82.dp), color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
            }
        }
    }

    draft?.let { d ->
        BookFormDialog(
            draft = d,
            onDismiss = { draft = null },
            onSave = { title, author, category, pages, year ->
                vm.addUserBook(title, author, category, pages, year, d.isbn, d.coverId) { id ->
                    draft = null
                    onOpenBook(id)
                }
            },
        )
    }
}

@Composable
private fun Hint(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = Bosluk.kenar, vertical = Bosluk.s),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BookFormDialog(
    draft: Draft,
    onDismiss: () -> Unit,
    onSave: (title: String, author: String, category: Category, pages: Int?, year: Int?) -> Unit,
) {
    var title by remember(draft) { mutableStateOf(draft.title) }
    var author by remember(draft) { mutableStateOf(draft.author) }
    var pages by remember(draft) { mutableStateOf(draft.pages) }
    var year by remember(draft) { mutableStateOf(draft.year) }
    var category by remember(draft) { mutableStateOf<Category?>(null) }
    val valid = title.isNotBlank() && author.isNotBlank() && category != null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (draft.fromOpenLibrary) L.t("Bu kitap mı?", "Is this the book?") else L.t("Kitabı ekle", "Add the book")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (draft.fromOpenLibrary) {
                    Text(
                        L.t("Open Library'de bulundu. Bilgileri kontrol et; gerekirse düzelt.", "Found on Open Library. Check the details and fix them if needed."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(Bosluk.s))
                }
                draft.isbn?.let {
                    Text("ISBN $it", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
                    Spacer(Modifier.height(Bosluk.s))
                }
                OutlinedTextField(title, { title = it }, label = { Text(L.t("Kitap adı", "Title")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(Bosluk.s))
                OutlinedTextField(author, { author = it }, label = { Text(L.t("Yazar", "Author")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(Bosluk.s))
                Row(horizontalArrangement = Arrangement.spacedBy(Bosluk.s)) {
                    OutlinedTextField(
                        pages, { pages = it.filter(Char::isDigit).take(5) },
                        label = { Text(L.t("Sayfa", "Pages")) }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        year, { year = it.filter(Char::isDigit).take(4) },
                        label = { Text(L.t("Yıl", "Year")) }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(Bosluk.m))
                Text(L.t("Kategori", "Category"), style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(Bosluk.s))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Bosluk.s)) {
                    Category.entries.forEach { c ->
                        FilterChip(selected = category == c, onClick = { category = c }, label = { Text(c.label) })
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = valid,
                onClick = { onSave(title, author, category!!, pages.toIntOrNull(), year.toIntOrNull()) },
            ) { Text(L.t("Ekle", "Add")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(L.t("Vazgeç", "Cancel")) } },
    )
}

@Composable
private fun OnlineRow(book: Book, onAdd: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onAdd)
            .padding(horizontal = Bosluk.kenar, vertical = Bosluk.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BookCover(book, Modifier.width(48.dp), size = CoverSize.Small, elevation = 2.dp)
        Spacer(Modifier.width(Bosluk.m))
        Column(Modifier.weight(1f)) {
            Text(book.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(book.author, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Text(
                listOfNotNull(book.year?.toString(), book.pages?.let { L.t("$it sayfa", "$it pages") }).joinToString(" · "),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary,
            )
        }
        TextButton(onClick = onAdd) { Text(L.t("Ekle", "Add")) }
    }
}

/** Katalog aramasının arka planda hesaplanan sonucu: hangi sorgu için olduğu, sonuçlar ve görünen eser sayısı. */
private data class KatalogArama(
    val sorgu: String = "",
    val sonuclar: List<com.kitapkaydir.app.data.BookWithStatus> = emptyList(),
    val gorunen: Int = 0,
    val hazir: Boolean = false,
)
