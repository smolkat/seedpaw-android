package com.smolkat.seedpaw.ui

import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import com.smolkat.seedpaw.EditionConfig
import com.smolkat.seedpaw.core.CatEntity
import com.smolkat.seedpaw.core.FoodTier
import com.smolkat.seedpaw.core.GameMath
import com.smolkat.seedpaw.core.GameSnapshot
import com.smolkat.seedpaw.core.SkillMath
import com.smolkat.seedpaw.core.SkillType
import com.smolkat.seedpaw.core.ToyItem
import com.smolkat.seedpaw.data.GameController

/**
 * Uncluttered Sanctuary Home screen with progressive disclosure:
 * - New players (Stage 0..3) see a calm step-by-step guide instead of intimidating walls of metrics.
 * - Unlockable SanctuaryRoom themes visually upgrade the cozy 60fps habitat canvas.
 */
class HabitatTab(
    private val context: Context,
    private val controller: GameController,
    private val onBanner: (String, Boolean) -> Unit,
    private val onNavigateTab: (Int) -> Unit
) : ScrollView(context) {

    private enum class RosterFilter(val label: String) {
        ALL("All"),
        HABITAT("Active"),
        BENCH("Bench"),
        LISTED("Listed")
    }

    private enum class RosterSort(val label: String) {
        YIELD("Sort: Yield"),
        RARITY("Sort: Rarity"),
        NAME("Sort: Name")
    }

    private val content = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        val pad = UiTheme.dp(context, 14f)
        setPadding(pad, UiTheme.dp(context, 8f), pad, UiTheme.dp(context, 18f))
    }

    private val habitatCanvas = HabitatCanvasView(context)
    private var rosterFilter = RosterFilter.ALL
    private var rosterSort = RosterSort.YIELD
    private var lastSignature = ""
    private var currentPalette: Palette = UiTheme.resolve(context, com.smolkat.seedpaw.core.ThemeMode.DARK)
    private var lastSnap: GameSnapshot? = null
    private var foodCardRef: View? = null

    init {
        isVerticalScrollBarEnabled = false
        habitatCanvas.onCatPetted = { cat ->
            controller.collectPurrGift { coins, gotBait ->
                if (coins > 0L) {
                    SoundEngine.playPurr()
                    val baitTxt = if (gotBait) " +1 Bait!" else ""
                    habitatCanvas.showFloatingText(
                        "+${GameMath.formatCompact(coins)}c  •  +25 XP$baitTxt",
                        currentPalette.positive
                    )
                    onBanner("${cat.traits.displayName} purred! +${GameMath.formatCompact(coins)}c$baitTxt ♥", gotBait)
                } else {
                    SoundEngine.playTap()
                    habitatCanvas.showFloatingText("Resting ♥", currentPalette.textSecondary)
                    onBanner("${cat.traits.displayName} purred! ♥ (double-tap to inspect)", false)
                }
            }
        }
        habitatCanvas.onCatDoubleTapped = { cat ->
            Dialogs.showCatDetail(context, cat, controller, currentPalette)
        }
        habitatCanvas.onBowlTapped = {
            foodCardRef?.let { card -> smoothScrollTo(0, card.top) }
        }
        addView(content)
    }

    fun render(snap: GameSnapshot, p: Palette) {
        currentPalette = p
        lastSnap = snap
        habitatCanvas.palette = p
        habitatCanvas.visitingCats = snap.cats
        habitatCanvas.activeFood = snap.activeFood
        habitatCanvas.ownedToys = snap.ownedToys
        habitatCanvas.partyActive = snap.partyRemainingMinutes > 0
        habitatCanvas.roomTheme = snap.sanctuaryRoom

        val sig = buildString {
            append(snap.themeMode.name).append('|')
            append(snap.tutorialStage).append('|')
            append(snap.skillLevel(SkillType.CARETAKING)).append('|')
            append(snap.claimedChapters.size).append('|')
            append(snap.totalScouts).append('|').append(snap.bossesCalmed).append('|')
            append(snap.totalGearRanks).append('|').append(snap.ascensionStars).append('|')
            append(snap.essenceDust).append('|').append(snap.bossTrophies).append('|')
            append(snap.contracts.joinToString(",") { "${it.slot}:${it.kind}:${it.progress}:${it.target}:${it.claimed}" }).append('|')
            append(snap.completedQuests.size).append('/').append(snap.claimedQuests.size).append('|')
            append(snap.forageStamina).append('|')
            append(snap.coins).append('|').append(snap.shards).append('|')
            append(snap.activeFood?.name).append(':').append(snap.foodRemainingMinutes).append('|')
            append(snap.ownedToys.size).append('|').append(snap.extraHabitatSlots).append('|')
            append(snap.purrEnergy).append('/').append(snap.maxPurrEnergy).append('|')
            append(snap.partyRemainingMinutes).append('|').append(snap.harmonyBonusBps).append('|')
            append(snap.cats.joinToString(",") { "${it.id}:${it.isListed}:${it.inHabitat}:${it.isSandbox}" }).append('|')
            append(snap.pendingOfflineReport != null).append('|')
            append(snap.totalYieldPerMin).append('|')
            append(rosterFilter.name).append('|').append(rosterSort.name)
        }
        if (sig == lastSignature) return
        lastSignature = sig

        content.removeAllViews()

        // 1. Offline Welcome Report (if player was away)
        snap.pendingOfflineReport?.let { rep ->
            val banner = UiTheme.card(context, p, 18f, high = true).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = UiTheme.dp(context, 10f) }
            }
            banner.addView(UiTheme.label(context, "WELCOME BACK!", 12f, p.positive, bold = true))
            val parts = mutableListOf("+${GameMath.formatCoins(rep.coinsEarned)} Coins")
            if (rep.shardsEarned > 0L) parts.add("+${rep.shardsEarned} Shards")
            if (rep.baitFound > 0L) parts.add("+${rep.baitFound} Bait")
            banner.addView(UiTheme.label(context, "Your cats gathered ${parts.joinToString(" • ")} while away!", 13.5f, p.textPrimary, bold = true))
            banner.addView(
                UiTheme.pillButton(context, "Claim Rewards", p.positive, UiTheme.onAccent(p), sizeSp = 13f) {
                    SoundEngine.playCoin()
                    UiTheme.celebrateHaptic(this)
                    controller.claimOfflineReward()
                }.apply { layoutParams = UiTheme.marginTop(context, 8f) }
            )
            content.addView(banner)
        }

        // 2. Cozy Animated Sanctuary Canvas
        (habitatCanvas.parent as? LinearLayout)?.removeView(habitatCanvas)
        habitatCanvas.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            UiTheme.dp(context, 232f)
        )
        content.addView(habitatCanvas)

        // 3. Calm Step-by-Step Onboarding (Stages 0..3) OR Clean Sanctuary Bar (Stage 4+)
        val careLv = snap.skillLevel(SkillType.CARETAKING)
        if (snap.tutorialStage < 4) {
            content.addView(buildTutorialCard(snap, p))
        } else {
            val statusCard = UiTheme.card(context, p, 18f).apply {
                layoutParams = UiTheme.marginTop(context, 10f)
            }
            val top = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val roomCol = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            val careCrest = SkillCrestView(context, SkillType.CARETAKING).apply {
                layoutParams = LinearLayout.LayoutParams(UiTheme.dp(context, 34f), UiTheme.dp(context, 34f)).apply {
                    rightMargin = UiTheme.dp(context, 10f)
                }
            }
            top.addView(careCrest)
            roomCol.addView(UiTheme.label(context, "${snap.sanctuaryRoom.title} • Caretaking Lv $careLv", 14.5f, p.textPrimary, bold = true))
            val shownYpm = if (snap.partyRemainingMinutes > 0) snap.totalYieldPerMin * 2L else snap.totalYieldPerMin
            val harmonyPct = snap.harmonyBonusBps / 100
            val infoLine = buildString {
                append("+${GameMath.formatCompact(shownYpm)}c/min")
                append(" • ♥ ${snap.purrEnergy}/${snap.maxPurrEnergy}")
                append(" • ⚡ ${snap.forageStamina}/${snap.maxForageStamina}")
                if (snap.ascensionStars > 0) append(" • ★${snap.ascensionStars}")
                if (harmonyPct > 0) append(" • +$harmonyPct% Elem")
            }
            roomCol.addView(UiTheme.label(context, infoLine, 11.5f, p.textSecondary))
            top.addView(roomCol)

            if (snap.partyRemainingMinutes > 0) {
                top.addView(UiTheme.chip(context, "2× ${snap.partyRemainingMinutes}m", true, p, p.positive, compact = true) {})
            } else {
                val rushCoins = GameMath.PARTY_COST_COINS
                val rushShards = GameMath.PARTY_COST_SHARDS
                val canRush = snap.coins >= rushCoins && snap.shards >= rushShards
                top.addView(
                    UiTheme.pillButton(
                        context,
                        "2× Rush (${rushShards}s)",
                        if (canRush) p.shard else p.surfaceHigh,
                        if (canRush) UiTheme.onAccent(p) else p.textSecondary,
                        if (canRush) Color.TRANSPARENT else p.stroke,
                        11f
                    ) {
                        SoundEngine.playLevelUp()
                        controller.activateCatnipParty { UiTheme.celebrateHaptic(this) }
                    }
                )
            }
            statusCard.addView(top)

            val nextRoomUnlock = SkillMath.nextUnlock(SkillType.CARETAKING, careLv)
            if (nextRoomUnlock != null) {
                statusCard.addView(
                    UiTheme.label(
                        context,
                        "Next Room/Perk: Lv ${nextRoomUnlock.level} ${nextRoomUnlock.title} — ${nextRoomUnlock.desc}",
                        11f,
                        p.accent
                    ).apply { layoutParams = UiTheme.marginTop(context, 6f) }
                )
            }
            content.addView(statusCard)

            // Active Chronicle Chapter Card
            val currentChapter = com.smolkat.seedpaw.core.SanctuaryChapter.entries.firstOrNull { !snap.claimedChapters.contains(it) }
            if (currentChapter != null) {
                val ready = currentChapter.isCompleted(snap)
                val chapCard = UiTheme.card(context, p, 18f, high = ready).apply {
                    layoutParams = UiTheme.marginTop(context, 10f)
                }
                val chRow = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                chRow.addView(
                    ItemEmblemView(context, ItemEmblemView.EmblemKind.RELIC).apply {
                        layoutParams = LinearLayout.LayoutParams(UiTheme.dp(context, 34f), UiTheme.dp(context, 34f)).apply {
                            rightMargin = UiTheme.dp(context, 10f)
                        }
                    }
                )
                val chCol = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }
                chCol.addView(UiTheme.label(context, "${currentChapter.chapterNum} • ${currentChapter.title}", 13f, p.textPrimary, bold = true))
                chCol.addView(UiTheme.label(context, "${currentChapter.goalSummary} (${currentChapter.progressLabel(snap)})", 11f, if (ready) p.positive else p.textSecondary, bold = ready))
                chRow.addView(chCol)
                if (ready) {
                    chRow.addView(
                        UiTheme.pillButton(context, "✦ Claim Relic", p.positive, UiTheme.onAccent(p), sizeSp = 11.5f) {
                            controller.claimChapter(currentChapter) {
                                SoundEngine.playLevelUp()
                                UiTheme.celebrateHaptic(this)
                            }
                        }
                    )
                } else {
                    chRow.addView(
                        UiTheme.chip(context, "All Chapters", false, p, p.accent, compact = true) {
                            onNavigateTab(4)
                        }
                    )
                }
                chapCard.addView(chRow)
                content.addView(chapCard)
            }

            // Active Starter Quests (now visible!)
            val openStarter = com.smolkat.seedpaw.core.StarterQuest.entries.filter { !snap.claimedQuests.contains(it) }
            if (openStarter.isNotEmpty()) {
                val sqCard = UiTheme.card(context, p, 18f).apply { layoutParams = UiTheme.marginTop(context, 10f) }
                sqCard.addView(UiTheme.label(context, "STARTER GOALS (${snap.claimedQuests.size}/4)", 10.5f, p.accent, bold = true))
                for (q in openStarter.take(2)) {
                    val done = snap.completedQuests.contains(q)
                    val qRow = LinearLayout(context).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        layoutParams = UiTheme.marginTop(context, 6f)
                    }
                    val qCol = LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    }
                    qCol.addView(UiTheme.label(context, q.title, 12.5f, if (done) p.positive else p.textPrimary, bold = true))
                    qCol.addView(UiTheme.label(context, "${q.desc} • +${q.rewardCoins}c", 10.5f, p.textSecondary))
                    qRow.addView(qCol)
                    if (done) {
                        qRow.addView(UiTheme.pillButton(context, "Claim", p.positive, UiTheme.onAccent(p), sizeSp = 11f, compact = true) {
                            SoundEngine.playLevelUp(); controller.claimQuestReward(q)
                        })
                    }
                    sqCard.addView(qRow)
                }
                content.addView(sqCard)
            }

            // Rotating Guild Contract Mini-Quests
            if (snap.contracts.isNotEmpty()) {
                val ctCard = UiTheme.card(context, p, 18f).apply { layoutParams = UiTheme.marginTop(context, 10f) }
                ctCard.addView(UiTheme.label(context, "GUILD CONTRACTS (MINI-QUESTS)", 10.5f, p.coin, bold = true))
                for (ct in snap.contracts) {
                    val r = LinearLayout(context).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        layoutParams = UiTheme.marginTop(context, 7f)
                    }
                    val col = LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    }
                    col.addView(UiTheme.label(context, "[T${ct.tier}] ${ct.title} (${ct.progress}/${ct.target})", 12f, if (ct.isReady) p.positive else p.textPrimary, bold = true))
                    col.addView(UiTheme.label(context, ct.rewardSummary(), 10.5f, p.textSecondary))
                    r.addView(col)
                    if (ct.isReady) {
                        r.addView(UiTheme.pillButton(context, "Claim", p.positive, UiTheme.onAccent(p), sizeSp = 11f, compact = true) {
                            SoundEngine.playLevelUp(); controller.claimContract(ct.slot)
                        })
                    } else {
                        r.addView(UiTheme.chip(context, "Reroll", false, p, p.textSecondary, compact = true) {
                            SoundEngine.playTap(); controller.rerollContract(ct.slot)
                        })
                    }
                    ctCard.addView(r)
                }
                content.addView(ctCard)
            }
        }

        // Progressive disclosure:
        // Stage 0 shows only Sanctuary + Tutorial Step 1 so new players aren't overwhelmed!
        val showFood = EditionConfig.IS_PLAYTESTER || snap.tutorialStage >= 1
        val showDeepSanctuary = EditionConfig.IS_PLAYTESTER || snap.tutorialStage >= 3

        if (showFood) {
            val foodCard = UiTheme.card(context, p).apply { layoutParams = UiTheme.marginTop(context, 10f) }
            foodCardRef = foodCard
            val foodStatus = if (snap.activeFood != null) {
                "${snap.activeFood.displayName} • ${snap.foodRemainingMinutes}m (${snap.activeFood.buffSummary()})"
            } else {
                "Bowl empty — stock a meal for Yield, Luck, XP & Stamina!"
            }
            foodCard.addView(UiTheme.label(context, "TIERED FOOD BOWLS (⚡ ON LOW BOWL / UPGRADE)", 10.5f, p.textSecondary, bold = true))
            foodCard.addView(UiTheme.label(context, foodStatus, 12.5f, if (snap.activeFood != null) p.textPrimary else p.warning, bold = true))

            val row1 = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = UiTheme.marginTop(context, 8f)
            }
            val row2 = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = UiTheme.marginTop(context, 6f)
            }
            val row3 = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = UiTheme.marginTop(context, 6f)
            }
            FoodTier.entries.forEachIndexed { idx, tier ->
                val canAfford = snap.coins >= tier.costCoins
                val curF = snap.activeFood
                val givesStam = snap.foodRemainingMinutes <= 20 || (curF != null && tier.ordinal > curF.ordinal)
                val stamNote = if (givesStam) " +${tier.staminaGain}⚡" else ""
                val priceStr = if (tier.costCoins >= 10_000L) GameMath.formatCompact(tier.costCoins) else "${GameMath.formatCompact(tier.costCoins)}c"
                val btn = UiTheme.pillButton(
                    context,
                    "${tier.displayName} ($priceStr)\n+${tier.yieldBonusPct}%Y +${tier.rarityLuckBps / 100}%L$stamNote",
                    if (canAfford) p.surfaceHigh else p.surface,
                    if (canAfford) p.textPrimary else p.textSecondary,
                    p.stroke,
                    10.5f
                ) {
                    SoundEngine.playPurr()
                    controller.refillFood(tier) {
                        val txt = if (givesStam) "+${tier.staminaGain}⚡ • +${tier.yieldBonusPct}%Y" else "+${tier.yieldBonusPct}%Y Buff!"
                        habitatCanvas.showFloatingText(txt, p.positive)
                    }
                }.apply {
                    isSingleLine = false
                    maxLines = 2
                    ellipsize = null
                }
                val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx < 4 && idx % 2 == 1) leftMargin = UiTheme.dp(context, 6f)
                }
                when {
                    idx < 2 -> row1.addView(btn, lp)
                    idx < 4 -> row2.addView(btn, lp)
                    else -> row3.addView(btn, lp)
                }
            }
            foodCard.addView(row1)
            foodCard.addView(row2)
            foodCard.addView(row3)
            content.addView(foodCard)
        }

        if (showDeepSanctuary) {
            // Toys & Room Expansion
            val toyCard = UiTheme.card(context, p).apply { layoutParams = UiTheme.marginTop(context, 10f) }
            toyCard.addView(UiTheme.label(context, "SANCTUARY TOYS & ROOM SLOTS", 11f, p.textSecondary, bold = true))

            if (snap.extraHabitatSlots < GameMath.MAX_EXTRA_HABITAT_SLOTS) {
                val expCost = GameMath.habitatSlotUpgradeCost(snap.extraHabitatSlots)
                val expRow = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    layoutParams = UiTheme.marginTop(context, 8f)
                }
                val infoCol = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }
                infoCol.addView(UiTheme.label(context, "Expand Sanctuary (${snap.activeHabitatCount}/${snap.habitatCapacity} active)", 13f, p.textPrimary, bold = true))
                infoCol.addView(UiTheme.label(context, "Add +1 active cat slot", 11f, p.textSecondary))
                expRow.addView(infoCol)
                expRow.addView(
                    UiTheme.pillButton(
                        context,
                        "${GameMath.formatCompact(expCost)}c",
                        if (snap.coins >= expCost) p.accent else p.surfaceHigh,
                        if (snap.coins >= expCost) UiTheme.onAccent(p) else p.textSecondary,
                        if (snap.coins >= expCost) Color.TRANSPARENT else p.stroke,
                        11.5f
                    ) {
                        SoundEngine.playLevelUp()
                        controller.upgradeHabitatSlot { UiTheme.celebrateHaptic(this) }
                    }
                )
                toyCard.addView(expRow)
                toyCard.addView(UiTheme.divider(context, p).apply {
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, UiTheme.dp(context, 1f)).apply {
                        topMargin = UiTheme.dp(context, 8f)
                    }
                })
            }

            for (toy in ToyItem.entries) {
                val owned = snap.ownedToys.contains(toy)
                val canAfford = snap.coins >= toy.costCoins && snap.shards >= toy.costShards
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    layoutParams = UiTheme.marginTop(context, 8f)
                }
                val col = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }
                col.addView(UiTheme.label(context, toy.displayName, 13f, p.textPrimary, bold = true))
                col.addView(UiTheme.label(context, toy.bonusEffect, 11f, p.textSecondary))
                row.addView(col)
                if (owned) {
                    row.addView(UiTheme.chip(context, "Placed", true, p, p.positive, compact = true) {})
                } else {
                    val priceLabel = buildString {
                        append("${GameMath.formatCompact(toy.costCoins)}c")
                        if (toy.costShards > 0L) append(" + ${toy.costShards}s")
                    }
                    row.addView(
                        UiTheme.pillButton(
                            context,
                            priceLabel,
                            if (canAfford) p.coin else p.surfaceHigh,
                            if (canAfford) UiTheme.onAccent(p) else p.textSecondary,
                            if (canAfford) Color.TRANSPARENT else p.stroke,
                            11.5f
                        ) {
                            SoundEngine.playLevelUp()
                            controller.buyToy(toy) { UiTheme.celebrateHaptic(this) }
                        }
                    )
                }
                toyCard.addView(row)
            }
            content.addView(toyCard)

            // Full Cat Roster with Filter & Sort
            val rosterCard = UiTheme.card(context, p).apply { layoutParams = UiTheme.marginTop(context, 10f) }
            val rosterHeader = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            rosterHeader.addView(
                UiTheme.label(context, "YOUR CATS (${snap.cats.size})", 11f, p.textSecondary, bold = true),
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            )
            rosterHeader.addView(UiTheme.chip(context, rosterSort.label, true, p, p.accent, compact = true) {
                SoundEngine.playTap()
                val nextOrd = (rosterSort.ordinal + 1) % RosterSort.entries.size
                rosterSort = RosterSort.entries[nextOrd]
                lastSignature = ""
                lastSnap?.let { render(it, p) }
            })
            rosterCard.addView(rosterHeader)

            val filterScroll = HorizontalScrollView(context).apply {
                isHorizontalScrollBarEnabled = false
                layoutParams = UiTheme.marginTop(context, 8f)
            }
            val filterRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            for (rf in RosterFilter.entries) {
                val active = rf == rosterFilter
                val cView = UiTheme.chip(
                    context,
                    rf.label,
                    active,
                    p,
                    p.accent,
                    compact = true
                ) {
                    if (rosterFilter != rf) {
                        SoundEngine.playTap()
                        rosterFilter = rf
                        lastSignature = ""
                        lastSnap?.let { render(it, p) }
                    }
                }
                filterRow.addView(cView, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    rightMargin = UiTheme.dp(context, 6f)
                })
            }
            filterScroll.addView(filterRow)
            rosterCard.addView(filterScroll)

            val filtered = snap.cats.filter { c ->
                when (rosterFilter) {
                    RosterFilter.ALL -> true
                    RosterFilter.HABITAT -> !c.isListed && !c.isSandbox && c.inHabitat
                    RosterFilter.BENCH -> !c.isListed && !c.isSandbox && !c.inHabitat
                    RosterFilter.LISTED -> c.isListed
                }
            }
            val sorted = when (rosterSort) {
                RosterSort.YIELD -> filtered.sortedByDescending { it.traits.baseYieldPerMin }
                RosterSort.RARITY -> filtered.sortedByDescending { it.traits.rarity.ordinal }
                RosterSort.NAME -> filtered.sortedBy { it.traits.displayName }
            }

            if (sorted.isEmpty()) {
                rosterCard.addView(
                    UiTheme.label(context, "No cats match ${rosterFilter.label}.", 12f, p.textSecondary)
                        .apply { layoutParams = UiTheme.marginTop(context, 8f) }
                )
            } else {
                for (cat in sorted) {
                    rosterCard.addView(buildCatRow(cat, p))
                }
            }
            content.addView(rosterCard)
        }
    }

    private fun buildTutorialCard(snap: GameSnapshot, p: Palette): LinearLayout {
        val card = UiTheme.card(context, p, 18f, high = true).apply {
            layoutParams = UiTheme.marginTop(context, 10f)
        }
        val stepNum = snap.tutorialStage + 1
        card.addView(UiTheme.label(context, "GETTING STARTED • STEP $stepNum OF 4", 11f, p.accent, bold = true))
        when (snap.tutorialStage) {
            0 -> {
                card.addView(UiTheme.label(context, "Meet Your Cats", 16f, p.textPrimary, bold = true))
                card.addView(UiTheme.label(context, "Tap either cat in your cozy room above to pet them for Coins & Caretaking XP!", 12.5f, p.textSecondary))
            }
            1 -> {
                card.addView(UiTheme.label(context, "Stock the Food Bowl", 16f, p.textPrimary, bold = true))
                card.addView(UiTheme.label(context, "Refill your Food Bowl below! Full bowls give +25% yield and recharge ⚡ Forage Stamina.", 12.5f, p.textSecondary))
            }
            2 -> {
                card.addView(UiTheme.label(context, "Go Foraging!", 16f, p.textPrimary, bold = true))
                card.addView(UiTheme.label(context, "Foraging is open! Guide your cat across the Sunlit Meadow to catch loot & Bait.", 12.5f, p.textSecondary))
                card.addView(
                    UiTheme.pillButton(context, "Open Forage Expedition →", p.positive, UiTheme.onAccent(p), sizeSp = 13f) {
                        SoundEngine.playTap()
                        onNavigateTab(1)
                    }.apply { layoutParams = UiTheme.marginTop(context, 8f) }
                )
            }
            else -> {
                card.addView(UiTheme.label(context, "Scout a New Friend", 16f, p.textPrimary, bold = true))
                card.addView(UiTheme.label(context, "Open the Scout tab and spend a Bait Ticket to welcome a brand-new cat!", 12.5f, p.textSecondary))
                card.addView(
                    UiTheme.pillButton(context, "Open Scout Tab →", p.accent, UiTheme.onAccent(p), sizeSp = 13f) {
                        SoundEngine.playTap()
                        onNavigateTab(2)
                    }.apply { layoutParams = UiTheme.marginTop(context, 8f) }
                )
            }
        }
        return card
    }

    private fun buildCatRow(cat: CatEntity, p: Palette): LinearLayout {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = UiTheme.rippleBg(p.surfaceHigh, UiTheme.dp(context, 14f).toFloat(), p.stroke, UiTheme.dp(context, 1f).coerceAtLeast(1))
            val pad = UiTheme.dp(context, 9f)
            setPadding(pad, pad, pad, pad)
            layoutParams = UiTheme.marginTop(context, 8f)
            setOnClickListener {
                SoundEngine.playTap()
                Dialogs.showCatDetail(context, cat, controller, p)
            }
        }
        val avatar = CatCanvasView(context).apply {
            traits = cat.traits
            animateIdle = false
            layoutParams = LinearLayout.LayoutParams(UiTheme.dp(context, 48f), UiTheme.dp(context, 48f)).apply {
                rightMargin = UiTheme.dp(context, 10f)
            }
        }
        row.addView(avatar)

        val info = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        info.addView(UiTheme.label(context, cat.traits.displayName, 14f, p.textPrimary, bold = true))
        val statusTag = when {
            cat.isSandbox -> "Sandbox Clone"
            cat.isListed -> "On Exchange"
            cat.inHabitat -> "+${cat.traits.baseYieldPerMin}c/m • Active"
            else -> "+${cat.traits.baseYieldPerMin}c/m • Bench"
        }
        val el = cat.traits.pattern.element
        info.addView(UiTheme.label(context, "${cat.traits.rarity.tierTitle} ${cat.traits.rarity.displayName} • ${el.badge} ${el.displayName} • $statusTag", 11f, cat.traits.rarity.colorArgb, bold = true))
        info.addView(UiTheme.label(context, "${cat.traits.perk.displayName}: ${cat.traits.perk.scaledSummary(cat.traits.rarity)}", 10.5f, p.accent))
        row.addView(info)

        if (!cat.isSandbox && !cat.isListed) {
            row.addView(
                UiTheme.chip(
                    context,
                    if (cat.inHabitat) "Bench" else "Activate",
                    false,
                    p,
                    if (cat.inHabitat) p.textSecondary else p.positive,
                    compact = true
                ) {
                    SoundEngine.playTap()
                    controller.toggleCatHabitat(cat.id)
                }
            )
        }
        return row
    }
}
