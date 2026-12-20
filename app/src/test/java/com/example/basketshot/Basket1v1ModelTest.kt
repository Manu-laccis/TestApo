package com.example.basketshot

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class Basket1v1ModelTest {
    private fun model() = Basket1v1Model(1600f, Random(1))

    private fun run(m: Basket1v1Model, seconds: Float) {
        var t = 0f
        while (t < seconds) { m.update(1f / 60f); t += 1f / 60f }
    }

    @Test
    fun reachingTheEnemyHoopScoresOnePointAndResets() {
        val m = model()
        m.setInput(0, -1, true) // giocatore 1 corre a sinistra saltando (c'è il blocco al centro)
        var t = 0f
        while (m.rules.counts[0] == 0 && t < 20f) { m.update(1f / 60f); t += 1f / 60f }
        assertEquals(1, m.rules.counts[0])
        assertEquals(0, m.rules.counts[1])
        assertEquals(1600f - Basket1v1Model.START_INSET, m.players[0].x, 0.01f)
    }

    @Test
    fun blockStopsAPlayerWhoDoesNotJump() {
        val m = model()
        m.setInput(1, 1, false)
        run(m, 8f)
        assertEquals(0, m.rules.counts[1])
        assertTrue(m.players[1].x < 800f)
    }

    @Test
    fun speedAndSlowPickups() {
        val m = model()
        val base = m.speedOf(m.players[0])
        m.placePickup(Basket1v1Model.PickupType.SPEED, m.players[0].x)
        m.update(0.016f)
        assertTrue(m.speedOf(m.players[0]) > base)
        m.placePickup(Basket1v1Model.PickupType.SLOW, m.players[0].x)
        m.update(0.016f)
        assertTrue(m.speedOf(m.players[1]) < base)
        assertEquals(base, m.speedOf(m.players[1]) / Basket1v1Model.SLOW_FACTOR, 0.01f)
    }

    @Test
    fun firstTo15WinsAndFreezes() {
        val m = model()
        repeat(15) { m.rules.add(1) }
        assertEquals(1, m.rules.winner)
        val x = m.players[0].x
        m.setInput(0, -1, false)
        run(m, 1f)
        assertEquals(x, m.players[0].x, 0.001f)
        m.restart()
        assertEquals(-1, m.rules.winner)
        assertFalse(m.rules.counts.any { it != 0 })
    }

    @Test
    fun pickupsNeverAppearWhereNobodyCanReachThem() {
        val keepOut = Basket1v1Model.BLOCK_W / 2f + Basket1v1Model.PW / 2f + Basket1v1Model.PICK_R
        for (seed in 1..300) {
            val m = Basket1v1Model(1600f, Random(seed))
            var t = 0f
            while (m.pickup == null && t < 5f) { m.update(1f / 60f); t += 1f / 60f }
            val pk = m.pickup
            assertTrue("seed $seed: nessun potenziamento", pk != null)
            assertTrue("seed ${seed}: x=${pk!!.x} troppo vicino al blocco", kotlin.math.abs(pk.x - 800f) >= keepOut)
        }
    }

    @Test
    fun heldInputsAreClearedWhenInputsAreReset() {
        val m = model()
        m.setInput(0, 1, true)
        m.setInput(0, 0, false)
        val x = m.players[0].x
        run(m, 0.5f)
        assertEquals(x, m.players[0].x, 0.001f)
    }
}
