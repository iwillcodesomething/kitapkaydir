package com.kitapkaydir.app.ui.screens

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

private val moods = listOf(1 to "Zorlandım", 2 to "İdare eder", 3 to "Keyifliydi")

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
            saved -> SavedView(onClose)
            finishing -> FinishView(
                title = item?.book?.title,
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
            .padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(24.dp))
        Text(
            title ?: "Okuma zamanı",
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
        Spacer(Modifier.height(12.dp))
        Text(
            when {
                !running -> "Duraklatıldı"
                elapsedMs < 5 * 60_000 -> "5 dakika okursan bugünkü okuma günün tamam."
                else -> "Bugünkü okuma günün tamam. Keyfini çıkar."
            },
            color = if (elapsedMs >= 5 * 60_000) SessionAccent else SessionMuted,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.weight(1f))
        Text(
            if (dndActive) "Bildirimler sessizde. Kitabına dön; bitirdiğinde buradayız."
            else "Telefonu ters çevir, kitabına dön. Bitirdiğinde buradayız.",
            color = SessionMuted,
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            FilledIconButton(
                onClick = onToggle,
                modifier = Modifier.size(64.dp),
                shape = CircleShape,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = SessionFg.copy(alpha = 0.12f),
                    contentColor = SessionFg,
                ),
            ) {
                Icon(if (running) Icons.Filled.Pause else Icons.Filled.PlayArrow, if (running) "Duraklat" else "Devam et")
            }
            Button(
                onClick = onFinish,
                modifier = Modifier.height(56.dp),
                colors = ButtonDefaults.buttonColors(containerColor = SessionAccent, contentColor = SessionBg),
            ) {
                Icon(Icons.Filled.Check, null)
                Spacer(Modifier.size(6.dp))
                Text("Bitir")
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun FinishView(
    title: String?,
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

    val endPageInt = endPage.toIntOrNull()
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
            .padding(24.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Güzel bir oturumdu", color = SessionFg, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            IconButton(onClick = onDiscard) { Icon(Icons.Filled.Close, "Kaydetmeden çık", tint = SessionMuted) }
        }
        Text(
            (title?.let { "$it · " } ?: "") + "$minutes dakika",
            color = SessionMuted,
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(24.dp))

        OutlinedTextField(
            value = endPage,
            onValueChange = { endPage = it.filter(Char::isDigit).take(5) },
            label = { Text(if (startPage != null) "Şimdi kaçıncı sayfadasın? (önceki: $startPage)" else "Şimdi kaçıncı sayfadasın?") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            colors = fieldColors,
            modifier = Modifier.fillMaxWidth(),
        )
        if (derivedPages == null) {
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = pages,
                onValueChange = { pages = it.filter(Char::isDigit).take(4) },
                label = { Text("Kaç sayfa okudun?") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            Spacer(Modifier.height(6.dp))
            Text("Bu oturumda $derivedPages sayfa okudun.", color = SessionAccent, style = MaterialTheme.typography.bodyMedium)
        }

        Spacer(Modifier.height(18.dp))
        OutlinedTextField(
            value = note,
            onValueChange = { note = it.take(240) },
            label = { Text("Kaldığın yer: tek cümle yeter") },
            placeholder = { Text("Örn. Raif Efendi'nin defterini okumaya başladım", color = SessionMuted) },
            colors = fieldColors,
            modifier = Modifier.fillMaxWidth(),
            minLines = 2,
        )
        Text(
            "Bir sonraki açılışta önce bu notu göreceksin; kaldığın yere dönmek kolaylaşır.",
            color = SessionMuted,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(top = 6.dp),
        )

        Spacer(Modifier.height(18.dp))
        Text("Nasıldı?", color = SessionFg, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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

        Spacer(Modifier.height(28.dp))
        Button(
            onClick = { onSave(pagesInt, endPageInt, note, mood.takeIf { it > 0 }) },
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            colors = ButtonDefaults.buttonColors(containerColor = SessionAccent, contentColor = SessionBg),
        ) { Text("Kaydet") }
        TextButton(onClick = onResume, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text("Okumaya devam et", color = SessionFg)
        }
    }
}

@Composable
private fun SavedView(onClose: () -> Unit) {
    LaunchedEffect(Unit) {
        delay(1_800)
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
        Spacer(Modifier.height(20.dp))
        Text("Kaydedildi", color = SessionFg, style = MaterialTheme.typography.headlineSmall)
        Text("Her sayfa alışkanlığına bir tuğla daha.", color = SessionMuted, style = MaterialTheme.typography.bodyMedium)
    }
}
