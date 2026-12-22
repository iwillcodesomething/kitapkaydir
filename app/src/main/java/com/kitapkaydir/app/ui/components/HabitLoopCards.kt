package com.kitapkaydir.app.ui.components

import com.kitapkaydir.app.ui.theme.Bosluk

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Celebration
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kitapkaydir.app.domain.HabitLoopState
import com.kitapkaydir.app.ui.L
import com.kitapkaydir.habit.DailyGoal
import com.kitapkaydir.habit.GoalUnit
import com.kitapkaydir.habit.WeeklyReport
import com.kitapkaydir.habit.WeeklyTip
import java.time.format.DateTimeFormatter

/** V3 metinleri: hedef, haftalık özet, mezuniyet, geri dönüş. */
object LoopTexts {
    fun unit(goal: DailyGoal, n: Int = goal.amount): String =
        if (goal.unit == GoalUnit.MINUTES) L.t("$n dk", "$n min") else L.t("$n sayfa", if (n == 1) "1 page" else "$n pages")

    fun goalLabel(goal: DailyGoal): String =
        L.t("Günde ${unit(goal)}", "${unit(goal)} a day")

    fun remaining(loop: HabitLoopState): String =
        if (loop.goalMet) L.t("Bugünkü hedef tamam ✓", "Today's goal is done ✓")
        else L.t("${unit(loop.dailyGoal, loop.remaining)} kaldı", "${unit(loop.dailyGoal, loop.remaining)} to go")

    fun tip(tip: WeeklyTip): String = when (tip) {
        WeeklyTip.START_SMALL -> L.t("Bu hafta tek hedef: bir gün 1 sayfa. Gerisi kendiliğinden gelir.", "One goal this week: 1 page on one day. The rest will follow.")
        WeeklyTip.ADD_ONE_DAY -> L.t("Bu hafta okuma anına bir gün daha eklemeyi dene.", "This week, try adding one more day at your reading moment.")
        WeeklyTip.LONGER_SESSIONS -> L.t("Ritmin güzel. Oturumları 5 dakika uzatmayı dene.", "Nice rhythm. Try stretching sessions by 5 minutes.")
        WeeklyTip.KEEP_RHYTHM -> L.t("Aynı ritimle devam: aynı saat, aynı köşe.", "Keep the same rhythm: same time, same spot.")
    }

    fun range(r: WeeklyReport): String {
        val f = DateTimeFormatter.ofPattern("d MMM", L.locale)
        return "${r.weekStart.format(f)} – ${r.weekEnd.format(f)}"
    }
}

/** Bugünkü hedef halkası (V3, madde 1). */
@Composable
fun GoalRing(progress: Float, modifier: Modifier = Modifier, track: Color, fill: Color, strokeWidth: Float = 14f) {
    Canvas(modifier) {
        val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Round)
        val inset = strokeWidth / 2
        val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
        drawArc(track, -90f, 360f, false, Offset(inset, inset), arcSize, style = stroke)
        if (progress > 0f) drawArc(fill, -90f, 360f * progress.coerceIn(0f, 1f), false, Offset(inset, inset), arcSize, style = stroke)
    }
}

@Composable
fun GoalRingCard(loop: HabitLoopState, onEdit: () -> Unit, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth().padding(horizontal = Bosluk.kenar).clickable(onClick = onEdit),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Row(Modifier.padding(Bosluk.l), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(84.dp), contentAlignment = Alignment.Center) {
                GoalRing(
                    progress = loop.progress,
                    modifier = Modifier.size(84.dp),
                    track = MaterialTheme.colorScheme.outlineVariant,
                    fill = if (loop.goalMet) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                    strokeWidth = 22f,
                )
                val done = if (loop.dailyGoal.unit == GoalUnit.MINUTES) loop.todayMinutes else loop.todayPages
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("$done", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("/ ${LoopTexts.unit(loop.dailyGoal)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.width(Bosluk.l))
            Column(Modifier.weight(1f)) {
                Text(L.t("Bugünkü hedef", "Today's goal"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(LoopTexts.goalLabel(loop.dailyGoal), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(Bosluk.xs))
                Text(
                    LoopTexts.remaining(loop),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (loop.goalMet) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(Bosluk.s))
                Text(
                    L.t(
                        "Bu hafta hedefe ulaşılan gün: ${loop.goalWeek.daysMet}/${loop.goalWeek.weeklyDays}",
                        "Goal days this week: ${loop.goalWeek.daysMet}/${loop.goalWeek.weeklyDays}",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** 5 / 10 / 20 dakika ya da sayfa seçimi (ilk açılış ve Ayarlar). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DailyGoalChooser(selected: DailyGoal, onChoose: (DailyGoal) -> Unit) {
    Column {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Bosluk.s)) {
            FilterChip(selected = selected.unit == GoalUnit.MINUTES, onClick = { onChoose(selected.copy(unit = GoalUnit.MINUTES)) }, label = { Text(L.t("Dakika", "Minutes")) })
            FilterChip(selected = selected.unit == GoalUnit.PAGES, onClick = { onChoose(selected.copy(unit = GoalUnit.PAGES)) }, label = { Text(L.t("Sayfa", "Pages")) })
        }
        Spacer(Modifier.height(Bosluk.s))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Bosluk.s)) {
            DailyGoal.OPTIONS.forEach { n ->
                FilterChip(
                    selected = selected.amount == n,
                    onClick = { onChoose(selected.copy(amount = n)) },
                    label = { Text(LoopTexts.unit(selected, n)) },
                )
            }
        }
    }
}

/** Pazartesi gösterilen haftalık özet (V3, madde 5). */
@Composable
fun WeeklySummaryCard(report: WeeklyReport, onShare: () -> Unit, onDismiss: () -> Unit, modifier: Modifier = Modifier, saveOnly: Boolean = false) {
    Card(
        modifier = modifier.fillMaxWidth().padding(horizontal = Bosluk.kenar),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Column(Modifier.padding(Bosluk.kenar)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(L.t("Geçen haftan", "Your last week"), style = MaterialTheme.typography.titleLarge)
                    Text(LoopTexts.range(report), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.75f))
                }
                IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, L.t("Kapat", "Close")) }
            }
            Spacer(Modifier.height(Bosluk.m))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Stat("${report.minutes}", L.t("dakika", "minutes"))
                Stat("${report.pages}", L.t("sayfa", "pages"))
                Stat("${report.readingDays}/${report.weeklyGoal}", L.t("gün", "days"))
                Stat("${report.streakWeeks}", L.t("hafta seri", "wk streak"))
            }
            Spacer(Modifier.height(Bosluk.m))
            Text(L.t("Bu hafta için tek öneri", "One tip for this week"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f))
            Text(LoopTexts.tip(report.tip), style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.height(Bosluk.m))
            // V8: 13 yaş altında paylaşım sayfası yok, yalnızca galeriye kaydetme.
            OutlinedButton(onClick = onShare) {
                Icon(if (saveOnly) Icons.Filled.Download else Icons.Filled.Share, null)
                Spacer(Modifier.width(Bosluk.s))
                Text(if (saveOnly) L.t("Galeriye kaydet", "Save to gallery") else L.t("Paylaş", "Share"))
            }
        }
    }
}

@Composable
private fun Stat(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}

/** 66. okuma günü kutlaması (V3, madde 6). */
@Composable
fun GraduationCard(totalDays: Int, onClose: () -> Unit, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth().padding(horizontal = Bosluk.kenar),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
    ) {
        Column(Modifier.padding(Bosluk.kenar)) {
            Icon(Icons.Filled.Celebration, null, tint = MaterialTheme.colorScheme.onTertiaryContainer, modifier = Modifier.size(36.dp))
            Spacer(Modifier.height(Bosluk.s))
            Text(L.t("$totalDays okuma günü: mezun oldun!", "$totalDays reading days: you've graduated!"), style = MaterialTheme.typography.titleLarge)
            Text(
                L.t(
                    "Okumak artık günlerinin doğal bir parçası. Bundan sonra seri geri planda; okuma günlerin öne çıkıyor.",
                    "Reading is now a natural part of your days. From here on the streak steps back and your reading days take the stage.",
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.height(Bosluk.m))
            Button(onClick = onClose) { Text(L.t("Teşekkürler", "Thanks")) }
        }
    }
}

/** 7+ gün aradan sonra suçlamasız dönüş: kaldığın yerden devam ya da yeni hafta (V3, madde 6). */
@Composable
fun WelcomeBackCard(
    days: Int,
    bookTitle: String?,
    onContinue: () -> Unit,
    onShortBook: () -> Unit,
    onNewWeek: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth().padding(horizontal = Bosluk.kenar),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(Modifier.padding(Bosluk.kenar)) {
            Text(L.t("Tekrar hoş geldin", "Welcome back"), style = MaterialTheme.typography.titleLarge)
            Text(
                L.t(
                    "Son okumanın üzerinden $days gün geçti; hayat bazen böyle. Kitabın ve okuma günlerin seni bekliyor.",
                    "It's been $days days since your last read; life happens. Your book and your reading days are waiting.",
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.height(Bosluk.m))
            Button(onClick = onContinue, modifier = Modifier.fillMaxWidth()) {
                Text(if (bookTitle != null) L.t("Kaldığın yerden devam: $bookTitle", "Pick up where you left off: $bookTitle") else L.t("Kaldığın yerden devam", "Pick up where you left off"))
            }
            OutlinedButton(onClick = onNewWeek, modifier = Modifier.fillMaxWidth()) { Text(L.t("Yeni bir hafta başlat", "Start a new week")) }
            TextButton(onClick = onShortBook, modifier = Modifier.fillMaxWidth()) { Text(L.t("Kısa bir kitapla başla", "Start with a short book")) }
        }
    }
}
