package com.kitapkaydir.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate

/** Basit uygulama ayarları. Faz 3'te ayarlar ekranı ve DataStore'a taşınabilir. */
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

    val startDate: LocalDate get() = LocalDate.ofEpochDay(sp.getLong(KEY_START, LocalDate.now().toEpochDay()))

    fun setWeeklyGoal(days: Int) {
        val v = days.coerceIn(1, 7)
        sp.edit().putInt(KEY_GOAL, v).putBoolean(KEY_GOAL_CHOSEN, true).apply()
        _weeklyGoal.value = v
        _goalChosen.value = true
    }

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
        const val DAILY_CARD_BREAK = 30
        private const val KEY_GOAL = "weekly_goal"
        private const val KEY_GOAL_CHOSEN = "weekly_goal_chosen"
        private const val KEY_START = "start_epoch_day"
        private const val KEY_EXTRA = "extra_cards"
        private const val KEY_EXTRA_DAY = "extra_cards_day"
        private const val KEY_CATALOG_VERSION = "catalog_version"
    }
}
