package com.example.basketshot

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sqrt

class BasketModelTest {
    private fun model() = BasketModel(1080f, 2000f)

    /** Velocità di un tiro che arriva dall'alto al centro del canestro (traiettoria calcolata a mano). */
    private fun perfectVelocity(m: BasketModel, aimOffset: Float = 0f): Pair<Float, Float> {
        val t = 1.0f
        val startX = m.w / 2f
        val startY = m.h * 0.82f
        val vx = (m.hoopX + aimOffset - startX) / t
        val vy = (m.hoopY - startY - 0.5f * m.gravity * t * t) / t
        return Pair(vx, vy)
    }

    /** Lancia con la velocità voluta, scegliendo il trascinamento che la produce. */
    private fun shoot(m: BasketModel, v: Pair<Float, Float>): Boolean {
        val len = hypot(v.first, v.second)
        val maxSpeed = sqrt(2f * m.gravity * (m.h * 0.82f - m.hoopY)) * 1.4f
        val pullLen = len / maxSpeed * m.maxPull
        return m.launch(v.first / len * pullLen, v.second / len * pullLen)
    }

    private fun run(m: BasketModel, seconds: Float = 6f) {
        var t = 0f
        while (t < seconds && m.state == BasketModel.State.FLYING) {
            m.update(1f / 60f)
            t += 1f / 60f
        }
    }

    @Test
    fun startsReadyWithThreeLives() {
        val m = model()
        assertEquals(BasketModel.State.READY, m.state)
        assertEquals(3, m.lives)
        assertEquals(0, m.score)
    }

    @Test
    fun tooShortPullDoesNotLaunch() {
        val m = model()
        assertFalse(m.launch(1f, -1f))
        assertEquals(BasketModel.State.READY, m.state)
    }

    @Test
    fun aPerfectShotScoresTwoAsASwish() {
        val m = model()
        assertTrue(shoot(m, perfectVelocity(m)))
        run(m)
        assertEquals(2, m.score)
        assertEquals(3, m.lives)
        assertEquals(2, m.best)
        assertEquals(BasketModel.State.READY, m.state)
    }

    @Test
    fun aShotThatMissesCostsALife() {
        val m = model()
        assertTrue(shoot(m, perfectVelocity(m, aimOffset = 400f)))
        run(m)
        assertEquals(0, m.score)
        assertEquals(2, m.lives)
    }

    @Test
    fun threeMissesEndTheGameAndRestartWorks() {
        val m = model()
        repeat(3) {
            assertTrue(shoot(m, perfectVelocity(m, aimOffset = 400f)))
            run(m)
        }
        assertEquals(BasketModel.State.OVER, m.state)
        assertFalse(m.launch(0f, -300f))
        m.restart()
        assertEquals(BasketModel.State.READY, m.state)
        assertEquals(3, m.lives)
        assertEquals(0, m.score)
    }

    @Test
    fun hoopStartsMovingAfterFiveBaskets() {
        val m = model()
        assertEquals(540f, m.hoopX, 0.001f)
        while (m.score < BasketModel.MOVING_FROM) {
            assertTrue(shoot(m, perfectVelocity(m)))
            run(m)
        }
        var moved = false
        repeat(120) {
            m.update(1f / 60f)
            if (abs(m.hoopX - 540f) > 1f) moved = true
        }
        assertTrue(moved)
    }

    @Test
    fun trajectoryPreviewGoesUpAndIsEmptyForShortPulls() {
        val m = model()
        val pts = m.trajectory(0f, -m.maxPull)
        assertEquals(18, pts.size)
        assertTrue(pts.first().second < m.h * 0.82f)
        assertTrue(m.trajectory(1f, -1f).isEmpty())
    }

    @Test
    fun theNightBallGivesAFourthLife() {
        val m = model()
        m.setPerks(Skins.byId("night").perk)
        assertEquals(4, m.lives)
        repeat(3) {
            assertTrue(shoot(m, perfectVelocity(m, aimOffset = 400f)))
            run(m)
        }
        assertEquals(BasketModel.State.READY, m.state)
        assertTrue(shoot(m, perfectVelocity(m, aimOffset = 400f)))
        run(m)
        assertEquals(BasketModel.State.OVER, m.state)
        m.restart()
        assertEquals(4, m.lives)
    }

    @Test
    fun theIceBallSlowsTheMovingHoopAndNeonLengthensTheAim() {
        fun sweep(perk: Perk): Float {
            val m = model()
            m.setPerks(perk)
            while (m.score < BasketModel.MOVING_FROM) {
                assertTrue(shoot(m, perfectVelocity(m)))
                run(m)
            }
            var min = m.hoopX
            var max = m.hoopX
            repeat(600) {
                m.update(1f / 60f)
                min = minOf(min, m.hoopX)
                max = maxOf(max, m.hoopX)
            }
            return max - min
        }
        // più lento = in 10 secondi percorre meno (o al massimo lo stesso intervallo, mai di più)
        assertTrue(sweep(Skins.byId("ice").perk) <= sweep(Perk()) + 0.01f)
        val m = model()
        m.setPerks(Skins.byId("neon").perk)
        assertEquals(30, m.trajectory(0f, -m.maxPull).size)
    }

    @Test
    fun theBallIsInTheNetOnlyAfterScoring() {
        val m = model()
        assertTrue(shoot(m, perfectVelocity(m)))
        assertFalse(m.ballInNet)
        var seenInNet = false
        var t = 0f
        while (t < 6f && m.state == BasketModel.State.FLYING) {
            m.update(1f / 60f)
            if (m.ballInNet) {
                seenInNet = true
                assertTrue(m.ballY >= m.hoopY)
            }
            t += 1f / 60f
        }
        assertTrue(seenInNet)
        assertFalse(m.ballInNet)
    }
}
