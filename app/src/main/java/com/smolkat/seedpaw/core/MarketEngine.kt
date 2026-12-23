package com.smolkat.seedpaw.core

/**
 * Pure deterministic market matching engine + 3 autonomous AI trader archetypes.
 * Operates strictly on immutable lists/Long prices so it runs identically in unit tests
 * and inside atomic SQLite transactions in production.
 */
object MarketEngine {
    const val ORDER_EXPIRY_TICKS = 48L

    /** Checks whether a cat's traits satisfy a TraitBounty rule. */
    fun matchesBounty(traits: CatTraits, bounty: TraitBounty): Boolean {
        if (traits.rarity.ordinal < bounty.minRarity.ordinal) return false
        if (bounty.requiredPattern != null && traits.pattern != bounty.requiredPattern) return false
        if (traits.baseYieldPerMin < bounty.minYieldPerMin) return false
        return true
    }

    /** Estimates fair value in Coins for a cat seed based on rarity, pattern, and yield. */
    fun estimateCatFairValue(traits: CatTraits): Long {
        val floor = traits.rarity.marketFloorCoins
        val yieldRange = (traits.rarity.baseYieldMax - traits.rarity.baseYieldMin).coerceAtLeast(1L)
        val yieldRatioBps = ((traits.baseYieldPerMin - traits.rarity.baseYieldMin) * 10_000L / yieldRange)
            .coerceIn(0L, 12_000L)
        val yieldPremium = (floor * yieldRatioBps) / 25_000L
        val patternPremium = (floor * traits.pattern.yieldBonusBps.toLong()) / 10_000L
        return (floor + yieldPremium + patternPremium).coerceAtLeast(40L)
    }

    /** Computes simple moving average price from recent PricePoints for a commodity. */
    fun movingAverage(history: List<PricePoint>, commodity: CommodityType, window: Int = 12): Long {
        val relevant = history.filter { it.commodity == commodity }.takeLast(window)
        if (relevant.isEmpty()) return commodity.basePrice
        var sum = 0L
        for (p in relevant) sum += p.priceCoins
        return (sum / relevant.size.toLong()).coerceAtLeast(commodity.minPrice)
    }

    /** Best bid (highest buy price) and best ask (lowest sell price) for a commodity. */
    fun bestBid(orders: List<CommodityOrder>, commodity: CommodityType): Long? =
        orders.filter {
            it.commodity == commodity && it.side == OrderSide.BUY && it.remaining > 0L &&
                (it.status == OrderStatus.OPEN || it.status == OrderStatus.PARTIAL)
        }.maxOfOrNull { it.priceCoins }

    fun bestAsk(orders: List<CommodityOrder>, commodity: CommodityType): Long? =
        orders.filter {
            it.commodity == commodity && it.side == OrderSide.SELL && it.remaining > 0L &&
                (it.status == OrderStatus.OPEN || it.status == OrderStatus.PARTIAL)
        }.minOfOrNull { it.priceCoins }

    /**
     * Generates a deterministic AI-trader tick mutation describing new orders,
     * listing fills, bounty matches, and updated commodity price prints.
     */
    data class BotTickOutput(
        val newOrders: List<CommodityOrder>,
        val newListings: List<CatListing>,
        val newBounties: List<TraitBounty>,
        val pricePoints: List<PricePoint>,
        val events: List<TradeEvent>,
        val filledListingIds: List<Long>,
        val filledBountyIds: List<Long>,
        val coinsEarnedByPlayer: Long,
        val taxBurnedForPlayer: Long
    )

    fun simulateBotTick(
        tick: Long,
        entropySeed: Long,
        existingOrders: List<CommodityOrder>,
        existingListings: List<CatListing>,
        existingBounties: List<TraitBounty>,
        priceHistory: List<PricePoint>,
        marketSavvyCount: Int,
        nextIdStart: Long,
        shockMultiplierBps: Long = 10_000L,
        merchantLevel: Int = 1,
        savvyBonusBpsOverride: Long? = null
    ): BotTickOutput {
        val rng = SplitMix64(entropySeed xor SplitMix64.mix64(tick * 131L + 7L))
        var nextId = nextIdStart
        val newOrders = mutableListOf<CommodityOrder>()
        val newListings = mutableListOf<CatListing>()
        val newBounties = mutableListOf<TraitBounty>()
        val pricePoints = mutableListOf<PricePoint>()
        val events = mutableListOf<TradeEvent>()
        val filledListingIds = mutableListOf<Long>()
        val filledBountyIds = mutableListOf<Long>()
        var coinsToPlayer = 0L
        var taxBurnedForPlayer = 0L

        // 1. Update commodity price prints + Arbitrage Flipper & Whale Breeder book liquidity
        for (commodity in CommodityType.entries) {
            val sma = movingAverage(priceHistory, commodity, 10)
            val driftBps = rng.nextIntRange(-380, 400).toLong()
            val reversionBps = ((commodity.basePrice - sma) * 900L) / commodity.basePrice.coerceAtLeast(1L)
            val targetPrice = ((sma * (10_000L + driftBps + reversionBps)) / 10_000L * shockMultiplierBps / 10_000L)
                .coerceIn(commodity.minPrice, commodity.maxPrice)
            val volume = rng.nextLongRange(2L, 18L)
            pricePoints.add(PricePoint(tick, commodity, targetPrice, volume))

            // Arbitrage Flippers place tight bid/ask spread around target price.
            val spreadBps = rng.nextIntRange(220, 520).toLong()
            val bidPrice = ((targetPrice * (10_000L - spreadBps)) / 10_000L)
                .coerceIn(commodity.minPrice, commodity.maxPrice)
            val askPrice = ((targetPrice * (10_000L + spreadBps)) / 10_000L)
                .coerceIn(bidPrice + 1L, commodity.maxPrice)
            val bidQty = rng.nextLongRange(2L, 10L)
            val askQty = rng.nextLongRange(2L, 10L)

            newOrders.add(
                CommodityOrder(
                    id = nextId++,
                    commodity = commodity,
                    side = OrderSide.BUY,
                    priceCoins = bidPrice,
                    quantity = bidQty,
                    remaining = bidQty,
                    ownerName = "ArbBot-${rng.nextIntRange(10, 99)}",
                    isPlayer = false,
                    archetype = BotArchetype.ARBITRAGE_FLIPPER,
                    status = OrderStatus.OPEN,
                    createdAtTick = tick
                )
            )
            newOrders.add(
                CommodityOrder(
                    id = nextId++,
                    commodity = commodity,
                    side = OrderSide.SELL,
                    priceCoins = askPrice,
                    quantity = askQty,
                    remaining = askQty,
                    ownerName = "ArbBot-${rng.nextIntRange(10, 99)}",
                    isPlayer = false,
                    archetype = BotArchetype.ARBITRAGE_FLIPPER,
                    status = OrderStatus.OPEN,
                    createdAtTick = tick
                )
            )

            // Whale Breeders add bulk demand for Catalysts & Baits to fuel fusion sinks.
            if (commodity != CommodityType.CATNIP_SHARD && rng.nextChanceBps(4500)) {
                val whaleBid = ((targetPrice * 9_700L) / 10_000L).coerceIn(commodity.minPrice, commodity.maxPrice)
                val whaleQty = rng.nextLongRange(5L, 20L)
                newOrders.add(
                    CommodityOrder(
                        id = nextId++,
                        commodity = commodity,
                        side = OrderSide.BUY,
                        priceCoins = whaleBid,
                        quantity = whaleQty,
                        remaining = whaleQty,
                        ownerName = "Whale-${rng.nextIntRange(1, 9)}",
                        isPlayer = false,
                        archetype = BotArchetype.WHALE_BREEDER,
                        status = OrderStatus.OPEN,
                        createdAtTick = tick
                    )
                )
            }
        }

        // 2. Casual Collectors place Trait Bounties for missing Common..Epic patterns.
        val openBotBounties = existingBounties.count { !it.isPlayer }
        if (openBotBounties < 7) {
            val rarityRoll = rng.nextBps()
            val minRarity = when {
                rarityRoll < 4000 -> Rarity.COMMON
                rarityRoll < 7000 -> Rarity.UNCOMMON
                rarityRoll < 8900 -> Rarity.RARE
                rarityRoll < 9800 -> Rarity.EPIC
                else -> Rarity.MYTHIC
            }
            val pattern = if (rng.nextChanceBps(7500)) {
                CoatPattern.entries[rng.nextInt(CoatPattern.entries.size)]
            } else {
                null
            }
            val minYield = minRarity.baseYieldMin + rng.nextLongBound(
                (minRarity.baseYieldMax - minRarity.baseYieldMin).coerceAtLeast(1L) / 2L + 1L
            )
            val bountyMultPct = rng.nextIntRange(108, 148).toLong() + when {
                merchantLevel >= 50 -> 30L
                merchantLevel >= 30 -> 20L
                else -> 0L
            }
            val patternBonus = if (pattern != null) (minRarity.marketFloorCoins * pattern.yieldBonusBps.toLong()) / 10_000L else 0L
            val offer = (((minRarity.marketFloorCoins + patternBonus) * bountyMultPct) / 100L).coerceAtLeast(60L)
            val collectorName = "Collector-${rng.nextIntRange(100, 999)}"
            newBounties.add(
                TraitBounty(
                    id = nextId++,
                    buyerName = collectorName,
                    isPlayer = false,
                    archetype = BotArchetype.CASUAL_COLLECTOR,
                    minRarity = minRarity,
                    requiredPattern = pattern,
                    minYieldPerMin = minYield,
                    offerCoins = offer,
                    createdAtTick = tick
                )
            )
            events.add(
                TradeEvent(
                    id = nextId++,
                    tick = tick,
                    summary = "$collectorName posted bounty: ${minRarity.displayName} ${pattern?.displayName ?: "Any"} (>=${minYield}/m)",
                    coinsAmount = offer,
                    archetype = BotArchetype.CASUAL_COLLECTOR
                )
            )
        }

        // 3. Bots periodically list fresh cat seeds for buyout.
        val openBotListings = existingListings.count { !it.isPlayer }
        if (openBotListings < 9) {
            val traits = CatGenerator.fromRawSeed(rng.nextLong())
            val archetype = when (rng.nextInt(3)) {
                0 -> BotArchetype.CASUAL_COLLECTOR
                1 -> BotArchetype.ARBITRAGE_FLIPPER
                else -> BotArchetype.WHALE_BREEDER
            }
            val markupBps = when (archetype) {
                BotArchetype.CASUAL_COLLECTOR -> rng.nextIntRange(9200, 11200).toLong()
                BotArchetype.ARBITRAGE_FLIPPER -> rng.nextIntRange(10300, 12600).toLong()
                BotArchetype.WHALE_BREEDER -> rng.nextIntRange(9600, 11800).toLong()
            }
            val fair = estimateCatFairValue(traits)
            val price = ((fair * markupBps) / 10_000L * shockMultiplierBps / 10_000L).coerceAtLeast(50L)
            newListings.add(
                CatListing(
                    id = nextId++,
                    catEntityId = null,
                    traits = traits,
                    priceCoins = price,
                    sellerName = "${archetype.label}-${rng.nextIntRange(10, 99)}",
                    isPlayer = false,
                    archetype = archetype,
                    createdAtTick = tick,
                    expiresAtTick = tick + ORDER_EXPIRY_TICKS
                )
            )
        }

        // 4. Bots may buy underpriced player cat listings (up to fair value + spread).
        for (listing in existingListings) {
            if (!listing.isPlayer) continue
            val fair = estimateCatFairValue(listing.traits)
            val buyThreshold = when {
                listing.priceCoins <= fair -> 5500
                listing.priceCoins <= (fair * 120L) / 100L -> 2200
                else -> 300
            }
            if (rng.nextChanceBps(buyThreshold)) {
                val buyer = if (listing.traits.rarity.ordinal <= Rarity.UNCOMMON.ordinal) {
                    BotArchetype.WHALE_BREEDER
                } else {
                    BotArchetype.ARBITRAGE_FLIPPER
                }
                val tax = GameMath.calculateMarketTax(listing.priceCoins, marketSavvyCount, merchantLevel = merchantLevel, savvyBonusBpsOverride = savvyBonusBpsOverride)
                val net = (listing.priceCoins - tax).coerceAtLeast(0L)
                filledListingIds.add(listing.id)
                coinsToPlayer += net
                taxBurnedForPlayer += tax
                events.add(
                    TradeEvent(
                        id = nextId++,
                        tick = tick,
                        summary = "${buyer.label} bought ${listing.traits.displayName} (${listing.traits.rarity.displayName})",
                        coinsAmount = listing.priceCoins,
                        archetype = buyer
                    )
                )
            }
        }

        return BotTickOutput(
            newOrders = newOrders,
            newListings = newListings,
            newBounties = newBounties,
            pricePoints = pricePoints,
            events = events,
            filledListingIds = filledListingIds,
            filledBountyIds = filledBountyIds,
            coinsEarnedByPlayer = coinsToPlayer,
            taxBurnedForPlayer = taxBurnedForPlayer
        )
    }

    data class RestingOrderMatch(
        val playerOrderId: Long,
        val botOrderId: Long,
        val commodity: CommodityType,
        val playerSide: OrderSide,
        val fillQty: Long,
        val executionPrice: Long,
        val playerLimitPrice: Long
    )

    data class RestingBountyMatch(
        val bountyId: Long,
        val listingId: Long,
        val traits: CatTraits,
        val listingPriceCoins: Long,
        val bountyOfferCoins: Long,
        val sellerArchetype: BotArchetype?
    )

    /**
     * Crosses resting player commodity limit orders against open bot orders (price-time priority).
     * Executes at the incoming bot order's price when it crosses the player's limit price,
     * giving price improvement on BUY fills and >= limit on SELL fills.
     */
    fun matchRestingPlayerOrders(
        playerOrders: List<CommodityOrder>,
        botOrders: List<CommodityOrder>
    ): List<RestingOrderMatch> {
        val botRem = botOrders
            .filter { !it.isPlayer && it.remaining > 0L && (it.status == OrderStatus.OPEN || it.status == OrderStatus.PARTIAL) }
            .associate { it.id to it.remaining }
            .toMutableMap()
        val matches = mutableListOf<RestingOrderMatch>()

        val sortedPlayer = playerOrders
            .filter { it.isPlayer && it.remaining > 0L && (it.status == OrderStatus.OPEN || it.status == OrderStatus.PARTIAL) }
            .sortedWith(compareBy<CommodityOrder> { it.createdAtTick }.thenBy { it.id })

        for (pOrd in sortedPlayer) {
            var rem = pOrd.remaining
            val opposing = botOrders.filter {
                !it.isPlayer &&
                    it.commodity == pOrd.commodity &&
                    it.side != pOrd.side &&
                    (botRem[it.id] ?: 0L) > 0L &&
                    if (pOrd.side == OrderSide.BUY) it.priceCoins <= pOrd.priceCoins else it.priceCoins >= pOrd.priceCoins
            }.sortedWith(
                if (pOrd.side == OrderSide.BUY) compareBy<CommodityOrder> { it.priceCoins }.thenBy { it.id }
                else compareByDescending<CommodityOrder> { it.priceCoins }.thenBy { it.id }
            )

            for (bOrd in opposing) {
                if (rem <= 0L) break
                val avail = botRem[bOrd.id] ?: 0L
                if (avail <= 0L) continue
                val fill = minOf(rem, avail)
                rem -= fill
                botRem[bOrd.id] = avail - fill
                matches.add(
                    RestingOrderMatch(
                        playerOrderId = pOrd.id,
                        botOrderId = bOrd.id,
                        commodity = pOrd.commodity,
                        playerSide = pOrd.side,
                        fillQty = fill,
                        executionPrice = bOrd.priceCoins,
                        playerLimitPrice = pOrd.priceCoins
                    )
                )
            }
        }
        return matches
    }

    /**
     * Crosses resting player trait bounties against available AI cat listings.
     */
    fun matchRestingPlayerBounties(
        playerBounties: List<TraitBounty>,
        botListings: List<CatListing>
    ): List<RestingBountyMatch> {
        val usedListings = mutableSetOf<Long>()
        val matches = mutableListOf<RestingBountyMatch>()
        val sortedBounties = playerBounties
            .filter { it.isPlayer }
            .sortedWith(compareByDescending<TraitBounty> { it.offerCoins }.thenBy { it.id })
        val sortedListings = botListings
            .filter { !it.isPlayer }
            .sortedWith(compareBy<CatListing> { it.priceCoins }.thenBy { it.id })

        for (bounty in sortedBounties) {
            val hit = sortedListings.firstOrNull { lst ->
                lst.id !in usedListings &&
                    lst.priceCoins <= bounty.offerCoins &&
                    matchesBounty(lst.traits, bounty)
            } ?: continue
            usedListings.add(hit.id)
            matches.add(
                RestingBountyMatch(
                    bountyId = bounty.id,
                    listingId = hit.id,
                    traits = hit.traits,
                    listingPriceCoins = hit.priceCoins,
                    bountyOfferCoins = bounty.offerCoins,
                    sellerArchetype = hit.archetype
                )
            )
        }
        return matches
    }
}
