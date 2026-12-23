package com.smolkat.seedpaw.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import com.smolkat.seedpaw.core.ForageGear
import com.smolkat.seedpaw.core.SkillType
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Hand-crafted cozy parchment frame with stitched inner border & delicate botanical corner flourishes.
 */
class CozyCardDrawable(
    private val fillColor: Int,
    private val highFill: Int,
    private val strokeColor: Int,
    private val accentColor: Int,
    private val radiusPx: Float,
    private val density: Float
) : Drawable() {
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = (1.3f * density).coerceAtLeast(1.5f)
        color = strokeColor
    }
    private val stitchPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = (1f * density).coerceAtLeast(1f)
        color = UiTheme.withAlpha(strokeColor, 150)
        pathEffect = DashPathEffect(floatArrayOf(5f * density, 4f * density), 0f)
    }
    private val cornerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = UiTheme.withAlpha(accentColor, 125)
    }
    private val rect = RectF()
    private val innerRect = RectF()

    override fun draw(canvas: Canvas) {
        val b = bounds
        if (b.width() <= 0 || b.height() <= 0) return
        rect.set(b.left + 1f * density, b.top + 1f * density, b.right - 1f * density, b.bottom - 1f * density)
        fillPaint.shader = LinearGradient(
            0f, rect.top, 0f, rect.bottom,
            intArrayOf(highFill, fillColor),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(rect, radiusPx, radiusPx, fillPaint)

        // Subtle inner stitched thread line
        val inset = 5.5f * density
        if (rect.width() > inset * 4 && rect.height() > inset * 4) {
            innerRect.set(rect.left + inset, rect.top + inset, rect.right - inset, rect.bottom - inset)
            val innerR = (radiusPx - inset * 0.6f).coerceAtLeast(4f)
            canvas.drawRoundRect(innerRect, innerR, innerR, stitchPaint)

            // Four tiny cozy corner diamond stars
            val d = 3.2f * density
            drawDiamond(canvas, innerRect.left + 7f * density, innerRect.top + 7f * density, d)
            drawDiamond(canvas, innerRect.right - 7f * density, innerRect.top + 7f * density, d)
            drawDiamond(canvas, innerRect.left + 7f * density, innerRect.bottom - 7f * density, d)
            drawDiamond(canvas, innerRect.right - 7f * density, innerRect.bottom - 7f * density, d)
        }
        canvas.drawRoundRect(rect, radiusPx, radiusPx, borderPaint)
    }

    private fun drawDiamond(canvas: Canvas, cx: Float, cy: Float, r: Float) {
        val p = Path().apply {
            moveTo(cx, cy - r)
            lineTo(cx + r * 0.72f, cy)
            lineTo(cx, cy + r)
            lineTo(cx - r * 0.72f, cy)
            close()
        }
        canvas.drawPath(p, cornerPaint)
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    @Suppress("DEPRECATION")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

/**
 * Tactile 3D-lite rounded bevel pill button background (upper sheen + bottom wooden rim).
 */
class CozyBevelDrawable(
    private val fillColor: Int,
    private val strokeColor: Int,
    private val radiusPx: Float,
    private val density: Float
) : Drawable() {
    private val lipPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x26FFFFFF }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = (1.2f * density).coerceAtLeast(1.2f)
    }
    private val rect = RectF()
    private val bodyRect = RectF()
    private val sheenRect = RectF()

    override fun draw(canvas: Canvas) {
        val b = bounds
        if (b.width() <= 0 || b.height() <= 0) return
        val lipDepth = (2.6f * density).coerceAtLeast(2f)
        rect.set(b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), b.bottom.toFloat())
        val effectiveR = radiusPx.coerceAtMost(rect.height() * 0.5f)

        lipPaint.color = darkenColor(fillColor, 0.72f)
        canvas.drawRoundRect(rect, effectiveR, effectiveR, lipPaint)

        bodyRect.set(rect.left, rect.top, rect.right, (rect.bottom - lipDepth).coerceAtLeast(rect.top + 4f))
        bodyPaint.color = fillColor
        canvas.drawRoundRect(bodyRect, effectiveR, effectiveR, bodyPaint)

        if (bodyRect.height() > 10f) {
            sheenRect.set(
                bodyRect.left + bodyRect.height() * 0.25f,
                bodyRect.top + 2f * density,
                bodyRect.right - bodyRect.height() * 0.25f,
                bodyRect.top + bodyRect.height() * 0.42f
            )
            canvas.drawRoundRect(sheenRect, effectiveR, effectiveR, sheenPaint)
        }

        if (strokeColor != Color.TRANSPARENT) {
            strokePaint.color = strokeColor
            canvas.drawRoundRect(rect, effectiveR, effectiveR, strokePaint)
        }
    }

    private fun darkenColor(argb: Int, factor: Float): Int {
        val a = Color.alpha(argb)
        val r = (Color.red(argb) * factor).toInt().coerceIn(0, 255)
        val g = (Color.green(argb) * factor).toInt().coerceIn(0, 255)
        val bl = (Color.blue(argb) * factor).toInt().coerceIn(0, 255)
        return Color.argb(a, r, g, bl)
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    @Suppress("DEPRECATION")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

/**
 * Storybook swallowtail banner header used to crown major Sanctuary sections.
 */
class RibbonHeaderView(
    context: Context,
    title: String,
    subtitle: String? = null,
    private val ribbonColor: Int,
    private val p: Palette
) : LinearLayout(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val foldPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stitchPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ribbonPath = Path()
    private val leftTail = Path()
    private val rightTail = Path()

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER
        setWillNotDraw(false)
        val dp = resources.displayMetrics.density
        setPadding((22f * dp).toInt(), (7f * dp).toInt(), (22f * dp).toInt(), (10f * dp).toInt())
        val txtColor = Color.WHITE
        addView(UiTheme.label(context, title, 12.5f, txtColor, bold = true).apply {
            gravity = Gravity.CENTER
            setShadowLayer(2f, 0f, 1.5f, 0x55000000)
        })
        if (!subtitle.isNullOrBlank()) {
            addView(UiTheme.label(context, subtitle, 10f, 0xEEFFF8F0.toInt()).apply {
                gravity = Gravity.CENTER
            })
        }
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val dp = resources.displayMetrics.density
        val wing = 14f * dp
        val drop = 4f * dp

        // Folded swallowtails behind
        foldPaint.color = shadeColor(ribbonColor, 0.70f)
        leftTail.reset()
        leftTail.moveTo(0f, drop)
        leftTail.lineTo(wing + 6f * dp, drop)
        leftTail.lineTo(wing + 6f * dp, h - 1f * dp)
        leftTail.lineTo(0f, h - 1f * dp)
        leftTail.lineTo(6f * dp, (drop + h) * 0.5f)
        leftTail.close()
        canvas.drawPath(leftTail, foldPaint)

        rightTail.reset()
        rightTail.moveTo(w, drop)
        rightTail.lineTo(w - wing - 6f * dp, drop)
        rightTail.lineTo(w - wing - 6f * dp, h - 1f * dp)
        rightTail.lineTo(w, h - 1f * dp)
        rightTail.lineTo(w - 6f * dp, (drop + h) * 0.5f)
        rightTail.close()
        canvas.drawPath(rightTail, foldPaint)

        // Main center banner plate
        paint.shader = LinearGradient(
            0f, 0f, 0f, h - drop,
            intArrayOf(tintColor(ribbonColor, 1.15f), ribbonColor),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )
        val rect = RectF(wing, 0f, w - wing, h - drop)
        canvas.drawRoundRect(rect, 9f * dp, 9f * dp, paint)

        // Stitched edge accent
        stitchPaint.style = Paint.Style.STROKE
        stitchPaint.strokeWidth = 1f * dp
        stitchPaint.color = 0x88FFF8F0.toInt()
        stitchPaint.pathEffect = DashPathEffect(floatArrayOf(4f * dp, 3f * dp), 0f)
        val inner = RectF(rect.left + 3.5f * dp, rect.top + 3.5f * dp, rect.right - 3.5f * dp, rect.bottom - 3.5f * dp)
        canvas.drawRoundRect(inner, 6f * dp, 6f * dp, stitchPaint)
        super.onDraw(canvas)
    }

    private fun shadeColor(c: Int, f: Float): Int = Color.rgb(
        (Color.red(c) * f).toInt().coerceIn(0, 255),
        (Color.green(c) * f).toInt().coerceIn(0, 255),
        (Color.blue(c) * f).toInt().coerceIn(0, 255)
    )

    private fun tintColor(c: Int, f: Float): Int = Color.rgb(
        (Color.red(c) * f).toInt().coerceIn(0, 255),
        (Color.green(c) * f).toInt().coerceIn(0, 255),
        (Color.blue(c) * f).toInt().coerceIn(0, 255)
    )
}

/**
 * Custom drawn skill medallion icon for the 4 Guild Skills.
 */
class SkillCrestView(
    context: Context,
    var skill: SkillType = SkillType.FORAGING
) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val s = minOf(w, h)
        if (s <= 0f) return
        val cx = w * 0.5f
        val cy = h * 0.5f
        val r = s * 0.44f

        // Medallion backing
        paint.style = Paint.Style.FILL
        paint.color = UiTheme.withAlpha(skill.accentArgb, 42)
        canvas.drawCircle(cx, cy, r, paint)
        stroke.strokeWidth = s * 0.06f
        stroke.color = skill.accentArgb
        canvas.drawCircle(cx, cy, r, stroke)

        paint.color = skill.accentArgb
        when (skill) {
            SkillType.FORAGING -> {
                // Lush leaf + sparkle star
                val leaf = Path().apply {
                    moveTo(cx - r * 0.35f, cy + r * 0.35f)
                    quadTo(cx - r * 0.45f, cy - r * 0.45f, cx + r * 0.40f, cy - r * 0.38f)
                    quadTo(cx + r * 0.35f, cy + r * 0.45f, cx - r * 0.35f, cy + r * 0.35f)
                }
                canvas.drawPath(leaf, paint)
                stroke.strokeWidth = s * 0.05f
                stroke.color = Color.WHITE
                canvas.drawLine(cx - r * 0.25f, cy + r * 0.25f, cx + r * 0.22f, cy - r * 0.22f, stroke)
            }
            SkillType.CARETAKING -> {
                // Heart + cat toe beans
                val heart = Path().apply {
                    moveTo(cx, cy + r * 0.42f)
                    cubicTo(cx - r * 0.65f, cy + r * 0.05f, cx - r * 0.50f, cy - r * 0.50f, cx, cy - r * 0.16f)
                    cubicTo(cx + r * 0.50f, cy - r * 0.50f, cx + r * 0.65f, cy + r * 0.05f, cx, cy + r * 0.42f)
                }
                canvas.drawPath(heart, paint)
                paint.color = Color.WHITE
                canvas.drawCircle(cx, cy + r * 0.08f, r * 0.10f, paint)
            }
            SkillType.ALCHEMY -> {
                // Bubble potion flask + star gleam
                paint.color = skill.accentArgb
                canvas.drawCircle(cx, cy + r * 0.15f, r * 0.36f, paint)
                canvas.drawRect(cx - r * 0.14f, cy - r * 0.42f, cx + r * 0.14f, cy - r * 0.08f, paint)
                paint.color = 0xFFFEF08A.toInt()
                canvas.drawCircle(cx + r * 0.28f, cy - r * 0.32f, r * 0.12f, paint)
                canvas.drawCircle(cx - r * 0.12f, cy + r * 0.10f, r * 0.09f, paint)
            }
            SkillType.MERCHANTING -> {
                // Double gold guild coins
                paint.color = 0xFFD97706.toInt()
                canvas.drawCircle(cx + r * 0.14f, cy - r * 0.08f, r * 0.34f, paint)
                paint.color = 0xFFFBBF24.toInt()
                canvas.drawCircle(cx - r * 0.10f, cy + r * 0.10f, r * 0.34f, paint)
                stroke.strokeWidth = s * 0.045f
                stroke.color = 0xFFFFF8E7.toInt()
                canvas.drawCircle(cx - r * 0.10f, cy + r * 0.10f, r * 0.21f, stroke)
            }
        }
    }
}

/**
 * Illustrated cozy icon medallions for Commodities, Forage Gear, & Relics.
 */
class ItemEmblemView(
    context: Context,
    var emblem: EmblemKind = EmblemKind.BAIT
) : View(context) {
    enum class EmblemKind(val color: Int) {
        BAIT(0xFF38BDF8.toInt()),
        SHARD(0xFF34D399.toInt()),
        CATALYST(0xFFC084FC.toInt()),
        GEAR_NET(0xFF38BDF8.toInt()),
        GEAR_BOOTS(0xFF34D399.toInt()),
        GEAR_BELL(0xFFFBBF24.toInt()),
        RELIC(0xFFD9587A.toInt());

        companion object {
            fun fromGear(gear: ForageGear): EmblemKind = when (gear) {
                ForageGear.BUTTERFLY_NET -> GEAR_NET
                ForageGear.BOUNCY_BOOTS -> GEAR_BOOTS
                ForageGear.HERO_BELL -> GEAR_BELL
            }
        }
    }

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val s = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val sz = minOf(w, h)
        if (sz <= 0f) return
        val cx = w * 0.5f
        val cy = h * 0.5f
        val r = sz * 0.44f

        p.style = Paint.Style.FILL
        p.color = UiTheme.withAlpha(emblem.color, 44)
        canvas.drawCircle(cx, cy, r, p)
        s.strokeWidth = sz * 0.055f
        s.color = emblem.color
        canvas.drawCircle(cx, cy, r, s)

        p.color = emblem.color
        when (emblem) {
            EmblemKind.BAIT -> {
                // Cozy ticket stub with star
                val rect = RectF(cx - r * 0.45f, cy - r * 0.28f, cx + r * 0.45f, cy + r * 0.28f)
                canvas.drawRoundRect(rect, r * 0.14f, r * 0.14f, p)
                p.color = Color.WHITE
                canvas.drawCircle(cx, cy, r * 0.13f, p)
            }
            EmblemKind.SHARD -> {
                val crystal = Path().apply {
                    moveTo(cx, cy - r * 0.50f)
                    lineTo(cx + r * 0.34f, cy)
                    lineTo(cx, cy + r * 0.50f)
                    lineTo(cx - r * 0.34f, cy)
                    close()
                }
                canvas.drawPath(crystal, p)
                p.color = 0xAAFFFFFF.toInt()
                canvas.drawCircle(cx - r * 0.08f, cy - r * 0.14f, r * 0.09f, p)
            }
            EmblemKind.CATALYST, EmblemKind.RELIC -> {
                // 4-point star gem
                val path = Path()
                for (i in 0 until 8) {
                    val ang = i * Math.PI / 4.0
                    val rr = if (i % 2 == 0) r * 0.52f else r * 0.20f
                    val px = cx + (cos(ang) * rr).toFloat()
                    val py = cy + (sin(ang) * rr).toFloat()
                    if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                path.close()
                canvas.drawPath(path, p)
            }
            EmblemKind.GEAR_NET -> {
                s.strokeWidth = sz * 0.07f
                canvas.drawLine(cx - r * 0.36f, cy + r * 0.42f, cx + r * 0.10f, cy - r * 0.04f, s)
                canvas.drawCircle(cx + r * 0.18f, cy - r * 0.18f, r * 0.28f, s)
            }
            EmblemKind.GEAR_BOOTS -> {
                val boot = Path().apply {
                    moveTo(cx - r * 0.28f, cy - r * 0.40f)
                    lineTo(cx + r * 0.12f, cy - r * 0.40f)
                    lineTo(cx + r * 0.12f, cy + r * 0.10f)
                    lineTo(cx + r * 0.42f, cy + r * 0.14f)
                    lineTo(cx + r * 0.42f, cy + r * 0.38f)
                    lineTo(cx - r * 0.28f, cy + r * 0.38f)
                    close()
                }
                canvas.drawPath(boot, p)
            }
            EmblemKind.GEAR_BELL -> {
                val bell = Path().apply {
                    moveTo(cx - r * 0.38f, cy + r * 0.24f)
                    quadTo(cx - r * 0.28f, cy - r * 0.42f, cx, cy - r * 0.42f)
                    quadTo(cx + r * 0.28f, cy - r * 0.42f, cx + r * 0.38f, cy + r * 0.24f)
                    close()
                }
                canvas.drawPath(bell, p)
                canvas.drawCircle(cx, cy + r * 0.34f, r * 0.12f, p)
            }
        }
    }
}

/**
 * Full-screen celebratory confetti / star particle layer attached over the main UI.
 */
class SparkleBurstOverlay(context: Context) : View(context) {
    private data class Confetti(
        var x: Float,
        var y: Float,
        var vx: Float,
        var vy: Float,
        var life: Float,
        var size: Float,
        val color: Int
    )

    private val handler = Handler(Looper.getMainLooper())
    private val particles = mutableListOf<Confetti>()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var running = false

    private val tick = object : Runnable {
        override fun run() {
            if (particles.isEmpty()) {
                running = false
                invalidate()
                return
            }
            val it = particles.iterator()
            while (it.hasNext()) {
                val c = it.next()
                c.x += c.vx
                c.y += c.vy
                c.vy += 0.28f
                c.vx *= 0.985f
                c.life -= 0.024f
                if (c.life <= 0f) it.remove()
            }
            invalidate()
            handler.postDelayed(this, 16L)
        }
    }

    init {
        isClickable = false
        isFocusable = false
    }

    fun triggerCenterBurst(accentColor: Int = 0xFFD9587A.toInt()) {
        val cx = (width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels) * 0.5f
        val cy = (height.takeIf { it > 0 } ?: resources.displayMetrics.heightPixels) * 0.42f
        val colors = intArrayOf(accentColor, 0xFFFBBF24.toInt(), 0xFF34D399.toInt(), 0xFF38BDF8.toInt(), 0xFFC084FC.toInt())
        repeat(30) {
            val ang = Random.nextDouble(0.0, Math.PI * 2.0)
            val spd = Random.nextFloat() * 11f + 3.5f
            particles.add(
                Confetti(
                    x = cx + Random.nextFloat() * 40f - 20f,
                    y = cy + Random.nextFloat() * 40f - 20f,
                    vx = (cos(ang) * spd).toFloat(),
                    vy = (sin(ang) * spd - 5f).toFloat(),
                    life = 1.0f,
                    size = Random.nextFloat() * 7f + 5f,
                    color = colors[it % colors.size]
                )
            )
        }
        if (!running) {
            running = true
            handler.post(tick)
        }
    }

    override fun onDraw(canvas: Canvas) {
        for (c in particles) {
            paint.color = UiTheme.withAlpha(c.color, (c.life.coerceIn(0f, 1f) * 245).toInt())
            canvas.drawCircle(c.x, c.y, c.size * (0.4f + 0.6f * c.life), paint)
        }
    }
}
