package com.smolkat.seedpaw.core

import kotlin.math.pow

enum class SkillType(
    val displayName: String,
    val accentArgb: Int,
    val summary: String
) {
    FORAGING("Foraging", 0xFF34D399.toInt(), "Explore wild biomes & soothe guardians"),
    CARETAKING("Caretaking", 0xFFF472B6.toInt(), "Pet, feed & upgrade your Sanctuary"),
    ALCHEMY("Alchemy", 0xFFC084FC.toInt(), "Fuse matching cats & brew rarities"),
    MERCHANTING("Merchanting", 0xFFFBBF24.toInt(), "Trade on the Exchange & fill bounties")
}

enum class ForageBiome(
    val displayName: String,
    val reqForagingLevel: Int,
    val staminaCost: Int,
    val baseCoinsPerNode: Long,
    val xpPerNode: Long,
    val shardChanceBps: Int,
    val baitChanceBps: Int,
    val catChanceBps: Int,
    val skyTopArgb: Int,
    val skyBottomArgb: Int,
    val groundArgb: Int,
    val accentArgb: Int
) {
    SUNLIT_MEADOW(
        "Sunlit Meadow", 1, 1, 22L, 9L, 700, 2200, 400,
        0xFF1D3557.toInt(), 0xFF2D5A7B.toInt(), 0xFF2B593F.toInt(), 0xFF34D399.toInt()
    ),
    MOSSY_HOLLOW(
        "Mossy Hollow", 4, 1, 78L, 26L, 1500, 2800, 650,
        0xFF1B2E2B.toInt(), 0xFF274942.toInt(), 0xFF243B32.toInt(), 0xFF38BDF8.toInt()
    ),
    MOONLIT_WHARF(
        "Moonlit Wharf", 8, 2, 270L, 64L, 2700, 3400, 1000,
        0xFF141838.toInt(), 0xFF252D5C.toInt(), 0xFF2C2640.toInt(), 0xFFC084FC.toInt()
    ),
    ASTRAL_CANOPY(
        "Astral Canopy", 14, 2, 950L, 160L, 4200, 4000, 1600,
        0xFF24123B.toInt(), 0xFF3F1D5B.toInt(), 0xFF291A42.toInt(), 0xFFF472B6.toInt()
    )
}

enum class GuardianBoss(
    val biome: ForageBiome,
    val bossName: String,
    val title: String,
    val drawableName: String,
    val maxHp: Int,
    val accentArgb: Int,
    val bonusCoins: Long,
    val bonusShards: Long,
    val bonusBait: Long,
    val bonusCatalysts: Long,
    val bonusXp: Long
) {
    BRAMBLE_BADGER(
        ForageBiome.SUNLIT_MEADOW, "Bramble Badger", "Meadow Caretaker", "boss_badger",
        8, 0xFFD97706.toInt(), 65L, 1L, 1L, 0L, 22L
    ),
    TRUFFLE_TOAD_KING(
        ForageBiome.MOSSY_HOLLOW, "Truffle Toad King", "Hollow Sovereign", "boss_toad",
        12, 0xFF34D399.toInt(), 240L, 2L, 1L, 0L, 58L
    ),
    LANTERN_CRAB_BARON(
        ForageBiome.MOONLIT_WHARF, "Lantern Crab Baron", "Wharf Sentinel", "boss_crab",
        16, 0xFF38BDF8.toInt(), 880L, 4L, 2L, 1L, 145L
    ),
    STARDUST_MOTH(
        ForageBiome.ASTRAL_CANOPY, "Stardust Moth", "Canopy Spirit", "boss_moth",
        20, 0xFFC084FC.toInt(), 3_200L, 7L, 3L, 2L, 360L
    );

    companion object {
        fun forBiome(biome: ForageBiome): GuardianBoss =
            entries.firstOrNull { it.biome == biome } ?: BRAMBLE_BADGER
    }
}

enum class ForageGear(
    val displayName: String,
    val bonusSummary: String,
    val accentArgb: Int,
    private val baseCoins: Long,
    private val baseShards: Long
) {
    BUTTERFLY_NET("Starlight Net", "+15% Forage Coin Loot per rank", 0xFF38BDF8.toInt(), 220L, 0L),
    BOUNCY_BOOTS("Clover Boots", "+10% Guardian Strike & Crit Power per rank", 0xFF34D399.toInt(), 340L, 1L),
    HERO_BELL("Guardian Bell", "+12% Habitat Sanctuary Yield per rank", 0xFFFBBF24.toInt(), 480L, 1L);

    fun upgradeCostCoins(currentRank: Int): Long {
        if (currentRank >= MAX_RANK) return 0L
        var mult = 1L
        for (i in 0 until currentRank.coerceAtLeast(0)) mult *= 3L
        return baseCoins * mult
    }

    fun upgradeCostShards(currentRank: Int): Long {
        if (currentRank >= MAX_RANK || currentRank == 0) return 0L
        var mult = 1L
        for (i in 1 until currentRank) mult *= 2L
        return maxOf(1L, baseShards * mult)
    }

    companion object {
        const val MAX_RANK = 5
    }
}

enum class ScoutTier(
    val count: Int,
    val buttonLabel: String,
    val theaterSubtitle: String,
    val lockHint: String
) {
    SINGLE(1, "1× Meadow Scout", "Whispering Basket", "Always ready"),
    PARTY_3(3, "3× Basket Party", "Trio Caravan Basket", "Unlock: Foraging Lv 2 & 5 Scouts"),
    BURST_5(5, "5× Starlight Burst", "Quintet Star Lantern", "Unlock: Alchemy Lv 4 & 1 Fusion"),
    CARAVAN_10(10, "10× Grand Caravan", "Grand Guild Procession", "Unlock: Total Lv 20 & 12 Catdex Stamps");

    fun isUnlocked(
        foragingLv: Int,
        alchemyLv: Int,
        totalLv: Int,
        totalScouts: Int,
        totalFusions: Int,
        catdexCount: Int
    ): Boolean = when (this) {
        SINGLE -> true
        PARTY_3 -> foragingLv >= 2 && totalScouts >= 5
        BURST_5 -> alchemyLv >= 4 && totalFusions >= 1
        CARAVAN_10 -> totalLv >= 20 && catdexCount >= 12
    }
}

enum class SanctuaryChapter(
    val chapterNum: String,
    val title: String,
    val storyBlurb: String,
    val goalSummary: String,
    val relicName: String,
    val relicBonusText: String,
    val yieldBonusBps: Long,
    val fusionDiscountBps: Long,
    val extraStamina: Int,
    val rewardCoins: Long,
    val rewardShards: Long,
    val rewardBait: Long,
    val rewardCatalysts: Long
) {
    CH1_COTTAGE(
        "Chapter I", "Warm Hearth & First Paw",
        "Settle your cottage companions, calm the Meadow Badger, and hang the brass kettle.",
        "Scout 3 cats & calm 1 Guardian",
        "Warm Kettle", "+5% Habitat Yield", 500L, 0L, 0,
        350L, 1L, 1L, 0L
    ),
    CH2_HOLLOW(
        "Chapter II", "Lanterns in the Moss",
        "Craft sturdy expedition gear and explore the glowing Mossy Hollow.",
        "Foraging Lv 4 & 2 Gear ranks",
        "Traveler Pack", "+1 Max Stamina Bolt", 0L, 0L, 1,
        1_200L, 2L, 1L, 0L
    ),
    CH3_ALTAR(
        "Chapter III", "Circle of Three",
        "Blend distinct coat patterns in Harmony and awaken the Crystal Mortar.",
        "Complete 2 Fusions & 3 active coat patterns",
        "Crystal Mortar", "-10% Fusion Coin Cost", 0L, 1_000L, 0,
        3_200L, 3L, 0L, 1L
    ),
    CH4_HARBOR(
        "Chapter IV", "Tides of Moonlit Wharf",
        "Open sea-breeze trade routes and tame the coastal Lantern Crab Baron.",
        "Foraging Lv 8 & 3 Market Trades",
        "Harbor Lantern", "+1 Max Stamina Bolt", 500L, 0L, 1,
        14_000L, 5L, 2L, 1L
    ),
    CH5_LOFT(
        "Chapter V", "Stargazer's Loft",
        "Expand the Starlight Loft and record rare coats inside your guild Catdex.",
        "Caretaking Lv 9 & 20 Catdex Stamps",
        "Velvet Ribbon", "+15% Habitat Yield", 1_500L, 0L, 0,
        55_000L, 8L, 0L, 2L
    ),
    CH6_ASTRAL(
        "Chapter VI", "Canopy of Wishes",
        "Ascend the Astral Canopy to earn the Stardust Moth's eternal blessing.",
        "Foraging Lv 14 & calm 8 Guardians",
        "Astral Crown", "+25% Habitat Yield & -10% Fusion Cost", 2_500L, 1_000L, 0,
        220_000L, 18L, 0L, 4L
    );

    fun isCompleted(snap: GameSnapshot): Boolean = when (this) {
        CH1_COTTAGE -> snap.totalScouts >= 3 && snap.bossesCalmed >= 1
        CH2_HOLLOW -> snap.skillLevel(SkillType.FORAGING) >= 4 && snap.totalGearRanks >= 2
        CH3_ALTAR -> snap.metrics.totalFusions >= 2 && snap.distinctActivePatterns >= 3
        CH4_HARBOR -> snap.skillLevel(SkillType.FORAGING) >= 8 && snap.totalTrades >= 3
        CH5_LOFT -> snap.skillLevel(SkillType.CARETAKING) >= 9 && snap.catdexStamps.size >= 20
        CH6_ASTRAL -> snap.skillLevel(SkillType.FORAGING) >= 14 && snap.bossesCalmed >= 8
    }

    fun progressLabel(snap: GameSnapshot): String = when (this) {
        CH1_COTTAGE -> "Scouts ${snap.totalScouts.coerceAtMost(3)}/3 • Guardians ${snap.bossesCalmed.coerceAtMost(1)}/1"
        CH2_HOLLOW -> "Foraging Lv ${snap.skillLevel(SkillType.FORAGING).coerceAtMost(4)}/4 • Gear ${snap.totalGearRanks.coerceAtMost(2)}/2"
        CH3_ALTAR -> "Fusions ${snap.metrics.totalFusions.coerceAtMost(2)}/2 • Patterns ${snap.distinctActivePatterns.coerceAtMost(3)}/3"
        CH4_HARBOR -> "Foraging Lv ${snap.skillLevel(SkillType.FORAGING).coerceAtMost(8)}/8 • Trades ${snap.totalTrades.coerceAtMost(3)}/3"
        CH5_LOFT -> "Caretaking Lv ${snap.skillLevel(SkillType.CARETAKING).coerceAtMost(9)}/9 • Catdex ${snap.catdexStamps.size.coerceAtMost(20)}/20"
        CH6_ASTRAL -> "Foraging Lv ${snap.skillLevel(SkillType.FORAGING).coerceAtMost(14)}/14 • Guardians ${snap.bossesCalmed.coerceAtMost(8)}/8"
    }
}

enum class SanctuaryRoom(
    val title: String,
    val reqCaretakingLevel: Int,
    val bonusYieldBps: Long
) {
    COZY_COTTAGE("Cozy Cottage", 1, 0L),
    GARDEN_SUNROOM("Garden Sunroom", 4, 800L),
    STARLIGHT_LOFT("Starlight Loft", 8, 2_000L),
    ASTRAL_PALACE("Astral Palace", 13, 4_000L);

    val displayName: String get() = title

    companion object {
        fun highestUnlocked(caretakingLevel: Int): SanctuaryRoom =
            entries.lastOrNull { caretakingLevel >= it.reqCaretakingLevel } ?: COZY_COTTAGE
    }
}

data class SkillUnlock(
    val skill: SkillType,
    val level: Int,
    val title: String,
    val desc: String
)

object SkillMath {
    const val MAX_LEVEL = 50
    const val MAX_FORAGE_STAMINA = 6

    // Rebalanced exponential guild progression table (smooth Lv 1->2 over ~2 Meadow runs).
    private val levelXpTable: LongArray = LongArray(MAX_LEVEL + 2).also { arr ->
        var points = 0.0
        arr[1] = 0L
        for (lvl in 1..MAX_LEVEL) {
            points += lvl * 14.0 + 380.0 * 2.0.pow(lvl / 3.8)
            arr[lvl + 1] = (points / 4.0).toLong()
        }
    }

    val UNLOCKS: List<SkillUnlock> = listOf(
        SkillUnlock(SkillType.FORAGING, 1, "Sunlit Meadow", "Starter biome • Bramble Badger guardian"),
        SkillUnlock(SkillType.FORAGING, 2, "3× Basket Party (with 5 Scouts)", "Reveal 3 baskets together in Scout Theater"),
        SkillUnlock(SkillType.FORAGING, 4, "Mossy Hollow", "Hollow biome (3.5× loot) & Truffle Toad King"),
        SkillUnlock(SkillType.FORAGING, 8, "Moonlit Wharf", "Wharf biome (12× loot) & Lantern Crab Baron"),
        SkillUnlock(SkillType.FORAGING, 14, "Astral Canopy", "Endgame canopy (43× loot) & Stardust Moth"),
        SkillUnlock(SkillType.CARETAKING, 1, "Cozy Cottage", "Starter Sanctuary • 5 Purr Hearts"),
        SkillUnlock(SkillType.CARETAKING, 4, "Garden Sunroom", "New sunroom scene & +8% Sanctuary Yield"),
        SkillUnlock(SkillType.CARETAKING, 8, "Starlight Loft", "Loft scene, +20% Yield & +1 Purr Heart"),
        SkillUnlock(SkillType.CARETAKING, 13, "Astral Palace", "Palace scene, +40% Yield & +2 Purr Hearts"),
        SkillUnlock(SkillType.ALCHEMY, 1, "Harmony Altar", "Combine 3 matching cats → Tier+1"),
        SkillUnlock(SkillType.ALCHEMY, 4, "Essence Echo & 5× Burst", "15% Catalyst refund • Unlocks 5× Burst (w/ 1 Fusion)"),
        SkillUnlock(SkillType.ALCHEMY, 8, "Master Catalyst", "-15% Fusion Coin cost permanently"),
        SkillUnlock(SkillType.ALCHEMY, 13, "Prismatic Spark", "+50% bonus Shards on Fusion"),
        SkillUnlock(SkillType.MERCHANTING, 1, "Commodities Market", "Trade Bait, Shards & Catalysts"),
        SkillUnlock(SkillType.MERCHANTING, 3, "Cat Market & Bounties", "Buy/sell Companions & Collector Bounties"),
        SkillUnlock(SkillType.MERCHANTING, 7, "Broker Discount", "-0.50% permanent exchange tax"),
        SkillUnlock(SkillType.MERCHANTING, 12, "Zero Cancel Fee", "Cancel orders/listings for free")
    )

    fun xpForLevel(level: Int): Long =
        levelXpTable[level.coerceIn(1, MAX_LEVEL + 1)]

    fun levelForXp(xp: Long): Int {
        val safeXp = xp.coerceAtLeast(0L)
        for (lvl in MAX_LEVEL downTo 1) {
            if (safeXp >= levelXpTable[lvl]) return lvl
        }
        return 1
    }

    fun totalLevel(xpMap: Map<SkillType, Long>): Int =
        SkillType.entries.sumOf { levelForXp(xpMap[it] ?: 0L) }

    fun maxPurrHearts(caretakingLevel: Int): Int = when {
        caretakingLevel >= 13 -> 7
        caretakingLevel >= 8 -> 6
        else -> 5
    }

    fun maxForageStamina(claimedChapters: Set<SanctuaryChapter>): Int =
        MAX_FORAGE_STAMINA + claimedChapters.sumOf { it.extraStamina }

    fun nextUnlock(skill: SkillType, currentLevel: Int): SkillUnlock? =
        UNLOCKS.firstOrNull { it.skill == skill && it.level > currentLevel }
}

data class ForageExpeditionResult(
    val biome: ForageBiome,
    val nodesHit: Int,
    val maxCombo: Int,
    val coinsEarned: Long,
    val shardsEarned: Long,
    val baitEarned: Long,
    val catalystsEarned: Long,
    val xpEarned: Long,
    val bossName: String = "",
    val bossCalmed: Boolean = false,
    val bossDamagePct: Int = 0,
    val foundCat: CatEntity? = null,
    val leveledUpTo: Int? = null
)
