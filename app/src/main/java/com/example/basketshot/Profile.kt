package com.example.basketshot

/** Dove si salvano i dati: sul telefono sono le SharedPreferences, nei test una mappa. */
interface Store {
    fun getInt(key: String, default: Int): Int
    fun putInt(key: String, value: Int)
    fun getString(key: String, default: String): String
    fun putString(key: String, value: String)
}

/** Il piccolo bonus di un pallone (il Classico non ne ha). */
class Perk(
    val text: String = "Nessun bonus",
    val extraLives: Int = 0,          // vite in più a inizio partita
    val hoopSpeed: Float = 1f,        // 0.75 = il tabellone mobile va al 75% della velocità
    val aimSteps: Int = 18,           // punti della traiettoria mostrata
    val coinsPerBasket: Int = 0,      // monete in più a ogni canestro
    val bonusCoins: Int = 0           // monete in più nel bonus ogni 5 canestri
)

/** Un modello di pallone: solo colori, niente immagini. */
class Skin(
    val id: String,
    val name: String,
    val price: Int,
    val base: Int,
    val seam: Int,
    val glow: Int = 0, // colore dell'alone, 0 = nessuno
    val perk: Perk = Perk()
)

object Skins {
    val all: List<Skin> = listOf(
        Skin("classic", "Classico", 0, 0xFFF28C28.toInt(), 0xFF2B1B0E.toInt()),
        Skin("ice", "Blu ghiaccio", 20, 0xFF4FC3F7.toInt(), 0xFF0D3B66.toInt(),
            perk = Perk("Tabellone -25% più lento", hoopSpeed = 0.75f)),
        Skin("neon", "Verde neon", 30, 0xFF39FF14.toInt(), 0xFF0B3D0B.toInt(), 0x6639FF14,
            Perk("Mira più lunga", aimSteps = 30)),
        Skin("fire", "Rosso fuoco", 45, 0xFFE23B2E.toInt(), 0xFF3A0A06.toInt(),
            perk = Perk("+1 moneta a canestro", coinsPerBasket = 1)),
        Skin("gold", "Oro", 80, 0xFFFFD54F.toInt(), 0xFF7A5200.toInt(), 0x66FFD54F,
            Perk("Bonus dei 5 canestri +5", bonusCoins = 5)),
        Skin("night", "Notte viola", 120, 0xFF7E57C2.toInt(), 0xFF140A2E.toInt(), 0x667E57C2,
            Perk("+1 vita a inizio partita", extraLives = 1))
    )

    fun byId(id: String): Skin = all.firstOrNull { it.id == id } ?: all[0]
}

enum class BuyResult { OK, NOT_ENOUGH, ALREADY_OWNED, UNKNOWN }

/** Monete di un canestro; bonus = true quando scatta il premio ogni 5 canestri. */
class Reward(val coins: Int, val bonus: Boolean)

/** Record, monete e palloni posseduti del giocatore. Ogni modifica viene salvata subito. */
class Profile(private val store: Store) {

    var best: Int = store.getInt(BEST, 0)
        private set
    var coins: Int = store.getInt(COINS, 0)
        private set
    var selected: String = Skins.all[0].id
        private set
    private var progress: Int = store.getInt(PROGRESS, 0) % BONUS_EVERY
    private val owned = mutableSetOf(Skins.all[0].id)

    init {
        store.getString(OWNED, "").split(',')
            .filter { id -> Skins.all.any { it.id == id } }
            .forEach { owned.add(it) }
        val saved = store.getString(SELECTED, Skins.all[0].id)
        if (saved in owned) selected = saved
    }

    fun updateBest(value: Int) {
        if (value > best) {
            best = value
            store.putInt(BEST, best)
        }
    }

    /** Da chiamare a ogni canestro: COINS_PER_BASKET monete, più BONUS ogni BONUS_EVERY canestri. */
    fun onBasket(): Reward {
        progress++
        val perk = Skins.byId(selected).perk
        var earned = COINS_PER_BASKET + perk.coinsPerBasket
        val bonus = progress >= BONUS_EVERY
        if (bonus) {
            progress = 0
            earned += BONUS + perk.bonusCoins
        }
        coins += earned
        store.putInt(COINS, coins)
        store.putInt(PROGRESS, progress)
        return Reward(earned, bonus)
    }

    /** Quanti canestri mancano al prossimo bonus. */
    fun basketsToNextBonus(): Int = BONUS_EVERY - progress

    fun owns(id: String): Boolean = id in owned

    fun buy(id: String): BuyResult {
        val skin = Skins.all.firstOrNull { it.id == id } ?: return BuyResult.UNKNOWN
        if (skin.id in owned) return BuyResult.ALREADY_OWNED
        if (coins < skin.price) return BuyResult.NOT_ENOUGH
        coins -= skin.price
        owned.add(skin.id)
        store.putInt(COINS, coins)
        store.putString(OWNED, owned.joinToString(","))
        return BuyResult.OK
    }

    fun select(id: String): Boolean {
        if (id !in owned) return false
        selected = id
        store.putString(SELECTED, id)
        return true
    }

    companion object {
        const val COINS_PER_BASKET = 2
        const val BONUS_EVERY = 5
        const val BONUS = 10
        private const val BEST = "best"
        private const val COINS = "coins"
        private const val OWNED = "owned"
        private const val SELECTED = "selected"
        private const val PROGRESS = "progress"
    }
}
