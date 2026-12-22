package com.kitapkaydir.app.ui.screens

import com.kitapkaydir.app.ui.theme.Bosluk

import com.kitapkaydir.app.ui.L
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
import androidx.compose.material.icons.filled.Groups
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.heightIn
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
import com.kitapkaydir.app.ui.components.DailyGoalChooser
import com.kitapkaydir.app.ui.components.GoalRingCard
import com.kitapkaydir.app.ui.components.GraduationCard
import com.kitapkaydir.app.ui.components.WeeklySummaryCard
import com.kitapkaydir.app.ui.components.WelcomeBackCard
import com.kitapkaydir.app.share.SummaryImage
import com.kitapkaydir.habit.FinishEstimate
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.ui.platform.LocalContext
import com.kitapkaydir.habit.HabitSnapshot
import com.kitapkaydir.habit.HabitState
import java.time.LocalDate
import java.time.LocalTime

@Composable
fun TodayScreen(
    vm: AppViewModel,
    onOpenSettings: () -> Unit = {},
    onOpenGroups: () -> Unit = {},
    onStartSession: (String?) -> Unit,
    onOpenBook: (String) -> Unit,
    onFindBook: () -> Unit,
) {
    val state by vm.today.collectAsStateWithLifecycle()
    val loop by vm.habitLoop.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var goalDialog by remember { mutableStateOf(false) }
    var dailyGoalDialog by remember { mutableStateOf(false) }
    var quickLogFor by remember { mutableStateOf<BookWithStatus?>(null) }
    var quickLogOpen by remember { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = Bosluk.xl),
    ) {
        Header(onOpenSettings, onOpenGroups)

        val habit = state.habit
        // V3: pazartesi haftalık özet, 66. gün mezuniyeti, 7+ gün sonra suçlamasız dönüş.
        loop.weekly?.let { report ->
            val child = com.kitapkaydir.app.domain.Ages.isChild(vm.settings.collectAsStateWithLifecycle().value.ageRange)
            WeeklySummaryCard(
                report = report,
                saveOnly = child,
                onShare = {
                    if (child) {
                        saveToGallery(context, SummaryImage.render(report), "haftalik-ozet")
                    } else {
                        runCatching { context.startActivity(SummaryImage.shareIntent(context, report)) }
                    }
                },
                onDismiss = { vm.dismissWeeklySummary() },
            )
            Spacer(Modifier.height(Bosluk.l))
        }
        if (loop.showGraduation && habit != null) {
            GraduationCard(totalDays = habit.totalReadingDays, onClose = { vm.celebrateGraduation() })
            Spacer(Modifier.height(Bosluk.l))
        }
        if (loop.showWelcomeBack && habit != null) {
            val current = state.reading.firstOrNull()
            WelcomeBackCard(
                days = habit.daysSinceLastRead ?: 0,
                bookTitle = current?.book?.title,
                onContinue = { onStartSession(current?.book?.id) },
                onShortBook = onFindBook,
                onNewWeek = { vm.startFreshWeek() },
            )
            Spacer(Modifier.height(Bosluk.l))
        }
        if (!state.goalChosen) {
            GoalChooserCard(onChoose = { vm.setWeeklyGoal(it) })
            Spacer(Modifier.height(Bosluk.l))
        }
        if (habit != null) {
            HabitCard(habit, freshWeek = loop.freshWeek, today = vm.todayDate(), onClick = { goalDialog = true })
            Spacer(Modifier.height(Bosluk.l))
            GoalRingCard(loop, onEdit = { dailyGoalDialog = true })
            // Geri dönüş kartı açıksa aynı "tekrar hoş geldin" mesajı ikinci kez gösterilmez.
            if (!loop.showWelcomeBack) {
                Spacer(Modifier.height(Bosluk.l))
                MessageCard(habit)
            }
            if (habit.state == HabitState.LONG_BREAK && !loop.showWelcomeBack) {
                LongBreakOptions(
                    current = state.reading.firstOrNull(),
                    onContinue = { id -> onStartSession(id) },
                    onShortBook = onFindBook,
                    onDrop = { id -> vm.drop(id, L.t("Uzun ara sonrası", "After a long break")) },
                )
            }
            Spacer(Modifier.height(Bosluk.kenar))
        }

        Text(
            L.t("Şu an okuduğun", "Currently reading"),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = Bosluk.kenar),
        )
        Spacer(Modifier.height(Bosluk.m))

        if (state.reading.isEmpty()) {
            NoBookCard(onFindBook = onFindBook, onReadAnyway = { onStartSession(null) })
        } else {
            state.reading.forEach { item ->
                ReadingCard(
                    item = item,
                    estimate = loop.estimates[item.book.id],
                    lastNote = state.lastNotes[item.book.id],
                    onStart = { onStartSession(item.book.id) },
                    onQuickLog = {
                        quickLogFor = item
                        quickLogOpen = true
                    },
                    onOpen = { onOpenBook(item.book.id) },
                )
                Spacer(Modifier.height(Bosluk.m))
            }
        }

        if (state.minutesThisWeek > 0) {
            Spacer(Modifier.height(Bosluk.s))
            Text(
                L.t("Bu hafta kitapla ${state.minutesThisWeek} dakika geçirdin.", "You spent ${state.minutesThisWeek} minutes with books this week."),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = Bosluk.kenar),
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

    if (dailyGoalDialog) {
        val goal by vm.dailyGoal.collectAsStateWithLifecycle()
        AlertDialog(
            onDismissRequest = { dailyGoalDialog = false },
            title = { Text(L.t("Günlük hedef", "Daily goal")) },
            text = {
                Column {
                    Text(L.t("Günde ne kadar okumak istersin? Seri yine 5 dakika ya da 1 sayfayla sayılır; hedef günü görünür kılar.", "How much would you like to read each day? Your streak still counts 5 minutes or 1 page; the goal just makes the day visible."))
                    Spacer(Modifier.height(Bosluk.m))
                    DailyGoalChooser(goal, onChoose = { vm.setDailyGoal(it) })
                }
            },
            confirmButton = { TextButton(onClick = { dailyGoalDialog = false }) { Text(L.t("Tamam", "Done")) } },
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
private fun Header(onOpenSettings: () -> Unit, onOpenGroups: () -> Unit) {
    val hour = LocalTime.now().hour
    val greeting = when (hour) {
        in 5..11 -> L.t("Günaydın", "Good morning")
        in 12..17 -> L.t("İyi günler", "Good afternoon")
        else -> L.t("İyi akşamlar", "Good evening")
    }
    Row(Modifier.padding(start = Bosluk.kenar, end = Bosluk.s, top = Bosluk.xl, bottom = Bosluk.kenar), verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f)) {
            Text(greeting, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(L.t("Bugün", "Today"), style = MaterialTheme.typography.displaySmall)
        }
        IconButton(onClick = onOpenGroups) { Icon(Icons.Filled.Groups, contentDescription = L.t("Okuma grupları", "Reading groups")) }
        IconButton(onClick = onOpenSettings) { Icon(Icons.Filled.Settings, contentDescription = L.t("Ayarlar", "Settings")) }
    }
}

@Composable
private fun HabitCard(habit: HabitSnapshot, freshWeek: Boolean, today: LocalDate, onClick: () -> Unit) {
    val on = MaterialTheme.colorScheme.onPrimaryContainer
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Bosluk.kenar)
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(Modifier.padding(Bosluk.kenar)) {
            Row(verticalAlignment = Alignment.Bottom) {
                if (habit.graduated) {
                    BigNumber(habit.totalReadingDays.toString(), L.t("okuma günü", "reading days"))
                } else if (freshWeek) {
                    // Seri 0 iken sıfır gösterilmez: toplam okuma günü (hiç sıfırlanmaz) ve "yeni hafta".
                    BigNumber(habit.totalReadingDays.toString(), L.t("okuma günü · yeni hafta", "reading days · new week"))
                } else {
                    BigNumber(habit.streakWeeks.toString(), L.t("haftalık seri", "week streak"))
                }
                Spacer(Modifier.weight(1f))
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        L.t("${habit.currentWeekDays}/${habit.currentWeekGoal} gün", "${habit.currentWeekDays}/${habit.currentWeekGoal} days"),
                        style = MaterialTheme.typography.titleMedium,
                        color = on,
                    )
                    Text(
                        if (habit.restDaysBanked > 0) L.t("${habit.restDaysBanked} dinlenme günü hazır", if (habit.restDaysBanked == 1) "1 rest day ready" else "${habit.restDaysBanked} rest days ready") else L.t("Bu haftanın hedefi", "This week's goal"),
                        style = MaterialTheme.typography.labelMedium,
                        color = on.copy(alpha = 0.75f),
                    )
                }
            }
            Spacer(Modifier.height(Bosluk.l))
            WeekStrip(
                readDates = habit.currentWeekReadDates,
                today = today,
                onColor = on,
                fillColor = MaterialTheme.colorScheme.tertiary,
            )
            if (habit.graduated) {
                Spacer(Modifier.height(Bosluk.m))
                Text(
                    L.t("Okumak artık hayatının bir parçası. Seri: ${habit.streakWeeks} hafta.", "Reading is part of your life now. Streak: ${habit.streakWeeks} weeks."),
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
        HabitState.NOT_STARTED -> L.t("İlk sayfa en kıymetlisi", "The first page matters most") to L.t("Bugün 1 sayfa ya da 5 dakika yeter. Gerisi kendiliğinden gelir.", "1 page or 5 minutes is enough today. The rest will follow.")
        HabitState.READ_TODAY -> L.t("Bugünkü okumanı yaptın", "You read today") to L.t("Küçük adımlar birikerek alışkanlığa dönüşüyor.", "Small steps are adding up to a habit.")
        HabitState.ON_TRACK -> L.t("Ritmin yerinde", "You're in rhythm") to L.t("Okuma anın geldiğinde 1 sayfa bile yeter.", "When your reading moment comes, even 1 page is enough.")
        HabitState.MISSED_YESTERDAY -> L.t("Bir gün kaçırmak sorun değil", "Missing a day is fine") to L.t("Bugün 2 sayfa okuyarak ritmini koru.", "Read 2 pages today to keep your rhythm.")
        HabitState.COMEBACK -> L.t("Tekrar hoş geldin", "Welcome back") to L.t("Kaldığın yerden devam etmek için 2 sayfa yeter.", "2 pages are enough to pick up where you left off.")
        HabitState.LONG_BREAK -> L.t("Yeniden başlamak için güzel bir gün", "A good day to start again") to
            L.t("Kaldığın kitaba dönebilir ya da kısa bir kitapla taze bir başlangıç yapabilirsin.", "Return to your book, or make a fresh start with a short one.")
    }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Bosluk.kenar),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Row(Modifier.padding(Bosluk.l), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Spa, null, tint = MaterialTheme.colorScheme.secondary)
            Spacer(Modifier.width(Bosluk.m))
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
            .padding(horizontal = Bosluk.kenar, vertical = Bosluk.m),
        verticalArrangement = Arrangement.spacedBy(Bosluk.s),
    ) {
        if (current != null) {
            Button(onClick = { onContinue(current.book.id) }, modifier = Modifier.fillMaxWidth()) {
                Text(L.t("${current.book.title} ile devam et", "Continue with ${current.book.title}"))
            }
        }
        OutlinedButton(onClick = onShortBook, modifier = Modifier.fillMaxWidth()) { Text(L.t("Kısa bir kitapla yeniden başla", "Start again with a short book")) }
        if (current != null) {
            TextButton(onClick = { onDrop(current.book.id) }, modifier = Modifier.fillMaxWidth()) {
                Text(L.t("Bu kitabı bırak; bana göre değildi", "Drop this book; it wasn't for me"))
            }
        }
    }
}

@Composable
private fun ReadingCard(
    item: BookWithStatus,
    estimate: FinishEstimate.Result?,
    lastNote: String?,
    onStart: () -> Unit,
    onQuickLog: () -> Unit,
    onOpen: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Bosluk.kenar),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Column(Modifier.padding(Bosluk.l)) {
            Row(Modifier.clickable(onClick = onOpen)) {
                BookCover(item.book, Modifier.width(84.dp), size = CoverSize.Small, elevation = 4.dp)
                Spacer(Modifier.width(Bosluk.l))
                Column(Modifier.weight(1f)) {
                    Text(item.book.title, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(item.book.author, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (estimate != null) {
                        Spacer(Modifier.height(Bosluk.s))
                        Text(
                            L.t("Sayfa ${estimate.currentPage}/${estimate.totalPages} · %${estimate.percent}", "Page ${estimate.currentPage}/${estimate.totalPages} · ${estimate.percent}%"),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.height(Bosluk.xs))
                        LinearProgressIndicator(progress = { estimate.percent / 100f }, modifier = Modifier.fillMaxWidth())
                        estimate.daysLeft?.takeIf { it > 0 }?.let { d ->
                            Spacer(Modifier.height(Bosluk.xs))
                            Text(
                                L.t("Bu hızla $d günde biter", if (d == 1) "At this pace, done in 1 day" else "At this pace, done in $d days"),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        item.user?.currentPage?.let {
                            Spacer(Modifier.height(Bosluk.s))
                            Text(L.t("Sayfa $it", "Page $it"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                    if (lastNote != null) {
                        Spacer(Modifier.height(Bosluk.s))
                        Text(L.t("Kaldığın yer", "Where you left off"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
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
            Spacer(Modifier.height(Bosluk.l))
            // Büyük yazıda ya da dar ekranda düğme yazısı kesilmez ("Okumay…" görünüyordu): iki düğme genişliği paylaşır,
            // yazı gerekirse iki satıra iner ve düğme uzar.
            Row(horizontalArrangement = Arrangement.spacedBy(Bosluk.s), verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = onStart, modifier = Modifier.weight(1.25f).heightIn(min = 52.dp)) {
                    Icon(Icons.Filled.PlayArrow, null)
                    Spacer(Modifier.width(Bosluk.s))
                    Text(L.t("Okumaya başla", "Start reading"), textAlign = TextAlign.Center)
                }
                OutlinedButton(onClick = onQuickLog, modifier = Modifier.weight(1f).heightIn(min = 52.dp)) {
                    Icon(Icons.Filled.EditNote, null)
                    Spacer(Modifier.width(Bosluk.s))
                    Text(L.t("Hızlı kaydet", "Quick log"), textAlign = TextAlign.Center)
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
            .padding(horizontal = Bosluk.kenar),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Column(Modifier.padding(Bosluk.kenar)) {
            Icon(Icons.Filled.AutoStories, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
            Spacer(Modifier.height(Bosluk.s))
            Text(L.t("Henüz okuduğun bir kitap yok", "You're not reading a book yet"), style = MaterialTheme.typography.titleLarge)
            Text(
                L.t("Sana uygun, kısa ve akıcı kitaplar seçtik. Ya da elindeki kitapla hemen başla.", "We picked short, gripping books for you. Or start right away with your own book."),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(Bosluk.l))
            Row(horizontalArrangement = Arrangement.spacedBy(Bosluk.s)) {
                Button(onClick = onFindBook, modifier = Modifier.weight(1f)) { Text(L.t("Kitap seç", "Pick a book")) }
                OutlinedButton(onClick = onReadAnyway, modifier = Modifier.weight(1f)) { Text(L.t("Elimdekini oku", "Read my own")) }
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
            .padding(horizontal = Bosluk.kenar),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Column(Modifier.padding(Bosluk.kenar)) {
            Text(L.t("Haftada kaç gün okumak istersin?", "How many days a week would you like to read?"), style = MaterialTheme.typography.titleLarge)
            Text(
                L.t("Kendi hedefini sen seç. Her gün olmak zorunda değil; çoğu okur için 5 gün iyi bir başlangıç.", "Choose your own goal. It doesn't have to be daily; 5 days is a good start for most readers."),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f),
            )
            Spacer(Modifier.height(Bosluk.m))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Bosluk.s)) {
                (3..7).forEach { d ->
                    FilterChip(selected = false, onClick = { onChoose(d) }, label = { Text(L.t("$d gün", "$d days")) })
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
        title = { Text(L.t("Haftalık hedef", "Weekly goal")) },
        text = {
            Column {
                Text(L.t("Haftada kaç gün okumak istersin? Bir gün kaçırmak sorun değil; dinlenme günlerin seni korur.", "How many days a week would you like to read? Missing a day is fine; your rest days protect you."))
                Spacer(Modifier.height(Bosluk.m))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Bosluk.s)) {
                    (1..7).forEach { d ->
                        FilterChip(selected = d == current, onClick = { onChoose(d) }, label = { Text("$d") })
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(L.t("Kapat", "Close")) } },
    )
}

@Composable
private fun QuickLogDialog(item: BookWithStatus?, onDismiss: () -> Unit, onSave: (Int, Int?) -> Unit) {
    var pages by remember { mutableStateOf("") }
    var endPage by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(L.t("Bugün okudum", "I read today")) },
        text = {
            Column {
                if (item != null) {
                    Text(item.book.title, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(Bosluk.m))
                }
                OutlinedTextField(
                    value = pages,
                    onValueChange = { pages = it.filter(Char::isDigit).take(4) },
                    label = { Text(L.t("Kaç sayfa okudun?", "How many pages did you read?")) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                Spacer(Modifier.height(Bosluk.s))
                OutlinedTextField(
                    value = endPage,
                    onValueChange = { endPage = it.filter(Char::isDigit).take(5) },
                    label = { Text(L.t("Şu an kaçıncı sayfadasın? (isteğe bağlı)", "Which page are you on now? (optional)")) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = (pages.toIntOrNull() ?: 0) > 0,
                onClick = { onSave(pages.toIntOrNull() ?: 0, endPage.toIntOrNull()) },
            ) { Text(L.t("Kaydet", "Save")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(L.t("Vazgeç", "Cancel")) } },
    )
}
