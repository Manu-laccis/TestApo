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

/** Il vestito del giocatore. */
class Outfit(
    val id: String,
    val name: String,
    val price: Int,
    val jersey: Int,
    val shorts: Int,
    val hair: Int,
    val number: Int = 0xFFFFFFFF.toInt(),
    val note: String
)

object Outfits {
    val all: List<Outfit> = listOf(
        Outfit("red", "Rosso classico", 0, 0xFFE23B2E.toInt(), 0xFF17356B.toInt(), 0xFF2B1B0E.toInt(), note = "Maglia rossa, calzoncini blu"),
        Outfit("blue", "Blu squadra", 50, 0xFF1E6FD9.toInt(), 0xFFFFFFFF.toInt(), 0xFF2B1B0E.toInt(), note = "Maglia blu, calzoncini bianchi"),
        Outfit("green", "Verde prato", 70, 0xFF2E9B4A.toInt(), 0xFF0B3D0B.toInt(), 0xFF6B3F1D.toInt(), note = "Maglia verde, capelli castani"),
        Outfit("royal", "Viola e oro", 100, 0xFF7E57C2.toInt(), 0xFFFFC107.toInt(), 0xFF1B1B1B.toInt(), 0xFFFFD54F.toInt(), "Maglia viola, calzoncini oro"),
        Outfit("black", "Nero totale", 140, 0xFF1E1E24.toInt(), 0xFF3A3A44.toInt(), 0xFFD9B26F.toInt(), 0xFFFFC107.toInt(), "Tutto nero, capelli biondi")
    )

    fun byId(id: String): Outfit = all.firstOrNull { it.id == id } ?: all[0]
}

enum class BuyResult { OK, NOT_ENOUGH, ALREADY_OWNED, UNKNOWN }

/** Monete di un canestro; bonus = true quando scatta il premio ogni 5 canestri. */
/** Colore della pelle: sempre tutti gratis. */
class SkinTone(val id: String, val name: String, val color: Int)

object SkinTones {
    val all: List<SkinTone> = listOf(
        SkinTone("fair", "Chiara", 0xFFFFDFC4.toInt()),
        SkinTone("olive", "Olivastra", 0xFFE0A87A.toInt()),
        SkinTone("tan", "Abbronzata", 0xFFC68642.toInt()),
        SkinTone("brown", "Bruna", 0xFF8D5524.toInt()),
        SkinTone("dark", "Scura", 0xFF5C3A21.toInt())
    )

    fun byId(id: String): SkinTone = all.firstOrNull { it.id == id } ?: all[1]
}

enum class HatKind { NONE, CAP, BEANIE, BAND, CROWN }

class Hat(val id: String, val name: String, val price: Int, val kind: HatKind, val color: Int, val accent: Int, val note: String)

object Hats {
    val all: List<Hat> = listOf(
        Hat("none", "Nessun cappello", 0, HatKind.NONE, 0, 0, "A testa nuda"),
        Hat("band", "Fascia", 20, HatKind.BAND, 0xFFE53935.toInt(), 0xFFFFFFFF.toInt(), "Fascia rossa per i capelli"),
        Hat("cap", "Cappellino", 25, HatKind.CAP, 0xFF1E88E5.toInt(), 0xFFFFFFFF.toInt(), "Cappellino blu con visiera"),
        Hat("beanie", "Berretto", 35, HatKind.BEANIE, 0xFFFB8C00.toInt(), 0xFFFFFFFF.toInt(), "Berretto arancione col pon-pon"),
        Hat("crown", "Corona", 120, HatKind.CROWN, 0xFFFFC107.toInt(), 0xFFE53935.toInt(), "Per i campioni")
    )

    fun byId(id: String): Hat = all.firstOrNull { it.id == id } ?: all[0]
}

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
    private val ownedOutfits = mutableSetOf(Outfits.all[0].id)
    var selectedOutfit: String = Outfits.all[0].id
        private set
    private val ownedHats = mutableSetOf(Hats.all[0].id)
    var selectedHat: String = Hats.all[0].id
        private set
    var selectedTone: String = SkinTones.byId(store.getString(TONE, "olive")).id
        private set

    /** Aspetto del giocatore 2 (secondo giocatore locale o bot nel 1 contro 1). */
    var selectedHat2: String = Hats.all[0].id
        private set
    var selectedTone2: String =
        SkinTones.byId(store.getString(TONE2, SkinTones.all[(SkinTones.all.indexOf(SkinTones.byId(store.getString(TONE, "olive"))) + 2) % SkinTones.all.size].id)).id
        private set

    init {
        store.getString(OWNED, "").split(',')
            .filter { id -> Skins.all.any { it.id == id } }
            .forEach { owned.add(it) }
        val saved = store.getString(SELECTED, Skins.all[0].id)
        if (saved in owned) selected = saved
        store.getString(OWNED_OUTFITS, "").split(',')
            .filter { id -> Outfits.all.any { it.id == id } }
            .forEach { ownedOutfits.add(it) }
        val savedOutfit = store.getString(OUTFIT, Outfits.all[0].id)
        if (savedOutfit in ownedOutfits) selectedOutfit = savedOutfit
        store.getString(OWNED_HATS, "").split(',')
            .filter { id -> Hats.all.any { it.id == id } }
            .forEach { ownedHats.add(it) }
        val savedHat = store.getString(HAT, Hats.all[0].id)
        if (savedHat in ownedHats) selectedHat = savedHat
        val savedHat2 = store.getString(HAT2, Hats.all[0].id)
        if (savedHat2 in ownedHats) selectedHat2 = savedHat2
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

    /** Monete guadagnate fuori dai canestri (per esempio vincendo un duello). */
    fun addCoins(n: Int) {
        if (n <= 0) return
        coins += n
        store.putInt(COINS, coins)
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

    fun ownsOutfit(id: String): Boolean = id in ownedOutfits

    fun buyOutfit(id: String): BuyResult {
        val o = Outfits.all.firstOrNull { it.id == id } ?: return BuyResult.UNKNOWN
        if (o.id in ownedOutfits) return BuyResult.ALREADY_OWNED
        if (coins < o.price) return BuyResult.NOT_ENOUGH
        coins -= o.price
        ownedOutfits.add(o.id)
        store.putInt(COINS, coins)
        store.putString(OWNED_OUTFITS, ownedOutfits.joinToString(","))
        return BuyResult.OK
    }

    fun selectOutfit(id: String): Boolean {
        if (id !in ownedOutfits) return false
        selectedOutfit = id
        store.putString(OUTFIT, id)
        return true
    }

    fun ownsHat(id: String): Boolean = id in ownedHats

    fun buyHat(id: String): BuyResult {
        val h = Hats.all.firstOrNull { it.id == id } ?: return BuyResult.UNKNOWN
        if (h.id in ownedHats) return BuyResult.ALREADY_OWNED
        if (coins < h.price) return BuyResult.NOT_ENOUGH
        coins -= h.price
        ownedHats.add(h.id)
        store.putInt(COINS, coins)
        store.putString(OWNED_HATS, ownedHats.joinToString(","))
        return BuyResult.OK
    }

    fun selectHat(id: String): Boolean {
        if (id !in ownedHats) return false
        selectedHat = id
        store.putString(HAT, id)
        return true
    }

    fun selectTone(id: String): Boolean {
        if (SkinTones.all.none { it.id == id }) return false
        selectedTone = id
        store.putString(TONE, id)
        return true
    }

    /** Cappello del giocatore 2: deve essere già posseduto. */
    fun selectHat2(id: String): Boolean {
        if (id !in ownedHats) return false
        selectedHat2 = id
        store.putString(HAT2, id)
        return true
    }

    fun selectTone2(id: String): Boolean {
        if (SkinTones.all.none { it.id == id }) return false
        selectedTone2 = id
        store.putString(TONE2, id)
        return true
    }

    fun ownedHatIds(): List<String> = Hats.all.map { it.id }.filter { it in ownedHats }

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
        private const val OWNED_OUTFITS = "owned_outfits"
        private const val OUTFIT = "outfit"
        private const val OWNED_HATS = "owned_hats"
        private const val HAT = "hat"
        private const val TONE = "tone"
        private const val HAT2 = "hat2"
        private const val TONE2 = "tone2"
        private const val PROGRESS = "progress"
    }
}
