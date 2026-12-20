package com.example.basketshot

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF

/** Pezzi di grafica condivisi dalle varie schermate. */
object Ui {
    private val hi = RectF()

    fun darken(color: Int, f: Float): Int {
        val r = ((color shr 16 and 0xFF) * f).toInt()
        val g = ((color shr 8 and 0xFF) * f).toInt()
        val b = ((color and 0xFF) * f).toInt()
        return (color and 0xFF000000.toInt()) or (r shl 16) or (g shl 8) or b
    }

    /** Bottone con ombra, bordo inferiore scuro e riflesso in alto: sembra "sporgere" dallo schermo. */
    fun button(c: Canvas, r: RectF, color: Int, radius: Float, fill: Paint, stroke: Paint, pressed: Boolean = false) {
        val d = r.height() * 0.07f
        if (!pressed) {
            fill.color = 0x55000000
            c.drawRoundRect(r.left, r.top + d * 1.6f, r.right, r.bottom + d * 1.6f, radius, radius, fill)
        }
        fill.color = darken(color, 0.68f)
        c.drawRoundRect(r, radius, radius, fill)
        fill.color = color
        c.drawRoundRect(r.left, r.top, r.right, r.bottom - (if (pressed) d * 0.4f else d), radius, radius, fill)
        hi.set(r.left + d * 1.2f, r.top + d * 0.7f, r.right - d * 1.2f, r.top + r.height() * 0.46f)
        fill.color = 0x30FFFFFF
        c.drawRoundRect(hi, radius * 0.7f, radius * 0.7f, fill)
        stroke.color = 0x66FFFFFF
        stroke.strokeWidth = 3f
        c.drawRoundRect(r, radius, radius, stroke)
    }
}
