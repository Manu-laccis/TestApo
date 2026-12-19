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
    fun everyThirdBasketPaysFiveCoins() {
        val p = Profile(MapStore())
        assertEquals(0, p.onBasket())
        assertEquals(0, p.onBasket())
        assertEquals(Profile.REWARD, p.onBasket())
        assertEquals(5, p.coins)
        assertEquals(3, p.basketsToNextReward())
        repeat(3) { p.onBasket() }
        assertEquals(10, p.coins)
    }

    @Test
    fun buyingNeedsCoinsAndOnlyWorksOnce() {
        val s = MapStore()
        val p = Profile(s)
        assertEquals(BuyResult.NOT_ENOUGH, p.buy("ice"))
        repeat(12) { p.onBasket() } // 4 ricompense = 20 monete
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
        repeat(60) { p.onBasket() } // 100 monete
        assertEquals(BuyResult.OK, p.buy("gold"))
        assertTrue(p.select("gold"))
        assertEquals("gold", p.selected)
    }

    @Test
    fun everythingIsSavedAndRestored() {
        val s = MapStore()
        val p = Profile(s)
        repeat(18) { p.onBasket() } // 30 monete
        p.buy("neon")
        p.select("neon")
        p.updateBest(14)
        p.updateBest(9) // il record non scende
        val again = Profile(s)
        assertEquals(0, again.coins)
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
}
