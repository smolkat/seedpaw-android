package com.smolkat.seedpaw.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EconomyEngineTest {

    @Test
    fun marketTaxAndSavvyDiscountUseExactLongMath() {
        // Base tax = 2.50% (250 bps)
        assertEquals(250L, GameMath.calculateMarketTax(10_000L, 0))
        // 2 Market Savvy cats = 2.00% (200 bps)
        assertEquals(200L, GameMath.calculateMarketTax(10_000L, 2))
        // Floor = 0.50% (50 bps) even with 20 savvy cats
        assertEquals(50L, GameMath.calculateMarketTax(10_000L, 20))
    }

    @Test
    fun cancelFeeEnforcesMinimumAndCap() {
        assertEquals(10L, GameMath.calculateCancelFee(500L))
        assertEquals(100L, GameMath.calculateCancelFee(10_000L))
        assertEquals(5L, GameMath.calculateCancelFee(5L))
    }

    @Test
    fun fusionCostAppliesAlchemistAndCatalystDiscounts() {
        val base = GameMath.calculateFusionCost(Rarity.RARE, 0, false)
        assertEquals(Rarity.RARE.fusionCostCoins, base)

        val discounted = GameMath.calculateFusionCost(Rarity.RARE, 2, false) // -10%
        assertEquals((base * 90L) / 100L, discounted)

        val halved = GameMath.calculateFusionCost(Rarity.RARE, 0, true)
        assertEquals(base / 2L, halved)
    }

    @Test
    fun offlineProgressionCapsAt24HoursAndDetectsClockTamper() {
        val traits = CatGenerator.findSeedMeetingRarity(77L, Rarity.RARE, Rarity.RARE)
        val cat = CatEntity(1L, traits.canonicalSeed, traits, traits.displayName, 0L, CatOrigin.STARTER.label)

        // 48h wall delta, 48h monotonic -> capped cleanly to 86400s (24h)
        val capped = GameMath.calculateOfflineReport(
            lastWallMillis = 0L,
            nowWallMillis = 172_800_000L,
            lastElapsedMillis = 1_000L,
            nowElapsedMillis = 172_801_000L,
            cats = listOf(cat),
            ownedToys = setOf(ToyItem.YARN_BALL),
            activeFood = FoodTier.SALMON,
            foodRemainingMinutes = 60,
            catdexStampCount = 3,
            entropySeed = 123L
        )
        assertEquals(86_400L, capped.cappedSeconds)
        assertFalse(capped.clockTamperDetected)
        assertTrue(capped.coinsEarned > 0L)

        // Clock jumped ahead by 10 hours while monotonic only moved 2 minutes
        val tampered = GameMath.calculateOfflineReport(
            lastWallMillis = 0L,
            nowWallMillis = 36_000_000L,
            lastElapsedMillis = 1_000L,
            nowElapsedMillis = 121_000L,
            cats = listOf(cat),
            ownedToys = emptySet(),
            activeFood = null,
            foodRemainingMinutes = 0,
            catdexStampCount = 0,
            entropySeed = 123L
        )
        assertTrue(tampered.clockTamperDetected)
        assertEquals(120L, tampered.cappedSeconds)
    }

    @Test
    fun traitBountyMatchingIsStrict() {
        val cat = CatGenerator.findSeedMeetingRarity(555L, Rarity.EPIC, Rarity.EPIC)
        val pass = TraitBounty(
            id = 1L, buyerName = "Bot", isPlayer = false, archetype = BotArchetype.CASUAL_COLLECTOR,
            minRarity = Rarity.RARE, requiredPattern = cat.pattern,
            minYieldPerMin = cat.baseYieldPerMin, offerCoins = 2000L, createdAtTick = 1L
        )
        val failYield = pass.copy(minYieldPerMin = cat.baseYieldPerMin + 1L)
        val failRarity = pass.copy(minRarity = Rarity.MYTHIC)
        assertTrue(MarketEngine.matchesBounty(cat, pass))
        assertFalse(MarketEngine.matchesBounty(cat, failYield))
        assertFalse(MarketEngine.matchesBounty(cat, failRarity))
    }

    @Test
    fun simulatedMarketTickIsDeterministicAcrossArchetypes() {
        val out1 = MarketEngine.simulateBotTick(
            tick = 25L,
            entropySeed = 987654L,
            existingOrders = emptyList(),
            existingListings = emptyList(),
            existingBounties = emptyList(),
            priceHistory = emptyList(),
            marketSavvyCount = 0,
            nextIdStart = 25_000L
        )
        val out2 = MarketEngine.simulateBotTick(
            tick = 25L,
            entropySeed = 987654L,
            existingOrders = emptyList(),
            existingListings = emptyList(),
            existingBounties = emptyList(),
            priceHistory = emptyList(),
            marketSavvyCount = 0,
            nextIdStart = 25_000L
        )
        assertEquals(out1, out2)
        assertTrue(out1.newOrders.isNotEmpty())
        assertTrue(out1.pricePoints.size == CommodityType.entries.size)
        assertTrue(out1.newOrders.any { it.archetype == BotArchetype.ARBITRAGE_FLIPPER })
    }
}
