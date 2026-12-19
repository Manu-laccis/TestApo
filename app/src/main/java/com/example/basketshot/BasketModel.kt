package com.example.basketshot

import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Regole e fisica del gioco, senza niente di Android (così si provano con i test).
 * Si tira come con una fionda: si trascina all'indietro e si rilascia.
 * Coordinate in pixel, con l'origine in alto a sinistra.
 */
class BasketModel(w: Float, h: Float, var best: Int = 0) {

    enum class State { READY, FLYING, OVER }

    var w = w
        private set
    var h = h
        private set

    var state = State.READY
        private set
    var score = 0
        private set
    var lives = START_LIVES
        private set

    /** Canestri fatti da quando l'app è aperta: non si azzera con una nuova partita. */
    var basketCount = 0
        private set

    // Bonus del pallone scelto
    private var startLives = START_LIVES
    private var hoopSpeedFactor = 1f
    var aimSteps = 18
        private set

    // Palla
    var ballX = 0f
        private set
    var ballY = 0f
        private set
    var vx = 0f
        private set
    var vy = 0f
        private set

    // Misure (dipendono dalla larghezza dello schermo)
    var radius = 0f
        private set
    var gravity = 0f
        private set
    var halfWidth = 0f // metà dell'apertura del canestro
        private set
    var rimRadius = 0f
        private set
    var hoopY = 0f
        private set
    var hoopX = 0f
        private set
    var maxPull = 0f
        private set
    private var maxSpeed = 0f
    private var startX = 0f
    private var startY = 0f

    /** L'altezza da cui parte la palla (serve a disegnarla più piccola man mano che si allontana). */
    val restY: Float get() = startY

    /** True mentre la palla è già entrata nel canestro: va disegnata dietro la rete. */
    val ballInNet: Boolean get() = state == State.FLYING && scoredThisShot

    // Stato del tiro
    private var scoredThisShot = false
    private var rimTouched = false
    private var shotTime = 0f
    private var afterScoreTime = 0f
    private var clock = 0f

    /** Scritta da mostrare a metà schermo (CANESTRO, SWISH, MANCATO...) e da quanto tempo è comparsa. */
    var popup = ""
        private set
    var popupAge = 99f
        private set

    /** Da quanto tempo la partita è finita: il tocco per ricominciare vale solo dopo un attimo. */
    var overAge = 0f
        private set

    init {
        resize(w, h)
    }

    fun resize(newW: Float, newH: Float) {
        w = newW
        h = newH
        radius = w * 0.045f
        gravity = h * 1.5f
        halfWidth = radius * 2.1f
        rimRadius = radius * 0.18f
        hoopY = h * 0.28f
        hoopX = w / 2f
        maxPull = w * 0.38f
        startX = w / 2f
        startY = h * 0.82f
        val rise = startY - hoopY
        maxSpeed = sqrt(2f * gravity * rise) * 1.4f
        if (state != State.FLYING) resetBall()
    }

    private fun resetBall() {
        ballX = startX
        ballY = startY
        vx = 0f
        vy = 0f
    }

    /** Applica il bonus del pallone. La vita in più vale subito solo se la partita non è ancora iniziata. */
    fun setPerks(perk: Perk) {
        val fresh = state == State.READY && score == 0 && lives == startLives
        startLives = START_LIVES + perk.extraLives
        hoopSpeedFactor = perk.hoopSpeed
        aimSteps = perk.aimSteps
        if (fresh) lives = startLives
    }

    fun restart() {
        score = 0
        lives = startLives
        state = State.READY
        popup = ""
        popupAge = 99f
        overAge = 0f
        clock = 0f
        resetBall()
    }

    /** Velocità iniziale per un trascinamento (pullX, pullY = punto di partenza meno punto attuale). */
    private fun velocityFor(pullX: Float, pullY: Float): Pair<Float, Float>? {
        val len = hypot(pullX, pullY)
        if (len < maxPull * MIN_PULL) return null
        val scale = min(len, maxPull) / maxPull
        return Pair(pullX / len * scale * maxSpeed, pullY / len * scale * maxSpeed)
    }

    /** Lancia la palla. False se non si può (tiro già in corso o trascinamento troppo corto). */
    fun launch(pullX: Float, pullY: Float): Boolean {
        if (state != State.READY) return false
        val v = velocityFor(pullX, pullY) ?: return false
        vx = v.first
        vy = v.second
        state = State.FLYING
        scoredThisShot = false
        rimTouched = false
        shotTime = 0f
        afterScoreTime = 0f
        return true
    }

    /** I punti della traiettoria prevista (senza rimbalzi), per i puntini della mira. */
    fun trajectory(pullX: Float, pullY: Float, steps: Int = aimSteps): List<Pair<Float, Float>> {
        val v = velocityFor(pullX, pullY) ?: return emptyList()
        val out = ArrayList<Pair<Float, Float>>(steps)
        for (i in 1..steps) {
            val t = i * 0.045f
            out.add(Pair(startX + v.first * t, startY + v.second * t + 0.5f * gravity * t * t))
        }
        return out
    }

    fun update(dtRaw: Float) {
        val dt = min(dtRaw, 1f / 20f)
        clock += dt
        popupAge += dt
        moveHoop()
        when (state) {
            State.READY -> {}
            State.OVER -> overAge += dt
            State.FLYING -> fly(dt)
        }
    }

    /** Dal quinto canestro il tabellone si muove da una parte all'altra, sempre più in fretta. */
    private fun moveHoop() {
        if (score < MOVING_FROM) {
            hoopX = w / 2f
            return
        }
        val extra = score - MOVING_FROM
        val amplitude = min(w * 0.30f, w * (0.08f + 0.02f * extra))
        val speed = min(2.2f, 0.9f + 0.08f * extra) * hoopSpeedFactor
        hoopX = w / 2f + amplitude * sin(clock * speed * 2f * PI.toFloat() / 3f)
    }

    private fun fly(dt: Float) {
        shotTime += dt
        val n = ceil(dt / SUBSTEP).toInt().coerceAtLeast(1)
        val sdt = dt / n
        for (i in 0 until n) {
            val prevY = ballY
            vy += gravity * sdt
            ballX += vx * sdt
            ballY += vy * sdt
            bounceOnWalls()
            bounceOnRim(hoopX - halfWidth, hoopY)
            bounceOnRim(hoopX + halfWidth, hoopY)
            if (!scoredThisShot && vy > 0f && prevY < hoopY && ballY >= hoopY &&
                kotlin.math.abs(ballX - hoopX) < halfWidth
            ) {
                scoredThisShot = true
                afterScoreTime = 0f
                val points = if (rimTouched) 1 else 2
                score += points
                basketCount++
                if (score > best) best = score
                showPopup(if (rimTouched) "CANESTRO!" else "SWISH! +2")
            }
        }
        if (scoredThisShot) afterScoreTime += dt
        val gone = ballY - radius > h
        val finished = gone || shotTime > MAX_SHOT_TIME || (scoredThisShot && afterScoreTime > 1.1f)
        if (finished) endShot()
    }

    private fun bounceOnWalls() {
        if (ballX < radius) {
            ballX = radius
            vx = -vx * 0.7f
        } else if (ballX > w - radius) {
            ballX = w - radius
            vx = -vx * 0.7f
        }
    }

    /** Urto contro una estremità del cerchio del canestro. */
    private fun bounceOnRim(px: Float, py: Float) {
        val dx = ballX - px
        val dy = ballY - py
        val dist = hypot(dx, dy)
        val minDist = radius + rimRadius
        if (dist >= minDist || dist < 0.0001f) return
        val nx = dx / dist
        val ny = dy / dist
        ballX = px + nx * minDist
        ballY = py + ny * minDist
        val dot = vx * nx + vy * ny
        if (dot < 0f) {
            vx -= (1f + RIM_BOUNCE) * dot * nx
            vy -= (1f + RIM_BOUNCE) * dot * ny
            rimTouched = true
        }
    }

    private fun showPopup(text: String) {
        popup = text
        popupAge = 0f
    }

    private fun endShot() {
        if (!scoredThisShot) {
            lives--
            showPopup("MANCATO")
        }
        if (lives <= 0) {
            state = State.OVER
            overAge = 0f
            showPopup("GAME OVER")
        } else {
            state = State.READY
        }
        resetBall()
    }

    companion object {
        const val START_LIVES = 3
        const val MOVING_FROM = 5
        private const val MIN_PULL = 0.12f
        private const val SUBSTEP = 1f / 120f
        private const val MAX_SHOT_TIME = 8f
        private const val RIM_BOUNCE = 0.6f
    }
}
