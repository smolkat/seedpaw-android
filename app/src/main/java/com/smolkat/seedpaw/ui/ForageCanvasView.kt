package com.smolkat.seedpaw.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Rect
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import com.smolkat.seedpaw.R
import com.smolkat.seedpaw.core.CatEntity
import com.smolkat.seedpaw.core.ForageBiome
import com.smolkat.seedpaw.core.GuardianBoss
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/**
 * Interactive 60fps 2D foraging expedition + Mild Guardian Boss encounter stage.
 * Phase 1 (0..13s): Pounce wild Catnip, Berry, Firefly, and Mystery Charm finds with combo Fever.
 * Phase 2 (13..22s): Soothe the Biome's Guardian Boss with rapid paw-swipes & glowing crit spots!
 */
class ForageCanvasView(context: Context) : View(context) {

    enum class LootKind(val label: String, val coinMult: Float, val colorArgb: Int) {
        CATNIP("Catnip", 1.0f, 0xFF34A867.toInt()),
        BERRY("Wild Berry", 1.35f, 0xFFE6536E.toInt()),
        FIREFLY("Firefly", 1.6f, 0xFFF59E0B.toInt()),
        MYSTERY_PAW("Mystery Charm", 2.0f, 0xFF9366F5.toInt())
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
        var alpha: Float = 1f,
        var size: Float = 4f
    )

    private data class TrailDot(val x: Float, val y: Float, val bornMs: Long)

    private data class FloatPopup(
        var x: Float,
        var y: Float,
        val text: String,
        val color: Int,
        val bornMs: Long
    )

    var biome: ForageBiome = ForageBiome.SUNLIT_MEADOW
        set(value) {
            if (field != value) {
                field = value
                cachedBiome = null
                cachedBossBmp = null
                cachedBoss = null
                invalidate()
            }
        }
    var leadCat: CatEntity? = null
    var bootsRank: Int = 0
    var onNodeHit: ((combo: Int) -> Unit)? = null
    var onBossHit: ((calmed: Boolean) -> Unit)? = null
    var onExpeditionComplete: ((nodesHit: Int, maxCombo: Int, bossDmgPct: Int, bossCalmed: Boolean) -> Unit)? = null

    private var active = false
    private var startMs = 0L
    private val gatherDurationMs = 12_500L
    private val totalDurationMs = 22_000L
    private var victoryHoldUntilMs = 0L
    private var lastSpawnMs = 0L
    private var lastFrameMs = 0L
    private var lastTrailMs = 0L

    private var catX = 0.5f
    private var catY = 0.72f
    private var catTargetX = 0.5f
    private var catTargetY = 0.72f
    private var catInitPx = false
    private var pounceProgress = 1f
    private var pounceStartX = 0f
    private var pounceStartY = 0f

    // Boss state
    private var bossPhase = false
    private var bossMaxHp = 8
    private var bossHp = 8
    private var bossX = 0f
    private var bossY = 0f
    private var bossHitFlashMs = 0L
    private var shakeUntilMs = 0L
    private var bossCalmed = false
    private var critAngle = 0f

    private var nodesHit = 0
    private var combo = 0
    private var maxCombo = 0
    private val nodes = mutableListOf<LootNode>()
    private val particles = mutableListOf<Particle>()
    private val trails = mutableListOf<TrailDot>()
    private val popups = mutableListOf<FloatPopup>()
    private val rng = Random(System.currentTimeMillis())

    private var cachedBiomeBmp: Bitmap? = null
    private var cachedBiome: ForageBiome? = null
    private var cachedBossBmp: Bitmap? = null
    private var cachedBoss: GuardianBoss? = null
    private val bmpSrcRect = Rect()
    private val bmpDstRect = RectF()
    private val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val bossFlashFilter = PorterDuffColorFilter(0x88FFF5E4.toInt(), PorterDuff.Mode.SRC_ATOP)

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
        victoryHoldUntilMs = 0L
        nodesHit = 0
        combo = 0
        maxCombo = 0
        bossPhase = false
        val gBoss = GuardianBoss.forBiome(biome)
        bossMaxHp = gBoss.maxHp
        bossHp = gBoss.maxHp
        bossCalmed = false
        bossHitFlashMs = 0L
        shakeUntilMs = 0L
        nodes.clear()
        particles.clear()
        trails.clear()
        popups.clear()
        catInitPx = false
        pounceProgress = 1f
        if (width > 0 && height > 0) {
            initCatPos()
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
        catY = height * 0.74f
        catTargetX = catX
        catTargetY = catY
        pounceStartX = catX
        pounceStartY = catY
        catInitPx = true
        bossX = width * 0.5f
        bossY = height * 0.44f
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

        if (victoryHoldUntilMs > 0L) {
            updateParticlesAndPopups(dt, now)
            if (now >= victoryHoldUntilMs) finishExpedition()
            return
        }

        val elapsed = now - startMs
        if (elapsed >= totalDurationMs) {
            finishExpedition()
            return
        }

        if (!bossPhase && elapsed >= gatherDurationMs) {
            bossPhase = true
            nodes.clear()
            val gBoss = GuardianBoss.forBiome(biome)
            bossMaxHp = gBoss.maxHp
            bossHp = gBoss.maxHp
            popups.add(FloatPopup(width * 0.5f, height * 0.30f, "${gBoss.bossName} Appeared!", gBoss.accentArgb, now))
            repeat(18) {
                val ang = rng.nextDouble() * PI * 2.0
                val spd = 90f + rng.nextFloat() * 140f
                particles.add(Particle(width * 0.5f, height * 0.44f, (cos(ang) * spd).toFloat(), (sin(ang) * spd).toFloat(), gBoss.accentArgb, size = UiTheme.dp(context, 4.5f).toFloat()))
            }
            shakeUntilMs = now + 260L
            onBossHit?.invoke(false)
        }

        if (!bossPhase) {
            val feverBoost = if (combo >= 4) 180L else 0L
            val spawnInterval = (when (biome) {
                ForageBiome.SUNLIT_MEADOW -> 1250L
                ForageBiome.MOSSY_HOLLOW -> 1120L
                ForageBiome.MOONLIT_WHARF -> 1000L
                ForageBiome.ASTRAL_CANOPY -> 880L
            } - feverBoost).coerceAtLeast(640L)

            if (nodes.size < (if (combo >= 4) 5 else 4) && (now - lastSpawnMs >= spawnInterval || nodes.isEmpty())) {
                spawnLootNode(now)
                lastSpawnMs = now
            }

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
        } else {
            critAngle = (critAngle + dt * 2.1f) % (PI * 2f).toFloat()
            val t = elapsed / 1000f
            bossX = width * 0.5f + sin(t * 1.4f) * (width * 0.14f)
            bossY = height * 0.45f + cos(t * 2.3f) * UiTheme.dp(context, 9f)
        }

        if (pounceProgress < 1f) {
            pounceProgress = (pounceProgress + dt * 4.8f).coerceAtMost(1f)
            val ease = 1f - (1f - pounceProgress) * (1f - pounceProgress)
            catX = pounceStartX + (catTargetX - pounceStartX) * ease
            catY = pounceStartY + (catTargetY - pounceStartY) * ease
            if (now - lastTrailMs >= 36L) {
                lastTrailMs = now
                trails.add(TrailDot(catX, catY, now))
            }
            if (pounceProgress >= 1f) {
                repeat(4) {
                    particles.add(
                        Particle(
                            x = catX + (rng.nextFloat() - 0.5f) * 24f,
                            y = catY + UiTheme.dp(context, 12f),
                            vx = (rng.nextFloat() - 0.5f) * 55f,
                            vy = -24f - rng.nextFloat() * 32f,
                            color = 0xFFFAF3E0.toInt(),
                            alpha = 0.72f,
                            size = UiTheme.dp(context, 4f).toFloat()
                        )
                    )
                }
            }
            if (!bossPhase) {
                checkCollisionNear(catX, catY, UiTheme.dp(context, 46f).toFloat() + bootsRank * 4f, now)
            }
        }

        updateParticlesAndPopups(dt, now)
    }

    private fun updateParticlesAndPopups(dt: Float, now: Long) {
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
            if (now - popIt.next().bornMs > 950L) popIt.remove()
        }
    }

    private fun finishExpedition() {
        active = false
        removeCallbacks(frameTick)
        val finalHits = nodesHit.coerceAtLeast(1)
        val finalCombo = maxCombo.coerceAtLeast(if (nodesHit > 0) 1 else 0)
        val dmgPct = if (bossMaxHp > 0) (((bossMaxHp - bossHp).coerceIn(0, bossMaxHp) * 100) / bossMaxHp) else 0
        onExpeditionComplete?.invoke(finalHits, finalCombo, dmgPct, bossCalmed)
        invalidate()
    }

    private fun spawnLootNode(now: Long) {
        if (width <= 0 || height <= 0) return
        val marginX = width * 0.14f
        val minY = height * 0.48f
        val maxY = height * 0.87f
        val x = marginX + rng.nextFloat() * (width - marginX * 2f)
        val y = minY + rng.nextFloat() * (maxY - minY)
        val roll = rng.nextInt(100)
        val kind = when {
            roll < 11 -> LootKind.MYSTERY_PAW
            roll < 35 -> LootKind.FIREFLY
            roll < 65 -> LootKind.BERRY
            else -> LootKind.CATNIP
        }
        val life = if (kind == LootKind.FIREFLY || kind == LootKind.MYSTERY_PAW) 2950L else 3650L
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
            pounceProgress = 0f

            val now = System.currentTimeMillis()
            if (bossPhase && !bossCalmed) {
                strikeBossCheck(tx, ty, now)
            } else if (!bossPhase) {
                checkCollisionNear(tx, ty, UiTheme.dp(context, 48f).toFloat() + bootsRank * 4f, now)
            }
            invalidate()
            return true
        }
        return super.onTouchEvent(event)
    }

    private fun strikeBossCheck(tx: Float, ty: Float, now: Long) {
        val hitRadius = UiTheme.dp(context, 78f).toFloat() + bootsRank * 6f
        val orbitR = UiTheme.dp(context, 62f).toFloat()
        val critX = bossX + cos(critAngle) * orbitR
        val critY = bossY + sin(critAngle) * orbitR * 0.65f
        val isCrit = hypot(tx - critX, ty - critY) <= UiTheme.dp(context, 34f).toFloat()

        if (isCrit || hypot(tx - bossX, ty - bossY) <= hitRadius) {
            val baseDmg = 1 + (bootsRank / 2)
            val dmg = if (isCrit) baseDmg * 2 else baseDmg
            bossHp = (bossHp - dmg).coerceAtLeast(0)
            bossHitFlashMs = now + 130L
            shakeUntilMs = now + 150L
            nodesHit += if (isCrit) 2 else 1
            combo++
            if (combo > maxCombo) maxCombo = combo

            val gBoss = GuardianBoss.forBiome(biome)
            val label = if (isCrit) "★ CRIT PET ×$dmg!" else "PAW SWIPE -$dmg"
            popups.add(FloatPopup(tx, bossY - UiTheme.dp(context, 38f), label, if (isCrit) 0xFFFBBF24.toInt() else gBoss.accentArgb, now))
            repeat(if (isCrit) 18 else 11) {
                val ang = rng.nextDouble() * PI * 2.0
                val spd = 85f + rng.nextFloat() * 160f
                particles.add(
                    Particle(
                        bossX, bossY,
                        (cos(ang) * spd).toFloat(),
                        (sin(ang) * spd - 45f).toFloat(),
                        if (it % 2 == 0) 0xFFFBBF24.toInt() else gBoss.accentArgb,
                        size = UiTheme.dp(context, 4.2f).toFloat()
                    )
                )
            }
            performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
            if (bossHp <= 0 && !bossCalmed) {
                bossCalmed = true
                victoryHoldUntilMs = now + 1_100L
                shakeUntilMs = now + 260L
                popups.add(FloatPopup(bossX, bossY - UiTheme.dp(context, 52f), "GUARDIAN SOOTHED! ★ TROVE!", 0xFF34D399.toInt(), now))
                repeat(34) {
                    val ang = rng.nextDouble() * PI * 2.0
                    val spd = 110f + rng.nextFloat() * 220f
                    particles.add(Particle(bossX, bossY, (cos(ang) * spd).toFloat(), (sin(ang) * spd - 65f).toFloat(), if (it % 2 == 0) 0xFFF472B6.toInt() else 0xFFFBBF24.toInt(), size = UiTheme.dp(context, 5f).toFloat()))
                }
                onBossHit?.invoke(true)
            } else {
                onBossHit?.invoke(false)
            }
        }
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
                val label = if (combo >= 4) "+${estCoins}c FEVER ×$combo!" else if (combo >= 2) "+${estCoins}c ×$combo" else "+${estCoins}c"
                popups.add(FloatPopup(n.x, n.y - 20f, label, n.kind.colorArgb, now))
                repeat(12) {
                    val ang = rng.nextDouble() * PI * 2.0
                    val spd = 75f + rng.nextFloat() * 145f
                    particles.add(Particle(n.x, n.y, (cos(ang) * spd).toFloat(), (sin(ang) * spd - 48f).toFloat(), n.kind.colorArgb, size = UiTheme.dp(context, 3.6f).toFloat()))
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

    private fun ensureBossBitmap(): Bitmap? {
        val gBoss = GuardianBoss.forBiome(biome)
        if (cachedBoss == gBoss && cachedBossBmp != null) return cachedBossBmp
        val resId = when (gBoss) {
            GuardianBoss.BRAMBLE_BADGER -> R.drawable.boss_badger
            GuardianBoss.TRUFFLE_TOAD_KING -> R.drawable.boss_toad
            GuardianBoss.LANTERN_CRAB_BARON -> R.drawable.boss_crab
            GuardianBoss.STARDUST_MOTH -> R.drawable.boss_moth
        }
        cachedBossBmp = runCatching { BitmapFactory.decodeResource(resources, resId) }.getOrNull()
        cachedBoss = gBoss
        return cachedBossBmp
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

        // Screen shake during Boss impacts
        if (active && now < shakeUntilMs) {
            val mag = UiTheme.dp(context, 5f).toFloat()
            canvas.translate((rng.nextFloat() - 0.5f) * mag, (rng.nextFloat() - 0.5f) * mag)
        }

        // 1. Hand-Painted Watercolor Biome Backdrop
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
            bmpPaint.colorFilter = null
            canvas.drawBitmap(bmp, bmpSrcRect, bmpDstRect, bmpPaint)
        } else {
            fillPaint.color = biome.groundArgb
            canvas.drawRect(0f, 0f, w, h, fillPaint)
        }

        // Gentle atmospheric motes
        fillPaint.color = UiTheme.withAlpha(0xFFFFF8E1.toInt(), 130)
        for (i in 0 until 8) {
            val mx = w * ((i * 0.13f + timeSec * 0.015f) % 1f)
            val my = h * (0.18f + (i % 4) * 0.14f) + sin(timeSec * 1.4f + i) * 8f
            canvas.drawCircle(mx, my, 2.5f + (i % 2), fillPaint)
        }

        for (td in trails) {
            val age = (now - td.bornMs) / 420f
            val alpha = ((1f - age).coerceIn(0f, 1f) * 140).toInt()
            fillPaint.color = UiTheme.withAlpha(0xFFFFFFFF.toInt(), alpha)
            canvas.drawCircle(td.x, td.y + UiTheme.dp(context, 10f), UiTheme.dp(context, 3f) * (1f - age * 0.5f), fillPaint)
        }

        // 2. Phase 1 Loot Nodes OR Phase 2 Guardian Boss Sprite!
        if (!active || !bossPhase) {
            val nodeR = UiTheme.dp(context, 18f).toFloat()
            for (n in nodes) {
                if (n.hit) continue
                val fracLeft = (1f - (now - n.bornMs).toFloat() / n.lifeMs.toFloat()).coerceIn(0f, 1f)
                val bob = sin(timeSec * 4.5f + n.x * 0.05f) * UiTheme.dp(context, 3f)
                val nx = n.x
                val ny = n.y + bob
                fillPaint.color = UiTheme.withAlpha(0xFF1F1612.toInt(), 55)
                canvas.drawOval(n.x - nodeR * 0.7f, n.y + nodeR * 0.65f, n.x + nodeR * 0.7f, n.y + nodeR * 0.98f, fillPaint)
                fillPaint.color = UiTheme.withAlpha(0xFFFFFDF7.toInt(), 155)
                canvas.drawCircle(nx, ny, nodeR * 1.05f, fillPaint)
                strokePaint.color = n.kind.colorArgb
                strokePaint.strokeWidth = UiTheme.dp(context, 3f).toFloat()
                arcRect.set(nx - nodeR * 1.15f, ny - nodeR * 1.15f, nx + nodeR * 1.15f, ny + nodeR * 1.15f)
                canvas.drawArc(arcRect, -90f, 360f * fracLeft, false, strokePaint)
                drawLootIllustration(canvas, n.kind, nx, ny, nodeR * 0.78f, timeSec)
            }
        } else {
            drawGuardianBoss(canvas, w, now, timeSec)
        }

        // 3. Lead Cat
        if (!catInitPx) initCatPos()
        val hopOffset = if (pounceProgress < 1f) {
            sin(pounceProgress * PI).toFloat() * UiTheme.dp(context, 30f).toFloat()
        } else {
            sin(now / 260.0).toFloat().coerceAtLeast(0f) * UiTheme.dp(context, 3f).toFloat()
        }
        drawForagerCat(canvas, catX, catY - hopOffset, hopOffset)

        // 4. Particles & Floating Popups
        for (p in particles) {
            fillPaint.color = UiTheme.withAlpha(p.color, (p.alpha.coerceIn(0f, 1f) * 255).toInt())
            canvas.drawCircle(p.x, p.y, p.size, fillPaint)
        }
        textPaint.textSize = UiTheme.dp(context, 14f).toFloat()
        for (pop in popups) {
            val age = (now - pop.bornMs) / 950f
            val alpha = ((1f - age).coerceIn(0f, 1f) * 255).toInt()
            textPaint.color = UiTheme.withAlpha(0xFF2B1D16.toInt(), alpha)
            val py = pop.y - age * UiTheme.dp(context, 36f)
            canvas.drawText(pop.text, pop.x + 1.5f, py + 1.5f, textPaint)
            textPaint.color = UiTheme.withAlpha(pop.color, alpha)
            canvas.drawText(pop.text, pop.x, py, textPaint)
        }

        // 5. Cozy Top HUD Pill + Boss/Expedition Timer
        val pad = UiTheme.dp(context, 10f).toFloat()
        val hudH = UiTheme.dp(context, 34f).toFloat()
        fillPaint.color = UiTheme.withAlpha(0xFF2B1E1A.toInt(), 210)
        hudRect.set(pad, pad, w - pad, pad + hudH)
        canvas.drawRoundRect(hudRect, hudH / 2f, hudH / 2f, fillPaint)

        if (active && combo >= 4) {
            strokePaint.color = UiTheme.withAlpha(0xFFFBBF24.toInt(), 200)
            strokePaint.strokeWidth = UiTheme.dp(context, 3f).toFloat()
            canvas.drawRoundRect(0f, 0f, w, h, cr, cr, strokePaint)
        }

        val msLeft = if (active) (totalDurationMs - (now - startMs)).coerceAtLeast(0L) else totalDurationMs
        val secLeft = if (active) ((msLeft + 999L) / 1000L).toInt() else 22
        if (active) {
            val timerFrac = (msLeft.toFloat() / totalDurationMs.toFloat()).coerceIn(0f, 1f)
            fillPaint.color = if (bossPhase) 0xFFF472B6.toInt() else if (combo >= 4) 0xFFFBBF24.toInt() else 0xFF4ADE80.toInt()
            canvas.drawRoundRect(pad + 12f, pad + hudH - 4f, pad + 12f + (w - 2f * pad - 24f) * timerFrac, pad + hudH, 3f, 3f, fillPaint)
        }

        textPaint.textSize = UiTheme.dp(context, 12f).toFloat()
        textPaint.color = 0xFFFFF8F0.toInt()
        val gBoss = GuardianBoss.forBiome(biome)
        val statusText = if (active) {
            if (bossPhase) {
                if (bossCalmed) "${gBoss.bossName} Soothed! Trove Ready!" else "GUARDIAN • ${gBoss.bossName} (${bossHp}/${bossMaxHp} ♥) • ${secLeft}s"
            } else {
                val streakPart = if (combo >= 4) " • FEVER ×$combo" else if (combo >= 2) " • ×$combo" else ""
                "${biome.displayName} • ${secLeft}s • $nodesHit finds$streakPart"
            }
        } else {
            "${biome.displayName} • Guardian: ${gBoss.bossName} — Tap Start!"
        }
        canvas.drawText(statusText, w / 2f, pad + hudH * 0.62f, textPaint)

        canvas.restore()
    }

    private fun drawGuardianBoss(canvas: Canvas, w: Float, now: Long, timeSec: Float) {
        val gBoss = GuardianBoss.forBiome(biome)
        val dp = resources.displayMetrics.density
        val bossSize = if (now < bossHitFlashMs) 108f * dp else 120f * dp
        val squashX = if (now < bossHitFlashMs) 1.14f else 1f
        val squashY = if (now < bossHitFlashMs) 0.86f else 1f

        // Ground shadow
        fillPaint.color = UiTheme.withAlpha(0xFF1F1612.toInt(), 75)
        canvas.drawOval(bossX - 42f * dp, bossY + 38f * dp, bossX + 42f * dp, bossY + 56f * dp, fillPaint)

        // Aura ring
        fillPaint.color = UiTheme.withAlpha(gBoss.accentArgb, if (bossCalmed) 125 else 75)
        canvas.drawCircle(bossX, bossY, 54f * dp, fillPaint)

        val bossBmp = ensureBossBitmap()
        if (bossBmp != null) {
            val halfW = (bossSize * 0.5f) * squashX
            val halfH = (bossSize * 0.5f) * squashY
            bmpSrcRect.set(0, 0, bossBmp.width, bossBmp.height)
            bmpDstRect.set(bossX - halfW, bossY - halfH, bossX + halfW, bossY + halfH)
            bmpPaint.colorFilter = if (now < bossHitFlashMs) bossFlashFilter else null
            bmpPaint.alpha = if (bossCalmed) 180 else 255
            canvas.drawBitmap(bossBmp, bmpSrcRect, bmpDstRect, bmpPaint)
            bmpPaint.colorFilter = null
            bmpPaint.alpha = 255
        } else {
            fillPaint.color = gBoss.accentArgb
            canvas.drawCircle(bossX, bossY, 46f * dp, fillPaint)
        }

        // Boss Cozy Calm Bar right above sprite
        val barW = 132f * dp
        val barH = 10f * dp
        val bx = (w - barW) * 0.5f
        val by = bossY - 68f * dp
        fillPaint.color = 0xAA2B1E1A.toInt()
        canvas.drawRoundRect(bx, by, bx + barW, by + barH, 5f * dp, 5f * dp, fillPaint)
        val frac = (bossHp.toFloat() / bossMaxHp.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
        fillPaint.color = if (bossCalmed) 0xFF34D399.toInt() else gBoss.accentArgb
        if (frac > 0f) {
            canvas.drawRoundRect(bx + 2f, by + 2f, bx + 2f + (barW - 4f) * frac, by + barH - 2f, 4f * dp, 4f * dp, fillPaint)
        }

        // Orbiting Golden Crit Weak-Spot Star (tap for 2x Paw Swipe!)
        if (!bossCalmed) {
            val orbitR = 62f * dp
            val critX = bossX + cos(critAngle) * orbitR
            val critY = bossY + sin(critAngle) * orbitR * 0.65f
            val pulse = 14f * dp + sin(timeSec * 8f) * 2.5f * dp
            fillPaint.color = 0xAAFFFBEB.toInt()
            canvas.drawCircle(critX, critY, pulse, fillPaint)
            strokePaint.color = 0xFFFBBF24.toInt()
            strokePaint.strokeWidth = 2.5f * dp
            canvas.drawCircle(critX, critY, pulse, strokePaint)
            textPaint.textSize = 11f * dp
            textPaint.color = 0xFFD97706.toInt()
            canvas.drawText("★", critX, critY + 4f * dp, textPaint)
        }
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

                strokePaint.color = 0xFFE6FFEF.toInt()
                strokePaint.strokeWidth = (r * 0.13f).coerceAtLeast(1.5f)
                canvas.drawLine(cx, cy + r * 0.55f, cx - r * 0.08f, cy - r * 0.45f, strokePaint)
            }
            LootKind.BERRY -> {
                fillPaint.color = 0xFFE13D62.toInt()
                canvas.drawCircle(cx - r * 0.28f, cy + r * 0.12f, r * 0.40f, fillPaint)
                canvas.drawCircle(cx + r * 0.28f, cy + r * 0.12f, r * 0.40f, fillPaint)
                fillPaint.color = 0xFFFB5C7E.toInt()
                canvas.drawCircle(cx, cy - r * 0.22f, r * 0.44f, fillPaint)
                fillPaint.color = Color.WHITE
                canvas.drawCircle(cx - r * 0.14f, cy - r * 0.36f, r * 0.13f, fillPaint)
                fillPaint.color = 0xFF34A867.toInt()
                path.reset()
                path.moveTo(cx, cy - r * 0.58f)
                path.quadTo(cx + r * 0.42f, cy - r * 0.88f, cx + r * 0.56f, cy - r * 0.52f)
                path.close()
                canvas.drawPath(path, fillPaint)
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

    private fun drawForagerCat(canvas: Canvas, cx: Float, cy: Float, hopOffset: Float) {
        val r = UiTheme.dp(context, 22f).toFloat()
        val shadowScale = (1f - hopOffset / 95f).coerceIn(0.45f, 1f)
        fillPaint.shader = null
        fillPaint.color = UiTheme.withAlpha(0xFF2B1D16.toInt(), 85)
        canvas.drawOval(cx - r * shadowScale, cy + hopOffset + r * 0.52f, cx + r * shadowScale, cy + hopOffset + r * 0.94f, fillPaint)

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

        fillPaint.color = 0xFFF59E0B.toInt()
        canvas.drawOval(cx - r * 0.85f, cy - r * 0.2f, cx + r * 0.85f, cy + r * 0.85f, fillPaint)
        canvas.drawCircle(cx, cy - r * 0.42f, r * 0.72f, fillPaint)
        fillPaint.color = 0xFF10B981.toInt()
        canvas.drawCircle(cx - r * 0.24f, cy - r * 0.48f, r * 0.13f, fillPaint)
        canvas.drawCircle(cx + r * 0.24f, cy - r * 0.48f, r * 0.13f, fillPaint)
    }
}
