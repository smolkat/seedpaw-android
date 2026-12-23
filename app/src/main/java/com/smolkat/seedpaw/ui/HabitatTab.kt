package com.smolkat.seedpaw.ui

import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import com.smolkat.seedpaw.EditionConfig
import com.smolkat.seedpaw.core.CatEntity
import com.smolkat.seedpaw.core.FoodTier
import com.smolkat.seedpaw.core.GameMath
import com.smolkat.seedpaw.core.GameSnapshot
import com.smolkat.seedpaw.core.Milestone
import com.smolkat.seedpaw.core.StarterQuest
import com.smolkat.seedpaw.core.ToyItem
import com.smolkat.seedpaw.data.GameController

class HabitatTab(
    private val context: Context,
    private val controller: GameController,
    private val onBanner: (String, Boolean) -> Unit,
    private val onNavigateTab: (Int) -> Unit
) : ScrollView(context) {
    private enum class RosterFilter(val label: String) {
        ALL("All"),
        HABITAT("Habitat"),
        BENCH("Bench"),
        LISTED("Listed")
    }

    private enum class RosterSort(val label: String) {
        YIELD("Yield ↓"),
        RARITY("Rarity ↓"),
        NEWEST("Newest")
    }

    private val content = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        val pad = UiTheme.dp(context, 14f)
        setPadding(pad, UiTheme.dp(context, 8f), pad, UiTheme.dp(context, 24f))
    }
    private val habitatCanvas = HabitatCanvasView(context)
    private var lastSignature = ""
    private var currentPalette: Palette = UiTheme.resolve(context, com.smolkat.seedpaw.core.ThemeMode.DARK)
    private var foodCardRef: View? = null

    private var rosterFilter = RosterFilter.ALL
    private var rosterSort = RosterSort.YIELD

    init {
        isVerticalScrollBarEnabled = false
        habitatCanvas.onCatPetted = { cat ->
            controller.collectPurrGift { coins, gotBait ->
                if (coins > 0L) {
                    val baitTxt = if (gotBait) " +1 Bait!" else ""
                    onBanner("${cat.traits.displayName} purred! +${GameMath.formatCompact(coins)}c$baitTxt ♥", gotBait)
                } else {
                    onBanner("${cat.traits.displayName} purred! ♥ (tap again to inspect)", false)
                }
            }
        }
        habitatCanvas.onCatDoubleTapped = { cat ->
            Dialogs.showCatDetail(context, cat, controller, currentPalette)
        }
        habitatCanvas.onBowlTapped = {
            foodCardRef?.let { card -> smoothScrollTo(0, card.top) }
            onBanner("Tap any bowl below to refill!", false)
        }
        addView(content)
    }

    fun render(snap: GameSnapshot, p: Palette) {
        currentPalette = p
        habitatCanvas.palette = p
        habitatCanvas.visitingCats = snap.cats
        habitatCanvas.activeFood = snap.activeFood
        habitatCanvas.ownedToys = snap.ownedToys
        habitatCanvas.partyActive = snap.partyRemainingMinutes > 0

        val readyMilestones = Milestone.entries.count {
            !snap.claimedMilestones.contains(it) && Dialogs.milestoneProgress(snap, it) >= it.target
        }

        val sig = buildString {
            append(snap.themeMode.name).append('|')
            append(snap.activeFood?.name ?: "none").append('|')
            append(snap.foodRemainingMinutes / 5).append('|')
            append(snap.ownedToys.size).append('|')
            append(snap.extraHabitatSlots).append('|')
            append(snap.habitatCapacity).append('|')
            append(snap.activeHabitatCount).append('|')
            append(snap.purrEnergy).append('|')
            append(snap.partyRemainingMinutes).append('|')
            append(snap.harmonyBonusBps).append('|')
            append(readyMilestones).append('/').append(snap.claimedMilestones.size).append('|')
            append(snap.cats.joinToString(",") { "${it.id}:${it.isListed}:${it.inHabitat}:${it.isSandbox}" }).append('|')
            append(snap.pendingOfflineReport != null).append('|')
            append(snap.totalYieldPerMin).append('|')
            append(snap.catdexStamps.size).append('|')
            append(snap.completedQuests.size).append('/').append(snap.claimedQuests.size).append('|')
            append(rosterFilter.name).append('|').append(rosterSort.name)
        }
        if (sig == lastSignature) return
        lastSignature = sig

        content.removeAllViews()

        // Offline reward banner if pending
        snap.pendingOfflineReport?.let { rep ->
            val banner = UiTheme.card(context, p, 18f, high = true).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = UiTheme.dp(context, 12f) }
            }
            val title = if (rep.clockTamperDetected) {
                "Welcome back! (clock clamped ${GameMath.formatDuration(rep.cappedSeconds)})"
            } else {
                "Welcome back! Away ${GameMath.formatDuration(rep.cappedSeconds)}"
            }
            banner.addView(UiTheme.label(context, title, 14f, p.textPrimary, bold = true))
            banner.addView(
                UiTheme.label(
                    context,
                    "${rep.visitorsCount} visitors left +${GameMath.formatCoins(rep.coinsEarned)} Coins" +
                        (if (rep.shardsEarned > 0) ", +${rep.shardsEarned} Shards" else "") +
                        (if (rep.baitFound > 0) ", +${rep.baitFound} Bait" else ""),
                    12.5f, p.positive, tabular = true
                )
            )
            banner.addView(UiTheme.pillButton(context, "Claim Offline Yield", p.positive, 0xFF0A1412.toInt()) {
                controller.claimOfflineReward { UiTheme.celebrateHaptic(this) }
            }.apply { layoutParams = UiTheme.marginTop(context, 8f) })
            content.addView(banner)
        }

        // Animated 60fps interactive habitat stage
        (habitatCanvas.parent as? LinearLayout)?.removeView(habitatCanvas)
        habitatCanvas.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            UiTheme.dp(context, 224f)
        )
        content.addView(habitatCanvas)
        content.addView(
            UiTheme.label(
                context,
                "Tap cats to pet (Purr ♥ ${snap.purrEnergy}/${snap.maxPurrEnergy}) • Double-tap to inspect",
                10.5f, p.textSecondary
            ).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                layoutParams = UiTheme.marginTop(context, 4f)
            }
        )

        // Appeal, passive yield & capacity summary strip
        val statsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = UiTheme.marginTop(context, 8f)
        }
        val effectiveYpm = if (snap.partyRemainingMinutes > 0) snap.totalYieldPerMin * 2L else snap.totalYieldPerMin
        val ypmColor = if (snap.partyRemainingMinutes > 0) p.positive else p.coin
        statsRow.addView(statTile("APPEAL", "${snap.habitatAppeal}", p.accent, p), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = UiTheme.dp(context, 5f) })
        statsRow.addView(statTile("YIELD / MIN", "+${GameMath.formatCompact(effectiveYpm)}", ypmColor, p), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { leftMargin = UiTheme.dp(context, 2f); rightMargin = UiTheme.dp(context, 2f) })
        statsRow.addView(statTile("HABITAT", "${snap.activeHabitatCount} / ${snap.habitatCapacity}", p.shard, p), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { leftMargin = UiTheme.dp(context, 5f) })
        content.addView(statsRow)

        // Active Play Boosters (Purr Hearts + Harmony + Catnip Rush 2x)
        val rushCard = UiTheme.card(context, p, 16f, high = true).apply { layoutParams = UiTheme.marginTop(context, 10f) }
        val rushTop = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val rushMeta = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val heartsStr = "♥".repeat(snap.purrEnergy) + "♡".repeat((snap.maxPurrEnergy - snap.purrEnergy).coerceAtLeast(0))
        rushMeta.addView(UiTheme.label(context, "Purr Hearts: $heartsStr  •  Harmony +${GameMath.formatBps(snap.harmonyBonusBps)}", 11.5f, p.textPrimary, bold = true))
        val rushSub = if (snap.partyRemainingMinutes > 0) {
            "🎉 Catnip Rush active: ${snap.partyRemainingMinutes}m left (2× Yield!)"
        } else {
            "Mix coat patterns for Harmony bonus • Activate 2× Rush"
        }
        rushMeta.addView(UiTheme.label(context, rushSub, 10.5f, if (snap.partyRemainingMinutes > 0) p.positive else p.textSecondary))
        rushTop.addView(rushMeta, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        if (snap.partyRemainingMinutes > 0) {
            rushTop.addView(UiTheme.label(context, "2× ON", 11.5f, p.positive, bold = true))
        } else {
            rushTop.addView(
                UiTheme.pillButton(
                    context,
                    "Rush (${GameMath.formatCompact(GameMath.PARTY_COST_COINS)}c+${GameMath.PARTY_COST_SHARDS}s)",
                    p.accentSoft, p.accent, UiTheme.withAlpha(p.accent, 140), 10.5f
                ) {
                    controller.activateCatnipParty { UiTheme.celebrateHaptic(this) }
                }
            )
        }
        rushCard.addView(rushTop)
        content.addView(rushCard)

        // Guided Tutorial Card (points straight to the current next step!)
        if (snap.claimedQuests.size < StarterQuest.entries.size) {
            val guideCard = UiTheme.card(context, p, 16f, high = true).apply { layoutParams = UiTheme.marginTop(context, 10f) }
            val top = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            top.addView(
                UiTheme.label(context, "GUIDE • STEP ${snap.claimedQuests.size + 1}/${StarterQuest.entries.size}", 11f, p.accent, bold = true),
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            )
            top.addView(UiTheme.label(context, "${snap.claimedQuests.size} / ${StarterQuest.entries.size} done", 10.5f, p.textSecondary, tabular = true))
            guideCard.addView(top)
            guideCard.addView(ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
                max = StarterQuest.entries.size
                progress = snap.claimedQuests.size
                progressTintList = android.content.res.ColorStateList.valueOf(p.accent)
                progressBackgroundTintList = android.content.res.ColorStateList.valueOf(p.surface)
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, UiTheme.dp(context, 6f)).apply {
                    topMargin = UiTheme.dp(context, 6f)
                }
            })

            val nextQuest = StarterQuest.entries.first { !snap.claimedQuests.contains(it) }
            val done = snap.completedQuests.contains(nextQuest)
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = UiTheme.marginTop(context, 10f)
            }
            val info = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
            info.addView(UiTheme.label(context, nextQuest.title, 13.5f, if (done) p.positive else p.textPrimary, bold = true))
            val rewardTxt = buildString {
                append("+${nextQuest.rewardCoins}c")
                if (nextQuest.rewardShards > 0) append(" +${nextQuest.rewardShards}s")
                if (nextQuest.rewardBait > 0) append(" +${nextQuest.rewardBait} Bait")
            }
            info.addView(UiTheme.label(context, "${nextQuest.desc} • $rewardTxt", 11f, p.textSecondary))
            row.addView(info, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            if (done) {
                row.addView(UiTheme.pillButton(context, "Claim!", p.positive, 0xFF0A1412.toInt(), sizeSp = 11.5f) {
                    controller.claimQuestReward(nextQuest) { UiTheme.celebrateHaptic(this) }
                })
            } else {
                row.addView(UiTheme.pillButton(context, "Go →", p.accent, 0xFF100F1B.toInt(), sizeSp = 11.5f) {
                    when (nextQuest) {
                        StarterQuest.SCOUT_ONE, StarterQuest.FUSE_CATS -> onNavigateTab(1)
                        StarterQuest.REFILL_FOOD -> foodCardRef?.let { smoothScrollTo(0, it.top) }
                        StarterQuest.TRADE_MARKET -> onNavigateTab(2)
                    }
                })
            }
            guideCard.addView(row)
            content.addView(guideCard)
        }

        // Tiered Milestones Trophy Strip
        val mileCard = UiTheme.card(context, p, 16f, high = false).apply {
            layoutParams = UiTheme.marginTop(context, 10f)
            setOnClickListener { Dialogs.showMilestonesModal(context, controller, p) }
        }
        val mileRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val mileInfo = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        mileInfo.addView(UiTheme.label(context, "MILESTONES (${snap.claimedMilestones.size}/${Milestone.entries.size})", 11f, p.textSecondary, bold = true))
        val mileSub = if (readyMilestones > 0) "$readyMilestones milestone reward(s) ready to claim!" else "Unlock long-term Coin, Shard & Catalyst rewards"
        mileInfo.addView(UiTheme.label(context, mileSub, 12f, if (readyMilestones > 0) p.positive else p.textPrimary, bold = readyMilestones > 0))
        mileRow.addView(mileInfo, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        mileRow.addView(
            UiTheme.pillButton(
                context,
                if (readyMilestones > 0) "Claim ($readyMilestones)" else "View All",
                if (readyMilestones > 0) p.positive else p.surfaceHigh,
                if (readyMilestones > 0) 0xFF0A1412.toInt() else p.textPrimary,
                p.stroke,
                11f
            ) {
                Dialogs.showMilestonesModal(context, controller, p)
            }
        )
        mileCard.addView(mileRow)
        content.addView(mileCard)

        // Food Bowls
        val foodCard = UiTheme.card(context, p).apply { layoutParams = UiTheme.marginTop(context, 10f) }
        foodCardRef = foodCard
        val foodStatus = if (snap.activeFood != null) {
            "${snap.activeFood.displayName} • ${snap.foodRemainingMinutes}m left (+25% yield)"
        } else {
            "Bowl empty — refill to boost visits & yield!"
        }
        val foodTitle = if (EditionConfig.IS_PLAYTESTER) "FOOD BOWL (CONSUMABLE SINK)" else "FOOD BOWL"
        foodCard.addView(UiTheme.label(context, foodTitle, 11f, p.textSecondary, bold = true))
        foodCard.addView(UiTheme.label(context, foodStatus, 13.5f, if (snap.activeFood != null) p.textPrimary else p.warning, bold = true))

        val bowlRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = UiTheme.marginTop(context, 10f)
        }
        FoodTier.entries.forEachIndexed { idx, tier ->
            val col = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                val pad = UiTheme.dp(context, 8f)
                setPadding(pad, pad, pad, pad)
                val active = snap.activeFood == tier
                background = UiTheme.rippleBg(
                    if (active) UiTheme.withAlpha(tier.colorArgb, 42) else p.surfaceHigh,
                    UiTheme.dp(context, 12f).toFloat(),
                    strokeColor = if (active) tier.colorArgb else p.stroke,
                    strokeWidthPx = UiTheme.dp(context, 1f).coerceAtLeast(1)
                )
                setOnClickListener { controller.refillFood(tier) }
            }
            col.addView(UiTheme.label(context, tier.displayName.substringBefore(" "), 11.5f, tier.colorArgb, bold = true, singleLine = true))
            col.addView(UiTheme.label(context, "${GameMath.formatCompact(tier.costCoins)}c", 11f, p.coin, tabular = true))
            col.addView(UiTheme.label(context, "+${tier.appealScore} app", 9.5f, p.textSecondary))
            bowlRow.addView(col, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (idx > 0) leftMargin = UiTheme.dp(context, 5f)
            })
        }
        foodCard.addView(bowlRow)
        content.addView(foodCard)

        // Toys & Habitat Expansion (exponential progression upgrades)
        val toyCard = UiTheme.card(context, p).apply { layoutParams = UiTheme.marginTop(context, 10f) }
        toyCard.addView(UiTheme.label(context, "HABITAT TOYS & EXPANSION", 11f, p.textSecondary, bold = true))

        if (snap.extraHabitatSlots < GameMath.MAX_EXTRA_HABITAT_SLOTS) {
            val expCost = GameMath.habitatSlotUpgradeCost(snap.extraHabitatSlots)
            val expRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = UiTheme.marginTop(context, 8f)
            }
            val info = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
            info.addView(UiTheme.label(context, "Expand Habitat (+1 Active Slot)", 13.5f, p.accent, bold = true))
            info.addView(UiTheme.label(context, "${snap.extraHabitatSlots}/${GameMath.MAX_EXTRA_HABITAT_SLOTS} expansions • Raises active cat cap", 11f, p.textSecondary))
            expRow.addView(info, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            expRow.addView(UiTheme.pillButton(context, "${GameMath.formatCompact(expCost)}c", p.accentSoft, p.accent, UiTheme.withAlpha(p.accent, 140), 11.5f) {
                controller.upgradeHabitatSlot { UiTheme.celebrateHaptic(this) }
            })
            toyCard.addView(expRow)
        }

        ToyItem.entries.forEach { toy ->
            val owned = snap.ownedToys.contains(toy)
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = UiTheme.marginTop(context, 8f)
            }
            val info = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
            info.addView(UiTheme.label(context, toy.displayName, 13.5f, if (owned) p.positive else p.textPrimary, bold = true))
            info.addView(UiTheme.label(context, "+${toy.appealScore} appeal • +${GameMath.formatBps(toy.yieldBonusBps.toLong())} yield • +1 Slot", 11f, p.textSecondary))
            row.addView(info, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            if (owned) {
                row.addView(UiTheme.label(context, "PLACED", 11f, p.positive, bold = true))
            } else {
                val priceLabel = if (toy.costShards > 0) "${GameMath.formatCompact(toy.costCoins)}c + ${toy.costShards}s" else "${GameMath.formatCompact(toy.costCoins)}c"
                row.addView(UiTheme.pillButton(context, priceLabel, p.surfaceHigh, p.coin, p.stroke, 11.5f) {
                    controller.buyToy(toy) { UiTheme.celebrateHaptic(this) }
                })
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
            val nextIdx = (rosterSort.ordinal + 1) % RosterSort.entries.size
            rosterSort = RosterSort.entries[nextIdx]
            lastSignature = ""
            render(snap, p)
        })
        rosterCard.addView(rosterHeader)

        val filterRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = UiTheme.marginTop(context, 8f)
        }
        RosterFilter.entries.forEachIndexed { idx, f ->
            filterRow.addView(
                UiTheme.chip(context, f.label, f == rosterFilter, p, p.accent, compact = true) {
                    rosterFilter = f
                    lastSignature = ""
                    render(snap, p)
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx > 0) leftMargin = UiTheme.dp(context, 4f)
                }
            )
        }
        rosterCard.addView(filterRow)

        val filtered = snap.cats.filter { c ->
            when (rosterFilter) {
                RosterFilter.ALL -> true
                RosterFilter.HABITAT -> c.inHabitat && !c.isListed && !c.isSandbox
                RosterFilter.BENCH -> !c.inHabitat && !c.isListed
                RosterFilter.LISTED -> c.isListed
            }
        }.let { list ->
            when (rosterSort) {
                RosterSort.YIELD -> list.sortedByDescending { it.traits.baseYieldPerMin }
                RosterSort.RARITY -> list.sortedWith(compareByDescending<CatEntity> { it.traits.rarity.ordinal }.thenByDescending { it.traits.baseYieldPerMin })
                RosterSort.NEWEST -> list.sortedByDescending { it.id }
            }
        }

        if (filtered.isEmpty()) {
            rosterCard.addView(
                UiTheme.label(context, "No cats in ${rosterFilter.label}.", 12f, p.textSecondary)
                    .apply { layoutParams = UiTheme.marginTop(context, 10f) }
            )
        } else {
            filtered.forEach { cat ->
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    layoutParams = UiTheme.marginTop(context, 8f)
                    setOnClickListener { Dialogs.showCatDetail(context, cat, controller, p) }
                }
                row.addView(CatCanvasView(context).apply {
                    traits = cat.traits
                    animateIdle = false
                    layoutParams = LinearLayout.LayoutParams(UiTheme.dp(context, 44f), UiTheme.dp(context, 44f))
                })
                val meta = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(UiTheme.dp(context, 10f), 0, UiTheme.dp(context, 6f), 0)
                }
                val tag = when {
                    cat.isSandbox -> " [SANDBOX]"
                    cat.isListed -> " [LISTED]"
                    cat.inHabitat -> " [HABITAT]"
                    else -> " [BENCH]"
                }
                meta.addView(UiTheme.label(context, "${cat.traits.displayName}$tag", 13f, p.textPrimary, bold = true, singleLine = true))
                meta.addView(UiTheme.label(context, "${cat.traits.rarity.displayName} ${cat.traits.pattern.displayName} • ${cat.traits.perk.displayName}", 11f, cat.traits.rarity.colorArgb, singleLine = true))
                row.addView(meta, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                row.addView(
                    UiTheme.label(
                        context,
                        if (cat.isSandbox) "0/m" else "+${cat.traits.baseYieldPerMin}/m",
                        12f,
                        if (cat.inHabitat && !cat.isListed && !cat.isSandbox) p.coin else p.textSecondary,
                        bold = true,
                        tabular = true
                    )
                )
                rosterCard.addView(row)
            }
        }
        content.addView(rosterCard)
    }

    private fun statTile(label: String, value: String, color: Int, p: Palette): LinearLayout =
        UiTheme.card(context, p, 14f, high = true).apply {
            gravity = Gravity.CENTER
            val pad = UiTheme.dp(context, 10f)
            setPadding(pad, pad, pad, pad)
            addView(UiTheme.label(context, label, 9.5f, p.textSecondary, bold = true, singleLine = true))
            addView(UiTheme.label(context, value, 14f, color, bold = true, tabular = true, singleLine = true))
        }
}
