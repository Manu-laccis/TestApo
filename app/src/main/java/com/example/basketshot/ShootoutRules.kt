package com.example.basketshot

/** Regole del "Tiro a Canestro" a due: contatori separati, vince chi arriva per primo a [TARGET]. */
class ShootoutRules(private val target: Int = TARGET) {
    val counts = IntArray(2)
    var winner = -1
        private set

    /** Registra [n] canestri del giocatore [side] (0 = giocatore 1, 1 = giocatore 2). Dopo la vittoria non conta più nulla. */
    fun add(side: Int, n: Int = 1) {
        if (winner >= 0 || n <= 0) return
        counts[side] += n
        if (counts[side] >= target) winner = side
    }

    fun reset() {
        counts[0] = 0
        counts[1] = 0
        winner = -1
    }

    companion object {
        const val TARGET = 15
    }
}
