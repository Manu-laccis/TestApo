package com.example.basketshot

import java.util.Random
import kotlin.math.sin

/** Coriandoli che cadono dall'alto. Solo calcoli: il disegno lo fa GameView. */
class Confetti(private val random: Random = Random()) {

    class Piece(
        var x: Float,
        var y: Float,
        val fall: Float,       // velocità di caduta (px/s)
        val sway: Float,       // ampiezza dell'ondeggiamento (px)
        val swaySpeed: Float,
        var phase: Float,
        var angle: Float,
        val spin: Float,       // gradi al secondo
        val size: Float,
        val color: Int
    )

    val pieces = ArrayList<Piece>()

    private val colors = intArrayOf(
        0xFFFFC107.toInt(), 0xFFE23B2E.toInt(), 0xFF4FC3F7.toInt(),
        0xFF39FF14.toInt(), 0xFFF28C28.toInt(), 0xFFBA68C8.toInt(), 0xFFFFFFFF.toInt()
    )

    /** Sfumature d'oro per il bonus. */
    private val golds = intArrayOf(
        0xFFFFD54F.toInt(), 0xFFFFC107.toInt(), 0xFFFFB300.toInt(), 0xFFFFE082.toInt(), 0xFFFFCA28.toInt()
    )

    /** Fa partire una pioggia di coriandoli su tutta la larghezza dello schermo. */
    fun rain(width: Float, height: Float, count: Int = 90, gold: Boolean = false) {
        val palette = if (gold) golds else colors
        for (i in 0 until count) {
            pieces.add(
                Piece(
                    x = random.nextFloat() * width,
                    y = -random.nextFloat() * height * 0.25f,
                    fall = height * (0.28f + random.nextFloat() * 0.35f),
                    sway = width * (0.01f + random.nextFloat() * 0.03f),
                    swaySpeed = 2f + random.nextFloat() * 3f,
                    phase = random.nextFloat() * 6.28f,
                    angle = random.nextFloat() * 360f,
                    spin = (random.nextFloat() - 0.5f) * 540f,
                    size = width * (0.012f + random.nextFloat() * 0.014f),
                    color = palette[random.nextInt(palette.size)]
                )
            )
        }
    }

    fun update(dt: Float, height: Float) {
        val it = pieces.iterator()
        while (it.hasNext()) {
            val p = it.next()
            p.phase += p.swaySpeed * dt
            p.y += p.fall * dt
            p.x += sin(p.phase) * p.sway * dt * 6f
            p.angle += p.spin * dt
            if (p.y > height + p.size * 2f) it.remove()
        }
    }

    fun clear() = pieces.clear()

    val isActive: Boolean get() = pieces.isNotEmpty()
}
