package com.smolkat.seedpaw.core

/**
 * Strictly integer-based (Long) economy math.
 * Never uses Float or Double for currency balances, fees, taxes, or order matching.
 */
object GameMath {
    const val BASE_MARKET_TAX_BPS = 250L       // 2.50% burned on every completed sale
    const val MIN_MARKET_TAX_BPS = 50L         // Floor 0.50% even with full Market Savvy roster
    const val SAVVY_PERK_DISCOUNT_BPS = 25L    // -0.25% per Market Savvy cat owned
    const val LISTING_CANCEL_FEE_BPS = 100L    // 1.00% listing cancellation/expiry fee
    const val LISTING_CANCEL_MIN_FEE = 10L
    const val SCOUT_COIN_COST = 240L
    const val ASTRAL_SCOUT_COIN_COST = 2_400L
    const val PARTY_COST_COINS = 1_200L
    const val PARTY_COST_SHARDS = 2L
    const val PARTY_DURATION_MINUTES = 10
    const val MAX_PURR_ENERGY = 5
    const val MAX_OFFLINE_SECONDS = 86_400L    // 24 hours max delta tick
    const val HABITAT_BASE_VISITORS_PER_HR = 3L
    const val CATDEX_YIELD_BPS_PER_STAMP = 150L // +1.5% permanent yield per unique stamp
    const val HARMONY_BPS_PER_EXTRA_PATTERN = 400L // +4.0% per distinct active pattern beyond 1st
    const val BASE_HABITAT_SLOTS = 4
    const val MAX_EXTRA_HABITAT_SLOTS = 6

    fun habitatCapacity(ownedToysCount: Int, extraSlots: Int): Int =
        BASE_HABITAT_SLOTS + ownedToysCount + extraSlots.coerceIn(0, MAX_EXTRA_HABITAT_SLOTS)

    /** Exponential slot upgrade sink: 600c, 2.4k, 9.6k, 38.4k, 153.6k, 614.4k */
    fun habitatSlotUpgradeCost(currentExtraSlots: Int): Long {
        var mult = 1L
        val steps = currentExtraSlots.coerceIn(0, MAX_EXTRA_HABITAT_SLOTS)
        for (i in 0 until steps) mult *= 4L
        return 600L * mult
    }

    /** Harmony bonus bps from having diverse coat patterns active simultaneously in Habitat. */
    fun calculateHarmonyBonusBps(cats: List<CatEntity>): Long {
        val activePatterns = cats
            .filter { !it.isListed && !it.isSandbox && it.inHabitat }
            .map { it.traits.pattern }
            .toSet()
            .size
        return ((activePatterns - 1).coerceAtLeast(0).toLong() * HARMONY_BPS_PER_EXTRA_PATTERN)
    }

    fun calculatePurrGiftCoins(totalYieldPerMin: Long): Long =
        maxOf(12L, (totalYieldPerMin * 45L) / 100L)

    /** Calculates market tax in Coins burned using effective fee bps (with Merchanting Lv7 bonus). */
    fun calculateMarketTax(grossCoins: Long, marketSavvyCount: Int, merchantLevel: Int = 1): Long {
        if (grossCoins <= 0L) return 0L
        val effectiveBps = effectiveMarketTaxBps(marketSavvyCount, merchantLevel)
        return ((grossCoins * effectiveBps) / 10_000L).coerceAtLeast(if (grossCoins >= 40L) 1L else 0L)
    }

    fun effectiveMarketTaxBps(marketSavvyCount: Int, merchantLevel: Int = 1): Long {
        val perkDiscount = marketSavvyCount.toLong() * SAVVY_PERK_DISCOUNT_BPS
        val skillDiscount = if (merchantLevel >= 7) 50L else 0L
        return (BASE_MARKET_TAX_BPS - perkDiscount - skillDiscount).coerceIn(MIN_MARKET_TAX_BPS, BASE_MARKET_TAX_BPS)
    }

    fun calculateCancelFee(listingPriceCoins: Long, merchantLevel: Int = 1): Long {
        if (listingPriceCoins <= 0L || merchantLevel >= 12) return 0L
        val pct = (listingPriceCoins * LISTING_CANCEL_FEE_BPS) / 10_000L
        return pct.coerceAtLeast(LISTING_CANCEL_MIN_FEE).coerceAtMost(listingPriceCoins)
    }

    /**
     * Sanctuary Fusion cost for retiring 3 cats of [rarity] into 1 cat of next tier.
     * Discounted by Alchemist perk (-5% each, capped at -25%), Alchemy Lv8 (-15%), and Catalyst (-50%).
     */
    fun calculateFusionCost(
        rarity: Rarity,
        alchemistCount: Int,
        useCatalyst: Boolean,
        alchemyLevel: Int = 1,
        relicFusionDiscountBps: Long = 0L
    ): Long {
        val base = rarity.fusionCostCoins
        if (base <= 0L) return 0L
        val perkDiscountBps = (alchemistCount.toLong() * 500L).coerceAtMost(2_500L)
        val skillDiscountBps = if (alchemyLevel >= 8) 1_500L else 0L
        val totalDiscount = (perkDiscountBps + skillDiscountBps + relicFusionDiscountBps).coerceAtMost(6_000L)
        var cost = (base * (10_000L - totalDiscount)) / 10_000L
        if (useCatalyst) {
            cost /= 2L
        }
        return cost.coerceAtLeast(20L)
    }

    /** Calculates total habitat appeal score from food and permanently owned toys. */
    fun calculateHabitatAppeal(activeFood: FoodTier?, ownedToys: Set<ToyItem>): Int {
        val foodAppeal = activeFood?.appealScore ?: 0
        var toyAppeal = 0
        for (toy in ownedToys) toyAppeal += toy.appealScore
        return 10 + foodAppeal + toyAppeal
    }

    /**
     * Total passive yield per minute across equipped habitat cats,
     * amplified by toys, Catdex stamps, Chronicles relics, Hero Bell gear, and Zen Purr perks.
     */
    fun calculateTotalYieldPerMin(
        cats: List<CatEntity>,
        ownedToys: Set<ToyItem>,
        catdexStampCount: Int,
        includeOfflineBonus: Boolean,
        caretakingLevel: Int = 1,
        relicYieldBps: Long = 0L,
        heroBellRank: Int = 0
    ): Long {
        val activeCats = cats.filter { !it.isListed && !it.isSandbox && it.inHabitat }
        if (activeCats.isEmpty()) return 0L
        var baseSum = 0L
        var zenCount = 0
        for (cat in activeCats) {
            baseSum += cat.traits.baseYieldPerMin
            if (cat.traits.perk == PassivePerk.ZEN_PURR) zenCount++
        }
        var bonusBps = catdexStampCount.toLong() * CATDEX_YIELD_BPS_PER_STAMP
        bonusBps += calculateHarmonyBonusBps(activeCats)
        bonusBps += SanctuaryRoom.highestUnlocked(caretakingLevel).bonusYieldBps
        bonusBps += relicYieldBps
        bonusBps += heroBellRank.coerceIn(0, ForageGear.MAX_RANK).toLong() * 1_200L
        for (toy in ownedToys) {
            bonusBps += toy.yieldBonusBps.toLong()
        }
        if (includeOfflineBonus) {
            bonusBps += (zenCount.toLong() * 600L).coerceAtMost(3_000L)
        }
        return (baseSum * (10_000L + bonusBps)) / 10_000L
    }

    /**
     * Bounded offline progression calculation with monotonic clock tamper protection.
     * If wall-clock delta disagrees wildly with monotonic delta (device reboot excluded),
     * we clamp to the smaller trusted delta to stop time-manipulation exploits.
     */
    fun calculateOfflineReport(
        lastWallMillis: Long,
        nowWallMillis: Long,
        lastElapsedMillis: Long,
        nowElapsedMillis: Long,
        cats: List<CatEntity>,
        ownedToys: Set<ToyItem>,
        activeFood: FoodTier?,
        foodRemainingMinutes: Int,
        catdexStampCount: Int,
        entropySeed: Long
    ): OfflineReport {
        val wallDeltaSec = ((nowWallMillis - lastWallMillis) / 1000L).coerceAtLeast(0L)
        val sameBoot = nowElapsedMillis >= lastElapsedMillis && lastElapsedMillis > 0L
        var tampered = false
        val trustedDeltaSec = if (sameBoot) {
            val monoDeltaSec = (nowElapsedMillis - lastElapsedMillis) / 1000L
            // Allow 30 seconds drift between wall and monotonic clocks.
            if (wallDeltaSec > monoDeltaSec + 30L) {
                tampered = true
                monoDeltaSec
            } else {
                wallDeltaSec
            }
        } else {
            // Device likely rebooted; still strictly bounded by MAX_OFFLINE_SECONDS.
            wallDeltaSec
        }

        val cappedSec = trustedDeltaSec.coerceIn(0L, MAX_OFFLINE_SECONDS)
        if (cappedSec < 60L) {
            return OfflineReport(wallDeltaSec, cappedSec, 0L, 0L, 0L, 0, tampered)
        }

        val minutes = cappedSec / 60L
        val yieldPerMin = calculateTotalYieldPerMin(cats, ownedToys, catdexStampCount, includeOfflineBonus = true)
        val appeal = calculateHabitatAppeal(activeFood, ownedToys)
        val foodActiveMin = minutes.coerceAtMost(foodRemainingMinutes.toLong().coerceAtLeast(0L))
        val fedBonus = if (foodActiveMin > 0L) (yieldPerMin * foodActiveMin * 25L) / 100L else 0L
        val baseCoins = (yieldPerMin * minutes) + fedBonus

        val activeCats = cats.filter { !it.isListed && !it.isSandbox && it.inHabitat }
        val charmingCount = activeCats.count { it.traits.perk == PassivePerk.CHARMING }
        val foragerCount = activeCats.count { it.traits.perk == PassivePerk.FORAGER }
        val visitorRateMult = 100L + (charmingCount.toLong() * 8L).coerceAtMost(40L)
        val visitors = (((minutes * (HABITAT_BASE_VISITORS_PER_HR + appeal / 15L) * visitorRateMult) / 6_000L))
            .coerceIn(0L, 48L).toInt()

        val rng = SplitMix64(entropySeed xor cappedSec)
        val shardChanceBps = (400 + (activeFood?.rarityLuckBps ?: 0) / 2 + activeCats.count { it.traits.rarity.isHighTier } * 150)
            .coerceAtMost(3500)
        val baitChanceBps = (500 + foragerCount * 500).coerceAtMost(4000)

        var shards = 0L
        var baits = 0L
        for (i in 0 until visitors) {
            if (rng.nextChanceBps(shardChanceBps)) shards++
            if (rng.nextChanceBps(baitChanceBps)) baits++
        }

        return OfflineReport(
            elapsedSeconds = wallDeltaSec,
            cappedSeconds = cappedSec,
            coinsEarned = baseCoins.coerceAtLeast(0L),
            shardsEarned = shards,
            baitFound = baits,
            visitorsCount = visitors,
            clockTamperDetected = tampered
        )
    }

    /** Formats a Long balance cleanly with grouping separators (e.g. 12,450). */
    fun formatCoins(value: Long): String {
        val neg = value < 0L
        val abs = if (neg) {
            if (value == Long.MIN_VALUE) "9223372036854775808" else (-value).toString()
        } else {
            value.toString()
        }
        val sb = StringBuilder()
        var count = 0
        for (i in abs.length - 1 downTo 0) {
            if (count > 0 && count % 3 == 0) sb.append(',')
            sb.append(abs[i])
            count++
        }
        if (neg) sb.append('-')
        return sb.reverse().toString()
    }

    fun formatCompact(value: Long): String {
        val abs = if (value < 0L) -value else value
        val sign = if (value < 0L) "-" else ""
        return when {
            abs >= 1_000_000L -> "$sign${abs / 1_000_000L}.${(abs % 1_000_000L) / 100_000L}M"
            abs >= 10_000L -> "$sign${abs / 1_000L}.${(abs % 1_000L) / 100L}k"
            else -> formatCoins(value)
        }
    }

    fun formatBps(bps: Long): String {
        val whole = bps / 100L
        val frac = kotlin.math.abs(bps % 100L)
        return "$whole.${frac.toString().padStart(2, '0')}%"
    }

    fun formatDuration(seconds: Long): String {
        val s = seconds.coerceAtLeast(0L)
        val h = s / 3600L
        val m = (s % 3600L) / 60L
        return when {
            h > 0L -> "${h}h ${m}m"
            m > 0L -> "${m}m"
            else -> "${s}s"
        }
    }
}
