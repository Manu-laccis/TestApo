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
    fun nothingHappensWithoutRain() {
        val c = Confetti(Random(2))
        c.update(1f, 2000f)
        assertFalse(c.isActive)
    }
}
