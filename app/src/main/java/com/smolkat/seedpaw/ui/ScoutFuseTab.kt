package com.smolkat.seedpaw.ui

import android.content.Context
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import com.smolkat.seedpaw.core.CatGenerator
import com.smolkat.seedpaw.core.CommodityType
import com.smolkat.seedpaw.core.GameMath
import com.smolkat.seedpaw.core.GameSnapshot
import com.smolkat.seedpaw.core.PassivePerk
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
    private var useCatalyst = true
    private var lastSignature = ""

    init {
        isVerticalScrollBarEnabled = false
        addView(content)
    }

    fun render(snap: GameSnapshot, p: Palette) {
        // Drop deleted/listed ids from selection
        selectedForFusion.retainAll { id -> snap.cats.any { it.id == id && !it.isListed } }

        val sig = buildString {
            append(snap.themeMode.name).append('|')
            append(snap.epicPity).append('/').append(snap.mythicPity).append('|')
            append(snap.commodities[CommodityType.BAIT_TICKET] ?: 0L).append('|')
            append(snap.commodities[CommodityType.FUSION_CATALYST] ?: 0L).append('|')
            append(snap.cats.joinToString(",") { "${it.id}:${it.isListed}" }).append('|')
            append(selectedForFusion.joinToString(",")).append('|')
            append(useCatalyst).append('|')
            append(snap.lastScoutedCat?.id ?: -1L)
        }
        if (sig == lastSignature) return
        lastSignature = sig
        content.removeAllViews()

        val baits = snap.commodities[CommodityType.BAIT_TICKET] ?: 0L
        val catalysts = snap.commodities[CommodityType.FUSION_CATALYST] ?: 0L

        // Active Scouting Card
        val scoutCard = UiTheme.card(context, p)
        scoutCard.addView(UiTheme.label(context, "DETERMINISTIC SEED SCOUTING", 11f, p.textSecondary, bold = true))
        scoutCard.addView(UiTheme.label(context, "SplitMix64 + CRC-16 • Transparent Pity", 15f, p.textPrimary, bold = true))
        scoutCard.addView(UiTheme.label(context, "Common 55% • Unc 26% • Rare 12% • Epic 5% • Myth 1.7% • Prism 0.3%", 10.5f, p.textSecondary))

        // Pity Progress Bars
        scoutCard.addView(pityRow("Epic+ Pity", snap.epicPity, CatGenerator.EPIC_PITY_THRESHOLD, 0xFFC084FC.toInt(), p))
        scoutCard.addView(pityRow("Mythic+ Pity", snap.mythicPity, CatGenerator.MYTHIC_PITY_THRESHOLD, 0xFFFB923C.toInt(), p))

        val scoutBtns = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = UiTheme.marginTop(context, 12f)
        }
        scoutBtns.addView(
            UiTheme.pillButton(context, "Scout (${GameMath.SCOUT_COIN_COST}c)", p.accent, 0xFF100F1B.toInt()) {
                val c = controller.scoutCat(useBaitTicket = false)
                if (c != null && c.traits.rarity.isHighTier) UiTheme.celebrateHaptic(this)
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = UiTheme.dp(context, 6f) }
        )
        scoutBtns.addView(
            UiTheme.pillButton(context, "Use Bait ($baits)", p.surfaceHigh, 0xFF38BDF8.toInt(), 0xFF38BDF8.toInt()) {
                val c = controller.scoutCat(useBaitTicket = true)
                if (c != null && c.traits.rarity.isHighTier) UiTheme.celebrateHaptic(this)
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { leftMargin = UiTheme.dp(context, 6f) }
        )
        scoutCard.addView(scoutBtns)

        // Import / inspect canonical seed button
        scoutCard.addView(UiTheme.pillButton(context, "Inspect / Import CAT-V1 Seed", p.surfaceHigh, p.textPrimary, p.stroke, 11.5f) {
            val example = snap.cats.firstOrNull()?.canonicalSeed ?: "CAT-V1-8F3A91C044E2B719-3D4A"
            Dialogs.showSeedInspector(context, example, controller, p, allowImport = true)
        }.apply { layoutParams = UiTheme.marginTop(context, 8f) })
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
            meta.addView(UiTheme.label(context, "LATEST DISCOVERY", 9.5f, p.textSecondary, bold = true))
            meta.addView(UiTheme.label(context, cat.traits.displayName, 16f, p.textPrimary, bold = true))
            meta.addView(UiTheme.label(context, "${cat.traits.rarity.displayName} ${cat.traits.pattern.displayName} • +${cat.traits.baseYieldPerMin}/m", 12f, cat.traits.rarity.colorArgb, bold = true))
            meta.addView(UiTheme.label(context, cat.canonicalSeed, 10f, p.textSecondary, tabular = true))
            row.addView(meta, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            spot.addView(row)
            content.addView(spot)
        }

        // Sanctuary Fusion Sink Card
        val fusionCard = UiTheme.card(context, p).apply { layoutParams = UiTheme.marginTop(context, 12f) }
        fusionCard.addView(UiTheme.label(context, "SANCTUARY FUSION (DEFLATIONARY SINK)", 11f, p.textSecondary, bold = true))
        fusionCard.addView(UiTheme.label(context, "Retire 3 same-rarity cats → Mint 1 higher-tier seed", 13.5f, p.textPrimary, bold = true))

        val selectedCats = selectedForFusion.mapNotNull { id -> snap.cats.firstOrNull { it.id == id } }
        val sameRarity = selectedCats.size == 3 && selectedCats.map { it.traits.rarity }.toSet().size == 1
        val targetTier = if (sameRarity) selectedCats.first().traits.rarity.nextTier() else null
        val alchemists = snap.cats.count { !it.isListed && it.traits.perk == PassivePerk.ALCHEMIST }
        val cost = if (sameRarity && targetTier != null) {
            GameMath.calculateFusionCost(selectedCats.first().traits.rarity, alchemists, useCatalyst && catalysts > 0L)
        } else 0L

        val statusTxt = when {
            selectedCats.isEmpty() -> "Tap 3 cats below to select for fusion."
            selectedCats.size < 3 -> "Selected ${selectedCats.size}/3 (${selectedCats.joinToString { it.traits.rarity.displayName }})"
            !sameRarity -> "All 3 selected cats must share the same rarity!"
            targetTier == null -> "Prismatic cats cannot fuse higher."
            else -> "Ready → 1 ${targetTier.displayName} • Cost: ${GameMath.formatCoins(cost)}c"
        }
        fusionCard.addView(UiTheme.label(context, statusTxt, 12f, if (sameRarity && targetTier != null) p.positive else p.textSecondary, tabular = true))

        val catRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = UiTheme.marginTop(context, 8f)
        }
        catRow.addView(
            UiTheme.chip(context, "Catalyst ($catalysts) -50%", useCatalyst && catalysts > 0L, p, 0xFFC084FC.toInt()) {
                useCatalyst = !useCatalyst
                lastSignature = ""
                render(snap, p)
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = UiTheme.dp(context, 6f) }
        )
        catRow.addView(
            UiTheme.pillButton(
                context,
                "Fuse (${selectedCats.size}/3)",
                if (sameRarity && targetTier != null) 0xFFC084FC.toInt() else p.surfaceHigh,
                if (sameRarity && targetTier != null) 0xFF100F1B.toInt() else p.textSecondary,
                p.stroke
            ) {
                val res = controller.fuseCats(selectedForFusion.toList(), useCatalyst)
                if (res != null) {
                    selectedForFusion.clear()
                    UiTheme.celebrateHaptic(this)
                }
            }
        )
        fusionCard.addView(catRow)
        content.addView(fusionCard)

        // Cat Selection Grid (2 columns)
        val gridCard = UiTheme.card(context, p).apply { layoutParams = UiTheme.marginTop(context, 12f) }
        gridCard.addView(UiTheme.label(context, "TAP TO SELECT FOR FUSION • LONG-PRESS FOR SEED DETAILS", 10f, p.textSecondary, bold = true))
        val unlisted = snap.cats.filter { !it.isListed }
        for (i in unlisted.indices step 2) {
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = UiTheme.marginTop(context, 8f)
            }
            for (j in 0..1) {
                val cat = unlisted.getOrNull(i + j)
                if (cat == null) {
                    row.addView(LinearLayout(context), LinearLayout.LayoutParams(0, 1, 1f))
                    continue
                }
                val isSel = selectedForFusion.contains(cat.id)
                val tile = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER_HORIZONTAL
                    val pad = UiTheme.dp(context, 8f)
                    setPadding(pad, pad, pad, pad)
                    background = UiTheme.rippleBg(
                        if (isSel) UiTheme.withAlpha(cat.traits.rarity.colorArgb, 48) else p.surfaceHigh,
                        UiTheme.dp(context, 14f).toFloat(),
                        strokeColor = if (isSel) cat.traits.rarity.colorArgb else p.stroke,
                        strokeWidthPx = UiTheme.dp(context, if (isSel) 2f else 1f).coerceAtLeast(1)
                    )
                    setOnClickListener {
                        if (selectedForFusion.contains(cat.id)) selectedForFusion.remove(cat.id)
                        else if (selectedForFusion.size < 3) selectedForFusion.add(cat.id)
                        lastSignature = ""
                        render(snap, p)
                    }
                    setOnLongClickListener {
                        Dialogs.showCatDetail(context, cat, controller, p)
                        true
                    }
                }
                tile.addView(CatCanvasView(context).apply {
                    traits = cat.traits
                    animateIdle = false
                    layoutParams = LinearLayout.LayoutParams(UiTheme.dp(context, 58f), UiTheme.dp(context, 58f))
                })
                tile.addView(UiTheme.label(context, cat.traits.displayName, 12f, p.textPrimary, bold = true, singleLine = true))
                tile.addView(UiTheme.label(context, "${cat.traits.rarity.displayName} • ${cat.traits.pattern.displayName}", 10f, cat.traits.rarity.colorArgb, singleLine = true))
                tile.addView(UiTheme.label(context, "+${cat.traits.baseYieldPerMin}/m${if (isSel) " ✓" else ""}", 10.5f, p.coin, tabular = true))
                row.addView(tile, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (j == 0) rightMargin = UiTheme.dp(context, 4f) else leftMargin = UiTheme.dp(context, 4f)
                })
            }
            gridCard.addView(row)
        }
        content.addView(gridCard)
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
