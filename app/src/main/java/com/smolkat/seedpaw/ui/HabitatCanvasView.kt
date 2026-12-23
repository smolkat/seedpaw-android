package com.smolkat.seedpaw.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import com.smolkat.seedpaw.R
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
    private var cachedRoomBmp: Bitmap? = null
    private var cachedRoomKey: SanctuaryRoom? = null
    private val bmpSrcRect = Rect()
    private val bmpDstRect = RectF()
    private val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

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

    private fun ensureRoomBitmap(): Bitmap? {
        if (cachedRoomKey == roomTheme && cachedRoomBmp != null) return cachedRoomBmp
        val resId = when (roomTheme) {
            SanctuaryRoom.COZY_COTTAGE -> R.drawable.room_cottage
            SanctuaryRoom.GARDEN_SUNROOM -> R.drawable.room_sunroom
            SanctuaryRoom.STARLIGHT_LOFT -> R.drawable.room_loft
            SanctuaryRoom.ASTRAL_PALACE -> R.drawable.room_palace
        }
        cachedRoomBmp = runCatching { BitmapFactory.decodeResource(resources, resId) }.getOrNull()
        cachedRoomKey = roomTheme
        return cachedRoomBmp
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

        // 1. Hand-painted watercolor Sanctuary Room backdrop
        val bmp = ensureRoomBitmap()
        if (bmp != null) {
            val bw = bmp.width.toFloat()
            val bh = bmp.height.toFloat()
            val viewRatio = w / h
            val bmpRatio = bw / bh
            if (bmpRatio > viewRatio) {
                val cropW = bh * viewRatio
                val left = ((bw - cropW) * 0.5f).toInt()
                bmpSrcRect.set(left, 0, (left + cropW).toInt(), bh.toInt())
            } else {
                val cropH = bw / viewRatio
                val top = ((bh - cropH) * 0.5f).toInt()
                bmpSrcRect.set(0, top, bw.toInt(), (top + cropH).toInt())
            }
            bmpDstRect.set(0f, 0f, w, h)
            canvas.drawBitmap(bmp, bmpSrcRect, bmpDstRect, bmpPaint)

            // Soft evening tint when user switches to dark/midnight modes
            if (!p.isLight) {
                paint.style = Paint.Style.FILL
                paint.color = UiTheme.withAlpha(0xFF161024.toInt(), 92)
                canvas.drawRect(0f, 0f, w, h, paint)
            }
        } else {
            paint.style = Paint.Style.FILL
            paint.color = p.roomWall
            canvas.drawRect(0f, 0f, w, h, paint)
        }

        // Subtle ambient stardust for Astral Palace / Starlight Loft
        if (roomTheme == SanctuaryRoom.ASTRAL_PALACE || roomTheme == SanctuaryRoom.STARLIGHT_LOFT) {
            paint.style = Paint.Style.FILL
            paint.color = UiTheme.withAlpha(0xFFFFF3C4.toInt(), 165)
            for (i in 0..5) {
                val sx = w * (0.14f + i * 0.14f)
                val sy = h * (0.12f + ((timeSec * 0.14f + i * 0.18f) % 0.42f))
                canvas.drawCircle(sx, sy, 2.8f + (i % 2), paint)
            }
        }

        // 2. Cozy Illustrated Furniture Props (grounded with shadows!)
        paint.style = Paint.Style.FILL
        if (ownedToys.contains(ToyItem.SCRATCH_TOWER)) {
            paint.color = UiTheme.withAlpha(0xFF2B1D16.toInt(), 50)
            tmpRect.set(w * 0.04f, h * 0.72f, w * 0.20f, h * 0.78f)
            canvas.drawOval(tmpRect, paint)
            paint.color = 0xFFB8926A.toInt()
            tmpRect.set(w * 0.09f, h * 0.44f, w * 0.15f, h * 0.75f)
            canvas.drawRoundRect(tmpRect, 6f, 6f, paint)
            strokePaint.color = 0xFF94704D.toInt()
            strokePaint.strokeWidth = 2.5f
            for (rStep in 0..5) {
                val ry = h * (0.48f + rStep * 0.043f)
                canvas.drawLine(w * 0.09f, ry, w * 0.15f, ry + 5f, strokePaint)
            }
            paint.color = 0xFFF5E6D3.toInt()
            tmpRect.set(w * 0.04f, h * 0.40f, w * 0.20f, h * 0.47f)
            canvas.drawRoundRect(tmpRect, 12f, 12f, paint)
            strokePaint.color = 0xFFC5A98B.toInt()
            strokePaint.strokeWidth = 2f
            canvas.drawRoundRect(tmpRect, 12f, 12f, strokePaint)
            // Dangling gold bell charm
            paint.color = 0xFFFBBF24.toInt()
            canvas.drawCircle(w * 0.17f, h * 0.51f, 5f, paint)
        }
        if (ownedToys.contains(ToyItem.CARDBOARD_FORT)) {
            paint.color = UiTheme.withAlpha(0xFF2B1D16.toInt(), 50)
            tmpRect.set(w * 0.77f, h * 0.72f, w * 0.96f, h * 0.78f)
            canvas.drawOval(tmpRect, paint)
            paint.color = 0xFFCFA77B.toInt()
            tmpRect.set(w * 0.79f, h * 0.52f, w * 0.94f, h * 0.75f)
            canvas.drawRoundRect(tmpRect, 12f, 12f, paint)
            strokePaint.color = 0xFF8C6542.toInt()
            strokePaint.strokeWidth = 2f
            canvas.drawRoundRect(tmpRect, 12f, 12f, strokePaint)
            paint.color = 0xFF4A3528.toInt()
            tmpRect.set(w * 0.83f, h * 0.61f, w * 0.90f, h * 0.75f)
            canvas.drawRoundRect(tmpRect, 16f, 16f, paint)
        }
        if (ownedToys.contains(ToyItem.MOON_HAMMOCK)) {
            strokePaint.color = 0xFF8B5CF6.toInt()
            strokePaint.strokeWidth = UiTheme.dp(context, 4f).toFloat()
            path.reset()
            path.moveTo(w * 0.72f, h * 0.18f)
            path.quadTo(w * 0.83f, h * 0.34f, w * 0.94f, h * 0.18f)
            canvas.drawPath(path, strokePaint)
            paint.color = 0xFFFDE68A.toInt()
            canvas.drawCircle(w * 0.83f, h * 0.28f, 4f, paint)
        }
        if (ownedToys.contains(ToyItem.STAR_FOUNTAIN)) {
            paint.color = 0xFFE2E8F0.toInt()
            tmpRect.set(w * 0.19f, h * 0.62f, w * 0.31f, h * 0.70f)
            canvas.drawOval(tmpRect, paint)
            paint.color = 0xFF38BDF8.toInt()
            tmpRect.set(w * 0.21f, h * 0.635f, w * 0.29f, h * 0.685f)
            canvas.drawOval(tmpRect, paint)
            val ripple = (timeSec * 2f) % 1f
            strokePaint.color = UiTheme.withAlpha(0xFFFFFFFF.toInt(), ((1f - ripple) * 180).toInt())
            strokePaint.strokeWidth = 2f
            canvas.drawCircle(w * 0.25f, h * 0.66f, 5f + ripple * 14f, strokePaint)
        }

        // 3. Detailed Ceramic Food Bowl at center front
        val bowlX = w * 0.50f
        val bowlY = h * 0.86f
        val bowlW = w * 0.16f
        paint.color = UiTheme.withAlpha(0xFF2B1D16.toInt(), 65)
        tmpRect.set(bowlX - bowlW * 0.54f, bowlY - 6f, bowlX + bowlW * 0.54f, bowlY + 20f)
        canvas.drawOval(tmpRect, paint)
        paint.color = 0xFFFFFDF8.toInt()
        tmpRect.set(bowlX - bowlW * 0.50f, bowlY - 12f, bowlX + bowlW * 0.50f, bowlY + 16f)
        canvas.drawOval(tmpRect, paint)
        strokePaint.color = 0xFFC7B29F.toInt()
        strokePaint.strokeWidth = 2f
        canvas.drawOval(tmpRect, strokePaint)
        activeFood?.let { food ->
            paint.color = food.colorArgb
            tmpRect.set(bowlX - bowlW * 0.36f, bowlY - 7f, bowlX + bowlW * 0.36f, bowlY + 8f)
            canvas.drawOval(tmpRect, paint)
            // Tiny kibble/fish highlights + warm aroma mote
            paint.color = UiTheme.withAlpha(0xFFFFF8E1.toInt(), 180)
            canvas.drawCircle(bowlX - bowlW * 0.14f, bowlY - 1f, 3.2f, paint)
            canvas.drawCircle(bowlX + bowlW * 0.12f, bowlY + 1f, 2.8f, paint)
            val wisp = (timeSec * 0.8f) % 1f
            paint.color = UiTheme.withAlpha(0xFFFFFFFF.toInt(), ((1f - wisp) * 140).toInt())
            canvas.drawCircle(bowlX + sin(wisp * 6f) * 6f, bowlY - 14f - wisp * 18f, 3f, paint)
        }
        bowlHitRect.set(bowlX - bowlW * 0.85f, bowlY - 26f, bowlX + bowlW * 0.85f, bowlY + 28f)

        // Yarn Ball toy with stitched thread curves
        if (ownedToys.contains(ToyItem.YARN_BALL)) {
            val roll = sin(timeSec * 1.6f) * 7f
            val yx = w * 0.15f + roll
            val yy = h * 0.84f
            val yr = h * 0.055f
            paint.color = UiTheme.withAlpha(0xFF2B1D16.toInt(), 55)
            canvas.drawOval(yx - yr, yy + yr * 0.65f, yx + yr, yy + yr * 1.15f, paint)
            paint.color = 0xFFE56B8B.toInt()
            canvas.drawCircle(yx, yy, yr, paint)
            strokePaint.color = 0xFFFBCFE8.toInt()
            strokePaint.strokeWidth = 2f
            canvas.drawArc(yx - yr * 0.7f, yy - yr * 0.7f, yx + yr * 0.7f, yy + yr * 0.7f, -40f, 130f, false, strokePaint)
            canvas.drawArc(yx - yr * 0.8f, yy - yr * 0.5f, yx + yr * 0.8f, yy + yr * 0.9f, 150f, 110f, false, strokePaint)
        }

        // 4. Scale visible diorama cats seated cleanly on the watercolor floor/rug
        val visibleLimit = (3 + (ownedToys.size - 1).coerceAtLeast(0)).coerceIn(3, 6)
        val showCats = visitingCats.filter { !it.isListed && !it.isSandbox && it.inHabitat }.take(visibleLimit)
        val slots = when (showCats.size) {
            0 -> emptyList()
            1 -> listOf(Triple(0.50f, 0.70f, 0.23f))
            2 -> listOf(Triple(0.35f, 0.71f, 0.21f), Triple(0.65f, 0.71f, 0.21f))
            3 -> listOf(
                Triple(0.28f, 0.72f, 0.19f),
                Triple(0.50f, 0.67f, 0.21f),
                Triple(0.72f, 0.72f, 0.19f)
            )
            4 -> listOf(
                Triple(0.24f, 0.73f, 0.18f),
                Triple(0.42f, 0.66f, 0.19f),
                Triple(0.60f, 0.69f, 0.18f),
                Triple(0.78f, 0.74f, 0.17f)
            )
            5 -> listOf(
                Triple(0.12f, 0.34f, 0.15f),
                Triple(0.29f, 0.73f, 0.18f),
                Triple(0.50f, 0.66f, 0.19f),
                Triple(0.70f, 0.72f, 0.18f),
                Triple(0.86f, 0.46f, 0.15f)
            )
            else -> listOf(
                Triple(0.12f, 0.34f, 0.15f),
                Triple(0.83f, 0.26f, 0.14f),
                Triple(0.27f, 0.73f, 0.18f),
                Triple(0.48f, 0.66f, 0.19f),
                Triple(0.68f, 0.72f, 0.18f),
                Triple(0.86f, 0.70f, 0.16f)
            )
        }

        catHitboxes.clear()
        val unit = minOf(w, h)
        showCats.forEachIndexed { idx, cat ->
            val (fx, fy, fr) = slots[idx]
            val wander = if (fy >= 0.60f) sin(timeSec * 0.65f + idx * 1.9f) * w * 0.020f else 0f
            val cx = w * fx + wander
            val cy = h * fy
            val rad = unit * fr
            val elapsedPet = if (petCatId == cat.id) (nowMs - petStartMs) else -1L
            val pet01 = if (elapsedPet in 0L..520L) elapsedPet / 520f else 0f
            // Ground contact shadow beneath each cat
            paint.style = Paint.Style.FILL
            paint.color = UiTheme.withAlpha(0xFF2B1D16.toInt(), 58)
            canvas.drawOval(cx - rad * 0.72f, cy + rad * 0.50f, cx + rad * 0.72f, cy + rad * 0.88f, paint)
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

        // Tactile floating popups (+Coins / +XP) with warm shadow outline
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
            val alpha = ((1f - prog) * 255f).toInt().coerceIn(0, 255)
            val px = w * pop.normX
            val py = h * pop.normY - prog * UiTheme.dp(context, 34f)
            textPaint.color = UiTheme.withAlpha(0xFF2B1D16.toInt(), alpha)
            canvas.drawText(pop.text, px + 1.5f, py + 1.5f, textPaint)
            textPaint.color = UiTheme.withAlpha(pop.color, alpha)
            canvas.drawText(pop.text, px, py, textPaint)
        }

        canvas.restore()

        // Outer hairline border
        strokePaint.color = p.stroke
        strokePaint.strokeWidth = UiTheme.dp(context, 1f).coerceAtLeast(1).toFloat()
        borderRect.set(0.5f, 0.5f, w - 0.5f, h - 0.5f)
        canvas.drawRoundRect(borderRect, cr, cr, strokePaint)
    }
}
