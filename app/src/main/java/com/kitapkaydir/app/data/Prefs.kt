package com.kitapkaydir.app.data

import android.content.Context
import com.kitapkaydir.app.ui.L
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** Kullanıcı ayarları (Yönerge v2, 3.1, 3.7 ve 5). */
data class Settings(
    val onboarded: Boolean = false,
    val ageRange: String? = null,
    val categories: Set<String> = emptySet(),
    /** Okuma anı: gün içindeki dakika (ör. 21:00 -> 1260). */
    val momentMinutes: Int = 21 * 60,
    val momentAnchor: String = "Akşam yemeğinden sonra",
    val momentPlace: String = "Evde",
    val remindersEnabled: Boolean = true,
    val weeklySummary: Boolean = false,
    /** V9: Firebase çökme raporu yalnızca kullanıcı açarsa (varsayılan kapalı). */
    val crashReports: Boolean = false,
    val dataConsent: Boolean = false,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val cardBreak: Int = Prefs.DAILY_CARD_BREAK,
    val reduceMotion: Boolean = false,
    /** Keşfet ve aramada Open Library'den yeni kitap getirme (Faz 4a). */
    val onlineDiscovery: Boolean = true,
    /** Arayüz dili: null cihaz dili, "tr" veya "en". */
    val language: String? = null,
    /** Okuma oturumunda Rahatsız Etmeyin modunu aç (izin verilirse). */
    val dndDuringSession: Boolean = false,
    /**
     * V11.4: kapak görünümü. true: kitabın kendi kapağı (Open Library, yoksa yazılı kapak), false: her kitapta
     * uygulamanın yazılı kapağı (kapak indirilmez). Varsayılan 1.0'daki davranış; seçim Ekrem'in (KARARLAR #95).
     */
    val bookCovers: Boolean = true,
)
class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("kitapkaydir", Context.MODE_PRIVATE)

    init {
        if (!sp.contains(KEY_START)) {
            sp.edit().putLong(KEY_START, LocalDate.now().toEpochDay()).apply()
        }
    }

    private val _weeklyGoal = MutableStateFlow(sp.getInt(KEY_GOAL, DEFAULT_GOAL))
    val weeklyGoal: StateFlow<Int> = _weeklyGoal.asStateFlow()

    private val _goalChosen = MutableStateFlow(sp.getBoolean(KEY_GOAL_CHOSEN, false))
    val goalChosen: StateFlow<Boolean> = _goalChosen.asStateFlow()

    private val _settings = MutableStateFlow(readSettings())
    val settings: StateFlow<Settings> = _settings.asStateFlow()

    private fun readSettings() = Settings(
        onboarded = sp.getBoolean("onboarded", false),
        ageRange = sp.getString("age_range", null),
        categories = sp.getStringSet("categories", emptySet()).orEmpty().toSet(),
        momentMinutes = sp.getInt("moment_minutes", 21 * 60),
        momentAnchor = sp.getString("moment_anchor", null) ?: L.t("Akşam yemeğinden sonra", "After dinner"),
        momentPlace = sp.getString("moment_place", null) ?: L.t("Evde", "At home"),
        remindersEnabled = sp.getBoolean("reminders", true),
        weeklySummary = sp.getBoolean("weekly_summary", false),
        crashReports = sp.getBoolean("crash_reports", false),
        dataConsent = sp.getBoolean("data_consent", false),
        theme = runCatching { ThemeMode.valueOf(sp.getString("theme", "SYSTEM")!!) }.getOrDefault(ThemeMode.SYSTEM),
        cardBreak = sp.getInt("card_break", DAILY_CARD_BREAK),
        reduceMotion = sp.getBoolean("reduce_motion", false),
        dndDuringSession = sp.getBoolean("dnd_session", false),
        bookCovers = sp.getBoolean("book_covers", true),
        language = sp.getString("language", null),
        onlineDiscovery = sp.getBoolean("online_discovery", true),
    )

    fun updateSettings(transform: (Settings) -> Settings) {
        val s = transform(_settings.value)
        sp.edit()
            .putBoolean("onboarded", s.onboarded)
            .putString("age_range", s.ageRange)
            .putStringSet("categories", s.categories)
            .putInt("moment_minutes", s.momentMinutes)
            .putString("moment_anchor", s.momentAnchor)
            .putString("moment_place", s.momentPlace)
            .putBoolean("reminders", s.remindersEnabled)
            .putBoolean("weekly_summary", s.weeklySummary)
            .putBoolean("crash_reports", s.crashReports)
            .putBoolean("data_consent", s.dataConsent)
            .putString("theme", s.theme.name)
            .putInt("card_break", s.cardBreak)
            .putBoolean("reduce_motion", s.reduceMotion)
            .putBoolean("dnd_session", s.dndDuringSession)
            .putBoolean("book_covers", s.bookCovers)
            .putString("language", s.language)
            .putBoolean("online_discovery", s.onlineDiscovery)
            .apply()
        _settings.value = s
    }

    /** Tüm kişisel ayarları sıfırlar (Verileri sil). Katalog sürümü korunur. */
    fun resetPersonal() {
        val catalog = catalogVersion
        sp.edit().clear().putLong(KEY_CATALOG_VERSION, catalog).putLong(KEY_START, LocalDate.now().toEpochDay()).apply()
        _settings.value = readSettings()
        _weeklyGoal.value = DEFAULT_GOAL
        _yearlyGoal.value = 0
        _goalChosen.value = false
        _dailyGoal.value = readDailyGoal()
        _moments.value = readMoments()
        _denetimler.value = emptyList()
    }

    val startDate: LocalDate get() = LocalDate.ofEpochDay(sp.getLong(KEY_START, LocalDate.now().toEpochDay()))

    fun setWeeklyGoal(days: Int) {
        val v = days.coerceIn(1, 7)
        sp.edit().putInt(KEY_GOAL, v).putBoolean(KEY_GOAL_CHOSEN, true).apply()
        _weeklyGoal.value = v
        _goalChosen.value = true
    }

    // ---- V7: yıllık kitap hedefi (0 = seçilmedi) ----

    private val _yearlyGoal = MutableStateFlow(sp.getInt(KEY_YEARLY_GOAL, 0))
    val yearlyGoal: StateFlow<Int> = _yearlyGoal.asStateFlow()

    fun setYearlyGoal(books: Int) {
        val v = books.coerceIn(0, 365)
        sp.edit().putInt(KEY_YEARLY_GOAL, v).apply()
        _yearlyGoal.value = v
    }

    // ---- V9.2: öneri denetimi (kör liste) sonuçları; yedeğe girer ----

    private val _denetimler = MutableStateFlow(OneriDenetimi.parse(sp.getString(KEY_DENETIM, null)))
    val denetimler: StateFlow<List<OneriDenetimi.Tur>> = _denetimler.asStateFlow()

    fun setDenetimler(turlar: List<OneriDenetimi.Tur>) {
        sp.edit().putString(KEY_DENETIM, OneriDenetimi.toJson(turlar).toString()).apply()
        _denetimler.value = turlar
    }

    fun addDenetim(tur: OneriDenetimi.Tur) = setDenetimler(OneriDenetimi.birlestir(_denetimler.value, listOf(tur)))

    // ---- V3: günlük hedef ve alışkanlık döngüsü ----

    private val _dailyGoal = MutableStateFlow(readDailyGoal())
    val dailyGoal: StateFlow<com.kitapkaydir.habit.DailyGoal> = _dailyGoal.asStateFlow()

    private fun readDailyGoal(): com.kitapkaydir.habit.DailyGoal {
        val amount = sp.getInt(KEY_DAILY_AMOUNT, com.kitapkaydir.habit.DailyGoal.DEFAULT_AMOUNT).takeIf { it > 0 }
            ?: com.kitapkaydir.habit.DailyGoal.DEFAULT_AMOUNT
        val unit = runCatching { com.kitapkaydir.habit.GoalUnit.valueOf(sp.getString(KEY_DAILY_UNIT, null)!!) }
            .getOrDefault(com.kitapkaydir.habit.GoalUnit.MINUTES)
        return com.kitapkaydir.habit.DailyGoal(amount, unit)
    }

    fun setDailyGoal(goal: com.kitapkaydir.habit.DailyGoal) {
        sp.edit().putInt(KEY_DAILY_AMOUNT, goal.amount).putString(KEY_DAILY_UNIT, goal.unit.name).apply()
        _dailyGoal.value = goal
    }

    /** Hatırlatma gönderilen günler (yalnızca son 60 gün tutulur). */
    var reminderSentDays: Set<LocalDate>
        get() = sp.getString(KEY_SENT, "").orEmpty().split(',').mapNotNull { it.toLongOrNull()?.let(LocalDate::ofEpochDay) }.toSet()
        set(value) {
            val keep = value.sorted().takeLast(60)
            sp.edit().putString(KEY_SENT, keep.joinToString(",") { it.toEpochDay().toString() }).apply()
        }

    private val _moments = MutableStateFlow(readMoments())
    /** Mezuniyet kutlandı mı, haftalık özet hangi hafta kapatıldı, geri dönüş ekranı hangi gün kapatıldı. */
    val moments: StateFlow<Moments> = _moments.asStateFlow()

    data class Moments(
        val graduationCelebrated: Boolean = false,
        val summaryDismissedWeek: LocalDate? = null,
        val welcomeBackDismissedOn: LocalDate? = null,
    )

    private fun readMoments() = Moments(
        graduationCelebrated = sp.getBoolean(KEY_GRADUATED, false),
        summaryDismissedWeek = sp.getLong(KEY_SUMMARY_WEEK, -1).takeIf { it >= 0 }?.let(LocalDate::ofEpochDay),
        welcomeBackDismissedOn = sp.getLong(KEY_WELCOME_DAY, -1).takeIf { it >= 0 }?.let(LocalDate::ofEpochDay),
    )

    fun updateMoments(transform: (Moments) -> Moments) {
        val m = transform(_moments.value)
        sp.edit()
            .putBoolean(KEY_GRADUATED, m.graduationCelebrated)
            .putLong(KEY_SUMMARY_WEEK, m.summaryDismissedWeek?.toEpochDay() ?: -1)
            .putLong(KEY_WELCOME_DAY, m.welcomeBackDismissedOn?.toEpochDay() ?: -1)
            .apply()
        _moments.value = m
    }

    /** Okuma gruplarında görünen takma ad (gerçek ad gerekmez). */
    /** Son etkin internet taramasının zamanı (Keşfet açılışında en çok 6 saatte bir). */
    var lastOnlineRefresh: Long
        get() = sp.getLong("last_online_refresh", 0L)
        set(value) = sp.edit().putLong("last_online_refresh", value).apply()

    /** Çevrim içi sorguların kaldığı sayfa (uygulama kapanınca baştan başlamasın, aynı sonuçlar tekrar gelmesin). */
    var onlinePages: Map<String, Int>
        get() = sp.getString("online_pages", "").orEmpty().split('\n').mapNotNull { line ->
            val i = line.lastIndexOf('=')
            if (i <= 0) null else line.substring(0, i) to (line.substring(i + 1).toIntOrNull() ?: return@mapNotNull null)
        }.toMap()
        set(value) = sp.edit().putString("online_pages", value.entries.joinToString("\n") { "${it.key}=${it.value}" }).apply()

    var groupNickname: String
        get() = sp.getString("group_nickname", "").orEmpty()
        set(value) = sp.edit().putString("group_nickname", value).apply()

    var catalogVersion: Long
        get() = sp.getLong(KEY_CATALOG_VERSION, 0L)
        set(value) = sp.edit().putLong(KEY_CATALOG_VERSION, value).apply()

    /** Bugün "30 kart daha" ile açılan ek keşif hakkı. */
    fun extraCardsToday(today: LocalDate = LocalDate.now()): Int =
        if (sp.getLong(KEY_EXTRA_DAY, -1) == today.toEpochDay()) sp.getInt(KEY_EXTRA, 0) else 0

    fun addExtraCards(count: Int, today: LocalDate = LocalDate.now()) {
        val current = extraCardsToday(today)
        sp.edit().putLong(KEY_EXTRA_DAY, today.toEpochDay()).putInt(KEY_EXTRA, current + count).apply()
    }

    companion object {
        const val DEFAULT_GOAL = 5
        const val KEY_YEARLY_GOAL = "yearly_goal"
        const val DAILY_CARD_BREAK = 30
        private const val KEY_GOAL = "weekly_goal"
        private const val KEY_GOAL_CHOSEN = "weekly_goal_chosen"
        private const val KEY_START = "start_epoch_day"
        private const val KEY_EXTRA = "extra_cards"
        private const val KEY_EXTRA_DAY = "extra_cards_day"
        private const val KEY_CATALOG_VERSION = "catalog_version"
        private const val KEY_DAILY_AMOUNT = "daily_goal_amount"
        private const val KEY_DAILY_UNIT = "daily_goal_unit"
        private const val KEY_SENT = "reminder_sent_days"
        private const val KEY_GRADUATED = "graduation_celebrated"
        private const val KEY_SUMMARY_WEEK = "summary_dismissed_week"
        private const val KEY_WELCOME_DAY = "welcome_back_dismissed"
        private const val KEY_DENETIM = "oneri_denetimi"
    }
}
