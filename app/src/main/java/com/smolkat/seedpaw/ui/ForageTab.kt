package com.smolkat.seedpaw.ui

import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.smolkat.seedpaw.core.BossArenaResult
import com.smolkat.seedpaw.core.BossCombatMath
import com.smolkat.seedpaw.core.BossDifficulty
import com.smolkat.seedpaw.core.ForageBiome
import com.smolkat.seedpaw.core.ForageExpeditionResult
import com.smolkat.seedpaw.core.GameMath
import com.smolkat.seedpaw.core.GameSnapshot
import com.smolkat.seedpaw.core.GearSlot
import com.smolkat.seedpaw.core.GearTemplate
import com.smolkat.seedpaw.core.GuardianBoss
import com.smolkat.seedpaw.core.ItemTier
import com.smolkat.seedpaw.core.OwnedGearItem
import com.smolkat.seedpaw.core.ShopElixir
import com.smolkat.seedpaw.core.SkillType
import com.smolkat.seedpaw.data.GameController

/**
 * 4-Mode Adventure Hub:
 * 1) Wild Trail (active dodging, hazards, Fever overdrive)
 * 2) Boss Arena (5 Mastery tiers incl. Sovereign, Featured Bounty +50%, Parry/Stagger, Burst & Retreat)
 * 3) Guild Shop (Tiered T1-T6 purchasable gear + tactical battle/trail Elixirs)
 * 4) Armory (Loadout paper-doll, +0..+8 Tempering, Set Bonuses, Salvage & Forge Blueprints)
 */
class ForageTab(
    private val context: Context,
    private val controller: GameController,
    private val onNavigateTab: (Int) -> Unit
) : ScrollView(context) {

    private enum class SubMode(val label: String) {
        TRAIL("Trail"),
        BOSS("Boss"),
        SHOP("Shop"),
        ARMORY("Armory")
    }

    private var activeMode = SubMode.TRAIL
    private var selectedBoss = GuardianBoss.BRAMBLE_BADGER
    private var selectedSlotFilter: GearSlot? = null
    private var selectedTierFilter: ItemTier? = null

    private val content = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        val pad = UiTheme.dp(context, 14f)
        setPadding(pad, UiTheme.dp(context, 8f), pad, UiTheme.dp(context, 20f))
    }

    private val forageCanvas = ForageCanvasView(context)
    private val bossCanvas = BossArenaCanvasView(context)
    private var lastTrailResult: ForageExpeditionResult? = null
    private var lastBossResult: BossArenaResult? = null
    private var lastPalette: Palette? = null
    private var lastSig = ""

    private var trailStartBtn: TextView? = null
    private var trailStopBtn: TextView? = null
    private var bossParryBtn: TextView? = null
    private var bossBurstBtn: TextView? = null
    private var bossStartBtn: TextView? = null

    init {
        isVerticalScrollBarEnabled = false
        addView(content)

        forageCanvas.onNodeHit = { combo -> SoundEngine.playPounce(combo) }
        forageCanvas.onHazardHit = { SoundEngine.playBossHit() }
        forageCanvas.onExpeditionComplete = { hits, combo, hazards ->
            val snap = controller.snapshot
            controller.completeForageRun(snap.selectedBiome, hits, combo, 0, false, hazards) { res ->
                lastTrailResult = res
                if (res.leveledUpTo != null || res.foundCat != null) {
                    SoundEngine.playLevelUp()
                    UiTheme.celebrateHaptic(this)
                } else if (!res.retreated) {
                    SoundEngine.playCoin()
                }
                lastSig = ""
                lastPalette?.let { p -> render(controller.snapshot, p) }
            }
        }

        bossCanvas.onHitFeedback = { crit, stagger ->
            if (stagger) SoundEngine.playBossWin()
            else if (crit) SoundEngine.playCoin()
            else SoundEngine.playBossHit()
        }
        bossCanvas.onSpecialReady = { ready ->
            bossBurstBtn?.apply {
                alpha = if (ready) 1f else 0.45f
                isEnabled = ready
                text = if (ready) "✦ BURST READY!" else "Burst charging..."
            }
        }
        bossCanvas.onBattleFinished = { victory, durMs, parries, crits, maxCombo ->
            val snap = controller.snapshot
            controller.completeBossFight(selectedBoss, snap.selectedBossDiff, victory, durMs, parries, crits, maxCombo) { res ->
                lastBossResult = res
                if (victory) {
                    SoundEngine.playBossWin()
                    UiTheme.celebrateHaptic(this)
                } else {
                    SoundEngine.playBossHit()
                }
                lastSig = ""
                lastPalette?.let { p -> render(controller.snapshot, p) }
            }
        }
    }

    fun render(snap: GameSnapshot, p: Palette) {
        lastPalette = p
        val lead = snap.leadCompanion()
        val foragingLv = snap.skillLevel(SkillType.FORAGING)
        val loadout = snap.loadout

        forageCanvas.biome = snap.selectedBiome
        forageCanvas.leadCat = lead
        forageCanvas.gearLootBonusPct = (loadout.totalStats.lootBonusBps / 100) + (lead?.traits?.rarity?.forageBonusPct ?: 0)
        bossCanvas.boss = selectedBoss
        bossCanvas.difficulty = snap.selectedBossDiff
        bossCanvas.leadCat = lead
        bossCanvas.profile = BossCombatMath.buildProfile(
            selectedBoss, snap.selectedBossDiff, lead, loadout, snap.activeFood, snap.ascensionStars,
            whetstoneActive = snap.whetstoneCharges > 0
        )

        if (forageCanvas.isExpeditionActive() || bossCanvas.isBattleActive()) return

        val sig = buildString {
            append(activeMode.name).append('|')
            append(snap.themeMode.name).append('|')
            append(snap.coins).append('|').append(snap.shards).append('|')
            append(snap.essenceDust).append('|').append(snap.bossTrophies).append('|')
            append(snap.forageStamina).append('/').append(snap.maxForageStamina).append('|')
            append(snap.selectedBiome.name).append('|').append(selectedBoss.name).append('|')
            append(snap.selectedBossDiff.name).append('|')
            append(snap.whetstoneCharges).append('|').append(snap.incenseCharges).append('|')
            append(snap.featuredBoss.name).append('|')
            append(selectedSlotFilter?.name ?: "ALL").append('|')
            append(selectedTierFilter?.name ?: "ALLT").append('|')
            append(foragingLv).append('|').append(snap.skillXp[SkillType.FORAGING] ?: 0L).append('|')
            append(snap.gearInventory.joinToString(",") { "${it.id}:${it.temperLevel}:${it.isEquipped}" }).append('|')
            append(snap.bossesCalmed).append('|').append(lead?.id ?: -1L).append('|')
            append(lastTrailResult?.hashCode() ?: 0).append('|')
            append(lastBossResult?.hashCode() ?: 0)
        }
        if (sig == lastSig) return
        lastSig = sig

        content.removeAllViews()

        // Sub-Mode Switcher
        val modeRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        SubMode.entries.forEachIndexed { idx, m ->
            modeRow.addView(
                UiTheme.chip(context, m.label, activeMode == m, p, p.accent, compact = true) {
                    if (activeMode != m) {
                        SoundEngine.playTap()
                        activeMode = m
                        lastSig = ""
                        render(snap, p)
                    }
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx > 0) leftMargin = UiTheme.dp(context, 5f)
                }
            )
        }
        content.addView(modeRow)

        // Compact Adventure Currency & Power Strip
        val strip = UiTheme.card(context, p, 14f).apply { layoutParams = UiTheme.marginTop(context, 8f) }
        val sRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        sRow.addView(
            UiTheme.label(context, "⚡ ${snap.forageStamina}/${snap.maxForageStamina}  •  PWR ${loadout.totalPower}  •  Lv $foragingLv", 12f, p.textPrimary, bold = true, tabular = true),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )
        sRow.addView(UiTheme.label(context, "${snap.essenceDust} Dust  •  ${snap.bossTrophies} Trophy", 11f, p.coin, bold = true, tabular = true))
        strip.addView(sRow)
        content.addView(strip)

        when (activeMode) {
            SubMode.TRAIL -> renderTrailMode(snap, p, foragingLv)
            SubMode.BOSS -> renderBossMode(snap, p, foragingLv)
            SubMode.SHOP -> renderShopMode(snap, p, foragingLv)
            SubMode.ARMORY -> renderArmoryMode(snap, p, foragingLv)
        }
    }

    private fun renderTrailMode(snap: GameSnapshot, p: Palette, foragingLv: Int) {
        val canvasCard = UiTheme.card(context, p, 20f).apply {
            layoutParams = UiTheme.marginTop(context, 10f)
            val pad = UiTheme.dp(context, 10f)
            setPadding(pad, pad, pad, pad)
        }
        (forageCanvas.parent as? LinearLayout)?.removeView(forageCanvas)
        forageCanvas.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, UiTheme.dp(context, 250f))
        canvasCard.addView(forageCanvas)

        val canAfford = snap.forageStamina >= snap.selectedBiome.staminaCost
        val btnRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = UiTheme.marginTop(context, 10f)
        }
        trailStartBtn = UiTheme.pillButton(
            context,
            if (canAfford) "Start Wild Trail (${snap.selectedBiome.staminaCost} ⚡)" else "Low Stamina — Rest/Meal",
            if (canAfford) p.positive else p.surfaceHigh,
            if (canAfford) UiTheme.onAccent(p) else p.textSecondary,
            if (canAfford) Color.TRANSPARENT else p.stroke,
            13f
        ) {
            if (!canAfford) {
                onNavigateTab(0); return@pillButton
            }
            SoundEngine.playPurr()
            forageCanvas.startExpedition()
            trailStartBtn?.isEnabled = false
            trailStartBtn?.alpha = 0.5f
            trailStopBtn?.visibility = View.VISIBLE
        }
        btnRow.addView(trailStartBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        trailStopBtn = UiTheme.pillButton(context, "End Run", p.surfaceHigh, p.textPrimary, p.stroke, 12.5f) {
            forageCanvas.stopExpeditionEarly()
        }.apply { visibility = View.GONE }
        btnRow.addView(trailStopBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            leftMargin = UiTheme.dp(context, 8f)
        })
        canvasCard.addView(btnRow)
        content.addView(canvasCard)

        lastTrailResult?.let { res ->
            val card = UiTheme.card(context, p, 16f, high = true).apply { layoutParams = UiTheme.marginTop(context, 10f) }
            if (res.retreated) {
                card.addView(UiTheme.label(context, "Retreated Empty-Handed", 14f, p.warning, bold = true))
                card.addView(UiTheme.label(context, "Tap finds to gather loot — AFK runs award zero coins & XP.", 11.5f, p.textSecondary))
            } else {
                val head = if (res.leveledUpTo != null) "LEVEL UP! Foraging Lv ${res.leveledUpTo}!" else "Trail Haul • ${res.biome.displayName}"
                card.addView(UiTheme.label(context, head, 14f, if (res.leveledUpTo != null) p.positive else p.coin, bold = true))
                val parts = mutableListOf("+${GameMath.formatCompact(res.coinsEarned)}c", "+${res.dustEarned} Dust", "+${res.xpEarned} XP", "${res.nodesHit} finds (×${res.maxCombo})")
                if (res.shardsEarned > 0L) parts.add("+${res.shardsEarned}s")
                if (res.baitEarned > 0L) parts.add("+${res.baitEarned} Bait")
                if (res.catalystsEarned > 0L) parts.add("+${res.catalystsEarned} Cat.")
                card.addView(UiTheme.label(context, parts.joinToString(" • "), 12f, p.textPrimary))
                if (res.hazardsHit > 0) card.addView(UiTheme.label(context, "Thorns hit: ${res.hazardsHit} (streak broken)", 11f, p.negative))
                res.foundCat?.let { f ->
                    card.addView(UiTheme.label(context, "Stray Joined: ${f.traits.rarity.displayName} ${f.traits.displayName}!", 12.5f, p.accent, bold = true))
                }
            }
            content.addView(card)
        }

        // Biome selector
        val bioCard = UiTheme.card(context, p).apply { layoutParams = UiTheme.marginTop(context, 10f) }
        bioCard.addView(RibbonHeaderView(context, "EXPEDITION BIOMES", "Higher tiers yield Shards, Dust & Catalysts", p.positive, p))
        for (b in ForageBiome.entries) {
            val unlocked = foragingLv >= b.reqForagingLevel
            val sel = snap.selectedBiome == b
            val row = UiTheme.card(context, p, 14f, high = sel).apply {
                layoutParams = UiTheme.marginTop(context, 8f)
                alpha = if (unlocked) 1f else 0.58f
                setOnClickListener {
                    if (unlocked) { SoundEngine.playTap(); controller.setSelectedBiome(b) }
                }
            }
            val top = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            top.addView(UiTheme.label(context, if (unlocked) b.displayName else "🔒 ${b.displayName} (Lv ${b.reqForagingLevel})", 13f, p.textPrimary, bold = true), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            top.addView(UiTheme.label(context, if (sel) "SELECTED" else "${b.staminaCost} ⚡", 11f, if (sel) p.positive else p.textSecondary, bold = true))
            row.addView(top)
            row.addView(UiTheme.label(context, "${b.baseCoinsPerNode}c/node • ${b.xpPerNode} XP • ${b.shardChanceBps / 100}% Shard • ${b.baitChanceBps / 100}% Bait", 11f, p.textSecondary))
            bioCard.addView(row)
        }
        content.addView(bioCard)
    }

    private fun renderBossMode(snap: GameSnapshot, p: Palette, foragingLv: Int) {
        val log = snap.bossLog(selectedBoss)
        val diff = snap.selectedBossDiff
        val lead = snap.leadCompanion()
        val prof = BossCombatMath.buildProfile(
            selectedBoss, diff, lead, snap.loadout, snap.activeFood, snap.ascensionStars,
            whetstoneActive = snap.whetstoneCharges > 0
        )
        val isFeatured = snap.featuredBoss == selectedBoss
        val diffUnlocked = log.isDifficultyUnlocked(diff)
        val biomeUnlocked = foragingLv >= selectedBoss.biome.reqForagingLevel
        val canFight = biomeUnlocked && diffUnlocked && snap.forageStamina >= diff.staminaCost

        // Boss Arena Stage
        val arenaCard = UiTheme.card(context, p, 20f).apply {
            layoutParams = UiTheme.marginTop(context, 10f)
            val pad = UiTheme.dp(context, 10f)
            setPadding(pad, pad, pad, pad)
        }
        (bossCanvas.parent as? LinearLayout)?.removeView(bossCanvas)
        bossCanvas.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, UiTheme.dp(context, 255f))
        arenaCard.addView(bossCanvas)

        // Combat Stats & Weakness Preview
        val buffParts = mutableListOf<String>()
        if (isFeatured) buffParts.add("★ BOUNTY +50%")
        if (snap.whetstoneCharges > 0) buffParts.add("⚔ Tonic (${snap.whetstoneCharges})")
        if (snap.incenseCharges > 0) buffParts.add("✦ Incense (${snap.incenseCharges})")
        if (buffParts.isNotEmpty()) {
            arenaCard.addView(
                UiTheme.label(context, buffParts.joinToString("  •  "), 11f, p.coin, bold = true)
                    .apply { layoutParams = UiTheme.marginTop(context, 6f); gravity = Gravity.CENTER }
            )
        }
        arenaCard.addView(
            UiTheme.label(
                context,
                "${prof.elementalLabel}  •  ATK ${prof.baseHitDmg}  •  HP ${prof.playerMaxHp}  •  DEF ${prof.playerDef}  •  Crit ${prof.critChanceBps / 100}%",
                11f, if (prof.elementalStrong) p.positive else p.textSecondary, bold = prof.elementalStrong
            ).apply { layoutParams = UiTheme.marginTop(context, 6f); gravity = Gravity.CENTER }
        )

        // Live Battle Controls (shown during fight, includes Retreat safety!)
        val fightControls = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = UiTheme.marginTop(context, 8f)
            visibility = View.GONE
        }
        bossParryBtn = UiTheme.pillButton(context, "🛡 PARRY", 0xFF38BDF8.toInt(), Color.WHITE, sizeSp = 11.5f) {
            bossCanvas.triggerGuardOrParry()
        }
        bossBurstBtn = UiTheme.pillButton(context, "Burst...", 0xFFC084FC.toInt(), Color.WHITE, sizeSp = 11.5f) {
            bossCanvas.triggerSpecialBurst()
        }.apply { alpha = 0.45f; isEnabled = false }
        val retreatBtn = UiTheme.pillButton(context, "Retreat", p.surfaceHigh, p.negative, p.stroke, 11f) {
            bossCanvas.retreatEarly()
        }
        fightControls.addView(bossParryBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.2f).apply { rightMargin = UiTheme.dp(context, 4f) })
        fightControls.addView(bossBurstBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.2f).apply { leftMargin = UiTheme.dp(context, 4f); rightMargin = UiTheme.dp(context, 4f) })
        fightControls.addView(retreatBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        arenaCard.addView(fightControls)

        val btnLabel = when {
            !biomeUnlocked -> "Req Foraging Lv ${selectedBoss.biome.reqForagingLevel}"
            !diffUnlocked -> "Clear prev tier ${diff.reqPrevClears}× to unlock"
            snap.forageStamina < diff.staminaCost -> "Need ${diff.staminaCost} ⚡ Stamina"
            else -> "Challenge ${selectedBoss.bossName} (${diff.staminaCost} ⚡)"
        }
        bossStartBtn = UiTheme.pillButton(
            context, btnLabel,
            if (canFight) p.accent else p.surfaceHigh,
            if (canFight) UiTheme.onAccent(p) else p.textSecondary,
            if (canFight) Color.TRANSPARENT else p.stroke,
            13f
        ) {
            if (!canFight) return@pillButton
            SoundEngine.playPurr()
            bossCanvas.startBattle(prof)
            bossStartBtn?.visibility = View.GONE
            fightControls.visibility = View.VISIBLE
        }.apply { layoutParams = UiTheme.marginTop(context, 8f) }
        arenaCard.addView(bossStartBtn)
        content.addView(arenaCard)

        // Post-Fight Chest / Defeat Banner
        lastBossResult?.let { res ->
            val card = UiTheme.card(context, p, 16f, high = true).apply { layoutParams = UiTheme.marginTop(context, 10f) }
            if (res.victory) {
                card.addView(UiTheme.label(context, "★ GUARDIAN CHEST • ${res.boss.bossName} [${res.difficulty.displayName}]", 13.5f, p.positive, bold = true))
                val pb = if (res.isNewPersonalBest) " • NEW PB!" else ""
                card.addView(UiTheme.label(context, "Time ${res.durationMs / 1000}.${(res.durationMs % 1000) / 100}s$pb  •  ${res.parries} Parries  •  ${res.crits} Crits", 11.5f, p.textSecondary))
                val parts = mutableListOf("+${GameMath.formatCompact(res.coinsEarned)}c", "+${res.trophiesEarned} Trophy", "+${res.dustEarned} Dust", "+${res.shardsEarned}s", "+${res.xpEarned} XP")
                if (res.catalystsEarned > 0L) parts.add("+${res.catalystsEarned} Cat.")
                card.addView(UiTheme.label(context, parts.joinToString(" • "), 12f, p.coin, bold = true))
                res.droppedUnique?.let { u ->
                    card.addView(UiTheme.label(context, "✦ SIGNATURE UNIQUE DROP: ${u.displayName} (${u.tier.badgeLabel})!", 13f, u.tier.colorArgb, bold = true).apply { layoutParams = UiTheme.marginTop(context, 4f) })
                }
            } else {
                card.addView(UiTheme.label(context, "Defeated — Your Gear Is Safe!", 14f, p.negative, bold = true))
                card.addView(UiTheme.label(context, res.tipText, 12f, p.textPrimary))
            }
            content.addView(card)
        }

        // Difficulty Selector (Normal / Fierce / Ascended / Mythic / Sovereign)
        val diffRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; layoutParams = UiTheme.marginTop(context, 10f) }
        BossDifficulty.entries.forEachIndexed { idx, d ->
            val unl = log.isDifficultyUnlocked(d)
            val shortLbl = when (d) {
                BossDifficulty.NORMAL -> "I Nrm"
                BossDifficulty.FIERCE -> "II Frc"
                BossDifficulty.ASCENDED -> "III Asc"
                BossDifficulty.MYTHIC -> "IV Myt"
                BossDifficulty.SOVEREIGN -> "V Sov"
            }
            diffRow.addView(
                UiTheme.chip(context, if (unl) shortLbl else "🔒${d.badge}", diff == d, p, d.colorArgb, compact = true) {
                    if (unl) { SoundEngine.playTap(); controller.setSelectedBossDiff(d) }
                }.apply { alpha = if (unl) 1f else 0.55f },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx > 0) leftMargin = UiTheme.dp(context, 3f)
                }
            )
        }
        content.addView(diffRow)

        // Boss Roster & Collection Log
        val logCard = UiTheme.card(context, p).apply { layoutParams = UiTheme.marginTop(context, 10f) }
        logCard.addView(RibbonHeaderView(context, "GUARDIAN COLLECTION LOG", "Defeat Bosses for Trophies & Signature Uniques", p.accent, p))
        for (b in GuardianBoss.entries) {
            val bl = snap.bossLog(b)
            val uniq = GearTemplate.uniqueForBoss(b)
            val weak = BossCombatMath.weaknessElement(b)
            val sel = b == selectedBoss
            val row = UiTheme.card(context, p, 14f, high = sel).apply {
                layoutParams = UiTheme.marginTop(context, 8f)
                setOnClickListener {
                    SoundEngine.playTap()
                    selectedBoss = b
                    lastSig = ""
                    render(snap, p)
                }
            }
            val top = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            val locked = foragingLv < b.biome.reqForagingLevel
            val bountyTag = if (snap.featuredBoss == b) "  ★ +50%" else ""
            top.addView(UiTheme.label(context, (if (locked) "🔒 ${b.bossName} (Lv ${b.biome.reqForagingLevel})" else b.bossName) + bountyTag, 13f, if (snap.featuredBoss == b) p.coin else if (sel) b.accentArgb else p.textPrimary, bold = true), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            top.addView(UiTheme.label(context, "KC ${bl.totalKills}" + if (bl.bestTimeMs > 0) " • PB ${bl.bestTimeMs / 1000}s" else "", 11f, p.textSecondary, bold = true, tabular = true))
            row.addView(top)
            row.addView(UiTheme.label(context, "Weak: ${weak.badge} ${weak.displayName}  •  Unique: ${uniq.displayName} ${if (bl.uniqueUnlocked) "✓" else "(Pity ${bl.dryStreak}/${BossCombatMath.UNIQUE_DRY_PITY})"}", 11f, if (bl.uniqueUnlocked) p.positive else p.textSecondary))
            logCard.addView(row)
        }
        content.addView(logCard)
    }

    private fun renderShopMode(snap: GameSnapshot, p: Palette, foragingLv: Int) {
        val loadout = snap.loadout

        // Tactical Consumable Elixirs (Active Coin Sinks!)
        val elixCard = UiTheme.card(context, p).apply { layoutParams = UiTheme.marginTop(context, 10f) }
        elixCard.addView(RibbonHeaderView(context, "TACTICAL ELIXIRS", "Active buffs for Trails & Guardian Bosses", p.accent, p))
        for (elix in ShopElixir.entries) {
            val activeCharges = when (elix) {
                ShopElixir.WHETSTONE_TONIC -> snap.whetstoneCharges
                ShopElixir.GILDED_INCENSE -> snap.incenseCharges
                ShopElixir.SUNLIT_BREW -> 0
            }
            val canBuy = snap.coins >= elix.costCoins && snap.shards >= elix.costShards &&
                (elix != ShopElixir.SUNLIT_BREW || snap.forageStamina < snap.maxForageStamina)
            val row = UiTheme.card(context, p, 14f, high = activeCharges > 0).apply { layoutParams = UiTheme.marginTop(context, 8f) }
            val top = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            val badge = if (activeCharges > 0) " (${activeCharges} left)" else ""
            top.addView(UiTheme.label(context, "${elix.displayName}$badge", 13f, elix.accentArgb, bold = true), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            top.addView(
                UiTheme.pillButton(
                    context,
                    "${GameMath.formatCompact(elix.costCoins)}c + ${elix.costShards}s",
                    if (canBuy) elix.accentArgb else p.surfaceHigh,
                    if (canBuy) UiTheme.onAccent(p) else p.textSecondary,
                    if (canBuy) Color.TRANSPARENT else p.stroke,
                    11f,
                    compact = true
                ) {
                    if (canBuy) { SoundEngine.playLevelUp(); controller.buyElixir(elix) }
                }
            )
            row.addView(top)
            row.addView(UiTheme.label(context, elix.effectText, 11f, p.textSecondary))
            elixCard.addView(row)
        }
        content.addView(elixCard)

        // Tiered Filter Chips (All, T1..T6)
        val tRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; layoutParams = UiTheme.marginTop(context, 10f) }
        tRow.addView(UiTheme.chip(context, "All", selectedTierFilter == null, p, p.accent, compact = true) {
            selectedTierFilter = null; lastSig = ""; render(snap, p)
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        ItemTier.entries.forEach { t ->
            tRow.addView(UiTheme.chip(context, t.badgeLabel, selectedTierFilter == t, p, t.colorArgb, compact = true) {
                selectedTierFilter = t; lastSig = ""; render(snap, p)
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { leftMargin = UiTheme.dp(context, 3f) })
        }
        content.addView(tRow)

        // Slot Filter Chips
        val fRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; layoutParams = UiTheme.marginTop(context, 6f) }
        fRow.addView(UiTheme.chip(context, "All", selectedSlotFilter == null, p, p.accent, compact = true) {
            selectedSlotFilter = null; lastSig = ""; render(snap, p)
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        GearSlot.entries.forEach { s ->
            fRow.addView(UiTheme.chip(context, s.shortName, selectedSlotFilter == s, p, p.accent, compact = true) {
                selectedSlotFilter = s; lastSig = ""; render(snap, p)
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { leftMargin = UiTheme.dp(context, 3f) })
        }
        content.addView(fRow)

        // Tiered Purchasable Guild Armory Shop (T1 -> T6, instant buy w/ Coins + Shards!)
        val shopCard = UiTheme.card(context, p).apply { layoutParams = UiTheme.marginTop(context, 10f) }
        shopCard.addView(RibbonHeaderView(context, "GUILD ARMORY SHOP (T1 → T6)", "Instant purchase • Auto-equips if stronger", p.coin, p))
        val items = GearTemplate.shopItems().filter {
            (selectedSlotFilter == null || it.slot == selectedSlotFilter) &&
                (selectedTierFilter == null || it.tier == selectedTierFilter)
        }
        if (items.isEmpty()) {
            shopCard.addView(UiTheme.label(context, "No shop items match this filter.", 12f, p.textSecondary).apply { layoutParams = UiTheme.marginTop(context, 8f) })
        } else {
            for (bp in items) {
                val reqMet = foragingLv >= bp.tier.reqSkillLevel
                val canBuy = reqMet && snap.coins >= bp.craftCoins && snap.shards >= bp.craftShards
                val curEq = loadout.equipped[bp.slot]
                val delta = bp.baseStats.powerScore() - (curEq?.powerScore() ?: 0)
                val deltaStr = if (delta >= 0) "▲ +$delta PWR" else "▼ $delta PWR"
                val deltaCol = if (delta > 0) p.positive else if (delta < 0) p.warning else p.textSecondary
                val alreadyOwned = snap.gearInventory.any { it.template == bp }

                val row = UiTheme.card(context, p, 14f, high = delta > 0 && reqMet).apply {
                    layoutParams = UiTheme.marginTop(context, 8f)
                    alpha = if (reqMet) 1f else 0.6f
                }
                val top = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
                val ownTag = if (alreadyOwned) " ✓" else ""
                top.addView(UiTheme.label(context, "[${bp.tier.badgeLabel}] ${bp.displayName}$ownTag", 12.5f, bp.tier.colorArgb, bold = true), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                top.addView(UiTheme.label(context, deltaStr, 11f, deltaCol, bold = true, tabular = true))
                row.addView(top)
                row.addView(UiTheme.label(context, "${bp.slot.displayName} • ${bp.gearSet.displayName} Set", 10.5f, bp.gearSet.accentArgb, bold = true))
                row.addView(UiTheme.label(context, bp.baseStats.compactSummary(), 11f, p.textPrimary))
                val costTxt = buildString {
                    append("${GameMath.formatCompact(bp.craftCoins)}c")
                    if (bp.craftShards > 0L) append(" • ${bp.craftShards}s")
                }
                row.addView(
                    UiTheme.pillButton(
                        context,
                        if (reqMet) "Buy ($costTxt)" else "🔒 Req Foraging Lv ${bp.tier.reqSkillLevel}",
                        if (canBuy) bp.tier.colorArgb else p.surfaceHigh,
                        if (canBuy) UiTheme.onAccent(p) else p.textSecondary,
                        if (canBuy) Color.TRANSPARENT else p.stroke,
                        11f,
                        compact = true
                    ) {
                        if (canBuy) {
                            SoundEngine.playCoin()
                            controller.buyShopGear(bp) { UiTheme.celebrateHaptic(this) }
                        }
                    }.apply { layoutParams = UiTheme.marginTop(context, 6f) }
                )
                shopCard.addView(row)
            }
        }
        content.addView(shopCard)
    }

    private fun renderArmoryMode(snap: GameSnapshot, p: Palette, foragingLv: Int) {
        val loadout = snap.loadout

        // Equipped Paper-Doll Card
        val doll = UiTheme.card(context, p).apply { layoutParams = UiTheme.marginTop(context, 10f) }
        val headRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        headRow.addView(UiTheme.label(context, "EQUIPPED LOADOUT • PWR ${loadout.totalPower}", 13f, p.textPrimary, bold = true), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        headRow.addView(UiTheme.pillButton(context, "Auto-Equip", p.accent, UiTheme.onAccent(p), sizeSp = 11f, compact = true) {
            SoundEngine.playTap()
            controller.autoEquipBest()
        })
        doll.addView(headRow)

        val statsLine = loadout.totalStats.compactSummary()
        doll.addView(UiTheme.label(context, if (statsLine.isBlank()) "Equip gear to boost Combat & Sanctuary!" else statsLine, 11.5f, p.positive, bold = true).apply { layoutParams = UiTheme.marginTop(context, 4f) })
        if (loadout.activeSetBonuses.isNotEmpty()) {
            loadout.activeSetBonuses.forEach { (set, desc) ->
                doll.addView(UiTheme.label(context, "★ ${set.displayName} $desc", 11f, set.accentArgb, bold = true))
            }
        }

        GearSlot.entries.forEach { slot ->
            val eq = loadout.equipped[slot]
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = UiTheme.marginTop(context, 6f)
            }
            row.addView(UiTheme.label(context, slot.shortName.uppercase(), 10.5f, p.textSecondary, bold = true).apply { layoutParams = LinearLayout.LayoutParams(UiTheme.dp(context, 42f), LinearLayout.LayoutParams.WRAP_CONTENT) })
            if (eq != null) {
                row.addView(UiTheme.label(context, "[${eq.template.tier.badgeLabel}] ${eq.displayNameWithTemper()}", 12f, eq.template.tier.colorArgb, bold = true), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                row.addView(UiTheme.label(context, "PWR ${eq.powerScore()}", 11f, p.coin, bold = true, tabular = true))
            } else {
                row.addView(UiTheme.label(context, "Empty Slot — Craft below", 11.5f, p.textSecondary), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            }
            doll.addView(row)
        }
        content.addView(doll)

        // Slot Filter Chips
        val fRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; layoutParams = UiTheme.marginTop(context, 10f) }
        fRow.addView(UiTheme.chip(context, "All", selectedSlotFilter == null, p, p.accent, compact = true) { selectedSlotFilter = null; lastSig = ""; render(snap, p) }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        GearSlot.entries.forEach { s ->
            fRow.addView(UiTheme.chip(context, s.shortName, selectedSlotFilter == s, p, p.accent, compact = true) { selectedSlotFilter = s; lastSig = ""; render(snap, p) }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { leftMargin = UiTheme.dp(context, 4f) })
        }
        content.addView(fRow)

        // Owned Inventory (Equip / Temper +0..+5 / Salvage)
        val invCard = UiTheme.card(context, p).apply { layoutParams = UiTheme.marginTop(context, 10f) }
        val filteredInv = snap.gearInventory.filter { selectedSlotFilter == null || it.template.slot == selectedSlotFilter }
            .sortedWith(compareByDescending<OwnedGearItem> { it.isEquipped }.thenByDescending { it.powerScore() })
        invCard.addView(UiTheme.label(context, "YOUR ARMORY (${filteredInv.size})", 11f, p.textSecondary, bold = true))
        for (item in filteredInv) {
            val box = UiTheme.card(context, p, 14f, high = item.isEquipped).apply { layoutParams = UiTheme.marginTop(context, 8f) }
            val top = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            val tag = if (item.template.isUnique) "★ " else ""
            top.addView(UiTheme.label(context, "$tag[${item.template.tier.badgeLabel}] ${item.displayNameWithTemper()}", 13f, item.template.tier.colorArgb, bold = true), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            val eq = loadout.equipped[item.template.slot]
            val pwrTxt = if (!item.isEquipped && eq != null) {
                val d = item.powerScore() - eq.powerScore()
                if (d >= 0) "PWR ${item.powerScore()} (▲+$d)" else "PWR ${item.powerScore()} (▼$d)"
            } else {
                "PWR ${item.powerScore()}"
            }
            top.addView(UiTheme.label(context, pwrTxt, 11f, p.coin, bold = true, tabular = true))
            box.addView(top)
            box.addView(UiTheme.label(context, "${item.template.slot.shortName} • ${item.template.gearSet.displayName} • ${item.effectiveStats().compactSummary()}", 10.5f, p.textPrimary))

            val btnRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; layoutParams = UiTheme.marginTop(context, 6f) }
            if (!item.isEquipped) {
                btnRow.addView(UiTheme.pillButton(context, "Equip", p.positive, UiTheme.onAccent(p), sizeSp = 11f, compact = true) {
                    SoundEngine.playTap(); controller.equipGear(item.id)
                }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = UiTheme.dp(context, 4f) })
            } else {
                btnRow.addView(UiTheme.chip(context, "✓ Equipped", true, p, p.positive, compact = true) {}, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = UiTheme.dp(context, 4f) })
            }
            if (item.temperLevel < GearTemplate.MAX_TEMPER) {
                val cCost = item.temperCostCoins()
                val dCost = item.temperCostDust()
                val sCost = item.temperCostShards()
                val tCost = item.temperCostTrophies()
                val label = buildString {
                    append("+1 (${GameMath.formatCompact(cCost)}c • ${dCost}D")
                    if (sCost > 0) append(" • ${sCost}s")
                    if (tCost > 0) append(" • ${tCost}T")
                    append(")")
                }
                val canT = snap.coins >= cCost && snap.essenceDust >= dCost && snap.shards >= sCost && snap.bossTrophies >= tCost
                btnRow.addView(UiTheme.pillButton(context, label, if (canT) p.accent else p.surfaceHigh, if (canT) UiTheme.onAccent(p) else p.textSecondary, p.stroke, 10.5f, compact = true) {
                    SoundEngine.playFusion(); controller.temperGear(item.id)
                }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.8f))
            } else {
                btnRow.addView(UiTheme.chip(context, "MAX +${GearTemplate.MAX_TEMPER}", true, p, p.coin, compact = true) {}, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.2f))
            }
            if (!item.isEquipped) {
                btnRow.addView(UiTheme.pillButton(context, "Salvage", p.surfaceHigh, p.negative, p.stroke, 10.5f, compact = true) {
                    SoundEngine.playTap(); controller.salvageGear(item.id)
                }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { leftMargin = UiTheme.dp(context, 4f) })
            }
            box.addView(btnRow)
            invCard.addView(box)
        }
        content.addView(invCard)

        // Forge Blueprints (Craftable & Boss Signature Uniques)
        val forgeCard = UiTheme.card(context, p).apply { layoutParams = UiTheme.marginTop(context, 10f) }
        forgeCard.addView(RibbonHeaderView(context, "FORGE BLUEPRINTS & UNIQUES", "Craft with Dust & Boss Trophies (see Shop for instant gear!)", p.coin, p))
        val blueprints = GearTemplate.forgeBlueprints().filter { selectedSlotFilter == null || it.slot == selectedSlotFilter }
        for (bp in blueprints) {
            val reqMet = foragingLv >= bp.tier.reqSkillLevel
            val canCraft = reqMet && snap.coins >= bp.craftCoins && snap.shards >= bp.craftShards &&
                snap.essenceDust >= bp.craftDust && snap.bossTrophies >= bp.craftTrophies
            val row = UiTheme.card(context, p, 14f, high = false).apply {
                layoutParams = UiTheme.marginTop(context, 8f)
                alpha = if (reqMet) 1f else 0.58f
            }
            val top = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            val prefix = if (bp.isUnique) "★ " else ""
            top.addView(UiTheme.label(context, "$prefix[${bp.tier.badgeLabel}] ${bp.displayName}", 12.5f, bp.tier.colorArgb, bold = true), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            top.addView(UiTheme.label(context, "${bp.slot.shortName} • ${bp.gearSet.displayName}", 10.5f, p.textSecondary))
            row.addView(top)
            row.addView(UiTheme.label(context, bp.baseStats.compactSummary(), 11f, p.textPrimary))
            row.addView(UiTheme.label(context, bp.loreNote, 10.5f, p.textSecondary))
            val costTxt = buildString {
                append("${GameMath.formatCompact(bp.craftCoins)}c")
                if (bp.craftShards > 0L) append(" • ${bp.craftShards}s")
                if (bp.craftDust > 0L) append(" • ${bp.craftDust}D")
                if (bp.craftTrophies > 0L) append(" • ${bp.craftTrophies} Trophy")
            }
            row.addView(
                UiTheme.pillButton(
                    context,
                    if (reqMet) "Forge ($costTxt)" else "🔒 Req Foraging Lv ${bp.tier.reqSkillLevel}",
                    if (canCraft) bp.tier.colorArgb else p.surfaceHigh,
                    if (canCraft) UiTheme.onAccent(p) else p.textSecondary,
                    if (canCraft) Color.TRANSPARENT else p.stroke,
                    11f,
                    compact = true
                ) {
                    if (canCraft) {
                        SoundEngine.playFusion()
                        controller.craftGear(bp) { UiTheme.celebrateHaptic(this) }
                    }
                }.apply { layoutParams = UiTheme.marginTop(context, 6f) }
            )
            forgeCard.addView(row)
        }
        content.addView(forgeCard)
    }
}
