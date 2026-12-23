package com.smolkat.seedpaw.ui

import android.app.Dialog
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.ColorDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.Window
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.smolkat.seedpaw.EditionConfig
import com.smolkat.seedpaw.core.BatchScoutOutcome
import com.smolkat.seedpaw.core.MintedCatOutcome
import com.smolkat.seedpaw.core.ScoutTier
import com.smolkat.seedpaw.data.GameController
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Interactive 3-phase Whispering Basket / Star Lantern / Harmony Altar Reveal Theater.
 * Replaces static dialogs with wobbling basket suspense, starburst celebration rings, and bounce entrances!
 */
object RevealTheaterDialog {

    fun showSingle(
        context: Context,
        outcome: MintedCatOutcome,
        title: String,
        isFusion: Boolean,
        controller: GameController,
        p: Palette
    ) {
        showBatch(
            context = context,
            batch = BatchScoutOutcome(listOf(outcome), ScoutTier.SINGLE),
            title = title,
            isFusion = isFusion,
            controller = controller,
            p = p
        )
    }

    fun showBatch(
        context: Context,
        batch: BatchScoutOutcome,
        title: String,
        isFusion: Boolean,
        controller: GameController,
        p: Palette
    ) {
        val outcomes = batch.outcomes
        val best = outcomes.maxByOrNull { it.cat.traits.rarity.ordinal } ?: return
        val glowColor = if (isFusion) 0xFFC084FC.toInt() else best.cat.traits.rarity.colorArgb
        val dialog = Dialog(context).apply { requestWindowFeature(Window.FEATURE_NO_TITLE) }
        val root = FrameLayout(context)

        val panel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            background = CozyCardDrawable(
                fillColor = p.surface,
                highFill = p.surfaceHigh,
                strokeColor = p.stroke,
                accentColor = glowColor,
                radiusPx = UiTheme.dp(context, 24f).toFloat(),
                density = context.resources.displayMetrics.density
            )
            val pad = UiTheme.dp(context, 16f)
            setPadding(pad, pad, pad, pad)
        }

        // Ribbon crowning the reveal theater
        panel.addView(
            RibbonHeaderView(
                context,
                title = title,
                subtitle = if (isFusion) "Harmony Altar Miracle" else batch.tier.theaterSubtitle,
                ribbonColor = glowColor,
                p = p
            )
        )

        val stageHolder = FrameLayout(context).apply {
            layoutParams = UiTheme.marginTop(context, 12f)
        }
        panel.addView(stageHolder)

        // Stage 1: Whispering Basket / Cauldron View
        val basketView = BasketSuspenseView(context, glowColor, isFusion, outcomes.size).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                UiTheme.dp(context, 220f),
                Gravity.CENTER
            )
        }
        stageHolder.addView(basketView)

        val hintTv = UiTheme.label(context, "Shaking the basket... tap to open!", 12f, p.textSecondary, bold = true).apply {
            gravity = Gravity.CENTER
            layoutParams = UiTheme.marginTop(context, 8f)
        }
        panel.addView(hintTv)

        val scroller = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            addView(panel)
        }
        root.addView(scroller, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT))

        val sparkles = SparkleBurstOverlay(context)
        root.addView(sparkles, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))

        dialog.setContentView(root)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        val maxW = (context.resources.displayMetrics.widthPixels * 0.93f).toInt()
        dialog.window?.setLayout(maxW, LinearLayout.LayoutParams.WRAP_CONTENT)

        val handler = Handler(Looper.getMainLooper())
        var revealed = false

        fun performReveal() {
            if (revealed) return
            revealed = true
            basketView.stop()
            stageHolder.removeAllViews()

            if (isFusion) SoundEngine.playFusion() else SoundEngine.playLevelUp()
            if (best.cat.traits.rarity.isHighTier || outcomes.any { it.isNewCatdex }) {
                UiTheme.celebrateHaptic(panel)
            }
            sparkles.triggerCenterBurst(glowColor)

            if (outcomes.size == 1) {
                val out = outcomes.first()
                val singleBox = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER_HORIZONTAL
                }
                val pedestal = FrameLayout(context).apply {
                    layoutParams = LinearLayout.LayoutParams(UiTheme.dp(context, 180f), UiTheme.dp(context, 180f))
                }
                pedestal.addView(SunburstBackdropView(context, out.cat.traits.rarity.colorArgb))
                val catView = CatCanvasView(context).apply {
                    traits = out.cat.traits
                    showPurrParticles = true
                    scaleX = 0.2f
                    scaleY = 0.2f
                    alpha = 0f
                }
                pedestal.addView(catView)
                catView.animate().scaleX(1f).scaleY(1f).alpha(1f)
                    .setInterpolator(OvershootInterpolator(1.6f)).setDuration(420L).start()
                singleBox.addView(pedestal)

                if (out.isNewCatdex) {
                    singleBox.addView(
                        UiTheme.label(context, "★ NEW CATDEX DISCOVERY ★", 11.5f, p.coin, bold = true).apply {
                            gravity = Gravity.CENTER
                            setPadding(UiTheme.dp(context, 10f), UiTheme.dp(context, 4f), UiTheme.dp(context, 10f), UiTheme.dp(context, 4f))
                            background = UiTheme.roundedBg(UiTheme.withAlpha(p.coin, 36), UiTheme.dp(context, 999f).toFloat(), p.coin, UiTheme.dp(context, 1f))
                            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                                topMargin = UiTheme.dp(context, 6f)
                            }
                        }
                    )
                }
                singleBox.addView(UiTheme.label(context, out.cat.traits.displayName, 20f, p.textPrimary, bold = true).apply {
                    gravity = Gravity.CENTER
                    layoutParams = UiTheme.marginTop(context, 6f)
                })
                singleBox.addView(UiTheme.label(context, "${out.cat.traits.rarity.displayName} ${out.cat.traits.pattern.displayName}", 13f, out.cat.traits.rarity.colorArgb, bold = true).apply {
                    gravity = Gravity.CENTER
                })
                singleBox.addView(UiTheme.label(context, "+${out.cat.traits.baseYieldPerMin} Coins/m • ${out.cat.traits.perk.displayName}", 12f, p.positive, bold = true).apply {
                    gravity = Gravity.CENTER
                    layoutParams = UiTheme.marginTop(context, 4f)
                })
                if (EditionConfig.IS_PLAYTESTER) {
                    singleBox.addView(UiTheme.label(context, out.cat.canonicalSeed, 10f, p.textSecondary, tabular = true).apply {
                        gravity = Gravity.CENTER
                        layoutParams = UiTheme.marginTop(context, 4f)
                    })
                }
                stageHolder.addView(singleBox)
                hintTv.text = if (out.cat.traits.rarity.isHighTier) "Rare aura shimmered through the Sanctuary!" else "Happily settled into your Sanctuary."
            } else {
                // Multi-cat animated party reveal grid
                val newCount = outcomes.count { it.isNewCatdex }
                val cols = if (outcomes.size <= 3) 3 else 2
                val grid = GridLayout(context).apply {
                    columnCount = cols
                }
                outcomes.forEachIndexed { idx, out ->
                    val cell = LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL
                        gravity = Gravity.CENTER
                        val lp = GridLayout.LayoutParams().apply {
                            width = 0
                            columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                            setMargins(UiTheme.dp(context, 4f), UiTheme.dp(context, 4f), UiTheme.dp(context, 4f), UiTheme.dp(context, 4f))
                        }
                        layoutParams = lp
                        val padC = UiTheme.dp(context, 8f)
                        setPadding(padC, padC, padC, padC)
                        background = CozyCardDrawable(
                            p.surfaceHigh, p.surface,
                            if (out.isNewCatdex || out.cat.traits.rarity.isHighTier) out.cat.traits.rarity.colorArgb else p.stroke,
                            out.cat.traits.rarity.colorArgb,
                            UiTheme.dp(context, 14f).toFloat(),
                            context.resources.displayMetrics.density
                        )
                        scaleX = 0.25f
                        scaleY = 0.25f
                        alpha = 0f
                        setOnClickListener { Dialogs.showCatDetail(context, out.cat, controller, p) }
                    }
                    cell.addView(CatCanvasView(context).apply {
                        traits = out.cat.traits
                        showPurrParticles = out.cat.traits.rarity.isHighTier
                        layoutParams = LinearLayout.LayoutParams(UiTheme.dp(context, 64f), UiTheme.dp(context, 64f))
                    })
                    cell.addView(UiTheme.label(context, out.cat.traits.displayName, 11f, p.textPrimary, bold = true, singleLine = true).apply {
                        gravity = Gravity.CENTER
                    })
                    val sub = buildString {
                        append(out.cat.traits.rarity.displayName.take(4))
                        if (out.isNewCatdex) append(" ★NEW")
                    }
                    cell.addView(UiTheme.label(context, sub, 9.5f, out.cat.traits.rarity.colorArgb, bold = true).apply {
                        gravity = Gravity.CENTER
                    })
                    grid.addView(cell)
                    handler.postDelayed({
                        cell.animate().scaleX(1f).scaleY(1f).alpha(1f)
                            .setInterpolator(OvershootInterpolator(1.3f)).setDuration(260L).start()
                    }, idx * 80L)
                }
                stageHolder.addView(grid)
                hintTv.text = "Best Find: ${best.cat.traits.rarity.displayName} ${best.cat.traits.displayName} • $newCount New Stamp(s)! (Tap card to inspect)"
            }

            // Action Buttons after reveal
            val btnRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = UiTheme.marginTop(context, 12f)
            }
            if (outcomes.size == 1) {
                btnRow.addView(
                    UiTheme.pillButton(context, "Inspect Companion", glowColor, UiTheme.onAccent(p), sizeSp = 12f) {
                        dialog.dismiss()
                        Dialogs.showCatDetail(context, best.cat, controller, p)
                    },
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = UiTheme.dp(context, 6f) }
                )
            }
            btnRow.addView(
                UiTheme.pillButton(context, "Keep Exploring", p.surfaceHigh, p.textPrimary, p.stroke, sizeSp = 12f) {
                    dialog.dismiss()
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            )
            panel.addView(btnRow)
        }

        basketView.setOnClickListener { performReveal() }
        handler.postDelayed({
            if (dialog.isShowing && !revealed) SoundEngine.playScoutShake()
        }, 120L)
        handler.postDelayed({
            if (dialog.isShowing && !revealed) SoundEngine.playScoutShake()
        }, 420L)
        handler.postDelayed({
            if (dialog.isShowing && !revealed) performReveal()
        }, 760L)

        dialog.setOnDismissListener {
            basketView.stop()
            handler.removeCallbacksAndMessages(null)
        }
        dialog.show()
    }

    private class BasketSuspenseView(
        context: Context,
        private val glowColor: Int,
        private val isFusion: Boolean,
        private val count: Int
    ) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val handler = Handler(Looper.getMainLooper())
        private var tick = 0
        private var active = true

        private val loop = object : Runnable {
            override fun run() {
                if (!active) return
                tick++
                invalidate()
                handler.postDelayed(this, 16L)
            }
        }

        init {
            handler.post(loop)
        }

        fun stop() {
            active = false
            handler.removeCallbacks(loop)
        }

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            val cx = w * 0.5f
            val cy = h * 0.54f
            val wobble = sin(tick * 0.45f) * 9f
            val hop = kotlin.math.abs(sin(tick * 0.25f)) * 10f

            // Pulsing magic ring
            paint.style = Paint.Style.FILL
            paint.color = UiTheme.withAlpha(glowColor, (60 + sin(tick * 0.2f) * 28).toInt().coerceIn(20, 120))
            canvas.drawCircle(cx, cy, minOf(w, h) * 0.36f, paint)

            canvas.save()
            canvas.translate(cx, cy - hop)
            canvas.rotate(wobble)

            val dp = resources.displayMetrics.density
            if (isFusion) {
                // Alchemy star cauldron
                paint.color = 0xFF5B3B8C.toInt()
                canvas.drawCircle(0f, 8f * dp, 44f * dp, paint)
                paint.color = 0xFFC084FC.toInt()
                canvas.drawOval(RectF(-38f * dp, -34f * dp, 38f * dp, -14f * dp), paint)
            } else {
                // Cozy wicker picnic basket
                paint.color = 0xFFD99B58.toInt()
                canvas.drawRoundRect(RectF(-48f * dp, -16f * dp, 48f * dp, 42f * dp), 14f * dp, 14f * dp, paint)
                stroke.strokeWidth = 3f * dp
                stroke.color = 0xFF8C5A2B.toInt()
                canvas.drawRoundRect(RectF(-48f * dp, -16f * dp, 48f * dp, 42f * dp), 14f * dp, 14f * dp, stroke)
                // Basket weave lines & bow
                paint.color = 0xFFEAB364.toInt()
                canvas.drawRoundRect(RectF(-52f * dp, -28f * dp, 52f * dp, -10f * dp), 8f * dp, 8f * dp, paint)
                paint.color = glowColor
                canvas.drawCircle(0f, -19f * dp, 9f * dp, paint)
            }

            if (count > 1) {
                paint.color = Color.WHITE
                paint.textSize = 18f * dp
                paint.textAlign = Paint.Align.CENTER
                paint.isFakeBoldText = true
                canvas.drawText("${count}×", 0f, 20f * dp, paint)
            }
            canvas.restore()

            // Orbiting star sparkles
            paint.color = 0xFFFFF3B0.toInt()
            for (i in 0 until 6) {
                val ang = tick * 0.08 + i * (Math.PI * 2.0 / 6.0)
                val ox = cx + (cos(ang) * 74f * dp).toFloat()
                val oy = cy + (sin(ang) * 54f * dp).toFloat()
                canvas.drawCircle(ox, oy, 4f * dp, paint)
            }
        }
    }

    private class SunburstBackdropView(
        context: Context,
        private val rayColor: Int
    ) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val handler = Handler(Looper.getMainLooper())
        private var angle = 0f

        private val spin = object : Runnable {
            override fun run() {
                angle = (angle + 0.8f) % 360f
                invalidate()
                handler.postDelayed(this, 16L)
            }
        }

        override fun onAttachedToWindow() {
            super.onAttachedToWindow()
            handler.post(spin)
        }

        override fun onDetachedFromWindow() {
            handler.removeCallbacks(spin)
            super.onDetachedFromWindow()
        }

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            val cx = w * 0.5f
            val cy = h * 0.5f
            val r = minOf(w, h) * 0.48f
            canvas.save()
            canvas.rotate(angle, cx, cy)
            paint.color = UiTheme.withAlpha(rayColor, 48)
            for (i in 0 until 10) {
                val a0 = i * (2.0 * Math.PI / 10.0)
                val a1 = a0 + 0.25
                val path = Path().apply {
                    moveTo(cx, cy)
                    lineTo(cx + (cos(a0) * r).toFloat(), cy + (sin(a0) * r).toFloat())
                    lineTo(cx + (cos(a1) * r).toFloat(), cy + (sin(a1) * r).toFloat())
                    close()
                }
                canvas.drawPath(path, paint)
            }
            canvas.restore()
            paint.color = UiTheme.withAlpha(rayColor, 55)
            canvas.drawCircle(cx, cy, r * 0.62f, paint)
        }
    }
}
