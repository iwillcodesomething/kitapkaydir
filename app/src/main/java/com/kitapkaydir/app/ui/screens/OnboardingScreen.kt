package com.kitapkaydir.app.ui.screens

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
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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

private enum class Step { WELCOME, AGE, CATEGORIES, ARCHIVE, REVEAL, GOAL, MOMENT, CONSENT, FIRST_BOOK }

private val ageRanges = listOf("13–17", "18–24", "25–34", "35–44", "45–54", "55+")

private data class Anchor(val label: String, val minutes: Int)

private val anchors = listOf(
    Anchor("Sabah kahvesiyle", 8 * 60),
    Anchor("İşe ya da okula giderken", 8 * 60 + 30),
    Anchor("Öğle arasında", 12 * 60 + 30),
    Anchor("Akşam yemeğinden sonra", 20 * 60 + 30),
    Anchor("Yatmadan önce", 22 * 60 + 30),
)

private val places = listOf("Evde", "Yatakta", "Yolda", "Kafede", "Bahçede")

/** İlk açılış akışı (Yönerge v2, 3.1). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(vm: AppViewModel, onDone: () -> Unit) {
    val current by vm.settings.collectAsStateWithLifecycle()
    var step by rememberSaveable { mutableStateOf(Step.WELCOME) }
    var draft by remember { mutableStateOf(current) }
    var goal by rememberSaveable { mutableIntStateOf(0) }

    fun next() {
        step = Step.entries[(step.ordinal + 1).coerceAtMost(Step.entries.lastIndex)]
    }

    BackHandler(enabled = step != Step.WELCOME) { step = Step.entries[step.ordinal - 1] }

    fun finish() {
        if (goal > 0) vm.setWeeklyGoal(goal)
        vm.setMode(SwipeMode.DISCOVER)
        vm.completeOnboarding { draft }
        onDone()
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding(),
    ) {
        if (step != Step.WELCOME) {
            LinearProgressIndicator(
                progress = { step.ordinal / Step.entries.lastIndex.toFloat() },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 12.dp),
            )
        }
        AnimatedContent(
            targetState = step,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            modifier = Modifier.weight(1f),
            label = "onboarding",
        ) { s ->
            when (s) {
                Step.WELCOME -> Welcome(onStart = ::next)
                Step.AGE -> Page(
                    title = "Kaç yaşındasın?",
                    body = "İsteğe bağlı. Okul yıllarında okuduğun kitapları daha isabetli tahmin etmemize yardım eder. Yalnızca telefonunda kalır.",
                    primary = "Devam",
                    onPrimary = ::next,
                    secondary = "Atla",
                    onSecondary = {
                        draft = draft.copy(ageRange = null)
                        next()
                    },
                ) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ageRanges.forEach { a ->
                            FilterChip(selected = draft.ageRange == a, onClick = { draft = draft.copy(ageRange = a) }, label = { Text(a) })
                        }
                    }
                }
                Step.CATEGORIES -> Page(
                    title = "Neleri okumayı seversin?",
                    body = "Birkaç tane seç; sonra kaydırdıkça seni daha iyi tanıyacağız.",
                    primary = "Devam",
                    onPrimary = ::next,
                ) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                Step.ARCHIVE -> ArchiveStep(vm, draft.categories, onDone = ::next)
                Step.REVEAL -> RevealStep(vm, onNext = ::next)
                Step.GOAL -> Page(
                    title = "Haftada kaç gün okumak istersin?",
                    body = "Her gün olmak zorunda değil. Bir gün kaçırmak sorun değil; okudukça dinlenme günleri kazanırsın. Günlük hedefin yalnızca 1 sayfa ya da 5 dakika.",
                    primary = "Devam",
                    onPrimary = ::next,
                    primaryEnabled = goal > 0,
                ) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        (3..7).forEach { d ->
                            FilterChip(selected = goal == d, onClick = { goal = d }, label = { Text("$d gün") })
                        }
                    }
                    if (goal == 0) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "Çoğu okur için 5 gün iyi bir başlangıç.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Step.MOMENT -> MomentStep(draft, onChange = { draft = it }, onNext = ::next)
                Step.CONSENT -> Page(
                    title = "Önerileri birlikte iyileştirelim",
                    body = "İzin verirsen, hangi kitapları okuduğun adın ve hesabın olmadan, rastgele bir kimlikle toplu olarak işlenir. Böylece \"bunu okuyanlar şunu da sevdi\" önerileri herkes için daha isabetli olur. Notların, tarihlerin ve konumun asla gönderilmez. Bu ayarı istediğin an değiştirebilirsin.",
                    primary = "Devam",
                    onPrimary = ::next,
                ) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { draft = draft.copy(dataConsent = !draft.dataConsent) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = draft.dataConsent, onCheckedChange = { draft = draft.copy(dataConsent = it) })
                        Text("Anonim okuma verimle önerilere katkı vermek istiyorum", style = MaterialTheme.typography.bodyLarge)
                    }
                }
                Step.FIRST_BOOK -> FirstBookStep(vm, draft.categories, onDone = ::finish)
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
            .padding(28.dp),
    ) {
        Spacer(Modifier.height(40.dp))
        Text("KitapKaydır", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(8.dp))
        Text("Okuma alışkanlığını küçük adımlarla geri kazan.", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(32.dp))
        Promise(Icons.Filled.AutoStories, "Önce ne kadar okuduğunu keşfet", "Geçmişte okuduğun kitapları kaydırarak okur kimliğini gör.")
        Promise(Icons.Filled.Spa, "Günde 1 sayfa yeter", "Büyük hedefler yerine kolayca tutturabileceğin küçük adımlar.")
        Promise(Icons.Filled.Favorite, "Kaçırmak sorun değil", "Affedici seri ve dinlenme günleriyle suçluluk yok, devamlılık var.")
        Spacer(Modifier.height(40.dp))
        Button(onClick = onStart, modifier = Modifier.fillMaxWidth().height(56.dp)) { Text("Başlayalım") }
    }
}

@Composable
private fun Promise(icon: ImageVector, title: String, body: String) {
    Row(Modifier.padding(vertical = 10.dp)) {
        Box(
            Modifier
                .size(44.dp)
                .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, tint = MaterialTheme.colorScheme.onPrimaryContainer) }
        Spacer(Modifier.width(16.dp))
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
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
    ) {
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
        ) {
            Spacer(Modifier.height(16.dp))
            Text(title, style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(8.dp))
            Text(body, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(24.dp))
            content()
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            if (secondary != null && onSecondary != null) {
                TextButton(onClick = onSecondary) { Text(secondary) }
            }
            Spacer(Modifier.weight(1f))
            Button(onClick = onPrimary, enabled = primaryEnabled, modifier = Modifier.height(52.dp)) { Text(primary) }
        }
    }
}

@Composable
private fun ArchiveStep(vm: AppViewModel, categories: Set<String>, onDone: () -> Unit) {
    val lib by vm.library.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.setMode(SwipeMode.ARCHIVE) }
    val user = remember(lib) { lib.mapNotNull { it.user }.associateBy { it.bookId } }
    val books = remember(lib, categories) {
        val all = lib.map { it.book }
        val pool = if (categories.isEmpty()) all else all.filter { it.category in categories }
        Recommender.archiveDeck(pool, user, LocalDate.now().toEpochDay()).take(80)
    }
    val readCount = lib.count { it.status == ReadingStatus.READ }

    Column(Modifier.fillMaxSize().padding(horizontal = 4.dp)) {
        Column(Modifier.padding(horizontal = 20.dp)) {
            Text("Hangilerini okudun?", style = MaterialTheme.typography.headlineMedium)
            Text(
                "Okuduysan sağa, okumadıysan sola kaydır. İstediğin zaman bitirebilirsin.",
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
            modifier = Modifier.weight(1f).padding(top = 8.dp),
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (readCount > 0) "$readCount kitap okudun" else "Henüz kitap seçmedin",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            Button(onClick = onDone, modifier = Modifier.height(52.dp)) { Text("Bitirdim") }
        }
    }
}

@Composable
private fun RevealStep(vm: AppViewModel, onNext: () -> Unit) {
    val lib by vm.library.collectAsStateWithLifecycle()
    val read = lib.filter { it.status == ReadingStatus.READ }
    Column(
        Modifier
            .fillMaxSize()
            .padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (read.isEmpty()) {
            Text("Sıfırdan başlamak da güzel", style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
            Spacer(Modifier.height(12.dp))
            Text(
                "Okur kimliğin bugün başlıyor. İlk sayfa en kıymetlisi.",
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Text("Şimdiye kadar", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("${read.size}", style = MaterialTheme.typography.displaySmall.copy(fontSize = MaterialTheme.typography.displaySmall.fontSize * 2), color = MaterialTheme.colorScheme.primary)
            Text("kitap okumuşsun", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy((-18).dp)) {
                read.take(5).forEach { BookCover(it.book, Modifier.width(64.dp), size = CoverSize.Small) }
            }
            Spacer(Modifier.height(20.dp))
            Text(
                "Sen zaten bir okursun. Şimdi bu hikâyeyi küçük adımlarla sürdürelim.",
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(32.dp))
        Button(onClick = onNext, modifier = Modifier.height(52.dp)) { Text("Devam") }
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
        title = "Ne zaman ve nerede okuyacaksın?",
        body = "Okumayı günlük bir anına bağlamak, \"vakit bulunca\" demekten çok daha işe yarar.",
        primary = "Devam",
        onPrimary = {
            if (draft.remindersEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                permission.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                onNext()
            }
        },
    ) {
        Text("Ne zaman?", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            anchors.forEach { a ->
                FilterChip(
                    selected = draft.momentAnchor == a.label,
                    onClick = { onChange(draft.copy(momentAnchor = a.label, momentMinutes = a.minutes)) },
                    label = { Text(a.label) },
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Text("Nerede?", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            places.forEach { p ->
                FilterChip(selected = draft.momentPlace == p, onClick = { onChange(draft.copy(momentPlace = p)) }, label = { Text(p) })
            }
        }
        Spacer(Modifier.height(20.dp))
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
            shape = MaterialTheme.shapes.large,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(18.dp)) {
                Text("Okuma sözün", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSecondaryContainer)
                Spacer(Modifier.height(6.dp))
                Text(
                    "${draft.momentAnchor}, ${draft.momentPlace.lowercase()} en az 1 sayfa okuyacağım.",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Schedule, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("Hatırlatma: $time", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Günde en fazla bir kez; o gün okuduysan gelmez.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = draft.remindersEnabled, onCheckedChange = { onChange(draft.copy(remindersEnabled = it)) })
        }
        TextButton(onClick = { picker = true }) { Text("Saati değiştir") }
    }

    if (picker) {
        val state = rememberTimePickerState(draft.momentMinutes / 60, draft.momentMinutes % 60, is24Hour = true)
        AlertDialog(
            onDismissRequest = { picker = false },
            confirmButton = {
                TextButton(onClick = {
                    onChange(draft.copy(momentMinutes = state.hour * 60 + state.minute))
                    picker = false
                }) { Text("Tamam") }
            },
            dismissButton = { TextButton(onClick = { picker = false }) { Text("Vazgeç") } },
            text = { TimePicker(state = state) },
        )
    }
}

@Composable
private fun FirstBookStep(vm: AppViewModel, categories: Set<String>, onDone: () -> Unit) {
    val starters = remember(categories) { vm.onboardingStarters(categories) }
    Page(
        title = "İlk kitabını seç",
        body = "Kısa ve akıcı bir kitapla başlamak, devam etmeyi kolaylaştırır. Elindeki bir kitapla da başlayabilirsin.",
        primary = "Elimdeki kitapla başlayacağım",
        onPrimary = onDone,
    ) {
        starters.forEach { r ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp)
                    .clickable {
                        vm.setStatus(r.book.id, ReadingStatus.READING)
                        onDone()
                    },
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                shape = MaterialTheme.shapes.large,
            ) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    BookCover(r.book, Modifier.width(56.dp), size = CoverSize.Small, elevation = 2.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(r.book.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(r.book.author, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        r.book.pages?.let { Text("$it sayfa", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary) }
                    }
                    OutlinedButton(onClick = {
                        vm.setStatus(r.book.id, ReadingStatus.READING)
                        onDone()
                    }) { Text("Başla") }
                }
            }
        }
    }
}
