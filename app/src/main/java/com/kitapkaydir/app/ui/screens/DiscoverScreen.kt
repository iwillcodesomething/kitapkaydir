package com.kitapkaydir.app.ui.screens

import com.kitapkaydir.app.ui.theme.Bosluk

import com.kitapkaydir.app.ui.L
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.runtime.remember
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.LocalCafe
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kitapkaydir.app.data.Category
import com.kitapkaydir.app.data.ReadingStatus
import com.kitapkaydir.app.data.SwipeMode
import com.kitapkaydir.app.ui.AppViewModel
import com.kitapkaydir.app.ui.components.EmptyState
import com.kitapkaydir.app.ui.components.SwipeDeck

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiscoverScreen(
    vm: AppViewModel,
    onOpenBook: (String) -> Unit,
    onGoRead: () -> Unit,
) {
    val state by vm.discover.collectAsStateWithLifecycle()
    val undoDepth by vm.undoDepth.collectAsStateWithLifecycle()
    val restored by vm.restored.collectAsStateWithLifecycle()
    val recs by vm.recommendations.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val online by vm.online.collectAsStateWithLifecycle()

    // Deste azaldığında internetten yeni kitap getir (yalnızca Yeni kitaplar modunda).
    // Keşfet her açıldığında (en çok 6 saatte bir) internetten profile göre yeni kitaplar getirilir.
    LaunchedEffect(state.loaded) { if (state.loaded) vm.refreshOnline() }

    LaunchedEffect(state.loaded, state.deck.size, state.category, state.mode, settings.onlineDiscovery, online.loading) {
        if (state.loaded && state.mode == SwipeMode.DISCOVER && settings.onlineDiscovery && state.deck.size < 8 &&
            !online.loading && !online.error && vm.hasMoreOnline(state.category)
        ) {
            vm.fetchMore()
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = Bosluk.kenar, end = Bosluk.s, top = Bosluk.xl),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(L.t("Keşfet", "Discover"), style = MaterialTheme.typography.displaySmall, modifier = Modifier.weight(1f))
            com.kitapkaydir.app.ui.components.UndoButton(undoDepth, onUndo = vm::undo)
        }

        SingleChoiceSegmentedButtonRow(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = Bosluk.kenar, vertical = Bosluk.m),
        ) {
            SegmentedButton(
                selected = state.mode == SwipeMode.DISCOVER,
                onClick = { vm.setMode(SwipeMode.DISCOVER) },
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
            ) { Text(L.t("Yeni kitaplar", "New books")) }
            SegmentedButton(
                selected = state.mode == SwipeMode.ARCHIVE,
                onClick = { vm.setMode(SwipeMode.ARCHIVE) },
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
            ) { Text(L.t("Okuduklarımı ekle", "Add books I've read")) }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = Bosluk.kenar),
            horizontalArrangement = Arrangement.spacedBy(Bosluk.s),
        ) {
            item {
                FilterChip(selected = state.category == null, onClick = { vm.setCategory(null) }, label = { Text(L.t("Tümü", "All")) })
            }
            items(Category.entries) { c ->
                FilterChip(
                    selected = state.category == c,
                    onClick = { vm.setCategory(if (state.category == c) null else c) },
                    label = { Text(c.label) },
                )
            }
        }

        val archiveBusy by vm.archiveBusy.collectAsStateWithLifecycle()
        val archiveOverride by vm.archiveOverride.collectAsStateWithLifecycle()
        val archiveGrid by vm.archiveGrid.collectAsStateWithLifecycle()
        val gridSelected by vm.gridSelected.collectAsStateWithLifecycle()
        val gridHidden by vm.gridHidden.collectAsStateWithLifecycle()
        val related by vm.related.collectAsStateWithLifecycle()
        if (!archiveBusy) related?.let { r ->
            com.kitapkaydir.app.ui.components.RelatedPrompt(
                title = r.title,
                books = r.books,
                selected = r.selected,
                onToggle = vm::toggleRelated,
                onAll = vm::relatedAll,
                onDone = vm::relatedDone,
            )
        }
        if (state.mode == SwipeMode.ARCHIVE) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = Bosluk.kenar, vertical = Bosluk.xs)) {
                SegmentedButton(
                    selected = archiveGrid,
                    onClick = { vm.setArchiveGrid(true) },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                ) { Text(L.t("6'lı hızlı tarama", "Quick scan (6)")) }
                SegmentedButton(
                    selected = !archiveGrid,
                    onClick = { vm.setArchiveGrid(false) },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                ) { Text(L.t("Kart kart", "One by one")) }
            }
        }

        Text(
            text = if (state.mode == SwipeMode.DISCOVER) {
                L.t("Sağa okudum · Sola ilgimi çekmedi · Yukarı okumak istiyorum · Aşağı emin değilim", "Right: read · Left: not for me · Up: want to read · Down: not sure")
            } else if (archiveGrid) {
                L.t("Okuduklarına dokun, sonra \"sonraki 6\". Her ekrandan sonra sıradakiler sana göre seçilir.", "Tap the ones you've read, then \"next 6\". Each screen picks the next ones for you.")
            } else {
                L.t("Daha önce okuduklarını hızlıca ekle: sağa okudum, sola okumadım.", "Quickly add books you've read: right if you read it, left if not.")
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = Bosluk.kenar, vertical = Bosluk.s),
        )

        if (online.loading) {
            LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = Bosluk.kenar).height(2.dp))
        }
        if (state.mode == SwipeMode.DISCOVER && online.freshThisSession > 0) {
            Text(
                L.t(
                    "İnternetten zevkine göre ${online.freshThisSession} yeni kitap eklendi",
                    "${online.freshThisSession} new books added from the internet for your taste",
                ),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.fillMaxWidth().padding(horizontal = Bosluk.kenar, vertical = Bosluk.xxs),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }

        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(bottom = Bosluk.m),
        ) {
            when {
                !state.loaded -> Unit
                state.onBreak -> BreakCard(
                    wantCount = recs.wantList.size,
                    onRead = onGoRead,
                    onMore = { vm.moreCards() },
                )
                state.deck.isEmpty() && state.mode == SwipeMode.DISCOVER && settings.onlineDiscovery &&
                    (online.loading || online.error || vm.hasMoreOnline(state.category)) -> EmptyState(
                    icon = Icons.Filled.CloudDownload,
                    title = if (online.error) L.t("Yeni kitaplara ulaşılamadı", "Couldn't reach new books") else L.t("Yeni kitaplar getiriliyor", "Fetching new books"),
                    body = if (online.error) {
                        L.t("İnternet bağlantını kontrol edip yeniden deneyebilirsin.", "Check your connection and try again.")
                    } else {
                        L.t("Bu rafa birkaç saniye içinde yeni kitaplar eklenecek.", "New books will land on this shelf in a few seconds.")
                    },
                    modifier = Modifier.align(Alignment.Center),
                    action = if (online.error) {
                        { OutlinedButton(onClick = { vm.fetchMore() }) { Text(L.t("Yeniden dene", "Try again")) } }
                    } else null,
                )
                state.deck.isEmpty() && (state.mode != SwipeMode.ARCHIVE || archiveOverride.isNullOrEmpty()) -> EmptyState(
                    icon = Icons.Filled.DoneAll,
                    title = L.t("Bu raftaki tüm kitaplara baktın", "You've seen every book on this shelf"),
                    body = L.t("Başka bir kategori seçebilir ya da okuma listendeki bir kitaba başlayabilirsin.", "Pick another category or start a book from your reading list."),
                    modifier = Modifier.align(Alignment.Center),
                    action = { OutlinedButton(onClick = { vm.setCategory(null) }) { Text(L.t("Tüm kategoriler", "All categories")) } },
                )
                state.mode == SwipeMode.ARCHIVE && archiveBusy -> {
                    Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                        androidx.compose.material3.CircularProgressIndicator()
                        Text(L.t("Kitaplar kaydediliyor…", "Saving books…"))
                    }
                }
                state.mode == SwipeMode.ARCHIVE && archiveGrid -> {
                    val page = vm.archivePage(state.deck, gridHidden, archiveOverride)
                    val progress by vm.scanProgress.collectAsStateWithLifecycle()
                    Column(Modifier.fillMaxSize()) {
                        progress.coveragePercent?.let { pct ->
                            Text(
                                L.t("${progress.found} kitap · okuduklarının ≈ %$pct'i bulundu", "${progress.found} books · ≈ $pct% of your reads found"),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = Bosluk.kenar).testTag("coverage"),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            )
                        }
                        if (progress.suggestStop) {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = Bosluk.l, vertical = Bosluk.xs)
                                    .background(MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.shapes.medium)
                                    .padding(horizontal = Bosluk.m, vertical = Bosluk.xs)
                                    .testTag("stop-card"),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    L.t("Okuduklarının büyük kısmını bulduk gibi — istersen Keşfet'e geç.", "Looks like we found most of your reads — switch to Discover if you like."),
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f),
                                )
                                androidx.compose.material3.TextButton(onClick = { vm.setMode(SwipeMode.DISCOVER) }) { Text(L.t("Keşfet", "Discover")) }
                                androidx.compose.material3.TextButton(onClick = { vm.dismissStopSuggestion() }, modifier = Modifier.testTag("stop-dismiss")) { Text(L.t("Devam", "Keep going")) }
                            }
                        }
                        Box(Modifier.weight(1f).fillMaxWidth()) {
                            com.kitapkaydir.app.ui.components.ArchiveGrid(
                                page = page,
                                selected = gridSelected,
                                onToggle = vm::toggleGrid,
                                onNext = { vm.submitArchivePage(page) },
                            )
                        }
                    }
                }
                else -> SwipeDeck(
                    books = remember(state.deck, restored) { vm.withRestored(state.deck) },
                    allowVertical = state.mode == SwipeMode.DISCOVER,
                    onSwiped = { book, dir ->
                        val status = when {
                            state.mode == SwipeMode.ARCHIVE && dir.status != ReadingStatus.READ -> ReadingStatus.NOT_READ
                            // Keşfet'te sola: okunmadı ve ilgi çekmedi (profile hafif olumsuz sinyal).
                            state.mode == SwipeMode.DISCOVER && dir == com.kitapkaydir.app.ui.components.SwipeDirection.LEFT -> ReadingStatus.NOT_INTERESTED
                            else -> dir.status
                        }
                        vm.swipe(book, status)
                    },
                    onOpen = { onOpenBook(it.id) },
                    modifier = Modifier.fillMaxSize(),
                    reduceMotion = settings.reduceMotion,
                    reasons = state.reasons,
                )
            }
        }

        val rateCandidate by vm.rateCandidate.collectAsStateWithLifecycle()
        com.kitapkaydir.app.ui.components.QuickRateBar(rateCandidate, onRate = vm::quickRate)

        if (state.mode == SwipeMode.DISCOVER && !state.onBreak && state.deck.isNotEmpty() && state.seenToday > 0 && rateCandidate == null) {
            Text(
                L.t("Bugün ${state.seenToday} kitaba baktın", "You looked at ${state.seenToday} books today"),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(bottom = Bosluk.s),
            )
        }
    }
}

@Composable
private fun BreakCard(wantCount: Int, onRead: () -> Unit, onMore: () -> Unit) {
    EmptyState(
        icon = Icons.Filled.LocalCafe,
        title = L.t("Bugün güzel bir keşif yaptın", "Nice discovering today"),
        body = if (wantCount > 0) {
            L.t("Okuma listende $wantCount kitap seni bekliyor. Birkaç sayfa okumaya ne dersin?", "$wantCount books are waiting on your reading list. How about reading a few pages?")
        } else {
            L.t("Şimdi birkaç sayfa okumaya ne dersin? Keşfe yarın devam edebilirsin.", "How about reading a few pages now? You can keep discovering tomorrow.")
        },
        modifier = Modifier.fillMaxSize().padding(top = Bosluk.xl),
        action = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Button(onClick = onRead, modifier = Modifier.height(52.dp)) { Text(L.t("Okumaya başla", "Start reading")) }
                Spacer(Modifier.height(Bosluk.s))
                OutlinedButton(onClick = onMore) { Text(L.t("Biraz daha keşfet", "Discover a bit more")) }
            }
        },
    )
}
