package com.smolkat.seedpaw.ui

import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.smolkat.seedpaw.core.ForageBiome
import com.smolkat.seedpaw.core.ForageExpeditionResult
import com.smolkat.seedpaw.core.GameMath
import com.smolkat.seedpaw.core.GameSnapshot
import com.smolkat.seedpaw.core.SkillMath
import com.smolkat.seedpaw.core.SkillType
import com.smolkat.seedpaw.data.GameController

/**
 * Playable 2D Foraging Expedition tab.
 * Bridges active gameplay -> Loot -> Foraging XP -> Biome Unlocks -> Bait/Shards -> Scouting.
 */
class ForageTab(
    private val context: Context,
    private val controller: GameController,
    private val onNavigateTab: (Int) -> Unit
) : ScrollView(context) {

    private val content = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        val pad = UiTheme.dp(context, 14f)
        setPadding(pad, UiTheme.dp(context, 8f), pad, UiTheme.dp(context, 18f))
    }

    private val forageCanvas = ForageCanvasView(context)
    private var lastResult: ForageExpeditionResult? = null
    private var lastPalette: Palette? = null
    private var lastSig = ""
    private var startBtn: TextView? = null
    private var stopBtn: TextView? = null
    private var summaryCard: LinearLayout? = null

    init {
        isVerticalScrollBarEnabled = false
        addView(content)
        forageCanvas.onNodeHit = { combo ->
            SoundEngine.playPounce(combo)
        }
        forageCanvas.onExpeditionComplete = { hits, combo ->
            val snap = controller.snapshot
            controller.completeForageRun(snap.selectedBiome, hits, combo) { res ->
                lastResult = res
                if (res.leveledUpTo != null || res.foundCat != null) {
                    SoundEngine.playLevelUp()
                    UiTheme.celebrateHaptic(this)
                } else {
                    SoundEngine.playCoin()
                }
                lastSig = ""
                lastPalette?.let { p -> render(controller.snapshot, p) }
            }
            updateControlButtons(snap, lastPalette ?: UiTheme.resolve(context, snap.themeMode))
        }
    }

    fun render(snap: GameSnapshot, p: Palette) {
        lastPalette = p
        val lead = snap.cats.filter { !it.isListed && !it.isSandbox && it.inHabitat }
            .maxByOrNull { it.traits.rarity.ordinal }
        forageCanvas.biome = snap.selectedBiome
        forageCanvas.leadCat = lead

        val sig = buildString {
            append(snap.themeMode.name).append('|')
            append(snap.forageStamina).append('/').append(snap.maxForageStamina).append('|')
            append(snap.selectedBiome.name).append('|')
            append(snap.skillLevel(SkillType.FORAGING)).append('|')
            append(snap.skillXp[SkillType.FORAGING] ?: 0L).append('|')
            append(snap.tutorialStage).append('|')
            append(lead?.id ?: -1L).append('|')
            append(lastResult?.coinsEarned ?: -1L).append('|')
            append(lastResult?.xpEarned ?: -1L)
        }
        if (sig == lastSig && !forageCanvas.isExpeditionActive()) return
        lastSig = sig

        if (forageCanvas.isExpeditionActive()) {
            updateControlButtons(snap, p)
            return
        }

        content.removeAllViews()
        val foragingLv = snap.skillLevel(SkillType.FORAGING)
        val tierBonusPct = (lead?.traits?.rarity?.ordinal ?: 0) * 12

        // Lead Companion & Stamina Banner
        val headerCard = UiTheme.card(context, p)
        val topRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val titleCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleCol.addView(UiTheme.label(context, "Foraging Guild • Lv $foragingLv", 16f, p.textPrimary, bold = true))
        val leadText = if (lead != null) {
            "Lead: ${lead.traits.displayName} (+$tierBonusPct% Loot)"
        } else {
            "Bring an active cat for loot bonuses!"
        }
        titleCol.addView(UiTheme.label(context, leadText, 12f, p.textSecondary))
        topRow.addView(titleCol)

        val staminaColor = if (snap.forageStamina >= snap.selectedBiome.staminaCost) p.positive else p.negative
        val staminaPill = UiTheme.chip(
            context,
            "⚡ ${snap.forageStamina}/${snap.maxForageStamina}",
            false,
            p,
            staminaColor,
            compact = false
        ) {}
        topRow.addView(staminaPill)
        headerCard.addView(topRow)

        // XP bar to next Foraging Level
        val curXp = snap.skillXp[SkillType.FORAGING] ?: 0L
        val lvFloor = SkillMath.xpForLevel(foragingLv)
        val nextXp = SkillMath.xpForLevel((foragingLv + 1).coerceAtMost(SkillMath.MAX_LEVEL))
        val span = (nextXp - lvFloor).coerceAtLeast(1L)
        val prog = ((curXp - lvFloor).toFloat() / span.toFloat()).coerceIn(0f, 1f)
        headerCard.addView(UiTheme.label(context, "Foraging XP: $curXp / $nextXp", 11f, p.textSecondary).apply {
            layoutParams = UiTheme.marginTop(context, 6f)
        })
        headerCard.addView(buildProgressTrack(prog, SkillType.FORAGING.accentArgb, p).apply {
            layoutParams = UiTheme.marginTop(context, 4f)
        })
        content.addView(headerCard)

        // Tutorial hint if Stage 2
        if (snap.tutorialStage == 2) {
            val tutCard = UiTheme.card(context, p, 16f, high = true).apply {
                layoutParams = UiTheme.marginTop(context, 8f)
            }
            tutCard.addView(UiTheme.label(context, "TUTORIAL STEP 3 • EXPEDITION", 11f, p.accent, bold = true))
            tutCard.addView(UiTheme.label(context, "Tap 'Start Expedition', then tap glowing Catnip & Berries before rings close!", 12.5f, p.textPrimary))
            content.addView(tutCard)
        }

        // Playable 2D Canvas Stage
        val canvasCard = UiTheme.card(context, p, 20f).apply {
            layoutParams = UiTheme.marginTop(context, 10f)
            val pad = UiTheme.dp(context, 10f)
            setPadding(pad, pad, pad, pad)
        }
        (forageCanvas.parent as? LinearLayout)?.removeView(forageCanvas)
        forageCanvas.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            UiTheme.dp(context, 255f)
        )
        canvasCard.addView(forageCanvas)

        val btnRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = UiTheme.marginTop(context, 10f)
        }
        val canAffordStamina = snap.forageStamina >= snap.selectedBiome.staminaCost
        startBtn = UiTheme.pillButton(
            context,
            if (canAffordStamina) "Start Expedition (${snap.selectedBiome.staminaCost} ⚡)" else "Need Food Bowl (Home) for ⚡",
            if (canAffordStamina) p.accent else p.surfaceHigh,
            if (canAffordStamina) UiTheme.onAccent(p) else p.textSecondary,
            if (canAffordStamina) Color.TRANSPARENT else p.stroke,
            13.5f
        ) {
            if (!canAffordStamina) {
                SoundEngine.playTap()
                onNavigateTab(0)
                return@pillButton
            }
            if (!forageCanvas.isExpeditionActive()) {
                SoundEngine.playPurr()
                forageCanvas.startExpedition()
                updateControlButtons(snap, p)
            }
        }
        btnRow.addView(startBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        stopBtn = UiTheme.pillButton(
            context,
            "Cash Out",
            p.surfaceHigh,
            p.textPrimary,
            p.stroke,
            13f
        ) {
            forageCanvas.stopExpeditionEarly()
        }.apply { visibility = View.GONE }
        btnRow.addView(stopBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            leftMargin = UiTheme.dp(context, 8f)
        })
        canvasCard.addView(btnRow)
        content.addView(canvasCard)

        // Post-Run Summary Reveal
        lastResult?.let { res ->
            val resCard = UiTheme.card(context, p, 18f, high = true).apply {
                layoutParams = UiTheme.marginTop(context, 10f)
            }
            summaryCard = resCard
            val title = res.leveledUpTo?.let { "LEVEL UP! Foraging Lv $it!" } ?: "Expedition Haul • ${res.biome.displayName}"
            resCard.addView(UiTheme.label(context, title, 14.5f, if (res.leveledUpTo != null) p.positive else p.coin, bold = true))
            val parts = mutableListOf(
                "+${GameMath.formatCompact(res.coinsEarned)}c",
                "+${res.xpEarned} Foraging XP",
                "${res.nodesHit} finds (×${res.maxCombo} streak)"
            )
            if (res.shardsEarned > 0L) parts.add("+${res.shardsEarned} Shards")
            if (res.baitEarned > 0L) parts.add("+${res.baitEarned} Bait")
            if (res.catalystsEarned > 0L) parts.add("+${res.catalystsEarned} Catalyst")
            resCard.addView(UiTheme.label(context, parts.joinToString("  •  "), 12.5f, p.textPrimary))

            res.foundCat?.let { found ->
                resCard.addView(
                    UiTheme.label(
                        context,
                        "Stray Befriended: ${found.traits.rarity.displayName} ${found.traits.displayName}!",
                        13f,
                        p.accent,
                        bold = true
                    ).apply { layoutParams = UiTheme.marginTop(context, 4f) }
                )
            }
            if (snap.tutorialStage == 3) {
                resCard.addView(
                    UiTheme.pillButton(context, "Scout with Your New Bait →", p.positive, UiTheme.onAccent(p), sizeSp = 12.5f) {
                        onNavigateTab(2)
                    }.apply { layoutParams = UiTheme.marginTop(context, 8f) }
                )
            }
            content.addView(resCard)
        }

        // Biome Selection Roadmap
        val biomeCard = UiTheme.card(context, p).apply {
            layoutParams = UiTheme.marginTop(context, 10f)
        }
        biomeCard.addView(UiTheme.label(context, "EXPEDITION BIOMES", 11f, p.textSecondary, bold = true))
        for (b in ForageBiome.entries) {
            val unlocked = foragingLv >= b.reqForagingLevel
            val selected = snap.selectedBiome == b
            val row = UiTheme.card(context, p, 14f, high = selected).apply {
                layoutParams = UiTheme.marginTop(context, 8f)
                val pad = UiTheme.dp(context, 10f)
                setPadding(pad, pad, pad, pad)
                alpha = if (unlocked) 1f else 0.62f
                background = UiTheme.roundedBg(
                    if (selected) UiTheme.withAlpha(b.accentArgb, 38) else p.surfaceHigh,
                    UiTheme.dp(context, 14f).toFloat(),
                    if (selected) b.accentArgb else p.stroke,
                    UiTheme.dp(context, 1f).coerceAtLeast(1)
                )
                setOnClickListener {
                    if (unlocked) {
                        SoundEngine.playTap()
                        controller.setSelectedBiome(b)
                    } else {
                        SoundEngine.playTap()
                    }
                }
            }
            val top = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val nameTxt = if (unlocked) b.displayName else "🔒 ${b.displayName} (Req Lv ${b.reqForagingLevel})"
            top.addView(
                UiTheme.label(context, nameTxt, 13.5f, if (selected) p.textPrimary else p.textPrimary, bold = true),
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            )
            top.addView(
                UiTheme.label(
                    context,
                    if (selected) "SELECTED" else "${b.staminaCost} ⚡",
                    11.5f,
                    if (selected) p.positive else p.textSecondary,
                    bold = true
                )
            )
            row.addView(top)
            row.addView(
                UiTheme.label(
                    context,
                    "Base ${b.baseCoinsPerNode}c/node • ${b.xpPerNode} XP • ${b.shardChanceBps / 100}% Shard • ${b.catChanceBps / 100f}% Stray",
                    11f,
                    p.textSecondary
                )
            )
            biomeCard.addView(row)
        }
        content.addView(biomeCard)
    }

    private fun updateControlButtons(snap: GameSnapshot, p: Palette) {
        val active = forageCanvas.isExpeditionActive()
        startBtn?.let { btn ->
            btn.isEnabled = !active
            btn.text = if (active) "Foraging... Tap Glowing Finds!" else if (snap.forageStamina >= snap.selectedBiome.staminaCost) "Start Expedition (${snap.selectedBiome.staminaCost} ⚡)" else "Need Food Bowl (Home) for ⚡"
            btn.alpha = if (active) 0.55f else 1f
        }
        stopBtn?.visibility = if (active) View.VISIBLE else View.GONE
    }

    private fun buildProgressTrack(progress: Float, fillColor: Int, p: Palette): LinearLayout {
        val rPx = UiTheme.dp(context, 6f).toFloat()
        val bar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            background = UiTheme.roundedBg(p.surfaceHigh, rPx, p.stroke, UiTheme.dp(context, 1f).coerceAtLeast(1))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, UiTheme.dp(context, 8f))
        }
        val clamped = progress.coerceIn(0f, 1f)
        val fillView = View(context).apply {
            background = UiTheme.roundedBg(fillColor, rPx)
        }
        val remView = View(context)
        bar.addView(fillView, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, clamped.coerceAtLeast(0.02f)))
        bar.addView(remView, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, (1f - clamped).coerceAtLeast(0f)))
        return bar
    }
}
