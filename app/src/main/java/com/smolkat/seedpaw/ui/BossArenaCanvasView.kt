package com.smolkat.seedpaw.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Rect
import android.graphics.RectF
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import com.smolkat.seedpaw.R
import com.smolkat.seedpaw.core.BossCombatMath
import com.smolkat.seedpaw.core.BossCombatProfile
import com.smolkat.seedpaw.core.BossDifficulty
import com.smolkat.seedpaw.core.CatEntity
import com.smolkat.seedpaw.core.ForageBiome
import com.smolkat.seedpaw.core.GuardianBoss
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/**
 * Real-time Tactical Guardian Boss Arena!
 * - Tap the Boss or glowing Weak-Point Star (guaranteed CRIT + Armor Break).
 * - Tap PARRY during the crimson ring telegraph to negate 100% damage & STAGGER the boss (2x DMG)!
 * - Fire STARLIGHT BURST when Special Charge hits 100% for massive elemental damage + heal!
 */
class BossArenaCanvasView(context: Context) : View(context) {

    private data class Particle(var x: Float, var y: Float, var vx: Float, var vy: Float, val color: Int, var alpha: Float, val size: Float)
    private data class FloatPopup(var x: Float, var y: Float, val text: String, val color: Int, val bornMs: Long, val big: Boolean = false)

    var boss: GuardianBoss = GuardianBoss.BRAMBLE_BADGER
        set(value) {
            if (field != value) {
                field = value
                cachedBossBmp = null
                cachedBiomeBmp = null
                invalidate()
            }
        }
    var difficulty: BossDifficulty = BossDifficulty.NORMAL
    var leadCat: CatEntity? = null
    var profile: BossCombatProfile? = null

    var onHitFeedback: ((crit: Boolean, stagger: Boolean) -> Unit)? = null
    var onSpecialReady: ((ready: Boolean) -> Unit)? = null
    var onBattleFinished: ((victory: Boolean, durationMs: Long, parries: Int, crits: Int, maxCombo: Int) -> Unit)? = null

    private var active = false
    private var startMs = 0L
    private var lastFrameMs = 0L
    private var endHoldUntilMs = 0L
    private var wonBattle = false

    private var bossHp = 100
    private var bossMaxHp = 100
    private var playerHp = 100
    private var playerMaxHp = 100
    private var staggerMeter = 0 // 0..100 -> stagger!
    private var staggeredUntilMs = 0L
    private var specialCharge = 0 // 0..100

    private var nextAttackAtMs = 0L
    private var telegraphStartMs = 0L
    private var telegraphActive = false
    private var guardWindowUntilMs = 0L
    private var guarding = false

    private var hitFlashUntilMs = 0L
    private var playerFlashUntilMs = 0L
    private var shakeUntilMs = 0L
    private var critAngle = 0f
    private var bossX = 0f
    private var bossY = 0f

    private var parries = 0
    private var crits = 0
    private var combo = 0
    private var maxCombo = 0

    private val rng = Random(System.currentTimeMillis())
    private val particles = mutableListOf<Particle>()
    private val popups = mutableListOf<FloatPopup>()

    private var cachedBiomeBmp: Bitmap? = null
    private var cachedBossBmp: Bitmap? = null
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
    private val rect = RectF()
    private val scratchRect = RectF()

    private val loop = object : Runnable {
        override fun run() {
            if (!active || !isAttachedToWindow || !isShown) return
            step()
            invalidate()
            if (active) postOnAnimation(this)
        }
    }

    fun isBattleActive(): Boolean = active

    fun startBattle(prof: BossCombatProfile) {
        profile = prof
        active = true
        wonBattle = false
        endHoldUntilMs = 0L
        startMs = System.currentTimeMillis()
        lastFrameMs = startMs
        bossMaxHp = prof.bossMaxHp
        bossHp = prof.bossMaxHp
        playerMaxHp = prof.playerMaxHp
        playerHp = prof.playerMaxHp
        staggerMeter = 0
        staggeredUntilMs = 0L
        specialCharge = 0
        onSpecialReady?.invoke(false)
        telegraphActive = false
        guarding = false
        guardWindowUntilMs = 0L
        nextAttackAtMs = startMs + prof.bossAttackIntervalMs
        parries = 0
        crits = 0
        combo = 0
        maxCombo = 0
        particles.clear()
        popups.clear()
        hitFlashUntilMs = 0L
        playerFlashUntilMs = 0L
        shakeUntilMs = 0L
        removeCallbacks(loop)
        postOnAnimation(loop)
    }

    fun triggerGuardOrParry() {
        if (!active || endHoldUntilMs > 0L) return
        val now = System.currentTimeMillis()
        guarding = true
        guardWindowUntilMs = now + 620L
        if (telegraphActive) {
            val prof = profile ?: return
            val elapsedTele = now - telegraphStartMs
            val frac = elapsedTele.toFloat() / prof.bossTelegraphMs.coerceAtLeast(1L).toFloat()
            if (frac >= 0.35f) {
                // PERFECT PARRY!
                telegraphActive = false
                nextAttackAtMs = now + prof.bossAttackIntervalMs + 1_100L
                staggeredUntilMs = now + 2_400L
                staggerMeter = 0
                parries++
                combo += 2
                if (combo > maxCombo) maxCombo = combo
                addSpecial(28)
                shakeUntilMs = now + 220L
                popups.add(FloatPopup(width * 0.5f, height * 0.36f, "★ PERFECT PARRY! STAGGERED!", 0xFFFBBF24.toInt(), now, big = true))
                spawnBurst(width * 0.5f, height * 0.45f, 0xFFFBBF24.toInt(), 24)
                performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                onHitFeedback?.invoke(true, true)
                invalidate()
                return
            }
        }
        popups.add(FloatPopup(width * 0.5f, height * 0.72f, "GUARD UP!", 0xFF38BDF8.toInt(), now))
        invalidate()
    }

    fun triggerSpecialBurst() {
        if (!active || endHoldUntilMs > 0L || specialCharge < 100) return
        val prof = profile ?: return
        val now = System.currentTimeMillis()
        specialCharge = 0
        onSpecialReady?.invoke(false)
        val burstDmg = (prof.baseHitDmg * 42) / 10
        val healAmt = (playerMaxHp * 22) / 100
        playerHp = (playerHp + healAmt).coerceAtMost(playerMaxHp)
        applyDamageToBoss(burstDmg, isCrit = true, isSpecial = true, now = now)
        popups.add(FloatPopup(width * 0.5f, height * 0.25f, "✦ STARLIGHT BURST -$burstDmg! +$healAmt HP", 0xFFC084FC.toInt(), now, big = true))
        spawnBurst(bossX, bossY, 0xFFC084FC.toInt(), 30)
        invalidate()
    }

    fun retreatEarly() {
        if (!active || endHoldUntilMs > 0L) return
        finishBattle(false, System.currentTimeMillis())
    }

    private fun addSpecial(amount: Int) {
        val prev = specialCharge
        specialCharge = (specialCharge + amount).coerceAtMost(100)
        if (prev < 100 && specialCharge >= 100) {
            onSpecialReady?.invoke(true)
        }
    }

    private fun step() {
        val now = System.currentTimeMillis()
        val dt = ((now - lastFrameMs).coerceIn(1L, 60L)) / 1000f
        lastFrameMs = now
        val prof = profile ?: return
        if (width <= 0 || height <= 0) return

        val t = (now - startMs) / 1000f
        bossX = width * 0.5f + sin(t * (if (now < staggeredUntilMs) 0.4f else 1.55f)) * (width * 0.14f)
        bossY = height * 0.43f + cos(t * 2.1f) * UiTheme.dp(context, 7f)
        critAngle = (critAngle + dt * (if (now < staggeredUntilMs) 0.9f else 2.25f)) % (PI * 2f).toFloat()

        if (guarding && now > guardWindowUntilMs) guarding = false

        if (endHoldUntilMs > 0L) {
            updateFx(dt, now)
            if (now >= endHoldUntilMs) {
                finishBattle(wonBattle, now)
            }
            return
        }

        // Boss Attack State Machine
        if (now >= staggeredUntilMs) {
            if (!telegraphActive && now >= nextAttackAtMs) {
                telegraphActive = true
                telegraphStartMs = now
                popups.add(FloatPopup(bossX, bossY - UiTheme.dp(context, 62f), "⚠ PARRY NOW!", 0xFFFB7185.toInt(), now))
            } else if (telegraphActive && now - telegraphStartMs >= prof.bossTelegraphMs) {
                telegraphActive = false
                nextAttackAtMs = now + prof.bossAttackIntervalMs
                val dmg = BossCombatMath.mitigateBossDamage(prof.bossAttackDmg, prof.playerDef, parried = false, guarding = guarding)
                playerHp = (playerHp - dmg).coerceAtLeast(0)
                playerFlashUntilMs = now + 220L
                shakeUntilMs = now + 200L
                if (!guarding) combo = 0
                val label = if (guarding) "BLOCKED -$dmg" else "-$dmg HP!"
                popups.add(FloatPopup(width * 0.5f, height * 0.72f, label, if (guarding) 0xFF38BDF8.toInt() else 0xFFFB7185.toInt(), now, big = !guarding))
                spawnBurst(width * 0.5f, height * 0.76f, 0xFFFB7185.toInt(), if (guarding) 8 else 16)
                if (playerHp <= 0) {
                    wonBattle = false
                    endHoldUntilMs = now + 900L
                    popups.add(FloatPopup(width * 0.5f, height * 0.50f, "DEFEATED!", 0xFFFB7185.toInt(), now, big = true))
                }
            }
        }

        updateFx(dt, now)
    }

    private fun updateFx(dt: Float, now: Long) {
        val pit = particles.iterator()
        while (pit.hasNext()) {
            val p = pit.next()
            p.x += p.vx * dt
            p.y += p.vy * dt
            p.vy += 240f * dt
            p.alpha -= dt * 2.0f
            if (p.alpha <= 0f) pit.remove()
        }
        val popIt = popups.iterator()
        while (popIt.hasNext()) {
            if (now - popIt.next().bornMs > 950L) popIt.remove()
        }
    }

    private fun finishBattle(victory: Boolean, now: Long) {
        active = false
        removeCallbacks(loop)
        onBattleFinished?.invoke(victory, (now - startMs).coerceAtLeast(1_000L), parries, crits, maxCombo)
        invalidate()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!active || endHoldUntilMs > 0L) return super.onTouchEvent(event)
        if (event.action == MotionEvent.ACTION_DOWN) {
            val prof = profile ?: return true
            val now = System.currentTimeMillis()
            val tx = event.x
            val ty = event.y
            val dp = resources.displayMetrics.density
            val orbitR = 64f * dp
            val critX = bossX + cos(critAngle) * orbitR
            val critY = bossY + sin(critAngle) * orbitR * 0.65f
            val hitWeak = hypot(tx - critX, ty - critY) <= 34f * dp
            val hitBoss = hypot(tx - bossX, ty - bossY) <= 84f * dp

            if (hitWeak || hitBoss) {
                val rollCrit = hitWeak || rng.nextInt(10_000) < prof.critChanceBps
                val rawDmg = if (rollCrit) (prof.baseHitDmg * prof.critDmgMultPct) / 100 else prof.baseHitDmg
                val staggeredMult = if (now < staggeredUntilMs) 2 else 1
                val totalDmg = rawDmg * staggeredMult
                applyDamageToBoss(totalDmg, rollCrit, isSpecial = false, now = now)

                // Double-hit trait from high-rarity companions & Astral gear!
                if (bossHp > 0 && rng.nextInt(10_000) < prof.doubleHitBps) {
                    val bonusDmg = (prof.baseHitDmg * 75) / 100 * staggeredMult
                    applyDamageToBoss(bonusDmg, false, isSpecial = false, now = now, extraHitLabel = true)
                }
                invalidate()
            }
            return true
        }
        return super.onTouchEvent(event)
    }

    private fun applyDamageToBoss(
        dmg: Int,
        isCrit: Boolean,
        isSpecial: Boolean,
        now: Long,
        extraHitLabel: Boolean = false
    ) {
        val prof = profile ?: return
        bossHp = (bossHp - dmg).coerceAtLeast(0)
        hitFlashUntilMs = now + 110L
        shakeUntilMs = now + if (isCrit || isSpecial) 160L else 90L
        combo++
        if (combo > maxCombo) maxCombo = combo
        if (isCrit) crits++
        if (!isSpecial) {
            addSpecial(if (isCrit) 14 else 9)
            val breakGain = ((if (isCrit) 18 else 10) * prof.armorBreakBps) / 1_000
            if (now >= staggeredUntilMs) {
                staggerMeter += breakGain
                if (staggerMeter >= 100) {
                    staggerMeter = 0
                    staggeredUntilMs = now + 2_200L
                    telegraphActive = false
                    nextAttackAtMs = now + prof.bossAttackIntervalMs + 900L
                    popups.add(FloatPopup(bossX, bossY - UiTheme.dp(context, 48f), "ARMOR BROKEN! 2× DMG!", 0xFFFBBF24.toInt(), now, big = true))
                }
            }
        }
        val tag = when {
            extraHitLabel -> "2×HIT -$dmg"
            isCrit -> "★ CRIT -$dmg!"
            else -> "-$dmg"
        }
        popups.add(
            FloatPopup(
                bossX + (rng.nextFloat() - 0.5f) * UiTheme.dp(context, 60f),
                bossY - UiTheme.dp(context, 28f),
                tag,
                if (isCrit) 0xFFFBBF24.toInt() else if (extraHitLabel) 0xFF38BDF8.toInt() else 0xFFFFF8F0.toInt(),
                now,
                big = isCrit
            )
        )
        spawnBurst(bossX, bossY, if (isCrit) 0xFFFBBF24.toInt() else boss.accentArgb, if (isCrit) 14 else 7)
        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        onHitFeedback?.invoke(isCrit, false)

        if (bossHp <= 0 && endHoldUntilMs == 0L) {
            wonBattle = true
            endHoldUntilMs = now + 950L
            shakeUntilMs = now + 260L
            popups.add(FloatPopup(bossX, bossY - UiTheme.dp(context, 56f), "★ VICTORY! CHEST UNLOCKED!", 0xFF34D399.toInt(), now, big = true))
            spawnBurst(bossX, bossY, 0xFF34D399.toInt(), 36)
        }
    }

    private fun spawnBurst(x: Float, y: Float, color: Int, count: Int) {
        val dp = resources.displayMetrics.density
        repeat(count) {
            val ang = rng.nextDouble() * PI * 2.0
            val spd = (75f + rng.nextFloat() * 170f) * dp
            particles.add(Particle(x, y, (cos(ang) * spd).toFloat(), (sin(ang) * spd - 40f).toFloat(), color, 1f, 3.8f * dp))
        }
    }

    private fun ensureBitmaps() {
        if (cachedBiomeBmp == null) {
            val resId = when (boss.biome) {
                ForageBiome.SUNLIT_MEADOW -> R.drawable.biome_meadow
                ForageBiome.MOSSY_HOLLOW -> R.drawable.biome_hollow
                ForageBiome.MOONLIT_WHARF -> R.drawable.biome_wharf
                ForageBiome.ASTRAL_CANOPY -> R.drawable.biome_astral
            }
            cachedBiomeBmp = runCatching { BitmapFactory.decodeResource(resources, resId) }.getOrNull()
        }
        if (cachedBossBmp == null) {
            val resId = when (boss) {
                GuardianBoss.BRAMBLE_BADGER -> R.drawable.boss_badger
                GuardianBoss.TRUFFLE_TOAD_KING -> R.drawable.boss_toad
                GuardianBoss.LANTERN_CRAB_BARON -> R.drawable.boss_crab
                GuardianBoss.STARDUST_MOTH -> R.drawable.boss_moth
            }
            cachedBossBmp = runCatching { BitmapFactory.decodeResource(resources, resId) }.getOrNull()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val now = System.currentTimeMillis()
        val dp = resources.displayMetrics.density
        val cr = 18f * dp

        path.reset()
        rect.set(0f, 0f, w, h)
        path.addRoundRect(rect, cr, cr, Path.Direction.CW)
        canvas.save()
        canvas.clipPath(path)

        if (active && now < shakeUntilMs) {
            canvas.translate((rng.nextFloat() - 0.5f) * 6f * dp, (rng.nextFloat() - 0.5f) * 6f * dp)
        }

        ensureBitmaps()
        cachedBiomeBmp?.let { bmp ->
            bmpSrcRect.set(0, 0, bmp.width, bmp.height)
            bmpDstRect.set(0f, 0f, w, h)
            canvas.drawBitmap(bmp, bmpSrcRect, bmpDstRect, bmpPaint)
        }
        // Subtle arena vignette so boss, bars, and telegraph pop
        fillPaint.color = UiTheme.withAlpha(0xFF1A1024.toInt(), if (active && now < playerFlashUntilMs) 150 else 80)
        canvas.drawRect(0f, 0f, w, h, fillPaint)

        val bx = if (active) bossX else w * 0.5f
        val by = if (active) bossY else h * 0.48f

        // Crimson Telegraph Ring!
        if (active && telegraphActive) {
            val prof = profile
            val frac = if (prof != null) ((now - telegraphStartMs).toFloat() / prof.bossTelegraphMs.toFloat()).coerceIn(0f, 1f) else 0f
            val outerR = 92f * dp
            val innerR = outerR * (1f - frac * 0.62f)
            fillPaint.color = UiTheme.withAlpha(0xFFFB7185.toInt(), (45 + frac * 110).toInt())
            canvas.drawCircle(bx, by, innerR, fillPaint)
            strokePaint.color = if (frac >= 0.35f) 0xFFFBBF24.toInt() else 0xFFFB7185.toInt()
            strokePaint.strokeWidth = 4f * dp
            canvas.drawCircle(bx, by, innerR, strokePaint)
        }

        // Boss sprite (radiant pulsing gold halo on Sovereign Tier V!)
        val staggered = active && now < staggeredUntilMs
        val isSovereign = difficulty == BossDifficulty.SOVEREIGN
        val size = (if (active && now < hitFlashUntilMs) 114f else 126f) * dp
        if (isSovereign) {
            val pulse = 62f + sin((now % 10_000L) / 180f) * 6f
            strokePaint.color = UiTheme.withAlpha(0xFFFBBF24.toInt(), 210)
            strokePaint.strokeWidth = 3.5f * dp
            canvas.drawCircle(bx, by, pulse * dp, strokePaint)
        }
        fillPaint.color = UiTheme.withAlpha(if (staggered || isSovereign) 0xFFFBBF24.toInt() else boss.accentArgb, if (staggered) 110 else if (isSovereign) 90 else 65)
        canvas.drawCircle(bx, by, 58f * dp, fillPaint)

        cachedBossBmp?.let { bmp ->
            bmpSrcRect.set(0, 0, bmp.width, bmp.height)
            bmpDstRect.set(bx - size * 0.5f, by - size * 0.5f, bx + size * 0.5f, by + size * 0.5f)
            bmpPaint.colorFilter = if (active && now < hitFlashUntilMs) bossFlashFilter else null
            canvas.drawBitmap(bmp, bmpSrcRect, bmpDstRect, bmpPaint)
            bmpPaint.colorFilter = null
        }

        // Orbiting Weak-Point Star
        if (active && endHoldUntilMs == 0L) {
            val ox = bx + cos(critAngle) * 64f * dp
            val oy = by + sin(critAngle) * 64f * dp * 0.65f
            fillPaint.color = 0xCCFFFBEB.toInt()
            canvas.drawCircle(ox, oy, 14f * dp, fillPaint)
            strokePaint.color = 0xFFFBBF24.toInt()
            strokePaint.strokeWidth = 2.5f * dp
            canvas.drawCircle(ox, oy, 14f * dp, strokePaint)
            textPaint.textSize = 12f * dp
            textPaint.color = 0xFFD97706.toInt()
            canvas.drawText("★", ox, oy + 4f * dp, textPaint)
        }

        // Lead Companion sprite at bottom-center with shield glow
        leadCat?.traits?.let { tr ->
            val cx = w * 0.5f
            val cy = h * 0.80f
            if (guarding) {
                fillPaint.color = UiTheme.withAlpha(0xFF38BDF8.toInt(), 95)
                canvas.drawCircle(cx, cy, 34f * dp, fillPaint)
                strokePaint.color = 0xFF38BDF8.toInt()
                strokePaint.strokeWidth = 3f * dp
                canvas.drawCircle(cx, cy, 34f * dp, strokePaint)
            }
            CatCanvasView.drawCat(canvas, tr, cx, cy, 24f * dp, (now % 100_000L) / 1000f, true, false, fillPaint, strokePaint, path, rect, scratchRect)
        }

        // Top Boss HP & Stagger HUD
        val pad = 12f * dp
        val barW = w - pad * 2f
        fillPaint.color = 0xCC1E1624.toInt()
        canvas.drawRoundRect(pad, pad, w - pad, pad + 42f * dp, 12f * dp, 12f * dp, fillPaint)
        textPaint.textSize = 11.5f * dp
        textPaint.color = 0xFFFFF8F0.toInt()
        val shownHp = if (active) bossHp else (profile?.bossMaxHp ?: bossMaxHp)
        val shownMax = if (active) bossMaxHp else (profile?.bossMaxHp ?: bossMaxHp)
        val status = if (staggered) "STAGGERED (2× DMG)!" else "${boss.bossName} [${difficulty.displayName}]"
        canvas.drawText("$status • $shownHp/$shownMax", w * 0.5f, pad + 15f * dp, textPaint)

        val hpFrac = (shownHp.toFloat() / shownMax.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
        fillPaint.color = 0x8833293A.toInt()
        canvas.drawRoundRect(pad + 10f * dp, pad + 21f * dp, w - pad - 10f * dp, pad + 31f * dp, 5f * dp, 5f * dp, fillPaint)
        fillPaint.color = if (staggered) 0xFFFBBF24.toInt() else 0xFFFB7185.toInt()
        if (hpFrac > 0f) {
            canvas.drawRoundRect(pad + 10f * dp, pad + 21f * dp, pad + 10f * dp + (barW - 20f * dp) * hpFrac, pad + 31f * dp, 5f * dp, 5f * dp, fillPaint)
        }

        // Stagger thin meter
        val stFrac = (staggerMeter.toFloat() / 100f).coerceIn(0f, 1f)
        fillPaint.color = 0xFFFBBF24.toInt()
        if (stFrac > 0f) {
            canvas.drawRoundRect(pad + 10f * dp, pad + 34f * dp, pad + 10f * dp + (barW - 20f * dp) * stFrac, pad + 38f * dp, 2f * dp, 2f * dp, fillPaint)
        }

        // Bottom Player HP & Special Charge mini-HUD
        if (active) {
            val pFrac = (playerHp.toFloat() / playerMaxHp.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
            fillPaint.color = 0xCC1E1624.toInt()
            canvas.drawRoundRect(pad, h - 30f * dp, pad + 128f * dp, h - 8f * dp, 10f * dp, 10f * dp, fillPaint)
            fillPaint.color = if (pFrac > 0.35f) 0xFF34D399.toInt() else 0xFFFB7185.toInt()
            canvas.drawRoundRect(pad + 6f * dp, h - 22f * dp, pad + 6f * dp + 116f * dp * pFrac, h - 14f * dp, 4f * dp, 4f * dp, fillPaint)
            textPaint.textSize = 9.5f * dp
            textPaint.color = 0xFFFFFFFF.toInt()
            canvas.drawText("HP $playerHp/$playerMaxHp", pad + 64f * dp, h - 24f * dp, textPaint)

            val spFrac = (specialCharge.toFloat() / 100f).coerceIn(0f, 1f)
            fillPaint.color = 0xCC1E1624.toInt()
            canvas.drawRoundRect(w - pad - 128f * dp, h - 30f * dp, w - pad, h - 8f * dp, 10f * dp, 10f * dp, fillPaint)
            fillPaint.color = if (specialCharge >= 100) 0xFFC084FC.toInt() else 0xFF818CF8.toInt()
            canvas.drawRoundRect(w - pad - 122f * dp, h - 22f * dp, w - pad - 122f * dp + 116f * dp * spFrac, h - 14f * dp, 4f * dp, 4f * dp, fillPaint)
            canvas.drawText("BURST $specialCharge%", w - pad - 64f * dp, h - 24f * dp, textPaint)
        }

        // Particles & popups
        for (p in particles) {
            fillPaint.color = UiTheme.withAlpha(p.color, (p.alpha.coerceIn(0f, 1f) * 255).toInt())
            canvas.drawCircle(p.x, p.y, p.size, fillPaint)
        }
        for (pop in popups) {
            val age = (now - pop.bornMs) / 950f
            val alpha = ((1f - age).coerceIn(0f, 1f) * 255).toInt()
            textPaint.textSize = (if (pop.big) 14.5f else 12.5f) * dp
            textPaint.color = UiTheme.withAlpha(0xFF1F1612.toInt(), alpha)
            val py = pop.y - age * 30f * dp
            canvas.drawText(pop.text, pop.x + 1.5f, py + 1.5f, textPaint)
            textPaint.color = UiTheme.withAlpha(pop.color, alpha)
            canvas.drawText(pop.text, pop.x, py, textPaint)
        }

        canvas.restore()
    }
}
