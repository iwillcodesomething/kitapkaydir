package com.kitapkaydir.app.ui.screens

import com.kitapkaydir.app.ui.theme.Bosluk

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kitapkaydir.app.data.Category
import com.kitapkaydir.app.domain.Insights
import com.kitapkaydir.app.domain.Themes
import com.kitapkaydir.app.share.YearImage
import com.kitapkaydir.app.ui.AppViewModel
import com.kitapkaydir.app.ui.L
import java.time.DayOfWeek
import java.time.format.TextStyle

// ---- V7: İstatistikler'deki içgörü kartları ve "Yılım" ekranı ----

@Composable
private fun InsightCard(title: String, content: @Composable () -> Unit) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(Bosluk.l)) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(Bosluk.m))
            content()
        }
    }
}

internal fun goalLine(g: Insights.GoalProgress): String = when {
    g.goal <= 0 -> ""
    g.finished >= g.goal -> L.t("Hedefe ulaştın, tebrikler!", "You reached your goal, congratulations!")
    g.ahead > 0 -> L.t("Hedefin ${g.ahead} kitap önündesin.", "You're ${g.ahead} books ahead of your goal.")
    g.ahead < 0 -> L.t("Hedefin ${-g.ahead} kitap gerisindesin; yıl bitmedi.", "You're ${-g.ahead} books behind; the year isn't over.")
    else -> L.t("Tam hedefin üzerindesin.", "You're right on track.")
}

@Composable
fun YearlyGoalCard(vm: AppViewModel) {
    val state by vm.insights.collectAsStateWithLifecycle()
    val goal by vm.yearlyGoal.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf(false) }
    val g = state?.goal
    InsightCard(L.t("${java.time.LocalDate.now().year} kitap hedefin", "Your ${java.time.LocalDate.now().year} book goal")) {
        if (goal <= 0 || g == null) {
            Text(
                L.t("Bu yıl kaç kitap okumak istersin? Hedefi yalnızca \"okudum\" dediğin ve bitirme tarihi bu yıl olan kitaplar doldurur.", "How many books do you want to read this year? Only books you mark as read with a finish date this year count."),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(Bosluk.s))
            Button(onClick = { editing = true }) { Text(L.t("Hedef koy", "Set a goal")) }
        } else {
            Text(L.t("${g.finished} / ${g.goal} kitap", "${g.finished} / ${g.goal} books"), style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(Bosluk.s))
            LinearProgressIndicator(progress = { g.fraction }, modifier = Modifier.fillMaxWidth().height(8.dp))
            Spacer(Modifier.height(Bosluk.s))
            Text(goalLine(g), style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = { editing = true }) { Text(L.t("Hedefi değiştir", "Change goal")) }
        }
    }
    if (editing) {
        var text by remember { mutableStateOf(if (goal > 0) goal.toString() else "12") }
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text(L.t("Yıllık kitap hedefi", "Yearly book goal")) },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { v -> text = v.filter { it.isDigit() }.take(3) },
                    singleLine = true,
                    label = { Text(L.t("Kitap sayısı (0: hedef yok)", "Number of books (0: no goal)")) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            },
            confirmButton = {
                TextButton(onClick = { vm.setYearlyGoal(text.toIntOrNull() ?: 0); editing = false }) { Text(L.t("Kaydet", "Save")) }
            },
            dismissButton = { TextButton(onClick = { editing = false }) { Text(L.t("Vazgeç", "Cancel")) } },
        )
    }
}

private fun level(minutes: Int): Int = when {
    minutes <= 0 -> 0
    minutes < 10 -> 1
    minutes < 30 -> 2
    minutes < 60 -> 3
    else -> 4
}

internal fun weekdayName(d: DayOfWeek): String = d.getDisplayName(TextStyle.FULL, L.locale)

internal fun calendarSummary(c: Insights.Calendar): String = buildString {
    append(L.t("Son 12 ayda ${c.activeDays} okuma günü", "${c.activeDays} reading days in the last 12 months"))
    append(L.t(", en uzun seri ${c.longestStreak} gün", ", longest streak ${c.longestStreak} days"))
    c.bestWeekday?.let { append(L.t(", en çok ${weekdayName(it)} okuyorsun", ", you read most on ${weekdayName(it)}")) }
    c.bestHour?.let { append(L.t(", en verimli saatin %02d:00".format(it), ", your best hour is %02d:00".format(it))) }
    append('.')
}

@Composable
fun ReadingCalendarCard(vm: AppViewModel) {
    val state by vm.insights.collectAsStateWithLifecycle()
    val c = state?.calendar ?: return
    val empty = MaterialTheme.colorScheme.surfaceContainerHighest
    val full = MaterialTheme.colorScheme.primary
    val levels = listOf(empty, full.copy(alpha = 0.3f), full.copy(alpha = 0.5f), full.copy(alpha = 0.75f), full)
    val summary = calendarSummary(c)
    InsightCard(L.t("Okuma takvimi", "Reading calendar")) {
        val weeks = ((java.time.temporal.ChronoUnit.DAYS.between(c.start, c.end) / 7) + 1).toInt()
        Canvas(
            Modifier
                .fillMaxWidth()
                .aspectRatio(weeks / 7f)
                .semantics { contentDescription = summary },
        ) {
            val cell = size.width / weeks
            val gap = cell * 0.18f
            for (w in 0 until weeks) for (d in 0 until 7) {
                val day = c.start.plusDays((w * 7 + d).toLong())
                if (day.isAfter(c.end)) continue
                drawRoundRect(
                    color = levels[level(c.minutes[day] ?: 0)],
                    topLeft = Offset(w * cell, d * cell),
                    size = Size(cell - gap, cell - gap),
                    cornerRadius = CornerRadius(gap, gap),
                )
            }
        }
        Spacer(Modifier.height(Bosluk.s))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(L.t("Az", "Less"), style = MaterialTheme.typography.labelSmall)
            levels.forEach { col ->
                Spacer(Modifier.width(Bosluk.xs))
                Box(Modifier.size(12.dp).background(col, RoundedCornerShape(2.dp)))
            }
            Spacer(Modifier.width(Bosluk.xs))
            Text(L.t("Çok", "More"), style = MaterialTheme.typography.labelSmall)
        }
        Spacer(Modifier.height(Bosluk.s))
        Text(summary, style = MaterialTheme.typography.bodyMedium)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun YearsCard(vm: AppViewModel, onOpenYear: (Int) -> Unit) {
    val state by vm.insights.collectAsStateWithLifecycle()
    val years = state?.years.orEmpty()
    if (years.isEmpty()) return
    InsightCard(L.t("Yılım", "My year")) {
        val child = com.kitapkaydir.app.domain.Ages.isChild(vm.settings.collectAsStateWithLifecycle().value.ageRange)
        Text(
            if (child) L.t("Bir yılın okuma özetini aç ve galeriye kaydet.", "Open a year's reading summary and save it to your gallery.")
            else L.t("Bir yılın okuma özetini aç ve paylaş.", "Open and share a year's reading summary."),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Bosluk.s))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Bosluk.s)) {
            years.forEach { y -> OutlinedButton(onClick = { onOpenYear(y) }) { Text(L.t("$y yılım", "My $y")) } }
        }
    }
}

private fun hoursText(minutes: Int) =
    if (minutes < 60) L.t("$minutes dk", "$minutes min") else L.t("${minutes / 60} sa", "${minutes / 60} h")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YearScreen(vm: AppViewModel, year: Int, onBack: () -> Unit, onOpenBook: (String) -> Unit = {}) {
    val flow = remember(year) { vm.yearSummary(year) }
    val y by flow.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val child = com.kitapkaydir.app.domain.Ages.isChild(vm.settings.collectAsStateWithLifecycle().value.ageRange)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(L.t("$year yılım", "My $year")) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, L.t("Geri", "Back")) } },
                actions = {
                    val s = y
                    if (s != null && !s.isEmpty) {
                        if (child) {
                            IconButton(onClick = { saveToGallery(context, YearImage.render(s), "yilim") }) {
                                Icon(Icons.Filled.Download, L.t("Yılımı galeriye kaydet", "Save my year to gallery"))
                            }
                        } else {
                            IconButton(onClick = { runCatching { context.startActivity(YearImage.shareIntent(context, s)) } }) {
                                Icon(Icons.Filled.Share, L.t("Yılımı paylaş", "Share my year"))
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        val s = y ?: return@Scaffold
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Bosluk.kenar)
                .padding(bottom = Bosluk.xxl),
            verticalArrangement = Arrangement.spacedBy(Bosluk.l),
        ) {
            if (s.isEmpty) {
                Text(
                    L.t("$year yılında kaydedilmiş bir okuman yok. Kitap bitirdiğinde ya da okuma oturumu kaydettiğinde burası dolacak.", "No reading logged in $year. This fills up as you finish books or log reading sessions."),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(top = Bosluk.xl),
                )
                return@Column
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Bosluk.m)) {
                YearTile("${s.finished.size}", L.t("kitap bitirdin", "books finished"), Modifier.weight(1f))
                YearTile("${s.pages}", L.t("sayfa", "pages"), Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Bosluk.m)) {
                YearTile(hoursText(s.minutes), L.t("kitapla geçti", "with books"), Modifier.weight(1f))
                YearTile("${s.readingDays}", L.t("okuma günü", "reading days"), Modifier.weight(1f))
            }
            if (s.rereads > 0 || s.longestStreak > 1) {
                Text(
                    listOfNotNull(
                        s.longestStreak.takeIf { it > 1 }?.let { L.t("En uzun serin $it gün.", "Your longest streak was $it days.") },
                        s.rereads.takeIf { it > 0 }?.let { L.t("$it kitabı yeniden okudun.", "You reread $it books.") },
                    ).joinToString(" "),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            if (s.finished.isNotEmpty()) {
                InsightCard(L.t("Ay ay", "Month by month")) { MonthBars(s.perMonth) }
            }
            val highlights = listOfNotNull(
                s.favourite?.let { L.t("En sevdiğin", "Your favourite") to it },
                s.longest?.let { L.t("En uzun kitap", "Longest book") to it },
                s.fastest?.let { L.t("En hızlı bitirdiğin", "Finished fastest") to it },
            )
            if (highlights.isNotEmpty()) {
                InsightCard(L.t("Öne çıkanlar", "Highlights")) {
                    highlights.forEach { (label, f) ->
                        Column(Modifier.fillMaxWidth().padding(vertical = Bosluk.s)) {
                            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
                            Text("${f.book.title} · ${f.book.author}", style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            if (s.categories.isNotEmpty()) {
                InsightCard(L.t("Türler", "Genres")) { s.categories.forEach { (c, n) -> CountRow(Category.from(c).label, n) } }
            }
            if (s.authors.isNotEmpty()) {
                InsightCard(L.t("Yazarlar", "Authors")) { s.authors.forEach { (a, n) -> CountRow(a, n) } }
            }
            if (s.themes.isNotEmpty()) {
                InsightCard(L.t("Temalar", "Themes")) { s.themes.forEach { (t, n) -> CountRow(Themes.label(t), n) } }
            }
            if (s.finished.isNotEmpty()) {
                InsightCard(L.t("Bitirdiklerin", "Books you finished")) {
                    val fmt = java.time.format.DateTimeFormatter.ofPattern("d MMM", L.locale)
                    s.finished.asReversed().forEach { f ->
                        TextButton(onClick = { onOpenBook(f.book.id) }, modifier = Modifier.fillMaxWidth()) {
                            Text(
                                "${f.finishedOn.format(fmt)} · ${f.book.title}",
                                modifier = Modifier.fillMaxWidth(),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
            Text(
                L.t("Yalnızca bitirme tarihi bilinen okumalar sayılır; geçmişte okuduğun kitaplara tarih atanmaz.", "Only readings with a known finish date count; past reads get no invented date."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun YearTile(value: String, label: String, modifier: Modifier) {
    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Column(Modifier.padding(Bosluk.l)) {
            Text(value, style = MaterialTheme.typography.headlineMedium, maxLines = 1, color = MaterialTheme.colorScheme.onSecondaryContainer)
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
        }
    }
}

@Composable
private fun CountRow(label: String, n: Int) {
    Row(Modifier.fillMaxWidth().padding(vertical = Bosluk.xs)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("$n", style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun MonthBars(perMonth: IntArray) {
    val max = (perMonth.maxOrNull() ?: 0).coerceAtLeast(1)
    val months = (1..12).map { java.time.Month.of(it).getDisplayName(TextStyle.NARROW, L.locale) }
    val color: Color = MaterialTheme.colorScheme.primary
    Row(Modifier.fillMaxWidth().height(110.dp), horizontalArrangement = Arrangement.spacedBy(Bosluk.xs), verticalAlignment = Alignment.Bottom) {
        perMonth.forEachIndexed { i, n ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (n > 0) "$n" else "", style = MaterialTheme.typography.labelSmall)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height((70f * n / max).coerceAtLeast(2f).dp)
                        .background(if (n > 0) color else color.copy(alpha = 0.15f), RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)),
                )
                Text(months[i], style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
        }
    }
}
