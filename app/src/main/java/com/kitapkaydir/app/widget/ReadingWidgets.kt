package com.kitapkaydir.app.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.Button
import androidx.glance.ButtonDefaults
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.kitapkaydir.app.AppLinks
import com.kitapkaydir.app.KitapKaydirApp
import com.kitapkaydir.app.domain.WidgetState
import com.kitapkaydir.app.ui.L
import com.kitapkaydir.habit.GoalUnit
import java.time.LocalDate
import androidx.glance.color.ColorProvider as DayNight

/**
 * Ana ekran widget'ları (V3, madde 2). İki boyut: küçük (2×1) seri + bugünkü durum; orta (4×2) tipografik kapak,
 * ilerleme çubuğu ve "Oku" düğmesi. Tüm veri cihazdadır; ağ ve kapak görseli kullanılmaz.
 */
internal object WidgetColors {
    val surface = DayNight(day = Color(0xFFFBF6EE), night = Color(0xFF1A1F22))
    val onSurface = DayNight(day = Color(0xFF22262A), night = Color(0xFFE7E2D9))
    val muted = DayNight(day = Color(0xFF6B6F73), night = Color(0xFFA9AEB2))
    val primary = DayNight(day = Color(0xFF1F4E5F), night = Color(0xFF9BCBDA))
    val onPrimary = DayNight(day = Color(0xFFFFFFFF), night = Color(0xFF0B2A35))
    val done = DayNight(day = Color(0xFF3C8D5A), night = Color(0xFF8FD3A5))
    val track = DayNight(day = Color(0xFFE3DACB), night = Color(0xFF2C3337))
}

/** Widget metinleri: arayüzle aynı L.t düzeni. */
object WidgetTexts {
    fun streak(s: WidgetState): String =
        if (s.freshWeek) L.t("Yeni hafta", "New week")
        else L.t("${s.streakWeeks} hafta", if (s.streakWeeks == 1) "1 week" else "${s.streakWeeks} weeks")

    fun streakLabel(s: WidgetState): String =
        if (s.freshWeek) L.t("taze başlangıç", "fresh start") else L.t("seri", "streak")

    fun today(s: WidgetState): String = when {
        s.goalMet -> "✓ " + L.t("Bugün tamam", "Done today")
        s.unit == GoalUnit.PAGES -> L.t("${s.remaining} sayfa kaldı", if (s.remaining == 1) "1 page to go" else "${s.remaining} pages to go")
        else -> L.t("${s.remaining} dk kaldı", "${s.remaining} min to go")
    }

    fun progress(s: WidgetState): String = when {
        s.currentPage != null && s.totalPages != null -> L.t("Sayfa ${s.currentPage}/${s.totalPages}", "Page ${s.currentPage}/${s.totalPages}")
        s.currentPage != null -> L.t("Sayfa ${s.currentPage}", "Page ${s.currentPage}")
        else -> L.t("Bugünkü hedef", "Today's goal")
    }

    fun read(): String = L.t("Oku", "Read")
    fun noBook(): String = L.t("Bugün bir kitap seç", "Pick a book today")

    /** Tipografik kapak için baş harfler (en fazla 2). */
    fun initials(title: String?): String =
        title.orEmpty().split(' ', '-', '’', '\'').filter { it.isNotBlank() && it.first().isLetterOrDigit() }
            .take(2).joinToString("") { it.first().uppercase() }.ifEmpty { "K" }
}

@Composable
fun SmallWidgetContent(state: WidgetState, open: Action) {
    Row(
        modifier = GlanceModifier.fillMaxSize().cornerRadius(20.dp).background(WidgetColors.surface)
            .padding(horizontal = 14.dp, vertical = 8.dp).clickable(open),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = GlanceModifier.defaultWeight()) {
            Text(
                WidgetTexts.streak(state),
                style = TextStyle(color = WidgetColors.primary, fontSize = 20.sp, fontWeight = FontWeight.Bold),
                maxLines = 1,
            )
            Text(WidgetTexts.streakLabel(state), style = TextStyle(color = WidgetColors.muted, fontSize = 11.sp), maxLines = 1)
        }
        Spacer(GlanceModifier.width(8.dp))
        Text(
            WidgetTexts.today(state),
            style = TextStyle(
                color = if (state.goalMet) WidgetColors.done else WidgetColors.onSurface,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.End,
            ),
            maxLines = 2,
        )
    }
}

@Composable
fun MediumWidgetContent(state: WidgetState, read: Action, open: Action) {
    val cover = state.coverColor?.let { ColorProvider(Color(it)) } ?: WidgetColors.primary
    Row(
        modifier = GlanceModifier.fillMaxSize().cornerRadius(24.dp).background(WidgetColors.surface).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Tipografik kapak: kategori rengi ve baş harfler (görsel indirilmez).
        Box(
            modifier = GlanceModifier.width(64.dp).fillMaxHeight().cornerRadius(10.dp).background(cover).clickable(open),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                WidgetTexts.initials(state.bookTitle),
                style = TextStyle(color = ColorProvider(Color.White), fontSize = 22.sp, fontWeight = FontWeight.Bold),
            )
        }
        Spacer(GlanceModifier.width(12.dp))
        Column(modifier = GlanceModifier.defaultWeight().fillMaxHeight()) {
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    WidgetTexts.streak(state),
                    style = TextStyle(color = WidgetColors.primary, fontSize = 13.sp, fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    modifier = GlanceModifier.defaultWeight(),
                )
                Text(
                    WidgetTexts.today(state),
                    style = TextStyle(color = if (state.goalMet) WidgetColors.done else WidgetColors.muted, fontSize = 12.sp),
                    maxLines = 1,
                )
            }
            Spacer(GlanceModifier.height(4.dp))
            Text(
                state.bookTitle ?: WidgetTexts.noBook(),
                style = TextStyle(color = WidgetColors.onSurface, fontSize = 16.sp, fontWeight = FontWeight.Bold),
                maxLines = 2,
            )
            if (state.bookAuthor != null) {
                Text(state.bookAuthor, style = TextStyle(color = WidgetColors.muted, fontSize = 12.sp), maxLines = 1)
            }
            Spacer(GlanceModifier.defaultWeight())
            LinearProgressIndicator(
                progress = state.bookPercent?.let { it / 100f } ?: state.goalProgress,
                modifier = GlanceModifier.fillMaxWidth().height(6.dp),
                color = WidgetColors.primary,
                backgroundColor = WidgetColors.track,
            )
            Spacer(GlanceModifier.height(6.dp))
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    WidgetTexts.progress(state) + (state.bookPercent?.let { L.t(" · %$it", " · $it%") } ?: ""),
                    style = TextStyle(color = WidgetColors.muted, fontSize = 12.sp),
                    maxLines = 1,
                    modifier = GlanceModifier.defaultWeight(),
                )
                Button(
                    text = WidgetTexts.read(),
                    onClick = read,
                    colors = ButtonDefaults.buttonColors(backgroundColor = WidgetColors.primary, contentColor = WidgetColors.onPrimary),
                )
            }
        }
    }
}

/** Küçük widget: dokununca uygulama açılır. Üretim ve testler aynı gövdeyi kullanır. */
@Composable
fun SmallWidget(state: WidgetState) {
    SmallWidgetContent(state, actionStartActivity(AppLinks.openIntent(LocalContext.current)))
}

/** Orta widget: "Oku" doğrudan okuma oturumunu açar (V3 ölçüt 5). */
@Composable
fun MediumWidget(state: WidgetState) {
    val ctx = LocalContext.current
    MediumWidgetContent(
        state,
        read = actionStartActivity(AppLinks.readIntent(ctx, state.bookId)),
        open = actionStartActivity(AppLinks.openIntent(ctx)),
    )
}

/** Uygulamadaki güncel durumu okur (yalnızca yerel veritabanı). */
private suspend fun loadState(context: Context): WidgetState {
    val app = context.applicationContext as? KitapKaydirApp ?: return WidgetState.EMPTY
    return runCatching { app.repository.widgetState(LocalDate.now()) }.getOrDefault(WidgetState.EMPTY)
}

class SmallReadingWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Single

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val state = loadState(context)
        provideContent { SmallWidget(state) }
    }
}

class MediumReadingWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Single

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val state = loadState(context)
        provideContent { MediumWidget(state) }
    }
}

class SmallReadingWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SmallReadingWidget()
}

class MediumReadingWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MediumReadingWidget()
}

/** Oturum bitince ve gece yarısı çağrılır. */
object Widgets {
    suspend fun refresh(context: Context) {
        runCatching { SmallReadingWidget().updateAll(context) }
        runCatching { MediumReadingWidget().updateAll(context) }
    }
}
