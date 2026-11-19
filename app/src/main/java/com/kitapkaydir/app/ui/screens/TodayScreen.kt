package com.kitapkaydir.app.ui.screens

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kitapkaydir.app.data.BookWithStatus
import com.kitapkaydir.app.ui.AppViewModel
import com.kitapkaydir.app.ui.components.BookCover
import com.kitapkaydir.app.ui.components.CoverSize
import com.kitapkaydir.app.ui.components.WeekStrip
import com.kitapkaydir.habit.HabitSnapshot
import com.kitapkaydir.habit.HabitState
import java.time.LocalDate
import java.time.LocalTime

@Composable
fun TodayScreen(
    vm: AppViewModel,
    onOpenSettings: () -> Unit = {},
    onStartSession: (String?) -> Unit,
    onOpenBook: (String) -> Unit,
    onFindBook: () -> Unit,
) {
    val state by vm.today.collectAsStateWithLifecycle()
    var goalDialog by remember { mutableStateOf(false) }
    var quickLogFor by remember { mutableStateOf<BookWithStatus?>(null) }
    var quickLogOpen by remember { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp),
    ) {
        Header(onOpenSettings)

        val habit = state.habit
        if (!state.goalChosen) {
            GoalChooserCard(onChoose = { vm.setWeeklyGoal(it) })
            Spacer(Modifier.height(16.dp))
        }
        if (habit != null) {
            HabitCard(habit, onClick = { goalDialog = true })
            Spacer(Modifier.height(16.dp))
            MessageCard(habit)
            if (habit.state == HabitState.LONG_BREAK) {
                LongBreakOptions(
                    current = state.reading.firstOrNull(),
                    onContinue = { id -> onStartSession(id) },
                    onShortBook = onFindBook,
                    onDrop = { id -> vm.drop(id, "Uzun ara sonrası") },
                )
            }
            Spacer(Modifier.height(20.dp))
        }

        Text(
            "Şu an okuduğun",
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = 20.dp),
        )
        Spacer(Modifier.height(12.dp))

        if (state.reading.isEmpty()) {
            NoBookCard(onFindBook = onFindBook, onReadAnyway = { onStartSession(null) })
        } else {
            state.reading.forEach { item ->
                ReadingCard(
                    item = item,
                    lastNote = state.lastNotes[item.book.id],
                    onStart = { onStartSession(item.book.id) },
                    onQuickLog = {
                        quickLogFor = item
                        quickLogOpen = true
                    },
                    onOpen = { onOpenBook(item.book.id) },
                )
                Spacer(Modifier.height(12.dp))
            }
        }

        if (state.minutesThisWeek > 0) {
            Spacer(Modifier.height(8.dp))
            Text(
                "Bu hafta kitapla ${state.minutesThisWeek} dakika geçirdin.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
        }
    }

    if (goalDialog) {
        GoalDialog(
            current = state.habit?.weeklyGoal ?: 5,
            onDismiss = { goalDialog = false },
            onChoose = {
                vm.setWeeklyGoal(it)
                goalDialog = false
            },
        )
    }

    if (quickLogOpen) {
        QuickLogDialog(
            item = quickLogFor,
            onDismiss = { quickLogOpen = false },
            onSave = { pages, endPage ->
                vm.quickLog(quickLogFor?.book?.id, pages, endPage)
                quickLogOpen = false
            },
        )
    }
}

@Composable
private fun Header(onOpenSettings: () -> Unit) {
    val hour = LocalTime.now().hour
    val greeting = when (hour) {
        in 5..11 -> "Günaydın"
        in 12..17 -> "İyi günler"
        else -> "İyi akşamlar"
    }
    Row(Modifier.padding(start = 20.dp, end = 8.dp, top = 24.dp, bottom = 20.dp), verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f)) {
            Text(greeting, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Bugün", style = MaterialTheme.typography.displaySmall)
        }
        IconButton(onClick = onOpenSettings) { Icon(Icons.Filled.Settings, contentDescription = "Ayarlar") }
    }
}

@Composable
private fun HabitCard(habit: HabitSnapshot, onClick: () -> Unit) {
    val on = MaterialTheme.colorScheme.onPrimaryContainer
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                if (habit.graduated) {
                    BigNumber(habit.totalReadingDays.toString(), "okuma günü")
                } else {
                    BigNumber(habit.streakWeeks.toString(), "haftalık seri")
                }
                Spacer(Modifier.weight(1f))
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        "${habit.currentWeekDays}/${habit.currentWeekGoal} gün",
                        style = MaterialTheme.typography.titleMedium,
                        color = on,
                    )
                    Text(
                        if (habit.restDaysBanked > 0) "${habit.restDaysBanked} dinlenme günü hazır" else "Bu haftanın hedefi",
                        style = MaterialTheme.typography.labelMedium,
                        color = on.copy(alpha = 0.75f),
                    )
                }
            }
            Spacer(Modifier.height(18.dp))
            WeekStrip(
                readDates = habit.currentWeekReadDates,
                today = LocalDate.now(),
                onColor = on,
                fillColor = MaterialTheme.colorScheme.tertiary,
            )
            if (habit.graduated) {
                Spacer(Modifier.height(14.dp))
                Text(
                    "Okumak artık hayatının bir parçası. Seri: ${habit.streakWeeks} hafta.",
                    style = MaterialTheme.typography.bodySmall,
                    color = on.copy(alpha = 0.8f),
                )
            }
        }
    }
}

@Composable
private fun BigNumber(value: String, label: String) {
    Column {
        Text(value, style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f))
    }
}

@Composable
private fun MessageCard(habit: HabitSnapshot) {
    val (title, body) = when (habit.state) {
        HabitState.NOT_STARTED -> "İlk sayfa en kıymetlisi" to "Bugün 1 sayfa ya da 5 dakika yeter. Gerisi kendiliğinden gelir."
        HabitState.READ_TODAY -> "Bugünkü okumanı yaptın" to "Küçük adımlar birikerek alışkanlığa dönüşüyor."
        HabitState.ON_TRACK -> "Ritmin yerinde" to "Okuma anın geldiğinde 1 sayfa bile yeter."
        HabitState.MISSED_YESTERDAY -> "Bir gün kaçırmak sorun değil" to "Bugün 2 sayfa okuyarak ritmini koru."
        HabitState.COMEBACK -> "Tekrar hoş geldin" to "Kaldığın yerden devam etmek için 2 sayfa yeter."
        HabitState.LONG_BREAK -> "Yeniden başlamak için güzel bir gün" to
            "Kaldığın kitaba dönebilir ya da kısa bir kitapla taze bir başlangıç yapabilirsin."
    }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Spa, null, tint = MaterialTheme.colorScheme.secondary)
            Spacer(Modifier.width(14.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun LongBreakOptions(
    current: BookWithStatus?,
    onContinue: (String?) -> Unit,
    onShortBook: () -> Unit,
    onDrop: (String) -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (current != null) {
            Button(onClick = { onContinue(current.book.id) }, modifier = Modifier.fillMaxWidth()) {
                Text("${current.book.title} ile devam et")
            }
        }
        OutlinedButton(onClick = onShortBook, modifier = Modifier.fillMaxWidth()) { Text("Kısa bir kitapla yeniden başla") }
        if (current != null) {
            TextButton(onClick = { onDrop(current.book.id) }, modifier = Modifier.fillMaxWidth()) {
                Text("Bu kitabı bırak; bana göre değildi")
            }
        }
    }
}

@Composable
private fun ReadingCard(
    item: BookWithStatus,
    lastNote: String?,
    onStart: () -> Unit,
    onQuickLog: () -> Unit,
    onOpen: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(Modifier.clickable(onClick = onOpen)) {
                BookCover(item.book, Modifier.width(84.dp), size = CoverSize.Small, elevation = 4.dp)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(item.book.title, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(item.book.author, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    item.user?.currentPage?.let {
                        Spacer(Modifier.height(6.dp))
                        Text("Sayfa $it", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    }
                    if (lastNote != null) {
                        Spacer(Modifier.height(8.dp))
                        Text("Kaldığın yer", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
                        Text(
                            "“$lastNote”",
                            style = MaterialTheme.typography.bodyMedium,
                            fontStyle = FontStyle.Italic,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = onStart, modifier = Modifier.weight(1f).height(52.dp)) {
                    Icon(Icons.Filled.PlayArrow, null)
                    Spacer(Modifier.width(6.dp))
                    Text("Okumaya başla")
                }
                OutlinedButton(onClick = onQuickLog, modifier = Modifier.height(52.dp)) {
                    Icon(Icons.Filled.EditNote, null)
                    Spacer(Modifier.width(6.dp))
                    Text("Hızlı kaydet")
                }
            }
        }
    }
}

@Composable
private fun NoBookCard(onFindBook: () -> Unit, onReadAnyway: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Column(Modifier.padding(20.dp)) {
            Icon(Icons.Filled.AutoStories, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
            Spacer(Modifier.height(10.dp))
            Text("Henüz okuduğun bir kitap yok", style = MaterialTheme.typography.titleLarge)
            Text(
                "Sana uygun, kısa ve akıcı kitaplar seçtik. Ya da elindeki kitapla hemen başla.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = onFindBook, modifier = Modifier.weight(1f)) { Text("Kitap seç") }
                OutlinedButton(onClick = onReadAnyway, modifier = Modifier.weight(1f)) { Text("Elimdekini oku") }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GoalChooserCard(onChoose: (Int) -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Column(Modifier.padding(20.dp)) {
            Text("Haftada kaç gün okumak istersin?", style = MaterialTheme.typography.titleLarge)
            Text(
                "Kendi hedefini sen seç. Her gün olmak zorunda değil; çoğu okur için 5 gün iyi bir başlangıç.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f),
            )
            Spacer(Modifier.height(14.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (3..7).forEach { d ->
                    FilterChip(selected = false, onClick = { onChoose(d) }, label = { Text("$d gün") })
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GoalDialog(current: Int, onDismiss: () -> Unit, onChoose: (Int) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Haftalık hedef") },
        text = {
            Column {
                Text("Haftada kaç gün okumak istersin? Bir gün kaçırmak sorun değil; dinlenme günlerin seni korur.")
                Spacer(Modifier.height(12.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    (1..7).forEach { d ->
                        FilterChip(selected = d == current, onClick = { onChoose(d) }, label = { Text("$d") })
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Kapat") } },
    )
}

@Composable
private fun QuickLogDialog(item: BookWithStatus?, onDismiss: () -> Unit, onSave: (Int, Int?) -> Unit) {
    var pages by remember { mutableStateOf("") }
    var endPage by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Bugün okudum") },
        text = {
            Column {
                if (item != null) {
                    Text(item.book.title, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(12.dp))
                }
                OutlinedTextField(
                    value = pages,
                    onValueChange = { pages = it.filter(Char::isDigit).take(4) },
                    label = { Text("Kaç sayfa okudun?") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = endPage,
                    onValueChange = { endPage = it.filter(Char::isDigit).take(5) },
                    label = { Text("Şu an kaçıncı sayfadasın? (isteğe bağlı)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = (pages.toIntOrNull() ?: 0) > 0,
                onClick = { onSave(pages.toIntOrNull() ?: 0, endPage.toIntOrNull()) },
            ) { Text("Kaydet") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } },
    )
}
