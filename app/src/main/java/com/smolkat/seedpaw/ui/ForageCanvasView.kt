package com.smolkat.seedpaw.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.view.MotionEvent
import android.view.View
import com.smolkat.seedpaw.core.CatEntity
import com.smolkat.seedpaw.core.ForageBiome
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/**
 * Interactive 60fps 2D foraging expedition canvas.
 * Tap loot nodes or anywhere on the terrain to leap your lead companion cat,
 * chaining timed catches for combo multipliers, Coins, Shards, Bait & Stray sightings.
 */
class ForageCanvasView(context: Context) : View(context) {

    enum class LootKind(val label: String, val coinMult: Float, val colorArgb: Int) {
        CATNIP("Catnip", 1.0f, 0xFF4ADE80.toInt()),
        BERRY("Wild Berry", 1.35f, 0xFFFB7185.toInt()),
        FIREFLY("Firefly", 1.6f, 0xFFFBBF24.toInt()),
        MYSTERY_PAW("Mystery Paw", 2.0f, 0xFFA78BFA.toInt())
    }

    private data class LootNode(
        var x: Float,
        var y: Float,
        val kind: LootKind,
        val bornMs: Long,
        val lifeMs: Long,
        var hit: Boolean = false
    )

    private data class Particle(
        var x: Float,
        var y: Float,
        var vx: Float,
        var vy: Float,
        val color: Int,
        var alpha: Float = 1f
    )

    private data class FloatPopup(
        var x: Float,
        var y: Float,
        val text: String,
        val color: Int,
        val bornMs: Long
    )

    var biome: ForageBiome = ForageBiome.SUNLIT_MEADOW
        set(value) {
            field = value
            cachedSky = null
            invalidate()
        }
    var leadCat: CatEntity? = null
    var onNodeHit: ((combo: Int) -> Unit)? = null
    var onExpeditionComplete: ((nodesHit: Int, maxCombo: Int) -> Unit)? = null

    private var active = false
    private var paused = false
    private var startMs = 0L
    private val durationMs = 18_000L
    private var lastSpawnMs = 0L
    private var lastFrameMs = 0L

    private var catX = 0.5f // normalized 0..1 while unmeasured, then px once measured
    private var catY = 0.72f
    private var catTargetX = 0.5f
    private var catTargetY = 0.72f
    private var catInitPx = false
    private var pounceProgress = 1f
    private var pounceStartX = 0f
    private var pounceStartY = 0f
    private var catFacingRight = true

    private var nodesHit = 0
    private var combo = 0
    private var maxCombo = 0
    private val nodes = mutableListOf<LootNode>()
    private val particles = mutableListOf<Particle>()
    private val popups = mutableListOf<FloatPopup>()
    private val rng = Random(System.currentTimeMillis())

    private var cachedSky: LinearGradient? = null
    private var cachedW = 0f
    private var cachedH = 0f

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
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
        paused = false
        startMs = System.currentTimeMillis()
        lastFrameMs = startMs
        lastSpawnMs = 0L
        nodesHit = 0
        combo = 0
        maxCombo = 0
        nodes.clear()
        particles.clear()
        popups.clear()
        catInitPx = false
        pounceProgress = 1f
        if (width > 0 && height > 0) {
            initCatPos()
            spawnLootNode(startMs)
            spawnLootNode(startMs)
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
            spawnLootNode(now)
            spawnLootNode(now)
            lastSpawnMs = now
        }

        // Check timer completion
        if (now - startMs >= durationMs) {
            finishExpedition()
            return
        }

        // Spawn periodic loot nodes (up to 4 simultaneous)
        val spawnInterval = when (biome) {
            ForageBiome.SUNLIT_MEADOW -> 1350L
            ForageBiome.MOSSY_HOLLOW -> 1200L
            ForageBiome.MOONLIT_WHARF -> 1080L
            ForageBiome.ASTRAL_CANOPY -> 960L
        }
        if (nodes.size < 4 && (now - lastSpawnMs >= spawnInterval || nodes.isEmpty())) {
            spawnLootNode(now)
            lastSpawnMs = now
        }

        // Prune expired nodes -> reset combo on expiry
        val it = nodes.iterator()
        while (it.hasNext()) {
            val n = it.next()
            if (n.hit) {
                it.remove()
            } else if (now - n.bornMs >= n.lifeMs) {
                combo = 0
                it.remove()
            }
        }

        // Animate cat pounce/dash
        if (pounceProgress < 1f) {
            pounceProgress = (pounceProgress + dt * 4.2f).coerceAtMost(1f)
            val ease = 1f - (1f - pounceProgress) * (1f - pounceProgress)
            catX = pounceStartX + (catTargetX - pounceStartX) * ease
            catY = pounceStartY + (catTargetY - pounceStartY) * ease
            // Collect any node brushed past mid-leap
            checkCollisionNear(catX, catY, UiTheme.dp(context, 42f).toFloat(), now)
        }

        // Update particles
        val pit = particles.iterator()
        while (pit.hasNext()) {
            val p = pit.next()
            p.x += p.vx * dt
            p.y += p.vy * dt
            p.vy += 240f * dt
            p.alpha -= dt * 2.1f
            if (p.alpha <= 0f) pit.remove()
        }

        // Remove aged popups
        val popIt = popups.iterator()
        while (popIt.hasNext()) {
            if (now - popIt.next().bornMs > 900L) popIt.remove()
        }
    }

    private fun finishExpedition() {
        active = false
        removeCallbacks(frameTick)
        val finalHits = nodesHit.coerceAtLeast(1)
        val finalCombo = maxCombo.coerceAtLeast(if (nodesHit > 0) 1 else 0)
        onExpeditionComplete?.invoke(finalHits, finalCombo)
        invalidate()
    }

    private fun spawnLootNode(now: Long) {
        if (width <= 0 || height <= 0) return
        val marginX = width * 0.14f
        val minY = height * 0.36f
        val maxY = height * 0.86f
        val x = marginX + rng.nextFloat() * (width - marginX * 2f)
        val y = minY + rng.nextFloat() * (maxY - minY)
        val roll = rng.nextInt(100)
        val kind = when {
            roll < 10 -> LootKind.MYSTERY_PAW
            roll < 32 -> LootKind.FIREFLY
            roll < 62 -> LootKind.BERRY
            else -> LootKind.CATNIP
        }
        val life = if (kind == LootKind.FIREFLY || kind == LootKind.MYSTERY_PAW) 2850L else 3600L
        nodes.add(LootNode(x = x, y = y, kind = kind, bornMs = now, lifeMs = life))
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!active) return super.onTouchEvent(event)
        if (event.action == MotionEvent.ACTION_DOWN) {
            if (!catInitPx) initCatPos()
            val tx = event.x.coerceIn(width * 0.08f, width * 0.92f)
            val ty = event.y.coerceIn(height * 0.34f, height * 0.90f)
            pounceStartX = catX
            pounceStartY = catY
            catTargetX = tx
            catTargetY = ty
            catFacingRight = tx >= catX
            pounceProgress = 0f

            val now = System.currentTimeMillis()
            // Generous tap radius immediately catches clicked node as well
            checkCollisionNear(tx, ty, UiTheme.dp(context, 46f).toFloat(), now)
            invalidate()
            return true
        }
        return super.onTouchEvent(event)
    }

    private fun checkCollisionNear(cx: Float, cy: Float, radius: Float, now: Long) {
        for (n in nodes) {
            if (n.hit) continue
            if (hypot(n.x - cx, n.y - cy) <= radius) {
                n.hit = true
                nodesHit++
                combo++
                if (combo > maxCombo) maxCombo = combo
                val estCoins = (biome.baseCoinsPerNode * n.kind.coinMult * (1f + combo * 0.08f)).toLong()
                popups.add(FloatPopup(n.x, n.y - 18f, "+${estCoins}c" + if (combo >= 2) " ×$combo" else "", n.kind.colorArgb, now))
                repeat(10) {
                    val ang = rng.nextDouble() * PI * 2.0
                    val spd = 70f + rng.nextFloat() * 140f
                    particles.add(
                        Particle(
                            x = n.x,
                            y = n.y,
                            vx = (cos(ang) * spd).toFloat(),
                            vy = (sin(ang) * spd - 45f).toFloat(),
                            color = n.kind.colorArgb
                        )
                    )
                }
                performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                onNodeHit?.invoke(combo)
            }
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val now = System.currentTimeMillis()

        // 1. Biome Sky Gradient
        if (cachedSky == null || cachedW != w || cachedH != h) {
            cachedSky = LinearGradient(0f, 0f, 0f, h * 0.55f, biome.skyTopArgb, biome.skyBottomArgb, Shader.TileMode.CLAMP)
            cachedW = w
            cachedH = h
        }
        fillPaint.shader = cachedSky
        canvas.drawRect(0f, 0f, w, h * 0.52f, fillPaint)
        fillPaint.shader = null

        // Subtle ambient stars / pollen dots in sky
        fillPaint.color = UiTheme.withAlpha(biome.accentArgb, 130)
        for (i in 0 until 12) {
            val sx = ((i * 89 + (now / 45L).toInt() * ((i % 3) + 1)) % 1000) / 1000f * w
            val sy = ((i * 53 + 19) % 42) / 100f * h
            canvas.drawCircle(sx, sy, if (i % 3 == 0) 3.2f else 2f, fillPaint)
        }

        // Distant hills
        fillPaint.color = UiTheme.withAlpha(biome.groundArgb, 190)
        path.reset()
        path.moveTo(0f, h * 0.44f)
        path.quadTo(w * 0.25f, h * 0.31f, w * 0.55f, h * 0.40f)
        path.quadTo(w * 0.80f, h * 0.47f, w, h * 0.35f)
        path.lineTo(w, h)
        path.lineTo(0f, h)
        path.close()
        canvas.drawPath(path, fillPaint)

        // Foreground forage floor
        fillPaint.color = biome.groundArgb
        canvas.drawRect(0f, h * 0.43f, w, h, fillPaint)

        // 2. Active Loot Nodes
        val nodeR = UiTheme.dp(context, 18f).toFloat()
        for (n in nodes) {
            if (n.hit) continue
            val fracLeft = (1f - (now - n.bornMs).toFloat() / n.lifeMs.toFloat()).coerceIn(0f, 1f)
            val pulse = 1f + 0.08f * sin(now / 120.0).toFloat()

            // Outer glowing aura
            fillPaint.color = UiTheme.withAlpha(n.kind.colorArgb, 55)
            canvas.drawCircle(n.x, n.y, nodeR * 1.45f * pulse, fillPaint)

            // Shrinking countdown ring
            strokePaint.color = n.kind.colorArgb
            strokePaint.strokeWidth = UiTheme.dp(context, 3f).toFloat()
            arcRect.set(n.x - nodeR * 1.2f, n.y - nodeR * 1.2f, n.x + nodeR * 1.2f, n.y + nodeR * 1.2f)
            canvas.drawArc(arcRect, -90f, 360f * fracLeft, false, strokePaint)

            // Core orb / symbol
            fillPaint.color = n.kind.colorArgb
            canvas.drawCircle(n.x, n.y, nodeR * 0.72f * pulse, fillPaint)
            fillPaint.color = Color.WHITE
            canvas.drawCircle(n.x - nodeR * 0.2f, n.y - nodeR * 0.2f, nodeR * 0.2f, fillPaint)
        }

        // 3. Lead Cat (leaping arc when pouncing!)
        if (!catInitPx) initCatPos()
        val hopOffset = if (pounceProgress < 1f) {
            sin(pounceProgress * PI).toFloat() * UiTheme.dp(context, 28f).toFloat()
        } else {
            sin(now / 260.0).toFloat().coerceAtLeast(0f) * UiTheme.dp(context, 3f).toFloat()
        }
        drawMiniForagerCat(canvas, catX, catY - hopOffset, hopOffset)

        // 4. Burst Particles & Floating Loot Text
        for (p in particles) {
            fillPaint.color = UiTheme.withAlpha(p.color, (p.alpha.coerceIn(0f, 1f) * 255).toInt())
            canvas.drawCircle(p.x, p.y, UiTheme.dp(context, 3.5f).toFloat(), fillPaint)
        }
        textPaint.textSize = UiTheme.dp(context, 14f).toFloat()
        for (pop in popups) {
            val age = (now - pop.bornMs) / 900f
            val alpha = ((1f - age).coerceIn(0f, 1f) * 255).toInt()
            textPaint.color = UiTheme.withAlpha(pop.color, alpha)
            canvas.drawText(pop.text, pop.x, pop.y - age * UiTheme.dp(context, 36f), textPaint)
        }

        // 5. Top HUD Bar (Time Remaining, Catches, Combo)
        val pad = UiTheme.dp(context, 10f).toFloat()
        val hudH = UiTheme.dp(context, 32f).toFloat()
        fillPaint.color = UiTheme.withAlpha(0xFF090D16.toInt(), 185)
        hudRect.set(pad, pad, w - pad, pad + hudH)
        canvas.drawRoundRect(hudRect, hudH / 2f, hudH / 2f, fillPaint)

        val secLeft = if (active) (((durationMs - (now - startMs)).coerceAtLeast(0L) + 999L) / 1000L).toInt() else 18
        textPaint.textSize = UiTheme.dp(context, 12.5f).toFloat()
        textPaint.color = Color.WHITE
        val statusText = if (active) {
            "${biome.displayName}  •  ${secLeft}s  •  $nodesHit caught" + if (combo >= 2) "  •  ×$combo!" else ""
        } else {
            "${biome.displayName}  •  Tap Start Expedition below!"
        }
        canvas.drawText(statusText, w / 2f, pad + hudH * 0.65f, textPaint)
    }

    private fun drawMiniForagerCat(canvas: Canvas, cx: Float, cy: Float, hopOffset: Float) {
        val r = UiTheme.dp(context, 21f).toFloat()
        val shadowScale = (1f - hopOffset / 90f).coerceIn(0.45f, 1f)
        fillPaint.shader = null
        fillPaint.color = UiTheme.withAlpha(Color.BLACK, 75)
        canvas.drawOval(cx - r * shadowScale, cy + hopOffset + r * 0.55f, cx + r * shadowScale, cy + hopOffset + r * 0.98f, fillPaint)

        val traits = leadCat?.traits
        if (traits != null) {
            val bounce01 = if (pounceProgress < 1f) pounceProgress else 0f
            CatCanvasView.drawCat(
                canvas = canvas,
                t = traits,
                cx = cx,
                cy = cy,
                radius = r,
                timeSec = (System.currentTimeMillis() % 100_000L) / 1000f,
                showAura = false,
                showPurrParticles = false,
                paint = fillPaint,
                strokePaint = strokePaint,
                path = path,
                rect = arcRect,
                scratchRect = scratchRect,
                petBounce01 = bounce01
            )
            return
        }

        // Fallback orange tabby silhouette if no active cat is in sanctuary
        fillPaint.color = 0xFFF59E0B.toInt()
        canvas.drawOval(cx - r * 0.85f, cy - r * 0.2f, cx + r * 0.85f, cy + r * 0.85f, fillPaint)
        canvas.drawCircle(cx, cy - r * 0.42f, r * 0.72f, fillPaint)
        fillPaint.color = 0xFF10B981.toInt()
        canvas.drawCircle(cx - r * 0.24f, cy - r * 0.48f, r * 0.13f, fillPaint)
        canvas.drawCircle(cx + r * 0.24f, cy - r * 0.48f, r * 0.13f, fillPaint)
    }
}
