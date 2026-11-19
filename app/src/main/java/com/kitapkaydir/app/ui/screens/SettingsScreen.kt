package com.kitapkaydir.app.ui.screens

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

private enum class SettingsDialog { GOAL, TIME, DELETE, SOURCES, PRIVACY }

/** Ayarlar (Yönerge v2, Bölüm 5.F). */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(vm: AppViewModel, onBack: () -> Unit, onRestartOnboarding: () -> Unit) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val habit by vm.habit.collectAsStateWithLifecycle()
    var dialog by remember { mutableStateOf<SettingsDialog?>(null) }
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
            snackbar.showSnackbar(if (ok) done else "Dosya yazılamadı.")
        }
    }

    val exportJson = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) {
        write(it, { vm.exportJson() }, "Yedek kaydedildi.")
    }
    val exportCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) {
        write(it, { vm.exportCsv() }, "Kitap listesi kaydedildi.")
    }
    val importJson = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val message = try {
                val text = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
                } ?: error("okunamadı")
                "${vm.importJson(text)} kitap durumu geri yüklendi."
            } catch (e: IllegalArgumentException) {
                e.message ?: "Dosya okunamadı."
            } catch (e: Exception) {
                "Dosya okunamadı."
            }
            snackbar.showSnackbar(message)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Ayarlar") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri") } },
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
                .padding(bottom = 32.dp),
        ) {
            Group("Okuma alışkanlığı")
            Item("Haftalık hedef", "Haftada ${habit?.weeklyGoal ?: 5} gün") { dialog = SettingsDialog.GOAL }
            Item(
                "Okuma anı",
                "${settings.momentAnchor}, ${settings.momentPlace.lowercase()} · " +
                    "%02d:%02d".format(settings.momentMinutes / 60, settings.momentMinutes % 60),
            ) { dialog = SettingsDialog.TIME }
            Toggle("Okuma anı hatırlatması", "Günde en fazla bir kez; o gün okuduysan gelmez.", settings.remindersEnabled) { v ->
                vm.updateSettings { it.copy(remindersEnabled = v) }
            }
            Toggle(
                "Okurken Rahatsız Etmeyin",
                "Okuma oturumunda bildirimler sessize alınır, bitince eski haline döner.",
                settings.dndDuringSession,
            ) { v ->
                val nm = context.getSystemService(android.app.NotificationManager::class.java)
                if (v && !nm.isNotificationPolicyAccessGranted) {
                    scope.launch { snackbar.showSnackbar("Açılan ekranda KitapKaydır'a Rahatsız Etmeyin izni ver.") }
                    runCatching {
                        context.startActivity(
                            android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    }
                }
                vm.updateSettings { it.copy(dndDuringSession = v) }
            }
            Toggle("Haftalık özet", "Pazar akşamı haftanın kısa özeti.", settings.weeklySummary) { v ->
                vm.updateSettings { it.copy(weeklySummary = v) }
            }

            Group("Görünüm")
            Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                Text("Tema", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    val options = listOf(ThemeMode.SYSTEM to "Sistem", ThemeMode.LIGHT to "Açık", ThemeMode.DARK to "Koyu")
                    options.forEachIndexed { i, (mode, label) ->
                        SegmentedButton(
                            selected = settings.theme == mode,
                            onClick = { vm.updateSettings { it.copy(theme = mode) } },
                            shape = SegmentedButtonDefaults.itemShape(i, options.size),
                        ) { Text(label) }
                    }
                }
            }
            Toggle("Animasyonları azalt", "Kart geçişleri daha sade olur.", settings.reduceMotion) { v ->
                vm.updateSettings { it.copy(reduceMotion = v) }
            }

            Group("Keşfet")
            Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                Text("Keşif molası", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Kaç kartta bir okumaya davet edilmek istersin?",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(10, 20, 30, 40, 60).forEach { n ->
                        FilterChip(selected = settings.cardBreak == n, onClick = { vm.updateSettings { it.copy(cardBreak = n) } }, label = { Text("$n") })
                    }
                }
            }

            Group("Gizlilik ve veri")
            Toggle(
                "Önerilere anonim katkı",
                "Okuma listen adın olmadan, toplu olarak önerileri iyileştirmek için kullanılır.",
                settings.dataConsent,
            ) { v -> vm.updateSettings { it.copy(dataConsent = v) } }
            Item("Yedek al (JSON)", "Durumların, notların ve okuma oturumların") { exportJson.launch("kitapkaydir-yedek.json") }
            Item("Kitap listesini dışa aktar (CSV)", "Tablo programlarında açılabilir") { exportCsv.launch("kitapkaydir-liste.csv") }
            Item("Yedekten geri yükle", "Daha önce aldığın JSON yedeği") { importJson.launch(arrayOf("application/json", "text/plain", "*/*")) }
            Item("Tüm verilerimi sil", "Okuma geçmişin, notların ve ayarların kalıcı olarak silinir", danger = true) {
                dialog = SettingsDialog.DELETE
            }

            Group("Hakkında")
            Item("İlk açılış rehberini yeniden göster", null) {
                vm.updateSettings { it.copy(onboarded = false) }
                onRestartOnboarding()
            }
            Item("Veri kaynakları ve lisanslar", null) { dialog = SettingsDialog.SOURCES }
            Item("Gizlilik", null) { dialog = SettingsDialog.PRIVACY }
            val version = remember {
                runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "-"
            }
            Text(
                "KitapKaydır $version",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            )
        }
    }

    when (dialog) {
        SettingsDialog.GOAL -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text("Haftalık hedef") },
            text = {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    (1..7).forEach { d ->
                        FilterChip(
                            selected = habit?.weeklyGoal == d,
                            onClick = {
                                vm.setWeeklyGoal(d)
                                dialog = null
                            },
                            label = { Text("$d gün") },
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { dialog = null }) { Text("Kapat") } },
        )
        SettingsDialog.TIME -> {
            val state = rememberTimePickerState(settings.momentMinutes / 60, settings.momentMinutes % 60, is24Hour = true)
            AlertDialog(
                onDismissRequest = { dialog = null },
                title = { Text("Okuma anı saati") },
                text = { TimePicker(state = state) },
                confirmButton = {
                    TextButton(onClick = {
                        vm.updateSettings { it.copy(momentMinutes = state.hour * 60 + state.minute) }
                        dialog = null
                    }) { Text("Tamam") }
                },
                dismissButton = { TextButton(onClick = { dialog = null }) { Text("Vazgeç") } },
            )
        }
        SettingsDialog.DELETE -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text("Tüm veriler silinsin mi?") },
            text = {
                Text(
                    "Okuduğun kitaplar, notların, okuma oturumların, eklediğin kitaplar ve ayarların bu telefondan kalıcı olarak silinir. " +
                        "Önce yedek almak isteyebilirsin. Bu işlem geri alınamaz.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    dialog = null
                    vm.deleteAllData { onRestartOnboarding() }
                }) { Text("Kalıcı olarak sil", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text("Vazgeç") } },
        )
        SettingsDialog.SOURCES -> InfoDialog(
            title = "Veri kaynakları",
            text = "Kitap bilgileri Wikidata'dan (CC0 kamu malı lisansı) ve Open Library / Internet Archive'dan alınmıştır. " +
                "Kapak görselleri Open Library kapak sunucusundan yüklenir; bulunamadığında uygulamaya ait özgün kapak tasarımı gösterilir. " +
                "Uygulama hiçbir kitap mağazasıyla resmî iş ortaklığı içinde değildir.",
        ) { dialog = null }
        SettingsDialog.PRIVACY -> InfoDialog(
            title = "Gizlilik",
            text = "Okuma geçmişin, notların ve ayarların yalnızca bu telefonda tutulur. Hesap gerektirmez. " +
                "İnternet yalnızca kitap kapaklarını yüklemek ve katalogda olmayan bir kitabın ISBN'ini sorgulamak için kullanılır. " +
                "Anonim katkıyı açarsan okuduğun kitapların listesi adın olmadan toplu olarak işlenir. " +
                "Ayrıntılı gizlilik politikası Google Play sürümüyle birlikte yayımlanacaktır.",
        ) { dialog = null }
        null -> Unit
    }
}

@Composable
private fun InfoDialog(title: String, text: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Tamam") } },
    )
}

@Composable
private fun Group(title: String) {
    Column {
        Spacer(Modifier.height(16.dp))
        Text(
            title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun Item(title: String, subtitle: String?, danger: Boolean = false, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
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
    HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
private fun Toggle(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onChange(!checked) }
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
    HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = MaterialTheme.colorScheme.outlineVariant)
}
