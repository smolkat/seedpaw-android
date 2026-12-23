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

        val discounted = GameMath.calculateFusionCost(Rarity.RARE, 2, false) // -7% fallback (-3.5% each)
        assertEquals((base * 93L) / 100L, discounted)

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

    @Test
    fun restingPlayerCommodityOrdersCrossIncomingBotOrders() {
        val playerBid = CommodityOrder(
            id = 1L, commodity = CommodityType.BAIT_TICKET, side = OrderSide.BUY,
            priceCoins = 195L, quantity = 5L, remaining = 5L,
            ownerName = "You", isPlayer = true, archetype = null,
            status = OrderStatus.OPEN, createdAtTick = 24L
        )
        val playerAsk = CommodityOrder(
            id = 2L, commodity = CommodityType.FUSION_CATALYST, side = OrderSide.SELL,
            priceCoins = 650L, quantity = 3L, remaining = 3L,
            ownerName = "You", isPlayer = true, archetype = null,
            status = OrderStatus.OPEN, createdAtTick = 24L
        )
        val botAskTooHigh = CommodityOrder(
            id = 10L, commodity = CommodityType.BAIT_TICKET, side = OrderSide.SELL,
            priceCoins = 210L, quantity = 4L, remaining = 4L,
            ownerName = "Arb", isPlayer = false, archetype = BotArchetype.ARBITRAGE_FLIPPER,
            status = OrderStatus.OPEN, createdAtTick = 25L
        )
        val botAskCrossing = CommodityOrder(
            id = 11L, commodity = CommodityType.BAIT_TICKET, side = OrderSide.SELL,
            priceCoins = 180L, quantity = 3L, remaining = 3L,
            ownerName = "Arb", isPlayer = false, archetype = BotArchetype.ARBITRAGE_FLIPPER,
            status = OrderStatus.OPEN, createdAtTick = 25L
        )
        val botBidCrossing = CommodityOrder(
            id = 12L, commodity = CommodityType.FUSION_CATALYST, side = OrderSide.BUY,
            priceCoins = 680L, quantity = 2L, remaining = 2L,
            ownerName = "Whale", isPlayer = false, archetype = BotArchetype.WHALE_BREEDER,
            status = OrderStatus.OPEN, createdAtTick = 25L
        )

        val matches = MarketEngine.matchRestingPlayerOrders(
            playerOrders = listOf(playerBid, playerAsk),
            botOrders = listOf(botAskTooHigh, botAskCrossing, botBidCrossing)
        )
        assertEquals(2, matches.size)
        assertEquals(3L, matches[0].fillQty)
        assertEquals(180L, matches[0].executionPrice)
        assertEquals(195L, matches[0].playerLimitPrice)
        assertEquals(2L, matches[1].fillQty)
        assertEquals(680L, matches[1].executionPrice)
    }

    @Test
    fun restingPlayerBountiesMatchCheapestEligibleBotListing() {
        val rareTabby = CatGenerator.findSeedMeetingRarity(101L, Rarity.RARE, Rarity.RARE)
        val bounty = TraitBounty(
            id = 5L, buyerName = "You", isPlayer = true, archetype = null,
            minRarity = Rarity.RARE, requiredPattern = rareTabby.pattern,
            minYieldPerMin = 1L, offerCoins = 1_500L, createdAtTick = 24L
        )
        val expensiveListing = CatListing(
            id = 20L, catEntityId = null, traits = rareTabby, priceCoins = 1_200L,
            sellerName = "Flipper-1", isPlayer = false, archetype = BotArchetype.ARBITRAGE_FLIPPER,
            createdAtTick = 25L, expiresAtTick = 73L
        )
        val cheaperListing = expensiveListing.copy(id = 21L, priceCoins = 900L)

        val matches = MarketEngine.matchRestingPlayerBounties(
            playerBounties = listOf(bounty),
            botListings = listOf(expensiveListing, cheaperListing)
        )
        assertEquals(1, matches.size)
        assertEquals(21L, matches[0].listingId)
        assertEquals(900L, matches[0].listingPriceCoins)
    }

    @Test
    fun yieldExcludesBenchedSandboxAndListedCats() {
        val traits = CatGenerator.findSeedMeetingRarity(77L, Rarity.RARE, Rarity.RARE)
        val active = CatEntity(1L, traits.canonicalSeed, traits, traits.displayName, 0L, CatOrigin.STARTER.label, isListed = false, inHabitat = true, isSandbox = false)
        val benched = active.copy(id = 2L, inHabitat = false)
        val sandbox = active.copy(id = 3L, inHabitat = true, isSandbox = true)
        val listed = active.copy(id = 4L, isListed = true)

        val yieldOnlyActive = GameMath.calculateTotalYieldPerMin(listOf(active), emptySet(), 0, false)
        val yieldWithOthers = GameMath.calculateTotalYieldPerMin(listOf(active, benched, sandbox, listed), emptySet(), 0, false)
        assertEquals(yieldOnlyActive, yieldWithOthers)
        assertEquals(0L, GameMath.calculateTotalYieldPerMin(listOf(benched, sandbox, listed), emptySet(), 0, false))
    }

    @Test
    fun phaseCostsScaleExponentiallyAcrossTiers() {
        val fusionTiers = listOf(Rarity.COMMON, Rarity.UNCOMMON, Rarity.RARE, Rarity.EPIC, Rarity.MYTHIC)
        for (i in 0 until fusionTiers.size - 1) {
            val cur = fusionTiers[i].fusionCostCoins
            val nxt = fusionTiers[i + 1].fusionCostCoins
            assertTrue("Fusion cost must scale >= 3x", nxt >= cur * 3L)
        }
        val toys = ToyItem.entries
        for (i in 0 until toys.size - 1) {
            assertTrue("Toy cost must scale >= 4x", toys[i + 1].costCoins >= toys[i].costCoins * 4L)
        }
        for (s in 0 until GameMath.MAX_EXTRA_HABITAT_SLOTS - 1) {
            assertEquals(GameMath.habitatSlotUpgradeCost(s) * 4L, GameMath.habitatSlotUpgradeCost(s + 1))
        }
    }

    @Test
    fun harmonyBonusRewardsDistinctActivePatterns() {
        val baseTraits = CatGenerator.findSeedMeetingRarity(11L, Rarity.COMMON, Rarity.COMMON)
        val c1 = CatEntity(1L, baseTraits.canonicalSeed, baseTraits, "A", 0L, CatOrigin.STARTER.label, inHabitat = true)
        val c2 = c1.copy(id = 2L)
        assertEquals(0L, GameMath.calculateHarmonyBonusBps(listOf(c1, c2)))

        // Distinct patterns raise Harmony bonus
        var otherTraits = baseTraits
        for (k in 1L..200L) {
            val cand = CatGenerator.fromRawSeed(k * 7919L)
            if (cand.pattern != baseTraits.pattern) {
                otherTraits = cand
                break
            }
        }
        val c3 = CatEntity(3L, otherTraits.canonicalSeed, otherTraits, "B", 0L, CatOrigin.STARTER.label, inHabitat = true)
        assertEquals(GameMath.HARMONY_BPS_PER_EXTRA_PATTERN, GameMath.calculateHarmonyBonusBps(listOf(c1, c3)))
    }

    @Test
    fun skillsScaleExponentiallyAndUnlockBiomesAndPerks() {
        assertEquals(1, SkillMath.levelForXp(0L))
        assertEquals(0L, SkillMath.xpForLevel(1))
        for (lv in 2 until 20) {
            val deltaPrev = SkillMath.xpForLevel(lv) - SkillMath.xpForLevel(lv - 1)
            val deltaNext = SkillMath.xpForLevel(lv + 1) - SkillMath.xpForLevel(lv)
            assertTrue("XP per level must strictly increase at Lv $lv", deltaNext > deltaPrev)
            assertEquals(lv, SkillMath.levelForXp(SkillMath.xpForLevel(lv)))
        }
        assertEquals(SanctuaryRoom.COZY_COTTAGE, SanctuaryRoom.highestUnlocked(1))
        assertEquals(SanctuaryRoom.GARDEN_SUNROOM, SanctuaryRoom.highestUnlocked(4))
        assertEquals(SanctuaryRoom.ASTRAL_PALACE, SanctuaryRoom.highestUnlocked(13))
        assertEquals(7, SkillMath.maxPurrHearts(13))

        val baseCancel = GameMath.calculateCancelFee(1_000L, merchantLevel = 1)
        val freeCancel = GameMath.calculateCancelFee(1_000L, merchantLevel = 12)
        assertTrue(baseCancel > 0L)
        assertEquals(0L, freeCancel)

        val baseFuse = GameMath.calculateFusionCost(Rarity.EPIC, 0, false, alchemyLevel = 1)
        val perkFuse = GameMath.calculateFusionCost(Rarity.EPIC, 0, false, alchemyLevel = 8)
        assertTrue(perkFuse < baseFuse)
    }

    @Test
    fun bulkScoutTiersAreStrictlyGatedByLevelsAndAchievements() {
        assertTrue(ScoutTier.SINGLE.isUnlocked(1, 1, 4, 0, 0, 2))
        assertFalse(ScoutTier.PARTY_3.isUnlocked(1, 1, 4, 5, 0, 2))
        assertFalse(ScoutTier.PARTY_3.isUnlocked(2, 1, 5, 4, 0, 2))
        assertTrue(ScoutTier.PARTY_3.isUnlocked(2, 1, 5, 5, 0, 2))

        assertFalse(ScoutTier.BURST_5.isUnlocked(4, 3, 10, 10, 1, 5))
        assertFalse(ScoutTier.BURST_5.isUnlocked(4, 4, 11, 10, 0, 5))
        assertTrue(ScoutTier.BURST_5.isUnlocked(4, 4, 11, 10, 1, 5))

        assertFalse(ScoutTier.CARAVAN_10.isUnlocked(6, 5, 19, 20, 4, 12))
        assertFalse(ScoutTier.CARAVAN_10.isUnlocked(6, 5, 20, 20, 4, 11))
        assertTrue(ScoutTier.CARAVAN_10.isUnlocked(6, 5, 20, 20, 4, 12))
    }

    @Test
    fun earlyXpCurveChronicleRelicsAndGearScaleSmoothly() {
        assertTrue("Lv 2 XP threshold must prevent instant jump on 1 Meadow run", SkillMath.xpForLevel(2) >= 100L)
        assertEquals(SkillMath.MAX_FORAGE_STAMINA + 1, SkillMath.maxForageStamina(setOf(SanctuaryChapter.CH2_HOLLOW)))
        assertEquals(GuardianBoss.BRAMBLE_BADGER, GuardianBoss.forBiome(ForageBiome.SUNLIT_MEADOW))
        assertEquals(GuardianBoss.STARDUST_MOTH, GuardianBoss.forBiome(ForageBiome.ASTRAL_CANOPY))

        for (gear in ForageGear.entries) {
            val c0 = gear.upgradeCostCoins(0)
            val c1 = gear.upgradeCostCoins(1)
            val c2 = gear.upgradeCostCoins(2)
            assertEquals(c0 * 3L, c1)
            assertEquals(c1 * 3L, c2)
        }
    }
}
