package com.example.basketshot

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF

/** Disegna i cappellini sopra una testa. Usato dal tiratore (di schiena), dal duello (di lato) e dal negozio. */
object HatArt {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val rect = RectF()

    /**
     * (x, y) = centro della testa, r = raggio.
     * facing: +1 guarda a destra, -1 a sinistra, 0 di schiena.
     */
    fun draw(c: Canvas, hat: Hat, x: Float, y: Float, r: Float, facing: Float) {
        val yc = y - r * 0.12f
        when (hat.kind) {
            HatKind.NONE -> {}
            HatKind.CAP -> {
                fill.color = hat.color
                c.drawArc(x - r * 1.08f, yc - r * 1.05f, x + r * 1.08f, yc + r * 1.05f, 180f, 180f, true, fill)
                fill.color = hat.accent
                c.drawCircle(x, yc - r * 1.04f, r * 0.12f, fill)
                if (facing != 0f) {
                    val x0 = x + facing * r * 0.45f
                    val x1 = x + facing * r * 1.75f
                    rect.set(minOf(x0, x1), yc - r * 0.12f, maxOf(x0, x1), yc + r * 0.14f)
                    c.drawRoundRect(rect, r * 0.12f, r * 0.12f, fill)
                } else {
                    rect.set(x - r * 0.45f, yc - r * 0.14f, x + r * 0.45f, yc + r * 0.04f)
                    c.drawRoundRect(rect, r * 0.08f, r * 0.08f, fill)
                }
            }
            HatKind.BEANIE -> {
                fill.color = hat.color
                c.drawArc(x - r * 1.1f, yc - r * 1.3f, x + r * 1.1f, yc + r * 1.25f, 180f, 180f, true, fill)
                fill.color = hat.accent
                rect.set(x - r * 1.12f, yc - r * 0.12f, x + r * 1.12f, yc + r * 0.22f)
                c.drawRoundRect(rect, r * 0.14f, r * 0.14f, fill)
                c.drawCircle(x, yc - r * 1.32f, r * 0.3f, fill)
            }
            HatKind.BAND -> {
                fill.color = hat.color
                rect.set(x - r * 1.04f, y - r * 0.55f, x + r * 1.04f, y - r * 0.2f)
                c.drawRoundRect(rect, r * 0.1f, r * 0.1f, fill)
                fill.color = hat.accent
                rect.set(x - r * 1.04f, y - r * 0.4f, x + r * 1.04f, y - r * 0.33f)
                c.drawRect(rect, fill)
            }
            HatKind.CROWN -> {
                val y0 = y - r * 0.62f
                fill.color = hat.color
                path.reset()
                path.moveTo(x - r * 0.85f, y0)
                path.lineTo(x - r * 0.9f, y0 - r * 0.75f)
                path.lineTo(x - r * 0.45f, y0 - r * 0.38f)
                path.lineTo(x, y0 - r * 0.9f)
                path.lineTo(x + r * 0.45f, y0 - r * 0.38f)
                path.lineTo(x + r * 0.9f, y0 - r * 0.75f)
                path.lineTo(x + r * 0.85f, y0)
                path.close()
                c.drawPath(path, fill)
                fill.color = hat.accent
                c.drawCircle(x, y0 - r * 0.2f, r * 0.13f, fill)
                c.drawCircle(x - r * 0.5f, y0 - r * 0.2f, r * 0.09f, fill)
                c.drawCircle(x + r * 0.5f, y0 - r * 0.2f, r * 0.09f, fill)
            }
        }
    }
}
