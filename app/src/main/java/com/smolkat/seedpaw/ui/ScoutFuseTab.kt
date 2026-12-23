package com.smolkat.seedpaw.ui

import android.content.Context
import android.view.Gravity
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import com.smolkat.seedpaw.EditionConfig
import com.smolkat.seedpaw.core.CatEntity
import com.smolkat.seedpaw.core.CatGenerator
import com.smolkat.seedpaw.core.CommodityType
import com.smolkat.seedpaw.core.GameMath
import com.smolkat.seedpaw.core.GameSnapshot
import com.smolkat.seedpaw.core.PassivePerk
import com.smolkat.seedpaw.core.Rarity
import com.smolkat.seedpaw.core.ScoutTier
import com.smolkat.seedpaw.core.SkillType
import com.smolkat.seedpaw.data.GameController

class ScoutFuseTab(
    private val context: Context,
    private val controller: GameController
) : ScrollView(context) {
    private val content = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        val pad = UiTheme.dp(context, 14f)
        setPadding(pad, UiTheme.dp(context, 8f), pad, UiTheme.dp(context, 24f))
    }
    private val selectedForFusion = linkedSetOf<Long>()
    private var selectedTier = ScoutTier.SINGLE
    private var useCatalyst = true
    private var rarityFilter: Rarity? = null
    private var lastSignature = ""

    private var fusionStatusTv: TextView? = null
    private var fusionBtnTv: TextView? = null
    private var catalystChipTv: TextView? = null
    private var altarRow: LinearLayout? = null
    private val tileRefs = mutableMapOf<Long, Triple<LinearLayout, TextView, CatEntity>>()

    init {
        isVerticalScrollBarEnabled = false
        addView(content)
    }

    fun render(snap: GameSnapshot, p: Palette) {
        selectedForFusion.retainAll { id -> snap.cats.any { it.id == id && !it.isListed && !it.isSandbox } }
        if (!snap.isScoutTierUnlocked(selectedTier)) {
            selectedTier = ScoutTier.SINGLE
        }

        val sig = buildString {
            append(snap.themeMode.name).append('|')
            append(snap.epicPity).append('/').append(snap.mythicPity).append('|')
            append(snap.skillLevel(SkillType.ALCHEMY)).append('/').append(snap.skillLevel(SkillType.FORAGING)).append('|')
            append(snap.totalLevel).append('|').append(snap.totalScouts).append('|').append(snap.metrics.totalFusions).append('|')
            append(snap.catdexStamps.size).append('|').append(snap.tutorialStage).append('|')
            append(selectedTier.name).append('|')
            append(snap.commodities[CommodityType.BAIT_TICKET] ?: 0L).append('|')
            append(snap.commodities[CommodityType.FUSION_CATALYST] ?: 0L).append('|')
            append(snap.cats.joinToString(",") { "${it.id}:${it.isListed}:${it.inHabitat}:${it.isSandbox}" }).append('|')
            append(snap.lastScoutedCat?.id ?: -1L).append('|')
            append(rarityFilter?.name ?: "ALL")
        }
        if (sig == lastSignature) {
            refreshFusionControls(snap, p)
            return
        }
        lastSignature = sig
        tileRefs.clear()
        content.removeAllViews()

        val baits = snap.commodities[CommodityType.BAIT_TICKET] ?: 0L
        val catalysts = snap.commodities[CommodityType.FUSION_CATALYST] ?: 0L

        // Active Scouting Card
        val scoutCard = UiTheme.card(context, p)
        scoutCard.addView(
            RibbonHeaderView(
                context,
                title = "WHISPERING BASKETS",
                subtitle = if (EditionConfig.IS_PLAYTESTER) "Guild Scouting & Pity Rates" else "Guaranteed Epic+ every 25 • Mythic+ every 100",
                ribbonColor = p.accent,
                p = p
            )
        )
        if (EditionConfig.IS_PLAYTESTER) {
            scoutCard.addView(
                UiTheme.label(context, "Odds: Common 55% • Unc 26% • Rare 12% • Epic 5% • Myth 1.7% • Prism 0.3%", 10.5f, p.textSecondary)
                    .apply { layoutParams = UiTheme.marginTop(context, 6f) }
            )
        }

        scoutCard.addView(pityRow("Epic+ Blessing", snap.epicPity, CatGenerator.EPIC_PITY_THRESHOLD, 0xFFC084FC.toInt(), p))
        scoutCard.addView(pityRow("Mythic+ Blessing", snap.mythicPity, CatGenerator.MYTHIC_PITY_THRESHOLD, 0xFFFB923C.toInt(), p))

        // Level & Achievement Gated Batch Size Selector (1× / 3× / 5× / 10×)
        scoutCard.addView(UiTheme.label(context, "CARAVAN SIZE (UNLOCK BY LEVELING & MILESTONES)", 10f, p.textSecondary, bold = true).apply {
            layoutParams = UiTheme.marginTop(context, 10f)
        })
        val tierRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = UiTheme.marginTop(context, 6f)
        }
        val lockedHints = mutableListOf<String>()
        for (tier in ScoutTier.entries) {
            val unlocked = snap.isScoutTierUnlocked(tier)
            if (!unlocked) lockedHints.add("${tier.count}×: ${tier.lockHint}")
            val activeTier = unlocked && selectedTier == tier
            val chipLabel = if (unlocked) "${tier.count}×" else "🔒 ${tier.count}×"
            val chip = UiTheme.chip(
                context,
                chipLabel,
                activeTier,
                p,
                if (unlocked) p.accent else p.textSecondary,
                compact = true
            ) {
                if (unlocked) {
                    SoundEngine.playTap()
                    selectedTier = tier
                    lastSignature = ""
                    render(snap, p)
                } else {
                    SoundEngine.playTap()
                    android.widget.Toast.makeText(context, tier.lockHint, android.widget.Toast.LENGTH_SHORT).show()
                }
            }.apply {
                alpha = if (unlocked) 1f else 0.58f
            }
            tierRow.addView(chip, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (tier.ordinal > 0) leftMargin = UiTheme.dp(context, 5f)
            })
        }
        scoutCard.addView(tierRow)
        if (lockedHints.isNotEmpty()) {
            scoutCard.addView(UiTheme.label(context, lockedHints.first(), 10.5f, p.warning).apply {
                layoutParams = UiTheme.marginTop(context, 4f)
            })
        }

        val countMult = selectedTier.count.toLong()
        val coinCostTotal = GameMath.SCOUT_COIN_COST * countMult
        val astralCostTotal = GameMath.ASTRAL_SCOUT_COIN_COST * countMult
        val baitText = if (countMult > 1L) "Use ${countMult}× Bait ($baits)" else "Use Bait ($baits)"
        val coinText = if (countMult > 1L) "Scout ${countMult}× (${GameMath.formatCompact(coinCostTotal)}c)" else "Scout (${GameMath.formatCompact(coinCostTotal)}c)"

        val scoutBtns = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = UiTheme.marginTop(context, 10f)
        }
        scoutBtns.addView(
            UiTheme.pillButton(context, coinText, p.accent, UiTheme.onAccent(p)) {
                controller.scoutCatsBatch(selectedTier, useBaitTicket = false, astral = false) { batch ->
                    RevealTheaterDialog.showBatch(context, batch, "${selectedTier.buttonLabel} Discovery!", false, controller, p)
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = UiTheme.dp(context, 6f) }
        )
        scoutBtns.addView(
            UiTheme.pillButton(context, baitText, p.surfaceHigh, 0xFF38BDF8.toInt(), 0xFF38BDF8.toInt()) {
                controller.scoutCatsBatch(selectedTier, useBaitTicket = true, astral = false) { batch ->
                    RevealTheaterDialog.showBatch(context, batch, "${selectedTier.buttonLabel} Discovery!", false, controller, p)
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { leftMargin = UiTheme.dp(context, 6f) }
        )
        scoutCard.addView(scoutBtns)

        // Late-game Astral Scout sink (guaranteed Uncommon+, +2 pity)
        val astralLabel = if (countMult > 1L) {
            "✦ Astral ${countMult}× (${GameMath.formatCompact(astralCostTotal)}c • Unc+ & +${2 * countMult} Pity)"
        } else {
            "✦ Astral Scout (${GameMath.formatCompact(astralCostTotal)}c • Unc+ & +2 Pity)"
        }
        scoutCard.addView(
            UiTheme.pillButton(
                context,
                astralLabel,
                p.surfaceHigh,
                0xFFC084FC.toInt(),
                UiTheme.withAlpha(0xFFC084FC.toInt(), 150),
                11.5f
            ) {
                controller.scoutCatsBatch(selectedTier, useBaitTicket = false, astral = true) { batch ->
                    RevealTheaterDialog.showBatch(context, batch, "Astral Lantern Reveal!", false, controller, p)
                }
            }.apply { layoutParams = UiTheme.marginTop(context, 8f) }
        )

        if (EditionConfig.IS_PLAYTESTER) {
            scoutCard.addView(UiTheme.pillButton(context, "Verify Any CAT-V1 Seed", p.surfaceHigh, p.textPrimary, p.stroke, 11.5f) {
                val example = snap.cats.firstOrNull()?.canonicalSeed ?: "CAT-V1-8F3A91C044E2B719-3D4A"
                Dialogs.showSeedInspector(context, example, controller, p, allowImport = false)
            }.apply { layoutParams = UiTheme.marginTop(context, 8f) })
        }
        content.addView(scoutCard)

        // Last Discovered Spotlight Card
        snap.lastScoutedCat?.let { cat ->
            val spot = UiTheme.card(context, p, 18f, high = true).apply {
                layoutParams = UiTheme.marginTop(context, 12f)
                setOnClickListener { Dialogs.showCatDetail(context, cat, controller, p) }
            }
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            row.addView(CatCanvasView(context).apply {
                traits = cat.traits
                showPurrParticles = true
                layoutParams = LinearLayout.LayoutParams(UiTheme.dp(context, 72f), UiTheme.dp(context, 72f))
            })
            val meta = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(UiTheme.dp(context, 12f), 0, 0, 0)
            }
            meta.addView(UiTheme.label(context, "LATEST COMPANION • ${cat.traits.rarity.tierTitle.uppercase()}", 9.5f, cat.traits.rarity.colorArgb, bold = true))
            meta.addView(UiTheme.label(context, cat.traits.displayName, 16f, p.textPrimary, bold = true))
            meta.addView(UiTheme.label(context, "${cat.traits.rarity.displayName} ${cat.traits.pattern.displayName} (${cat.traits.pattern.element.badge} ${cat.traits.pattern.element.displayName}) • +${cat.traits.baseYieldPerMin}/m", 11.5f, cat.traits.rarity.colorArgb, bold = true))
            if (EditionConfig.IS_PLAYTESTER) {
                meta.addView(UiTheme.label(context, cat.canonicalSeed, 10f, p.textSecondary, tabular = true))
            } else {
                meta.addView(UiTheme.label(context, cat.traits.rarity.tierIdentitySummary(), 10.5f, p.textSecondary))
            }
            row.addView(meta, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            spot.addView(row)
            content.addView(spot)
        }

        // Sanctuary Fusion Card with 3-Slot Altar + Auto-Pick 3
        val fusionCard = UiTheme.card(context, p).apply { layoutParams = UiTheme.marginTop(context, 12f) }
        fusionCard.addView(
            RibbonHeaderView(context, "HARMONY ALTAR", "Combine 3 matching cats → Higher Rarity", 0xFFC084FC.toInt(), p)
        )

        // 3-slot visual altar
        val altar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = UiTheme.marginTop(context, 10f)
        }
        altarRow = altar
        fusionCard.addView(altar)

        val statusTv = UiTheme.label(context, "", 12f, p.textSecondary, tabular = true).apply {
            layoutParams = UiTheme.marginTop(context, 8f)
        }
        fusionStatusTv = statusTv
        fusionCard.addView(statusTv)

        val quickRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = UiTheme.marginTop(context, 8f)
        }
        quickRow.addView(
            UiTheme.pillButton(context, "✦ Auto-Pick 3", p.accentSoft, p.accent, UiTheme.withAlpha(p.accent, 140), 11.5f) {
                autoPickThree(snap)
                refreshFusionControls(snap, p)
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = UiTheme.dp(context, 5f) }
        )
        quickRow.addView(
            UiTheme.pillButton(context, "Clear", p.surfaceHigh, p.textSecondary, p.stroke, 11.5f) {
                selectedForFusion.clear()
                refreshFusionControls(snap, p)
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        )
        fusionCard.addView(quickRow)

        val catRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = UiTheme.marginTop(context, 8f)
        }
        val catEmblem = ItemEmblemView(context, ItemEmblemView.EmblemKind.CATALYST).apply {
            layoutParams = LinearLayout.LayoutParams(UiTheme.dp(context, 28f), UiTheme.dp(context, 28f)).apply {
                rightMargin = UiTheme.dp(context, 6f)
            }
        }
        catRow.addView(catEmblem)
        val catChip = UiTheme.chip(context, "Catalyst ($catalysts) -50%", useCatalyst && catalysts > 0L, p, 0xFFC084FC.toInt()) {
            useCatalyst = !useCatalyst
            refreshFusionControls(snap, p)
        }
        catalystChipTv = catChip
        catRow.addView(catChip, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = UiTheme.dp(context, 6f) })

        val fuseBtn = UiTheme.pillButton(context, "Fuse (0/3)", p.surfaceHigh, p.textSecondary, p.stroke) {
            controller.fuseCats(selectedForFusion.toList(), useCatalyst) { outcome ->
                selectedForFusion.clear()
                RevealTheaterDialog.showSingle(context, outcome, "Harmony Altar Complete!", true, controller, p)
            }
        }
        fusionBtnTv = fuseBtn
        catRow.addView(fuseBtn)
        fusionCard.addView(catRow)
        content.addView(fusionCard)

        // Eligible Cat Grid with Rarity Filter Chips + Smart Fodder Sorting
        val eligibleAll = snap.cats.filter { !it.isListed && !it.isSandbox && it.traits.rarity != Rarity.PRISMATIC }
        val gridCard = UiTheme.card(context, p).apply { layoutParams = UiTheme.marginTop(context, 12f) }
        gridCard.addView(UiTheme.label(context, "FILTER BY RARITY • TAP TO ADD • HOLD TO INSPECT", 10f, p.textSecondary, bold = true))

        val filterScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = UiTheme.marginTop(context, 8f)
        }
        val filterRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        filterRow.addView(
            UiTheme.chip(context, "All (${eligibleAll.size})", rarityFilter == null, p, p.accent, compact = true) {
                rarityFilter = null
                lastSignature = ""
                render(snap, p)
            }.apply {
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    rightMargin = UiTheme.dp(context, 5f)
                }
            }
        )
        Rarity.entries.filter { it != Rarity.PRISMATIC }.forEach { r ->
            val cnt = eligibleAll.count { it.traits.rarity == r }
            val readyTag = if (cnt >= 3) " ★" else ""
            filterRow.addView(
                UiTheme.chip(context, "${r.displayName.take(4)} ($cnt)$readyTag", rarityFilter == r, p, r.colorArgb, compact = true) {
                    rarityFilter = r
                    lastSignature = ""
                    render(snap, p)
                }.apply {
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                        rightMargin = UiTheme.dp(context, 5f)
                    }
                }
            )
        }
        filterScroll.addView(filterRow)
        gridCard.addView(filterScroll)

        // Sort so benched, lower-rarity, lowest-yield fodder appears first!
        val visibleEligible = eligibleAll
            .filter { rarityFilter == null || it.traits.rarity == rarityFilter }
            .sortedWith(
                compareBy<CatEntity> { it.traits.rarity.ordinal }
                    .thenBy { it.inHabitat }
                    .thenBy { it.traits.baseYieldPerMin }
            )

        if (visibleEligible.isEmpty()) {
            gridCard.addView(
                UiTheme.label(context, "No eligible cats in this filter.", 12f, p.textSecondary)
                    .apply { layoutParams = UiTheme.marginTop(context, 10f) }
            )
        } else {
            for (i in visibleEligible.indices step 2) {
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = UiTheme.marginTop(context, 8f)
                }
                for (j in 0..1) {
                    val cat = visibleEligible.getOrNull(i + j)
                    if (cat == null) {
                        row.addView(LinearLayout(context), LinearLayout.LayoutParams(0, 1, 1f))
                        continue
                    }
                    lateinit var yieldLabel: TextView
                    val tile = LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL
                        gravity = Gravity.CENTER_HORIZONTAL
                        val pad = UiTheme.dp(context, 8f)
                        setPadding(pad, pad, pad, pad)
                        setOnClickListener {
                            if (selectedForFusion.contains(cat.id)) {
                                selectedForFusion.remove(cat.id)
                            } else if (selectedForFusion.size < 3) {
                                // Prevent accidental mismatch if a rarity is already locked in
                                val lockedRarity = selectedForFusion.firstOrNull()?.let { fid ->
                                    snap.cats.firstOrNull { it.id == fid }?.traits?.rarity
                                }
                                if (lockedRarity == null || cat.traits.rarity == lockedRarity) {
                                    selectedForFusion.add(cat.id)
                                } else {
                                    selectedForFusion.clear()
                                    selectedForFusion.add(cat.id)
                                }
                            }
                            refreshFusionControls(snap, p)
                        }
                        setOnLongClickListener {
                            Dialogs.showCatDetail(context, cat, controller, p)
                            true
                        }
                    }
                    tile.addView(CatCanvasView(context).apply {
                        traits = cat.traits
                        animateIdle = false
                        layoutParams = LinearLayout.LayoutParams(UiTheme.dp(context, 54f), UiTheme.dp(context, 54f))
                    })
                    val statusTag = if (cat.inHabitat) "In Room" else "Resting"
                    tile.addView(UiTheme.label(context, cat.traits.displayName, 11.5f, p.textPrimary, bold = true, singleLine = true))
                    tile.addView(UiTheme.label(context, "${cat.traits.rarity.displayName} • $statusTag", 10f, cat.traits.rarity.colorArgb, singleLine = true))
                    yieldLabel = UiTheme.label(context, "+${cat.traits.baseYieldPerMin}/m", 10.5f, p.coin, tabular = true)
                    tile.addView(yieldLabel)
                    tileRefs[cat.id] = Triple(tile, yieldLabel, cat)
                    row.addView(tile, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (j == 0) rightMargin = UiTheme.dp(context, 4f) else leftMargin = UiTheme.dp(context, 4f)
                    })
                }
                gridCard.addView(row)
            }
        }
        content.addView(gridCard)
        refreshFusionControls(snap, p)
    }

    private fun autoPickThree(snap: GameSnapshot) {
        val eligible = snap.cats.filter { !it.isListed && !it.isSandbox && it.traits.rarity != Rarity.PRISMATIC }
        val targetRarity = rarityFilter?.takeIf { r -> eligible.count { it.traits.rarity == r } >= 3 }
            ?: Rarity.entries.firstOrNull { r -> r != Rarity.PRISMATIC && eligible.count { it.traits.rarity == r } >= 3 }
            ?: return
        val picks = eligible
            .filter { it.traits.rarity == targetRarity }
            .sortedWith(compareBy<CatEntity> { it.inHabitat }.thenBy { it.traits.baseYieldPerMin })
            .take(3)
        selectedForFusion.clear()
        picks.forEach { selectedForFusion.add(it.id) }
    }

    private fun refreshFusionControls(snap: GameSnapshot, p: Palette) {
        val catalysts = snap.commodities[CommodityType.FUSION_CATALYST] ?: 0L
        val selectedCats = selectedForFusion.mapNotNull { id -> snap.cats.firstOrNull { it.id == id } }
        val lockedRarity = selectedCats.firstOrNull()?.traits?.rarity
        val sameRarity = selectedCats.size == 3 && selectedCats.map { it.traits.rarity }.toSet().size == 1
        val targetTier = if (sameRarity) selectedCats.first().traits.rarity.nextTier() else null
        val alchemists = snap.cats.count { !it.isListed && !it.isSandbox && it.inHabitat && it.traits.perk == PassivePerk.ALCHEMIST }
        val alchemistDiscBps = GameMath.alchemistDiscountBps(snap.cats)
        val samePattern = selectedCats.size == 3 && selectedCats.map { it.traits.pattern }.toSet().size == 1
        val cost = if (sameRarity && targetTier != null) {
            val relicDiscount = snap.claimedChapters.sumOf { it.fusionDiscountBps }
            GameMath.calculateFusionCost(
                selectedCats.first().traits.rarity, alchemists, useCatalyst && catalysts > 0L,
                alchemyLevel = snap.skillLevel(SkillType.ALCHEMY),
                relicFusionDiscountBps = relicDiscount,
                alchemistDiscountBpsOverride = alchemistDiscBps
            )
        } else 0L

        // Update 3-slot visual altar + target tier preview
        altarRow?.let { altar ->
            altar.removeAllViews()
            for (slotIdx in 0..2) {
                val c = selectedCats.getOrNull(slotIdx)
                val slotBox = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    val pad = UiTheme.dp(context, 6f)
                    setPadding(pad, pad, pad, pad)
                    background = UiTheme.roundedBg(
                        if (c != null) UiTheme.withAlpha(c.traits.rarity.colorArgb, 38) else p.surfaceHigh,
                        UiTheme.dp(context, 12f).toFloat(),
                        if (c != null) c.traits.rarity.colorArgb else p.stroke,
                        1
                    )
                    if (c != null) {
                        setOnClickListener {
                            selectedForFusion.remove(c.id)
                            refreshFusionControls(snap, p)
                        }
                    }
                }
                if (c != null) {
                    slotBox.addView(CatCanvasView(context).apply {
                        traits = c.traits
                        animateIdle = false
                        layoutParams = LinearLayout.LayoutParams(UiTheme.dp(context, 38f), UiTheme.dp(context, 38f))
                    })
                    slotBox.addView(UiTheme.label(context, c.traits.displayName.substringBefore(" "), 9.5f, p.textPrimary, bold = true, singleLine = true))
                } else {
                    slotBox.addView(UiTheme.label(context, "?", 18f, p.textSecondary, bold = true))
                    slotBox.addView(UiTheme.label(context, "Slot ${slotIdx + 1}", 9.5f, p.textSecondary))
                }
                altar.addView(slotBox, LinearLayout.LayoutParams(0, UiTheme.dp(context, 64f), 1f).apply {
                    rightMargin = UiTheme.dp(context, 4f)
                })
            }
            altar.addView(UiTheme.label(context, "→", 15f, p.textSecondary, bold = true).apply {
                setPadding(UiTheme.dp(context, 2f), 0, UiTheme.dp(context, 4f), 0)
            })
            val outRar = lockedRarity?.nextTier()
            val outBox = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                val pad = UiTheme.dp(context, 6f)
                setPadding(pad, pad, pad, pad)
                background = UiTheme.roundedBg(
                    if (outRar != null) UiTheme.withAlpha(outRar.colorArgb, 45) else p.surfaceHigh,
                    UiTheme.dp(context, 12f).toFloat(),
                    outRar?.colorArgb ?: p.stroke,
                    1
                )
            }
            outBox.addView(UiTheme.label(context, outRar?.displayName ?: "Tier+1", 11f, outRar?.colorArgb ?: p.textSecondary, bold = true, singleLine = true))
            outBox.addView(UiTheme.label(context, if (cost > 0L) "${GameMath.formatCompact(cost)}c" else "Output", 9.5f, if (cost > 0L) p.coin else p.textSecondary, tabular = true))
            altar.addView(outBox, LinearLayout.LayoutParams(0, UiTheme.dp(context, 64f), 1.15f))
        }

        val statusTxt = when {
            selectedCats.isEmpty() -> "Tap Auto-Pick 3 or choose 3 matching cats below."
            selectedCats.size < 3 -> "Selected ${selectedCats.size}/3 ${lockedRarity?.displayName ?: ""} — pick ${3 - selectedCats.size} more."
            !sameRarity -> "All 3 selected cats must share the same rarity!"
            targetTier == null -> "Prismatic cats cannot fuse higher."
            else -> "Ready → 1 ${targetTier.displayName} • ${GameMath.formatCoins(cost)}c" +
                if (samePattern) " • ★ Pattern Harmony (+35% Dust & +1 Shard!)" else " (Match 3 patterns for bonus!)"
        }
        fusionStatusTv?.apply {
            text = statusTxt
            setTextColor(if (sameRarity && targetTier != null) p.positive else p.textSecondary)
        }

        val catActive = useCatalyst && catalysts > 0L
        catalystChipTv?.apply {
            text = "Catalyst ($catalysts) -50%"
            setTextColor(if (catActive) 0xFFC084FC.toInt() else p.textSecondary)
            background = UiTheme.rippleBg(
                fillColor = if (catActive) UiTheme.withAlpha(0xFFC084FC.toInt(), 42) else p.surfaceHigh,
                radiusPx = UiTheme.dp(context, 12f).toFloat(),
                strokeColor = if (catActive) UiTheme.withAlpha(0xFFC084FC.toInt(), 170) else p.stroke,
                strokeWidthPx = UiTheme.dp(context, 1f).coerceAtLeast(1)
            )
        }

        val ready = sameRarity && targetTier != null
        fusionBtnTv?.apply {
            text = "Fuse (${selectedCats.size}/3)"
            setTextColor(if (ready) UiTheme.onAccent(p) else p.textSecondary)
            background = UiTheme.rippleBg(
                fillColor = if (ready) 0xFFC084FC.toInt() else p.surfaceHigh,
                radiusPx = UiTheme.dp(context, 999f).toFloat(),
                rippleColor = 0x33FFFFFF,
                strokeColor = p.stroke,
                strokeWidthPx = UiTheme.dp(context, 1f).coerceAtLeast(1)
            )
        }

        tileRefs.forEach { (id, triple) ->
            val (tile, yieldTv, cat) = triple
            val isSel = selectedForFusion.contains(id)
            val dim = lockedRarity != null && cat.traits.rarity != lockedRarity && !isSel
            tile.alpha = if (dim) 0.42f else 1f
            tile.background = UiTheme.rippleBg(
                if (isSel) UiTheme.withAlpha(cat.traits.rarity.colorArgb, 48) else p.surfaceHigh,
                UiTheme.dp(context, 14f).toFloat(),
                strokeColor = if (isSel) cat.traits.rarity.colorArgb else p.stroke,
                strokeWidthPx = UiTheme.dp(context, if (isSel) 2f else 1f).coerceAtLeast(1)
            )
            yieldTv.text = "+${cat.traits.baseYieldPerMin}/m${if (isSel) " ✓" else ""}"
        }
    }

    private fun pityRow(label: String, current: Int, max: Int, color: Int, p: Palette): LinearLayout =
        LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = UiTheme.marginTop(context, 8f)
            val top = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            top.addView(UiTheme.label(context, label, 11.5f, p.textPrimary, bold = true), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            top.addView(UiTheme.label(context, "$current / $max", 11.5f, color, bold = true, tabular = true))
            addView(top)
            addView(ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
                this.max = max
                progress = current.coerceIn(0, max)
                progressTintList = android.content.res.ColorStateList.valueOf(color)
                progressBackgroundTintList = android.content.res.ColorStateList.valueOf(p.surfaceHigh)
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, UiTheme.dp(context, 8f))
            })
        }
}
