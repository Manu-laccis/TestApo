package com.example.basketshot

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import java.util.Random
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Lo sfondo: il campo di basket visto da dietro il tiratore, con il pubblico sul fondo.
 * Si disegna una volta sola in una immagine e poi si ricopia a ogni fotogramma.
 */
object CourtArt {

    /** La linea dell'orizzonte (dove finisce il campo e inizia il pubblico), in frazione dell'altezza. */
    const val HORIZON = 0.36f

    fun render(w: Int, h: Int): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val wf = w.toFloat()
        val hf = h.toFloat()
        val horizon = hf * HORIZON
        val p = Paint(Paint.ANTI_ALIAS_FLAG)

        // Parete
        p.shader = LinearGradient(0f, 0f, 0f, horizon, 0xFF0A1128.toInt(), 0xFF1B2A57.toInt(), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, wf, horizon, p)
        p.shader = null

        // Pubblico: file di teste colorate
        val rnd = Random(7)
        val crowd = intArrayOf(
            0xFF3B4A7A.toInt(), 0xFF5C3B6B.toInt(), 0xFF2F6B6B.toInt(), 0xFF7A4B3B.toInt(),
            0xFF8A6B2F.toInt(), 0xFF4A5C8A.toInt(), 0xFF6B2F3B.toInt()
        )
        val rows = 6
        for (row in 0 until rows) {
            val r = wf * (0.012f + 0.0022f * row)
            val y = horizon * 0.34f + row * horizon * 0.095f
            val step = r * 2.3f
            var x = if (row % 2 == 0) 0f else step / 2f
            while (x < wf + step) {
                p.color = crowd[rnd.nextInt(crowd.size)]
                p.alpha = 190
                c.drawCircle(x, y, r, p)
                c.drawRoundRect(x - r * 1.05f, y + r * 0.9f, x + r * 1.05f, y + r * 2.4f, r * 0.6f, r * 0.6f, p)
                x += step
            }
        }
        p.alpha = 255

        // Fari
        for (fx in floatArrayOf(0.18f, 0.5f, 0.82f)) {
            p.shader = RadialGradient(fx * wf, 0f, wf * 0.42f, 0x44FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, wf, horizon, p)
        }
        p.shader = null

        // Cartellone pubblicitario lungo il bordo del campo
        val bandTop = horizon - hf * 0.032f
        p.color = 0xFFE23B2E.toInt()
        c.drawRect(0f, bandTop, wf, horizon, p)
        p.color = Color_WHITE
        p.typeface = Typeface.DEFAULT_BOLD
        p.textSize = (horizon - bandTop) * 0.62f
        p.textAlign = Paint.Align.CENTER
        val label = "BASKET SHOT   ★   BASKET SHOT   ★   BASKET SHOT"
        c.drawText(label, wf / 2f, horizon - (horizon - bandTop) * 0.22f, p)

        // Parquet
        p.shader = LinearGradient(0f, horizon, 0f, hf, 0xFFB5773A.toInt(), 0xFFDDA05A.toInt(), Shader.TileMode.CLAMP)
        c.drawRect(0f, horizon, wf, hf, p)
        p.shader = null

        // Assi del parquet: convergono verso un punto lontano
        val vy = horizon - hf * 0.05f
        val f = (horizon - vy) / (hf - vy)
        p.style = Paint.Style.STROKE
        p.strokeWidth = 2f
        p.color = 0x24000000
        for (k in -6..14) {
            val xb = k * wf / 8f
            val xt = wf / 2f + (xb - wf / 2f) * f
            c.drawLine(xt, horizon, xb, hf, p)
        }
        // Giunti trasversali, sempre più radi verso il fondo
        p.color = 0x16000000
        for (i in 1..16) {
            val t = Math.pow(i / 16.0, 1.8).toFloat()
            val y = horizon + t * (hf - horizon)
            c.drawLine(0f, y, wf, y, p)
        }
        p.style = Paint.Style.FILL

        // Ombra sul campo vicino alla parete
        p.shader = LinearGradient(0f, horizon, 0f, horizon + hf * 0.08f, 0x66000000, 0x00000000, Shader.TileMode.CLAMP)
        c.drawRect(0f, horizon, wf, horizon + hf * 0.08f, p)
        p.shader = null

        // Segni del campo (in prospettiva)
        fun px(u: Float, t: Float) = wf / 2f + u * (0.30f + 0.70f * t) * wf * 0.65f
        fun py(t: Float) = horizon + t * (hf - horizon)

        // Area colorata
        val key = Path().apply {
            moveTo(px(-0.22f, 0f), py(0f))
            lineTo(px(0.22f, 0f), py(0f))
            lineTo(px(0.22f, 0.45f), py(0.45f))
            lineTo(px(-0.22f, 0.45f), py(0.45f))
            close()
        }
        p.color = 0x66B5442F
        c.drawPath(key, p)

        p.style = Paint.Style.STROKE
        p.strokeWidth = wf * 0.006f
        p.color = 0xDDFFFFFF.toInt()
        c.drawPath(key, p)
        c.drawLine(px(-1.4f, 0f), py(0f), px(1.4f, 0f), py(0f), p) // linea di fondo

        // Cerchio del tiro libero
        val circle = Path()
        for (i in 0..60) {
            val a = i * 2.0 * PI / 60.0
            val x = px((0.22 * cos(a)).toFloat(), (0.45 + 0.13 * sin(a)).toFloat())
            val y = py((0.45 + 0.13 * sin(a)).toFloat())
            if (i == 0) circle.moveTo(x, y) else circle.lineTo(x, y)
        }
        c.drawPath(circle, p)

        // Arco da tre punti con le due linee dritte laterali
        val arc = Path()
        for (i in 0..40) {
            val th = (-80.0 + 160.0 * i / 40.0) * PI / 180.0
            val u = (0.95 * sin(th)).toFloat()
            val t = (0.04 + 0.78 * cos(th)).toFloat()
            if (i == 0) arc.moveTo(px(u, t), py(t)) else arc.lineTo(px(u, t), py(t))
        }
        c.drawPath(arc, p)
        val sideU = (0.95 * sin(80.0 * PI / 180.0)).toFloat()
        val sideT = (0.04 + 0.78 * cos(80.0 * PI / 180.0)).toFloat()
        c.drawLine(px(-sideU, 0f), py(0f), px(-sideU, sideT), py(sideT), p)
        c.drawLine(px(sideU, 0f), py(0f), px(sideU, sideT), py(sideT), p)
        p.style = Paint.Style.FILL
        return bmp
    }

    private const val Color_WHITE = -1
}
