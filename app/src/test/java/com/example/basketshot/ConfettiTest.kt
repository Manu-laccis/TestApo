package com.example.basketshot

import java.util.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfettiTest {
    @Test
    fun rainStartsAboveTheScreenAndEverythingFallsAway() {
        val c = Confetti(Random(1))
        c.rain(1080f, 2000f, 50)
        assertEquals(50, c.pieces.size)
        assertTrue(c.pieces.all { it.y <= 0f && it.x in 0f..1080f })
        val y0 = c.pieces.map { it.y }
        c.update(0.5f, 2000f)
        assertTrue(c.pieces.indices.all { c.pieces[it].y > y0[it] })
        repeat(400) { c.update(1f / 30f, 2000f) }
        assertFalse(c.isActive)
    }

    @Test
    fun goldRainUsesOnlyGoldShades() {
        val c = Confetti(Random(3))
        c.rain(1080f, 2000f, 60, gold = true)
        // in oro: canale rosso alto, verde medio-alto, blu basso
        assertTrue(c.pieces.all { val col = it.color; ((col shr 16) and 0xFF) > 200 && ((col shr 8) and 0xFF) > 150 && (col and 0xFF) <= 130 })
    }

    @Test
    fun nothingHappensWithoutRain() {
        val c = Confetti(Random(2))
        c.update(1f, 2000f)
        assertFalse(c.isActive)
    }
}
