package com.example.basketshot

import org.junit.Assert.assertEquals
import org.junit.Test

class ShootoutRulesTest {
    @Test
    fun countersAreIndependent() {
        val r = ShootoutRules()
        r.add(0)
        r.add(1, 2)
        assertEquals(1, r.counts[0])
        assertEquals(2, r.counts[1])
        assertEquals(-1, r.winner)
    }

    @Test
    fun firstToFifteenWinsAndGameFreezes() {
        val r = ShootoutRules()
        repeat(14) { r.add(0) }
        r.add(1, 10)
        assertEquals(-1, r.winner)
        r.add(0)
        assertEquals(0, r.winner)
        r.add(1, 10)
        assertEquals(10, r.counts[1])
        assertEquals(15, r.counts[0])
    }

    @Test
    fun resetRestartsEverything() {
        val r = ShootoutRules()
        repeat(15) { r.add(1) }
        assertEquals(1, r.winner)
        r.reset()
        assertEquals(-1, r.winner)
        assertEquals(0, r.counts[1])
    }
}
