package com.kitapkaydir.app.ui.screens

import com.kitapkaydir.app.ui.theme.Bosluk

import com.kitapkaydir.app.ui.L
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import android.app.NotificationManager
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kitapkaydir.app.ui.AppViewModel
import kotlinx.coroutines.delay

private val SessionBg = Color(0xFF101416)
private val SessionFg = Color(0xFFE9E4DA)
private val SessionMuted = Color(0xFF8C9296)
private val SessionAccent = Color(0xFF8FD3A5)

private val moods get() = listOf(1 to L.t("Zorlandım", "Struggled"), 2 to L.t("İdare eder", "Okay"), 3 to L.t("Keyifliydi", "Enjoyed it"))

/**
 * Okuma oturumu modu (yönerge v2, Bölüm 3.4). Sade, karanlık ve reklamsız; ekran açık kalır.
 */
@Composable
fun SessionScreen(
    vm: AppViewModel,
    bookId: String?,
    onClose: () -> Unit,
) {
    val itemFlow = remember(bookId) { if (bookId != null) vm.book(bookId) else null }
    val item = itemFlow?.collectAsStateWithLifecycle()?.value

    var startedAt by rememberSaveable { mutableLongStateOf(System.currentTimeMillis()) }
    var elapsedMs by rememberSaveable { mutableLongStateOf(0L) }
    var running by rememberSaveable { mutableStateOf(true) }
    var finishing by rememberSaveable { mutableStateOf(false) }
    var saved by rememberSaveable { mutableStateOf(false) }

    val view = LocalView.current
    val context = LocalContext.current
    val settings by vm.settings.collectAsStateWithLifecycle()
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    // Rahatsız Etmeyin: yalnızca kullanıcı ayarlardan açtıysa ve izin verdiyse; oturum bitince eski hale döner.
    DisposableEffect(settings.dndDuringSession) {
        val nm = context.getSystemService(NotificationManager::class.java)
        var previous: Int? = null
        if (settings.dndDuringSession && nm.isNotificationPolicyAccessGranted) {
            previous = nm.currentInterruptionFilter
            nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
        }
        onDispose {
            previous?.let { runCatching { nm.setInterruptionFilter(it) } }
        }
    }

    LaunchedEffect(running, finishing) {
        while (running && !finishing) {
            delay(1_000)
            elapsedMs += 1_000
        }
    }

    BackHandler(enabled = !finishing && !saved) {
        running = false
        finishing = true
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(SessionBg)
            .safeDrawingPadding(),
    ) {
        when {
            saved -> SavedView(vm, bookId, onClose)
            finishing -> FinishView(
                title = item?.book?.title,
                hasBook = item != null,
                totalPages = item?.book?.pages,
                startPage = item?.user?.currentPage,
                minutes = (elapsedMs / 60_000).toInt(),
                onResume = {
                    finishing = false
                    running = true
                },
                onSave = { pages, endPage, note, mood ->
                    vm.saveSession(
                        bookId = bookId,
                        startedAt = startedAt,
                        minutes = (elapsedMs / 60_000).toInt(),
                        pagesRead = pages,
                        endPage = endPage,
                        note = note,
                        mood = mood,
                    )
                    saved = true
                },
                onDiscard = onClose,
            )
            else -> TimerView(
                dndActive = settings.dndDuringSession &&
                    context.getSystemService(NotificationManager::class.java).isNotificationPolicyAccessGranted,
                title = item?.book?.title,
                author = item?.book?.author,
                elapsedMs = elapsedMs,
                running = running,
                onToggle = { running = !running },
                onFinish = {
                    running = false
                    finishing = true
                },
            )
        }
    }
}

private fun format(ms: Long): String {
    val total = ms / 1000
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}

@Composable
private fun TimerView(
    dndActive: Boolean,
    title: String?,
    author: String?,
    elapsedMs: Long,
    running: Boolean,
    onToggle: () -> Unit,
    onFinish: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(Bosluk.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(Bosluk.xl))
        Text(
            title ?: L.t("Okuma zamanı", "Reading time"),
            color = SessionFg,
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
        )
        if (author != null) {
            Text(author, color = SessionMuted, style = MaterialTheme.typography.bodyMedium)
        }
        Spacer(Modifier.weight(1f))
        Text(
            format(elapsedMs),
            color = SessionFg,
            fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.Light,
            fontSize = 76.sp,
        )
        Spacer(Modifier.height(Bosluk.m))
        Text(
            when {
                !running -> L.t("Duraklatıldı", "Paused")
                elapsedMs < 5 * 60_000 -> L.t("5 dakika okursan bugünkü okuma günün tamam.", "Read 5 minutes and today counts as a reading day.")
                else -> L.t("Bugünkü okuma günün tamam. Keyfini çıkar.", "Today's reading day is done. Enjoy.")
            },
            color = if (elapsedMs >= 5 * 60_000) SessionAccent else SessionMuted,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.weight(1f))
        Text(
            if (dndActive) L.t("Bildirimler sessizde. Kitabına dön; bitirdiğinde buradayız.", "Notifications are silenced. Back to your book; we'll be here when you finish.")
            else L.t("Telefonu ters çevir, kitabına dön. Bitirdiğinde buradayız.", "Flip your phone over and return to your book. We'll be here when you finish."),
            color = SessionMuted,
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(Bosluk.xl))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Bosluk.xl)) {
            FilledIconButton(
                onClick = onToggle,
                modifier = Modifier.size(64.dp),
                shape = CircleShape,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = SessionFg.copy(alpha = 0.12f),
                    contentColor = SessionFg,
                ),
            ) {
                Icon(if (running) Icons.Filled.Pause else Icons.Filled.PlayArrow, if (running) L.t("Duraklat", "Pause") else L.t("Devam et", "Resume"))
            }
            Button(
                onClick = onFinish,
                modifier = Modifier.height(56.dp),
                colors = ButtonDefaults.buttonColors(containerColor = SessionAccent, contentColor = SessionBg),
            ) {
                Icon(Icons.Filled.Check, null)
                Spacer(Modifier.size(6.dp))
                Text(L.t("Bitir", "Finish"))
            }
        }
        Spacer(Modifier.height(Bosluk.m))
    }
}

@Composable
private fun FinishView(
    title: String?,
    hasBook: Boolean,
    totalPages: Int?,
    startPage: Int?,
    minutes: Int,
    onResume: () -> Unit,
    onSave: (pages: Int, endPage: Int?, note: String?, mood: Int?) -> Unit,
    onDiscard: () -> Unit,
) {
    var endPage by rememberSaveable { mutableStateOf("") }
    var pages by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    var mood by rememberSaveable { mutableIntStateOf(0) }
    // V3: kitap biliniyorsa sayfa hızlı sayı tekerleğiyle seçilir.
    var wheelPage by rememberSaveable { mutableIntStateOf(startPage ?: 0) }
    val wheelMax = totalPages?.takeIf { it > 0 } ?: ((startPage ?: 0) + 500)

    val endPageInt = if (hasBook) (if (startPage == null && wheelPage == 0) null else wheelPage) else endPage.toIntOrNull()
    val derivedPages = if (startPage != null && endPageInt != null && endPageInt > startPage) endPageInt - startPage else null
    val pagesInt = derivedPages ?: pages.toIntOrNull() ?: 0

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = SessionFg,
        unfocusedTextColor = SessionFg,
        focusedBorderColor = SessionAccent,
        unfocusedBorderColor = SessionMuted,
        focusedLabelColor = SessionAccent,
        unfocusedLabelColor = SessionMuted,
        cursorColor = SessionAccent,
    )

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(Bosluk.xl),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(L.t("Güzel bir oturumdu", "Nice session"), color = SessionFg, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            IconButton(onClick = onDiscard) { Icon(Icons.Filled.Close, L.t("Kaydetmeden çık", "Exit without saving"), tint = SessionMuted) }
        }
        Text(
            (title?.let { "$it · " } ?: "") + L.t("$minutes dakika", "$minutes min"),
            color = SessionMuted,
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(Bosluk.xl))

        if (hasBook) {
            Text(
                if (startPage != null) L.t("Şimdi kaçıncı sayfadasın? (önceki: $startPage)", "Which page are you on now? (before: $startPage)") else L.t("Şimdi kaçıncı sayfadasın?", "Which page are you on now?"),
                color = SessionMuted,
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.height(Bosluk.s))
            PageWheel(range = 0..wheelMax, value = wheelPage, onValue = { wheelPage = it })
        } else {
            OutlinedTextField(
                value = endPage,
                onValueChange = { endPage = it.filter(Char::isDigit).take(5) },
                label = { Text(if (startPage != null) L.t("Şimdi kaçıncı sayfadasın? (önceki: $startPage)", "Which page are you on now? (before: $startPage)") else L.t("Şimdi kaçıncı sayfadasın?", "Which page are you on now?")) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (derivedPages == null) {
            Spacer(Modifier.height(Bosluk.s))
            OutlinedTextField(
                value = pages,
                onValueChange = { pages = it.filter(Char::isDigit).take(4) },
                label = { Text(L.t("Kaç sayfa okudun?", "How many pages did you read?")) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            Spacer(Modifier.height(Bosluk.s))
            Text(L.t("Bu oturumda $derivedPages sayfa okudun.", "You read $derivedPages pages this session."), color = SessionAccent, style = MaterialTheme.typography.bodyMedium)
        }

        Spacer(Modifier.height(Bosluk.l))
        OutlinedTextField(
            value = note,
            onValueChange = { note = it.take(240) },
            label = { Text(L.t("Kaldığın yer: tek cümle yeter", "Where you left off: one sentence is enough")) },
            placeholder = { Text(L.t("Örn. Raif Efendi'nin defterini okumaya başladım", "e.g. Started reading Raif Efendi's notebook"), color = SessionMuted) },
            colors = fieldColors,
            modifier = Modifier.fillMaxWidth(),
            minLines = 2,
        )
        Text(
            L.t("Bir sonraki açılışta önce bu notu göreceksin; kaldığın yere dönmek kolaylaşır.", "You'll see this note first next time, making it easy to pick up again."),
            color = SessionMuted,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(top = Bosluk.s),
        )

        Spacer(Modifier.height(Bosluk.l))
        Text(L.t("Nasıldı?", "How was it?"), color = SessionFg, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(Bosluk.s))
        Row(horizontalArrangement = Arrangement.spacedBy(Bosluk.s)) {
            moods.forEach { (value, label) ->
                FilterChip(
                    selected = mood == value,
                    onClick = { mood = if (mood == value) 0 else value },
                    label = { Text(label) },
                    colors = FilterChipDefaults.filterChipColors(
                        labelColor = SessionFg,
                        selectedContainerColor = SessionAccent,
                        selectedLabelColor = SessionBg,
                    ),
                )
            }
        }

        Spacer(Modifier.height(Bosluk.xl))
        Button(
            onClick = { onSave(pagesInt, endPageInt, note, mood.takeIf { it > 0 }) },
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            colors = ButtonDefaults.buttonColors(containerColor = SessionAccent, contentColor = SessionBg),
        ) { Text(L.t("Kaydet", "Save")) }
        TextButton(onClick = onResume, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text(L.t("Okumaya devam et", "Continue reading"), color = SessionFg)
        }
    }
}

/**
 * Hızlı sayı tekerleği (V3, madde 4): kaydırıp bırakınca ortadaki sayfaya oturur.
 */
@Composable
internal fun PageWheel(range: IntRange, value: Int, onValue: (Int) -> Unit) {
    val itemHeight = 48.dp
    val state = rememberLazyListState(initialFirstVisibleItemIndex = (value - range.first).coerceIn(0, range.last - range.first))
    val fling = rememberSnapFlingBehavior(lazyListState = state)
    val itemPx = with(androidx.compose.ui.platform.LocalDensity.current) { itemHeight.roundToPx() }
    val centered by remember {
        derivedStateOf { range.first + state.firstVisibleItemIndex + if (state.firstVisibleItemScrollOffset > itemPx / 2) 1 else 0 }
    }
    LaunchedEffect(centered) { if (centered != value) onValue(centered.coerceIn(range.first, range.last)) }
    Box(
        Modifier
            .fillMaxWidth()
            .height(itemHeight * 3),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(itemHeight)
                .background(SessionFg.copy(alpha = 0.08f), MaterialTheme.shapes.medium),
        )
        LazyColumn(
            state = state,
            flingBehavior = fling,
            contentPadding = PaddingValues(vertical = itemHeight),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth().height(itemHeight * 3),
        ) {
            items(range.last - range.first + 1) { i ->
                val page = range.first + i
                Box(Modifier.height(itemHeight).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(
                        "$page",
                        color = if (page == centered) SessionAccent else SessionMuted,
                        fontSize = if (page == centered) 30.sp else 22.sp,
                        fontWeight = if (page == centered) FontWeight.SemiBold else FontWeight.Normal,
                    )
                }
            }
        }
    }
}

@Composable
private fun SavedView(vm: AppViewModel, bookId: String?, onClose: () -> Unit) {
    val loop by vm.habitLoop.collectAsStateWithLifecycle()
    val estimate = bookId?.let { loop.estimates[it] }
    LaunchedEffect(Unit) {
        delay(if (estimate != null) 3_200 else 1_800)
        onClose()
    }
    Column(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(88.dp)
                .background(SessionAccent, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.Check, null, tint = SessionBg, modifier = Modifier.size(44.dp))
        }
        Spacer(Modifier.height(Bosluk.kenar))
        Text(L.t("Kaydedildi", "Saved"), color = SessionFg, style = MaterialTheme.typography.headlineSmall)
        Text(L.t("Her sayfa alışkanlığına bir tuğla daha.", "Every page is another brick in your habit."), color = SessionMuted, style = MaterialTheme.typography.bodyMedium)
        if (estimate != null) {
            Spacer(Modifier.height(Bosluk.l))
            Text(
                L.t("Sayfa ${estimate.currentPage}/${estimate.totalPages} · %${estimate.percent}", "Page ${estimate.currentPage}/${estimate.totalPages} · ${estimate.percent}%"),
                color = SessionFg,
                style = MaterialTheme.typography.titleMedium,
            )
            estimate.daysLeft?.takeIf { it > 0 }?.let { d ->
                Text(
                    L.t("Bu hızla $d günde biter.", if (d == 1) "At this pace, you'll finish in 1 day." else "At this pace, you'll finish in $d days."),
                    color = SessionAccent,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}
