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
        assertEquals(8, SanctuaryChapter.entries.size)
        assertFalse(BossDifficulty.FIERCE.isUnlocked(0))
        assertTrue(BossDifficulty.FIERCE.isUnlocked(1))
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
