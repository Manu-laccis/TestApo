package com.example.basketshot

import android.content.Context
import android.graphics.Bitmap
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
    private val profile: Profile,
    private val onDuel: () -> Unit = {}
) : View(context) {

    private val model = BasketModel(1080f, 2000f, profile.best).also {
        it.setPerks(Skins.byId(profile.selected).perk)
    }
    private var lastNanos = 0L
    private var seenBaskets = 0

    // Negozio dei palloni
    private var shopOpen = false
    private var shopTab = 0 // 0 = palloni, 1 = giocatore
    private var shopMessage = ""
    private var shopMessageAge = 99f
    private var rewardAge = 99f
    private var rewardText = ""
    private var rewardGold = false
    private val confetti = Confetti()
    private val shooter = ShooterArt()
    private var court: Bitmap? = null
    private var prevState = BasketModel.State.READY
    private var jumpAge = 1f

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

    override fun onDetachedFromWindow() {
        court?.recycle()
        court = null
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0) {
            model.resize(w.toFloat(), h.toFloat())
            court?.recycle()
            court = try {
                CourtArt.render(w, h)
            } catch (_: OutOfMemoryError) {
                null
            }
            bg.shader = LinearGradient(
                0f, 0f, 0f, h.toFloat(),
                intArrayOf(0xFF0B1F44.toInt(), 0xFF17356B.toInt(), 0xFF2A1B3D.toInt()),
                null,
                Shader.TileMode.CLAMP
            )
        }
    }

    // ---------------------------------------------------------------- posizioni

    /** Il tasto del negozio: a destra, in basso ma non troppo. */
    private fun shopButton(): RectF {
        val w = width.toFloat()
        val h = height.toFloat()
        return RectF(w * 0.70f, h * 0.775f, w * 0.96f, h * 0.835f)
    }

    /** Il tasto 1 VS 1: a sinistra, alla stessa altezza di SKIN. */
    private fun duelButton(): RectF {
        val w = width.toFloat()
        val h = height.toFloat()
        return RectF(w * 0.04f, h * 0.775f, w * 0.34f, h * 0.835f)
    }

    private fun shopPanel(): RectF =
        RectF(width * 0.06f, height * 0.09f, width * 0.94f, height * 0.88f)

    private fun rowRect(i: Int): RectF {
        val p = shopPanel()
        val top = p.top + height * 0.12f + i * height * 0.092f
        return RectF(p.left + width * 0.03f, top, p.right - width * 0.03f, top + height * 0.082f)
    }

    private fun rowButton(i: Int): RectF {
        val r = rowRect(i)
        return RectF(r.right - width * 0.30f, r.top + height * 0.012f, r.right - width * 0.02f, r.bottom - height * 0.012f)
    }

    private fun closeButton(): RectF {
        val p = shopPanel()
        return RectF(width * 0.30f, p.bottom - height * 0.075f, width * 0.70f, p.bottom - height * 0.02f)
    }

    private fun tabRect(i: Int): RectF {
        val p = shopPanel()
        val left = p.left + width * 0.02f + i * width * 0.208f
        return RectF(left, p.top + height * 0.012f, left + width * 0.196f, p.top + height * 0.072f)
    }

    private fun shopTouch(x: Float, y: Float) {
        if (closeButton().contains(x, y) || !shopPanel().contains(x, y)) {
            shopOpen = false
            return
        }
        for (t in 0..3) {
            if (tabRect(t).contains(x, y)) {
                shopTab = t
                shopMessage = ""
                return
            }
        }
        if (shopTab == 2) {
            for ((i, hat) in Hats.all.withIndex()) {
                if (!rowButton(i).contains(x, y)) continue
                if (profile.ownsHat(hat.id)) {
                    profile.selectHat(hat.id)
                    setShopMessage("${hat.name} in uso")
                } else {
                    when (profile.buyHat(hat.id)) {
                        BuyResult.OK -> {
                            profile.selectHat(hat.id)
                            setShopMessage("Comprato: ${hat.name}")
                        }
                        BuyResult.NOT_ENOUGH -> setShopMessage("Monete insufficienti")
                        else -> {}
                    }
                }
                return
            }
            return
        }
        if (shopTab == 3) {
            for ((i, t) in SkinTones.all.withIndex()) {
                if (!rowButton(i).contains(x, y)) continue
                profile.selectTone(t.id)
                setShopMessage("Pelle ${t.name.lowercase()} in uso")
                return
            }
            return
        }
        if (shopTab == 1) {
            for ((i, o) in Outfits.all.withIndex()) {
                if (!rowButton(i).contains(x, y)) continue
                if (profile.ownsOutfit(o.id)) {
                    profile.selectOutfit(o.id)
                    setShopMessage("${o.name} in uso")
                } else {
                    when (profile.buyOutfit(o.id)) {
                        BuyResult.OK -> {
                            profile.selectOutfit(o.id)
                            setShopMessage("Comprato: ${o.name}")
                        }
                        BuyResult.NOT_ENOUGH -> setShopMessage("Monete insufficienti")
                        else -> {}
                    }
                }
                return
            }
            return
        }
        for ((i, skin) in Skins.all.withIndex()) {
            if (!rowButton(i).contains(x, y)) continue
            if (profile.owns(skin.id)) {
                profile.select(skin.id)
                model.setPerks(skin.perk)
                setShopMessage("${skin.name} in uso")
            } else {
                when (profile.buy(skin.id)) {
                    BuyResult.OK -> {
                        profile.select(skin.id)
                        model.setPerks(skin.perk)
                        setShopMessage("Comprato: ${skin.name}")
                    }
                    BuyResult.NOT_ENOUGH -> setShopMessage("Monete insufficienti")
                    else -> {}
                }
            }
            return
        }
    }

    private fun setShopMessage(msg: String) {
        shopMessage = msg
        shopMessageAge = 0f
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (shopOpen) {
            if (e.actionMasked == MotionEvent.ACTION_DOWN) shopTouch(e.x, e.y)
            return true
        }
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (model.state != BasketModel.State.FLYING && duelButton().contains(e.x, e.y)) {
                    dragging = false
                    onDuel()
                } else if (model.state != BasketModel.State.FLYING && shopButton().contains(e.x, e.y)) {
                    dragging = false
                    shopOpen = true
                    shopMessage = ""
                } else if (model.state == BasketModel.State.OVER) {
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
        model.update(if (shopOpen) 0f else dt)
        shopMessageAge += dt
        confetti.update(dt, height.toFloat())
        rewardAge += dt
        profile.updateBest(model.best)
        while (seenBaskets < model.basketCount) {
            seenBaskets++
            val reward = profile.onBasket()
            rewardAge = 0f
            if (reward.bonus) {
                rewardText = "BONUS! +${reward.coins} monete"
                rewardGold = true
                confetti.rain(width.toFloat(), height.toFloat(), 150, gold = true)
            } else {
                rewardText = "+${reward.coins} monete"
                rewardGold = false
                confetti.rain(width.toFloat(), height.toFloat(), 35)
            }
        }

        val w = width.toFloat()
        val h = height.toFloat()
        val art = court
        if (art != null) canvas.drawBitmap(art, 0f, 0f, null) else canvas.drawRect(0f, 0f, w, h, bg)
        if (prevState == BasketModel.State.READY && model.state == BasketModel.State.FLYING) jumpAge = 0f
        prevState = model.state
        jumpAge += dt / 0.4f

        drawBackboard(canvas)
        drawShooter(canvas, w, h)
        drawAim(canvas)
        // Prima di entrare la palla è davanti al canestro; una volta dentro passa dietro la rete.
        if (model.ballInNet) {
            drawBall(canvas)
            drawRimAndNet(canvas)
        } else {
            drawRimAndNet(canvas)
            drawBall(canvas)
        }
        drawHud(canvas, w, h)
        drawPopup(canvas, w, h)
        drawConfetti(canvas)
        if (model.state == BasketModel.State.OVER) drawGameOver(canvas, w, h)
        if (model.state != BasketModel.State.FLYING && !shopOpen) {
            drawShopButton(canvas)
            drawDuelButton(canvas)
        }
        if (shopOpen) drawShop(canvas, w, h)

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

    private fun drawShooter(c: Canvas, w: Float, h: Float) {
        val aiming = dragging && model.state == BasketModel.State.READY
        val pullX = if (aiming) startX - curX else 0f
        val pullY = if (aiming) startY - curY else 0f
        // Il giocatore si inclina verso il dito (la palla parte dalla parte opposta, come con una fionda).
        val lean = (-pullX / model.maxPull).coerceIn(-1f, 1f)
        val crouch = (kotlin.math.hypot(pullX, pullY) / model.maxPull).coerceIn(0f, 1f)
        val jump = if (jumpAge in 0f..1f) jumpAge else 0f
        shooter.draw(c, w, h, w / 2f, w / 2f, h * 0.82f, model.radius, lean, crouch, jump, Outfits.byId(profile.selectedOutfit),
            SkinTones.byId(profile.selectedTone).color, Hats.byId(profile.selectedHat))
    }

    private fun drawBall(c: Canvas) {
        // Più la palla sale verso il canestro, più è lontana: si disegna un po' più piccola.
        val span = (model.restY - model.hoopY).coerceAtLeast(1f)
        val far = ((model.restY - model.ballY) / span).coerceIn(0f, 1f)
        drawSkinBall(c, model.ballX, model.ballY, model.radius * (1f - 0.22f * far), Skins.byId(profile.selected))
    }

    private fun drawSkinBall(c: Canvas, x: Float, y: Float, r: Float, skin: Skin) {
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

    /** Una testa con pelle e cappello, per le anteprime nel negozio. */
    private fun drawHeadIcon(c: Canvas, x: Float, y: Float, r: Float, tone: Int, hat: Hat) {
        val hair = Outfits.byId(profile.selectedOutfit).hair
        fill.color = tone
        c.drawCircle(x, y, r, fill)
        fill.color = hair
        c.drawArc(x - r, y - r, x + r, y + r, 180f, 180f, true, fill)
        fill.color = 0xFF222222.toInt()
        c.drawCircle(x + r * 0.38f, y + r * 0.05f, r * 0.1f, fill)
        HatArt.draw(c, hat, x, y, r, 1f)
    }

    /** Una piccola figura dal vestito scelto, per l'anteprima nel negozio. */
    private fun drawOutfitIcon(c: Canvas, x: Float, y: Float, s: Float, o: Outfit) {
        fill.color = o.hair
        c.drawCircle(x, y - s * 1.05f, s * 0.42f, fill)
        fill.color = o.jersey
        c.drawRoundRect(x - s * 0.8f, y - s * 0.6f, x + s * 0.8f, y + s * 0.35f, s * 0.2f, s * 0.2f, fill)
        fill.color = o.shorts
        c.drawRect(x - s * 0.7f, y + s * 0.35f, x + s * 0.7f, y + s * 0.95f, fill)
        fill.color = SkinTones.byId(profile.selectedTone).color
        c.drawRect(x - s * 0.55f, y + s * 0.95f, x - s * 0.1f, y + s * 1.35f, fill)
        c.drawRect(x + s * 0.1f, y + s * 0.95f, x + s * 0.55f, y + s * 1.35f, fill)
    }

    private fun drawCoin(c: Canvas, x: Float, y: Float, r: Float) {
        fill.color = 0xFFFFC107.toInt()
        c.drawCircle(x, y, r, fill)
        stroke.color = 0xFFB07A00.toInt()
        stroke.strokeWidth = r * 0.18f
        c.drawCircle(x, y, r * 0.72f, stroke)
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

    private fun drawShopButton(c: Canvas) {
        val b = shopButton()
        fill.color = 0xCC000000.toInt()
        c.drawRoundRect(b, b.height() / 2f, b.height() / 2f, fill)
        stroke.color = 0xFFFFC107.toInt()
        stroke.strokeWidth = width * 0.006f
        c.drawRoundRect(b, b.height() / 2f, b.height() / 2f, stroke)
        drawCoin(c, b.left + b.height() * 0.5f, b.centerY(), b.height() * 0.26f)
        text.textAlign = Paint.Align.LEFT
        text.textSize = width * 0.045f
        text.color = Color.WHITE
        c.drawText("SKIN", b.left + b.height() * 0.95f, b.centerY() + text.textSize * 0.35f, text)
    }

    private fun drawDuelButton(c: Canvas) {
        val b = duelButton()
        fill.color = 0xCC000000.toInt()
        c.drawRoundRect(b, b.height() / 2f, b.height() / 2f, fill)
        stroke.color = 0xFFEF5350.toInt()
        stroke.strokeWidth = width * 0.006f
        c.drawRoundRect(b, b.height() / 2f, b.height() / 2f, stroke)
        text.textAlign = Paint.Align.CENTER
        text.textSize = width * 0.045f
        text.color = Color.WHITE
        c.drawText("1 VS 1", b.centerX(), b.centerY() + text.textSize * 0.35f, text)
    }

    private fun drawShop(c: Canvas, w: Float, h: Float) {
        fill.color = 0xCC000000.toInt()
        c.drawRect(0f, 0f, w, h, fill)
        val p = shopPanel()
        fill.color = 0xFF10204A.toInt()
        c.drawRoundRect(p, w * 0.04f, w * 0.04f, fill)

        for ((t, label) in listOf("PALLONI", "VESTITI", "CAPPELLI", "PELLE").withIndex()) {
            val r = tabRect(t)
            fill.color = if (shopTab == t) 0xFFF28C28.toInt() else 0xFF1F3A7A.toInt()
            c.drawRoundRect(r, r.height() / 2f, r.height() / 2f, fill)
            text.textAlign = Paint.Align.CENTER
            text.textSize = w * 0.03f
            text.color = Color.WHITE
            c.drawText(label, r.centerX(), r.centerY() + w * 0.011f, text)
        }
        drawCoin(c, w * 0.40f, p.top + h * 0.088f, w * 0.03f)
        text.textAlign = Paint.Align.LEFT
        text.textSize = w * 0.05f
        text.color = 0xFFFFD27A.toInt()
        c.drawText("${profile.coins}", w * 0.45f, p.top + h * 0.088f + w * 0.018f, text)
        text.textSize = w * 0.032f
        text.color = 0xAAFFFFFF.toInt()
        c.drawText("  canestro +${Profile.COINS_PER_BASKET} · ogni ${Profile.BONUS_EVERY} +${Profile.BONUS}", w * 0.56f, p.top + h * 0.088f + w * 0.012f, text)

        val count = when (shopTab) {
            0 -> Skins.all.size
            1 -> Outfits.all.size
            2 -> Hats.all.size
            else -> SkinTones.all.size
        }
        for (i in 0 until count) {
            val row = rowRect(i)
            val name: String
            val note: String
            val price: Int
            val owned: Boolean
            val inUse: Boolean
            when (shopTab) {
                0 -> {
                    val skin = Skins.all[i]
                    name = skin.name; note = skin.perk.text; price = skin.price
                    owned = profile.owns(skin.id); inUse = skin.id == profile.selected
                }
                1 -> {
                    val o = Outfits.all[i]
                    name = o.name; note = o.note; price = o.price
                    owned = profile.ownsOutfit(o.id); inUse = o.id == profile.selectedOutfit
                }
                2 -> {
                    val hat = Hats.all[i]
                    name = hat.name; note = hat.note; price = hat.price
                    owned = profile.ownsHat(hat.id); inUse = hat.id == profile.selectedHat
                }
                else -> {
                    val t = SkinTones.all[i]
                    name = "Pelle ${t.name.lowercase()}"; note = "Solo estetica"; price = 0
                    owned = true; inUse = t.id == profile.selectedTone
                }
            }
            fill.color = if (inUse) 0xFF1F3A7A.toInt() else 0xFF182C5E.toInt()
            c.drawRoundRect(row, w * 0.025f, w * 0.025f, fill)
            val ix = row.left + row.height() * 0.6f
            when (shopTab) {
                0 -> drawSkinBall(c, ix, row.centerY(), row.height() * 0.3f, Skins.all[i])
                1 -> drawOutfitIcon(c, ix, row.centerY(), row.height() * 0.34f, Outfits.all[i])
                2 -> drawHeadIcon(c, ix, row.centerY(), row.height() * 0.3f, SkinTones.byId(profile.selectedTone).color, Hats.all[i])
                else -> drawHeadIcon(c, ix, row.centerY(), row.height() * 0.3f, SkinTones.all[i].color, Hats.byId(profile.selectedHat))
            }
            text.textAlign = Paint.Align.LEFT
            text.textSize = w * 0.045f
            text.color = Color.WHITE
            c.drawText(name, row.left + row.height() * 1.15f, row.centerY() - w * 0.004f, text)
            text.textSize = w * 0.028f
            text.color = 0xFFFFD27A.toInt()
            c.drawText(note, row.left + row.height() * 1.15f, row.centerY() + w * 0.04f, text)

            val btn = rowButton(i)
            fill.color = when {
                inUse -> 0xFF2E7D32.toInt()
                owned -> 0xFF1565C0.toInt()
                profile.coins >= price -> 0xFFF28C28.toInt()
                else -> 0xFF4A4A5A.toInt()
            }
            c.drawRoundRect(btn, btn.height() / 2f, btn.height() / 2f, fill)
            text.textAlign = Paint.Align.CENTER
            text.textSize = w * 0.04f
            text.color = Color.WHITE
            val label = when {
                inUse -> "IN USO"
                owned -> "USA"
                else -> "$price"
            }
            c.drawText(label, btn.centerX() + if (!owned) w * 0.02f else 0f, btn.centerY() + w * 0.014f, text)
            if (!owned) drawCoin(c, btn.centerX() - text.measureText(label) / 2f - w * 0.005f, btn.centerY(), w * 0.022f)
        }

        if (shopMessageAge < 1.6f && shopMessage.isNotEmpty()) {
            text.textAlign = Paint.Align.CENTER
            text.textSize = w * 0.042f
            text.color = 0xFFFFD27A.toInt()
            c.drawText(shopMessage, w / 2f, closeButton().top - h * 0.015f, text)
        }
        val cb = closeButton()
        fill.color = 0xFFE23B2E.toInt()
        c.drawRoundRect(cb, cb.height() / 2f, cb.height() / 2f, fill)
        text.textAlign = Paint.Align.CENTER
        text.textSize = w * 0.045f
        text.color = Color.WHITE
        c.drawText("CHIUDI", cb.centerX(), cb.centerY() + w * 0.016f, text)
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
        drawCoin(c, w - pad - w * 0.025f, h * 0.06f + w * 0.05f, w * 0.025f)
        text.textAlign = Paint.Align.RIGHT
        text.textSize = w * 0.05f
        text.color = 0xFFFFD27A.toInt()
        c.drawText("${profile.coins}", w - pad - w * 0.065f, h * 0.06f + w * 0.068f, text)
        if (rewardAge < 1.6f) {
            text.textAlign = Paint.Align.CENTER
            text.textSize = if (rewardGold) w * 0.075f else w * 0.06f
            text.color = if (rewardGold) 0xFFFFD54F.toInt() else 0xFFFFC107.toInt()
            text.alpha = (255 * (1f - rewardAge / 1.6f)).toInt()
            c.drawText(rewardText, w / 2f, h * 0.16f - h * 0.03f * rewardAge, text)
            text.alpha = 255
        }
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
            c.drawText("Trascina all'indietro e rilascia per tirare", w / 2f, h * 0.70f, text)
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
