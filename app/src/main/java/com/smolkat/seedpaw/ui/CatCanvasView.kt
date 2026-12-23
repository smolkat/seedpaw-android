package com.smolkat.seedpaw.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import android.view.View
import com.smolkat.seedpaw.core.BodyBuild
import com.smolkat.seedpaw.core.CatTraits
import com.smolkat.seedpaw.core.CoatPattern
import com.smolkat.seedpaw.core.EarShape
import com.smolkat.seedpaw.core.EyeStyle
import com.smolkat.seedpaw.core.Rarity
import com.smolkat.seedpaw.core.SplitMix64
import com.smolkat.seedpaw.core.TailType
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 100% Procedural Vector Cat Renderer using Canvas paths & parametric morphology.
 * Visibility-aware 60fps ticker and zero-allocation onDraw path.
 */
class CatCanvasView(context: Context) : View(context) {
    var traits: CatTraits? = null
        set(value) {
            field = value
            phaseOffset = ((value?.rawSeed ?: 0L) and 0xFFL).toFloat() * 0.13f
            invalidate()
        }

    var animateIdle: Boolean = true
        set(value) {
            field = value
            syncTicker()
        }

    var showAura: Boolean = true
    var showPurrParticles: Boolean = false

    private var phaseOffset = 0f
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val path = Path()
    private val rect = RectF()
    private val scratchRect = RectF()

    private val frameTicker = object : Runnable {
        override fun run() {
            if (!shouldAnimate()) return
            invalidate()
            postOnAnimation(this)
        }
    }

    private fun shouldAnimate(): Boolean = animateIdle && isAttachedToWindow && isShown

    private fun syncTicker() {
        removeCallbacks(frameTicker)
        if (shouldAnimate()) postOnAnimation(frameTicker)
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

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val t = traits ?: return
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 4f || h <= 4f) return
        val size = minOf(w, h)
        val timeSec = if (animateIdle) (SystemClock.uptimeMillis() % 100_000L) / 1000f + phaseOffset else 0.4f
        drawCat(
            canvas = canvas,
            t = t,
            cx = w / 2f,
            cy = h / 2f,
            radius = size * 0.44f,
            timeSec = timeSec,
            showAura = showAura,
            showPurrParticles = showPurrParticles,
            paint = paint,
            strokePaint = strokePaint,
            path = path,
            rect = rect,
            scratchRect = scratchRect
        )
    }

    companion object {
        // Bounded UI-thread caches so onDraw never allocates SplitMix64 or LinearGradient per frame.
        private val cosmicOffsetsCache = HashMap<Long, FloatArray>()
        private val shaderCache = HashMap<Long, LinearGradient>()

        private fun getCosmicOffsets(rawSeed: Long): FloatArray {
            cosmicOffsetsCache[rawSeed]?.let { return it }
            if (cosmicOffsetsCache.size > 128) cosmicOffsetsCache.clear()
            val rng = SplitMix64(rawSeed xor 0xC051C5EEDL)
            val arr = FloatArray(14)
            for (i in 0 until 7) {
                val angle = rng.nextInt(360) * (PI / 180.0)
                val dist = rng.nextIntRange(18, 65) / 100.0
                arr[i * 2] = (cos(angle) * dist).toFloat()
                arr[i * 2 + 1] = (sin(angle) * dist).toFloat()
            }
            cosmicOffsetsCache[rawSeed] = arr
            return arr
        }

        private fun getPrismaticShader(
            key: Long,
            x0: Float,
            y0: Float,
            x1: Float,
            y1: Float,
            colors: IntArray
        ): LinearGradient {
            val fullKey = key xor
                (java.lang.Float.floatToIntBits(x0).toLong() shl 32) xor
                java.lang.Float.floatToIntBits(y0).toLong() xor
                (java.lang.Float.floatToIntBits(x1).toLong() shl 16)
            shaderCache[fullKey]?.let { return it }
            if (shaderCache.size > 64) shaderCache.clear()
            val lg = LinearGradient(x0, y0, x1, y1, colors, null, Shader.TileMode.CLAMP)
            shaderCache[fullKey] = lg
            return lg
        }

        fun drawCat(
            canvas: Canvas,
            t: CatTraits,
            cx: Float,
            cy: Float,
            radius: Float,
            timeSec: Float,
            showAura: Boolean,
            showPurrParticles: Boolean,
            paint: Paint,
            strokePaint: Paint,
            path: Path,
            rect: RectF,
            scratchRect: RectF = RectF(),
            petBounce01: Float = 0f
        ) {
            val pal = t.palette
            val bounceOffset = if (petBounce01 > 0f) -sin(petBounce01 * PI.toFloat()) * radius * 0.24f else 0f
            val effectiveCy = cy + bounceOffset
            val breath = sin(timeSec * 2.1f) * radius * 0.032f
            val tailSway = sin(timeSec * (if (petBounce01 > 0f) 7.5f else 2.8f)) * 0.16f
            val blinkPhase = (timeSec % 4.2f)
            val isBlinking = blinkPhase > 3.96f && blinkPhase < 4.14f

            // Rarity aura halo
            if (showAura && t.rarity.ordinal >= Rarity.RARE.ordinal) {
                val auraAlpha = when (t.rarity) {
                    Rarity.PRISMATIC -> 74
                    Rarity.MYTHIC -> 58
                    Rarity.EPIC -> 44
                    else -> 28
                }
                val pulse = 1.0f + sin(timeSec * 3.0f) * 0.07f
                paint.shader = null
                paint.style = Paint.Style.FILL
                paint.color = UiTheme.withAlpha(pal.auraArgb, auraAlpha)
                canvas.drawCircle(cx, effectiveCy + radius * 0.04f, radius * 1.12f * pulse, paint)
            }

            // Ground shadow (shrinks slightly during pet hop)
            paint.shader = null
            paint.style = Paint.Style.FILL
            paint.color = 0x33000000
            val shadowScale = 1f - (if (petBounce01 > 0f) sin(petBounce01 * PI.toFloat()) * 0.22f else 0f)
            rect.set(
                cx - radius * 0.66f * shadowScale,
                cy + radius * 0.68f,
                cx + radius * 0.66f * shadowScale,
                cy + radius * 0.90f
            )
            canvas.drawOval(rect, paint)

            // Tail behind body
            drawTail(canvas, t.tailType, pal.primaryArgb, pal.secondaryArgb, cx, effectiveCy, radius, tailSway, strokePaint, paint, path)

            // Body dimensions by Build
            val bodyW = when (t.bodyBuild) {
                BodyBuild.SLEEK -> radius * 0.48f
                BodyBuild.CLASSIC -> radius * 0.56f
                BodyBuild.CHONKY -> radius * 0.68f
            }
            val bodyH = when (t.bodyBuild) {
                BodyBuild.SLEEK -> radius * 0.52f
                BodyBuild.CLASSIC -> radius * 0.48f
                BodyBuild.CHONKY -> radius * 0.50f
            }
            val bodyCy = effectiveCy + radius * 0.34f - breath * 0.5f

            paint.style = Paint.Style.FILL
            if (t.rarity == Rarity.PRISMATIC) {
                paint.shader = getPrismaticShader(
                    t.rawSeed xor 0x11L,
                    cx - bodyW, bodyCy - bodyH, cx + bodyW, bodyCy + bodyH,
                    intArrayOf(pal.primaryArgb, pal.auraArgb, pal.accentArgb)
                )
            } else {
                paint.shader = null
                paint.color = pal.primaryArgb
            }
            rect.set(cx - bodyW, bodyCy - bodyH, cx + bodyW, bodyCy + bodyH)
            canvas.drawOval(rect, paint)
            paint.shader = null

            // Pattern overlays on body
            drawBodyPattern(canvas, t, cx, bodyCy, bodyW, bodyH, paint, strokePaint, path, rect)

            // Little paws
            paint.color = if (t.pattern == CoatPattern.TUXEDO || t.pattern == CoatPattern.SIAMESE) {
                if (t.pattern == CoatPattern.TUXEDO) 0xFFFAF5FF.toInt() else pal.secondaryArgb
            } else {
                pal.primaryArgb
            }
            canvas.drawCircle(cx - bodyW * 0.42f, effectiveCy + radius * 0.72f, radius * 0.14f, paint)
            canvas.drawCircle(cx + bodyW * 0.42f, effectiveCy + radius * 0.72f, radius * 0.14f, paint)

            // Head
            val headR = radius * 0.52f
            val headCy = effectiveCy - radius * 0.16f - breath

            // Ears
            drawEars(canvas, t.earShape, pal.primaryArgb, pal.secondaryArgb, pal.noseArgb, t.pattern, cx, headCy, headR, paint, path)

            // Head base
            if (t.rarity == Rarity.PRISMATIC) {
                paint.shader = getPrismaticShader(
                    t.rawSeed xor 0x22L,
                    cx - headR, headCy - headR, cx + headR, headCy + headR,
                    intArrayOf(pal.primaryArgb, pal.auraArgb)
                )
            } else {
                paint.shader = null
                paint.color = pal.primaryArgb
            }
            rect.set(cx - headR * 1.08f, headCy - headR * 0.90f, cx + headR * 1.08f, headCy + headR * 0.88f)
            canvas.drawOval(rect, paint)
            paint.shader = null

            // Head pattern accents
            drawHeadPattern(canvas, t, cx, headCy, headR, paint, strokePaint, path, rect)

            // Crown / Halo ornaments for high-tier rarities so tiers FEEL unmistakably special!
            if (t.rarity.ordinal >= Rarity.EPIC.ordinal) {
                val crownY = headCy - headR * 1.05f
                val cw = headR * 0.42f
                val ch = headR * (if (t.rarity == Rarity.PRISMATIC) 0.44f else 0.34f)
                paint.shader = null
                paint.style = Paint.Style.FILL
                paint.color = when (t.rarity) {
                    Rarity.PRISMATIC -> 0xFFF472B6.toInt()
                    Rarity.MYTHIC -> 0xFFFBBF24.toInt()
                    else -> 0xFFC084FC.toInt()
                }
                path.reset()
                path.moveTo(cx - cw, crownY + ch * 0.55f)
                path.lineTo(cx - cw * 1.1f, crownY - ch * 0.45f)
                path.lineTo(cx - cw * 0.45f, crownY + ch * 0.05f)
                path.lineTo(cx, crownY - ch * (if (t.rarity == Rarity.PRISMATIC) 0.78f else 0.55f))
                path.lineTo(cx + cw * 0.45f, crownY + ch * 0.05f)
                path.lineTo(cx + cw * 1.1f, crownY - ch * 0.45f)
                path.lineTo(cx + cw, crownY + ch * 0.55f)
                path.close()
                canvas.drawPath(path, paint)
                if (t.rarity == Rarity.PRISMATIC) {
                    paint.color = 0xFFFFFFFF.toInt()
                    canvas.drawCircle(cx, crownY - ch * 0.12f, headR * 0.10f, paint)
                }
            }

            // Eyes (happy curved eyes during pet bounce!)
            drawEyes(
                canvas, t.eyeStyle, pal.eyeArgb, cx, headCy, headR,
                isBlinking || petBounce01 > 0f, timeSec, paint, strokePaint, path, scratchRect
            )

            // Nose & cozy mouth
            paint.style = Paint.Style.FILL
            paint.color = pal.noseArgb
            path.reset()
            path.moveTo(cx - headR * 0.09f, headCy + headR * 0.18f)
            path.lineTo(cx + headR * 0.09f, headCy + headR * 0.18f)
            path.lineTo(cx, headCy + headR * 0.29f)
            path.close()
            canvas.drawPath(path, paint)

            strokePaint.color = 0xAA241E38.toInt()
            strokePaint.strokeWidth = (radius * 0.04f).coerceAtLeast(1.5f)
            path.reset()
            path.moveTo(cx, headCy + headR * 0.28f)
            path.quadTo(cx - headR * 0.12f, headCy + headR * 0.40f, cx - headR * 0.20f, headCy + headR * 0.31f)
            path.moveTo(cx, headCy + headR * 0.28f)
            path.quadTo(cx + headR * 0.12f, headCy + headR * 0.40f, cx + headR * 0.20f, headCy + headR * 0.31f)
            canvas.drawPath(path, strokePaint)

            // Blush cheeks
            paint.color = UiTheme.withAlpha(pal.noseArgb, if (petBounce01 > 0f) 150 else 90)
            canvas.drawCircle(cx - headR * 0.56f, headCy + headR * 0.24f, headR * 0.13f, paint)
            canvas.drawCircle(cx + headR * 0.56f, headCy + headR * 0.24f, headR * 0.13f, paint)

            // Whiskers
            strokePaint.color = 0x77FFFFFF
            strokePaint.strokeWidth = (radius * 0.024f).coerceAtLeast(1f)
            for (side in intArrayOf(-1, 1)) {
                canvas.drawLine(
                    cx + side * headR * 0.62f, headCy + headR * 0.15f,
                    cx + side * headR * 1.12f, headCy + headR * 0.08f, strokePaint
                )
                canvas.drawLine(
                    cx + side * headR * 0.64f, headCy + headR * 0.27f,
                    cx + side * headR * 1.14f, headCy + headR * 0.31f, strokePaint
                )
            }

            // Floating purr / sparkle particles (or heart burst when petted)
            if (showPurrParticles || petBounce01 > 0f) {
                paint.style = Paint.Style.FILL
                val count = if (petBounce01 > 0f) 4 else 3
                for (i in 0 until count) {
                    val cycle = if (petBounce01 > 0f) petBounce01 else ((timeSec * 0.55f + i * 0.33f) % 1f)
                    val px = cx + sin(cycle * 2f * PI.toFloat() + i * 1.7f) * radius * (if (petBounce01 > 0f) 0.72f else 0.55f)
                    val py = effectiveCy - radius * 0.65f - cycle * radius * 0.68f - i * radius * 0.06f
                    val alpha = ((1f - cycle) * 210f).toInt().coerceIn(0, 220)
                    paint.color = UiTheme.withAlpha(
                        if (petBounce01 > 0f) 0xFFF472B6.toInt() else if (t.rarity.isHighTier) pal.auraArgb else pal.noseArgb,
                        alpha
                    )
                    val ps = radius * (0.06f + 0.03f * (1f - cycle))
                    canvas.drawCircle(px, py, ps, paint)
                }
            }
        }

        private fun drawTail(
            canvas: Canvas,
            tailType: TailType,
            primary: Int,
            secondary: Int,
            cx: Float,
            cy: Float,
            r: Float,
            sway: Float,
            strokePaint: Paint,
            paint: Paint,
            path: Path
        ) {
            strokePaint.color = if (tailType == TailType.PLUME) secondary else primary
            when (tailType) {
                TailType.BOB -> {
                    paint.style = Paint.Style.FILL
                    paint.color = secondary
                    canvas.drawCircle(cx + r * 0.62f, cy + r * 0.42f + sway * r * 0.4f, r * 0.22f, paint)
                }
                TailType.WHIP -> {
                    strokePaint.strokeWidth = r * 0.14f
                    path.reset()
                    path.moveTo(cx + r * 0.42f, cy + r * 0.55f)
                    path.cubicTo(
                        cx + r * 0.92f, cy + r * 0.45f,
                        cx + r * (0.85f + sway), cy - r * 0.15f,
                        cx + r * (0.62f + sway * 1.4f), cy - r * 0.38f
                    )
                    canvas.drawPath(path, strokePaint)
                }
                TailType.PLUME -> {
                    strokePaint.strokeWidth = r * 0.24f
                    path.reset()
                    path.moveTo(cx + r * 0.36f, cy + r * 0.52f)
                    path.cubicTo(
                        cx + r * 0.98f, cy + r * 0.38f,
                        cx + r * (0.98f + sway), cy - r * 0.10f,
                        cx + r * (0.76f + sway), cy - r * 0.28f
                    )
                    canvas.drawPath(path, strokePaint)
                }
                TailType.CURLED -> {
                    strokePaint.strokeWidth = r * 0.16f
                    path.reset()
                    path.moveTo(cx + r * 0.40f, cy + r * 0.54f)
                    path.cubicTo(
                        cx + r * 1.00f, cy + r * 0.56f,
                        cx + r * (0.96f + sway * 0.6f), cy + r * 0.02f,
                        cx + r * (0.64f + sway * 0.8f), cy + r * 0.10f
                    )
                    canvas.drawPath(path, strokePaint)
                }
            }
        }

        private fun drawEars(
            canvas: Canvas,
            earShape: EarShape,
            primary: Int,
            secondary: Int,
            innerPink: Int,
            pattern: CoatPattern,
            cx: Float,
            headCy: Float,
            headR: Float,
            paint: Paint,
            path: Path
        ) {
            val earOuterColor = if (pattern == CoatPattern.SIAMESE) secondary else primary
            paint.style = Paint.Style.FILL
            for (side in intArrayOf(-1, 1)) {
                val baseX = cx + side * headR * 0.52f
                when (earShape) {
                    EarShape.POINTED, EarShape.TUFTED -> {
                        paint.color = earOuterColor
                        path.reset()
                        path.moveTo(baseX - side * headR * 0.28f, headCy - headR * 0.56f)
                        path.lineTo(baseX + side * headR * 0.26f, headCy - headR * 1.24f)
                        path.lineTo(baseX + side * headR * 0.46f, headCy - headR * 0.34f)
                        path.close()
                        canvas.drawPath(path, paint)

                        paint.color = UiTheme.withAlpha(innerPink, 170)
                        path.reset()
                        path.moveTo(baseX - side * headR * 0.14f, headCy - headR * 0.58f)
                        path.lineTo(baseX + side * headR * 0.20f, headCy - headR * 1.02f)
                        path.lineTo(baseX + side * headR * 0.30f, headCy - headR * 0.44f)
                        path.close()
                        canvas.drawPath(path, paint)

                        if (earShape == EarShape.TUFTED) {
                            paint.color = secondary
                            canvas.drawCircle(baseX + side * headR * 0.26f, headCy - headR * 1.24f, headR * 0.11f, paint)
                        }
                    }
                    EarShape.FOLDED -> {
                        paint.color = earOuterColor
                        path.reset()
                        path.moveTo(baseX - side * headR * 0.22f, headCy - headR * 0.62f)
                        path.quadTo(
                            baseX + side * headR * 0.48f, headCy - headR * 0.92f,
                            baseX + side * headR * 0.56f, headCy - headR * 0.30f
                        )
                        path.close()
                        canvas.drawPath(path, paint)
                    }
                    EarShape.ROUND -> {
                        paint.color = earOuterColor
                        canvas.drawCircle(baseX + side * headR * 0.18f, headCy - headR * 0.78f, headR * 0.34f, paint)
                        paint.color = UiTheme.withAlpha(innerPink, 165)
                        canvas.drawCircle(baseX + side * headR * 0.18f, headCy - headR * 0.78f, headR * 0.18f, paint)
                    }
                }
            }
        }

        private fun drawBodyPattern(
            canvas: Canvas,
            t: CatTraits,
            cx: Float,
            bodyCy: Float,
            bw: Float,
            bh: Float,
            paint: Paint,
            strokePaint: Paint,
            path: Path,
            rect: RectF
        ) {
            val pal = t.palette
            when (t.pattern) {
                CoatPattern.SOLID -> Unit
                CoatPattern.TUXEDO -> {
                    paint.color = 0xFFFAF5FF.toInt()
                    rect.set(cx - bw * 0.52f, bodyCy - bh * 0.52f, cx + bw * 0.52f, bodyCy + bh * 0.88f)
                    canvas.drawOval(rect, paint)
                }
                CoatPattern.TABBY -> {
                    strokePaint.color = UiTheme.withAlpha(pal.secondaryArgb, 185)
                    strokePaint.strokeWidth = (bw * 0.14f).coerceAtLeast(1.5f)
                    for (dy in floatArrayOf(-0.28f, 0.05f, 0.36f)) {
                        canvas.drawLine(cx - bw * 0.65f, bodyCy + bh * dy, cx - bw * 0.25f, bodyCy + bh * dy, strokePaint)
                        canvas.drawLine(cx + bw * 0.25f, bodyCy + bh * dy, cx + bw * 0.65f, bodyCy + bh * dy, strokePaint)
                    }
                }
                CoatPattern.CALICO -> {
                    paint.color = pal.secondaryArgb
                    canvas.drawCircle(cx - bw * 0.38f, bodyCy + bh * 0.12f, bw * 0.34f, paint)
                    paint.color = pal.accentArgb
                    canvas.drawCircle(cx + bw * 0.36f, bodyCy - bh * 0.14f, bw * 0.28f, paint)
                }
                CoatPattern.SIAMESE -> {
                    paint.color = UiTheme.withAlpha(pal.secondaryArgb, 130)
                    rect.set(cx - bw * 0.72f, bodyCy + bh * 0.25f, cx + bw * 0.72f, bodyCy + bh * 0.95f)
                    canvas.drawOval(rect, paint)
                }
                CoatPattern.COSMIC -> {
                    val offsets = getCosmicOffsets(t.rawSeed)
                    for (i in 0 until 7) {
                        val sx = cx + offsets[i * 2] * bw
                        val sy = bodyCy + offsets[i * 2 + 1] * bh
                        paint.color = if (i % 2 == 0) 0xDDFFFFFF.toInt() else UiTheme.withAlpha(pal.accentArgb, 210)
                        canvas.drawCircle(sx, sy, (bw * 0.08f).coerceAtLeast(1.5f), paint)
                    }
                }
            }
        }

        private fun drawHeadPattern(
            canvas: Canvas,
            t: CatTraits,
            cx: Float,
            headCy: Float,
            headR: Float,
            paint: Paint,
            strokePaint: Paint,
            path: Path,
            rect: RectF
        ) {
            val pal = t.palette
            when (t.pattern) {
                CoatPattern.TABBY -> {
                    strokePaint.color = UiTheme.withAlpha(pal.secondaryArgb, 200)
                    strokePaint.strokeWidth = (headR * 0.10f).coerceAtLeast(1.5f)
                    for (dx in floatArrayOf(-0.22f, 0f, 0.22f)) {
                        canvas.drawLine(
                            cx + headR * dx, headCy - headR * 0.74f,
                            cx + headR * dx * 0.85f, headCy - headR * 0.44f, strokePaint
                        )
                    }
                }
                CoatPattern.CALICO -> {
                    paint.color = pal.secondaryArgb
                    canvas.drawCircle(cx - headR * 0.48f, headCy - headR * 0.36f, headR * 0.34f, paint)
                    paint.color = pal.accentArgb
                    canvas.drawCircle(cx + headR * 0.56f, headCy - headR * 0.28f, headR * 0.24f, paint)
                }
                CoatPattern.SIAMESE -> {
                    paint.color = UiTheme.withAlpha(pal.secondaryArgb, 165)
                    rect.set(cx - headR * 0.54f, headCy - headR * 0.18f, cx + headR * 0.54f, headCy + headR * 0.56f)
                    canvas.drawOval(rect, paint)
                }
                CoatPattern.TUXEDO -> {
                    paint.color = 0xFFFAF5FF.toInt()
                    path.reset()
                    path.moveTo(cx, headCy + headR * 0.02f)
                    path.lineTo(cx - headR * 0.42f, headCy + headR * 0.76f)
                    path.lineTo(cx + headR * 0.42f, headCy + headR * 0.76f)
                    path.close()
                    canvas.drawPath(path, paint)
                }
                CoatPattern.COSMIC -> {
                    paint.color = 0xEEFFFFFF.toInt()
                    canvas.drawCircle(cx, headCy - headR * 0.52f, (headR * 0.11f).coerceAtLeast(1.8f), paint)
                    paint.color = UiTheme.withAlpha(pal.accentArgb, 220)
                    canvas.drawCircle(cx - headR * 0.34f, headCy - headR * 0.44f, (headR * 0.07f).coerceAtLeast(1.3f), paint)
                }
                CoatPattern.SOLID -> Unit
            }
        }

        private fun drawEyes(
            canvas: Canvas,
            style: EyeStyle,
            eyeColor: Int,
            cx: Float,
            headCy: Float,
            headR: Float,
            isBlinking: Boolean,
            timeSec: Float,
            paint: Paint,
            strokePaint: Paint,
            path: Path,
            scratchRect: RectF
        ) {
            val eyeY = headCy - headR * 0.02f
            val offsetX = headR * 0.40f
            val eyeR = headR * 0.16f

            if (isBlinking || style == EyeStyle.SLEEPY) {
                strokePaint.color = 0xFF231D33.toInt()
                strokePaint.strokeWidth = (headR * 0.08f).coerceAtLeast(1.8f)
                for (side in intArrayOf(-1, 1)) {
                    val ex = cx + side * offsetX
                    path.reset()
                    path.moveTo(ex - eyeR, eyeY)
                    path.quadTo(ex, eyeY + eyeR * 0.9f, ex + eyeR, eyeY)
                    canvas.drawPath(path, strokePaint)
                }
                return
            }

            paint.style = Paint.Style.FILL
            for (side in intArrayOf(-1, 1)) {
                val ex = cx + side * offsetX
                paint.color = if (style == EyeStyle.STARRY) eyeColor else 0xFF231D33.toInt()
                when (style) {
                    EyeStyle.ROUND -> canvas.drawCircle(ex, eyeY, eyeR * 1.05f, paint)
                    EyeStyle.ALMOND -> {
                        scratchRect.set(ex - eyeR * 1.12f, eyeY - eyeR * 0.85f, ex + eyeR * 1.12f, eyeY + eyeR * 0.85f)
                        canvas.drawOval(scratchRect, paint)
                    }
                    EyeStyle.STARRY -> {
                        canvas.drawCircle(ex, eyeY, eyeR * 1.15f, paint)
                        val twinkle = 0.85f + 0.15f * sin(timeSec * 5f)
                        paint.color = Color.WHITE
                        path.reset()
                        val sr = eyeR * 0.65f * twinkle
                        path.moveTo(ex, eyeY - sr)
                        path.lineTo(ex + sr * 0.30f, eyeY - sr * 0.30f)
                        path.lineTo(ex + sr, eyeY)
                        path.lineTo(ex + sr * 0.30f, eyeY + sr * 0.30f)
                        path.lineTo(ex, eyeY + sr)
                        path.lineTo(ex - sr * 0.30f, eyeY + sr * 0.30f)
                        path.lineTo(ex - sr, eyeY)
                        path.lineTo(ex - sr * 0.30f, eyeY - sr * 0.30f)
                        path.close()
                        canvas.drawPath(path, paint)
                    }
                    EyeStyle.SLEEPY -> Unit
                }
                if (style != EyeStyle.STARRY) {
                    paint.color = eyeColor
                    canvas.drawCircle(ex, eyeY + eyeR * 0.12f, eyeR * 0.60f, paint)
                    paint.color = Color.WHITE
                    canvas.drawCircle(ex + eyeR * 0.28f, eyeY - eyeR * 0.30f, eyeR * 0.30f, paint)
                }
            }
        }
    }
}
