package com.smolkat.seedpaw.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View

/**
 * Crisp custom Canvas vector icons so header buttons and currency badges match
 * our storybook aesthetic with zero inconsistent system emoji fallback.
 */
class CozyIconView(
    context: Context,
    private val kind: Kind
) : View(context) {

    enum class Kind {
        SOUND_ON,
        SOUND_OFF,
        THEME,
        HELP,
        COIN,
        SHARD,
        STAMINA
    }

    var iconKind: Kind = kind
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    var tintColor: Int = 0xFF3B2820.toInt()
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val path = Path()
    private val rect = RectF()

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val s = minOf(w, h)
        val cx = w * 0.5f
        val cy = h * 0.5f
        strokePaint.color = tintColor
        strokePaint.strokeWidth = (s * 0.11f).coerceAtLeast(2f)
        paint.color = tintColor

        when (iconKind) {
            Kind.SOUND_ON -> {
                path.reset()
                path.moveTo(w * 0.20f, h * 0.39f)
                path.lineTo(w * 0.36f, h * 0.39f)
                path.lineTo(w * 0.54f, h * 0.24f)
                path.lineTo(w * 0.54f, h * 0.76f)
                path.lineTo(w * 0.36f, h * 0.61f)
                path.lineTo(w * 0.20f, h * 0.61f)
                path.close()
                canvas.drawPath(path, paint)

                rect.set(w * 0.50f, h * 0.34f, w * 0.70f, h * 0.66f)
                canvas.drawArc(rect, -55f, 110f, false, strokePaint)
                rect.set(w * 0.54f, h * 0.22f, w * 0.84f, h * 0.78f)
                canvas.drawArc(rect, -55f, 110f, false, strokePaint)
            }
            Kind.SOUND_OFF -> {
                path.reset()
                path.moveTo(w * 0.20f, h * 0.39f)
                path.lineTo(w * 0.36f, h * 0.39f)
                path.lineTo(w * 0.54f, h * 0.24f)
                path.lineTo(w * 0.54f, h * 0.76f)
                path.lineTo(w * 0.36f, h * 0.61f)
                path.lineTo(w * 0.20f, h * 0.61f)
                path.close()
                canvas.drawPath(path, paint)

                canvas.drawLine(w * 0.65f, h * 0.38f, w * 0.83f, h * 0.62f, strokePaint)
                canvas.drawLine(w * 0.83f, h * 0.38f, w * 0.65f, h * 0.62f, strokePaint)
            }
            Kind.THEME -> {
                // Sun-and-crescent palette icon
                canvas.drawCircle(cx, cy, s * 0.28f, strokePaint)
                path.reset()
                path.addArc(cx - s * 0.28f, cy - s * 0.28f, cx + s * 0.28f, cy + s * 0.28f, -90f, 180f)
                path.close()
                canvas.drawPath(path, paint)
            }
            Kind.HELP -> {
                strokePaint.textAlign = Paint.Align.CENTER
                paint.textAlign = Paint.Align.CENTER
                paint.textSize = s * 0.66f
                paint.isFakeBoldText = true
                val fm = paint.fontMetrics
                val base = cy - (fm.ascent + fm.descent) * 0.5f
                canvas.drawText("?", cx, base, paint)
            }
            Kind.COIN -> {
                paint.color = tintColor
                canvas.drawCircle(cx, cy, s * 0.42f, paint)
                paint.color = Color.WHITE
                paint.alpha = 115
                canvas.drawCircle(cx - s * 0.10f, cy - s * 0.10f, s * 0.15f, paint)
                paint.alpha = 255
            }
            Kind.SHARD -> {
                path.reset()
                path.moveTo(cx, h * 0.10f)
                path.lineTo(w * 0.82f, cy)
                path.lineTo(cx, h * 0.90f)
                path.lineTo(w * 0.18f, cy)
                path.close()
                canvas.drawPath(path, paint)
                paint.color = Color.WHITE
                paint.alpha = 110
                path.reset()
                path.moveTo(cx, h * 0.24f)
                path.lineTo(w * 0.62f, cy)
                path.lineTo(cx, cy)
                path.close()
                canvas.drawPath(path, paint)
                paint.alpha = 255
            }
            Kind.STAMINA -> {
                path.reset()
                path.moveTo(w * 0.58f, h * 0.10f)
                path.lineTo(w * 0.24f, h * 0.55f)
                path.lineTo(w * 0.48f, h * 0.55f)
                path.lineTo(w * 0.42f, h * 0.90f)
                path.lineTo(w * 0.76f, h * 0.45f)
                path.lineTo(w * 0.52f, h * 0.45f)
                path.close()
                canvas.drawPath(path, paint)
            }
        }
    }
}
