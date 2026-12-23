package com.kitapkaydir.app

import com.kitapkaydir.app.ui.L
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.LocalLibrary
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.LocalLibrary
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import kotlinx.coroutines.flow.first
import com.kitapkaydir.app.ui.AppViewModel
import com.kitapkaydir.app.ui.screens.AddBookScreen
import com.kitapkaydir.app.ui.screens.OnboardingScreen
import com.kitapkaydir.app.ui.screens.SettingsScreen
import com.kitapkaydir.app.ui.screens.StatsScreen
import com.kitapkaydir.app.data.ThemeMode
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kitapkaydir.app.ui.screens.BookDetailScreen
import com.kitapkaydir.app.ui.screens.DiscoverScreen
import com.kitapkaydir.app.ui.screens.LibraryScreen
import com.kitapkaydir.app.ui.screens.RecommendationsScreen
import com.kitapkaydir.app.ui.screens.SessionScreen
import com.kitapkaydir.app.ui.screens.TodayScreen
import com.kitapkaydir.app.ui.theme.KitapKaydirTheme

class MainActivity : ComponentActivity() {
    /** V3: widget'tan gelen "Oku" isteği (okuma oturumu rotası); işlenince null olur. */
    private val pendingRoute = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        AppLinks.routeFor(intent)?.let { pendingRoute.value = it }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) pendingRoute.value = AppLinks.routeFor(intent)
        val repository = (application as KitapKaydirApp).repository
        // Reklam onayı ve SDK yalnızca ilk açılış rehberi bittikten sonra (rehberin üstüne form açılmasın).
        if (repository.prefs.settings.value.onboarded) {
            // V8: yaş bandına göre (domain/AdPolicy). 13 yaş altında SDK hiç başlamaz.
            com.kitapkaydir.app.ads.Ads.start(this, repository.prefs.settings.value.ageRange)
        }
        setContent {
            val vm: AppViewModel = viewModel(
                factory = viewModelFactory { initializer { AppViewModel(repository, cloudAvailable = com.kitapkaydir.app.cloud.Cloud.available(this@MainActivity)) } },
            )
            val settings by vm.settings.collectAsStateWithLifecycle()
            androidx.compose.runtime.LaunchedEffect(settings.ageRange) { com.kitapkaydir.app.ads.Ads.updateAge(settings.ageRange) }
            val dark = when (settings.theme) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            L.override = settings.language
            KitapKaydirTheme(darkTheme = dark) {
              androidx.compose.runtime.CompositionLocalProvider(
                  com.kitapkaydir.app.ui.components.LocalKitapKapagi provides settings.bookCovers,
              ) {
                // Dil değişince tüm arayüz yeni dille yeniden kurulur.
                val route by pendingRoute.collectAsStateWithLifecycle()
                key(settings.language) {
                    AppRoot(
                        vm,
                        startOnboarding = !settings.onboarded,
                        pendingRoute = route,
                        onRouteHandled = { pendingRoute.value = null },
                    )
                }
                // V5: kayıt yokken cihazda iyi bir yedek varsa (bozulma ya da silinme sonrası) geri yükleme önerilir.
                androidx.compose.runtime.LaunchedEffect(Unit) { vm.checkRestoreOffer() }
                val offer by vm.restoreOffer.collectAsStateWithLifecycle()
                offer?.let { RestoreOfferDialog(it, onAnswer = vm::answerRestoreOffer) }
              }
            }
        }
    }
}

private enum class Tab(
    val route: String,
    private val trLabel: String,
    private val enLabel: String,
    val selectedIcon: ImageVector,
    val icon: ImageVector,
) {
    TODAY("today", "Bugün", "Today", Icons.Filled.WbSunny, Icons.Outlined.WbSunny),
    DISCOVER("discover", "Keşfet", "Discover", Icons.Filled.Style, Icons.Outlined.Style),
    RECS("recs", "Önerilenler", "For you", Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome),
    LIBRARY("library", "Kütüphanem", "Library", Icons.Filled.LocalLibrary, Icons.Outlined.LocalLibrary),
    ;

    val label: String get() = L.t(trLabel, enLabel)
}

private fun NavHostController.switchTab(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

@Composable
internal fun AppRoot(
    vm: AppViewModel,
    startOnboarding: Boolean,
    pendingRoute: String? = null,
    onRouteHandled: () -> Unit = {},
) {
    val nav = rememberNavController()
    // V3: widget'taki "Oku" doğrudan okuma oturumunu açar (ilk açılış rehberi bitmişse).
    androidx.compose.runtime.LaunchedEffect(pendingRoute) {
        if (pendingRoute != null && !startOnboarding) {
            // Soğuk açılışta NavHost grafiği henüz kurulmamış olabilir: ilk ekran oluşana kadar bekle.
            nav.currentBackStackEntryFlow.first()
            nav.navigate(pendingRoute) { launchSingleTop = true }
            onRouteHandled()
        }
    }
    val start = remember { if (startOnboarding) "onboarding" else Tab.TODAY.route }
    val backStack by nav.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val showBar = Tab.entries.any { it.route == currentRoute }
    // V4 uyarlanabilir düzen: ≥ 600dp (tablet, yatay geniş ekran) alt çubuk yerine yan gezinme rayı.
    val wide = LocalConfiguration.current.screenWidthDp >= WIDE_DP

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (showBar && !wide) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                    Tab.entries.forEach { tab ->
                        val selected = currentRoute == tab.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = { nav.switchTab(tab.route) },
                            icon = { Icon(if (selected) tab.selectedIcon else tab.icon, contentDescription = null) },
                            label = { Text(tab.label) },
                        )
                    }
                }
            }
        },
    ) { padding ->
      Row(
          Modifier
              .fillMaxSize()
              .padding(padding)
              .consumeWindowInsets(padding),
      ) {
        if (showBar && wide) {
            NavigationRail(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxHeight().statusBarsPadding(),
            ) {
                Spacer(Modifier.height(12.dp))
                Tab.entries.forEach { tab ->
                    val selected = currentRoute == tab.route
                    NavigationRailItem(
                        selected = selected,
                        onClick = { nav.switchTab(tab.route) },
                        icon = { Icon(if (selected) tab.selectedIcon else tab.icon, contentDescription = null) },
                        label = { Text(tab.label) },
                    )
                }
            }
        }
        NavHost(
            navController = nav,
            startDestination = start,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        ) {
            composable(Tab.TODAY.route) {
                TabContainer { TodayScreen(
                    vm = vm,
                    onOpenSettings = { nav.navigate("settings") },
                    onOpenGroups = { nav.navigate("groups") },
                    onStartSession = { id -> nav.navigate("session/${id ?: "none"}") },
                    onOpenBook = { nav.navigate("book/$it") },
                    onFindBook = { nav.switchTab(Tab.RECS.route) },
                ) }
            }
            composable(Tab.DISCOVER.route) {
                TabContainer { DiscoverScreen(
                    vm = vm,
                    onOpenBook = { nav.navigate("book/$it") },
                    onGoRead = { nav.switchTab(Tab.TODAY.route) },
                ) }
            }
            composable(Tab.RECS.route) {
                TabContainer { RecommendationsScreen(
                    vm = vm,
                    onOpenBook = { nav.navigate("book/$it") },
                    onDiscover = { nav.switchTab(Tab.DISCOVER.route) },
                    onAudit = { nav.navigate("denetim") },
                ) }
            }
            composable("denetim") {
                WideLimit { com.kitapkaydir.app.ui.screens.OneriDenetimiScreen(vm = vm, onBack = { nav.popBackStack() }) }
            }
            composable(Tab.LIBRARY.route) {
                TabContainer {
                    LibraryScreen(
                        vm = vm,
                        onOpenBook = { nav.navigate("book/$it") },
                        onAddBook = { nav.navigate("add") },
                        onOpenStats = { nav.navigate("stats") },
                    )
                }
            }
            composable("onboarding") {
                OnboardingScreen(vm) {
                    nav.navigate(Tab.TODAY.route) { popUpTo(0) { inclusive = true } }
                }
            }
            composable("settings") {
                WideLimit { SettingsScreen(
                    vm = vm,
                    onBack = { nav.popBackStack() },
                    onRestartOnboarding = { nav.navigate("onboarding") { popUpTo(0) { inclusive = true } } },
                    onOpenGroups = { nav.navigate("groups") },
                ) }
            }
            composable("groups") {
                WideLimit { com.kitapkaydir.app.ui.screens.GroupsScreen(
                    vm = vm,
                    onBack = { nav.popBackStack() },
                    onOpenGroup = { nav.navigate("group/$it") },
                ) }
            }
            composable(
                "group/{id}",
                arguments = listOf(navArgument("id") { type = NavType.StringType }),
            ) { entry ->
                WideLimit { com.kitapkaydir.app.ui.screens.GroupDetailScreen(
                    vm = vm,
                    groupId = entry.arguments?.getString("id").orEmpty(),
                    onBack = { nav.popBackStack() },
                ) }
            }
            composable("stats") {
                WideLimit { StatsScreen(vm = vm, onBack = { nav.popBackStack() }, onOpenYear = { nav.navigate("yil/$it") }) }
            }
            composable("yil/{year}") { entry ->
                WideLimit { com.kitapkaydir.app.ui.screens.YearScreen(
                    vm = vm,
                    year = entry.arguments?.getString("year")?.toIntOrNull() ?: java.time.LocalDate.now().year,
                    onBack = { nav.popBackStack() },
                    onOpenBook = { nav.navigate("book/$it") },
                ) }
            }
            composable("add") {
                WideLimit { AddBookScreen(
                    vm = vm,
                    onBack = { nav.popBackStack() },
                    onOpenBook = { id ->
                        nav.navigate("book/$id") { popUpTo("add") { inclusive = true } }
                    },
                ) }
            }
            composable(
                "book/{id}",
                arguments = listOf(navArgument("id") { type = NavType.StringType }),
            ) { entry ->
                val id = entry.arguments?.getString("id").orEmpty()
                WideLimit { BookDetailScreen(
                    vm = vm,
                    bookId = id,
                    onBack = { nav.popBackStack() },
                    onStartSession = { nav.navigate("session/$it") },
                    onOpenBook = { nav.navigate("book/$it") },
                ) }
            }
            composable(
                "session/{id}",
                arguments = listOf(navArgument("id") { type = NavType.StringType }),
            ) { entry ->
                val id = entry.arguments?.getString("id")?.takeIf { it != "none" }
                SessionScreen(vm = vm, bookId = id, onClose = { nav.popBackStack() })
            }
        }
      }
    }
}

/** Geniş ekran eşiği (Material "orta" pencere sınıfı başlangıcı). */
internal const val WIDE_DP = 600

/** Tablette okunabilir satır uzunluğu için içerik genişliği sınırı. */
private val CONTENT_MAX_WIDTH = 840.dp

@Composable
private fun TabContainer(content: @Composable () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        // Telefonda tam genişlik; tablette içerik ortada ve en çok 840dp (V4: uyarlanabilir düzen).
        Box(Modifier.fillMaxHeight().widthIn(max = CONTENT_MAX_WIDTH)) { content() }
    }
}

/**
 * Sekme dışı ekranlar (ayarlar, kitap ayrıntısı, kitap ekle, istatistik…) için aynı okunur genişlik; kenar
 * boşluklarını ekranın kendisi yönettiği için burada ek boşluk verilmez. Tablette satırlar ekran boyu uzamaz.
 */
@Composable
private fun WideLimit(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Box(Modifier.fillMaxHeight().widthIn(max = CONTENT_MAX_WIDTH)) { content() }
    }
}

/** V5: açılışta kurtarma önerisi. */
@Composable
private fun RestoreOfferDialog(entry: com.kitapkaydir.app.data.LocalBackups.Entry, onAnswer: (Boolean) -> Unit) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = { onAnswer(false) },
        title = { androidx.compose.material3.Text(L.t("Kayıtların geri yüklensin mi?", "Restore your records?")) },
        text = {
            androidx.compose.material3.Text(
                L.t(
                    "Bu telefonda okuma kaydı görünmüyor, ama ${entry.label} tarihli bir yedek var: ${entry.statuses} kitap durumu, ${entry.sessions} okuma oturumu.",
                    "No reading records are showing on this phone, but there is a backup from ${entry.label}: ${entry.statuses} book statuses, ${entry.sessions} reading sessions.",
                ),
            )
        },
        confirmButton = { androidx.compose.material3.TextButton(onClick = { onAnswer(true) }) { androidx.compose.material3.Text(L.t("Geri yükle", "Restore")) } },
        dismissButton = { androidx.compose.material3.TextButton(onClick = { onAnswer(false) }) { androidx.compose.material3.Text(L.t("Şimdi değil", "Not now")) } },
    )
}
