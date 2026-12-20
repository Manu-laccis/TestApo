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
 * 1 vs 1 Basket: due giocatori sullo stesso schermo che corrono verso il canestro avversario.
 * Disegna in un mondo alto [Basket1v1Model.H] unità, scalato sullo schermo. La logica sta in [Basket1v1Model].
 */
class Basket1v1Game(private val profile: Profile, private val onExit: () -> Unit) {

    private val model = Basket1v1Model(1600f)
    private var sc = 1f
    private var worldW = 1600f
    private val pointers = HashMap<Int, Pair<Float, Float>>()
    private val confetti = Confetti()
    private var shownWinner = -1

    private var outfits = arrayOf(Outfits.all[0], Outfits.all[0])
    private var tones = IntArray(2)
    private var hats = arrayOf(Hats.all[0], Hats.all[0])

    /** Rilegge l'aspetto dal profilo: può essere cambiato nel menu ASPETTO dopo aver creato la schermata. */
    private fun refreshLook() {
        val mine = Outfits.byId(profile.selectedOutfit)
        outfits = arrayOf(mine, Outfits.byId(if (mine.id == "blue") "red" else "blue"))
        tones = intArrayOf(SkinTones.byId(profile.selectedTone).color, SkinTones.byId(profile.selectedTone2).color)
        hats = arrayOf(Hats.byId(profile.selectedHat), Hats.byId(profile.selectedHat2))
    }

    init { refreshLook() }

    private val bg = Paint()
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.DEFAULT_BOLD
        color = Color.WHITE
    }
    private val rect = RectF()
    private val path = android.graphics.Path()

    fun resize(width: Int, height: Int) {
        sc = height / Basket1v1Model.H
        worldW = width / sc
        model.resize(worldW)
        bg.shader = LinearGradient(
            0f, 0f, 0f, Basket1v1Model.GROUND,
            intArrayOf(0xFF140B2E.toInt(), 0xFF3A1C5A.toInt(), 0xFFE0704A.toInt()),
            floatArrayOf(0f, 0.65f, 1f), Shader.TileMode.CLAMP
        )
    }

    fun start() {
        refreshLook()
        model.restart()
        pointers.clear()
        confetti.clear()
        shownWinner = -1
        applyInput() // niente comandi rimasti "premuti" dalla partita precedente
    }

    // ------------------------------------------------------------------ pulsanti

    private val bTop = 790f
    private val bH = 95f
    private fun left(side: Int) = if (side == 1) RectF(30f, bTop, 160f, bTop + bH) else RectF(worldW - 320f, bTop, worldW - 190f, bTop + bH)
    private fun right(side: Int) = if (side == 1) RectF(180f, bTop, 310f, bTop + bH) else RectF(worldW - 160f, bTop, worldW - 30f, bTop + bH)
    private fun jump(side: Int) = if (side == 1) RectF(worldW / 2f - 230f, bTop, worldW / 2f - 60f, bTop + bH) else RectF(worldW / 2f + 60f, bTop, worldW / 2f + 230f, bTop + bH)
    private fun exitButton() = RectF(worldW / 2f - 70f, 12f, worldW / 2f + 70f, 58f)
    private fun replayButton() = RectF(worldW / 2f - 200f, 520f, worldW / 2f + 200f, 630f)

    // ------------------------------------------------------------------ tocco

    fun touch(e: MotionEvent) {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val i = e.actionIndex
                val x = e.getX(i) / sc
                val y = e.getY(i) / sc
                pointers[e.getPointerId(i)] = Pair(x, y)
                if (exitButton().contains(x, y)) { onExit(); return }
                if (model.rules.winner >= 0 && replayButton().contains(x, y)) start()
            }
            MotionEvent.ACTION_MOVE -> for (i in 0 until e.pointerCount) {
                pointers[e.getPointerId(i)] = Pair(e.getX(i) / sc, e.getY(i) / sc)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> pointers.remove(e.getPointerId(e.actionIndex))
            MotionEvent.ACTION_CANCEL -> pointers.clear()
        }
        applyInput()
    }

    private fun held(r: RectF) = pointers.values.any { r.contains(it.first, it.second) }

    private fun applyInput() {
        for (s in 0..1) {
            val dir = (if (held(right(s))) 1 else 0) - (if (held(left(s))) 1 else 0)
            model.setInput(s, dir, held(jump(s)))
        }
    }

    // ------------------------------------------------------------------ logica e disegno

    fun update(dt: Float) {
        model.update(dt)
        confetti.update(dt, Basket1v1Model.H)
        val win = model.rules.winner
        if (win >= 0 && shownWinner != win) {
            shownWinner = win
            confetti.rain(worldW, Basket1v1Model.H, 150, gold = true)
        }
    }

    fun draw(c: Canvas) {
        c.save()
        c.scale(sc, sc)
        drawCourt(c)
        drawHoop(c, 0, true)
        drawHoop(c, 1, false)
        drawPickup(c)
        for (s in 1 downTo 0) drawPlayer(c, s)
        drawHud(c)
        drawControls(c)
        if (model.rules.winner >= 0) drawWinner(c)
        for (p in confetti.pieces) {
            fill.color = p.color
            c.save()
            c.translate(p.x, p.y)
            c.rotate(p.angle)
            c.drawRect(-p.size, -p.size * 0.5f, p.size, p.size * 0.5f, fill)
            c.restore()
        }
        c.restore()
    }

    private fun drawCourt(c: Canvas) {
        val g = Basket1v1Model.GROUND
        c.drawRect(0f, 0f, worldW, g, bg)
        // pubblico lontano: file di teste scure
        fill.color = 0x30000000
        var cx = 20f
        var row = 0
        while (cx < worldW) {
            val cy = 300f + (row % 3) * 22f + kotlin.math.sin(cx * 0.05f) * 6f
            c.drawCircle(cx, cy, 15f, fill)
            c.drawRoundRect(cx - 20f, cy + 12f, cx + 20f, cy + 80f, 12f, 12f, fill)
            cx += 46f
            row++
        }
        // colonne
        fill.color = 0x22000000
        var x = 80f
        while (x < worldW) {
            c.drawRect(x, 120f, x + 40f, g, fill)
            x += 220f
        }
        // fasci dei riflettori
        fill.color = 0x12FFF3C4
        for (sx in floatArrayOf(worldW * 0.3f, worldW * 0.7f)) {
            path.reset()
            path.moveTo(sx - 18f, 0f)
            path.lineTo(sx + 18f, 0f)
            path.lineTo(sx + 240f, g)
            path.lineTo(sx - 240f, g)
            path.close()
            c.drawPath(path, fill)
        }
        // parquet a listelli
        fill.color = 0xFF8D5B2E.toInt()
        c.drawRect(0f, g, worldW, Basket1v1Model.H, fill)
        stroke.color = 0x22000000
        stroke.strokeWidth = 3f
        var px = 0f
        while (px < worldW) {
            c.drawLine(px, g, px - 60f, Basket1v1Model.H, stroke)
            px += 110f
        }
        fill.color = 0xFFB07A44.toInt()
        c.drawRect(0f, g, worldW, g + 14f, fill)
        fill.color = 0x30000000
        c.drawRect(0f, g + 14f, worldW, g + 30f, fill)
        // linee del campo: centrale e aree sotto i canestri
        stroke.color = 0x66FFFFFF
        stroke.strokeWidth = 4f
        c.drawLine(worldW / 2f, g + 14f, worldW / 2f, Basket1v1Model.H, stroke)
        for (hx in floatArrayOf(model.targetX(0), model.targetX(1))) {
            val dir = if (hx < worldW / 2f) 1f else -1f
            val x1 = hx + dir * 330f
            c.drawLine(hx - dir * 90f, g + 44f, x1, g + 44f, stroke)
            c.drawLine(x1, g + 44f, x1 + dir * 30f, Basket1v1Model.H, stroke)
        }
        // blocco centrale a mattoni
        rect.set(worldW / 2f - Basket1v1Model.BLOCK_W / 2f, Basket1v1Model.BLOCK_TOP, worldW / 2f + Basket1v1Model.BLOCK_W / 2f, g)
        fill.color = 0xFF455A64.toInt()
        c.drawRoundRect(rect, 10f, 10f, fill)
        stroke.color = 0x33000000
        stroke.strokeWidth = 3f
        var by = rect.top + 30f
        while (by < g) {
            c.drawLine(rect.left, by, rect.right, by, stroke)
            by += 30f
        }
        c.drawLine(rect.centerX(), rect.top + 30f, rect.centerX(), rect.top + 60f, stroke)
        c.drawLine(rect.centerX() - 20f, rect.top + 60f, rect.centerX() - 20f, rect.top + 90f, stroke)
        stroke.color = 0xFFFFC107.toInt()
        stroke.strokeWidth = 8f
        c.drawLine(rect.left, rect.top, rect.right, rect.top, stroke)
    }

    /** Canestro vicino al bordo: side 0 = sinistra (lo raggiunge il giocatore 1), 1 = destra. */
    private fun drawHoop(c: Canvas, side: Int, leftSide: Boolean) {
        val hx = model.targetX(if (leftSide) 0 else 1)
        val dir = if (leftSide) 1f else -1f
        val g = Basket1v1Model.GROUND
        val y = Basket1v1Model.HOOP_Y
        stroke.color = 0xFF90A4AE.toInt()
        stroke.strokeWidth = 14f
        val poleX = hx - dir * 70f
        c.drawLine(poleX, g, poleX, y - 40f, stroke)
        rect.set(minOf(poleX, poleX + dir * 14f), y - 120f, maxOf(poleX, poleX + dir * 14f), y + 10f)
        fill.color = Color.WHITE
        c.drawRoundRect(rect, 6f, 6f, fill)
        // rete e cerchio
        stroke.color = 0xCCFFFFFF.toInt()
        stroke.strokeWidth = 3f
        for (k in 0..4) {
            val tx = hx - 40f + k * 20f
            c.drawLine(tx, y, hx - 24f + k * 12f, y + 60f, stroke)
        }
        stroke.color = 0xFFF28C28.toInt()
        stroke.strokeWidth = 9f
        c.drawLine(hx - 44f, y, hx + 44f, y, stroke)
        // alone sul canestro che si deve raggiungere
        fill.color = if (leftSide) 0x331565C0 else 0x33C62828
        c.drawCircle(hx, y + 20f, Basket1v1Model.REACH_X, fill)
    }

    private fun drawPickup(c: Canvas) {
        val pk = model.pickup ?: return
        val y = Basket1v1Model.PICKUP_Y
        val (col, label) = when (pk.type) {
            Basket1v1Model.PickupType.SPEED -> Pair(0xFF43A047.toInt(), "VELOCE")
            Basket1v1Model.PickupType.SLOW -> Pair(0xFF8E24AA.toInt(), "LENTO")
            Basket1v1Model.PickupType.JUMP -> Pair(0xFF1E88E5.toInt(), "SALTO")
        }
        val pulse = 1f + 0.08f * kotlin.math.sin(pk.age * 8f)
        fill.color = col
        c.drawCircle(pk.x, y, Basket1v1Model.PICK_R * pulse, fill)
        stroke.color = Color.WHITE
        stroke.strokeWidth = 4f
        c.drawCircle(pk.x, y, Basket1v1Model.PICK_R * pulse, stroke)
        text.textAlign = Paint.Align.CENTER
        text.textSize = 18f
        text.color = Color.WHITE
        c.drawText(label, pk.x, y + 6f, text)
        text.textSize = 22f
        text.color = 0xCCFFFFFF.toInt()
        c.drawText(if (pk.type == Basket1v1Model.PickupType.SLOW) "per l'avversario" else "per te", pk.x, y - 48f, text)
    }

    private fun drawPlayer(c: Canvas, side: Int) {
        val p = model.players[side]
        val o = outfits[side]
        val x = p.x
        val feet = p.y
        val pw = Basket1v1Model.PW
        val running = p.dir != 0 && p.onGround
        val phase = if (running) kotlin.math.sin(x * 0.11f) else 0f
        // ombra a terra: più piccola quando salta
        val air = ((Basket1v1Model.GROUND - feet) / 260f).coerceIn(0f, 1f)
        fill.color = (0x44 * (1f - air * 0.6f)).toInt() shl 24
        c.drawOval(x - 34f * (1f - air * 0.4f), Basket1v1Model.GROUND - 7f, x + 34f * (1f - air * 0.4f), Basket1v1Model.GROUND + 9f, fill)
        // gambe (si alternano correndo)
        fill.color = tones[side]
        c.drawRect(x - pw * 0.32f + phase * 7f, feet - 26f, x - pw * 0.08f + phase * 7f, feet, fill)
        c.drawRect(x + pw * 0.08f - phase * 7f, feet - 26f, x + pw * 0.32f - phase * 7f, feet, fill)
        fill.color = 0xFFFFFFFF.toInt()
        c.drawRoundRect(x - pw * 0.36f + phase * 7f, feet - 7f, x - pw * 0.05f + phase * 7f, feet, 4f, 4f, fill)
        c.drawRoundRect(x + pw * 0.05f - phase * 7f, feet - 7f, x + pw * 0.36f - phase * 7f, feet, 4f, 4f, fill)
        // pantaloncini e maglia
        fill.color = o.shorts
        c.drawRoundRect(x - pw * 0.42f, feet - 48f, x + pw * 0.42f, feet - 24f, 6f, 6f, fill)
        // braccio dietro
        stroke.strokeWidth = 9f
        stroke.color = Ui.darken(tones[side], 0.85f)
        val armSwing = if (air > 0f) -30f else phase * 18f
        c.drawLine(x, feet - 74f, x - p.facing * 14f - armSwing * 0.3f, feet - 52f + (if (air > 0f) -36f else 0f), stroke)
        fill.color = o.jersey
        c.drawRoundRect(x - pw * 0.46f, feet - 82f, x + pw * 0.46f, feet - 44f, 8f, 8f, fill)
        // numero sulla maglia
        text.textAlign = Paint.Align.CENTER
        text.textSize = 24f
        text.color = o.number
        c.drawText("7", x, feet - 56f, text)
        // braccio davanti (alzato quando salta)
        stroke.color = tones[side]
        c.drawLine(x, feet - 74f, x + p.facing * 20f + armSwing * 0.3f, feet - 50f + (if (air > 0f) -46f else 0f), stroke)
        // collo e testa
        val hr = 17f
        val hy = feet - 98f
        fill.color = tones[side]
        c.drawRect(x - 6f, feet - 86f, x + 6f, feet - 80f, fill)
        c.drawCircle(x, hy, hr, fill)
        fill.color = o.hair
        c.drawArc(x - hr, hy - hr, x + hr, hy + hr, 180f, 180f, true, fill)
        fill.color = Color.WHITE
        c.drawCircle(x + p.facing * 7f, hy - 1f, 3.5f, fill)
        fill.color = 0xFF222222.toInt()
        c.drawCircle(x + p.facing * 8f, hy - 1f, 1.8f, fill)
        HatArt.draw(c, hats[side], x, hy, hr, p.facing)
        // effetti attivi
        if (p.boost > 0f || p.highJump > 0f || p.slow > 0f) {
            stroke.strokeWidth = 5f
            stroke.color = if (p.slow > 0f) 0xFF8E24AA.toInt() else if (p.boost > 0f) 0xFF43A047.toInt() else 0xFF1E88E5.toInt()
            c.drawCircle(x, feet - 55f, 62f, stroke)
        }
    }

    private fun drawHud(c: Canvas) {
        // targhette dei punteggi: giocatore 2 a sinistra (rosso), giocatore 1 a destra (blu)
        for (s in 0..1) {
            val left = s == 1
            val col = if (s == 0) 0xFF1565C0.toInt() else 0xFFC62828.toInt()
            val x0 = if (left) 24f else worldW - 24f - 300f
            rect.set(x0, 14f, x0 + 300f, 82f)
            fill.color = 0xAA000000.toInt()
            c.drawRoundRect(rect, 18f, 18f, fill)
            fill.color = col
            c.drawRoundRect(x0, 14f, x0 + 14f, 82f, 7f, 7f, fill)
            text.textAlign = Paint.Align.LEFT
            text.color = 0xCCFFFFFF.toInt()
            text.textSize = 22f
            c.drawText("GIOCATORE ${if (s == 0) 1 else 2} · a ${ShootoutRules.TARGET}", x0 + 30f, 42f, text)
            text.color = Color.WHITE
            text.textSize = 40f
            text.textAlign = Paint.Align.RIGHT
            c.drawText("${model.rules.counts[s]}", x0 + 284f, 68f, text)
        }
        text.textSize = 24f
        text.color = 0xCCFFFFFF.toInt()
        for (s in 0..1) {
            val p = model.players[s]
            val label = buildString {
                if (p.boost > 0f) append("VELOCE ${p.boost.toInt() + 1}s  ")
                if (p.highJump > 0f) append("SALTO ${p.highJump.toInt() + 1}s  ")
                if (p.slow > 0f) append("LENTO ${p.slow.toInt() + 1}s")
            }
            if (label.isNotEmpty()) {
                text.textAlign = if (s == 1) Paint.Align.LEFT else Paint.Align.RIGHT
                c.drawText(label, if (s == 1) 30f else worldW - 30f, 112f, text)
            }
        }
        drawButton(c, exitButton(), "ESCI", 0xFF37474F.toInt(), 28f)
        if (model.popupAge < 1.0f && model.lastScorer >= 0 && model.rules.winner < 0) {
            text.textAlign = Paint.Align.CENTER
            text.textSize = 90f
            text.color = 0xFFFFC107.toInt()
            text.alpha = (255 * (1f - model.popupAge)).toInt()
            c.drawText("+1 Giocatore ${if (model.lastScorer == 0) 1 else 2}", worldW / 2f, 300f - 40f * model.popupAge, text)
            text.alpha = 255
        }
    }

    private fun drawControls(c: Canvas) {
        for (s in 0..1) {
            val col = if (s == 0) 0xFF1565C0.toInt() else 0xFFC62828.toInt()
            drawPad(c, left(s), "L", col, held(left(s)))
            drawPad(c, right(s), "R", col, held(right(s)))
            drawPad(c, jump(s), "SALTA", col, held(jump(s)))
        }
    }

    private fun drawPad(c: Canvas, r: RectF, label: String, col: Int, on: Boolean) {
        Ui.button(c, r, if (on) Ui.darken(col, 0.8f) else col, 24f, fill, stroke, pressed = on)
        text.color = Color.WHITE
        text.textAlign = Paint.Align.CENTER
        if (label == "L" || label == "R") {
            // freccia disegnata, non dipende dal font del telefono
            val dir = if (label == "L") -1f else 1f
            val cx = r.centerX()
            val cy = r.centerY() + (if (on) 2f else 0f)
            path.reset()
            path.moveTo(cx + dir * 22f, cy)
            path.lineTo(cx - dir * 16f, cy - 24f)
            path.lineTo(cx - dir * 16f, cy + 24f)
            path.close()
            fill.color = Color.WHITE
            c.drawPath(path, fill)
        } else {
            text.textSize = 32f
            c.drawText(label, r.centerX(), r.centerY() + 12f, text)
        }
    }

    private fun drawWinner(c: Canvas) {
        fill.color = 0xAA000000.toInt()
        c.drawRect(0f, 0f, worldW, Basket1v1Model.H, fill)
        text.textAlign = Paint.Align.CENTER
        text.color = 0xFFFFC107.toInt()
        text.textSize = 100f
        c.drawText("Giocatore ${if (model.rules.winner == 0) 1 else 2} vince!", worldW / 2f, 400f, text)
        text.textSize = 56f
        text.color = Color.WHITE
        c.drawText("${model.rules.counts[1]}  -  ${model.rules.counts[0]}", worldW / 2f, 480f, text)
        drawButton(c, replayButton(), "Rigioca", 0xFF2E7D32.toInt(), 52f)
    }

    private fun drawButton(c: Canvas, r: RectF, label: String, color: Int, size: Float) {
        Ui.button(c, r, color, 26f, fill, stroke)
        text.color = Color.WHITE
        text.textAlign = Paint.Align.CENTER
        text.textSize = size
        c.drawText(label, r.centerX(), r.centerY() + size * 0.35f, text)
    }
}
