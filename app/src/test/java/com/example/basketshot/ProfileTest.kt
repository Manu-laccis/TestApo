package com.example.basketshot

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileTest {
    private class MapStore : Store {
        val map = HashMap<String, Any>()
        override fun getInt(key: String, default: Int) = map[key] as? Int ?: default
        override fun putInt(key: String, value: Int) { map[key] = value }
        override fun getString(key: String, default: String) = map[key] as? String ?: default
        override fun putString(key: String, value: String) { map[key] = value }
    }

    @Test
    fun everyBasketPaysTwoCoinsAndEveryFifthAddsABonus() {
        val p = Profile(MapStore())
        repeat(4) {
            val r = p.onBasket()
            assertEquals(2, r.coins)
            assertFalse(r.bonus)
        }
        assertEquals(8, p.coins)
        assertEquals(1, p.basketsToNextBonus())
        val fifth = p.onBasket()
        assertTrue(fifth.bonus)
        assertEquals(12, fifth.coins)
        assertEquals(20, p.coins)
        assertEquals(5, p.basketsToNextBonus())
        repeat(5) { p.onBasket() }
        assertEquals(40, p.coins)
    }

    @Test
    fun buyingNeedsCoinsAndOnlyWorksOnce() {
        val s = MapStore()
        val p = Profile(s)
        assertEquals(BuyResult.NOT_ENOUGH, p.buy("ice"))
        repeat(5) { p.onBasket() } // 5 canestri = 10 + 10 di bonus = 20 monete
        assertEquals(20, p.coins)
        assertEquals(BuyResult.OK, p.buy("ice"))
        assertEquals(0, p.coins)
        assertEquals(BuyResult.ALREADY_OWNED, p.buy("ice"))
        assertEquals(BuyResult.UNKNOWN, p.buy("inesistente"))
        assertTrue(p.owns("ice"))
    }

    @Test
    fun onlyOwnedSkinsCanBeSelected() {
        val p = Profile(MapStore())
        assertFalse(p.select("gold"))
        assertEquals("classic", p.selected)
        repeat(20) { p.onBasket() } // 4 bonus: 20 * 2 + 40 = 80 monete
        assertEquals(BuyResult.OK, p.buy("gold"))
        assertTrue(p.select("gold"))
        assertEquals("gold", p.selected)
    }

    @Test
    fun everythingIsSavedAndRestored() {
        val s = MapStore()
        val p = Profile(s)
        repeat(10) { p.onBasket() } // 2 bonus: 10 * 2 + 20 = 40 monete, ne restano 10 dopo neon
        p.buy("neon")
        p.select("neon")
        p.updateBest(14)
        p.updateBest(9) // il record non scende
        val again = Profile(s)
        assertEquals(10, again.coins)
        assertEquals(14, again.best)
        assertEquals("neon", again.selected)
        assertTrue(again.owns("neon"))
    }

    @Test
    fun theFirstSkinIsFreeAndAlwaysOwned() {
        val p = Profile(MapStore())
        assertEquals(0, Skins.all[0].price)
        assertTrue(p.owns("classic"))
        assertEquals(Skins.all.size, Skins.all.map { it.id }.toSet().size)
    }

    @Test
    fun theClassicBallHasNoPerkAndEveryOtherOneHasOne() {
        assertEquals("Nessun bonus", Skins.all[0].perk.text)
        assertTrue(Skins.all.drop(1).all { it.perk.text != "Nessun bonus" })
    }

    @Test
    fun fireBallAddsACoinPerBasketAndGoldBallAddsToTheBonus() {
        val p = Profile(MapStore())
        repeat(13) { p.onBasket() } // 26 + 20 = 46 monete
        assertEquals(BuyResult.OK, p.buy("fire"))
        p.select("fire")
        assertEquals(3, p.onBasket().coins) // 2 + 1

        val q = Profile(MapStore())
        repeat(20) { q.onBasket() } // 80 monete
        assertEquals(BuyResult.OK, q.buy("gold"))
        q.select("gold")
        repeat(4) { q.onBasket() }
        val fifth = q.onBasket()
        assertTrue(fifth.bonus)
        assertEquals(2 + 10 + 5, fifth.coins)
    }

    @Test
    fun outfitsAreBoughtWithTheSameCoinsAndSaved() {
        val st = MapStore()
        val p = Profile(st)
        assertTrue(p.ownsOutfit("red"))
        assertEquals("red", p.selectedOutfit)
        assertEquals(BuyResult.NOT_ENOUGH, p.buyOutfit("blue"))
        assertFalse(p.selectOutfit("blue"))
        repeat(15) { p.onBasket() } // 30 + 30 = 60 monete
        assertEquals(BuyResult.OK, p.buyOutfit("blue")) // 50
        assertEquals(10, p.coins)
        assertEquals(BuyResult.ALREADY_OWNED, p.buyOutfit("blue"))
        assertEquals(BuyResult.UNKNOWN, p.buyOutfit("nope"))
        assertTrue(p.selectOutfit("blue"))
        val again = Profile(st)
        assertEquals("blue", again.selectedOutfit)
        assertTrue(again.ownsOutfit("blue"))
        assertEquals(10, again.coins)
    }

    @Test
    fun outfitIdsAreUniqueAndTheFirstIsFree() {
        assertEquals(0, Outfits.all[0].price)
        assertEquals(Outfits.all.size, Outfits.all.map { it.id }.toSet().size)
    }

    @Test
    fun addCoinsAddsAndPersists() {
        val store = MapStore()
        val p = Profile(store)
        p.addCoins(6)
        p.addCoins(0)
        p.addCoins(-3)
        assertEquals(6, p.coins)
        assertEquals(6, Profile(store).coins)
    }

    @Test
    fun hatsAreBoughtOnceAndPersist() {
        val store = MapStore()
        val p = Profile(store)
        assertEquals(BuyResult.NOT_ENOUGH, p.buyHat("cap"))
        assertFalse(p.selectHat("cap"))
        p.addCoins(60)
        assertEquals(BuyResult.OK, p.buyHat("cap"))
        assertEquals(BuyResult.ALREADY_OWNED, p.buyHat("cap"))
        assertEquals(35, p.coins)
        assertTrue(p.selectHat("cap"))
        val again = Profile(store)
        assertTrue(again.ownsHat("cap"))
        assertEquals("cap", again.selectedHat)
        assertEquals(BuyResult.UNKNOWN, again.buyHat("zzz"))
    }

    @Test
    fun skinTonesAreFreeAndPersist() {
        val store = MapStore()
        val p = Profile(store)
        assertEquals("olive", p.selectedTone)
        assertTrue(p.selectTone("dark"))
        assertFalse(p.selectTone("viola"))
        assertEquals("dark", Profile(store).selectedTone)
        assertEquals(SkinTones.all.size, SkinTones.all.map { it.id }.toSet().size)
    }

    @Test
    fun player2HatAndToneAreIndependentAndPersist() {
        val store = MapStore()
        val p = Profile(store)
        assertFalse(p.selectHat2("cap"))
        p.addCoins(30)
        p.buyHat("cap")
        assertTrue(p.selectHat2("cap"))
        assertTrue(p.selectTone2("light"))
        assertFalse(p.selectTone2("viola"))
        assertEquals("none", p.selectedHat)
        val again = Profile(store)
        assertEquals("cap", again.selectedHat2)
        assertEquals("light", again.selectedTone2)
        assertEquals(listOf("none", "cap"), again.ownedHatIds())
    }

    @Test
    fun hatIdsAreUniqueAndTheFirstIsFree() {
        assertEquals(0, Hats.all[0].price)
        assertEquals(HatKind.NONE, Hats.all[0].kind)
        assertEquals(Hats.all.size, Hats.all.map { it.id }.toSet().size)
    }
}
