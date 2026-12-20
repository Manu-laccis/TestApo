package com.example.basketshot

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Schermata del duello 1 contro 1 (orizzontale): menu locale/bot, scelta difficoltà e combattimento.
 * Disegna in un mondo alto [DuelModel.H] unità, scalato sullo schermo.
 */
class DuelView(
    context: Context,
    private val profile: Profile,
    private val onExit: () -> Unit
) : View(context) {

    private enum class Screen { MODE, LEVEL, LOOK, LOCAL, SHOOT, BASKET, FIGHT }

    private class Drag(val side: Int, val sx: Float, val sy: Float, val t0: Long) {
        var cx = sx
        var cy = sy
    }

    private class Floater(val x: Float, var y: Float, val text: String, val color: Int, val big: Boolean) {
        var age = 0f
    }

    private class Spark(var x: Float, var y: Float, val vx: Float, var vy: Float, val color: Int) {
        var age = 0f
    }

    private val model = DuelModel()
    private val shoot = ShootoutGame(profile) { screen = Screen.LOCAL }
    private val basket = Basket1v1Game(profile) { screen = Screen.LOCAL }
    private var screen = Screen.MODE
    private var vsBot = false
    private var level = BotLevel.MEDIUM
    private var bot: DuelBot? = null
    private var sc = 1f
    private var lastNanos = 0L
    private var fightAge = 0f
    private var shake = 0f
    private val vignette = Paint()
    private var rewardPaid = false
    private var rewardText = ""

    private val drags = HashMap<Int, Drag>()
    private val floaters = mutableListOf<Floater>()
    private val sparks = mutableListOf<Spark>()
    private val rnd = Random.Default

    private val outfits: Array<Outfit>
    private val skins: Array<Skin>
    private var tones: IntArray = IntArray(2)
    private var hats: Array<Hat> = arrayOf(Hats.all[0], Hats.all[0])

    private fun applyLook() {
        tones = intArrayOf(SkinTones.byId(profile.selectedTone).color, SkinTones.byId(profile.selectedTone2).color)
        hats = arrayOf(Hats.byId(profile.selectedHat), Hats.byId(profile.selectedHat2))
    }

    init {
        val mine = Outfits.byId(profile.selectedOutfit)
        val theirs = Outfits.byId(if (mine.id == "blue") "red" else "blue")
        outfits = arrayOf(mine, theirs)
        val myBall = Skins.byId(profile.selected)
        val theirBall = Skins.byId(if (myBall.id == "fire") "ice" else "fire")
        skins = arrayOf(myBall, theirBall)
        applyLook()
    }

    private val bg = Paint()
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.DEFAULT_BOLD
        color = Color.WHITE
    }
    private val rect = RectF()
    private val path = Path()

    private val worldW get() = model.w

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0) {
            sc = h / DuelModel.H
            shoot.resize(w, h)
            basket.resize(w, h)
            model.resize(w / sc)
            vignette.shader = android.graphics.RadialGradient(
                worldW / 2f, DuelModel.H / 2f, worldW * 0.62f,
                intArrayOf(0x00000000, 0x00000000, 0x77000000),
                floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP
            )
            bg.shader = LinearGradient(
                0f, 0f, 0f, DuelModel.GROUND,
                intArrayOf(0xFF140B2E.toInt(), 0xFF3A1C5A.toInt(), 0xFFE0704A.toInt()),
                floatArrayOf(0f, 0.65f, 1f),
                Shader.TileMode.CLAMP
            )
        }
    }

    override fun onDetachedFromWindow() {
        shoot.release()
        super.onDetachedFromWindow()
    }

    // ------------------------------------------------------------------ navigazione

    /** Tasto indietro: dal combattimento torna al menu, altrimenti esce dalla modalità. */
    fun onBack() {
        when (screen) {
            Screen.FIGHT -> screen = Screen.MODE
            Screen.LEVEL, Screen.LOOK, Screen.LOCAL -> screen = Screen.MODE
            Screen.SHOOT, Screen.BASKET -> screen = Screen.LOCAL
            Screen.MODE -> onExit()
        }
        drags.clear()
    }

    private fun startFight(bot: Boolean) {
        vsBot = bot
        this.bot = if (bot) DuelBot(model, level) else null
        model.reset()
        model.wins[0] = 0
        model.wins[1] = 0
        newRound()
        screen = Screen.FIGHT
    }

    private fun newRound() {
        model.reset()
        floaters.clear()
        sparks.clear()
        drags.clear()
        bot = if (vsBot) DuelBot(model, level) else null
        fightAge = 0f
        rewardPaid = false
        rewardText = ""
    }

    // ------------------------------------------------------------------ pulsanti

    private fun button(i: Int, top: Float = 290f, step: Float = 140f, hgt: Float = 110f): RectF {
        val cx = worldW / 2f
        return RectF(cx - 300f, top + i * step, cx + 300f, top + i * step + hgt)
    }

    private fun exitButton(): RectF = RectF(worldW / 2f - 90f, 18f, worldW / 2f + 90f, 74f)

    private fun lookRow(r: Int) = RectF(worldW / 2f - 330f, 250f + r * 120f, worldW / 2f + 330f, 250f + r * 120f + 100f)
    private fun lookArrow(r: Int, right: Boolean): RectF {
        val b = lookRow(r)
        return if (right) RectF(b.right - 110f, b.top, b.right, b.bottom) else RectF(b.left, b.top, b.left + 110f, b.bottom)
    }

    private fun <T> cycle(list: List<T>, cur: T, dir: Int): T =
        list[((list.indexOf(cur).coerceAtLeast(0)) + dir + list.size) % list.size]

    private fun lookDown(x: Float, y: Float) {
        if (lookRow(4).contains(x, y)) { screen = Screen.MODE; return }
        for (r in 0..3) for (right in listOf(false, true)) {
            if (!lookArrow(r, right).contains(x, y)) continue
            val dir = if (right) 1 else -1
            when (r) {
                0 -> profile.selectHat(cycle(profile.ownedHatIds(), profile.selectedHat, dir))
                1 -> profile.selectTone(cycle(SkinTones.all.map { it.id }, profile.selectedTone, dir))
                2 -> profile.selectHat2(cycle(profile.ownedHatIds(), profile.selectedHat2, dir))
                3 -> profile.selectTone2(cycle(SkinTones.all.map { it.id }, profile.selectedTone2, dir))
            }
            applyLook()
        }
    }

    private fun overButton(i: Int): RectF = button(i, 500f, 130f, 100f)

    private fun levelButton(i: Int): RectF = button(i, 230f, 120f, 100f)

    // ------------------------------------------------------------------ tocco

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (screen == Screen.SHOOT) {
            shoot.touch(e)
            return true
        }
        if (screen == Screen.BASKET) {
            basket.touch(e)
            return true
        }
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val i = e.actionIndex
                down(e.getPointerId(i), e.getX(i) / sc, e.getY(i) / sc)
            }
            MotionEvent.ACTION_MOVE -> for (i in 0 until e.pointerCount) {
                drags[e.getPointerId(i)]?.let {
                    it.cx = e.getX(i) / sc
                    it.cy = e.getY(i) / sc
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val i = e.actionIndex
                up(e.getPointerId(i), e.getX(i) / sc, e.getY(i) / sc, e.eventTime)
            }
            MotionEvent.ACTION_CANCEL -> drags.clear()
        }
        return true
    }

    private fun down(id: Int, x: Float, y: Float) {
        when (screen) {
            Screen.MODE -> when {
                button(0).contains(x, y) -> screen = Screen.LOCAL
                button(1).contains(x, y) -> screen = Screen.LEVEL
                button(2).contains(x, y) -> screen = Screen.LOOK
                button(3).contains(x, y) -> onExit()
            }
            Screen.LOOK -> lookDown(x, y)
            Screen.LOCAL -> when {
                button(0).contains(x, y) -> startFight(false)
                button(1).contains(x, y) -> { shoot.resize(width, height); shoot.start(); screen = Screen.SHOOT }
                button(2).contains(x, y) -> { basket.resize(width, height); basket.start(); screen = Screen.BASKET }
                button(3).contains(x, y) -> screen = Screen.MODE
            }
            Screen.SHOOT, Screen.BASKET -> {}
            Screen.LEVEL -> when {
                levelButton(0).contains(x, y) -> { level = BotLevel.EASY; startFight(true) }
                levelButton(1).contains(x, y) -> { level = BotLevel.MEDIUM; startFight(true) }
                levelButton(2).contains(x, y) -> { level = BotLevel.HARD; startFight(true) }
                levelButton(3).contains(x, y) -> screen = Screen.MODE
            }
            Screen.FIGHT -> {
                if (exitButton().contains(x, y)) {
                    screen = Screen.MODE
                    drags.clear()
                    return
                }
                if (model.state == DuelModel.State.OVER) {
                    if (model.overAge > 0.5f) {
                        when {
                            overButton(0).contains(x, y) -> newRound()
                            overButton(1).contains(x, y) -> screen = Screen.MODE
                        }
                    }
                    return
                }
                val side = if (vsBot) 0 else if (x < worldW / 2f) 1 else 0
                if (drags.values.none { it.side == side }) {
                    drags[id] = Drag(side, x, y, System.currentTimeMillis())
                }
            }
        }
    }

    private fun up(id: Int, x: Float, y: Float, @Suppress("UNUSED_PARAMETER") t: Long) {
        val d = drags.remove(id) ?: return
        if (model.state != DuelModel.State.FIGHT) return
        val dx = x - d.sx
        val dy = y - d.sy
        if (hypot(dx, dy) < 25f) {
            model.jump(d.side)
            return
        }
        val v = model.velocityFromPull(dx, dy) ?: return
        model.fire(d.side, v[0], v[1])
    }

    // ------------------------------------------------------------------ disegno

    override fun onDraw(canvas: Canvas) {
        val now = System.nanoTime()
        val dt = if (lastNanos == 0L) 0f else min(0.05f, (now - lastNanos) / 1_000_000_000f)
        lastNanos = now

        if (screen == Screen.FIGHT) {
            fightAge += dt
            bot?.update(dt)
            model.update(dt)
            consumeHits()
            if (model.state == DuelModel.State.OVER && !rewardPaid) {
                rewardPaid = true
                if (vsBot && model.winner == 0) {
                    profile.addCoins(level.coinsReward)
                    rewardText = "+${level.coinsReward} monete"
                }
            }
        }
        updateEffects(dt)

        if (screen == Screen.SHOOT) {
            shoot.update(dt)
            shoot.draw(canvas)
            postInvalidateOnAnimation()
            return
        }

        if (screen == Screen.BASKET) {
            basket.update(dt)
            basket.draw(canvas)
            postInvalidateOnAnimation()
            return
        }

        canvas.save()
        canvas.scale(sc, sc)
        if (shake > 0f && screen == Screen.FIGHT) {
            canvas.translate((rnd.nextFloat() - 0.5f) * 2f * shake * 40f, (rnd.nextFloat() - 0.5f) * 2f * shake * 40f)
        }
        drawArena(canvas)
        canvas.drawRect(-60f, -60f, worldW + 60f, DuelModel.H + 60f, vignette)
        if (screen == Screen.FIGHT) {
            drawFight(canvas)
        } else {
            drawFighterPreview(canvas)
            when (screen) { Screen.MODE -> drawModeMenu(canvas); Screen.LOOK -> drawLookMenu(canvas); Screen.LOCAL -> drawLocalMenu(canvas); else -> drawLevelMenu(canvas) }
        }
        canvas.restore()
        postInvalidateOnAnimation()
    }

    private fun consumeHits() {
        for (h in model.hits) {
            val head = h.head
            floaters += Floater(
                h.x, h.y - 20f,
                if (head) "TESTA! -${h.damage.toInt()}" else "-${h.damage.toInt()}",
                if (head) 0xFFFFD54F.toInt() else 0xFFFFFFFF.toInt(), head
            )
            val col = skins[1 - h.target].base
            repeat(if (head) 18 else 11) {
                val a = rnd.nextFloat() * 2f * PI.toFloat()
                val v = 150f + rnd.nextFloat() * 350f
                sparks += Spark(h.x, h.y, cos(a) * v, sin(a) * v - 120f, if (it % 3 == 0) 0xFFFFFFFF.toInt() else col)
            }
        }
        if (model.hits.isNotEmpty()) {
            shake = maxOf(shake, if (model.hits.any { it.head }) 0.45f else 0.25f)
        }
        model.hits.clear()
    }

    private fun updateEffects(dt: Float) {
        shake = maxOf(0f, shake - dt * 1.6f)
        floaters.removeAll { it.age > 1f }
        for (f in floaters) {
            f.age += dt
            f.y -= 80f * dt
        }
        sparks.removeAll { it.age > 0.6f }
        for (s in sparks) {
            s.age += dt
            s.vy += 900f * dt
            s.x += s.vx * dt
            s.y += s.vy * dt
        }
    }

    private fun drawArena(c: Canvas) {
        val w = worldW
        fill.shader = null
        c.drawRect(0f, 0f, w, DuelModel.GROUND, bg)
        // Colonne lontane dell'arena
        fill.color = 0x22000000
        var x = 80f
        while (x < w) {
            c.drawRect(x, 330f, x + 70f, DuelModel.GROUND, fill)
            x += 260f
        }
        // Riflettori
        fill.color = 0x14FFF3C4
        for (cx in floatArrayOf(w * 0.3f, w * 0.7f)) {
            path.reset()
            path.moveTo(cx - 20f, 0f)
            path.lineTo(cx + 20f, 0f)
            path.lineTo(cx + 260f, DuelModel.GROUND)
            path.lineTo(cx - 260f, DuelModel.GROUND)
            path.close()
            c.drawPath(path, fill)
        }
        fill.color = 0xFF2B2438.toInt()
        c.drawRect(0f, DuelModel.GROUND, w, DuelModel.H, fill)
        fill.color = 0xFF5B4B7A.toInt()
        c.drawRect(0f, DuelModel.GROUND, w, DuelModel.GROUND + 8f, fill)
        line.color = 0x33FFFFFF
        line.strokeWidth = 4f
        c.drawLine(w / 2f, DuelModel.GROUND + 20f, w / 2f, DuelModel.H, line)
    }

    private fun drawFighterPreview(c: Canvas) {
        for (f in model.fighters) drawFighter(c, f, null)
    }

    private fun drawFight(c: Canvas) {
        for (f in model.fighters) drawFighter(c, f, drags.values.firstOrNull { it.side == f.side })
        for (d in drags.values) drawAim(c, d)
        for (s in model.shots) drawShot(c, s.x, s.y, s.vx, s.vy, SHOT_R, skins[s.owner], s.spin, true)
        for (s in sparks) {
            fill.color = withAlpha(s.color, 1f - s.age / 0.6f)
            c.drawCircle(s.x, s.y, 7f, fill)
        }
        drawHud(c)
        for (f in floaters) {
            text.textAlign = Paint.Align.CENTER
            text.textSize = if (f.big) 62f else 46f
            text.color = withAlpha(f.color, 1f - f.age)
            c.drawText(f.text, f.x, f.y, text)
        }
        if (fightAge < 6f) {
            text.textAlign = Paint.Align.CENTER
            text.textSize = 34f
            text.color = withAlpha(Color.WHITE, min(1f, (6f - fightAge)))
            val hint = if (vsBot) "Trascina all'indietro e rilascia per tirare · tocca per saltare"
            else "Metà destra: G1 · metà sinistra: G2 · trascina all'indietro per tirare, tocca per saltare"
            c.drawText(hint, worldW / 2f, 840f, text)
        }
        if (model.state == DuelModel.State.OVER) drawOver(c)
    }

    private fun drawAim(c: Canvas, d: Drag) {
        val f = model.fighters[d.side]
        if (model.state != DuelModel.State.FIGHT || !f.alive) return
        val v = model.velocityFromPull(d.cx - d.sx, d.cy - d.sy) ?: return
        var x = model.muzzleX(d.side)
        var y = model.muzzleY(d.side)
        var vx = v[0]
        var vy = v[1]
        val ready = f.reload <= 0f
        fill.color = if (ready) 0xCCFFFFFF.toInt() else 0x55FFFFFF
        repeat(22) {
            c.drawCircle(x, y, 7f, fill)
            repeat(4) {
                vy += DuelModel.GRAVITY * 0.0125f
                x += vx * 0.0125f
                y += vy * 0.0125f
            }
        }
    }

    private fun drawShot(c: Canvas, x: Float, y: Float, vx: Float, vy: Float, r: Float, skin: Skin, spin: Float, trail: Boolean) {
        if (trail) {
            for (i in 1..5) {
                fill.color = withAlpha(if (skin.glow != 0) skin.glow else skin.base, 0.35f - i * 0.06f)
                c.drawCircle(x - vx * 0.012f * i, y - vy * 0.012f * i, r * (1f - i * 0.12f), fill)
            }
        }
        if (skin.glow != 0) {
            fill.color = withAlpha(skin.glow, 0.5f)
            c.drawCircle(x, y, r * 1.5f, fill)
        }
        // Punte, per far capire che è un'arma
        fill.color = skin.seam
        for (k in 0 until 8) {
            val a = spin + k * (PI.toFloat() / 4f)
            val ca = cos(a)
            val sa = sin(a)
            path.reset()
            path.moveTo(x + cos(a - 0.22f) * r * 0.9f, y + sin(a - 0.22f) * r * 0.9f)
            path.lineTo(x + ca * r * 1.55f, y + sa * r * 1.55f)
            path.lineTo(x + cos(a + 0.22f) * r * 0.9f, y + sin(a + 0.22f) * r * 0.9f)
            path.close()
            c.drawPath(path, fill)
        }
        fill.color = skin.base
        c.drawCircle(x, y, r, fill)
        line.color = skin.seam
        line.strokeWidth = r * 0.12f
        c.drawCircle(x, y, r, line)
        c.drawLine(x - r * cos(spin), y - r * sin(spin), x + r * cos(spin), y + r * sin(spin), line)
    }

    private fun drawFighter(c: Canvas, f: Fighter, drag: Drag?) {
        val o = outfits[f.side]
        val dir = if (f.side == 0) -1f else 1f // verso l'avversario
        val feet = DuelModel.GROUND - f.lift
        val x = f.x
        val skin = tones[f.side]
        val flash = f.flash > 0f
        val body = if (flash) Color.WHITE else o.jersey
        val shorts = if (flash) Color.WHITE else o.shorts
        val dead = !f.alive

        if (dead) {
            // Sconfitto: steso a terra
            line.strokeWidth = 24f
            line.color = body
            c.drawLine(x - dir * 90f, DuelModel.GROUND - 14f, x + dir * 30f, DuelModel.GROUND - 14f, line)
            line.color = shorts
            c.drawLine(x + dir * 30f, DuelModel.GROUND - 14f, x + dir * 100f, DuelModel.GROUND - 14f, line)
            fill.color = skin
            c.drawCircle(x - dir * 120f, DuelModel.GROUND - 22f, DuelModel.HEAD_R, fill)
            HatArt.draw(c, hats[f.side], x - dir * 120f, DuelModel.GROUND - 22f, DuelModel.HEAD_R, -dir)
            return
        }

        // Ombra a terra
        fill.color = 0x33000000
        val sh = 1f - min(1f, f.lift / 300f) * 0.5f
        c.drawOval(x - 50f * sh, DuelModel.GROUND - 8f, x + 50f * sh, DuelModel.GROUND + 14f, fill)

        val hipY = feet - 68f
        // Gambe
        line.strokeWidth = 16f
        line.color = shorts
        c.drawLine(x, hipY, x - 24f, feet - 4f, line)
        c.drawLine(x, hipY, x + 24f, feet - 4f, line)
        // Il busto "respira" appena
        val bob = if (screen == Screen.FIGHT && f.lift <= 0f) sin(fightAge * 4.2f + f.side * 1.7f) * 3f else 0f
        c.save()
        c.translate(0f, bob)
        // Braccio dietro
        line.strokeWidth = 13f
        line.color = body
        c.drawLine(x, feet - 118f, x - dir * 34f, feet - 76f, line)
        // Torso
        line.strokeWidth = 28f
        line.color = body
        c.drawLine(x, feet - 126f, x, hipY, line)
        // Testa
        val headY = feet - DuelModel.BODY_H - DuelModel.HEAD_R * 0.6f
        fill.color = skin
        c.drawCircle(x, headY, DuelModel.HEAD_R, fill)
        fill.color = if (flash) Color.WHITE else o.hair
        c.drawArc(x - DuelModel.HEAD_R, headY - DuelModel.HEAD_R, x + DuelModel.HEAD_R, headY + DuelModel.HEAD_R, 180f, 180f, true, fill)
        fill.color = 0xFF222222.toInt()
        c.drawCircle(x + dir * 12f, headY + 2f, 4f, fill)
        HatArt.draw(c, hats[f.side], x, headY, DuelModel.HEAD_R, dir)
        // Braccio davanti con la palla in mano
        var hx = model.muzzleX(f.side)
        var hy = model.muzzleY(f.side)
        if (drag != null && f.reload <= 0f) {
            val dx = drag.cx - drag.sx
            val dy = drag.cy - drag.sy
            val m = hypot(dx, dy)
            if (m > 1f) {
                val k = min(m, 60f) / m
                hx += dx * k
                hy += dy * k
            }
        }
        line.strokeWidth = 13f
        line.color = body
        c.drawLine(x, feet - 118f, hx, hy, line)
        fill.color = skin
        c.drawCircle(hx, hy, 9f, fill)
        if (screen == Screen.FIGHT && f.reload <= 0f && model.state == DuelModel.State.FIGHT) {
            drawShot(c, hx + dir * 4f, hy - 18f, 0f, 0f, 20f, skins[f.side], fightAge * 2f, false)
        }
        c.restore()
        // Barra di ricarica sotto i piedi
        if (screen == Screen.FIGHT && f.reload > 0f) {
            fill.color = 0x55000000
            c.drawRect(x - 40f, DuelModel.GROUND + 26f, x + 40f, DuelModel.GROUND + 36f, fill)
            fill.color = 0xFFFFC107.toInt()
            c.drawRect(x - 40f, DuelModel.GROUND + 26f, x - 40f + 80f * (1f - f.reload / DuelModel.RELOAD), DuelModel.GROUND + 36f, fill)
        }
    }

    private fun name(side: Int): String = when {
        vsBot && side == 0 -> "TU"
        vsBot -> "BOT ${level.label}"
        else -> "GIOCATORE ${side + 1}"
    }

    private fun drawHud(c: Canvas) {
        val w = worldW
        val barW = w / 2f - 200f
        for (side in 0..1) {
            val f = model.fighters[side]
            val left = side == 1
            val x0 = if (left) 60f else w - 60f - barW
            fill.color = 0x99000000.toInt()
            rect.set(x0, 52f, x0 + barW, 92f)
            c.drawRoundRect(rect, 12f, 12f, fill)
            val frac = f.hp / DuelModel.MAX_HP
            fill.color = when {
                frac > 0.5f -> 0xFF4CAF50.toInt()
                frac > 0.25f -> 0xFFFFC107.toInt()
                else -> 0xFFE53935.toInt()
            }
            val fw = barW * frac
            if (left) rect.set(x0, 52f, x0 + fw, 92f) else rect.set(x0 + barW - fw, 52f, x0 + barW, 92f)
            if (fw > 0f) c.drawRoundRect(rect, 12f, 12f, fill)
            text.textSize = 34f
            text.color = Color.WHITE
            text.textAlign = if (left) Paint.Align.LEFT else Paint.Align.RIGHT
            c.drawText(name(side), if (left) x0 else x0 + barW, 40f, text)
            text.textSize = 30f
            text.textAlign = Paint.Align.CENTER
            c.drawText("${f.hp.toInt()}", x0 + barW / 2f, 84f, text)
        }
        // Tasto ESCI e punteggio vittorie
        val b = exitButton()
        fill.color = 0xAA000000.toInt()
        c.drawRoundRect(b, 28f, 28f, fill)
        text.textAlign = Paint.Align.CENTER
        text.textSize = 32f
        text.color = Color.WHITE
        c.drawText("ESCI", b.centerX(), b.centerY() + 11f, text)
        text.textSize = 40f
        c.drawText("${model.wins[1]} - ${model.wins[0]}", w / 2f, 130f, text)
    }

    private fun drawOver(c: Canvas) {
        val w = worldW
        fill.color = 0x99000000.toInt()
        c.drawRect(0f, 0f, w, DuelModel.H, fill)
        text.textAlign = Paint.Align.CENTER
        text.textSize = 110f
        text.color = 0xFFFFC107.toInt()
        val msg = when {
            vsBot && model.winner == 0 -> "HAI VINTO!"
            vsBot -> "HAI PERSO"
            else -> "VINCE ${name(model.winner)}"
        }
        c.drawText(msg, w / 2f, 270f, text)
        if (rewardText.isNotEmpty()) {
            text.textSize = 52f
            text.color = Color.WHITE
            c.drawText(rewardText, w / 2f, 350f, text)
        }
        drawButton(c, overButton(0), "REVANCHE", 0xFF2E7D32.toInt())
        drawButton(c, overButton(1), "MENU", 0xFF37474F.toInt())
    }

    // ------------------------------------------------------------------ menu

    private fun drawButton(c: Canvas, r: RectF, label: String, color: Int, sub: String? = null) {
        Ui.button(c, r, color, 30f, fill, line)
        text.color = Color.WHITE
        text.textAlign = Paint.Align.CENTER
        if (sub == null) {
            text.textSize = 48f
            c.drawText(label, r.centerX(), r.centerY() + 17f, text)
        } else {
            text.textSize = 46f
            c.drawText(label, r.centerX(), r.centerY() - 6f, text)
            text.textSize = 26f
            text.color = 0xCCFFFFFF.toInt()
            c.drawText(sub, r.centerX(), r.centerY() + 32f, text)
        }
    }

    private fun title(c: Canvas, s: String, sub: String) {
        text.textAlign = Paint.Align.CENTER
        text.color = Color.WHITE
        text.textSize = 120f
        text.color = 0x66000000
        c.drawText(s, worldW / 2f + 5f, 165f, text)
        text.color = Color.WHITE
        c.drawText(s, worldW / 2f, 160f, text)
        text.textSize = 34f
        text.color = 0xCCFFFFFF.toInt()
        c.drawText(sub, worldW / 2f, 215f, text)
    }

    private fun drawModeMenu(c: Canvas) {
        title(c, "1 VS 1", "Le palle diventano armi: azzera la salute dell'avversario")
        drawButton(c, button(0), "LOCALE", 0xFF1565C0.toInt(), "2 giocatori sullo stesso telefono")
        drawButton(c, button(1), "BOT", 0xFFC62828.toInt(), "Sfida il telefono")
        drawButton(c, button(2), "ASPETTO", 0xFF6A1B9A.toInt(), "Cappellino e colore della pelle dei giocatori")
        drawButton(c, button(3), "INDIETRO", 0xFF37474F.toInt())
    }

    private fun drawLocalMenu(c: Canvas) {
        title(c, "LOCALE", "2 giocatori sullo stesso telefono")
        drawButton(c, button(0), "BATTAGLIA", 0xFF1565C0.toInt(), "Le palle diventano armi")
        drawButton(c, button(1), "TIRO A CANESTRO", 0xFFEF6C00.toInt(), "Primo a 15 canestri")
        drawButton(c, button(2), "1 VS 1 BASKET", 0xFF2E7D32.toInt(), "Corri al canestro avversario · primo a 15")
        drawButton(c, button(3), "INDIETRO", 0xFF37474F.toInt())
    }

    private fun drawLookMenu(c: Canvas) {
        text.textAlign = Paint.Align.CENTER
        text.color = Color.WHITE
        text.textSize = 70f
        c.drawText("ASPETTO", worldW / 2f, 130f, text)
        text.textSize = 28f
        text.color = 0xCCFFFFFF.toInt()
        c.drawText("Giocatore 1 (destra) · Giocatore 2 / Bot (sinistra) · i cappelli si comprano nel negozio", worldW / 2f, 185f, text)
        val rows = listOf(
            "G1 cappello: " + Hats.byId(profile.selectedHat).name,
            "G1 pelle: " + SkinTones.byId(profile.selectedTone).name,
            "G2 cappello: " + Hats.byId(profile.selectedHat2).name,
            "G2 pelle: " + SkinTones.byId(profile.selectedTone2).name
        )
        for (r in 0..3) {
            val b = lookRow(r)
            drawButton(c, b, rows[r], if (r < 2) 0xFF1565C0.toInt() else 0xFFC62828.toInt())
            text.color = Color.WHITE
            text.textSize = 56f
            text.textAlign = Paint.Align.CENTER
            c.drawText("<", lookArrow(r, false).centerX(), b.centerY() + 20f, text)
            c.drawText(">", lookArrow(r, true).centerX(), b.centerY() + 20f, text)
        }
        drawButton(c, lookRow(4), "INDIETRO", 0xFF37474F.toInt())
    }

    private fun drawLevelMenu(c: Canvas) {
        text.textAlign = Paint.Align.CENTER
        text.color = Color.WHITE
        text.textSize = 84f
        c.drawText("DIFFICOLTÀ", worldW / 2f, 130f, text)
        val subs = listOf("Mira storta, tira piano · +3 monete", "Mira buona, schiva ogni tanto · +6 monete", "Preciso, veloce, schiva spesso · +10 monete")
        val cols = listOf(0xFF2E7D32.toInt(), 0xFFEF6C00.toInt(), 0xFFB71C1C.toInt())
        for (i in 0..2) drawButton(c, levelButton(i), BotLevel.all[i].label, cols[i], subs[i])
        drawButton(c, levelButton(3), "INDIETRO", 0xFF37474F.toInt())
    }

    private fun withAlpha(color: Int, a: Float): Int =
        (color and 0x00FFFFFF) or ((a.coerceIn(0f, 1f) * 255).toInt() shl 24)

    private companion object {
        const val SHOT_R = DuelModel.SHOT_R
    }
}
