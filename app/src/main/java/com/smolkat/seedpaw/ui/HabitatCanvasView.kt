package com.smolkat.seedpaw.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import android.view.View
import com.smolkat.seedpaw.core.CatEntity
import com.smolkat.seedpaw.core.FoodTier
import com.smolkat.seedpaw.core.ToyItem
import kotlin.math.sin

/**
 * Cozy procedural habitat diorama rendered at 60fps on Canvas.
 * Displays active food bowl, owned furniture toys, and up to 3 animated cats.
 */
class HabitatCanvasView(context: Context) : View(context) {
    var palette: Palette = UiTheme.resolve(context, com.smolkat.seedpaw.core.ThemeMode.DARK)
    var visitingCats: List<CatEntity> = emptyList()
    var activeFood: FoodTier? = null
    var ownedToys: Set<ToyItem> = emptySet()

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val path = Path()
    private val rect = RectF()

    private val frameTicker = object : Runnable {
        override fun run() {
            if (!isAttachedToWindow) return
            invalidate()
            postOnAnimation(this)
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        postOnAnimation(frameTicker)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(frameTicker)
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 8f || h <= 8f) return
        val timeSec = (SystemClock.uptimeMillis() % 100_000L) / 1000f
        val p = palette

        // Rounded clip
        path.reset()
        rect.set(0f, 0f, w, h)
        val cr = UiTheme.dp(context, 22f).toFloat()
        path.addRoundRect(rect, cr, cr, Path.Direction.CW)
        canvas.save()
        canvas.clipPath(path)

        // Wall background gradient
        paint.style = Paint.Style.FILL
        paint.shader = LinearGradient(
            0f, 0f, 0f, h * 0.65f,
            p.roomWall, UiTheme.withAlpha(p.surfaceHigh, 255),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w, h * 0.64f, paint)
        paint.shader = null

        // Floor plank area
        paint.color = p.roomFloor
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
        // Window glow orb (moon or sun)
        paint.color = if (p.isLight) 0xFFFDE68A.toInt() else 0xFFFEF3C7.toInt()
        canvas.drawCircle(winL + winW * 0.68f, winT + winH * 0.30f, winW * 0.14f, paint)
        // Twinkling tiny stars in dark theme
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
            canvas.drawRoundRect(RectF(w * 0.04f, h * 0.33f, w * 0.19f, h * 0.39f), 8f, 8f, paint)
        }
        if (ownedToys.contains(ToyItem.CARDBOARD_FORT)) {
            paint.color = 0xFFC29B6D.toInt()
            canvas.drawRoundRect(RectF(w * 0.78f, h * 0.44f, w * 0.94f, h * 0.66f), 10f, 10f, paint)
            paint.color = 0xFF3E2F23.toInt()
            canvas.drawRoundRect(RectF(w * 0.82f, h * 0.53f, w * 0.90f, h * 0.66f), 14f, 14f, paint)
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
            canvas.drawOval(RectF(w * 0.18f, h * 0.58f, w * 0.30f, h * 0.66f), paint)
            val ripple = (timeSec * 2f) % 1f
            strokePaint.color = UiTheme.withAlpha(0xFFFFFFFF.toInt(), ((1f - ripple) * 160).toInt())
            strokePaint.strokeWidth = 2f
            canvas.drawCircle(w * 0.24f, h * 0.61f, 6f + ripple * 16f, strokePaint)
        }

        // Food Bowl at bottom center-right
        val bowlX = w * 0.50f
        val bowlY = h * 0.83f
        val bowlW = w * 0.14f
        paint.color = p.surface
        canvas.drawOval(RectF(bowlX - bowlW / 2f, bowlY - 12f, bowlX + bowlW / 2f, bowlY + 18f), paint)
        activeFood?.let { food ->
            paint.color = food.colorArgb
            canvas.drawOval(RectF(bowlX - bowlW * 0.38f, bowlY - 8f, bowlX + bowlW * 0.38f, bowlY + 8f), paint)
        }

        // Yarn Ball toy
        if (ownedToys.contains(ToyItem.YARN_BALL)) {
            val roll = sin(timeSec * 1.6f) * 8f
            paint.color = 0xFFF472B6.toInt()
            canvas.drawCircle(w * 0.14f + roll, h * 0.82f, h * 0.055f, paint)
        }

        // Up to 3 animated cats
        val showCats = visitingCats.filter { !it.isListed }.take(3)
        val slots = when (showCats.size) {
            1 -> listOf(Triple(0.50f, 0.58f, 0.24f))
            2 -> listOf(Triple(0.32f, 0.58f, 0.22f), Triple(0.68f, 0.58f, 0.22f))
            else -> listOf(
                Triple(0.24f, 0.60f, 0.20f),
                Triple(0.50f, 0.52f, 0.22f),
                Triple(0.76f, 0.60f, 0.20f)
            )
        }
        showCats.forEachIndexed { idx, cat ->
            val (fx, fy, fr) = slots[idx]
            CatCanvasView.drawCat(
                canvas = canvas,
                t = cat.traits,
                cx = w * fx,
                cy = h * fy,
                radius = minOf(w, h) * fr,
                timeSec = timeSec + idx * 1.37f,
                showAura = true,
                showPurrParticles = true,
                paint = paint,
                strokePaint = strokePaint,
                path = path,
                rect = rect
            )
        }

        // Floating ambient coin mote
        val moteCycle = (timeSec * 0.35f) % 1f
        paint.color = UiTheme.withAlpha(p.coin, ((1f - moteCycle) * 180).toInt())
        canvas.drawCircle(w * 0.50f + sin(moteCycle * 6.28f) * 18f, h * (0.45f - moteCycle * 0.22f), 5f, paint)

        canvas.restore()

        // Outer hairline border
        strokePaint.color = p.stroke
        strokePaint.strokeWidth = UiTheme.dp(context, 1f).coerceAtLeast(1).toFloat()
        canvas.drawRoundRect(RectF(0.5f, 0.5f, w - 0.5f, h - 0.5f), cr, cr, strokePaint)
    }
}
