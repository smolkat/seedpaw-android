package com.smolkat.seedpaw.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SeedPawV2OverhaulTest {

    @Test
    fun scoutEvIsLowerThanCoinScoutCostPreventingInfinitePrinter() {
        val evFloor = Rarity.entries.sumOf { it.weightBps.toLong() * it.marketFloorCoins } / 10_000L
        assertTrue(
            "Scout coin cost (${GameMath.SCOUT_COIN_COST}) must exceed base market floor EV ($evFloor)!",
            GameMath.SCOUT_COIN_COST > evFloor
        )
    }

    @Test
    fun foodTiersScaleYieldLuckXpAndCritMeaningfully() {
        val tiers = FoodTier.entries
        for (i in 0 until tiers.size - 1) {
            assertTrue(tiers[i + 1].yieldBonusPct > tiers[i].yieldBonusPct)
            assertTrue(tiers[i + 1].rarityLuckBps > tiers[i].rarityLuckBps)
            assertTrue(tiers[i + 1].xpBonusPct > tiers[i].xpBonusPct)
        }
        assertTrue(FoodTier.TRUFFLE.bossCritBps > FoodTier.KIBBLE.bossCritBps)
    }

    @Test
    fun rarityTiersScalePerkPowerCombatAndLootIdentity() {
        val rars = Rarity.entries
        for (i in 0 until rars.size - 1) {
            assertTrue(rars[i + 1].perkPowerPct > rars[i].perkPowerPct)
            assertTrue(rars[i + 1].forageBonusPct > rars[i].forageBonusPct)
            assertTrue(rars[i + 1].bossAtkBonus > rars[i].bossAtkBonus)
            assertTrue(rars[i + 1].critDmgBonusBps > rars[i].critDmgBonusBps)
        }
        assertTrue(
            PassivePerk.MARKET_SAVVY.scaledSummary(Rarity.PRISMATIC) !=
                PassivePerk.MARKET_SAVVY.scaledSummary(Rarity.COMMON)
        )
    }

    @Test
    fun gearTemperingScalesEveryStatAndSetBonusesActivate() {
        val base = OwnedGearItem(1L, GearTemplate.COPPER_PAWBLADE, temperLevel = 0, isEquipped = true)
        val t1 = base.copy(temperLevel = 1)
        val t5 = base.copy(temperLevel = 5)
        assertTrue("Rank +1 must strictly boost ATK!", t1.effectiveStats().atk > base.effectiveStats().atk)
        assertTrue("Rank +5 must strictly boost Power!", t5.powerScore() > t1.powerScore())

        val armor = OwnedGearItem(2L, GearTemplate.MOSS_VEST, temperLevel = 0, isEquipped = true)
        val loadout = GearMath.summarizeLoadout(listOf(base, armor))
        assertTrue(loadout.activeSetBonuses.any { it.first == GearSet.WILDWOOD })
        assertTrue(loadout.totalStats.lootBonusBps >= 1_500)
    }

    @Test
    fun bossCombatMathRespectsElementWeaknessParryAndDryPity() {
        val tabbyTraits = CatGenerator.findSeedMeetingRarity(101L, Rarity.RARE, Rarity.RARE)
            .copy(pattern = CoatPattern.TABBY)
        val solidTraits = tabbyTraits.copy(pattern = CoatPattern.SOLID)
        val catWeak = CatEntity(1L, tabbyTraits.canonicalSeed, tabbyTraits, "Tabby", 0L, "Scout")
        val catNeutral = CatEntity(2L, solidTraits.canonicalSeed, solidTraits, "Solid", 0L, "Scout")
        val emptyLoadout = GearMath.summarizeLoadout(emptyList())

        val pStrong = BossCombatMath.buildProfile(GuardianBoss.BRAMBLE_BADGER, BossDifficulty.NORMAL, catWeak, emptyLoadout, null, 0)
        val pNeutral = BossCombatMath.buildProfile(GuardianBoss.BRAMBLE_BADGER, BossDifficulty.NORMAL, catNeutral, emptyLoadout, null, 0)
        assertTrue(pStrong.elementalStrong)
        assertTrue(pStrong.baseHitDmg > pNeutral.baseHitDmg)

        assertEquals(0, BossCombatMath.mitigateBossDamage(50, 10, parried = true, guarding = false))
        assertTrue(
            BossCombatMath.mitigateBossDamage(50, 10, parried = false, guarding = true) <
                BossCombatMath.mitigateBossDamage(50, 10, parried = false, guarding = false)
        )
        assertEquals(10_000, BossCombatMath.uniqueDropChanceBps(BossDifficulty.NORMAL, 0, BossCombatMath.UNIQUE_DRY_PITY - 1))
    }

    @Test
    fun contractGeneratorProducesValidScalingQuests() {
        val c1 = ContractGenerator.generate(0, tier = 1, entropy = 12345L)
        val c5 = ContractGenerator.generate(0, tier = 5, entropy = 12345L)
        assertTrue(c1.target >= 1)
        assertTrue(c5.rewardCoins > c1.rewardCoins)
        assertTrue(c5.rewardXp > c1.rewardXp)
    }

    @Test
    fun skillUnlocksCoverFullLv1To50Range() {
        for (skill in SkillType.entries) {
            val unlocks = SkillMath.UNLOCKS.filter { it.skill == skill }
            assertTrue("Skill $skill must have Lv 50 mastery unlock", unlocks.any { it.level == 50 })
            assertTrue("Skill $skill must have mid-high unlocks", unlocks.any { it.level >= 20 && it.level < 50 })
        }
        assertEquals(9, SanctuaryChapter.entries.size)
        assertFalse(BossDifficulty.FIERCE.isUnlocked(0))
        assertTrue(BossDifficulty.FIERCE.isUnlocked(1))
        assertFalse(BossDifficulty.SOVEREIGN.isUnlocked(2))
        assertTrue(BossDifficulty.SOVEREIGN.isUnlocked(3))
    }

    @Test
    fun shopGearCoversAllTiersAndGapsWithMerchantAndCelestialSets() {
        val shop = GearTemplate.shopItems()
        assertTrue("Shop must offer 12+ tiered purchasable items", shop.size >= 12)
        for (tier in ItemTier.entries) {
            assertTrue("Tier $tier must have at least 1 purchasable shop item", shop.any { it.tier == tier })
        }
        // Verify previously missing slot/tier gaps are now filled
        assertTrue(GearTemplate.entries.any { it.slot == GearSlot.TOOL && it.tier == ItemTier.T1 })
        assertTrue(GearTemplate.entries.any { it.slot == GearSlot.ACCESSORY && it.tier == ItemTier.T2 })
        assertTrue(GearTemplate.entries.any { it.slot == GearSlot.TOOL && it.tier == ItemTier.T3 })
        assertTrue(GearTemplate.entries.any { it.slot == GearSlot.WEAPON && it.tier == ItemTier.T6 })

        val m1 = OwnedGearItem(1L, GearTemplate.GUILD_KNIFE, 0, true)
        val m2 = OwnedGearItem(2L, GearTemplate.AMBER_PENDANT, 0, true)
        val mLoad = GearMath.summarizeLoadout(listOf(m1, m2))
        assertTrue(mLoad.activeSetBonuses.any { it.first == GearSet.MERCHANT })

        val c1 = OwnedGearItem(3L, GearTemplate.CELESTIAL_REAVER, 0, true)
        val c2 = OwnedGearItem(4L, GearTemplate.CELESTIAL_VESTMENTS, 0, true)
        val c3 = OwnedGearItem(5L, GearTemplate.CELESTIAL_SIGNET, 0, true)
        val c4 = OwnedGearItem(6L, GearTemplate.CELESTIAL_ASTROLABE, 0, true)
        val cLoad = GearMath.summarizeLoadout(listOf(c1, c2, c3, c4))
        assertTrue(cLoad.activeSetBonuses.any { it.first == GearSet.CELESTIAL && it.second.startsWith("4pc") })
        assertTrue("T6 4pc Celestial must exceed T5 baseline power", cLoad.totalPower > 900)
    }

    @Test
    fun economyClosesBaitAndCatalystArbitragePrinters() {
        val evFloor = Rarity.entries.sumOf { it.weightBps.toLong() * it.marketFloorCoins } / 10_000L
        assertTrue("Bait base price must exceed floor EV", CommodityType.BAIT_TICKET.basePrice > evFloor)
        assertTrue("Scout cost must exceed Bait base price", GameMath.SCOUT_COIN_COST > CommodityType.BAIT_TICKET.basePrice)
        // Mythic -> Prismatic fusion with Catalyst must remain a net sink at base price
        val mythicToPrismCost = 3 * Rarity.MYTHIC.marketFloorCoins + (Rarity.MYTHIC.fusionCostCoins / 2L) + CommodityType.FUSION_CATALYST.basePrice
        assertTrue("Mythic->Prismatic w/ Catalyst ($mythicToPrismCost) must exceed Prismatic floor (${Rarity.PRISMATIC.marketFloorCoins})", mythicToPrismCost > Rarity.PRISMATIC.marketFloorCoins)
    }

    @Test
    fun ascensionPreventsInfiniteSpamAndRequiresEscalatingTribute() {
        val s0 = GameSnapshot(
            coins = 5_000L, shards = 0L, commodities = emptyMap(), cats = emptyList(),
            activeFood = null, foodRemainingMinutes = 0, ownedToys = emptySet(),
            catdexStamps = emptySet(), totalYieldPerMin = 0L, habitatAppeal = 10,
            epicPity = 0, mythicPity = 0, marketTick = 24L,
            commodityOrders = emptyList(), catListings = emptyList(), traitBounties = emptyList(),
            priceHistory = emptyList(), recentEvents = emptyList(),
            metrics = FaucetSinkMetrics(0, 0, 0, 0, 0, 0, 0),
            ledgerAudit = LedgerAudit(0, 0, 0, 0, 0, true),
            marketSavvyCount = 0, effectiveTaxBps = 250L, themeMode = ThemeMode.LIGHT,
            pendingOfflineReport = null, lastScoutedCat = null,
            claimedChapters = setOf(SanctuaryChapter.CH6_LOFT), ascensionStars = 0
        )
        assertTrue("Star 1 allowed after Chapter VI", s0.canAscend)
        val s1Blocked = s0.copy(ascensionStars = 1, coins = 5_000L)
        assertFalse("Star 2 must be blocked without tribute & Mythic kills!", s1Blocked.canAscend)
        val s1Ready = s0.copy(
            ascensionStars = 1,
            coins = GameMath.ascensionCoinRequirement(1),
            bossLogs = mapOf(GuardianBoss.BRAMBLE_BADGER to BossLogRecord(GuardianBoss.BRAMBLE_BADGER, mapOf(BossDifficulty.MYTHIC to 2)))
        )
        assertTrue("Star 2 allowed when coin tribute & Mythic kills met", s1Ready.canAscend)
    }

    @Test
    fun whetstoneTonicAndFeaturedBossWorkCleanly() {
        val empty = GearMath.summarizeLoadout(emptyList())
        val base = BossCombatMath.buildProfile(GuardianBoss.BRAMBLE_BADGER, BossDifficulty.NORMAL, null, empty, null, 0, whetstoneActive = false)
        val buffed = BossCombatMath.buildProfile(GuardianBoss.BRAMBLE_BADGER, BossDifficulty.NORMAL, null, empty, null, 0, whetstoneActive = true)
        assertTrue(buffed.baseHitDmg > base.baseHitDmg)
        assertTrue(buffed.critChanceBps > base.critChanceBps)
        assertEquals(BossCombatMath.featuredBoss(0L), BossCombatMath.featuredBoss(5L))
        assertTrue(BossCombatMath.featuredBoss(0L) != BossCombatMath.featuredBoss(6L))
    }

    @Test
    fun yieldCalculationAppliesRelicsGearAndAscensionStars() {
        val t = CatGenerator.findSeedMeetingRarity(99L, Rarity.RARE, Rarity.RARE)
        val cat = CatEntity(1L, t.canonicalSeed, t, "Star", 0L, "Scout", inHabitat = true)
        val base = GameMath.calculateTotalYieldPerMin(listOf(cat), emptySet(), 0, false)
        val buffed = GameMath.calculateTotalYieldPerMin(
            listOf(cat), emptySet(), 0, false,
            caretakingLevel = 8,
            relicYieldBps = 1_500L,
            gearYieldBps = 2_000L,
            ascensionStars = 2
        )
        assertTrue("Buffed yield ($buffed) must exceed base yield ($base)", buffed > base * 15L / 10L)
    }

    @Test
    fun marketTaxUsesRarityScaledSavvyDiscountAndMerchantLevel() {
        val baseTax = GameMath.calculateMarketTax(10_000L, 0, merchantLevel = 1)
        assertEquals(250L, baseTax)
        val tPrism = CatGenerator.findSeedMeetingRarity(55L, Rarity.PRISMATIC, Rarity.PRISMATIC).copy(perk = PassivePerk.MARKET_SAVVY)
        val cPrism = CatEntity(1L, tPrism.canonicalSeed, tPrism, "P", 0L, "Scout", inHabitat = true)
        val disc = GameMath.marketSavvyDiscountBps(listOf(cPrism))
        assertTrue("Prismatic Market Savvy ($disc bps) must exceed Common (10 bps)", disc >= 40L)
        val reducedTax = GameMath.calculateMarketTax(10_000L, 1, merchantLevel = 7, savvyBonusBpsOverride = disc)
        assertTrue(reducedTax < baseTax)
    }
}
