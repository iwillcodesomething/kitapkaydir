package com.kitapkaydir.app.domain

import kotlin.random.Random

/**
 * V8: basit ebeveyn kapısı. Yaş bandını daha büyük bir banda çekmek (ör. 7–12 → 18+) ya da çocuk/genç bandında
 * ilk açılış rehberini yeniden başlatmak bir yetişkinden çarpma sorusu ister. Gerçek yaş doğrulaması iddiası yoktur;
 * amaç küçük bir çocuğun tek dokunuşla korumaları kapatmasını önlemektir.
 */
object ParentGate {
    data class Question(val a: Int, val b: Int) {
        val answer: Int get() = a * b
    }

    fun question(seed: Long = System.nanoTime()): Question {
        val r = Random(seed)
        return Question(r.nextInt(6, 10), r.nextInt(12, 20))
    }

    fun check(q: Question, input: String): Boolean = input.trim().toIntOrNull() == q.answer

    private fun rank(ageRange: String?): Int = when (Ages.band(ageRange)) {
        Ages.Band.CHILD -> 0
        Ages.Band.TEEN, Ages.Band.UNKNOWN -> 1
        Ages.Band.ADULT -> 2
    }

    /** Korumaları gevşeten değişiklik mi (kapı gerekir)? Daha küçük banda geçiş her zaman serbesttir. */
    fun needed(from: String?, to: String?): Boolean = rank(to) > rank(from)

    /** 18+ dışındaki bantlarda ilk açılış rehberi (yaş yeniden seçilebildiği için) kapı ister. */
    fun neededForRestart(ageRange: String?): Boolean = Ages.band(ageRange) != Ages.Band.ADULT
}
