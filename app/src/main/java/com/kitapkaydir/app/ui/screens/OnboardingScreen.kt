package com.kitapkaydir.app.ui.screens

import com.kitapkaydir.app.ui.theme.Bosluk

import com.kitapkaydir.app.ui.L
import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.semantics
import com.kitapkaydir.app.data.Category
import com.kitapkaydir.app.data.ReadingStatus
import com.kitapkaydir.app.data.Settings
import com.kitapkaydir.app.data.SwipeMode
import com.kitapkaydir.app.domain.Recommender
import com.kitapkaydir.app.ui.AppViewModel
import com.kitapkaydir.app.ui.components.BookCover
import com.kitapkaydir.app.ui.components.CoverSize
import com.kitapkaydir.app.ui.components.SwipeDeck
import java.time.LocalDate

private enum class Step { WELCOME, AGE, CATEGORIES, FAVORITES, ARCHIVE, REVEAL, GOAL, MOMENT, CONSENT, FIRST_BOOK }

private val ageRanges = listOf("7–12", "13–17", "18–24", "25–34", "35–44", "45–54", "55+")

private data class Anchor(val label: String, val minutes: Int)

private val anchors get() = listOf(
    Anchor(L.t("Sabah kahvesiyle", "With morning coffee"), 8 * 60),
    Anchor(L.t("İşe ya da okula giderken", "On the way to work or school"), 8 * 60 + 30),
    Anchor(L.t("Öğle arasında", "At lunch break"), 12 * 60 + 30),
    Anchor(L.t("Akşam yemeğinden sonra", "After dinner"), 20 * 60 + 30),
    Anchor(L.t("Yatmadan önce", "Before bed"), 22 * 60 + 30),
)

private val places get() = listOf(L.t("Evde", "At home"), L.t("Yatakta", "In bed"), L.t("Yolda", "On the go"), L.t("Kafede", "At a café"), L.t("Bahçede", "In the garden"))

/** İlk açılış akışı (Yönerge v2, 3.1). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(vm: AppViewModel, startStep: Int = 0, onDone: () -> Unit) {
    val current by vm.settings.collectAsStateWithLifecycle()
    // startStep yalnızca ekran görüntüsü taramasında kullanılır (her adımı ayrı çizmek için).
    var step by rememberSaveable { mutableStateOf(Step.entries[startStep.coerceIn(0, Step.entries.lastIndex)]) }
    var draft by remember { mutableStateOf(current) }
    var goal by rememberSaveable { mutableIntStateOf(0) }
    var dailyGoal by remember { mutableStateOf(com.kitapkaydir.habit.DailyGoal.DEFAULT) }

    fun next() {
        step = Step.entries[(step.ordinal + 1).coerceAtMost(Step.entries.lastIndex)]
    }

    BackHandler(enabled = step != Step.WELCOME) { step = Step.entries[step.ordinal - 1] }

    fun finish() {
        if (goal > 0) vm.setWeeklyGoal(goal)
        vm.setDailyGoal(dailyGoal)
        vm.setMode(SwipeMode.DISCOVER)
        vm.completeOnboarding { draft }
        onDone()
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (step != Step.WELCOME) {
            LinearProgressIndicator(
                progress = { step.ordinal / Step.entries.lastIndex.toFloat() },
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .padding(horizontal = Bosluk.xl, vertical = Bosluk.m),
            )
        }
        AnimatedContent(
            targetState = step,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            modifier = Modifier.weight(1f),
            label = "onboarding",
        ) { s ->
          // Tablet ve yatay ekranda satırlar ekran boyu uzamaz: içerik ortada, okunur genişlikte kalır.
          Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
           Box(Modifier.widthIn(max = 640.dp).fillMaxSize()) {
            when (s) {
                Step.WELCOME -> Welcome(onStart = ::next)
                Step.AGE -> Page(
                    title = L.t("Kaç yaşındasın?", "How old are you?"),
                    body = L.t("İsteğe bağlı. Okul yıllarında okuduğun kitapları daha isabetli tahmin etmemize yardım eder. Yalnızca telefonunda kalır.", "Optional. It helps us guess the books you read in school. It stays on your phone."),
                    primary = L.t("Devam", "Continue"),
                    onPrimary = ::next,
                    secondary = L.t("Atla", "Skip"),
                    onSecondary = {
                        draft = draft.copy(ageRange = null)
                        next()
                    },
                ) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(Bosluk.s), verticalArrangement = Arrangement.spacedBy(Bosluk.s)) {
                        ageRanges.forEach { a ->
                            FilterChip(selected = draft.ageRange == a, onClick = { draft = draft.copy(ageRange = a) }, label = { Text(a) })
                        }
                    }
                }
                Step.CATEGORIES -> Page(
                    title = L.t("Neleri okumayı seversin?", "What do you like to read?"),
                    body = L.t("Birkaç tane seç; sonra kaydırdıkça seni daha iyi tanıyacağız.", "Pick a few; we'll get to know you better as you swipe."),
                    primary = L.t("Devam", "Continue"),
                    onPrimary = ::next,
                ) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(Bosluk.s), verticalArrangement = Arrangement.spacedBy(Bosluk.s)) {
                        Category.entries.forEach { c ->
                            val selected = c.id in draft.categories
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    draft = draft.copy(categories = if (selected) draft.categories - c.id else draft.categories + c.id)
                                },
                                label = { Text(c.label) },
                            )
                        }
                    }
                }
                Step.FAVORITES -> FavoritesStep(vm, onDone = ::next)
                Step.ARCHIVE -> ArchiveStep(vm, draft.categories, draft.ageRange, onDone = ::next)
                Step.REVEAL -> RevealStep(vm, onNext = ::next)
                Step.GOAL -> Page(
                    title = L.t("Haftada kaç gün okumak istersin?", "How many days a week would you like to read?"),
                    body = L.t("Her gün olmak zorunda değil. Bir gün kaçırmak sorun değil; okudukça dinlenme günleri kazanırsın. Günlük hedefin yalnızca 1 sayfa ya da 5 dakika.", "It doesn't have to be every day. Missing a day is fine; you earn rest days as you read. Your daily goal is just 1 page or 5 minutes."),
                    primary = L.t("Devam", "Continue"),
                    onPrimary = ::next,
                    primaryEnabled = goal > 0,
                ) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(Bosluk.s)) {
                        (3..7).forEach { d ->
                            FilterChip(selected = goal == d, onClick = { goal = d }, label = { Text(L.t("$d gün", "$d days")) })
                        }
                    }
                    if (goal == 0) {
                        Spacer(Modifier.height(Bosluk.s))
                        Text(
                            L.t("Çoğu okur için 5 gün iyi bir başlangıç.", "5 days is a good start for most readers."),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    // V3: günlük hedef (varsayılan 10 dakika); Bugün ekranında halka olarak görünür.
                    Spacer(Modifier.height(Bosluk.kenar))
                    Text(L.t("Okuduğun günlerde ne kadar?", "How much on reading days?"), style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(Bosluk.s))
                    com.kitapkaydir.app.ui.components.DailyGoalChooser(dailyGoal, onChoose = { dailyGoal = it })
                }
                Step.MOMENT -> MomentStep(draft, onChange = { draft = it }, onNext = ::next)
                Step.CONSENT -> Page(
                    title = L.t("Önerileri birlikte iyileştirelim", "Let's improve suggestions together"),
                    body = L.t("İzin verirsen, hangi kitapları okuduğun adın ve hesabın olmadan, rastgele bir kimlikle toplu olarak işlenir. Böylece \"bunu okuyanlar şunu da sevdi\" önerileri herkes için daha isabetli olur. Notların, tarihlerin ve konumun asla gönderilmez. Bu ayarı istediğin an değiştirebilirsin.", "If you allow it, the books you've read are processed in aggregate under a random ID, without your name or account. That makes \"readers of this also liked\" suggestions better for everyone. Your notes, dates and location are never sent. You can change this anytime."),
                    primary = L.t("Devam", "Continue"),
                    onPrimary = ::next,
                ) {
                    // V9.3: satırın tamamı tek onay kutusu (etiketiyle birlikte okunur, 48dp).
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .toggleable(
                                value = draft.dataConsent,
                                role = Role.Checkbox,
                                onValueChange = { draft = draft.copy(dataConsent = it) },
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = draft.dataConsent, onCheckedChange = null, modifier = Modifier.padding(Bosluk.m))
                        Text(L.t("Anonim okuma verimle önerilere katkı vermek istiyorum", "I want to contribute my anonymous reading data to suggestions"), style = MaterialTheme.typography.bodyLarge)
                    }
                }
                Step.FIRST_BOOK -> FirstBookStep(vm, draft.categories, onDone = ::finish)
            }
           }
          }
        }
    }
}

@Composable
private fun Welcome(onStart: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(Bosluk.xl),
    ) {
        Spacer(Modifier.height(40.dp))
        Text("KitapKaydır", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(Bosluk.s))
        Text(L.t("Okuma alışkanlığını küçük adımlarla geri kazan.", "Win back your reading habit, one small step at a time."), style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(Bosluk.xxl))
        Promise(Icons.Filled.AutoStories, L.t("Önce ne kadar okuduğunu keşfet", "First, discover how much you've read"), L.t("Geçmişte okuduğun kitapları kaydırarak okur kimliğini gör.", "Swipe through books you've read and see your reader identity."))
        Promise(Icons.Filled.Spa, L.t("Günde 1 sayfa yeter", "One page a day is enough"), L.t("Büyük hedefler yerine kolayca tutturabileceğin küçük adımlar.", "Small steps you can actually keep, instead of big goals."))
        Promise(Icons.Filled.Favorite, L.t("Kaçırmak sorun değil", "Missing a day is fine"), L.t("Affedici seri ve dinlenme günleriyle suçluluk yok, devamlılık var.", "A forgiving streak and rest days: no guilt, just continuity."))
        Spacer(Modifier.height(40.dp))
        Button(onClick = onStart, modifier = Modifier.fillMaxWidth().height(56.dp)) { Text(L.t("Başlayalım", "Let's begin")) }
    }
}

@Composable
private fun Promise(icon: ImageVector, title: String, body: String) {
    Row(Modifier.padding(vertical = Bosluk.s)) {
        Box(
            Modifier
                .size(44.dp)
                .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, tint = MaterialTheme.colorScheme.onPrimaryContainer) }
        Spacer(Modifier.width(Bosluk.l))
        Column {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Page(
    title: String,
    body: String,
    primary: String,
    onPrimary: () -> Unit,
    primaryEnabled: Boolean = true,
    secondary: String? = null,
    onSecondary: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scroll = rememberScrollState()
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = Bosluk.xl),
    ) {
        Box(Modifier.weight(1f)) {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(scroll),
            ) {
                Spacer(Modifier.height(Bosluk.m))
                Text(title, style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(Bosluk.s))
                Text(body, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(Bosluk.kenar))
                content()
                Spacer(Modifier.height(Bosluk.m))
            }
            // İçerik ekrana sığmıyorsa alt kenar sert bir kesik gibi değil, solarak biter: aşağıda devamı olduğu
            // anlaşılır (Ekrem'in notu: "bir kısmı aşağıda kalıyor, yarısı görünüyor, garip duruyor").
            if (scroll.canScrollForward) {
                val bg = MaterialTheme.colorScheme.background
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(56.dp)
                        .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(bg.copy(alpha = 0f), bg.copy(alpha = 0.85f), bg))),
                )
            }
        }
        if (scroll.canScrollForward || scroll.canScrollBackward) androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(Modifier.fillMaxWidth().padding(vertical = Bosluk.m), verticalAlignment = Alignment.CenterVertically) {
            if (secondary != null && onSecondary != null) {
                TextButton(onClick = onSecondary) { Text(secondary) }
            }
            Spacer(Modifier.weight(1f))
            Button(onClick = onPrimary, enabled = primaryEnabled, modifier = Modifier.height(52.dp)) { Text(primary) }
        }
    }
}

@Composable
private fun ArchiveStep(vm: AppViewModel, categories: Set<String>, ageRange: String?, onDone: () -> Unit) {
    val lib by vm.library.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.setMode(SwipeMode.ARCHIVE) }
    val user = remember(lib) { lib.mapNotNull { it.user }.associateBy { it.bookId } }
    val restored by vm.restored.collectAsStateWithLifecycle()
    val undoDepth by vm.undoDepth.collectAsStateWithLifecycle()
    // Tüm katalog kullanılır: seçilen kategoriler önsel olarak öne alınır, okul klasikleri gibi diğer
    // raflardan okunanlar da yakalanır (motor her kaydırmada okurun kategorilerini kendisi öğrenir).
    // Her kaydırmada yeniden hesaplanır; ana iş parçacığında değil (R8 duman testinde ANR'nin kaynağıydı).
    val engineDeck by produceState(emptyList<com.kitapkaydir.app.data.Book>(), lib, categories, ageRange) {
        val all = lib.map { it.book }
        value = vm.hesapla { Recommender.archiveDeck(all, user, LocalDate.now().toEpochDay(), ageRange, categories).take(80) }
    }
    // Geri alınan kartlar, motor sırasından bağımsız olarak destenin en üstüne döner. Yeni deste gelene kadar
    // yanıtlanan kart eski destede kalmasın diye yanıtlananlar ayıklanır.
    val books = remember(engineDeck, restored, user) {
        vm.withRestored(engineDeck.filter { it.id !in user.keys }, user.keys)
    }
    val readCount = com.kitapkaydir.app.domain.Works.tekEser(lib.filter { it.status == ReadingStatus.READ }) { it.book }.size

    Column(Modifier.fillMaxSize().padding(horizontal = Bosluk.xs)) {
        Column(Modifier.padding(horizontal = Bosluk.kenar)) {
            Text(L.t("Hangilerini okudun?", "Which ones have you read?"), style = MaterialTheme.typography.headlineSmall)
            Text(
                L.t("Okuduysan sağa, okumadıysan sola kaydır. Yanlış kaydırırsan geri al.", "Swipe right if you've read it, left if not. Slipped? Undo."),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        SwipeDeck(
            books = books,
            allowVertical = false,
            onSwiped = { book, dir ->
                vm.swipe(book, if (dir.status == ReadingStatus.READ) ReadingStatus.READ else ReadingStatus.NOT_READ)
            },
            onOpen = {},
            modifier = Modifier.weight(1f).padding(top = Bosluk.s),
        )
        val rateCandidate by vm.rateCandidate.collectAsStateWithLifecycle()
        com.kitapkaydir.app.ui.components.QuickRateBar(rateCandidate, onRate = vm::quickRate)
        // Alt sıra: geri al (kaç adım geri gidilebileceği yazar) · okunan sayısı · bitir. Geri al başparmağa yakın.
        Row(Modifier.fillMaxWidth().padding(horizontal = Bosluk.l, vertical = Bosluk.m), verticalAlignment = Alignment.CenterVertically) {
            com.kitapkaydir.app.ui.components.UndoButton(undoDepth, onUndo = vm::undo)
            Text(
                if (readCount > 0) L.t("$readCount okundu", "$readCount read") else "",
                style = MaterialTheme.typography.titleSmall,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier.weight(1f).padding(horizontal = Bosluk.s),
            )
            Button(onClick = onDone, modifier = Modifier.height(52.dp)) { Text(L.t("Bitirdim", "Done")) }
        }
    }
}

@Composable
private fun RevealStep(vm: AppViewModel, onNext: () -> Unit) {
    val lib by vm.library.collectAsStateWithLifecycle()
    val read = com.kitapkaydir.app.domain.Works.tekEser(lib.filter { it.status == ReadingStatus.READ }) { it.book }
    Column(
        Modifier
            .fillMaxSize()
            .padding(Bosluk.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (read.isEmpty()) {
            Text(L.t("Sıfırdan başlamak da güzel", "Starting fresh is great too"), style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
            Spacer(Modifier.height(Bosluk.m))
            Text(
                L.t("Okur kimliğin bugün başlıyor. İlk sayfa en kıymetlisi.", "Your reader identity starts today. The first page is the most precious."),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Text(L.t("Şimdiye kadar", "So far you've read"), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("${read.size}", style = MaterialTheme.typography.displaySmall.copy(fontSize = MaterialTheme.typography.displaySmall.fontSize * 2), color = MaterialTheme.colorScheme.primary)
            Text(L.t("kitap okumuşsun", "books"), style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(Bosluk.kenar))
            // Kapaklar üst üste binmez (önceden -18dp bindirme başlıkları kesiyordu); dar ekranda 4 kapak.
            Row(horizontalArrangement = Arrangement.spacedBy(Bosluk.s)) {
                read.take(5).forEach { BookCover(it.book, Modifier.width(52.dp), size = CoverSize.Small, elevation = 3.dp) }
            }
            Spacer(Modifier.height(Bosluk.kenar))
            Text(
                L.t("Sen zaten bir okursun. Şimdi bu hikâyeyi küçük adımlarla sürdürelim.", "You're already a reader. Let's continue the story with small steps."),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(Bosluk.xxl))
        Button(onClick = onNext, modifier = Modifier.height(52.dp)) { Text(L.t("Devam", "Continue")) }
    }
}

/** Seçenek çipleri: geniş ekranda alt alta sarılır, alçak ekranda tek satırda yana kayar. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SecenekSatiri(alcak: Boolean, content: @Composable () -> Unit) {
    if (alcak) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(Bosluk.s),
        ) { content() }
    } else {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Bosluk.s)) { content() }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun MomentStep(draft: Settings, onChange: (Settings) -> Unit, onNext: () -> Unit) {
    var picker by remember { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) onChange(draft.copy(remindersEnabled = false))
        onNext()
    }
    val time = "%02d:%02d".format(draft.momentMinutes / 60, draft.momentMinutes % 60)

    Page(
        title = L.t("Ne zaman ve nerede okuyacaksın?", "When and where will you read?"),
        body = L.t("Günün bir anına bağlanan okuma, \"vakit bulunca\"dan iyi işler.", "Reading tied to a moment beats \"when I find time\"."),
        primary = L.t("Devam", "Continue"),
        onPrimary = {
            if (draft.remindersEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                permission.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                onNext()
            }
        },
    ) {
        // Kompakt düzen: söz kartı en üstte (seçtikçe canlı güncellenir), seçenekler altında; hatırlatma saati ayrı bir
        // "Saati değiştir" satırı yerine anahtarın yanındaki saate dokunarak değişir. Telefonda tamamı tek ekrana sığar.
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
            shape = MaterialTheme.shapes.large,
            modifier = Modifier.fillMaxWidth().testTag("okuma-sozu"),
        ) {
            Column(Modifier.padding(horizontal = Bosluk.l, vertical = Bosluk.s)) {
                Text(L.t("Okuma sözün", "Your reading promise"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
                Spacer(Modifier.height(Bosluk.xxs))
                Text(
                    L.t("${draft.momentAnchor}, ${draft.momentPlace.lowercase()} en az 1 sayfa okuyacağım.", "${draft.momentAnchor}, ${draft.momentPlace.lowercase()}, I'll read at least 1 page."),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }
        Spacer(Modifier.height(Bosluk.m))
        Text(L.t("Ne zaman?", "When?"), style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(Bosluk.xs))
        // V9.3: alçak ekranda (< 700dp) seçenekler tek satırda yana kayar; sayfa aşağı kaydırma istemez.
        val alcak = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < 700
        SecenekSatiri(alcak) {
            anchors.forEach { a ->
                FilterChip(
                    selected = draft.momentAnchor == a.label,
                    onClick = { onChange(draft.copy(momentAnchor = a.label, momentMinutes = a.minutes)) },
                    label = { Text(a.label) },
                )
            }
        }
        Spacer(Modifier.height(Bosluk.s))
        Text(L.t("Nerede?", "Where?"), style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(Bosluk.xs))
        SecenekSatiri(alcak) {
            places.forEach { p ->
                FilterChip(selected = draft.momentPlace == p, onClick = { onChange(draft.copy(momentPlace = p)) }, label = { Text(p) })
            }
        }
        Spacer(Modifier.height(Bosluk.s))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Schedule, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(Bosluk.s))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(L.t("Hatırlatma", "Reminder"), style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.width(Bosluk.s))
                    TextButton(
                        onClick = { picker = true },
                        enabled = draft.remindersEnabled,
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = Bosluk.s),
                        modifier = Modifier.testTag("saat"),
                    ) { Text(time, style = MaterialTheme.typography.titleMedium) }
                }
                Text(
                    L.t("Günde en çok bir kez; o gün okuduysan gelmez.", "At most once a day; skipped if you've read."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(Bosluk.s))
            Switch(
                checked = draft.remindersEnabled,
                onCheckedChange = { onChange(draft.copy(remindersEnabled = it)) },
                modifier = Modifier.semantics { contentDescription = L.t("Hatırlatma", "Reminder") },
            )
        }
    }

    if (picker) {
        val state = rememberTimePickerState(draft.momentMinutes / 60, draft.momentMinutes % 60, is24Hour = true)
        AlertDialog(
            onDismissRequest = { picker = false },
            confirmButton = {
                TextButton(onClick = {
                    onChange(draft.copy(momentMinutes = state.hour * 60 + state.minute))
                    picker = false
                }) { Text(L.t("Tamam", "OK")) }
            },
            dismissButton = { TextButton(onClick = { picker = false }) { Text(L.t("Vazgeç", "Cancel")) } },
            text = { TimePicker(state = state) },
        )
    }
}

/**
 * Soğuk başlangıç (V2): "En sevdiğin 1–3 kitabı ara". Seçilenler okudum + 5 yıldız olarak kaydedilir; tahmin ve öneri
 * motoru ilk ekrandan itibaren bu güçlü sinyalle çalışır. Atlanabilir.
 */
@Composable
private fun FavoritesStep(vm: AppViewModel, onDone: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var picked by remember { mutableStateOf(listOf<com.kitapkaydir.app.data.Book>()) }
    // Kitaplık ilk açılışta henüz toplanmıyor olabilir (StateFlow WhileSubscribed): burada toplanır ve yüklendikçe
    // arama yenilenir. Önceden library.value boş kalıyor, "1984" gibi aramalar hiç sonuç vermiyordu.
    val lib by vm.library.collectAsStateWithLifecycle()
    val results by produceState(emptyList<com.kitapkaydir.app.data.Book>(), query, lib) {
        val books = lib.map { it.book }
        value = vm.hesapla { vm.searchFavorites(query, books) }
    }
    Page(
        title = L.t("En sevdiğin kitaplar hangileri?", "Which books do you love most?"),
        body = L.t("1–3 kitap ara ve seç. Sana uygun kitapları bulmamıza en çok bunlar yardım eder.", "Search and pick 1–3 books. They help us most in finding books for you."),
        primary = if (picked.isEmpty()) L.t("Atla", "Skip") else L.t("Devam (${picked.size})", "Continue (${picked.size})"),
        onPrimary = onDone,
    ) {
        androidx.compose.material3.OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            singleLine = true,
            label = { Text(L.t("Kitap ya da yazar adı", "Book or author")) },
            modifier = Modifier.fillMaxWidth().testTag("fav-search"),
        )
        Spacer(Modifier.height(Bosluk.s))
        picked.forEach { b ->
            Row(Modifier.fillMaxWidth().padding(vertical = Bosluk.xxs), verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = true, onCheckedChange = { vm.markFavorite(b, false); picked = picked - b })
                Text(b.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (picked.size < 3) results.filter { r -> picked.none { it.id == r.id } }.forEach { b ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { vm.markFavorite(b, true); picked = picked + b; query = "" }
                    .padding(vertical = Bosluk.s)
                    .testTag("fav-" + b.id),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(b.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(b.author, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun FirstBookStep(vm: AppViewModel, categories: Set<String>, onDone: () -> Unit) {
    val starters by produceState(emptyList<com.kitapkaydir.app.domain.Recommendation>(), categories) {
        value = vm.hesapla { vm.onboardingStarters(categories) }
    }
    Page(
        title = L.t("İlk kitabını seç", "Pick your first book"),
        body = L.t("Kısa ve akıcı bir kitapla başlamak, devam etmeyi kolaylaştırır. Elindeki bir kitapla da başlayabilirsin.", "Starting with a short, gripping book makes it easier to keep going. You can also start with a book you already have."),
        primary = L.t("Elimdeki kitapla başlayacağım", "I'll start with my own book"),
        onPrimary = onDone,
    ) {
        starters.forEach { r ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = Bosluk.s)
                    .clickable {
                        vm.setStatus(r.book.id, ReadingStatus.READING)
                        onDone()
                    },
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                shape = MaterialTheme.shapes.large,
            ) {
                Row(Modifier.padding(Bosluk.m), verticalAlignment = Alignment.CenterVertically) {
                    BookCover(r.book, Modifier.width(56.dp), size = CoverSize.Small, elevation = 2.dp)
                    Spacer(Modifier.width(Bosluk.m))
                    Column(Modifier.weight(1f)) {
                        Text(r.book.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(r.book.author, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        r.book.pages?.let { Text(L.t("$it sayfa", "$it pages"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary) }
                    }
                    OutlinedButton(onClick = {
                        vm.setStatus(r.book.id, ReadingStatus.READING)
                        onDone()
                    }) { Text(L.t("Başla", "Start")) }
                }
            }
        }
    }
}
