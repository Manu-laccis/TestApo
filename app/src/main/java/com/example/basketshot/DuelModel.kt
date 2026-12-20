package com.example.basketshot

import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** Un combattente: sta fermo a terra, può solo saltare. */
class Fighter(val side: Int) {
    var x = 0f
    var hp = DuelModel.MAX_HP
    var lift = 0f      // quanto è sollevato da terra (salto)
    var liftV = 0f
    var reload = 0f    // secondi prima di poter tirare di nuovo
    var flash = 0f     // lampo quando viene colpito
    val alive get() = hp > 0f
}

/** Una palla in volo: qui è un'arma. */
class Shot(var x: Float, var y: Float, var vx: Float, var vy: Float, val owner: Int) {
    var age = 0f
    var bounces = 0
    var spin = 0f
}

/** Un colpo andato a segno, letto dalla vista per mostrare il danno. */
class Hit(val x: Float, val y: Float, val damage: Float, val head: Boolean, val target: Int)

/**
 * Logica pura del duello 1 contro 1 (nessuna dipendenza Android).
 * Il mondo è alto [H] unità e largo [w]; lo schermo orizzontale lo scala.
 */
class DuelModel(var w: Float = 1920f) {

    enum class State { FIGHT, OVER }

    val fighters = arrayOf(Fighter(0), Fighter(1))
    val shots = mutableListOf<Shot>()
    val hits = mutableListOf<Hit>()
    var state = State.FIGHT
        private set
    /** 0 o 1, oppure -1 se non c'è ancora un vincitore. */
    var winner = -1
        private set
    var overAge = 0f
    val wins = intArrayOf(0, 0)

    init { reset() }

    fun resize(newW: Float) {
        w = newW
        placeFighters()
    }

    private fun placeFighters() {
        // Il giocatore 1 sta a destra, l'avversario (giocatore 2 o bot) a sinistra.
        fighters[0].x = w * 0.90f
        fighters[1].x = w * 0.10f
    }

    fun reset() {
        for (f in fighters) {
            f.hp = MAX_HP
            f.lift = 0f
            f.liftV = 0f
            f.reload = 0.5f
            f.flash = 0f
        }
        placeFighters()
        shots.clear()
        hits.clear()
        state = State.FIGHT
        winner = -1
        overAge = 0f
    }

    /** Centro della mano da cui parte la palla. */
    fun muzzleX(side: Int): Float = fighters[side].x + (if (side == 0) -40f else 40f)
    fun muzzleY(side: Int): Float = GROUND - fighters[side].lift - 150f

    /**
     * Da un trascinamento (dx, dy in unità del mondo, dal punto di inizio a quello attuale)
     * calcola la velocità del tiro: come una fionda, la palla va dalla parte opposta.
     * Restituisce null se il trascinamento è troppo corto per tirare.
     */
    fun velocityFromPull(dx: Float, dy: Float): FloatArray? {
        val mag = hypot(dx, dy)
        val frac = min(1f, mag / PULL_MAX)
        if (frac < MIN_FRAC) return null
        val s = frac * MAX_SPEED
        return floatArrayOf(-dx / mag * s, -dy / mag * s)
    }

    /** Lancia una palla con la velocità data. Falso se sta ricaricando o il duello è finito. */
    fun fire(side: Int, vx: Float, vy: Float): Boolean {
        val f = fighters[side]
        if (state != State.FIGHT || !f.alive || f.reload > 0f) return false
        val s = hypot(vx, vy)
        if (s < 1f) return false
        val k = min(1f, MAX_SPEED / s)
        shots += Shot(muzzleX(side), muzzleY(side), vx * k, vy * k, side)
        f.reload = RELOAD
        return true
    }

    fun jump(side: Int) {
        val f = fighters[side]
        if (state == State.FIGHT && f.alive && f.lift <= 0f && f.liftV <= 0f) f.liftV = JUMP_SPEED
    }

    fun update(dtRaw: Float) {
        var left = min(dtRaw, 0.1f)
        while (left > 0f) {
            val dt = min(left, STEP)
            step(dt)
            left -= dt
        }
    }

    private fun step(dt: Float) {
        if (state == State.OVER) overAge += dt
        for (f in fighters) {
            f.reload = max(0f, f.reload - dt)
            f.flash = max(0f, f.flash - dt)
            if (f.lift > 0f || f.liftV > 0f) {
                f.liftV -= JUMP_GRAVITY * dt
                f.lift += f.liftV * dt
                if (f.lift <= 0f) {
                    f.lift = 0f
                    f.liftV = 0f
                }
            }
        }
        val it = shots.iterator()
        while (it.hasNext()) {
            val s = it.next()
            s.age += dt
            s.spin += dt * 9f
            s.vy += GRAVITY * dt
            s.x += s.vx * dt
            s.y += s.vy * dt
            if (s.y > GROUND - SHOT_R) {
                s.y = GROUND - SHOT_R
                if (s.vy > 120f) {
                    s.vy = -s.vy * 0.55f
                    s.vx *= 0.8f
                    s.bounces++
                } else {
                    s.vy = 0f // rotola a terra
                    s.vx *= 0.995f
                }
            }
            val stopped = s.y >= GROUND - SHOT_R && kotlin.math.abs(s.vx) < 40f
            if (s.bounces >= 3 || stopped || s.age > 6f || s.x < -150f || s.x > w + 150f) {
                it.remove()
                continue
            }
            val target = fighters[1 - s.owner]
            if (state == State.FIGHT && target.alive && collides(s, target)) {
                val head = s.y < GROUND - target.lift - BODY_H
                val dmg = if (head) HEAD_DAMAGE else BODY_DAMAGE
                target.hp = max(0f, target.hp - dmg)
                target.flash = 0.25f
                hits += Hit(s.x, s.y, dmg, head, target.side)
                it.remove()
                if (!target.alive) {
                    state = State.OVER
                    winner = s.owner
                    wins[s.owner]++
                    overAge = 0f
                    shots.clear()
                    return
                }
            }
        }
    }

    /** Corpo = rettangolo, testa = cerchio sopra il corpo. */
    private fun collides(s: Shot, f: Fighter): Boolean {
        val feet = GROUND - f.lift
        val top = feet - BODY_H
        val cx = s.x.coerceIn(f.x - BODY_W / 2f, f.x + BODY_W / 2f)
        val cy = s.y.coerceIn(top, feet)
        if (hypot(s.x - cx, s.y - cy) < SHOT_R) return true
        return hypot(s.x - f.x, s.y - (top - HEAD_R * 0.6f)) < HEAD_R + SHOT_R
    }

    companion object {
        const val H = 900f
        const val GROUND = 780f
        const val MAX_HP = 100f
        const val BODY_DAMAGE = 14f
        const val HEAD_DAMAGE = 28f
        const val RELOAD = 0.8f
        const val GRAVITY = 1400f
        const val MAX_SPEED = 1700f
        const val PULL_MAX = 260f
        const val MIN_FRAC = 0.12f
        const val SHOT_R = 22f
        const val BODY_W = 70f
        const val BODY_H = 140f
        const val HEAD_R = 28f
        const val JUMP_SPEED = 900f
        const val JUMP_GRAVITY = 2600f
        private const val STEP = 1f / 120f
    }
}
