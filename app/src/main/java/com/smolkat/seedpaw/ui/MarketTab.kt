package com.smolkat.seedpaw.ui

import android.content.Context
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.smolkat.seedpaw.EditionConfig
import com.smolkat.seedpaw.core.CommodityType
import com.smolkat.seedpaw.core.GameMath
import com.smolkat.seedpaw.core.GameSnapshot
import com.smolkat.seedpaw.core.MarketEngine
import com.smolkat.seedpaw.core.OrderSide
import com.smolkat.seedpaw.core.SkillType
import com.smolkat.seedpaw.data.GameController

class MarketTab(
    private val context: Context,
    private val controller: GameController
) : ScrollView(context) {
    private enum class SubTab(val label: String) {
        COMMODITIES("Commodities"),
        CAT_SEEDS("Cat Seeds"),
        BOUNTIES("Bounties")
    }

    private val content = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        val pad = UiTheme.dp(context, 14f)
        setPadding(pad, UiTheme.dp(context, 8f), pad, UiTheme.dp(context, 24f))
    }
    private var subTab = SubTab.COMMODITIES
    private var selectedCommodity = CommodityType.BAIT_TICKET
    private var windowLong = false // false = 24h (~24 ticks), true = 7d (all history)
    private var lastStructureSig = ""

    // Stable in-place references for COMMODITIES + feed so 6s ticks never reset scroll or kill touch targets!
    private var tickHeaderTv: TextView? = null
    private val commodityChipTvs = mutableMapOf<CommodityType, TextView>()
    private var chartTitleTv: TextView? = null
    private var chartPriceTv: TextView? = null
    private var chartDeltaTv: TextView? = null
    private var sparklineView: SparklineView? = null
    private var buyBtnTv: TextView? = null
    private var sellBtnTv: TextView? = null
    private var bidColView: LinearLayout? = null
    private var askColView: LinearLayout? = null
    private var feedCardView: LinearLayout? = null
    private var currentBestBid = 0L
    private var currentBestAsk = 0L

    init {
        isVerticalScrollBarEnabled = false
        addView(content)
    }

    fun render(snap: GameSnapshot, p: Palette) {
        val myOrderIds = snap.commodityOrders.filter { it.isPlayer && it.remaining > 0L }.joinToString(",") { "${it.id}:${it.remaining}" }
        val structureSig = when (subTab) {
            SubTab.COMMODITIES -> buildString {
                append(snap.themeMode.name).append('|')
                append(subTab.name).append('|')
                append(selectedCommodity.name).append('|')
                append(windowLong).append('|')
                append(myOrderIds)
            }
            SubTab.CAT_SEEDS -> buildString {
                append(snap.themeMode.name).append('|')
                append(subTab.name).append('|')
                append(snap.catListings.joinToString(",") { "${it.id}:${it.priceCoins}" })
            }
            SubTab.BOUNTIES -> buildString {
                append(snap.themeMode.name).append('|')
                append(subTab.name).append('|')
                append(snap.traitBounties.joinToString(",") { "${it.id}:${it.offerCoins}" }).append('|')
                append(snap.cats.count { !it.isListed && !it.isSandbox })
            }
        }

        if (structureSig != lastStructureSig) {
            lastStructureSig = structureSig
            rebuildStructure(snap, p)
        }
        bindDynamicValues(snap, p)
    }

    private fun rebuildStructure(snap: GameSnapshot, p: Palette) {
        content.removeAllViews()
        commodityChipTvs.clear()

        // Sub-tab selector
        val tabRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        SubTab.entries.forEachIndexed { idx, tab ->
            tabRow.addView(
                UiTheme.chip(context, tab.label, tab == subTab, p, p.accent, compact = true) {
                    subTab = tab; lastStructureSig = ""; render(controller.snapshot, p)
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx > 0) leftMargin = UiTheme.dp(context, 6f)
                }
            )
        }
        content.addView(tabRow)

        val tickTv = UiTheme.label(context, "", 10.5f, p.textSecondary, tabular = true).apply {
            layoutParams = UiTheme.marginTop(context, 8f)
        }
        tickHeaderTv = tickTv
        content.addView(tickTv)

        when (subTab) {
            SubTab.COMMODITIES -> buildCommoditiesStructure(snap, p)
            SubTab.CAT_SEEDS -> buildCatSeedsStructure(snap, p)
            SubTab.BOUNTIES -> buildBountiesStructure(snap, p)
        }

        // Live Bot & Trade Feed
        val feedCard = UiTheme.card(context, p).apply { layoutParams = UiTheme.marginTop(context, 12f) }
        feedCardView = feedCard
        content.addView(feedCard)
    }

    private fun buildCommoditiesStructure(snap: GameSnapshot, p: Palette) {
        val cRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = UiTheme.marginTop(context, 10f)
        }
        CommodityType.entries.forEachIndexed { idx, ct ->
            val owned = snap.commodities[ct] ?: 0L
            val chip = UiTheme.chip(context, "${ct.shortName} ($owned)", ct == selectedCommodity, p, ct.accentArgb, compact = true) {
                selectedCommodity = ct; lastStructureSig = ""; render(controller.snapshot, p)
            }
            commodityChipTvs[ct] = chip
            cRow.addView(
                chip,
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx > 0) leftMargin = UiTheme.dp(context, 5f)
                }
            )
        }
        content.addView(cRow)

        val chartCard = UiTheme.card(context, p).apply { layoutParams = UiTheme.marginTop(context, 10f) }
        val topRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val titleCol = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        chartTitleTv = UiTheme.label(context, selectedCommodity.displayName, 14f, p.textPrimary, bold = true)
        chartPriceTv = UiTheme.label(context, "", 22f, p.coin, bold = true, tabular = true)
        chartDeltaTv = UiTheme.label(context, "", 12f, p.positive, bold = true, tabular = true)
        titleCol.addView(chartTitleTv)
        titleCol.addView(chartPriceTv)
        titleCol.addView(chartDeltaTv)
        topRow.addView(titleCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        topRow.addView(UiTheme.chip(context, "24h", !windowLong, p, selectedCommodity.accentArgb, compact = true) {
            windowLong = false; lastStructureSig = ""; render(controller.snapshot, p)
        })
        topRow.addView(UiTheme.chip(context, "7d", windowLong, p, selectedCommodity.accentArgb, compact = true) {
            windowLong = true; lastStructureSig = ""; render(controller.snapshot, p)
        }.apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                leftMargin = UiTheme.dp(context, 4f)
            }
        })
        chartCard.addView(topRow)

        val spark = SparklineView(context).apply {
            gridColor = UiTheme.withAlpha(p.textSecondary, 60)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, UiTheme.dp(context, 110f)).apply {
                topMargin = UiTheme.dp(context, 8f)
            }
        }
        sparklineView = spark
        chartCard.addView(spark)

        val btnRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = UiTheme.marginTop(context, 8f)
        }
        val buyBtn = UiTheme.pillButton(context, "Buy", p.positive, 0xFF0A1412.toInt()) {
            Dialogs.showCommodityOrderDialog(context, selectedCommodity, OrderSide.BUY, currentBestAsk, controller, p)
        }
        val sellBtn = UiTheme.pillButton(context, "Sell", p.negative, 0xFFFFFFFF.toInt()) {
            Dialogs.showCommodityOrderDialog(context, selectedCommodity, OrderSide.SELL, currentBestBid, controller, p)
        }
        buyBtnTv = buyBtn
        sellBtnTv = sellBtn
        btnRow.addView(buyBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = UiTheme.dp(context, 6f) })
        btnRow.addView(sellBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { leftMargin = UiTheme.dp(context, 6f) })
        chartCard.addView(btnRow)
        content.addView(chartCard)

        // Order Book Depth Ladder
        val bookCard = UiTheme.card(context, p).apply { layoutParams = UiTheme.marginTop(context, 10f) }
        bookCard.addView(UiTheme.label(context, "ORDER BOOK DEPTH (BIDS / ASKS)", 10.5f, p.textSecondary, bold = true))
        val cols = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = UiTheme.marginTop(context, 8f)
        }
        val bidCol = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val askCol = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        bidColView = bidCol
        askColView = askCol
        cols.addView(bidCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        cols.addView(askCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        bookCard.addView(cols)
        content.addView(bookCard)

        // Player Open Orders
        val myOrders = snap.commodityOrders.filter { it.isPlayer && it.remaining > 0L }
        if (myOrders.isNotEmpty()) {
            val myCard = UiTheme.card(context, p).apply { layoutParams = UiTheme.marginTop(context, 10f) }
            myCard.addView(UiTheme.label(context, "YOUR OPEN LIMIT ORDERS (FILL ON CROSS)", 10.5f, p.textSecondary, bold = true))
            myOrders.forEach { ord ->
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    layoutParams = UiTheme.marginTop(context, 6f)
                }
                row.addView(
                    UiTheme.label(context, "${ord.side.name} ${ord.remaining}/${ord.quantity} ${ord.commodity.shortName} @ ${GameMath.formatCoins(ord.priceCoins)}", 12f, p.textPrimary, tabular = true),
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                )
                val cancelLabel = if (ord.side == OrderSide.BUY) "Cancel (-1%)" else "Cancel"
                row.addView(UiTheme.pillButton(context, cancelLabel, p.surfaceHigh, p.negative, p.stroke, 11f) {
                    controller.cancelOrder(ord.id)
                })
                myCard.addView(row)
            }
            content.addView(myCard)
        }
    }

    private fun bindDynamicValues(snap: GameSnapshot, p: Palette) {
        tickHeaderTv?.text = if (EditionConfig.IS_PLAYTESTER) {
            "Tick #${snap.marketTick} • Fee ${GameMath.formatBps(snap.effectiveTaxBps)} burned • 3 AI Bot Archetypes active"
        } else {
            "Cozy Bazaar • Service Fee ${GameMath.formatBps(snap.effectiveTaxBps)}"
        }

        if (subTab == SubTab.COMMODITIES) {
            CommodityType.entries.forEach { ct ->
                val owned = snap.commodities[ct] ?: 0L
                commodityChipTvs[ct]?.text = "${ct.shortName} ($owned)"
            }
            val histAll = snap.priceHistory.filter { it.commodity == selectedCommodity }
            val hist = if (windowLong) histAll else histAll.takeLast(24)
            val prices = hist.map { it.priceCoins }
            val latest = prices.lastOrNull() ?: selectedCommodity.basePrice
            val first = prices.firstOrNull() ?: latest
            val delta = latest - first
            val pctBps = if (first > 0L) (delta * 10_000L) / first else 0L
            val trendColor = if (delta >= 0L) p.positive else p.negative

            chartPriceTv?.text = "${GameMath.formatCoins(latest)} Coins"
            chartDeltaTv?.apply {
                text = "${if (delta >= 0) "+" else ""}$delta (${GameMath.formatBps(pctBps)})"
                setTextColor(trendColor)
            }
            sparklineView?.apply {
                values = if (prices.size >= 2) prices else listOf(latest, latest)
                lineColor = trendColor
            }

            currentBestBid = MarketEngine.bestBid(snap.commodityOrders, selectedCommodity) ?: latest
            currentBestAsk = MarketEngine.bestAsk(snap.commodityOrders, selectedCommodity) ?: latest
            buyBtnTv?.text = "Buy @ ${GameMath.formatCoins(currentBestAsk)}"
            sellBtnTv?.text = "Sell @ ${GameMath.formatCoins(currentBestBid)}"

            bidColView?.let { bidCol ->
                bidCol.removeAllViews()
                bidCol.addView(UiTheme.label(context, "BIDS (BUY)", 10f, p.positive, bold = true))
                snap.commodityOrders
                    .filter { it.commodity == selectedCommodity && it.side == OrderSide.BUY && it.remaining > 0L }
                    .sortedByDescending { it.priceCoins }
                    .take(5)
                    .forEach { ord ->
                        bidCol.addView(UiTheme.label(context, "${GameMath.formatCoins(ord.priceCoins)}  ×${ord.remaining}  ${if (ord.isPlayer) "★" else ""}", 11.5f, p.positive, tabular = true))
                    }
            }
            askColView?.let { askCol ->
                askCol.removeAllViews()
                askCol.addView(UiTheme.label(context, "ASKS (SELL)", 10f, p.negative, bold = true))
                snap.commodityOrders
                    .filter { it.commodity == selectedCommodity && it.side == OrderSide.SELL && it.remaining > 0L }
                    .sortedBy { it.priceCoins }
                    .take(5)
                    .forEach { ord ->
                        askCol.addView(UiTheme.label(context, "${GameMath.formatCoins(ord.priceCoins)}  ×${ord.remaining}  ${if (ord.isPlayer) "★" else ""}", 11.5f, p.negative, tabular = true))
                    }
            }
        }

        feedCardView?.let { feedCard ->
            feedCard.removeAllViews()
            val feedTitle = if (EditionConfig.IS_PLAYTESTER) "SIMULATED EXCHANGE TAPE" else "RECENT BAZAAR TRADES"
            feedCard.addView(UiTheme.label(context, feedTitle, 10.5f, p.textSecondary, bold = true))
            snap.recentEvents.take(6).forEach { ev ->
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    layoutParams = UiTheme.marginTop(context, 6f)
                }
                val badgeColor = ev.archetype?.badgeArgb ?: p.accent
                val tag = ev.archetype?.label?.take(4)?.uppercase() ?: "YOU"
                row.addView(UiTheme.label(context, tag, 9.5f, badgeColor, bold = true).apply {
                    layoutParams = LinearLayout.LayoutParams(UiTheme.dp(context, 40f), LinearLayout.LayoutParams.WRAP_CONTENT)
                })
                row.addView(UiTheme.label(context, ev.summary, 11.5f, p.textPrimary, singleLine = true), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                feedCard.addView(row)
            }
        }
    }

    private fun buildCatSeedsStructure(snap: GameSnapshot, p: Palette) {
        val listingsCard = UiTheme.card(context, p).apply { layoutParams = UiTheme.marginTop(context, 10f) }
        listingsCard.addView(UiTheme.label(context, "CAT SEED LISTINGS (${snap.catListings.size})", 10.5f, p.textSecondary, bold = true))
        listingsCard.addView(UiTheme.label(context, "Tip: Tap any cat in Habitat/Scout to list its canonical seed.", 11f, p.textSecondary))

        snap.catListings.forEach { lst ->
            val fair = MarketEngine.estimateCatFairValue(lst.traits)
            val diffTag = when {
                lst.priceCoins < (fair * 96L) / 100L -> "DEAL"
                lst.priceCoins > (fair * 115L) / 100L -> "HIGH"
                else -> "FAIR"
            }
            val diffColor = when (diffTag) {
                "DEAL" -> p.positive
                "HIGH" -> p.warning
                else -> p.textSecondary
            }

            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = UiTheme.marginTop(context, 10f)
            }
            row.addView(CatCanvasView(context).apply {
                traits = lst.traits
                animateIdle = false
                layoutParams = LinearLayout.LayoutParams(UiTheme.dp(context, 48f), UiTheme.dp(context, 48f))
            })
            val meta = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(UiTheme.dp(context, 8f), 0, UiTheme.dp(context, 6f), 0)
            }
            meta.addView(UiTheme.label(context, "${lst.traits.displayName} • ${lst.sellerName}", 12.5f, p.textPrimary, bold = true, singleLine = true))
            meta.addView(UiTheme.label(context, "${lst.traits.rarity.displayName} ${lst.traits.pattern.displayName} • +${lst.traits.baseYieldPerMin}/m", 11f, lst.traits.rarity.colorArgb, singleLine = true))
            meta.addView(UiTheme.label(context, "Est. ${GameMath.formatCoins(fair)} • $diffTag", 10f, diffColor, bold = true, tabular = true))
            row.addView(meta, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

            if (lst.isPlayer) {
                val merchantLv = snap.skillLevel(SkillType.MERCHANTING)
                val fee = GameMath.calculateCancelFee(lst.priceCoins, merchantLevel = merchantLv)
                row.addView(UiTheme.pillButton(context, "Cancel (-${GameMath.formatCompact(fee)}c)", p.surfaceHigh, p.negative, p.stroke, 10.5f) {
                    controller.cancelListing(lst.id)
                })
            } else {
                row.addView(UiTheme.pillButton(context, "${GameMath.formatCompact(lst.priceCoins)}c", p.accent, UiTheme.onAccent(p), sizeSp = 11.5f) {
                    controller.buyListing(lst.id) { UiTheme.celebrateHaptic(this) }
                })
            }
            listingsCard.addView(row)
        }
        content.addView(listingsCard)
    }

    private fun buildBountiesStructure(snap: GameSnapshot, p: Palette) {
        content.addView(
            UiTheme.pillButton(context, "+ Post Trait Bounty (Auto-Match)", p.accent, UiTheme.onAccent(p)) {
                Dialogs.showCreateBountyDialog(context, controller, p)
            }.apply { layoutParams = UiTheme.marginTop(context, 10f) }
        )

        val card = UiTheme.card(context, p).apply { layoutParams = UiTheme.marginTop(context, 10f) }
        card.addView(UiTheme.label(context, "ACTIVE TRAIT BOUNTIES (${snap.traitBounties.size})", 10.5f, p.textSecondary, bold = true))

        snap.traitBounties.forEach { bnt ->
            val matchCat = if (!bnt.isPlayer) {
                snap.cats.firstOrNull { !it.isListed && !it.isSandbox && MarketEngine.matchesBounty(it.traits, bnt) }
            } else null

            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = UiTheme.marginTop(context, 10f)
            }
            val meta = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, 0, UiTheme.dp(context, 8f), 0)
            }
            val patText = bnt.requiredPattern?.displayName ?: "Any pattern"
            meta.addView(UiTheme.label(context, "${bnt.minRarity.displayName}+ • $patText • ≥${bnt.minYieldPerMin}/m", 12.5f, bnt.minRarity.colorArgb, bold = true, singleLine = true))
            meta.addView(UiTheme.label(context, "By ${bnt.buyerName} • Offer ${GameMath.formatCoins(bnt.offerCoins)} Coins", 11f, p.textSecondary, tabular = true))
            row.addView(meta, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

            when {
                bnt.isPlayer -> {
                    val merchantLv = snap.skillLevel(SkillType.MERCHANTING)
                    val fee = GameMath.calculateCancelFee(bnt.offerCoins, merchantLevel = merchantLv)
                    row.addView(UiTheme.pillButton(context, "Cancel (-${GameMath.formatCompact(fee)}c)", p.surfaceHigh, p.negative, p.stroke, 10.5f) {
                        controller.cancelBounty(bnt.id)
                    })
                }
                matchCat != null -> row.addView(UiTheme.pillButton(context, "Fill!", p.positive, 0xFF0A1412.toInt(), sizeSp = 11.5f) {
                    controller.fulfillBounty(bnt.id, matchCat.id) { UiTheme.celebrateHaptic(this) }
                })
                else -> row.addView(UiTheme.label(context, "No match", 10.5f, p.textSecondary))
            }
            card.addView(row)
        }
        content.addView(card)
    }
}
