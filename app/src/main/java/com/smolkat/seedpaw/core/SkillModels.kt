package com.smolkat.seedpaw.core

import kotlin.math.pow

enum class SkillType(
    val displayName: String,
    val accentArgb: Int,
    val summary: String
) {
    FORAGING("Foraging", 0xFF34D399.toInt(), "Explore wild biomes & pounce loot"),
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
        "Sunlit Meadow", 1, 1, 22L, 24L, 600, 2000, 350,
        0xFF1D3557.toInt(), 0xFF2D5A7B.toInt(), 0xFF2B593F.toInt(), 0xFF34D399.toInt()
    ),
    MOSSY_HOLLOW(
        "Mossy Hollow", 4, 1, 75L, 58L, 1400, 2600, 600,
        0xFF1B2E2B.toInt(), 0xFF274942.toInt(), 0xFF243B32.toInt(), 0xFF38BDF8.toInt()
    ),
    MOONLIT_WHARF(
        "Moonlit Wharf", 8, 2, 260L, 145L, 2600, 3200, 950,
        0xFF141838.toInt(), 0xFF252D5C.toInt(), 0xFF2C2640.toInt(), 0xFFC084FC.toInt()
    ),
    ASTRAL_CANOPY(
        "Astral Canopy", 14, 2, 920L, 380L, 4200, 3800, 1500,
        0xFF24123B.toInt(), 0xFF3F1D5B.toInt(), 0xFF291A42.toInt(), 0xFFF472B6.toInt()
    )
}

enum class SanctuaryRoom(
    val displayName: String,
    val reqCaretakingLevel: Int,
    val bonusYieldBps: Long
) {
    COZY_COTTAGE("Cozy Cottage", 1, 0L),
    GARDEN_SUNROOM("Garden Sunroom", 4, 800L),
    STARLIGHT_LOFT("Starlight Loft", 8, 2_000L),
    ASTRAL_PALACE("Astral Palace", 13, 4_000L);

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

    // Precomputed exponential OSRS-inspired cumulative XP table.
    private val levelXpTable: LongArray = LongArray(MAX_LEVEL + 2).also { arr ->
        var points = 0.0
        arr[1] = 0L
        for (lvl in 1..MAX_LEVEL) {
            points += lvl + 200.0 * 2.0.pow(lvl / 4.2)
            arr[lvl + 1] = (points / 4.0).toLong()
        }
    }

    val UNLOCKS: List<SkillUnlock> = listOf(
        SkillUnlock(SkillType.FORAGING, 1, "Sunlit Meadow", "Starter biome • Coins, Herbs & Bait"),
        SkillUnlock(SkillType.FORAGING, 4, "Mossy Hollow", "Unlocks Hollow biome (3.4× loot + Shards)"),
        SkillUnlock(SkillType.FORAGING, 8, "Moonlit Wharf", "Unlocks Wharf biome (11× loot + Catalysts)"),
        SkillUnlock(SkillType.FORAGING, 14, "Astral Canopy", "Endgame biome (40× loot + Stray Cats!)"),
        SkillUnlock(SkillType.CARETAKING, 1, "Cozy Cottage", "Starter Sanctuary • 5 Purr Hearts"),
        SkillUnlock(SkillType.CARETAKING, 4, "Garden Sunroom", "New room theme & +8% Sanctuary Yield"),
        SkillUnlock(SkillType.CARETAKING, 8, "Starlight Loft", "Loft theme, +20% Yield & +1 Purr Heart"),
        SkillUnlock(SkillType.CARETAKING, 13, "Astral Palace", "Palace theme, +40% Yield & +2 Purr Hearts"),
        SkillUnlock(SkillType.ALCHEMY, 1, "Sanctuary Fusion", "Combine 3 matching cats → Tier+1"),
        SkillUnlock(SkillType.ALCHEMY, 4, "Essence Echo", "15% chance to refund 1 Catalyst on Fusion"),
        SkillUnlock(SkillType.ALCHEMY, 8, "Master Catalyst", "-15% Fusion Coin cost permanently"),
        SkillUnlock(SkillType.ALCHEMY, 13, "Prismatic Spark", "+50% bonus Shards on Fusion"),
        SkillUnlock(SkillType.MERCHANTING, 1, "Commodities Market", "Trade Bait, Shards & Catalysts"),
        SkillUnlock(SkillType.MERCHANTING, 3, "Cat Market & Bounties", "Buy/sell Cat Seeds & Collector Bounties"),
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
    val foundCat: CatEntity? = null,
    val leveledUpTo: Int? = null
)
