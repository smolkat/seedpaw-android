package com.smolkat.seedpaw.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import com.smolkat.seedpaw.R
import com.smolkat.seedpaw.core.CatEntity
import com.smolkat.seedpaw.core.ForageBiome
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/**
 * Overhauled Wild Trail Foraging Minigame!
 * - Active Pounce & Sweep collection of Catnip, Wild Berries, Fireflies, and Mystery Charms.
 * - AVOID crimson Bramble Hazards (hitting one breaks your streak & costs a Shield pip).
 * - Reach Combo >= 5 to ignite GOLDEN FEVER (faster spawns, magnet pull, +50% loot!).
 * - Zero fake free loot on AFK (reports real nodesHit & hazardsHit).
 */
class ForageCanvasView(context: Context) : View(context) {

    enum class LootKind(val label: String, val coinMult: Float, val colorArgb: Int) {
        CATNIP("Catnip", 1.0f, 0xFF34A867.toInt()),
        BERRY("Wild Berry", 1.4f, 0xFFE6536E.toInt()),
        FIREFLY("Firefly", 1.75f, 0xFFF59E0B.toInt()),
        MYSTERY_PAW("Relic Charm", 2.3f, 0xFF9366F5.toInt())
    }

    private data class TrailNode(
        var x: Float,
        var y: Float,
        val kind: LootKind?, // null = Bramble Hazard!
        val bornMs: Long,
        val lifeMs: Long,
        var hit: Boolean = false
    )

    private data class Particle(
        var x: Float, var y: Float, var vx: Float, var vy: Float,
        val color: Int, var alpha: Float = 1f, var size: Float = 4f
    )

    private data class TrailDot(val x: Float, val y: Float, val bornMs: Long)
    private data class FloatPopup(var x: Float, var y: Float, val text: String, val color: Int, val bornMs: Long)

    var biome: ForageBiome = ForageBiome.SUNLIT_MEADOW
        set(value) {
            if (field != value) {
                field = value
                cachedBiome = null
                invalidate()
            }
        }
    var leadCat: CatEntity? = null
    var gearLootBonusPct: Int = 0
    var onNodeHit: ((combo: Int) -> Unit)? = null
    var onHazardHit: (() -> Unit)? = null
    var onExpeditionComplete: ((nodesHit: Int, maxCombo: Int, hazardsHit: Int) -> Unit)? = null

    private var active = false
    private var startMs = 0L
    private val totalDurationMs = 18_000L
    private var lastSpawnMs = 0L
    private var lastFrameMs = 0L
    private var lastTrailMs = 0L
    private var shakeUntilMs = 0L

    private var catX = 0.5f
    private var catY = 0.72f
    private var catTargetX = 0.5f
    private var catTargetY = 0.72f
    private var catInitPx = false
    private var pounceProgress = 1f
    private var pounceStartX = 0f
    private var pounceStartY = 0f

    private var nodesHit = 0
    private var hazardsHit = 0
    private var combo = 0
    private var maxCombo = 0
    private val nodes = mutableListOf<TrailNode>()
    private val particles = mutableListOf<Particle>()
    private val trails = mutableListOf<TrailDot>()
    private val popups = mutableListOf<FloatPopup>()
    private val rng = Random(System.currentTimeMillis())

    private var cachedBiomeBmp: Bitmap? = null
    private var cachedBiome: ForageBiome? = null
    private val bmpSrcRect = Rect()
    private val bmpDstRect = RectF()
    private val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    private val path = Path()
    private val arcRect = RectF()
    private val scratchRect = RectF()
    private val hudRect = RectF()

    private val frameTick = object : Runnable {
        override fun run() {
            if (!active || !isAttachedToWindow || !isShown) return
            stepSimulation()
            invalidate()
            if (active) postOnAnimation(this)
        }
    }

    fun startExpedition() {
        active = true
        startMs = System.currentTimeMillis()
        lastFrameMs = startMs
        lastSpawnMs = 0L
        lastTrailMs = 0L
        shakeUntilMs = 0L
        nodesHit = 0
        hazardsHit = 0
        combo = 0
        maxCombo = 0
        nodes.clear()
        particles.clear()
        trails.clear()
        popups.clear()
        catInitPx = false
        pounceProgress = 1f
        if (width > 0 && height > 0) {
            initCatPos()
            spawnNode(startMs, allowHazard = false)
            spawnNode(startMs, allowHazard = false)
            lastSpawnMs = startMs
        }
        removeCallbacks(frameTick)
        postOnAnimation(frameTick)
    }

    fun stopExpeditionEarly(): Boolean {
        if (!active) return false
        finishExpedition()
        return true
    }

    fun isExpeditionActive(): Boolean = active

    private fun initCatPos() {
        catX = width * 0.5f
        catY = height * 0.72f
        catTargetX = catX
        catTargetY = catY
        pounceStartX = catX
        pounceStartY = catY
        catInitPx = true
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        removeCallbacks(frameTick)
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (visibility == VISIBLE && active) {
            removeCallbacks(frameTick)
            postOnAnimation(frameTick)
        } else {
            removeCallbacks(frameTick)
        }
    }

    private fun stepSimulation() {
        val now = System.currentTimeMillis()
        val dt = ((now - lastFrameMs).coerceIn(1L, 60L)) / 1000f
        lastFrameMs = now
        if (width <= 0 || height <= 0) return
        if (!catInitPx) {
            initCatPos()
            spawnNode(now, allowHazard = false)
            lastSpawnMs = now
        }
        val elapsed = now - startMs
        if (elapsed >= totalDurationMs) {
            finishExpedition()
            return
        }

        val isFever = combo >= 5
        val spawnInterval = (when (biome) {
            ForageBiome.SUNLIT_MEADOW -> 1_120L
            ForageBiome.MOSSY_HOLLOW -> 980L
            ForageBiome.MOONLIT_WHARF -> 880L
            ForageBiome.ASTRAL_CANOPY -> 780L
        } - if (isFever) 220L else 0L).coerceAtLeast(520L)

        if (nodes.size < (if (isFever) 6 else 5) && (now - lastSpawnMs >= spawnInterval || nodes.none { it.kind != null })) {
            spawnNode(now, allowHazard = elapsed > 2_000L)
            lastSpawnMs = now
        }

        val it = nodes.iterator()
        while (it.hasNext()) {
            val n = it.next()
            if (n.hit) {
                it.remove()
            } else if (now - n.bornMs >= n.lifeMs) {
                if (n.kind != null) combo = 0
                it.remove()
            }
        }

        if (pounceProgress < 1f) {
            pounceProgress = (pounceProgress + dt * 5.2f).coerceAtMost(1f)
            val ease = 1f - (1f - pounceProgress) * (1f - pounceProgress)
            catX = pounceStartX + (catTargetX - pounceStartX) * ease
            catY = pounceStartY + (catTargetY - pounceStartY) * ease
            if (now - lastTrailMs >= 32L) {
                lastTrailMs = now
                trails.add(TrailDot(catX, catY, now))
            }
            val pickupR = UiTheme.dp(context, if (isFever) 60f else 46f).toFloat()
            checkCollisionNear(catX, catY, pickupR, now)
        }

        // Golden Fever gently pulls nearby loot nodes toward your cat!
        if (isFever) {
            val dp = resources.displayMetrics.density
            for (n in nodes) {
                if (n.hit || n.kind == null) continue
                val dist = hypot(catX - n.x, catY - n.y)
                if (dist in 20f..(120f * dp)) {
                    n.x += ((catX - n.x) / dist) * 115f * dp * dt
                    n.y += ((catY - n.y) / dist) * 115f * dp * dt
                }
            }
        }

        val trIt = trails.iterator()
        while (trIt.hasNext()) {
            if (now - trIt.next().bornMs > 420L) trIt.remove()
        }
        val pit = particles.iterator()
        while (pit.hasNext()) {
            val p = pit.next()
            p.x += p.vx * dt
            p.y += p.vy * dt
            p.vy += 220f * dt
            p.alpha -= dt * 1.9f
            if (p.alpha <= 0f) pit.remove()
        }
        val popIt = popups.iterator()
        while (popIt.hasNext()) {
            if (now - popIt.next().bornMs > 900L) popIt.remove()
        }
    }

    private fun finishExpedition() {
        active = false
        removeCallbacks(frameTick)
        // Honest AFK protection: pass REAL nodesHit (can be 0!)
        onExpeditionComplete?.invoke(nodesHit, maxCombo, hazardsHit)
        invalidate()
    }

    private fun spawnNode(now: Long, allowHazard: Boolean) {
        if (width <= 0 || height <= 0) return
        val marginX = width * 0.14f
        val minY = height * 0.30f
        val maxY = height * 0.87f
        val x = marginX + rng.nextFloat() * (width - marginX * 2f)
        val y = minY + rng.nextFloat() * (maxY - minY)

        val hazardChance = if (allowHazard) (16 + biome.ordinal * 4) else 0
        val roll = rng.nextInt(100)
        if (roll < hazardChance) {
            nodes.add(TrailNode(x, y, null, now, 3_400L))
            return
        }
        val kindRoll = rng.nextInt(100)
        val kind = when {
            kindRoll < 12 -> LootKind.MYSTERY_PAW
            kindRoll < 38 -> LootKind.FIREFLY
            kindRoll < 68 -> LootKind.BERRY
            else -> LootKind.CATNIP
        }
        val life = if (kind == LootKind.FIREFLY || kind == LootKind.MYSTERY_PAW) 2_650L else 3_350L
        nodes.add(TrailNode(x, y, kind, now, life))
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!active) return super.onTouchEvent(event)
        if (event.action == MotionEvent.ACTION_DOWN) {
            if (!catInitPx) initCatPos()
            val tx = event.x.coerceIn(width * 0.08f, width * 0.92f)
            val ty = event.y.coerceIn(height * 0.24f, height * 0.90f)
            pounceStartX = catX
            pounceStartY = catY
            catTargetX = tx
            catTargetY = ty
            pounceProgress = 0f
            val now = System.currentTimeMillis()
            val isFever = combo >= 5
            checkCollisionNear(tx, ty, UiTheme.dp(context, if (isFever) 60f else 48f).toFloat(), now)
            invalidate()
            return true
        }
        return super.onTouchEvent(event)
    }

    private fun checkCollisionNear(cx: Float, cy: Float, radius: Float, now: Long) {
        val hazardRadius = UiTheme.dp(context, 34f).toFloat()
        for (n in nodes) {
            if (n.hit) continue
            val d = hypot(n.x - cx, n.y - cy)
            if (n.kind == null) {
                if (d <= hazardRadius) {
                    n.hit = true
                    hazardsHit++
                    combo = 0
                    shakeUntilMs = now + 220L
                    popups.add(FloatPopup(n.x, n.y - 16f, "OUCH! STREAK LOST", 0xFFFB7185.toInt(), now))
                    repeat(12) {
                        val ang = rng.nextDouble() * PI * 2.0
                        val spd = 80f + rng.nextFloat() * 140f
                        particles.add(Particle(n.x, n.y, (cos(ang) * spd).toFloat(), (sin(ang) * spd - 35f).toFloat(), 0xFFFB7185.toInt(), size = UiTheme.dp(context, 4f).toFloat()))
                    }
                    performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                    onHazardHit?.invoke()
                }
            } else if (d <= radius) {
                n.hit = true
                nodesHit++
                combo++
                if (combo > maxCombo) maxCombo = combo
                val isFever = combo >= 5
                val estCoins = (biome.baseCoinsPerNode * n.kind.coinMult * (1f + combo * 0.06f) * (1f + gearLootBonusPct / 100f)).toLong()
                val label = when {
                    isFever -> "+${estCoins}c FEVER ×$combo!"
                    combo >= 2 -> "+${estCoins}c ×$combo"
                    else -> "+${estCoins}c"
                }
                popups.add(FloatPopup(n.x, n.y - 18f, label, if (isFever) 0xFFFBBF24.toInt() else n.kind.colorArgb, now))
                repeat(if (isFever) 14 else 9) {
                    val ang = rng.nextDouble() * PI * 2.0
                    val spd = 70f + rng.nextFloat() * 140f
                    particles.add(Particle(n.x, n.y, (cos(ang) * spd).toFloat(), (sin(ang) * spd - 45f).toFloat(), if (isFever) 0xFFFBBF24.toInt() else n.kind.colorArgb, size = UiTheme.dp(context, 3.6f).toFloat()))
                }
                performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                onNodeHit?.invoke(combo)
            }
        }
    }

    private fun ensureBiomeBitmap(): Bitmap? {
        if (cachedBiome == biome && cachedBiomeBmp != null) return cachedBiomeBmp
        val resId = when (biome) {
            ForageBiome.SUNLIT_MEADOW -> R.drawable.biome_meadow
            ForageBiome.MOSSY_HOLLOW -> R.drawable.biome_hollow
            ForageBiome.MOONLIT_WHARF -> R.drawable.biome_wharf
            ForageBiome.ASTRAL_CANOPY -> R.drawable.biome_astral
        }
        cachedBiomeBmp = runCatching { BitmapFactory.decodeResource(resources, resId) }.getOrNull()
        cachedBiome = biome
        return cachedBiomeBmp
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val now = System.currentTimeMillis()
        val timeSec = (now % 100_000L) / 1000f
        val cr = UiTheme.dp(context, 18f).toFloat()

        path.reset()
        hudRect.set(0f, 0f, w, h)
        path.addRoundRect(hudRect, cr, cr, Path.Direction.CW)
        canvas.save()
        canvas.clipPath(path)

        if (active && now < shakeUntilMs) {
            val mag = UiTheme.dp(context, 5f).toFloat()
            canvas.translate((rng.nextFloat() - 0.5f) * mag, (rng.nextFloat() - 0.5f) * mag)
        }

        val bmp = ensureBiomeBitmap()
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
        } else {
            fillPaint.color = biome.groundArgb
            canvas.drawRect(0f, 0f, w, h, fillPaint)
        }

        // Trails
        val isFever = active && combo >= 5
        for (td in trails) {
            val age = (now - td.bornMs) / 420f
            val alpha = ((1f - age).coerceIn(0f, 1f) * 150).toInt()
            fillPaint.color = UiTheme.withAlpha(if (isFever) 0xFFFBBF24.toInt() else 0xFFFFFFFF.toInt(), alpha)
            canvas.drawCircle(td.x, td.y + UiTheme.dp(context, 10f), UiTheme.dp(context, 3.2f) * (1f - age * 0.5f), fillPaint)
        }

        // Draw Loot Nodes AND Bramble Hazards
        val nodeR = UiTheme.dp(context, 18f).toFloat()
        for (n in nodes) {
            if (n.hit) continue
            val fracLeft = (1f - (now - n.bornMs).toFloat() / n.lifeMs.toFloat()).coerceIn(0f, 1f)
            val bob = sin(timeSec * 4.5f + n.x * 0.05f) * UiTheme.dp(context, 3f)
            val nx = n.x
            val ny = n.y + bob
            if (n.kind == null) {
                // Spiky Crimson Bramble Hazard
                fillPaint.color = UiTheme.withAlpha(0xFFFB7185.toInt(), 95)
                canvas.drawCircle(nx, ny, nodeR * 1.15f, fillPaint)
                strokePaint.color = 0xFFFB7185.toInt()
                strokePaint.strokeWidth = UiTheme.dp(context, 2.5f).toFloat()
                canvas.drawCircle(nx, ny, nodeR * 0.92f, strokePaint)
                fillPaint.color = 0xFFE11D48.toInt()
                path.reset()
                for (i in 0 until 12) {
                    val ang = i * PI / 6.0 + timeSec * 1.5
                    val rr = if (i % 2 == 0) nodeR * 0.98f else nodeR * 0.52f
                    val px = nx + (cos(ang) * rr).toFloat()
                    val py = ny + (sin(ang) * rr).toFloat()
                    if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                path.close()
                canvas.drawPath(path, fillPaint)
                textPaint.textSize = UiTheme.dp(context, 11f).toFloat()
                textPaint.color = Color.WHITE
                canvas.drawText("!", nx, ny + UiTheme.dp(context, 4f), textPaint)
            } else {
                fillPaint.color = UiTheme.withAlpha(0xFF1F1612.toInt(), 55)
                canvas.drawOval(n.x - nodeR * 0.7f, n.y + nodeR * 0.65f, n.x + nodeR * 0.7f, n.y + nodeR * 0.98f, fillPaint)
                fillPaint.color = UiTheme.withAlpha(0xFFFFFDF7.toInt(), 165)
                canvas.drawCircle(nx, ny, nodeR * 1.05f, fillPaint)
                strokePaint.color = n.kind.colorArgb
                strokePaint.strokeWidth = UiTheme.dp(context, 3f).toFloat()
                arcRect.set(nx - nodeR * 1.15f, ny - nodeR * 1.15f, nx + nodeR * 1.15f, ny + nodeR * 1.15f)
                canvas.drawArc(arcRect, -90f, 360f * fracLeft, false, strokePaint)
                drawLootIllustration(canvas, n.kind, nx, ny, nodeR * 0.78f, timeSec)
            }
        }

        // Lead Cat
        if (!catInitPx) initCatPos()
        val hopOffset = if (pounceProgress < 1f) {
            sin(pounceProgress * PI).toFloat() * UiTheme.dp(context, 28f).toFloat()
        } else {
            sin(now / 260.0).toFloat().coerceAtLeast(0f) * UiTheme.dp(context, 3f).toFloat()
        }
        val r = UiTheme.dp(context, 21f).toFloat()
        if (isFever) {
            strokePaint.color = UiTheme.withAlpha(0xFFFBBF24.toInt(), 190)
            strokePaint.strokeWidth = UiTheme.dp(context, 2.5f).toFloat()
            canvas.drawCircle(catX, catY - hopOffset, r * 1.7f, strokePaint)
        }
        leadCat?.traits?.let { tr ->
            CatCanvasView.drawCat(
                canvas, tr, catX, catY - hopOffset, r,
                (now % 100_000L) / 1000f, showAura = isFever, showPurrParticles = isFever,
                fillPaint, strokePaint, path, arcRect, scratchRect,
                petBounce01 = if (pounceProgress < 1f) pounceProgress else 0f
            )
        }

        // Particles & Floating Popups
        for (p in particles) {
            fillPaint.color = UiTheme.withAlpha(p.color, (p.alpha.coerceIn(0f, 1f) * 255).toInt())
            canvas.drawCircle(p.x, p.y, p.size, fillPaint)
        }
        textPaint.textSize = UiTheme.dp(context, 13.5f).toFloat()
        for (pop in popups) {
            val age = (now - pop.bornMs) / 900f
            val alpha = ((1f - age).coerceIn(0f, 1f) * 255).toInt()
            textPaint.color = UiTheme.withAlpha(0xFF2B1D16.toInt(), alpha)
            val py = pop.y - age * UiTheme.dp(context, 34f)
            canvas.drawText(pop.text, pop.x + 1.5f, py + 1.5f, textPaint)
            textPaint.color = UiTheme.withAlpha(pop.color, alpha)
            canvas.drawText(pop.text, pop.x, py, textPaint)
        }

        // Top HUD pill
        val pad = UiTheme.dp(context, 10f).toFloat()
        val hudH = UiTheme.dp(context, 34f).toFloat()
        fillPaint.color = UiTheme.withAlpha(0xFF2B1E1A.toInt(), 215)
        hudRect.set(pad, pad, w - pad, pad + hudH)
        canvas.drawRoundRect(hudRect, hudH / 2f, hudH / 2f, fillPaint)

        if (isFever) {
            strokePaint.color = UiTheme.withAlpha(0xFFFBBF24.toInt(), 220)
            strokePaint.strokeWidth = UiTheme.dp(context, 3.5f).toFloat()
            canvas.drawRoundRect(0f, 0f, w, h, cr, cr, strokePaint)
        }

        val msLeft = if (active) (totalDurationMs - (now - startMs)).coerceAtLeast(0L) else totalDurationMs
        val secLeft = if (active) ((msLeft + 999L) / 1000L).toInt() else 18
        if (active) {
            val frac = (msLeft.toFloat() / totalDurationMs.toFloat()).coerceIn(0f, 1f)
            fillPaint.color = if (isFever) 0xFFFBBF24.toInt() else 0xFF4ADE80.toInt()
            canvas.drawRoundRect(pad + 12f, pad + hudH - 4f, pad + 12f + (w - 2f * pad - 24f) * frac, pad + hudH, 3f, 3f, fillPaint)
        }
        textPaint.textSize = UiTheme.dp(context, 11.5f).toFloat()
        textPaint.color = 0xFFFFF8F0.toInt()
        val statusText = if (active) {
            val streak = if (isFever) " • ★ FEVER ×$combo" else if (combo >= 2) " • ×$combo" else ""
            "${biome.displayName} • ${secLeft}s • $nodesHit finds$streak"
        } else {
            "${biome.displayName} • Dodge (!) Thorns • 5× = FEVER!"
        }
        canvas.drawText(statusText, w / 2f, pad + hudH * 0.62f, textPaint)
        canvas.restore()
    }

    private fun drawLootIllustration(canvas: Canvas, kind: LootKind, cx: Float, cy: Float, r: Float, timeSec: Float) {
        when (kind) {
            LootKind.CATNIP -> {
                fillPaint.color = 0xFF2FA35E.toInt()
                path.reset()
                path.moveTo(cx, cy + r * 0.65f)
                path.quadTo(cx - r * 0.9f, cy, cx - r * 0.15f, cy - r * 0.78f)
                path.quadTo(cx + r * 0.45f, cy - r * 0.1f, cx, cy + r * 0.65f)
                canvas.drawPath(path, fillPaint)
                fillPaint.color = 0xFF4ADE80.toInt()
                path.reset()
                path.moveTo(cx, cy + r * 0.65f)
                path.quadTo(cx + r * 0.15f, cy - r * 0.15f, cx + r * 0.75f, cy - r * 0.42f)
                path.quadTo(cx + r * 0.85f, cy + r * 0.35f, cx, cy + r * 0.65f)
                canvas.drawPath(path, fillPaint)
            }
            LootKind.BERRY -> {
                fillPaint.color = 0xFFE13D62.toInt()
                canvas.drawCircle(cx - r * 0.28f, cy + r * 0.12f, r * 0.40f, fillPaint)
                canvas.drawCircle(cx + r * 0.28f, cy + r * 0.12f, r * 0.40f, fillPaint)
                fillPaint.color = 0xFFFB5C7E.toInt()
                canvas.drawCircle(cx, cy - r * 0.22f, r * 0.44f, fillPaint)
            }
            LootKind.FIREFLY -> {
                val flap = sin(timeSec * 18f) * r * 0.25f
                fillPaint.color = UiTheme.withAlpha(0xFFFFFFFF.toInt(), 210)
                canvas.drawOval(cx - r * 0.85f, cy - r * 0.65f + flap, cx - r * 0.05f, cy + r * 0.05f, fillPaint)
                canvas.drawOval(cx + r * 0.05f, cy - r * 0.65f - flap, cx + r * 0.85f, cy + r * 0.05f, fillPaint)
                fillPaint.color = 0xFFF59E0B.toInt()
                canvas.drawCircle(cx, cy + r * 0.15f, r * 0.46f, fillPaint)
                fillPaint.color = 0xFFFEF08A.toInt()
                canvas.drawCircle(cx, cy + r * 0.15f, r * 0.26f, fillPaint)
            }
            LootKind.MYSTERY_PAW -> {
                fillPaint.color = 0xFF8B5CF6.toInt()
                canvas.drawOval(cx - r * 0.44f, cy - r * 0.05f, cx + r * 0.44f, cy + r * 0.58f, fillPaint)
                canvas.drawCircle(cx - r * 0.46f, cy - r * 0.28f, r * 0.19f, fillPaint)
                canvas.drawCircle(cx - r * 0.16f, cy - r * 0.52f, r * 0.19f, fillPaint)
                canvas.drawCircle(cx + r * 0.16f, cy - r * 0.52f, r * 0.19f, fillPaint)
                canvas.drawCircle(cx + r * 0.46f, cy - r * 0.28f, r * 0.19f, fillPaint)
                fillPaint.color = 0xFFFDE68A.toInt()
                canvas.drawCircle(cx, cy + r * 0.24f, r * 0.15f, fillPaint)
            }
        }
    }
}
