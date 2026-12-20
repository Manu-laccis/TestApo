package com.example.basketshot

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
class ShootoutGame(profile: Profile, private val onExit: () -> Unit) {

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
    private val ballColors = intArrayOf(
        Skins.byId(profile.selected).base,
        Skins.byId(if (profile.selected == "ice") "fire" else "ice").base
    )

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
        bg.shader = LinearGradient(
            0f, 0f, 0f, h,
            intArrayOf(0xFF0B1F44.toInt(), 0xFF17356B.toInt(), 0xFF2A1B3D.toInt()),
            null, Shader.TileMode.CLAMP
        )
    }

    private fun restart() {
        rules.reset()
        for (i in 0..1) {
            models[i].restart()
            seen[i] = models[i].basketCount
            drags[i] = null
            dragIds[i] = -1
        }
    }

    fun start() = restart()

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
        if (rules.winner >= 0) return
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
    }

    private fun drawHalf(c: Canvas, i: Int) {
        val m = models[i]
        val hw = w / 2f
        fill.shader = null
        c.drawRect(0f, 0f, hw, h, bg)
        // pavimento
        fill.color = 0xFF8D5B2E.toInt()
        c.drawRect(0f, h * 0.9f, hw, h, fill)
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
        if (m.ballInNet) drawBall(c, m, i)
        drawRim(c, m)
        if (!m.ballInNet) drawBall(c, m, i)
        // mira
        val d = drags[i]
        if (d != null && m.state == BasketModel.State.READY) {
            fill.color = 0xCCFFFFFF.toInt()
            for ((px, py) in m.trajectory(d.sx - d.cx, d.sy - d.cy)) c.drawCircle(px, py, r * 0.2f, fill)
        }
        // contatore
        text.textAlign = Paint.Align.LEFT
        text.color = Color.WHITE
        text.textSize = 44f
        c.drawText("Canestri: ${rules.counts[i]}", 24f, 64f, text)
        text.textSize = 28f
        text.color = 0xCCFFFFFF.toInt()
        c.drawText("Giocatore ${if (i == 0) 1 else 2}", 24f, 100f, text)
        if (m.popupAge < 1f && m.popup.isNotEmpty() && m.popup != "GAME OVER") {
            text.textAlign = Paint.Align.CENTER
            text.color = 0xFFFFC107.toInt()
            text.textSize = 56f
            c.drawText(m.popup, hw / 2f, h * 0.5f, text)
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
        stroke.color = 0xFFF28C28.toInt()
        stroke.strokeWidth = m.rimRadius * 2f
        c.drawLine(left, y, right, y, stroke)
        fill.color = 0xFFF28C28.toInt()
        c.drawCircle(left, y, m.rimRadius * 1.3f, fill)
        c.drawCircle(right, y, m.rimRadius * 1.3f, fill)
    }

    private fun drawBall(c: Canvas, m: BasketModel, i: Int) {
        val span = (m.restY - m.hoopY).coerceAtLeast(1f)
        val t = ((m.ballY - m.hoopY) / span).coerceIn(0f, 1f)
        val rr = m.radius * (0.6f + 0.4f * t)
        fill.color = ballColors[i]
        c.drawCircle(m.ballX, m.ballY, rr, fill)
        stroke.color = 0x88000000.toInt()
        stroke.strokeWidth = rr * 0.08f
        c.drawLine(m.ballX - rr, m.ballY, m.ballX + rr, m.ballY, stroke)
        c.drawLine(m.ballX, m.ballY - rr, m.ballX, m.ballY + rr, stroke)
    }

    private fun drawWinner(c: Canvas) {
        fill.color = 0xAA000000.toInt()
        c.drawRect(0f, 0f, w, h, fill)
        text.textAlign = Paint.Align.CENTER
        text.color = 0xFFFFC107.toInt()
        text.textSize = 96f
        c.drawText("Giocatore ${if (rules.winner == 0) 1 else 2} vince!", w / 2f, h * 0.42f, text)
        drawButton(c, replayButton(), "Rigioca", 0xFF2E7D32.toInt(), 52f)
    }

    private fun drawButton(c: Canvas, r: RectF, label: String, color: Int, size: Float) {
        fill.color = color
        c.drawRoundRect(r, 30f, 30f, fill)
        stroke.color = 0x88FFFFFF.toInt()
        stroke.strokeWidth = 4f
        c.drawRoundRect(r, 30f, 30f, stroke)
        text.color = Color.WHITE
        text.textAlign = Paint.Align.CENTER
        text.textSize = size
        c.drawText(label, r.centerX(), r.centerY() + size * 0.35f, text)
    }
}
