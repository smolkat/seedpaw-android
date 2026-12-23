package com.smolkat.seedpaw.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.view.View

/**
 * Clean financial sparkline chart for commodity order books (24h/7d history).
 */
class SparklineView(context: Context) : View(context) {
    var values: List<Long> = emptyList()
        set(value) {
            field = value
            invalidate()
        }
    var lineColor: Int = 0xFF34D399.toInt()
        set(value) {
            if (field != value) {
                field = value
                cachedShader = null
                invalidate()
            }
        }
    var gridColor: Int = 0x33FFFFFF
        set(value) {
            field = value
            invalidate()
        }

    private var cachedShader: LinearGradient? = null
    private var cachedShaderH = 0f

    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val smaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        pathEffect = DashPathEffect(floatArrayOf(10f, 8f), 0f)
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val linePath = Path()
    private val fillPath = Path()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val pts = values
        if (pts.size < 2) return
        val w = width.toFloat()
        val h = height.toFloat()
        val padX = UiTheme.dp(context, 6f).toFloat()
        val padY = UiTheme.dp(context, 10f).toFloat()
        val drawW = (w - padX * 2f).coerceAtLeast(1f)
        val drawH = (h - padY * 2f).coerceAtLeast(1f)

        val minV = pts.minOrNull() ?: 0L
        val maxV = pts.maxOrNull() ?: 1L
        val range = (maxV - minV).coerceAtLeast(1L).toFloat()
        val avg = pts.sum().toFloat() / pts.size.toFloat()

        // Dashed average guide line
        smaPaint.color = gridColor
        smaPaint.strokeWidth = UiTheme.dp(context, 1f).toFloat()
        val avgY = padY + drawH - ((avg - minV) / range) * drawH
        canvas.drawLine(padX, avgY, w - padX, avgY, smaPaint)

        linePath.reset()
        fillPath.reset()
        var lastX = padX
        var lastY = padY + drawH / 2f

        for (i in pts.indices) {
            val x = padX + (i.toFloat() / (pts.size - 1).toFloat()) * drawW
            val y = padY + drawH - ((pts[i] - minV).toFloat() / range) * drawH
            if (i == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, h - padY)
                fillPath.lineTo(x, y)
            } else {
                val midX = (lastX + x) / 2f
                linePath.cubicTo(midX, lastY, midX, y, x, y)
                fillPath.cubicTo(midX, lastY, midX, y, x, y)
            }
            lastX = x
            lastY = y
        }
        fillPath.lineTo(lastX, h - padY)
        fillPath.close()

        if (cachedShader == null || cachedShaderH != h) {
            cachedShaderH = h
            cachedShader = LinearGradient(
                0f, padY, 0f, h - padY,
                UiTheme.withAlpha(lineColor, 90),
                UiTheme.withAlpha(lineColor, 5),
                Shader.TileMode.CLAMP
            )
        }
        fillPaint.shader = cachedShader
        canvas.drawPath(fillPath, fillPaint)
        fillPaint.shader = null

        linePaint.color = lineColor
        linePaint.strokeWidth = UiTheme.dp(context, 2.2f).toFloat()
        canvas.drawPath(linePath, linePaint)

        // Glowing latest price dot
        dotPaint.color = UiTheme.withAlpha(lineColor, 85)
        canvas.drawCircle(lastX, lastY, UiTheme.dp(context, 6f).toFloat(), dotPaint)
        dotPaint.color = lineColor
        canvas.drawCircle(lastX, lastY, UiTheme.dp(context, 3.2f).toFloat(), dotPaint)
    }
}
