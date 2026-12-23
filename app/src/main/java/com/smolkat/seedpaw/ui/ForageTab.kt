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
import com.smolkat.seedpaw.core.ForageGear
import com.smolkat.seedpaw.core.GameMath
import com.smolkat.seedpaw.core.GameSnapshot
import com.smolkat.seedpaw.core.GuardianBoss
import com.smolkat.seedpaw.core.SkillMath
import com.smolkat.seedpaw.core.SkillType
import com.smolkat.seedpaw.data.GameController

/**
 * Playable 2D Foraging Expedition + Mild Guardian Boss encounter + Forage Gear Workshop tab.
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

    init {
        isVerticalScrollBarEnabled = false
        addView(content)
        forageCanvas.onNodeHit = { combo ->
            SoundEngine.playPounce(combo)
        }
        forageCanvas.onBossHit = { calmed ->
            if (calmed) {
                SoundEngine.playBossWin()
                UiTheme.celebrateHaptic(this)
            } else {
                SoundEngine.playBossHit()
            }
        }
        forageCanvas.onExpeditionComplete = { hits, combo, bossPct, calmed ->
            val snap = controller.snapshot
            controller.completeForageRun(snap.selectedBiome, hits, combo, bossPct, calmed) { res ->
                lastResult = res
                if (res.leveledUpTo != null || res.foundCat != null || res.bossCalmed) {
                    SoundEngine.playLevelUp()
                    UiTheme.celebrateHaptic(this)
                } else {
                    SoundEngine.playCoin()
                }
                lastSig = ""
                lastPalette?.let { p -> render(controller.snapshot, p) }
            }
            updateControlButtons(snap)
        }
    }

    fun render(snap: GameSnapshot, p: Palette) {
        lastPalette = p
        val lead = snap.cats.filter { !it.isListed && !it.isSandbox && it.inHabitat }
            .maxByOrNull { it.traits.rarity.ordinal }
        forageCanvas.biome = snap.selectedBiome
        forageCanvas.leadCat = lead
        forageCanvas.bootsRank = snap.gearRank(ForageGear.BOUNCY_BOOTS)

        val sig = buildString {
            append(snap.themeMode.name).append('|')
            append(snap.coins).append('|').append(snap.shards).append('|')
            append(snap.forageStamina).append('/').append(snap.maxForageStamina).append('|')
            append(snap.selectedBiome.name).append('|')
            append(snap.skillLevel(SkillType.FORAGING)).append('|')
            append(snap.skillXp[SkillType.FORAGING] ?: 0L).append('|')
            append(snap.totalGearRanks).append('|').append(snap.bossesCalmed).append('|')
            append(snap.tutorialStage).append('|')
            append(lead?.id ?: -1L).append('|')
            append(lastResult?.coinsEarned ?: -1L).append('|')
            append(lastResult?.xpEarned ?: -1L).append('|')
            append(lastResult?.bossCalmed ?: false)
        }
        if (sig == lastSig && !forageCanvas.isExpeditionActive()) return
        lastSig = sig

        if (forageCanvas.isExpeditionActive()) {
            updateControlButtons(snap)
            return
        }

        content.removeAllViews()
        val foragingLv = snap.skillLevel(SkillType.FORAGING)
        val tierBonusPct = (lead?.traits?.rarity?.ordinal ?: 0) * 12 + snap.gearRank(ForageGear.BUTTERFLY_NET) * 15
        val boss = GuardianBoss.forBiome(snap.selectedBiome)

        // Lead Companion & Stamina Banner
        val headerCard = UiTheme.card(context, p)
        val topRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val crest = SkillCrestView(context, SkillType.FORAGING).apply {
            layoutParams = LinearLayout.LayoutParams(UiTheme.dp(context, 36f), UiTheme.dp(context, 36f)).apply {
                rightMargin = UiTheme.dp(context, 10f)
            }
        }
        topRow.addView(crest)
        val titleCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleCol.addView(UiTheme.label(context, "Foraging Guild • Lv $foragingLv", 16f, p.textPrimary, bold = true))
        val leadText = if (lead != null) {
            "Lead: ${lead.traits.displayName} (+$tierBonusPct% Loot) • Boss: ${boss.bossName}"
        } else {
            "Boss: ${boss.bossName} • +$tierBonusPct% Gear Boost"
        }
        titleCol.addView(UiTheme.label(context, leadText, 11.5f, p.textSecondary))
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
        headerCard.addView(UiTheme.label(context, "Foraging XP: $curXp / $nextXp • ${snap.bossesCalmed} Guardians Soothed", 11f, p.textSecondary).apply {
            layoutParams = UiTheme.marginTop(context, 6f)
        })
        headerCard.addView(buildProgressTrack(prog, SkillType.FORAGING.accentArgb, p).apply {
            layoutParams = UiTheme.marginTop(context, 4f)
        })
        content.addView(headerCard)

        if (snap.tutorialStage == 2) {
            val tutCard = UiTheme.card(context, p, 16f, high = true).apply {
                layoutParams = UiTheme.marginTop(context, 8f)
            }
            tutCard.addView(UiTheme.label(context, "TUTORIAL STEP 3 • EXPEDITION", 11f, p.accent, bold = true))
            tutCard.addView(UiTheme.label(context, "Tap 'Start Expedition', gather finds, then soothe the Meadow Guardian for Bonus Loot!", 12.5f, p.textPrimary))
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
            UiTheme.dp(context, 260f)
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
                updateControlButtons(snap)
            }
        }
        btnRow.addView(startBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        stopBtn = UiTheme.pillButton(
            context,
            "Finish Now",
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
            val title = when {
                res.leveledUpTo != null -> "LEVEL UP! Foraging Lv ${res.leveledUpTo}!"
                res.bossCalmed -> "★ ${res.bossName} Soothed! Trove Unlocked!"
                else -> "Expedition Haul • ${res.biome.displayName}"
            }
            resCard.addView(UiTheme.label(context, title, 14.5f, if (res.leveledUpTo != null || res.bossCalmed) p.positive else p.coin, bold = true))
            val parts = mutableListOf(
                "+${GameMath.formatCompact(res.coinsEarned)}c",
                "+${res.xpEarned} Foraging XP",
                "${res.nodesHit} strikes (×${res.maxCombo} streak)"
            )
            if (res.shardsEarned > 0L) parts.add("+${res.shardsEarned} Shards")
            if (res.baitEarned > 0L) parts.add("+${res.baitEarned} Bait")
            if (res.catalystsEarned > 0L) parts.add("+${res.catalystsEarned} Catalyst")
            resCard.addView(UiTheme.label(context, parts.joinToString("  •  "), 12.5f, p.textPrimary))

            if (!res.bossCalmed && res.bossDamagePct > 0) {
                resCard.addView(UiTheme.label(context, "${res.bossName} Soothed ${res.bossDamagePct}% (Soothe 100% for Trove!)", 11.5f, p.textSecondary))
            }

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
        biomeCard.addView(RibbonHeaderView(context, "EXPEDITION BIOMES", "Gather Herbs & Soothe Each Guardian", p.accent, p))
        for (b in ForageBiome.entries) {
            val unlocked = foragingLv >= b.reqForagingLevel
            val selected = snap.selectedBiome == b
            val gBoss = GuardianBoss.forBiome(b)
            val row = UiTheme.card(context, p, 14f, high = selected).apply {
                layoutParams = UiTheme.marginTop(context, 8f)
                val pad = UiTheme.dp(context, 10f)
                setPadding(pad, pad, pad, pad)
                alpha = if (unlocked) 1f else 0.62f
                background = CozyCardDrawable(
                    if (selected) UiTheme.withAlpha(b.accentArgb, 38) else p.surfaceHigh,
                    p.surface,
                    if (selected) b.accentArgb else p.stroke,
                    b.accentArgb,
                    UiTheme.dp(context, 14f).toFloat(),
                    context.resources.displayMetrics.density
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
                UiTheme.label(context, nameTxt, 13.5f, p.textPrimary, bold = true),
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
                    "Guardian: ${gBoss.bossName} • ${b.baseCoinsPerNode}c/node • ${b.xpPerNode} XP • ${b.shardChanceBps / 100}% Shard",
                    11f,
                    p.textSecondary
                )
            )
            biomeCard.addView(row)
        }
        content.addView(biomeCard)

        // Expedition Gear Workshop
        val gearCard = UiTheme.card(context, p).apply {
            layoutParams = UiTheme.marginTop(context, 10f)
        }
        gearCard.addView(RibbonHeaderView(context, "EXPEDITION GEAR", "Craft permanent equipment upgrades", p.coin, p))
        for (gear in ForageGear.entries) {
            val rank = snap.gearRank(gear)
            val isMax = rank >= ForageGear.MAX_RANK
            val costCoins = gear.upgradeCostCoins(rank)
            val costShards = gear.upgradeCostShards(rank)
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = UiTheme.marginTop(context, 10f)
            }
            row.addView(
                ItemEmblemView(context, ItemEmblemView.EmblemKind.fromGear(gear)).apply {
                    layoutParams = LinearLayout.LayoutParams(UiTheme.dp(context, 38f), UiTheme.dp(context, 38f)).apply {
                        rightMargin = UiTheme.dp(context, 10f)
                    }
                }
            )
            val col = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            col.addView(UiTheme.label(context, "${gear.displayName} (Rank $rank/${ForageGear.MAX_RANK})", 13.5f, p.textPrimary, bold = true))
            col.addView(UiTheme.label(context, gear.bonusSummary, 11f, p.textSecondary))
            row.addView(col)

            if (isMax) {
                row.addView(UiTheme.chip(context, "MAX", true, p, p.positive, compact = true) {})
            } else {
                val canBuy = snap.coins >= costCoins && snap.shards >= costShards
                val btnText = if (costShards > 0L) "${GameMath.formatCompact(costCoins)}c + ${costShards}s" else "${GameMath.formatCompact(costCoins)}c"
                row.addView(
                    UiTheme.pillButton(
                        context,
                        btnText,
                        if (canBuy) gear.accentArgb else p.surfaceHigh,
                        if (canBuy) UiTheme.onAccent(p) else p.textSecondary,
                        if (canBuy) Color.TRANSPARENT else p.stroke,
                        11.5f,
                        compact = true
                    ) {
                        controller.upgradeForageGear(gear) {
                            SoundEngine.playFusion()
                            UiTheme.celebrateHaptic(this)
                        }
                    }
                )
            }
            gearCard.addView(row)
        }
        content.addView(gearCard)
    }

    private fun updateControlButtons(snap: GameSnapshot) {
        val active = forageCanvas.isExpeditionActive()
        startBtn?.let { btn ->
            btn.isEnabled = !active
            btn.text = if (active) "Foraging & Bossing... Tap!" else if (snap.forageStamina >= snap.selectedBiome.staminaCost) "Start Expedition (${snap.selectedBiome.staminaCost} ⚡)" else "Need Food Bowl (Home) for ⚡"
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
