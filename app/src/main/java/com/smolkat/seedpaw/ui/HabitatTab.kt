package com.smolkat.seedpaw.ui

import android.content.Context
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import com.smolkat.seedpaw.core.FoodTier
import com.smolkat.seedpaw.core.GameMath
import com.smolkat.seedpaw.core.GameSnapshot
import com.smolkat.seedpaw.core.ToyItem
import com.smolkat.seedpaw.data.GameController

class HabitatTab(
    private val context: Context,
    private val controller: GameController
) : ScrollView(context) {
    private val content = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        val pad = UiTheme.dp(context, 14f)
        setPadding(pad, UiTheme.dp(context, 8f), pad, UiTheme.dp(context, 24f))
    }
    private val habitatCanvas = HabitatCanvasView(context)
    private var lastSignature = ""

    init {
        isVerticalScrollBarEnabled = false
        addView(content)
    }

    fun render(snap: GameSnapshot, p: Palette) {
        habitatCanvas.palette = p
        habitatCanvas.visitingCats = snap.cats
        habitatCanvas.activeFood = snap.activeFood
        habitatCanvas.ownedToys = snap.ownedToys

        val sig = buildString {
            append(snap.themeMode.name).append('|')
            append(snap.activeFood?.name ?: "none").append('|')
            append(snap.foodRemainingMinutes / 5).append('|')
            append(snap.ownedToys.size).append('|')
            append(snap.cats.size).append('|')
            append(snap.cats.count { it.isListed }).append('|')
            append(snap.pendingOfflineReport != null).append('|')
            append(snap.totalYieldPerMin).append('|')
            append(snap.catdexStamps.size)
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
                if (controller.claimOfflineReward()) UiTheme.celebrateHaptic(this)
            }.apply { layoutParams = UiTheme.marginTop(context, 8f) })
            content.addView(banner)
        }

        // Animated 60fps habitat stage
        (habitatCanvas.parent as? LinearLayout)?.removeView(habitatCanvas)
        habitatCanvas.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            UiTheme.dp(context, 224f)
        )
        content.addView(habitatCanvas)

        // Appeal & passive yield summary strip
        val statsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = UiTheme.marginTop(context, 10f)
        }
        statsRow.addView(statTile("APPEAL", "${snap.habitatAppeal}", p.accent, p), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = UiTheme.dp(context, 6f) })
        statsRow.addView(statTile("YIELD / MIN", "+${GameMath.formatCoins(snap.totalYieldPerMin)}", p.coin, p), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { leftMargin = UiTheme.dp(context, 3f); rightMargin = UiTheme.dp(context, 3f) })
        statsRow.addView(statTile("CATDEX BONUS", "+${GameMath.formatBps(snap.catdexStamps.size * GameMath.CATDEX_YIELD_BPS_PER_STAMP)}", p.shard, p), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { leftMargin = UiTheme.dp(context, 6f) })
        content.addView(statsRow)

        // Food Bowls (consumable currency sink)
        val foodCard = UiTheme.card(context, p).apply { layoutParams = UiTheme.marginTop(context, 12f) }
        val foodStatus = if (snap.activeFood != null) {
            "${snap.activeFood.displayName} • ${snap.foodRemainingMinutes}m left (+25% yield)"
        } else {
            "Bowl empty — refill to boost visits & yield!"
        }
        foodCard.addView(UiTheme.label(context, "FOOD BOWL (CONSUMABLE SINK)", 11f, p.textSecondary, bold = true))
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

        // Toys & Furniture (permanent upgrades)
        val toyCard = UiTheme.card(context, p).apply { layoutParams = UiTheme.marginTop(context, 12f) }
        toyCard.addView(UiTheme.label(context, "HABITAT TOYS (PERMANENT UPGRADES)", 11f, p.textSecondary, bold = true))
        ToyItem.entries.forEach { toy ->
            val owned = snap.ownedToys.contains(toy)
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = UiTheme.marginTop(context, 8f)
            }
            val info = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
            info.addView(UiTheme.label(context, toy.displayName, 13.5f, if (owned) p.positive else p.textPrimary, bold = true))
            info.addView(UiTheme.label(context, "+${toy.appealScore} appeal • +${GameMath.formatBps(toy.yieldBonusBps.toLong())} yield", 11.5f, p.textSecondary))
            row.addView(info, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            if (owned) {
                row.addView(UiTheme.label(context, "PLACED", 11f, p.positive, bold = true))
            } else {
                val priceLabel = if (toy.costShards > 0) "${GameMath.formatCompact(toy.costCoins)}c + ${toy.costShards}s" else "${GameMath.formatCompact(toy.costCoins)}c"
                row.addView(UiTheme.pillButton(context, priceLabel, p.surfaceHigh, p.coin, p.stroke, 11.5f) {
                    if (controller.buyToy(toy)) UiTheme.celebrateHaptic(this)
                })
            }
            toyCard.addView(row)
        }
        content.addView(toyCard)

        // Active Roster strip
        val rosterCard = UiTheme.card(context, p).apply { layoutParams = UiTheme.marginTop(context, 12f) }
        rosterCard.addView(UiTheme.label(context, "YOUR CATS (${snap.cats.size})", 11f, p.textSecondary, bold = true))
        snap.cats.take(6).forEach { cat ->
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
                setPadding(UiTheme.dp(context, 10f), 0, 0, 0)
            }
            val listedTag = if (cat.isListed) " [LISTED]" else ""
            meta.addView(UiTheme.label(context, "${cat.traits.displayName}$listedTag", 13.5f, p.textPrimary, bold = true, singleLine = true))
            meta.addView(UiTheme.label(context, "${cat.traits.rarity.displayName} ${cat.traits.pattern.displayName} • ${cat.traits.perk.displayName}", 11.5f, cat.traits.rarity.colorArgb, singleLine = true))
            row.addView(meta, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(UiTheme.label(context, "+${cat.traits.baseYieldPerMin}/m", 12f, p.coin, bold = true, tabular = true))
            rosterCard.addView(row)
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
