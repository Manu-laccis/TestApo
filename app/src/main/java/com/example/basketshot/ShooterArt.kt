package com.example.basketshot

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import kotlin.math.PI
import kotlin.math.sin

/** Il giocatore visto da dietro, con la palla tra le mani. Si china e si inclina verso dove tiri. */
class ShooterArt {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
        color = 0xFFFFFFFF.toInt()
    }

    /**
     * lean: -1..1, verso dove va la palla (destra = positivo).
     * crouch: 0..1, quanto ti stai caricando (più trascini, più si china).
     * jump: 0..1, avanzamento del salto dopo il rilascio (0 = fermo).
     */
    fun draw(
        c: Canvas, w: Float, h: Float, cx: Float, ballX: Float, ballY: Float, ballR: Float,
        lean: Float, crouch: Float, jump: Float, outfit: Outfit,
        tone: Int = 0xFFE0A87A.toInt(), hat: Hat = Hats.all[0]
    ) {
        val feetY = h * 0.975f - (if (jump > 0f) sin(jump * PI.toFloat()) * h * 0.05f else 0f)
        val H = h * 0.125f
        val dy = crouch * h * 0.028f
        val dx = lean * w * 0.03f

        val legW = w * 0.04f
        val gap = w * 0.012f
        val hipY = feetY - 0.42f * H + dy * 0.4f
        val shortsTop = hipY - 0.12f * H

        // Scarpe e gambe
        fill.color = 0xFFFFFFFF.toInt()
        for (s in intArrayOf(-1, 1)) {
            val lx = cx + s * (gap / 2f + legW / 2f) + dx * 0.3f
            c.drawRoundRect(lx - legW * 0.62f, feetY - H * 0.07f, lx + legW * 0.62f, feetY, legW * 0.3f, legW * 0.3f, fill)
        }
        fill.color = tone
        for (s in intArrayOf(-1, 1)) {
            val lx = cx + s * (gap / 2f + legW / 2f) + dx * 0.3f
            c.drawRect(lx - legW / 2f, hipY, lx + legW / 2f, feetY - H * 0.06f, fill)
        }

        // Pantaloncini
        fill.color = outfit.shorts
        val sw = legW * 2f + gap + w * 0.014f
        c.drawRoundRect(cx - sw / 2f + dx * 0.3f, shortsTop, cx + sw / 2f + dx * 0.3f, hipY + H * 0.1f, w * 0.01f, w * 0.01f, fill)

        // Maglia (di schiena, col numero)
        val shoulderY = shortsTop - 0.33f * H + dy
        val shoulderW = w * 0.13f
        val waistW = w * 0.105f
        fill.color = outfit.jersey
        val top = shoulderY
        val bottom = shortsTop + H * 0.02f
        val path = android.graphics.Path().apply {
            moveTo(cx - shoulderW / 2f + dx, top)
            lineTo(cx + shoulderW / 2f + dx, top)
            lineTo(cx + waistW / 2f + dx * 0.3f, bottom)
            lineTo(cx - waistW / 2f + dx * 0.3f, bottom)
            close()
        }
        c.drawPath(path, fill)
        text.color = outfit.number
        text.textSize = H * 0.24f
        c.drawText("7", cx + dx * 0.65f, top + (bottom - top) * 0.62f, text)

        // Braccia alzate verso la palla
        val handY = ballY + ballR * 0.35f
        for (s in intArrayOf(-1, 1)) {
            val sx = cx + s * shoulderW * 0.46f + dx
            val sy = shoulderY + H * 0.04f
            val hx = ballX + s * ballR * 0.85f
            line.strokeWidth = w * 0.03f
            line.color = tone
            c.drawLine(sx, sy, hx, handY, line)
            // manica
            line.color = outfit.jersey
            c.drawLine(sx, sy, sx + (hx - sx) * 0.28f, sy + (handY - sy) * 0.28f, line)
        }

        // Collo e testa (di schiena: capelli)
        val headR = w * 0.03f
        val headX = cx + dx * 1.1f
        val headY = shoulderY - headR * 1.05f
        fill.color = tone
        c.drawRect(headX - headR * 0.4f, shoulderY - headR * 0.6f, headX + headR * 0.4f, shoulderY + H * 0.01f, fill)
        fill.color = outfit.hair
        c.drawCircle(headX, headY, headR, fill)
        HatArt.draw(c, hat, headX, headY, headR, 0f)
    }
}
