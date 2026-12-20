package com.example.basketshot

import kotlin.math.abs
import kotlin.random.Random

/**
 * Logica del "1 vs 1 Basket" (senza Android, così si prova con i test).
 * Campo visto di lato, alto [H] unità. Giocatore 1 parte a destra, giocatore 2 a sinistra.
 * Per segnare basta avvicinarsi al canestro avversario: +1 punto, poi si riparte dalle posizioni iniziali.
 */
class Basket1v1Model(w: Float, private val random: Random = Random.Default) {

    enum class PickupType { SPEED, SLOW, JUMP }

    class Player(val side: Int) {
        var x = 0f
        var y = GROUND // piedi
        var vy = 0f
        var onGround = true
        var facing = 1f
        var boost = 0f // secondi di velocità extra
        var slow = 0f // secondi di rallentamento
        var highJump = 0f
        var dir = 0
        var wantsJump = false
    }

    class Pickup(val type: PickupType, val x: Float) {
        var age = 0f
    }

    var w = w
        private set
    val players = arrayOf(Player(0), Player(1)) // 0 = giocatore 1 (destra), 1 = giocatore 2 (sinistra)
    val rules = ShootoutRules(WIN)
    var pickup: Pickup? = null
        private set
    private var spawnTimer = FIRST_SPAWN
    var pause = 0f
        private set
    var lastScorer = -1
        private set
    var popupAge = 99f
        private set

    init {
        resize(w)
    }

    fun resize(newW: Float) {
        w = newW
        resetPositions()
    }

    fun restart() {
        rules.reset()
        resetPositions()
        pickup = null
        spawnTimer = FIRST_SPAWN
        pause = 0f
        lastScorer = -1
        popupAge = 99f
    }

    private fun resetPositions() {
        for (p in players) {
            p.x = if (p.side == 0) w - START_INSET else START_INSET
            p.y = GROUND
            p.vy = 0f
            p.onGround = true
            p.facing = if (p.side == 0) -1f else 1f
            p.boost = 0f
            p.slow = 0f
            p.highJump = 0f
        }
    }

    fun setInput(side: Int, dir: Int, jump: Boolean) {
        players[side].dir = dir
        players[side].wantsJump = jump
    }

    /** X del canestro che il giocatore [side] deve raggiungere (quello avversario). */
    fun targetX(side: Int): Float = if (side == 0) HOOP_INSET else w - HOOP_INSET

    fun speedOf(p: Player): Float =
        BASE_SPEED * (if (p.boost > 0f) BOOST_FACTOR else 1f) * (if (p.slow > 0f) SLOW_FACTOR else 1f)

    fun update(dt: Float) {
        popupAge += dt
        if (rules.winner >= 0) return
        if (pause > 0f) {
            pause -= dt
            return
        }
        for (p in players) step(p, dt)
        updatePickups(dt)
        for (p in players) {
            if (abs(p.x - targetX(p.side)) < REACH_X && abs((p.y - PH / 2f) - HOOP_Y) < REACH_Y) {
                score(p.side)
                return
            }
        }
    }

    private fun score(side: Int) {
        rules.add(side)
        lastScorer = side
        popupAge = 0f
        pickup = null
        if (rules.winner < 0) {
            resetPositions()
            pause = SCORE_PAUSE
        }
    }

    private fun overlapsBlockX(x: Float): Boolean = abs(x - w / 2f) < BLOCK_W / 2f + PW / 2f

    private fun step(p: Player, dt: Float) {
        p.boost = (p.boost - dt).coerceAtLeast(0f)
        p.slow = (p.slow - dt).coerceAtLeast(0f)
        p.highJump = (p.highJump - dt).coerceAtLeast(0f)
        if (p.dir != 0) p.facing = p.dir.toFloat()
        val prevY = p.y
        // movimento orizzontale, con il blocco al centro come ostacolo
        val nx = (p.x + p.dir * speedOf(p) * dt).coerceIn(PW / 2f, w - PW / 2f)
        if (overlapsBlockX(nx) && p.y > BLOCK_TOP + 1f) {
            p.x = if (p.x < w / 2f) w / 2f - BLOCK_W / 2f - PW / 2f else w / 2f + BLOCK_W / 2f + PW / 2f
        } else {
            p.x = nx
        }
        if (p.onGround && p.wantsJump) {
            p.vy = -JUMP_SPEED * (if (p.highJump > 0f) HIGH_JUMP_FACTOR else 1f)
            p.onGround = false
        }
        p.vy += GRAVITY * dt
        p.y += p.vy * dt
        val floor = if (overlapsBlockX(p.x) && prevY <= BLOCK_TOP + 1f) BLOCK_TOP else GROUND
        if (p.y >= floor && p.vy >= 0f) {
            p.y = floor
            p.vy = 0f
            p.onGround = true
        } else {
            p.onGround = false
        }
    }

    private fun updatePickups(dt: Float) {
        val pk = pickup
        if (pk == null) {
            spawnTimer -= dt
            if (spawnTimer <= 0f) {
                val types = PickupType.values()
                pickup = Pickup(types[random.nextInt(types.size)], pickupX())
                spawnTimer = SPAWN_EVERY
            }
            return
        }
        pk.age += dt
        if (pk.age > PICKUP_LIFE) {
            pickup = null
            return
        }
        for (p in players) {
            if (abs(p.x - pk.x) < PW / 2f + PICK_R && abs((p.y - PH / 2f) - PICKUP_Y) < PH / 2f + PICK_R) {
                apply(pk.type, p)
                pickup = null
                return
            }
        }
    }

    /** Un punto a metà campo ma mai vicino al blocco centrale, altrimenti non si potrebbe prendere. */
    private fun pickupX(): Float {
        val x = w * (0.25f + 0.5f * random.nextFloat())
        val keepOut = BLOCK_W / 2f + PW / 2f + PICK_R + 10f
        if (abs(x - w / 2f) >= keepOut) return x
        return if (x < w / 2f) w / 2f - keepOut else w / 2f + keepOut
    }

    private fun apply(t: PickupType, p: Player) {
        when (t) {
            PickupType.SPEED -> p.boost = EFFECT_TIME
            PickupType.JUMP -> p.highJump = EFFECT_TIME
            PickupType.SLOW -> players[1 - p.side].slow = EFFECT_TIME
        }
    }

    /** Solo per i test: mette un potenziamento in campo. */
    fun placePickup(type: PickupType, x: Float) {
        pickup = Pickup(type, x)
    }

    companion object {
        const val H = 900f
        const val GROUND = 740f
        const val PW = 50f
        const val PH = 100f
        const val WIN = 15
        const val HOOP_Y = 600f
        const val HOOP_INSET = 90f
        const val REACH_X = 100f
        const val REACH_Y = 110f
        const val START_INSET = 260f
        const val BLOCK_W = 80f
        const val BLOCK_H = 120f
        const val BLOCK_TOP = GROUND - BLOCK_H
        const val BASE_SPEED = 330f
        const val BOOST_FACTOR = 1.6f
        const val SLOW_FACTOR = 0.45f
        const val JUMP_SPEED = 820f
        const val HIGH_JUMP_FACTOR = 1.35f
        const val GRAVITY = 2200f
        const val EFFECT_TIME = 5f
        const val FIRST_SPAWN = 3f
        const val SPAWN_EVERY = 6f
        const val PICKUP_LIFE = 8f
        const val PICKUP_Y = GROUND - 60f
        const val PICK_R = 36f
        const val SCORE_PAUSE = 1f
    }
}
