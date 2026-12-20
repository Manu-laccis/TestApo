package com.example.basketshot

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DuelTest {

    private fun run(m: DuelModel, seconds: Float, bot: DuelBot? = null) {
        var t = 0f
        while (t < seconds) {
            bot?.update(1f / 60f)
            m.update(1f / 60f)
            t += 1f / 60f
        }
    }

    @Test fun shortPullDoesNotFire() {
        assertNull(DuelModel().velocityFromPull(5f, 3f))
    }

    @Test fun pullBackFiresForward() {
        val v = DuelModel().velocityFromPull(-200f, 100f)!!
        assertTrue(v[0] > 0f) // trascino a sinistra, la palla va a destra
        assertTrue(v[1] < 0f) // trascino in basso, la palla va in alto
    }

    @Test fun speedIsCapped() {
        val m = DuelModel()
        m.fighters[0].reload = 0f
        m.fire(0, 99999f, 0f)
        val s = m.shots.single()
        assertEquals(DuelModel.MAX_SPEED, s.vx, 1f)
    }

    @Test fun reloadBlocksSecondShot() {
        val m = DuelModel()
        m.fighters[0].reload = 0f
        assertTrue(m.fire(0, 500f, -500f))
        assertFalse(m.fire(0, 500f, -500f))
        run(m, DuelModel.RELOAD + 0.1f)
        assertTrue(m.fire(0, 500f, -500f))
    }

    @Test fun directHitDamagesAndOwnerIsImmune() {
        val m = DuelModel()
        m.fighters[0].reload = 0f
        val y = m.muzzleY(0)
        // Palla quasi piatta verso destra: gravità trascurabile su pochi px, la mettiamo sul bersaglio
        m.shots += Shot(m.fighters[1].x + 100f, DuelModel.GROUND - 70f, -800f, 0f, 0)
        m.shots += Shot(m.fighters[0].x, DuelModel.GROUND - 70f, 0f, 0f, 0)
        run(m, 0.5f)
        assertEquals(DuelModel.MAX_HP - DuelModel.BODY_DAMAGE, m.fighters[1].hp, 0.01f)
        assertEquals(DuelModel.MAX_HP, m.fighters[0].hp, 0.01f)
        assertTrue(y > 0f)
    }

    @Test fun headshotDoublesDamage() {
        val m = DuelModel()
        val headY = DuelModel.GROUND - DuelModel.BODY_H - DuelModel.HEAD_R
        m.shots += Shot(m.fighters[1].x + 60f, headY, -600f, 0f, 0)
        run(m, 0.3f)
        assertEquals(DuelModel.MAX_HP - DuelModel.HEAD_DAMAGE, m.fighters[1].hp, 0.01f)
        assertTrue(m.hits.single().head)
    }

    @Test fun jumpingDodgesLowShot() {
        val m = DuelModel()
        m.jump(1)
        run(m, 0.3f) // ora è in alto
        assertTrue(m.fighters[1].lift > 100f)
        m.shots += Shot(m.fighters[1].x + 100f, DuelModel.GROUND - 20f, -900f, 0f, 0)
        run(m, 0.15f)
        assertEquals(DuelModel.MAX_HP, m.fighters[1].hp, 0.01f)
    }

    @Test fun playerOneStandsOnTheRight() {
        val m = DuelModel()
        assertTrue(m.fighters[0].x > m.fighters[1].x)
        assertTrue(m.muzzleX(0) < m.fighters[0].x)
        assertTrue(m.muzzleX(1) > m.fighters[1].x)
    }

    @Test fun jumpLandsBack() {
        val m = DuelModel()
        m.jump(0)
        run(m, 1.2f)
        assertEquals(0f, m.fighters[0].lift, 0.001f)
    }

    @Test fun lethalHitEndsDuelAndCountsWin() {
        val m = DuelModel()
        m.fighters[1].hp = 5f
        m.shots += Shot(m.fighters[1].x + 60f, DuelModel.GROUND - 70f, -800f, 0f, 0)
        run(m, 0.3f)
        assertEquals(DuelModel.State.OVER, m.state)
        assertEquals(0, m.winner)
        assertEquals(1, m.wins[0])
        assertFalse(m.fire(1, 100f, -100f))
        m.reset()
        assertEquals(DuelModel.State.FIGHT, m.state)
        assertEquals(DuelModel.MAX_HP, m.fighters[1].hp, 0f)
    }

    @Test fun shotsBounceThenDisappear() {
        val m = DuelModel()
        m.shots += Shot(500f, DuelModel.GROUND - 200f, 0f, 0f, 0)
        run(m, 6.5f)
        assertTrue(m.shots.isEmpty())
    }

    @Test fun perfectBotHitsTheFixedTarget() {
        val m = DuelModel()
        val perfect = BotLevel("t", 0f, 0f, 0.5f, 0f, 0)
        val bot = DuelBot(m, perfect, 1, Random(1))
        run(m, 3f, bot)
        assertTrue("il bot dovrebbe aver colpito", m.fighters[0].hp < DuelModel.MAX_HP)
    }

    @Test fun hardBotBeatsEasyBotOnAverage() {
        fun damage(level: BotLevel): Float {
            var total = 0f
            for (seed in 1..20) {
                val m = DuelModel()
                val bot = DuelBot(m, level, 1, Random(seed))
                run(m, 12f, bot)
                total += DuelModel.MAX_HP - m.fighters[0].hp
            }
            return total
        }
        assertTrue(damage(BotLevel.HARD) > damage(BotLevel.EASY))
    }

    @Test fun botLevelsAreOrdered() {
        val l = BotLevel.all
        assertEquals(3, l.size)
        assertTrue(l[0].angleError > l[1].angleError && l[1].angleError > l[2].angleError)
        assertTrue(l[0].reload > l[1].reload && l[1].reload > l[2].reload)
        assertTrue(l[0].coinsReward < l[2].coinsReward)
        assertNotNull(l.firstOrNull { it.label == "DIFFICILE" })
    }
}
