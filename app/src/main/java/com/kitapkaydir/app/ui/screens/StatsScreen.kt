package com.kitapkaydir.app.ui.screens

import com.kitapkaydir.app.ui.theme.Bosluk

import com.kitapkaydir.app.ui.L
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kitapkaydir.app.ui.AppViewModel
import com.kitapkaydir.app.ui.StatsState
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Okur kimliği istatistikleri (Yönerge v2, 5.D). Bilinmeyen okuma tarihleri için sahte tarih üretilmez. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(vm: AppViewModel, onBack: () -> Unit, onOpenYear: (Int) -> Unit = {}) {
    val s by vm.fullStats.collectAsStateWithLifecycle()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(L.t("Okur kimliğin", "Your reader identity")) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, L.t("Geri", "Back")) } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Bosluk.kenar)
                .padding(bottom = Bosluk.xxl),
            verticalArrangement = Arrangement.spacedBy(Bosluk.l),
        ) {
            // V9.3 boş durum: hiç kayıt yokken sıfırlarla dolu bir ekran yerine ne yapılacağı söylenir.
            if (s.readCount == 0 && s.readingDays == 0 && s.totalMinutes == 0) {
                com.kitapkaydir.app.ui.components.EmptyState(
                    icon = androidx.compose.material.icons.Icons.Filled.CheckCircle,
                    title = L.t("Okur kimliğin burada oluşacak", "Your reader identity will grow here"),
                    body = L.t(
                        "Okuduğun kitapları işaretleyip ilk okuma oturumunu başlattığında sayıların, türlerin ve haftaların burada belirir.",
                        "Mark the books you've read and start your first reading session; your numbers, genres and weeks will appear here.",
                    ),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Bosluk.m)) {
                Tile("${s.readCount}", L.t("kitap okudun", "books read"), Modifier.weight(1f))
                Tile("${s.readingDays}", L.t("okuma günü", "reading days"), Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Bosluk.m)) {
                Tile(hours(s.totalMinutes), L.t("kitapla geçen", "with books"), Modifier.weight(1f))
                Tile("${s.pagesTotal}", L.t("sayfa kaydettin", "pages logged"), Modifier.weight(1f))
            }
            // V7: yıllık hedef, okuma takvimi, "Yılım".
            YearlyGoalCard(vm)
            WeeksCard(s)
            ReadingCalendarCard(vm)
            YearsCard(vm, onOpenYear)
            if (s.categories.isNotEmpty()) {
                SectionCard(L.t("Okuduğun türler", "Genres you've read")) {
                    val max = s.categories.maxOf { it.second }.coerceAtLeast(1)
                    s.categories.forEach { (c, n) -> BarRow(c.label, n, max, Color(c.color)) }
                }
            }
            if (s.authors.isNotEmpty()) {
                SectionCard(L.t("En çok okuduğun yazarlar", "Your most-read authors")) {
                    val max = s.authors.maxOf { it.second }.coerceAtLeast(1)
                    s.authors.forEach { (a, n) -> BarRow(a, n, max, MaterialTheme.colorScheme.primary) }
                }
            }
            SectionCard(L.t("Kilometre taşları", "Milestones")) {
                s.milestones.forEach { m ->
                    Row(Modifier.padding(vertical = Bosluk.s), verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            if (m.achieved) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                            null,
                            tint = if (m.achieved) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.outline,
                        )
                        Spacer(Modifier.width(Bosluk.m))
                        Text(
                            m.title,
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (m.achieved) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Text(
                L.t("Okuma tarihini bilmediğin kitaplara tarih atanmaz; zaman grafikleri yalnızca kaydettiğin oturumlardan oluşur.", "Books without a known reading date get no date; time charts use only the sessions you log."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun hours(minutes: Int) = if (minutes < 60) L.t("$minutes dk", "$minutes min") else L.t("${minutes / 60} sa ${minutes % 60} dk", "${minutes / 60} h ${minutes % 60} min")

@Composable
private fun Tile(value: String, label: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(Bosluk.l)) {
            Text(value, style = MaterialTheme.typography.headlineMedium, maxLines = 1)
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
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

@Composable
private fun WeeksCard(s: StatsState) {
    val fmt = DateTimeFormatter.ofPattern("d.MM", L.locale)
    SectionCard(L.t("Son 8 hafta", "Last 8 weeks")) {
        Text(
            L.t("Haftalık okuma günleri · hedefin ${s.weeklyGoal} gün", "Reading days per week · goal ${s.weeklyGoal} days"),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Bosluk.m))
        // V9.3: dar ekranda ya da büyük yazıda tarih etiketleri sütuna sığmıyorsa altta iki haftada bir yazılır.
        val conf = androidx.compose.ui.platform.LocalConfiguration.current
        val sutun = (conf.screenWidthDp.coerceAtMost(840) - 2 * 20 - 2 * 16 - 7 * 8) / 8f
        val seyrek = sutun < 36f * conf.fontScale
        Row(
            Modifier
                .fillMaxWidth()
                .height(140.dp),
            horizontalArrangement = Arrangement.spacedBy(Bosluk.s),
            verticalAlignment = Alignment.Bottom,
        ) {
            s.weeks.forEach { (start, days) ->
                val met = days >= s.weeklyGoal
                Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .fillMaxHeight((days / 7f).coerceAtLeast(0.03f))
                                .background(
                                    if (met) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                                    RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp),
                                ),
                        )
                    }
                    Spacer(Modifier.height(Bosluk.xs))
                    Text("$days", style = MaterialTheme.typography.labelMedium)
                    if (!seyrek) {
                        Text(start.format(fmt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                }
            }
        }
        if (seyrek) {
            // Dar ekran / büyük yazı: iki haftalık sütun genişliğinde dört tarih (kesik tarih yok).
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Bosluk.s)) {
                s.weeks.filterIndexed { i, _ -> i % 2 == 0 }.forEach { (start, _) ->
                    Text(start.format(fmt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, modifier = Modifier.weight(1f))
                }
            }
        }
        Spacer(Modifier.height(Bosluk.s))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).background(MaterialTheme.colorScheme.tertiary, RoundedCornerShape(2.dp)))
            Spacer(Modifier.width(Bosluk.s))
            Text(L.t("Hedef tuttu", "Goal met"), style = MaterialTheme.typography.labelSmall)
            Spacer(Modifier.width(Bosluk.m))
            Box(Modifier.size(10.dp).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.55f), RoundedCornerShape(2.dp)))
            Spacer(Modifier.width(Bosluk.s))
            Text(L.t("Hedefin altında", "Below goal"), style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun BarRow(label: String, value: Int, max: Int, color: Color) {
    Column(Modifier.padding(vertical = Bosluk.xs)) {
        Row {
            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("$value", style = MaterialTheme.typography.labelLarge)
        }
        Spacer(Modifier.height(Bosluk.xs))
        Box(
            Modifier
                .fillMaxWidth()
                .height(8.dp)
                .background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(4.dp)),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(value / max.toFloat())
                    .height(8.dp)
                    .background(color, RoundedCornerShape(4.dp)),
            )
        }
    }
}
