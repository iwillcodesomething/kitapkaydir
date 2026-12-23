package com.kitapkaydir.app.ui.screens

import com.kitapkaydir.app.ui.theme.Bosluk

import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import com.kitapkaydir.app.ui.L
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kitapkaydir.app.data.ThemeMode
import com.kitapkaydir.app.ui.AppViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class SettingsDialog { GOAL, DAILY_GOAL, TIME, DELETE, SOURCES, PRIVACY, AGE }

private val settingsAgeRanges = listOf("7–12", "13–17", "18–24", "25–34", "35–44", "45–54", "55+")

/** Ayarlar (Yönerge v2, Bölüm 5.F). */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(vm: AppViewModel, onBack: () -> Unit, onRestartOnboarding: () -> Unit, onOpenGroups: () -> Unit = {}) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val habit by vm.habit.collectAsStateWithLifecycle()
    val dailyGoal by vm.dailyGoal.collectAsStateWithLifecycle()
    var dialog by remember { mutableStateOf<SettingsDialog?>(null) }
    // V8: korumaları gevşeten işlem (yaş bandını büyütmek, rehberi yeniden başlatmak) önce ebeveyn kapısından geçer.
    var gate by remember { mutableStateOf<Pair<com.kitapkaydir.app.domain.ParentGate.Question, () -> Unit>?>(null) }
    fun guarded(needed: Boolean, action: () -> Unit) {
        if (needed) gate = com.kitapkaydir.app.domain.ParentGate.question() to action else action()
    }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    fun write(uri: Uri?, produce: suspend () -> String, done: String) {
        if (uri == null) return
        scope.launch {
            val ok = runCatching {
                val text = produce()
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray(Charsets.UTF_8)) }
                }
            }.isSuccess
            snackbar.showSnackbar(if (ok) done else L.t("Dosya yazılamadı.", "Couldn't write the file."))
        }
    }

    val exportJson = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) {
        write(it, { vm.exportJson() }, L.t("Yedek kaydedildi.", "Backup saved."))
    }
    val exportCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) {
        write(it, { vm.exportCsv() }, L.t("Kitap listesi kaydedildi.", "Book list saved."))
    }
    // V5: geri yükleme her zaman önce "birleştir / yerine koy" sorusunu sorar (dosyadan ya da cihazdaki yedekten).
    var pendingImport by remember { mutableStateOf<(suspend () -> String)?>(null) }
    var backups by remember { mutableStateOf<List<com.kitapkaydir.app.data.LocalBackups.Entry>?>(null) }

    fun runImport(read: suspend () -> String, mode: com.kitapkaydir.app.data.LibraryRepository.ImportMode) {
        scope.launch {
            val message = try {
                val text = withContext(Dispatchers.IO) { read() }
                val n = vm.importJson(text, mode)
                L.t("$n kitap durumu geri yüklendi.", "$n book statuses restored.")
            } catch (e: IllegalArgumentException) {
                e.message ?: L.t("Dosya okunamadı.", "Couldn't read the file.")
            } catch (e: Exception) {
                L.t("Dosya okunamadı; kayıtların değişmedi.", "Couldn't read the file; your records are unchanged.")
            }
            snackbar.showSnackbar(message)
        }
    }

    val importJson = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        pendingImport = {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: error("okunamadı")
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(L.t("Ayarlar", "Settings")) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, L.t("Geri", "Back")) } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(bottom = Bosluk.xxl),
        ) {
            Group(L.t("Okuma alışkanlığı", "Reading habit"))
            Item(L.t("Haftalık hedef", "Weekly goal"), L.t("Haftada ${habit?.weeklyGoal ?: 5} gün", "${habit?.weeklyGoal ?: 5} days a week")) { dialog = SettingsDialog.GOAL }
            Item(L.t("Günlük hedef", "Daily goal"), com.kitapkaydir.app.ui.components.LoopTexts.goalLabel(dailyGoal)) { dialog = SettingsDialog.DAILY_GOAL }
            Item(
                L.t("Okuma anı", "Reading moment"),
                "${settings.momentAnchor}, ${settings.momentPlace.lowercase()} · " +
                    "%02d:%02d".format(settings.momentMinutes / 60, settings.momentMinutes % 60),
            ) { dialog = SettingsDialog.TIME }
            Toggle(L.t("Okuma anı hatırlatması", "Reading moment reminder"), L.t("Günde en fazla bir kez; o gün okuduysan gelmez.", "At most once a day; skipped if you've already read."), settings.remindersEnabled) { v ->
                vm.updateSettings { it.copy(remindersEnabled = v) }
            }
            Toggle(
                L.t("Okurken Rahatsız Etmeyin", "Do Not Disturb while reading"),
                L.t("Okuma oturumunda bildirimler sessize alınır, bitince eski haline döner.", "Notifications are silenced during a session and restored afterwards."),
                settings.dndDuringSession,
            ) { v ->
                val nm = context.getSystemService(android.app.NotificationManager::class.java)
                if (v && !nm.isNotificationPolicyAccessGranted) {
                    scope.launch { snackbar.showSnackbar(L.t("Açılan ekranda KitapKaydır'a Rahatsız Etmeyin izni ver.", "On the next screen, allow KitapKaydır to use Do Not Disturb.")) }
                    runCatching {
                        context.startActivity(
                            android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    }
                }
                vm.updateSettings { it.copy(dndDuringSession = v) }
            }
            Toggle(L.t("Haftalık özet", "Weekly summary"), L.t("Pazar akşamı haftanın kısa özeti.", "A short recap of your week on Sunday evening."), settings.weeklySummary) { v ->
                vm.updateSettings { it.copy(weeklySummary = v) }
            }

            Group(L.t("Görünüm", "Appearance"))
            Column(Modifier.padding(horizontal = Bosluk.kenar, vertical = Bosluk.s)) {
                Text(L.t("Tema", "Theme"), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(Bosluk.s))
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    val options = listOf(ThemeMode.SYSTEM to L.t("Sistem", "System"), ThemeMode.LIGHT to L.t("Açık", "Light"), ThemeMode.DARK to L.t("Koyu", "Dark"))
                    options.forEachIndexed { i, (mode, label) ->
                        SegmentedButton(
                            selected = settings.theme == mode,
                            onClick = { vm.updateSettings { it.copy(theme = mode) } },
                            shape = SegmentedButtonDefaults.itemShape(i, options.size),
                        ) { Text(label) }
                    }
                }
            }
            // V11.4: kapak görünümü (KARARLAR #95). Varsayılan kitabın kendi kapağı; yazılı kapakta kapak indirilmez.
            Column(Modifier.padding(horizontal = Bosluk.kenar, vertical = Bosluk.s)) {
                Text(L.t("Kapaklar", "Covers"), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(Bosluk.s))
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    val kapaklar = listOf(true to L.t("Kitabın kapağı", "Book's cover"), false to L.t("Yazılı kapak", "Typographic"))
                    kapaklar.forEachIndexed { i, (gercek, etiket) ->
                        SegmentedButton(
                            selected = settings.bookCovers == gercek,
                            onClick = { vm.updateSettings { it.copy(bookCovers = gercek) } },
                            shape = SegmentedButtonDefaults.itemShape(i, kapaklar.size),
                        ) { Text(etiket, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) }
                    }
                }
                Text(
                    L.t(
                        "Yazılı kapakta kapaklar indirilmez; her kitap türünün rengiyle, adı ve yazarıyla görünür.",
                        "With typographic covers nothing is downloaded; each book shows its title and author in its genre's colour.",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = Bosluk.xs),
                )
            }
            Column(Modifier.padding(horizontal = Bosluk.kenar, vertical = Bosluk.s)) {
                Text(L.t("Dil", "Language"), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(Bosluk.s))
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    val langs = listOf(null to L.t("Cihaz", "Device"), "tr" to "Türkçe", "en" to "English")
                    langs.forEachIndexed { i, (code, label) ->
                        SegmentedButton(
                            selected = settings.language == code,
                            onClick = { vm.updateSettings { it.copy(language = code) } },
                            shape = SegmentedButtonDefaults.itemShape(i, langs.size),
                        ) { Text(label) }
                    }
                }
            }
            Toggle(L.t("Animasyonları azalt", "Reduce animations"), L.t("Kart geçişleri daha sade olur.", "Card transitions become simpler."), settings.reduceMotion) { v ->
                vm.updateSettings { it.copy(reduceMotion = v) }
            }

            Group(L.t("Keşfet", "Discover"))
            Toggle(
                L.t("İnternetten yeni kitaplar", "New books from the internet"),
                L.t("Deste azaldığında ve aramada bulunamayan kitaplar için Open Library'den yeni eserler getirilir. Kişisel verin gönderilmez.", "When the deck runs low or a search finds nothing, new titles are fetched from Open Library. No personal data is sent."),
                settings.onlineDiscovery,
            ) { v -> vm.updateSettings { it.copy(onlineDiscovery = v) } }
            Column(Modifier.padding(horizontal = Bosluk.kenar, vertical = Bosluk.s)) {
                Text(L.t("Keşif molası", "Discovery break"), style = MaterialTheme.typography.titleMedium)
                Text(
                    L.t("Kaç kartta bir okumaya davet edilmek istersin?", "After how many cards should we invite you to read?"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(Bosluk.s))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Bosluk.s)) {
                    listOf(10, 20, 30, 40, 60).forEach { n ->
                        FilterChip(selected = settings.cardBreak == n, onClick = { vm.updateSettings { it.copy(cardBreak = n) } }, label = { Text("$n") })
                    }
                }
            }

            Group(L.t("Gizlilik ve veri", "Privacy and data"))
            Toggle(
                L.t("Önerilere anonim katkı", "Anonymous contribution to suggestions"),
                L.t("Okuma listen adın olmadan, toplu olarak önerileri iyileştirmek için kullanılır.", "Your reading list is used in aggregate, without your name, to improve suggestions."),
                settings.dataConsent,
            ) { v -> vm.updateSettings { it.copy(dataConsent = v) } }
            Item(
                L.t("Yaş aralığı", "Age range"),
                (settings.ageRange ?: L.t("Belirtilmedi", "Not set")) + " · " + L.t("içerik, paylaşım ve reklam buna göre ayarlanır", "content, sharing and ads follow this"),
            ) { dialog = SettingsDialog.AGE }
            Item(L.t("Okuma grupları", "Reading groups"), L.t("Arkadaşlarınla küçük, özel gruplar", "Small private groups with friends"), onClick = onOpenGroups)
            if (com.kitapkaydir.app.ads.Ads.privacyOptionsRequired()) {
                Item(L.t("Reklam gizlilik seçenekleri", "Ad privacy options"), null) {
                    (context as? android.app.Activity)?.let { com.kitapkaydir.app.ads.Ads.showPrivacyOptions(it) }
                }
            }
            Item(L.t("Yedek al (JSON)", "Back up (JSON)"), L.t("Durumların, notların ve okuma oturumların", "Your statuses, notes and reading sessions")) { exportJson.launch("kitapkaydir-yedek.json") }
            Item(L.t("Kitap listesini dışa aktar (CSV)", "Export book list (CSV)"), L.t("Tablo programlarında açılabilir", "Opens in spreadsheet apps")) { exportCsv.launch("kitapkaydir-liste.csv") }
            Item(L.t("Yedekten geri yükle", "Restore from backup"), L.t("Daha önce aldığın JSON yedeği", "A JSON backup you saved earlier")) { importJson.launch(arrayOf("application/json", "text/plain", "*/*")) }
            Item(L.t("Otomatik yedekler", "Automatic backups"), L.t("Telefonunda tutulan son 7 günün yedekleri", "Backups of the last 7 days kept on your phone")) {
                scope.launch { backups = vm.localBackups() }
            }
            Item(L.t("Tüm verilerimi sil", "Delete all my data"), L.t("Okuma geçmişin, notların ve ayarların kalıcı olarak silinir", "Your reading history, notes and settings are permanently deleted"), danger = true) {
                dialog = SettingsDialog.DELETE
            }

            Group(L.t("Hakkında", "About"))
            Item(L.t("İlk açılış rehberini yeniden göster", "Show the welcome guide again"), null) {
                guarded(com.kitapkaydir.app.domain.ParentGate.neededForRestart(settings.ageRange)) {
                    vm.updateSettings { it.copy(onboarded = false) }
                    onRestartOnboarding()
                }
            }
            val catalogVersion = vm.catalogVersion()
            val catalogDate = catalogVersion.toString().takeIf { it.length >= 8 }?.let { "${it.substring(6, 8)}.${it.substring(4, 6)}.${it.substring(0, 4)}" }
            Item(
                L.t("Kitap kataloğu", "Book catalog"),
                listOfNotNull(
                    catalogDate?.let { L.t("Sürüm: $it", "Version: $it") },
                    if (com.kitapkaydir.app.data.CatalogUpdater.enabled) L.t("Haftada bir Wi‑Fi'de güncellenir · dokun: şimdi denetle", "Updated weekly on Wi‑Fi · tap to check now") else null,
                ).joinToString(" · ").ifEmpty { null },
            ) {
                if (com.kitapkaydir.app.data.CatalogUpdater.enabled) {
                    scope.launch {
                        snackbar.showSnackbar(L.t("Katalog denetleniyor…", "Checking the catalog…"))
                        val r = com.kitapkaydir.app.data.CatalogUpdater.check(context, vm.repository)
                        snackbar.showSnackbar(
                            when (r) {
                                is com.kitapkaydir.app.data.CatalogUpdater.Result.Installed -> L.t("Katalog güncellendi: ${r.count} kitap.", "Catalog updated: ${r.count} books.")
                                com.kitapkaydir.app.data.CatalogUpdater.Result.UpToDate -> L.t("Katalog güncel.", "The catalog is up to date.")
                                else -> L.t("Şu an güncellenemedi; daha sonra yeniden denenecek.", "Couldn't update right now; we'll try again later.")
                            },
                        )
                    }
                }
            }
            // V9: geri bildirim (e-posta taslağı) ve isteğe bağlı çökme raporu. 13 yaş altında gösterilmez (V8: dış uygulama yok).
            if (!com.kitapkaydir.app.domain.Ages.isChild(settings.ageRange)) {
                val crashes = remember { com.kitapkaydir.app.diag.CrashLog.entries(context).size }
                Item(
                    L.t("Geri bildirim gönder", "Send feedback"),
                    if (crashes > 0) L.t("E-posta taslağı; son çökme kaydı da eklenir", "Email draft; the latest crash log is attached") else L.t("E-posta taslağı: cihaz ve sürüm bilgisi eklenir", "Email draft with device and version info"),
                ) {
                    val version = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "-"
                    runCatching {
                        context.startActivity(com.kitapkaydir.app.diag.CrashLog.feedbackIntent(context, com.kitapkaydir.app.BuildConfig.FEEDBACK_EMAIL, version, includeCrashes = crashes > 0))
                    }.onFailure { scope.launch { snackbar.showSnackbar(L.t("E-posta uygulaması bulunamadı.", "No email app found.")) } }
                }
                if (com.kitapkaydir.app.cloud.Cloud.available(context)) {
                    Toggle(
                        L.t("Çökme raporu gönder", "Send crash reports"),
                        L.t("Uygulama çökerse hata kaydı, cihaz modeli ve sürüm Google Firebase'e gönderilir.", "If the app crashes, the error log, device model and version are sent to Google Firebase."),
                        settings.crashReports,
                    ) { v -> vm.updateSettings { it.copy(crashReports = v) } }
                }
            }
            Item(L.t("Veri kaynakları ve lisanslar", "Data sources and licenses"), null) { dialog = SettingsDialog.SOURCES }
            Item(L.t("Gizlilik", "Privacy"), null) { dialog = SettingsDialog.PRIVACY }
            val version = remember {
                runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "-"
            }
            Text(
                "KitapKaydır $version",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = Bosluk.kenar, vertical = Bosluk.l),
            )
        }
    }

    when (dialog) {
        SettingsDialog.DAILY_GOAL -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text(L.t("Günlük hedef", "Daily goal")) },
            text = { com.kitapkaydir.app.ui.components.DailyGoalChooser(dailyGoal, onChoose = { vm.setDailyGoal(it) }) },
            confirmButton = { TextButton(onClick = { dialog = null }) { Text(L.t("Tamam", "Done")) } },
        )
        SettingsDialog.GOAL -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text(L.t("Haftalık hedef", "Weekly goal")) },
            text = {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Bosluk.s)) {
                    (1..7).forEach { d ->
                        FilterChip(
                            selected = habit?.weeklyGoal == d,
                            onClick = {
                                vm.setWeeklyGoal(d)
                                dialog = null
                            },
                            label = { Text(L.t("$d gün", "$d days")) },
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { dialog = null }) { Text(L.t("Kapat", "Close")) } },
        )
        SettingsDialog.TIME -> {
            val state = rememberTimePickerState(settings.momentMinutes / 60, settings.momentMinutes % 60, is24Hour = true)
            AlertDialog(
                onDismissRequest = { dialog = null },
                title = { Text(L.t("Okuma anı saati", "Reading moment time")) },
                text = { TimePicker(state = state) },
                confirmButton = {
                    TextButton(onClick = {
                        vm.updateSettings { it.copy(momentMinutes = state.hour * 60 + state.minute) }
                        dialog = null
                    }) { Text(L.t("Tamam", "OK")) }
                },
                dismissButton = { TextButton(onClick = { dialog = null }) { Text(L.t("Vazgeç", "Cancel")) } },
            )
        }
        SettingsDialog.DELETE -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text(L.t("Tüm veriler silinsin mi?", "Delete all data?")) },
            text = {
                Text(
                    L.t("Okuduğun kitaplar, notların, okuma oturumların, eklediğin kitaplar ve ayarların bu telefondan kalıcı olarak silinir. ", "Your read books, notes, reading sessions, added books and settings will be permanently deleted from this phone. ") +
                        L.t("Önce yedek almak isteyebilirsin. Bu işlem geri alınamaz.", "You may want to back up first. This can't be undone."),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    dialog = null
                    vm.deleteAllData { onRestartOnboarding() }
                }) { Text(L.t("Kalıcı olarak sil", "Delete permanently"), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text(L.t("Vazgeç", "Cancel")) } },
        )
        SettingsDialog.SOURCES -> InfoDialog(
            title = L.t("Veri kaynakları", "Data sources"),
            text = L.t("Kitap bilgileri Wikidata'dan (CC0 kamu malı lisansı) ve Open Library / Internet Archive'dan alınmıştır. ", "Book information comes from Wikidata (CC0 public domain) and Open Library / Internet Archive. ") +
                L.t("Kapak görselleri Open Library kapak sunucusundan yüklenir; bulunamadığında uygulamaya ait özgün kapak tasarımı gösterilir. ", "Cover images load from the Open Library covers server; when missing, the app's own original cover design is shown. ") +
                L.t("\"Okuyanlar bunu da okudu\" önerileri Open Library kullanıcılarının herkese açık okuma listelerinden (CC0) uygulama derlenirken çıkarılır; cihazında ağ kullanılmaz. ", "\"Readers also read\" suggestions are derived at build time from Open Library users' public reading lists (CC0); no network is used on your device. ") +
                L.t("Uygulama hiçbir kitap mağazasıyla resmî iş ortaklığı içinde değildir.", "The app has no official partnership with any bookstore."),
        ) { dialog = null }
        SettingsDialog.PRIVACY -> InfoDialog(
            title = L.t("Gizlilik", "Privacy"),
            text = privacySummary(com.kitapkaydir.app.domain.Ages.isChild(settings.ageRange)),
        ) { dialog = null }
        SettingsDialog.AGE -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text(L.t("Yaş aralığı", "Age range")) },
            text = {
                Column {
                    Text(
                        L.t("13 yaş altında yetişkin kitapları, paylaşım menüsü, internet araması ve reklam kapalıdır. Belirtilmezse 13–17 kuralları geçerlidir.", "Under 13: adult books, the share menu, online search and ads are off. If not set, the 13–17 rules apply."),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Spacer(Modifier.height(Bosluk.s))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(Bosluk.s)) {
                        (settingsAgeRanges + listOf<String?>(null)).forEach { a ->
                            FilterChip(
                                selected = settings.ageRange == a,
                                onClick = {
                                    guarded(com.kitapkaydir.app.domain.ParentGate.needed(settings.ageRange, a)) {
                                        vm.updateSettings { it.copy(ageRange = a) }
                                    }
                                    dialog = null
                                },
                                label = { Text(a ?: L.t("Belirtmek istemiyorum", "Prefer not to say")) },
                            )
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { dialog = null }) { Text(L.t("Kapat", "Close")) } },
        )
        null -> Unit
    }

    gate?.let { (q, action) ->
        var answer by remember(q) { mutableStateOf("") }
        var wrong by remember(q) { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { gate = null },
            title = { Text(L.t("Bu adımı bir yetişkin yapsın", "Ask an adult for this step")) },
            text = {
                Column {
                    Text(L.t("Devam etmek için soruyu yanıtla: ${q.a} × ${q.b} = ?", "Answer to continue: ${q.a} × ${q.b} = ?"))
                    Spacer(Modifier.height(Bosluk.s))
                    OutlinedTextField(
                        value = answer,
                        onValueChange = { v -> answer = v.filter { it.isDigit() }.take(4); wrong = false },
                        singleLine = true,
                        isError = wrong,
                        label = { Text(L.t("Yanıt", "Answer")) },
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                    )
                    if (wrong) Text(L.t("Yanıt doğru değil.", "That's not right."), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (com.kitapkaydir.app.domain.ParentGate.check(q, answer)) { gate = null; action() } else wrong = true
                }) { Text(L.t("Devam", "Continue")) }
            },
            dismissButton = { TextButton(onClick = { gate = null }) { Text(L.t("Vazgeç", "Cancel")) } },
        )
    }

    backups?.let { list ->
        AlertDialog(
            onDismissRequest = { backups = null },
            title = { Text(L.t("Otomatik yedekler", "Automatic backups")) },
            text = {
                Column {
                    if (list.isEmpty()) {
                        Text(L.t("Henüz yedek yok. Kitap durumu ya da okuma oturumu kaydettiğinde her gün kendiliğinden alınır.", "No backups yet. One is taken automatically each day once you save a book status or reading session."))
                    }
                    list.forEach { e ->
                        val kind = if (e.safety) L.t("Geri yükleme öncesi", "Before a restore") else e.label
                        Text(
                            "$kind · " + L.t("${e.statuses} kitap, ${e.sessions} oturum", "${e.statuses} books, ${e.sessions} sessions"),
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    backups = null
                                    pendingImport = { e.file.readText() }
                                }
                                .padding(vertical = Bosluk.m),
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { backups = null }) { Text(L.t("Kapat", "Close")) } },
        )
    }

    pendingImport?.let { read ->
        AlertDialog(
            onDismissRequest = { pendingImport = null },
            title = { Text(L.t("Nasıl geri yüklensin?", "How should it be restored?")) },
            text = {
                Text(
                    L.t(
                        "Birleştir: yedekteki kayıtlar eklenir, telefondakiler kalır. Yerine koy: telefondaki kayıtlar yedektekilerle değişir; önce bugünkü hâlin ayrıca yedeklenir.",
                        "Merge: the backup's records are added and the ones on your phone stay. Replace: your phone's records are swapped for the backup's; your current state is backed up first.",
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingImport = null
                    runImport(read, com.kitapkaydir.app.data.LibraryRepository.ImportMode.MERGE)
                }) { Text(L.t("Birleştir", "Merge")) }
            },
            dismissButton = {
                TextButton(onClick = {
                    pendingImport = null
                    runImport(read, com.kitapkaydir.app.data.LibraryRepository.ImportMode.REPLACE)
                }) { Text(L.t("Yerine koy", "Replace")) }
            },
        )
    }
}

@Composable
private fun InfoDialog(title: String, text: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        // V8: gizlilik özeti uzun; küçük ekranda ve büyük yazıda kaydırılabilir.
        text = { Text(text, Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())) },
        confirmButton = { TextButton(onClick = onDismiss) { Text(L.t("Tamam", "OK")) } },
    )
}

@Composable
private fun Group(title: String) {
    Column {
        Spacer(Modifier.height(Bosluk.l))
        Text(
            title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = Bosluk.kenar, vertical = Bosluk.s),
        )
    }
}

@Composable
private fun Item(title: String, subtitle: String?, danger: Boolean = false, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = Bosluk.kenar, vertical = Bosluk.m),
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            color = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        )
        if (subtitle != null) {
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    HorizontalDivider(Modifier.padding(horizontal = Bosluk.kenar), color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
private fun Toggle(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            // Satırın tamamı tek anahtar: TalkBack başlığı ve durumu birlikte okur (V4 erişilebilirlik).
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = Bosluk.kenar, vertical = Bosluk.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(Bosluk.m))
        Switch(checked = checked, onCheckedChange = null)
    }
    HorizontalDivider(Modifier.padding(horizontal = Bosluk.kenar), color = MaterialTheme.colorScheme.outlineVariant)
}

/**
 * V8: gizlilik politikasının (hosting/gizlilik.html, privacy.html) çevrim dışı özeti. Politikadaki maddelerle aynı;
 * `CocukGuvenligiTest` iki metnin anahtar maddelerini karşılaştırır.
 */
internal fun privacySummary(child: Boolean): String = listOf(
    L.t("Hesap gerekmez. Okuma geçmişin, notların, alıntıların, rafların, hedeflerin ve okuma tarihlerin yalnızca bu telefonda tutulur.", "No account needed. Your reading history, notes, quotes, shelves, goals and reading dates are kept only on this phone."),
    L.t("Günlük yedekler telefondaki uygulama alanındadır ve Android'in kendi yedeğine (Google hesabın) dahil olabilir; uygulamanın sunucusu yoktur.", "Daily backups are kept in the app's storage on this phone and may be part of Android's own backup (your Google account); the app has no server."),
    L.t("Barkod görüntüsü telefonda çözülür; saklanmaz ve gönderilmez.", "Barcode images are decoded on the phone; they are not stored or sent."),
    L.t("İnternet; kapak yüklemek, katalogda olmayan kitabı Open Library'de aramak ve kataloğu güncellemek için kullanılır. Bu isteklerde kişisel verin gönderilmez.", "The internet is used to load covers, search Open Library for books not in the catalog and update the catalog. No personal data is sent with these requests."),
    L.t("Okuma grubunda üyeler yalnızca takma adını ve bu haftaki okuma gün/dakikanı görür; gruplara yalnızca davet koduyla katılınır.", "In a reading group, members only see your nickname and this week's reading days/minutes; groups are joined only with an invite code."),
    L.t("Anonim katkıyı açarsan okuduğun katalog kitapları adın olmadan toplu olarak işlenir.", "If you turn on anonymous contribution, the catalog books you've read are processed in aggregate without your name."),
    L.t("Reklam (Önerilenler ve Kütüphanem): 13 yaş altında yok; yaş belirtilmemişse ve 13–17 yaşta kişiselleştirilmez. Okuma oturumunda reklam yoktur.", "Ads (For you and Library): none under 13; not personalized if no age is set or for ages 13–17. No ads during reading sessions."),
    if (child) {
        L.t("13 yaş altı korumaları açık: yetişkin kitapları, reklam, internet araması ve paylaşım menüsü kapalı; anonim katkı gönderilmez.", "Under-13 protections are on: adult books, ads, online search and the share menu are off; no anonymous contribution is sent.")
    } else {
        L.t("13 yaş altı seçilirse yetişkin kitapları, reklam, internet araması ve paylaşım menüsü kapanır.", "If under 13 is selected, adult books, ads, online search and the share menu turn off.")
    },
    L.t("Ayarlar → Tüm verilerimi sil, telefondaki kayıtları ve yedekleri, buluttaki grup üyeliklerini ve anonim katkıyı siler.", "Settings → Delete all my data removes records and backups on the phone and your group memberships and anonymous contribution in the cloud."),
).joinToString("\n\n")
