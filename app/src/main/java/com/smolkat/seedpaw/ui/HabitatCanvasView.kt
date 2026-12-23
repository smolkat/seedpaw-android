package com.smolkat.seedpaw.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import com.smolkat.seedpaw.core.CatEntity
import com.smolkat.seedpaw.core.FoodTier
import com.smolkat.seedpaw.core.SanctuaryRoom
import com.smolkat.seedpaw.core.ToyItem
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Interactive cozy procedural habitat diorama rendered at 60fps when visible.
 * Displays active food bowl, owned furniture toys, and up to 6 animated habitat cats.
 * Supports tapping cats to pet them (bounce + heart burst) and tapping the bowl.
 */
class HabitatCanvasView(context: Context) : View(context) {
    var palette: Palette = UiTheme.resolve(context, com.smolkat.seedpaw.core.ThemeMode.DARK)
        set(value) {
            if (field != value) {
                field = value
                cachedWallGrad = null
                invalidate()
            }
        }
    var visitingCats: List<CatEntity> = emptyList()
    var activeFood: FoodTier? = null
    var ownedToys: Set<ToyItem> = emptySet()
    var partyActive: Boolean = false
    var roomTheme: SanctuaryRoom = SanctuaryRoom.COZY_COTTAGE
        set(value) {
            if (field != value) {
                field = value
                cachedWallGrad = null
                invalidate()
            }
        }

    var onCatPetted: ((CatEntity) -> Unit)? = null
    var onCatDoubleTapped: ((CatEntity) -> Unit)? = null
    var onBowlTapped: (() -> Unit)? = null

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val path = Path()
    private val rect = RectF()
    private val scratchRect = RectF()
    private val tmpRect = RectF()
    private val borderRect = RectF()

    private var cachedWallGrad: LinearGradient? = null
    private var cachedGradW = 0f
    private var cachedGradH = 0f

    private data class CatHitbox(val cat: CatEntity, val cx: Float, val cy: Float, val r: Float)
    private data class FloatingPopup(val normX: Float, val normY: Float, val text: String, val color: Int, val bornMs: Long)
    private val catHitboxes = ArrayList<CatHitbox>(6)
    private val popups = ArrayList<FloatingPopup>(8)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }

    fun showFloatingText(text: String, color: Int, normX: Float = 0.5f, normY: Float = 0.48f) {
        popups.add(FloatingPopup(normX, normY, text, color, SystemClock.uptimeMillis()))
        invalidate()
    }
    private val bowlHitRect = RectF()

    private var downX = 0f
    private var downY = 0f
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()

    private var petCatId: Long = -1L
    private var petStartMs: Long = 0L
    private var lastTappedCatId: Long = -1L
    private var lastTapMs: Long = 0L

    private val frameTicker = object : Runnable {
        override fun run() {
            if (!isAttachedToWindow || !isShown) return
            invalidate()
            postOnAnimation(this)
        }
    }

    private fun syncTicker() {
        removeCallbacks(frameTicker)
        if (isAttachedToWindow && isShown) {
            postOnAnimation(frameTicker)
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        syncTicker()
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(frameTicker)
        super.onDetachedFromWindow()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        syncTicker()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        syncTicker()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (abs(event.x - downX) <= touchSlop && abs(event.y - downY) <= touchSlop) {
                    // Check cats top-most (last drawn) first
                    for (i in catHitboxes.indices.reversed()) {
                        val hb = catHitboxes[i]
                        if (hypot(event.x - hb.cx, event.y - hb.cy) <= hb.r * 1.25f) {
                            val now = SystemClock.uptimeMillis()
                            petCatId = hb.cat.id
                            petStartMs = now
                            performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            if (lastTappedCatId == hb.cat.id && (now - lastTapMs) < 1_400L) {
                                lastTappedCatId = -1L
                                onCatDoubleTapped?.invoke(hb.cat)
                            } else {
                                lastTappedCatId = hb.cat.id
                                lastTapMs = now
                                onCatPetted?.invoke(hb.cat)
                            }
                            invalidate()
                            return true
                        }
                    }
                    if (bowlHitRect.contains(event.x, event.y)) {
                        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onBowlTapped?.invoke()
                        return true
                    }
                }
            }
        }
        return super.onTouchEvent(event)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 8f || h <= 8f) return
        val nowMs = SystemClock.uptimeMillis()
        val timeSec = (nowMs % 100_000L) / 1000f
        val p = palette

        // Rounded clip
        path.reset()
        rect.set(0f, 0f, w, h)
        val cr = UiTheme.dp(context, 22f).toFloat()
        path.addRoundRect(rect, cr, cr, Path.Direction.CW)
        canvas.save()
        canvas.clipPath(path)

        // Wall & floor palette driven by SanctuaryRoom theme
        val wallTop = when (roomTheme) {
            SanctuaryRoom.COZY_COTTAGE -> p.roomWall
            SanctuaryRoom.GARDEN_SUNROOM -> if (p.isLight) 0xFFE6F4EA.toInt() else 0xFF122620.toInt()
            SanctuaryRoom.STARLIGHT_LOFT -> if (p.isLight) 0xFFE8EAFE.toInt() else 0xFF111834.toInt()
            SanctuaryRoom.ASTRAL_PALACE -> if (p.isLight) 0xFFF3E8FF.toInt() else 0xFF1F1235.toInt()
        }
        val wallBot = when (roomTheme) {
            SanctuaryRoom.COZY_COTTAGE -> UiTheme.withAlpha(p.surfaceHigh, 255)
            SanctuaryRoom.GARDEN_SUNROOM -> if (p.isLight) 0xFFD2EAD9.toInt() else 0xFF1A352D.toInt()
            SanctuaryRoom.STARLIGHT_LOFT -> if (p.isLight) 0xFFD7DBFA.toInt() else 0xFF1B234A.toInt()
            SanctuaryRoom.ASTRAL_PALACE -> if (p.isLight) 0xFFE7D3FF.toInt() else 0xFF2D1A4D.toInt()
        }
        val floorColor = when (roomTheme) {
            SanctuaryRoom.COZY_COTTAGE -> p.roomFloor
            SanctuaryRoom.GARDEN_SUNROOM -> if (p.isLight) 0xFFD5E0C5.toInt() else 0xFF17271E.toInt()
            SanctuaryRoom.STARLIGHT_LOFT -> if (p.isLight) 0xFFD4D7EC.toInt() else 0xFF151930.toInt()
            SanctuaryRoom.ASTRAL_PALACE -> if (p.isLight) 0xFFE2D4F4.toInt() else 0xFF20153A.toInt()
        }

        // Wall background gradient (cached across frames)
        if (cachedWallGrad == null || cachedGradW != w || cachedGradH != h) {
            cachedGradW = w
            cachedGradH = h
            cachedWallGrad = LinearGradient(
                0f, 0f, 0f, h * 0.65f,
                wallTop, wallBot,
                Shader.TileMode.CLAMP
            )
        }
        paint.style = Paint.Style.FILL
        paint.shader = cachedWallGrad
        canvas.drawRect(0f, 0f, w, h * 0.64f, paint)
        paint.shader = null

        // Theme-specific sanctuary architectural accents
        when (roomTheme) {
            SanctuaryRoom.COZY_COTTAGE -> Unit
            SanctuaryRoom.GARDEN_SUNROOM -> {
                paint.color = UiTheme.withAlpha(0xFF34D399.toInt(), 95)
                for (i in 0..5) {
                    val lx = w * (0.08f + i * 0.165f)
                    val sway = sin(timeSec * 1.4f + i) * 3f
                    canvas.drawOval(lx - 14f + sway, 4f, lx + 14f + sway, 32f, paint)
                }
            }
            SanctuaryRoom.STARLIGHT_LOFT -> {
                paint.color = UiTheme.withAlpha(0xFFFDE68A.toInt(), 180)
                for (i in 0..6) {
                    val lx = w * (0.08f + i * 0.14f)
                    val ly = 14f + sin(i * 1.1f) * 8f
                    canvas.drawCircle(lx, ly, if (((timeSec * 2 + i).toInt() % 3) == 0) 4.2f else 2.8f, paint)
                }
            }
            SanctuaryRoom.ASTRAL_PALACE -> {
                strokePaint.color = UiTheme.withAlpha(0xFFFBBF24.toInt(), 80)
                strokePaint.strokeWidth = UiTheme.dp(context, 2f).toFloat()
                scratchRect.set(w * 0.18f, h * 0.05f, w * 0.82f, h * 0.90f)
                canvas.drawArc(scratchRect, 180f, 180f, false, strokePaint)
                paint.color = UiTheme.withAlpha(0xFFE9D5FF.toInt(), 170)
                for (i in 0..5) {
                    val sx = w * (0.14f + i * 0.14f)
                    val sy = h * (0.12f + ((timeSec * 0.15f + i * 0.19f) % 0.42f))
                    canvas.drawCircle(sx, sy, 3.2f, paint)
                }
            }
        }

        // Floor plank area
        paint.color = floorColor
        canvas.drawRect(0f, h * 0.62f, w, h, paint)
        strokePaint.color = UiTheme.withAlpha(p.stroke, 120)
        strokePaint.strokeWidth = UiTheme.dp(context, 1f).toFloat()
        canvas.drawLine(0f, h * 0.62f, w, h * 0.62f, strokePaint)
        canvas.drawLine(0f, h * 0.80f, w, h * 0.80f, strokePaint)

        // Arched cozy window
        val winW = w * 0.28f
        val winH = h * 0.42f
        val winL = w * 0.36f
        val winT = h * 0.08f
        paint.color = if (p.isLight) 0xFFFFF7ED.toInt() else 0xFF1D2748.toInt()
        rect.set(winL, winT, winL + winW, winT + winH)
        canvas.drawRoundRect(rect, winW * 0.48f, winW * 0.48f, paint)
        paint.color = if (p.isLight) 0xFFFDE68A.toInt() else 0xFFFEF3C7.toInt()
        canvas.drawCircle(winL + winW * 0.68f, winT + winH * 0.30f, winW * 0.14f, paint)
        if (!p.isLight) {
            paint.color = UiTheme.withAlpha(0xFFFFFFFF.toInt(), (130 + 90 * sin(timeSec * 2.2f)).toInt())
            canvas.drawCircle(winL + winW * 0.30f, winT + winH * 0.34f, 3f, paint)
            canvas.drawCircle(winL + winW * 0.44f, winT + winH * 0.60f, 2.2f, paint)
        }
        strokePaint.color = p.stroke
        strokePaint.strokeWidth = UiTheme.dp(context, 2f).toFloat()
        canvas.drawRoundRect(rect, winW * 0.48f, winW * 0.48f, strokePaint)
        canvas.drawLine(winL + winW / 2f, winT, winL + winW / 2f, winT + winH, strokePaint)
        canvas.drawLine(winL, winT + winH * 0.54f, winL + winW, winT + winH * 0.54f, strokePaint)

        // Rug under cats
        paint.color = UiTheme.withAlpha(p.accent, if (p.isLight) 42 else 48)
        rect.set(w * 0.10f, h * 0.67f, w * 0.90f, h * 0.94f)
        canvas.drawOval(rect, paint)

        // Furniture props based on owned toys
        if (ownedToys.contains(ToyItem.SCRATCH_TOWER)) {
            paint.color = 0xFF8B6F52.toInt()
            canvas.drawRect(w * 0.08f, h * 0.36f, w * 0.15f, h * 0.66f, paint)
            paint.color = 0xFFD6C0A8.toInt()
            tmpRect.set(w * 0.04f, h * 0.33f, w * 0.19f, h * 0.39f)
            canvas.drawRoundRect(tmpRect, 8f, 8f, paint)
        }
        if (ownedToys.contains(ToyItem.CARDBOARD_FORT)) {
            paint.color = 0xFFC29B6D.toInt()
            tmpRect.set(w * 0.78f, h * 0.44f, w * 0.94f, h * 0.66f)
            canvas.drawRoundRect(tmpRect, 10f, 10f, paint)
            paint.color = 0xFF3E2F23.toInt()
            tmpRect.set(w * 0.82f, h * 0.53f, w * 0.90f, h * 0.66f)
            canvas.drawRoundRect(tmpRect, 14f, 14f, paint)
        }
        if (ownedToys.contains(ToyItem.MOON_HAMMOCK)) {
            strokePaint.color = 0xFF818CF8.toInt()
            strokePaint.strokeWidth = 6f
            path.reset()
            path.moveTo(w * 0.72f, h * 0.18f)
            path.quadTo(w * 0.83f, h * 0.34f, w * 0.94f, h * 0.18f)
            canvas.drawPath(path, strokePaint)
        }
        if (ownedToys.contains(ToyItem.STAR_FOUNTAIN)) {
            paint.color = 0xFF38BDF8.toInt()
            tmpRect.set(w * 0.18f, h * 0.58f, w * 0.30f, h * 0.66f)
            canvas.drawOval(tmpRect, paint)
            val ripple = (timeSec * 2f) % 1f
            strokePaint.color = UiTheme.withAlpha(0xFFFFFFFF.toInt(), ((1f - ripple) * 160).toInt())
            strokePaint.strokeWidth = 2f
            canvas.drawCircle(w * 0.24f, h * 0.61f, 6f + ripple * 16f, strokePaint)
        }

        // Food Bowl at bottom center
        val bowlX = w * 0.50f
        val bowlY = h * 0.83f
        val bowlW = w * 0.15f
        paint.color = p.surface
        tmpRect.set(bowlX - bowlW / 2f, bowlY - 12f, bowlX + bowlW / 2f, bowlY + 18f)
        canvas.drawOval(tmpRect, paint)
        bowlHitRect.set(bowlX - bowlW * 0.85f, bowlY - 26f, bowlX + bowlW * 0.85f, bowlY + 28f)
        activeFood?.let { food ->
            paint.color = food.colorArgb
            tmpRect.set(bowlX - bowlW * 0.38f, bowlY - 8f, bowlX + bowlW * 0.38f, bowlY + 8f)
            canvas.drawOval(tmpRect, paint)
        }

        // Yarn Ball toy
        if (ownedToys.contains(ToyItem.YARN_BALL)) {
            val roll = sin(timeSec * 1.6f) * 8f
            paint.color = 0xFFF472B6.toInt()
            canvas.drawCircle(w * 0.14f + roll, h * 0.82f, h * 0.055f, paint)
        }

        // Scale visible diorama cats from 3 (starter) up to 6 as toys are unlocked!
        val visibleLimit = (3 + (ownedToys.size - 1).coerceAtLeast(0)).coerceIn(3, 6)
        val showCats = visitingCats.filter { !it.isListed && !it.isSandbox && it.inHabitat }.take(visibleLimit)
        val slots = when (showCats.size) {
            0 -> emptyList()
            1 -> listOf(Triple(0.50f, 0.58f, 0.24f))
            2 -> listOf(Triple(0.32f, 0.58f, 0.22f), Triple(0.68f, 0.58f, 0.22f))
            3 -> listOf(
                Triple(0.24f, 0.60f, 0.20f),
                Triple(0.50f, 0.52f, 0.22f),
                Triple(0.76f, 0.60f, 0.20f)
            )
            4 -> listOf(
                Triple(0.22f, 0.60f, 0.19f),
                Triple(0.42f, 0.50f, 0.20f),
                Triple(0.62f, 0.56f, 0.19f),
                Triple(0.82f, 0.62f, 0.18f)
            )
            5 -> listOf(
                Triple(0.14f, 0.30f, 0.15f),
                Triple(0.26f, 0.62f, 0.18f),
                Triple(0.50f, 0.52f, 0.20f),
                Triple(0.70f, 0.60f, 0.18f),
                Triple(0.85f, 0.42f, 0.16f)
            )
            else -> listOf(
                Triple(0.13f, 0.28f, 0.15f),
                Triple(0.83f, 0.24f, 0.15f),
                Triple(0.24f, 0.62f, 0.18f),
                Triple(0.47f, 0.52f, 0.19f),
                Triple(0.68f, 0.60f, 0.18f),
                Triple(0.86f, 0.58f, 0.16f)
            )
        }

        catHitboxes.clear()
        val unit = minOf(w, h)
        showCats.forEachIndexed { idx, cat ->
            val (fx, fy, fr) = slots[idx]
            val wander = if (fy >= 0.48f) sin(timeSec * 0.65f + idx * 1.9f) * w * 0.022f else 0f
            val cx = w * fx + wander
            val cy = h * fy
            val rad = unit * fr
            val elapsedPet = if (petCatId == cat.id) (nowMs - petStartMs) else -1L
            val pet01 = if (elapsedPet in 0L..520L) elapsedPet / 520f else 0f
            catHitboxes.add(CatHitbox(cat, cx, cy, rad))
            CatCanvasView.drawCat(
                canvas = canvas,
                t = cat.traits,
                cx = cx,
                cy = cy,
                radius = rad,
                timeSec = timeSec + idx * 1.37f,
                showAura = true,
                showPurrParticles = true,
                paint = paint,
                strokePaint = strokePaint,
                path = path,
                rect = rect,
                scratchRect = scratchRect,
                petBounce01 = pet01
            )
        }

        // Floating ambient coin mote (or colorful Catnip Rush confetti sparkles!)
        if (showCats.isNotEmpty()) {
            val moteCycle = (timeSec * 0.35f) % 1f
            paint.color = UiTheme.withAlpha(p.coin, ((1f - moteCycle) * 180).toInt())
            canvas.drawCircle(w * 0.50f + sin(moteCycle * 6.28f) * 18f, h * (0.45f - moteCycle * 0.22f), 5f, paint)
        }
        if (partyActive) {
            val partyColors = intArrayOf(0xFFF472B6.toInt(), 0xFF34D399.toInt(), 0xFFFBBF24.toInt(), 0xFF38BDF8.toInt())
            for (i in 0 until 8) {
                val c = ((timeSec * 0.65f + i * 0.125f) % 1f)
                val sx = w * (0.10f + 0.11f * i) + sin(timeSec * 3f + i) * 12f
                val sy = h * (0.12f + c * 0.72f)
                paint.color = UiTheme.withAlpha(partyColors[i % partyColors.size], ((1f - c) * 200).toInt())
                canvas.drawCircle(sx, sy, 4.5f, paint)
            }
        }

        // Tactile floating popups (+Coins / +XP)
        textPaint.textSize = UiTheme.dp(context, 13.5f).toFloat()
        val popIt = popups.iterator()
        while (popIt.hasNext()) {
            val pop = popIt.next()
            val age = (nowMs - pop.bornMs).toFloat()
            if (age > 1100f || age < 0f) {
                popIt.remove()
                continue
            }
            val prog = age / 1100f
            textPaint.color = UiTheme.withAlpha(pop.color, ((1f - prog) * 255f).toInt().coerceIn(0, 255))
            canvas.drawText(
                pop.text,
                w * pop.normX,
                h * pop.normY - prog * UiTheme.dp(context, 34f),
                textPaint
            )
        }

        canvas.restore()

        // Outer hairline border
        strokePaint.color = p.stroke
        strokePaint.strokeWidth = UiTheme.dp(context, 1f).coerceAtLeast(1).toFloat()
        borderRect.set(0.5f, 0.5f, w - 0.5f, h - 0.5f)
        canvas.drawRoundRect(borderRect, cr, cr, strokePaint)
    }
}
