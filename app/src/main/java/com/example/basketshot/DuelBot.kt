package com.example.basketshot

import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Quanto è bravo il bot: errore di mira, tempo tra un tiro e l'altro, voglia di schivare. */
class BotLevel(
    val label: String,
    val angleError: Float,   // radianti, casuale in ±
    val speedError: Float,   // frazione, casuale in ±
    val reload: Float,       // secondi medi tra i tiri
    val dodge: Float,        // probabilità di saltare davanti a una palla in arrivo
    val coinsReward: Int
) {
    companion object {
        val EASY = BotLevel("FACILE", 0.20f, 0.12f, 2.4f, 0.0f, 3)
        val MEDIUM = BotLevel("MEDIO", 0.07f, 0.05f, 1.5f, 0.35f, 6)
        val HARD = BotLevel("DIFFICILE", 0.02f, 0.015f, 0.95f, 0.8f, 10)
        val all = listOf(EASY, MEDIUM, HARD)
    }
}

/** L'avversario controllato dal telefono: risolve la parabola, poi sbaglia quanto dice il livello. */
class DuelBot(
    private val model: DuelModel,
    private val level: BotLevel,
    private val side: Int = 1,
    private val rnd: Random = Random.Default
) {
    private var wait = level.reload * 0.7f
    private var dodgeWait = 0f

    fun update(dt: Float) {
        if (model.state != DuelModel.State.FIGHT) return
        val me = model.fighters[side]
        dodgeWait -= dt
        if (dodgeWait <= 0f) {
            dodgeWait = 0.18f
            if (level.dodge > 0f && incoming() && rnd.nextFloat() < level.dodge) model.jump(side)
        }
        wait -= dt
        if (wait <= 0f && me.reload <= 0f) {
            shoot()
            wait = level.reload * (0.8f + 0.4f * rnd.nextFloat())
        }
    }

    /** C'è una palla nemica che sta per arrivare vicino a me? */
    private fun incoming(): Boolean {
        val me = model.fighters[side]
        return model.shots.any { s ->
            s.owner != side && abs(s.x - me.x) < 380f && abs(s.x - me.x) > 60f &&
                ((me.x - s.x) * s.vx > 0f) && s.y > DuelModel.GROUND - 330f
        }
    }

    private fun shoot() {
        val foe = model.fighters[1 - side]
        val mx = model.muzzleX(side)
        val my = model.muzzleY(side)
        val tx = foe.x
        val ty = DuelModel.GROUND - foe.lift - 80f
        val dx = abs(tx - mx)
        val dyUp = my - ty // positivo se il bersaglio è più in basso di me
        val dir = if (tx >= mx) 1f else -1f
        val g = DuelModel.GRAVITY
        // Provo velocità crescenti finché la parabola arriva al bersaglio.
        var fr = 0.55f + 0.25f * rnd.nextFloat()
        var tan = Float.NaN
        while (fr <= 1.0001f) {
            val s = fr * DuelModel.MAX_SPEED
            val a = g * dx * dx / (2f * s * s)
            val disc = dx * dx - 4f * a * (a + dyUp)
            if (disc >= 0f) {
                tan = (dx - sqrt(disc)) / (2f * a)
                break
            }
            fr += 0.05f
        }
        if (tan.isNaN()) return
        var angle = atan(tan)
        angle += (rnd.nextFloat() * 2f - 1f) * level.angleError
        val speed = min(
            DuelModel.MAX_SPEED,
            max(100f, min(fr, 1f) * DuelModel.MAX_SPEED * (1f + (rnd.nextFloat() * 2f - 1f) * level.speedError))
        )
        model.fire(side, dir * speed * cos(angle), -speed * sin(angle))
    }
}
