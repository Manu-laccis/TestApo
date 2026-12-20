package com.example.basketshot

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.view.MotionEvent

/**
 * Tiro a Canestro a due: lo schermo (in pixel) è diviso in due metà indipendenti.
 * Sinistra = Giocatore 2, destra = Giocatore 1. Ogni metà è una partita di tiro con la propria palla e il proprio canestro.
 */
class ShootoutGame(private val profile: Profile, private val onExit: () -> Unit) {

    private class Drag(val sx: Float, val sy: Float) {
        var cx = sx
        var cy = sy
    }

    private val rules = ShootoutRules()
    // indice 0 = giocatore 1 (destra), 1 = giocatore 2 (sinistra)
    private val models = arrayOf(BasketModel(600f, 1000f), BasketModel(600f, 1000f))
    private val seen = IntArray(2)
    private val drags = arrayOfNulls<Drag>(2)
    private val dragIds = IntArray(2) { -1 }
    private var balls = arrayOf(Skins.all[0], Skins.all[0])
    private var outfits = arrayOf(Outfits.all[0], Outfits.all[0])
    private var tones = IntArray(2)
    private var hats = arrayOf(Hats.all[0], Hats.all[0])

    /** Rilegge l'aspetto dal profilo: può essere cambiato nel menu ASPETTO dopo aver creato la schermata. */
    private fun refreshLook() {
        balls = arrayOf(
            Skins.byId(profile.selected),
            Skins.byId(if (profile.selected == "ice") "fire" else "ice")
        )
        val mine = Outfits.byId(profile.selectedOutfit)
        outfits = arrayOf(mine, Outfits.byId(if (mine.id == "blue") "red" else "blue"))
        tones = intArrayOf(SkinTones.byId(profile.selectedTone).color, SkinTones.byId(profile.selectedTone2).color)
        hats = arrayOf(Hats.byId(profile.selectedHat), Hats.byId(profile.selectedHat2))
    }

    init { refreshLook() }
    private val shooters = arrayOf(ShooterArt(), ShooterArt())
    private val jumpAge = floatArrayOf(1f, 1f)
    private val prevState = arrayOf(BasketModel.State.READY, BasketModel.State.READY)
    private val courts = arrayOfNulls<Bitmap>(2)
    private val confetti = Confetti()
    private var shownWinner = -1

    private var w = 1f
    private var h = 1f
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.DEFAULT_BOLD
        color = Color.WHITE
    }
    private val bg = Paint()
    private val rect = RectF()

    val winner get() = rules.winner

    fun resize(width: Int, height: Int) {
        w = width.toFloat()
        h = height.toFloat()
        for (m in models) m.resize(w / 2f, h)
        for (i in 0..1) {
            courts[i]?.recycle()
            courts[i] = try { CourtArt.render(width / 2, height) } catch (_: OutOfMemoryError) { null }
        }
        bg.shader = LinearGradient(
            0f, 0f, 0f, h,
            intArrayOf(0xFF0B1F44.toInt(), 0xFF17356B.toInt(), 0xFF2A1B3D.toInt()),
            null, Shader.TileMode.CLAMP
        )
    }

    private fun restart() {
        refreshLook()
        confetti.clear()
        shownWinner = -1
        rules.reset()
        for (i in 0..1) {
            models[i].restart()
            seen[i] = models[i].basketCount
            jumpAge[i] = 1f
            prevState[i] = BasketModel.State.READY
            drags[i] = null
            dragIds[i] = -1
        }
    }

    fun start() = restart()

    /** Libera le immagini del campo quando la schermata non serve più. */
    fun release() {
        for (i in 0..1) {
            courts[i]?.recycle()
            courts[i] = null
        }
    }

    private fun exitButton() = RectF(w / 2f - 90f, 12f, w / 2f + 90f, 64f)
    private fun replayButton() = RectF(w / 2f - 220f, h * 0.55f, w / 2f + 220f, h * 0.55f + 120f)

    // ------------------------------------------------------------------ tocco

    fun touch(e: MotionEvent) {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val i = e.actionIndex
                down(e.getPointerId(i), e.getX(i), e.getY(i))
            }
            MotionEvent.ACTION_MOVE -> for (i in 0 until e.pointerCount) {
                val side = dragIds.indexOf(e.getPointerId(i))
                if (side >= 0) drags[side]?.let { it.cx = e.getX(i); it.cy = e.getY(i) }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val i = e.actionIndex
                up(e.getPointerId(i), e.getX(i), e.getY(i))
            }
            MotionEvent.ACTION_CANCEL -> for (s in 0..1) { drags[s] = null; dragIds[s] = -1 }
        }
    }

    private fun down(id: Int, x: Float, y: Float) {
        if (exitButton().contains(x, y)) { onExit(); return }
        if (rules.winner >= 0) {
            if (replayButton().contains(x, y)) restart()
            return
        }
        val side = if (x < w / 2f) 1 else 0
        if (drags[side] == null) {
            drags[side] = Drag(x, y)
            dragIds[side] = id
        }
    }

    private fun up(id: Int, x: Float, y: Float) {
        val side = dragIds.indexOf(id)
        if (side < 0) return
        val d = drags[side]
        drags[side] = null
        dragIds[side] = -1
        if (d == null || rules.winner >= 0) return
        models[side].launch(d.sx - x, d.sy - y)
    }

    // ------------------------------------------------------------------ logica

    fun update(dt: Float) {
        confetti.update(dt, h)
        if (rules.winner >= 0) {
            if (shownWinner != rules.winner) {
                shownWinner = rules.winner
                confetti.rain(w, h, 150, gold = true)
            }
            return
        }
        shownWinner = -1
        for (i in 0..1) {
            if (prevState[i] == BasketModel.State.READY && models[i].state == BasketModel.State.FLYING) jumpAge[i] = 0f
            prevState[i] = models[i].state
            jumpAge[i] += dt / 0.4f
        }
        for (i in 0..1) {
            val m = models[i]
            m.update(dt)
            val delta = m.basketCount - seen[i]
            seen[i] = m.basketCount
            if (delta > 0) rules.add(i, delta)
            // niente game over: se finiscono le vite si riparte da capo, il contatore dei canestri resta
            if (m.state == BasketModel.State.OVER) {
                m.restart()
            }
        }
    }

    // ------------------------------------------------------------------ disegno

    fun draw(c: Canvas) {
        for (i in 0..1) {
            val left = if (i == 1) 0f else w / 2f
            c.save()
            c.clipRect(left, 0f, left + w / 2f, h)
            c.translate(left, 0f)
            drawHalf(c, i)
            c.restore()
        }
        stroke.color = 0xAAFFFFFF.toInt()
        stroke.strokeWidth = 4f
        c.drawLine(w / 2f, 0f, w / 2f, h, stroke)
        drawButton(c, exitButton(), "ESCI", 0xFF37474F.toInt(), 30f)
        if (rules.winner >= 0) drawWinner(c)
        drawConfetti(c)
    }

    private fun drawHalf(c: Canvas, i: Int) {
        val m = models[i]
        val hw = w / 2f
        val art = courts[i]
        if (art != null) c.drawBitmap(art, 0f, 0f, null) else c.drawRect(0f, 0f, hw, h, bg)
        // tabellone
        val r = m.radius
        val half = m.halfWidth * 1.45f
        rect.set(m.hoopX - half, m.hoopY - r * 5.2f, m.hoopX + half, m.hoopY - r * 0.4f)
        fill.color = Color.WHITE
        c.drawRoundRect(rect, r * 0.3f, r * 0.3f, fill)
        stroke.color = 0xFFE23B2E.toInt()
        stroke.strokeWidth = r * 0.14f
        rect.set(m.hoopX - m.halfWidth * 0.55f, m.hoopY - r * 2.9f, m.hoopX + m.halfWidth * 0.55f, m.hoopY - r * 0.9f)
        c.drawRect(rect, stroke)
        // giocatore
        val d = drags[i]
        val aiming = d != null && m.state == BasketModel.State.READY
        val pullX = if (aiming) d!!.sx - d.cx else 0f
        val pullY = if (aiming) d!!.sy - d.cy else 0f
        val lean = (-pullX / m.maxPull).coerceIn(-1f, 1f)
        val crouch = (kotlin.math.hypot(pullX, pullY) / m.maxPull).coerceIn(0f, 1f)
        val jump = if (jumpAge[i] in 0f..1f) jumpAge[i] else 0f
        shooters[i].draw(c, hw, h, hw / 2f, hw / 2f, h * 0.82f, r, lean, crouch, jump, outfits[i], tones[i], hats[i])
        // mira
        if (aiming) {
            val pts = m.trajectory(pullX, pullY)
            fill.color = Color.WHITE
            for ((k, p) in pts.withIndex()) {
                fill.alpha = (255 * (1f - k / pts.size.toFloat() * 0.8f)).toInt()
                c.drawCircle(p.first, p.second, r * (0.22f - 0.1f * k / pts.size), fill)
            }
            fill.alpha = 255
        }
        if (m.ballInNet) {
            drawBall(c, m, i)
            drawRim(c, m)
        } else {
            drawRim(c, m)
            drawBall(c, m, i)
        }
        drawHud(c, m, i)
    }

    private fun drawHud(c: Canvas, m: BasketModel, i: Int) {
        val hw = w / 2f
        val u = minOf(hw, h)
        val accent = if (i == 0) 0xFF1565C0.toInt() else 0xFFC62828.toInt()
        // targhetta col contatore
        // Giocatore 1 (metà destra): targhetta a destra, per non finire sotto il tasto ESCI al centro
        val plateLeft = if (i == 0) hw - u * 0.03f - u * 0.38f else u * 0.03f
        rect.set(plateLeft, u * 0.03f, plateLeft + u * 0.38f, u * 0.03f + u * 0.12f)
        fill.color = 0xAA000000.toInt()
        c.drawRoundRect(rect, u * 0.03f, u * 0.03f, fill)
        fill.color = accent
        c.drawRoundRect(rect.left, rect.top, rect.left + u * 0.02f, rect.bottom, u * 0.01f, u * 0.01f, fill)
        text.textAlign = Paint.Align.LEFT
        text.color = Color.WHITE
        text.textSize = u * 0.045f
        c.drawText("Canestri: ${rules.counts[i]}", rect.left + u * 0.04f, rect.top + u * 0.053f, text)
        text.textSize = u * 0.028f
        text.color = 0xCCFFFFFF.toInt()
        c.drawText("Giocatore ${if (i == 0) 1 else 2} · primo a ${ShootoutRules.TARGET}", rect.left + u * 0.04f, rect.top + u * 0.098f, text)
        if (m.popupAge < 1.1f && m.popup.isNotEmpty() && m.popup != "GAME OVER") {
            val t = minOf(1f, m.popupAge / 1.1f)
            text.textAlign = Paint.Align.CENTER
            text.color = 0xFFFFFFFF.toInt()
            text.alpha = (255 * (1f - t)).toInt()
            text.textSize = u * 0.1f
            c.drawText(m.popup, hw / 2f, h * 0.5f - h * 0.05f * t, text)
            text.alpha = 255
        }
        if (m.state == BasketModel.State.READY && rules.counts[i] == 0 && drags[i] == null) {
            text.textAlign = Paint.Align.CENTER
            text.textSize = u * 0.04f
            text.color = 0xCCFFFFFF.toInt()
            c.drawText("Trascina all'indietro e rilascia", hw / 2f, h * 0.70f, text)
        }
    }

    private fun drawRim(c: Canvas, m: BasketModel) {
        val r = m.radius
        val left = m.hoopX - m.halfWidth
        val right = m.hoopX + m.halfWidth
        val y = m.hoopY
        stroke.color = 0xCCFFFFFF.toInt()
        stroke.strokeWidth = r * 0.08f
        val bottom = y + r * 2.4f
        val inset = m.halfWidth * 0.45f
        for (k in 0..4) {
            val f = k / 4f
            c.drawLine(left + (right - left) * f, y, left + inset + (right - left - 2 * inset) * f, bottom, stroke)
        }
        for (k in 1..2) {
            val yy = y + (bottom - y) * k / 3f
            val shrink = inset * k / 3f
            c.drawLine(left + shrink, yy, right - shrink, yy, stroke)
        }
        stroke.color = 0xFFF28C28.toInt()
        stroke.strokeWidth = m.rimRadius * 2f
        c.drawLine(left, y, right, y, stroke)
        fill.color = 0xFFF28C28.toInt()
        c.drawCircle(left, y, m.rimRadius * 1.3f, fill)
        c.drawCircle(right, y, m.rimRadius * 1.3f, fill)
    }

    private fun drawBall(c: Canvas, m: BasketModel, i: Int) {
        val skin = balls[i]
        val span = (m.restY - m.hoopY).coerceAtLeast(1f)
        val far = ((m.restY - m.ballY) / span).coerceIn(0f, 1f)
        val r = m.radius * (1f - 0.22f * far)
        val x = m.ballX
        val y = m.ballY
        if (skin.glow != 0) {
            fill.color = skin.glow
            c.drawCircle(x, y, r * 1.35f, fill)
        }
        fill.color = skin.base
        c.drawCircle(x, y, r, fill)
        stroke.color = skin.seam
        stroke.strokeWidth = r * 0.08f
        c.drawCircle(x, y, r, stroke)
        c.drawLine(x - r, y, x + r, y, stroke)
        c.drawLine(x, y - r, x, y + r, stroke)
        c.drawArc(x - r * 1.6f, y - r, x - r * 0.4f, y + r, -60f, 120f, false, stroke)
        c.drawArc(x + r * 0.4f, y - r, x + r * 1.6f, y + r, 120f, 120f, false, stroke)
    }

    private fun drawWinner(c: Canvas) {
        fill.color = 0xAA000000.toInt()
        c.drawRect(0f, 0f, w, h, fill)
        val u = minOf(w / 2f, h)
        text.textAlign = Paint.Align.CENTER
        text.color = 0xFFFFC107.toInt()
        text.textSize = u * 0.14f
        c.drawText("Giocatore ${if (rules.winner == 0) 1 else 2} vince!", w / 2f, h * 0.42f, text)
        text.textSize = u * 0.07f
        text.color = Color.WHITE
        c.drawText("${rules.counts[1]}  -  ${rules.counts[0]}", w / 2f, h * 0.5f, text)
        drawButton(c, replayButton(), "Rigioca", 0xFF2E7D32.toInt(), 52f)
    }

    private fun drawConfetti(c: Canvas) {
        for (p in confetti.pieces) {
            fill.color = p.color
            c.save()
            c.translate(p.x, p.y)
            c.rotate(p.angle)
            c.drawRect(-p.size, -p.size * 0.5f, p.size, p.size * 0.5f, fill)
            c.restore()
        }
    }

    private fun drawButton(c: Canvas, r: RectF, label: String, color: Int, size: Float) {
        Ui.button(c, r, color, 30f, fill, stroke)
        text.color = Color.WHITE
        text.textAlign = Paint.Align.CENTER
        text.textSize = size
        c.drawText(label, r.centerX(), r.centerY() + size * 0.35f, text)
    }
}
