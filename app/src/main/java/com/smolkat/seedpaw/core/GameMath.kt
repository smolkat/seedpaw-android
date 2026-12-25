package com.smolkat.seedpaw.core

/**
 * Strictly integer-based (Long) economy math.
 * Never uses Float or Double for currency balances, fees, taxes, or order matching.
 */
object GameMath {
    const val BASE_MARKET_TAX_BPS = 250L       // 2.50% burned on every completed sale
    const val MIN_MARKET_TAX_BPS = 50L         // Floor 0.50% (0.35% at Merchanting Lv 40)
    const val SAVVY_BASE_DISCOUNT_BPS = 10L    // -0.10% at Common, scaled by rarity.perkPowerPct!
    const val LISTING_CANCEL_FEE_BPS = 100L    // 1.00% listing cancellation/expiry fee
    const val LISTING_CANCEL_MIN_FEE = 10L
    const val SCOUT_COIN_COST = 920L           // Calibrated > base EV (778c) & fair (~855c) so blind scouting is a sink!
    const val ASTRAL_SCOUT_COIN_COST = 2_800L  // Uncommon+ guaranteed, +2 pity
    const val PARTY_COST_COINS = 1_800L
    const val PARTY_COST_SHARDS = 2L
    const val PARTY_DURATION_MINUTES = 10
    const val MAX_PURR_ENERGY = 5
    const val MAX_OFFLINE_SECONDS = 86_400L    // 24 hours max delta tick
    const val HABITAT_BASE_VISITORS_PER_HR = 3L
    const val CATDEX_YIELD_BPS_PER_STAMP = 180L // +1.8% permanent yield per unique stamp
    const val HARMONY_BPS_PER_EXTRA_PATTERN = 450L // +4.5% per distinct active pattern element beyond 1st
    const val ASCENSION_YIELD_BPS_PER_STAR = 1_500L // +15% permanent yield per Ascension Star
    const val BASE_HABITAT_SLOTS = 4
    const val MAX_EXTRA_HABITAT_SLOTS = 6

    fun habitatCapacity(ownedToysCount: Int, extraSlots: Int): Int =
        BASE_HABITAT_SLOTS + ownedToysCount + extraSlots.coerceIn(0, MAX_EXTRA_HABITAT_SLOTS)

    /** Escalating coin tribute required to Ascend beyond Star 1 (prevents infinite spam-ascend exploit). */
    fun ascensionCoinRequirement(currentStars: Int): Long {
        if (currentStars <= 0) return 0L
        val next = (currentStars + 1).toLong()
        return 150_000L * next * next
    }

    /** Required Mythic/Sovereign boss kills to unlock the next Ascension Star. */
    fun ascensionMythicKillRequirement(currentStars: Int): Int =
        if (currentStars <= 0) 0 else currentStars + 1

    /** Exponential slot upgrade sink: 600c, 2.4k, 9.6k, 38.4k, 153.6k, 614.4k */
    fun habitatSlotUpgradeCost(currentExtraSlots: Int): Long {
        var mult = 1L
        val steps = currentExtraSlots.coerceIn(0, MAX_EXTRA_HABITAT_SLOTS)
        for (i in 0 until steps) mult *= 4L
        return 600L * mult
    }

    /** Harmony bonus bps from having diverse coat patterns (elements) active simultaneously. */
    fun calculateHarmonyBonusBps(cats: List<CatEntity>, alchemyLevel: Int = 1): Long {
        val activePatterns = cats
            .filter { !it.isListed && !it.isSandbox && it.inHabitat }
            .map { it.traits.pattern }
            .toSet()
            .size
        val base = (activePatterns - 1).coerceAtLeast(0).toLong() * HARMONY_BPS_PER_EXTRA_PATTERN
        return if (alchemyLevel >= 30) (base * 115L) / 100L else base
    }

    fun calculatePurrGiftCoins(totalYieldPerMin: Long, caretakingLevel: Int = 1): Long {
        val base = maxOf(14L, (totalYieldPerMin * 45L) / 100L)
        return if (caretakingLevel >= 20) (base * 112L) / 100L else base
    }

    /** Rarity-weighted Market Savvy discount power (in hundredths of a bps, summed cleanly). */
    fun marketSavvyDiscountBps(cats: List<CatEntity>): Long =
        cats.filter { !it.isListed && !it.isSandbox && it.inHabitat && it.traits.perk == PassivePerk.MARKET_SAVVY }
            .sumOf { (SAVVY_BASE_DISCOUNT_BPS * it.traits.rarity.perkPowerPct.toLong()) / 100L }

    /** Calculates market tax in Coins burned using rarity-scaled perks + Merchanting Lv bonus. */
    fun calculateMarketTax(
        grossCoins: Long,
        marketSavvyCount: Int,
        merchantLevel: Int = 1,
        savvyBonusBpsOverride: Long? = null
    ): Long {
        if (grossCoins <= 0L) return 0L
        val effectiveBps = effectiveMarketTaxBps(marketSavvyCount, merchantLevel, savvyBonusBpsOverride)
        return ((grossCoins * effectiveBps) / 10_000L).coerceAtLeast(if (grossCoins >= 40L) 1L else 0L)
    }

    fun effectiveMarketTaxBps(
        marketSavvyCount: Int,
        merchantLevel: Int = 1,
        savvyBonusBpsOverride: Long? = null
    ): Long {
        val perkDiscount = savvyBonusBpsOverride ?: (marketSavvyCount.toLong() * 25L)
        val skillDiscount = if (merchantLevel >= 7) 50L else 0L
        val floor = if (merchantLevel >= 40) 35L else MIN_MARKET_TAX_BPS
        return (BASE_MARKET_TAX_BPS - perkDiscount - skillDiscount).coerceIn(floor, BASE_MARKET_TAX_BPS)
    }

    fun calculateCancelFee(listingPriceCoins: Long, merchantLevel: Int = 1): Long {
        if (listingPriceCoins <= 0L || merchantLevel >= 12) return 0L
        val pct = (listingPriceCoins * LISTING_CANCEL_FEE_BPS) / 10_000L
        return pct.coerceAtLeast(LISTING_CANCEL_MIN_FEE).coerceAtMost(listingPriceCoins)
    }

    /**
     * Sanctuary Fusion cost for retiring 3 cats of [rarity] into 1 cat of next tier.
     * Discounted by Alchemist perk (scaled by rarity!), Alchemy Lv8/Lv40, Relics, and Catalyst (-50%).
     */
    fun calculateFusionCost(
        rarity: Rarity,
        alchemistCount: Int,
        useCatalyst: Boolean,
        alchemyLevel: Int = 1,
        relicFusionDiscountBps: Long = 0L,
        alchemistDiscountBpsOverride: Long? = null
    ): Long {
        val base = rarity.fusionCostCoins
        if (base <= 0L) return 0L
        val perkDiscountBps = (alchemistDiscountBpsOverride ?: (alchemistCount.toLong() * 350L)).coerceAtMost(3_000L)
        val skillDiscountBps = when {
            alchemyLevel >= 40 -> 2_500L
            alchemyLevel >= 8 -> 1_500L
            else -> 0L
        }
        val totalDiscount = (perkDiscountBps + skillDiscountBps + relicFusionDiscountBps).coerceAtMost(6_500L)
        var cost = (base * (10_000L - totalDiscount)) / 10_000L
        if (useCatalyst) {
            cost /= 2L
        }
        return cost.coerceAtLeast(20L)
    }

    fun alchemistDiscountBps(cats: List<CatEntity>): Long =
        cats.filter { !it.isListed && !it.isSandbox && it.inHabitat && it.traits.perk == PassivePerk.ALCHEMIST }
            .sumOf { (300L * it.traits.rarity.perkPowerPct.toLong()) / 100L }

    /** Calculates total habitat appeal score from food and permanently owned toys. */
    fun calculateHabitatAppeal(activeFood: FoodTier?, ownedToys: Set<ToyItem>): Int {
        val foodAppeal = activeFood?.appealScore ?: 0
        var toyAppeal = 0
        for (toy in ownedToys) toyAppeal += toy.appealScore
        return 10 + foodAppeal + toyAppeal
    }

    /**
     * Unified total passive yield per minute across equipped habitat cats,
     * amplified by toys, Catdex stamps, Harmony elements, Sanctuary Room, Chronicles relics,
     * Equipped Gear + Set Bonuses, Caretaking mastery, and Ascension Stars!
     */
    fun calculateTotalYieldPerMin(
        cats: List<CatEntity>,
        ownedToys: Set<ToyItem>,
        catdexStampCount: Int,
        includeOfflineBonus: Boolean,
        caretakingLevel: Int = 1,
        relicYieldBps: Long = 0L,
        heroBellRank: Int = 0,
        gearYieldBps: Long = 0L,
        ascensionStars: Int = 0,
        alchemyLevel: Int = 1
    ): Long {
        val activeCats = cats.filter { !it.isListed && !it.isSandbox && it.inHabitat }
        if (activeCats.isEmpty()) return 0L
        var baseSum = 0L
        var zenBps = 0L
        for (cat in activeCats) {
            baseSum += cat.traits.baseYieldPerMin
            if (cat.traits.perk == PassivePerk.ZEN_PURR) {
                zenBps += (400L * cat.traits.rarity.perkPowerPct.toLong()) / 100L
            }
        }
        var bonusBps = catdexStampCount.toLong() * CATDEX_YIELD_BPS_PER_STAMP
        bonusBps += calculateHarmonyBonusBps(activeCats, alchemyLevel)
        bonusBps += SanctuaryRoom.highestUnlocked(caretakingLevel).bonusYieldBps
        bonusBps += relicYieldBps
        bonusBps += gearYieldBps
        bonusBps += heroBellRank.coerceIn(0, ForageGear.MAX_RANK).toLong() * 800L
        bonusBps += ascensionStars.coerceAtLeast(0).toLong() * ASCENSION_YIELD_BPS_PER_STAR
        bonusBps += when {
            caretakingLevel >= 50 -> 4_000L
            caretakingLevel >= 40 -> 2_500L
            else -> 0L
        }
        for (toy in ownedToys) {
            bonusBps += toy.yieldBonusBps.toLong()
        }
        if (includeOfflineBonus) {
            bonusBps += zenBps.coerceAtMost(6_000L)
            if (caretakingLevel >= 30) bonusBps += 2_000L
        }
        return (baseSum * (10_000L + bonusBps)) / 10_000L
    }

    /**
     * Bounded offline progression calculation with monotonic clock tamper protection.
     * Applies ALL active buffs consistently (Gear, Relics, Caretaking, Tiered Food, Ascension!).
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
        entropySeed: Long,
        caretakingLevel: Int = 1,
        relicYieldBps: Long = 0L,
        gearYieldBps: Long = 0L,
        ascensionStars: Int = 0
    ): OfflineReport {
        val wallDeltaSec = ((nowWallMillis - lastWallMillis) / 1000L).coerceAtLeast(0L)
        val sameBoot = nowElapsedMillis >= lastElapsedMillis && lastElapsedMillis > 0L
        var tampered = false
        val trustedDeltaSec = if (sameBoot) {
            val monoDeltaSec = (nowElapsedMillis - lastElapsedMillis) / 1000L
            if (wallDeltaSec > monoDeltaSec + 30L) {
                tampered = true
                monoDeltaSec
            } else {
                wallDeltaSec
            }
        } else {
            wallDeltaSec
        }

        val cappedSec = trustedDeltaSec.coerceIn(0L, MAX_OFFLINE_SECONDS)
        if (cappedSec < 60L) {
            return OfflineReport(wallDeltaSec, cappedSec, 0L, 0L, 0L, 0, tampered)
        }

        val minutes = cappedSec / 60L
        val yieldPerMin = calculateTotalYieldPerMin(
            cats = cats,
            ownedToys = ownedToys,
            catdexStampCount = catdexStampCount,
            includeOfflineBonus = true,
            caretakingLevel = caretakingLevel,
            relicYieldBps = relicYieldBps,
            gearYieldBps = gearYieldBps,
            ascensionStars = ascensionStars
        )
        val appeal = calculateHabitatAppeal(activeFood, ownedToys)
        val foodActiveMin = minutes.coerceAtMost(foodRemainingMinutes.toLong().coerceAtLeast(0L))
        val foodPct = activeFood?.yieldBonusPct?.toLong() ?: 0L
        val fedBonus = if (foodActiveMin > 0L && foodPct > 0L) (yieldPerMin * foodActiveMin * foodPct) / 100L else 0L
        val baseCoins = (yieldPerMin * minutes) + fedBonus

        val activeCats = cats.filter { !it.isListed && !it.isSandbox && it.inHabitat }
        val charmingBonus = activeCats.filter { it.traits.perk == PassivePerk.CHARMING }
            .sumOf { (5L * it.traits.rarity.perkPowerPct.toLong()) / 100L }
            .coerceAtMost(80L)
        val foragerBps = activeCats.filter { it.traits.perk == PassivePerk.FORAGER }
            .sumOf { (300 * it.traits.rarity.perkPowerPct) / 100 }
        val visitorRateMult = 100L + charmingBonus
        val visitors = (((minutes * (HABITAT_BASE_VISITORS_PER_HR + appeal / 15L) * visitorRateMult) / 6_000L))
            .coerceIn(0L, 48L).toInt()

        val rng = SplitMix64(entropySeed xor cappedSec)
        val shardChanceBps = (350 + (activeFood?.rarityLuckBps ?: 0) / 2 + activeCats.count { it.traits.rarity.isHighTier } * 150)
            .coerceAtMost(3_500)
        val baitChanceBps = (400 + foragerBps +
            (if (ownedToys.contains(ToyItem.MOON_HAMMOCK)) 1_000 else 0) +
            (if (ownedToys.contains(ToyItem.CELESTIAL_ORRERY)) 1_200 else 0))
            .coerceAtMost(5_000)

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
            abs >= 1_000_000L -> {
                val frac = (abs % 1_000_000L) / 100_000L
                if (frac == 0L) "$sign${abs / 1_000_000L}M" else "$sign${abs / 1_000_000L}.${frac}M"
            }
            abs >= 10_000L -> {
                val frac = (abs % 1_000L) / 100L
                if (frac == 0L) "$sign${abs / 1_000L}k" else "$sign${abs / 1_000L}.${frac}k"
            }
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
