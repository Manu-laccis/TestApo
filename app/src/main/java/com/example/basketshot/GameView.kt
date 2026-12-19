package com.example.basketshot

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View
import kotlin.math.min

/** Disegna la partita e trasforma il tocco in tiro. La logica sta in [BasketModel]. */
class GameView(
    context: Context,
    best: Int,
    private val onBest: (Int) -> Unit
) : View(context) {

    private val model = BasketModel(1080f, 2000f, best)
    private var savedBest = best
    private var lastNanos = 0L

    private var dragging = false
    private var startX = 0f
    private var startY = 0f
    private var curX = 0f
    private var curY = 0f

    private val bg = Paint()
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.DEFAULT_BOLD
        color = Color.WHITE
    }
    private val rect = RectF()

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0) {
            model.resize(w.toFloat(), h.toFloat())
            bg.shader = LinearGradient(
                0f, 0f, 0f, h.toFloat(),
                intArrayOf(0xFF0B1F44.toInt(), 0xFF17356B.toInt(), 0xFF2A1B3D.toInt()),
                null,
                Shader.TileMode.CLAMP
            )
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (model.state == BasketModel.State.OVER) {
                    if (model.overAge > 0.6f) model.restart()
                } else if (model.state == BasketModel.State.READY) {
                    dragging = true
                    startX = e.x
                    startY = e.y
                    curX = e.x
                    curY = e.y
                }
            }
            MotionEvent.ACTION_MOVE -> if (dragging) {
                curX = e.x
                curY = e.y
            }
            MotionEvent.ACTION_UP -> if (dragging) {
                dragging = false
                model.launch(startX - e.x, startY - e.y)
            }
            MotionEvent.ACTION_CANCEL -> dragging = false
        }
        return true
    }

    override fun onDraw(canvas: Canvas) {
        val now = System.nanoTime()
        val dt = if (lastNanos == 0L) 0f else (now - lastNanos) / 1_000_000_000f
        lastNanos = now
        model.update(dt)
        if (model.best > savedBest) {
            savedBest = model.best
            onBest(savedBest)
        }

        val w = width.toFloat()
        val h = height.toFloat()
        canvas.drawRect(0f, 0f, w, h, bg)

        drawBackboard(canvas)
        drawAim(canvas)
        drawBall(canvas)
        drawRimAndNet(canvas)
        drawHud(canvas, w, h)
        drawPopup(canvas, w, h)
        if (model.state == BasketModel.State.OVER) drawGameOver(canvas, w, h)

        postInvalidateOnAnimation()
    }

    private fun drawBackboard(c: Canvas) {
        val r = model.radius
        val half = model.halfWidth * 1.45f
        rect.set(model.hoopX - half, model.hoopY - r * 5.2f, model.hoopX + half, model.hoopY - r * 0.4f)
        fill.color = Color.WHITE
        c.drawRoundRect(rect, r * 0.3f, r * 0.3f, fill)
        stroke.color = 0xFFE23B2E.toInt()
        stroke.strokeWidth = r * 0.14f
        val inner = RectF(
            model.hoopX - model.halfWidth * 0.55f, model.hoopY - r * 2.9f,
            model.hoopX + model.halfWidth * 0.55f, model.hoopY - r * 0.9f
        )
        c.drawRect(inner, stroke)
    }

    private fun drawRimAndNet(c: Canvas) {
        val r = model.radius
        val left = model.hoopX - model.halfWidth
        val right = model.hoopX + model.halfWidth
        val y = model.hoopY
        // rete
        stroke.color = 0xCCFFFFFF.toInt()
        stroke.strokeWidth = r * 0.08f
        val bottom = y + r * 2.4f
        val inset = model.halfWidth * 0.45f
        for (i in 0..4) {
            val f = i / 4f
            val topX = left + (right - left) * f
            val botX = left + inset + (right - left - 2 * inset) * f
            c.drawLine(topX, y, botX, bottom, stroke)
        }
        for (k in 1..2) {
            val yy = y + (bottom - y) * k / 3f
            val shrink = inset * k / 3f
            c.drawLine(left + shrink, yy, right - shrink, yy, stroke)
        }
        // cerchio
        fill.color = 0xFFF28C28.toInt()
        stroke.color = 0xFFF28C28.toInt()
        stroke.strokeWidth = model.rimRadius * 2f
        c.drawLine(left, y, right, y, stroke)
        c.drawCircle(left, y, model.rimRadius * 1.3f, fill)
        c.drawCircle(right, y, model.rimRadius * 1.3f, fill)
    }

    private fun drawBall(c: Canvas) {
        val x = model.ballX
        val y = model.ballY
        val r = model.radius
        fill.color = 0xFFF28C28.toInt()
        c.drawCircle(x, y, r, fill)
        stroke.color = 0xFF2B1B0E.toInt()
        stroke.strokeWidth = r * 0.08f
        c.drawCircle(x, y, r, stroke)
        c.drawLine(x - r, y, x + r, y, stroke)
        c.drawLine(x, y - r, x, y + r, stroke)
        c.drawArc(x - r * 1.6f, y - r, x - r * 0.4f, y + r, -60f, 120f, false, stroke)
        c.drawArc(x + r * 0.4f, y - r, x + r * 1.6f, y + r, 120f, 120f, false, stroke)
    }

    /** Puntini della traiettoria prevista e linea elastica mentre si trascina. */
    private fun drawAim(c: Canvas) {
        if (!dragging || model.state != BasketModel.State.READY) return
        val pts = model.trajectory(startX - curX, startY - curY)
        fill.color = Color.WHITE
        for ((i, p) in pts.withIndex()) {
            fill.alpha = (255 * (1f - i / pts.size.toFloat() * 0.8f)).toInt()
            c.drawCircle(p.first, p.second, model.radius * (0.22f - 0.1f * i / pts.size), fill)
        }
        fill.alpha = 255
        stroke.color = 0x88FFFFFF.toInt()
        stroke.strokeWidth = model.radius * 0.12f
        c.drawLine(model.ballX, model.ballY, model.ballX - (startX - curX) * 0.5f, model.ballY - (startY - curY) * 0.5f, stroke)
    }

    private fun drawHud(c: Canvas, w: Float, h: Float) {
        val pad = w * 0.05f
        text.textSize = w * 0.07f
        text.textAlign = Paint.Align.LEFT
        text.color = Color.WHITE
        c.drawText("PUNTI ${model.score}", pad, h * 0.06f, text)
        text.textAlign = Paint.Align.RIGHT
        text.textSize = w * 0.045f
        text.color = 0xFFFFD27A.toInt()
        c.drawText("RECORD ${model.best}", w - pad, h * 0.06f, text)
        text.textAlign = Paint.Align.LEFT
        text.textSize = w * 0.06f
        text.color = 0xFFE23B2E.toInt()
        c.drawText("♥".repeat(model.lives.coerceAtLeast(0)), pad, h * 0.06f + w * 0.085f, text)
        if (model.state == BasketModel.State.READY && model.score == 0 &&
            model.lives == BasketModel.START_LIVES && !dragging
        ) {
            text.textAlign = Paint.Align.CENTER
            text.textSize = w * 0.04f
            text.color = 0xCCFFFFFF.toInt()
            c.drawText("Trascina all'indietro e rilascia per tirare", w / 2f, h * 0.93f, text)
        }
    }

    private fun drawPopup(c: Canvas, w: Float, h: Float) {
        if (model.popup.isEmpty() || model.popupAge > 1.1f || model.state == BasketModel.State.OVER) return
        val t = min(1f, model.popupAge / 1.1f)
        text.textAlign = Paint.Align.CENTER
        text.textSize = w * 0.09f
        text.color = 0xFFFFFFFF.toInt()
        text.alpha = (255 * (1f - t)).toInt()
        c.drawText(model.popup, w / 2f, h * 0.5f - h * 0.05f * t, text)
        text.alpha = 255
    }

    private fun drawGameOver(c: Canvas, w: Float, h: Float) {
        fill.color = 0xAA000000.toInt()
        c.drawRect(0f, 0f, w, h, fill)
        text.textAlign = Paint.Align.CENTER
        text.color = Color.WHITE
        text.textSize = w * 0.12f
        c.drawText("GAME OVER", w / 2f, h * 0.42f, text)
        text.textSize = w * 0.07f
        c.drawText("Punti: ${model.score}", w / 2f, h * 0.5f, text)
        text.color = 0xFFFFD27A.toInt()
        c.drawText("Record: ${model.best}", w / 2f, h * 0.57f, text)
        if (model.overAge > 0.6f) {
            text.color = 0xCCFFFFFF.toInt()
            text.textSize = w * 0.045f
            c.drawText("Tocca per rigiocare", w / 2f, h * 0.68f, text)
        }
    }
}
