package com.smolkat.seedpaw.core

import kotlin.math.pow

enum class SkillType(
    val displayName: String,
    val accentArgb: Int,
    val summary: String
) {
    FORAGING("Foraging", 0xFF34D399.toInt(), "Explore wild trails, slay Guardians & forge gear"),
    CARETAKING("Caretaking", 0xFFF472B6.toInt(), "Pet, feed & ascend your Sanctuary rooms"),
    ALCHEMY("Alchemy", 0xFFC084FC.toInt(), "Fuse matching cats & master pattern harmony"),
    MERCHANTING("Merchanting", 0xFFFBBF24.toInt(), "Trade the Exchange & fulfill collector bounties")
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
        "Sunlit Meadow", 1, 1, 10L, 10L, 450, 800, 350,
        0xFF1D3557.toInt(), 0xFF2D5A7B.toInt(), 0xFF2B593F.toInt(), 0xFF34D399.toInt()
    ),
    MOSSY_HOLLOW(
        "Mossy Hollow", 4, 1, 32L, 28L, 950, 1_100, 550,
        0xFF1B2E2B.toInt(), 0xFF274942.toInt(), 0xFF243B32.toInt(), 0xFF38BDF8.toInt()
    ),
    MOONLIT_WHARF(
        "Moonlit Wharf", 8, 2, 105L, 72L, 1_800, 1_500, 850,
        0xFF141838.toInt(), 0xFF252D5C.toInt(), 0xFF2C2640.toInt(), 0xFFC084FC.toInt()
    ),
    ASTRAL_CANOPY(
        "Astral Canopy", 14, 2, 340L, 185L, 3_000, 2_000, 1_300,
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
        ForageBiome.SUNLIT_MEADOW, "Bramble Badger", "Meadow Warden", "boss_badger",
        8, 0xFFD97706.toInt(), 90L, 1L, 0L, 0L, 38L
    ),
    TRUFFLE_TOAD_KING(
        ForageBiome.MOSSY_HOLLOW, "Truffle Toad King", "Hollow Sovereign", "boss_toad",
        12, 0xFF34D399.toInt(), 320L, 2L, 1L, 0L, 110L
    ),
    LANTERN_CRAB_BARON(
        ForageBiome.MOONLIT_WHARF, "Lantern Crab Baron", "Wharf Sentinel", "boss_crab",
        16, 0xFF38BDF8.toInt(), 1_150L, 4L, 1L, 1L, 290L
    ),
    STARDUST_MOTH(
        ForageBiome.ASTRAL_CANOPY, "Stardust Moth", "Canopy Sovereign", "boss_moth",
        20, 0xFFC084FC.toInt(), 4_200L, 8L, 2L, 2L, 760L
    );

    companion object {
        fun forBiome(biome: ForageBiome): GuardianBoss =
            entries.firstOrNull { it.biome == biome } ?: BRAMBLE_BADGER
    }
}

/** Legacy 3-item summary retained only for migration mapping from DB v5 -> v6. */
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
        "Chapter I", "Warm Hearth & First Hunt",
        "Settle your companions, enter the Boss Arena, and defeat the Meadow Warden.",
        "Scout 3 cats & defeat 1 Guardian",
        "Warm Kettle", "+6% Habitat Yield", 600L, 0L, 0,
        450L, 1L, 1L, 0L
    ),
    CH2_HOLLOW(
        "Chapter II", "Forged for the Hollow",
        "Craft sturdy Armory gear and step into the bioluminescent Mossy Hollow.",
        "Foraging Lv 4 & 2 Gear pieces owned",
        "Traveler Pack", "+1 Max Stamina Bolt", 0L, 0L, 1,
        1_400L, 2L, 1L, 0L
    ),
    CH3_ALTAR(
        "Chapter III", "Circle of Three",
        "Harmonize distinct coat elements and awaken the Crystal Mortar.",
        "Complete 2 Fusions & 3 active elements",
        "Crystal Mortar", "-10% Fusion Coin Cost", 0L, 1_000L, 0,
        3_200L, 3L, 0L, 1L
    ),
    CH4_HARBOR(
        "Chapter IV", "Tides of Moonlit Wharf",
        "Master Bazaar trading and temper your loadout for Fierce Guardians.",
        "Foraging Lv 8, 3 Trades & 1 Fierce clear",
        "Harbor Lantern", "+1 Max Stamina & +5% Yield", 500L, 0L, 1,
        12_000L, 5L, 2L, 1L
    ),
    CH5_ARMORY(
        "Chapter V", "Master Smith of Whisker Guild",
        "Temper equipment beyond +3 and unlock a Boss Signature Unique.",
        "Reach Power Score 180 & own 1 Unique",
        "Master Anvil", "+10% Habitat Yield & -5% Fusion", 1_000L, 500L, 0,
        28_000L, 7L, 1L, 2L
    ),
    CH6_LOFT(
        "Chapter VI", "Stargazer's Loft",
        "Expand the Starlight Loft and record rare coats inside your guild Catdex.",
        "Caretaking Lv 9 & 20 Catdex Stamps",
        "Velvet Ribbon", "+15% Habitat Yield", 1_500L, 0L, 0,
        52_000L, 9L, 0L, 2L
    ),
    CH7_ASTRAL(
        "Chapter VII", "Canopy of Wishes",
        "Ascend the Astral Canopy and triumph over an Ascended Guardian.",
        "Foraging Lv 14 & defeat 1 Ascended Boss",
        "Astral Crown", "+25% Habitat Yield & -10% Fusion", 2_500L, 1_000L, 1,
        160_000L, 18L, 0L, 4L
    ),
    CH8_SOVEREIGN(
        "Chapter VIII", "Mythic Sovereign",
        "Prove mastery against a Mythic Guardian and claim your first Ascension Star.",
        "Clear any Mythic Boss or Ascend once",
        "Sovereign Crest", "+35% Yield & +1 Max Stamina", 3_500L, 500L, 1,
        450_000L, 35L, 0L, 6L
    ),
    CH9_CELESTIAL(
        "Chapter IX", "Celestial Court",
        "Acquire T6 Celestial Armory gear and conquer a Sovereign Tier V Guardian.",
        "Own 1 T6 item & clear any Sovereign Boss",
        "Celestial Halo", "+45% Yield & -10% Fusion Cost", 4_500L, 1_000L, 1,
        1_000_000L, 65L, 0L, 10L
    );

    fun isCompleted(snap: GameSnapshot): Boolean = when (this) {
        CH1_COTTAGE -> snap.totalScouts >= 3 && snap.bossesCalmed >= 1
        CH2_HOLLOW -> snap.skillLevel(SkillType.FORAGING) >= 4 && snap.gearInventory.size >= 2
        CH3_ALTAR -> snap.metrics.totalFusions >= 2 && snap.distinctActivePatterns >= 3
        CH4_HARBOR -> snap.skillLevel(SkillType.FORAGING) >= 8 && snap.totalTrades >= 3 &&
            snap.bossLogs.values.any { it.killsAt(BossDifficulty.FIERCE) >= 1 }
        CH5_ARMORY -> snap.loadout.totalPower >= 180 && snap.gearInventory.any { it.template.isUnique }
        CH6_LOFT -> snap.skillLevel(SkillType.CARETAKING) >= 9 && snap.catdexStamps.size >= 20
        CH7_ASTRAL -> snap.skillLevel(SkillType.FORAGING) >= 14 &&
            snap.bossLogs.values.any { it.killsAt(BossDifficulty.ASCENDED) >= 1 }
        CH8_SOVEREIGN -> snap.ascensionStars >= 1 ||
            snap.bossLogs.values.any { it.killsAt(BossDifficulty.MYTHIC) >= 1 }
        CH9_CELESTIAL -> snap.gearInventory.any { it.template.tier == ItemTier.T6 } &&
            snap.bossLogs.values.any { it.killsAt(BossDifficulty.SOVEREIGN) >= 1 }
    }

    fun progressLabel(snap: GameSnapshot): String = when (this) {
        CH1_COTTAGE -> "Scouts ${snap.totalScouts.coerceAtMost(3)}/3 • Bosses ${snap.bossesCalmed.coerceAtMost(1)}/1"
        CH2_HOLLOW -> "Foraging Lv ${snap.skillLevel(SkillType.FORAGING).coerceAtMost(4)}/4 • Gear ${snap.gearInventory.size.coerceAtMost(2)}/2"
        CH3_ALTAR -> "Fusions ${snap.metrics.totalFusions.coerceAtMost(2)}/2 • Elements ${snap.distinctActivePatterns.coerceAtMost(3)}/3"
        CH4_HARBOR -> "Forag. Lv ${snap.skillLevel(SkillType.FORAGING).coerceAtMost(8)}/8 • Trades ${snap.totalTrades.coerceAtMost(3)}/3 • Fierce ${if (snap.bossLogs.values.any { it.killsAt(BossDifficulty.FIERCE) >= 1 }) "1/1" else "0/1"}"
        CH5_ARMORY -> "Power ${snap.loadout.totalPower.coerceAtMost(180)}/180 • Unique ${if (snap.gearInventory.any { it.template.isUnique }) "1/1" else "0/1"}"
        CH6_LOFT -> "Caretak. Lv ${snap.skillLevel(SkillType.CARETAKING).coerceAtMost(9)}/9 • Catdex ${snap.catdexStamps.size.coerceAtMost(20)}/20"
        CH7_ASTRAL -> "Forag. Lv ${snap.skillLevel(SkillType.FORAGING).coerceAtMost(14)}/14 • Asc. Boss ${if (snap.bossLogs.values.any { it.killsAt(BossDifficulty.ASCENDED) >= 1 }) "1/1" else "0/1"}"
        CH8_SOVEREIGN -> if (isCompleted(snap)) "Complete!" else "Mythic Boss 0/1 or Ascend 0/1"
        CH9_CELESTIAL -> "T6 Gear ${if (snap.gearInventory.any { it.template.tier == ItemTier.T6 }) "1/1" else "0/1"} • Sov. Boss ${if (snap.bossLogs.values.any { it.killsAt(BossDifficulty.SOVEREIGN) >= 1 }) "1/1" else "0/1"}"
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

    // Smoother exponential curve (Lv 1->14 crisp, Lv 14->50 achievable ~613k XP vs old 2.1M wall).
    private val levelXpTable: LongArray = LongArray(MAX_LEVEL + 2).also { arr ->
        var points = 0.0
        arr[1] = 0L
        for (lvl in 1..MAX_LEVEL) {
            points += lvl * 35.0 + 95.0 * 1.145.pow(lvl.toDouble())
            arr[lvl + 1] = points.toLong()
        }
    }

    val UNLOCKS: List<SkillUnlock> = listOf(
        SkillUnlock(SkillType.FORAGING, 1, "Sunlit Meadow & Bramble Badger", "Starter Trail & Normal Boss Arena"),
        SkillUnlock(SkillType.FORAGING, 2, "3× Basket Party (w/ 5 Scouts)", "Multi-basket reveal in Scout Theater"),
        SkillUnlock(SkillType.FORAGING, 3, "T2 Copper Gear Blueprints", "Craft Copper Pawblade & Moss Vest"),
        SkillUnlock(SkillType.FORAGING, 4, "Mossy Hollow & Toad King", "Hollow trail (3× loot) & Toad King Boss"),
        SkillUnlock(SkillType.FORAGING, 6, "T3 Silver Gear Blueprints", "Craft Tideblade, Tide Mail & Charm"),
        SkillUnlock(SkillType.FORAGING, 8, "Moonlit Wharf & Crab Baron", "Wharf trail & Crab Baron Boss"),
        SkillUnlock(SkillType.FORAGING, 10, "T4 Starforged Blueprints", "Craft Starforged Halberd & Mantle"),
        SkillUnlock(SkillType.FORAGING, 14, "Astral Canopy & T5 Blueprints", "Stardust Moth & Astral Sovereign gear"),
        SkillUnlock(SkillType.FORAGING, 18, "T6 Celestial Armory Shop", "Buy Celestial Reaver, Vestments, Signet & Astrolabe"),
        SkillUnlock(SkillType.FORAGING, 20, "Veteran Trailblazer", "+15% permanent Forage Loot bonus"),
        SkillUnlock(SkillType.FORAGING, 30, "Apex Guardian Slayer", "+10% permanent Boss Unique luck"),
        SkillUnlock(SkillType.FORAGING, 40, "Mythic Explorer", "+25% permanent Forage XP"),
        SkillUnlock(SkillType.FORAGING, 50, "Grand Ranger Mastery", "+35% All Trail & Boss Rewards"),

        SkillUnlock(SkillType.CARETAKING, 1, "Cozy Cottage", "Starter Sanctuary • 5 Purr Hearts"),
        SkillUnlock(SkillType.CARETAKING, 4, "Garden Sunroom", "New sunroom scene & +8% Sanctuary Yield"),
        SkillUnlock(SkillType.CARETAKING, 8, "Starlight Loft", "Loft scene, +20% Yield & +1 Purr Heart"),
        SkillUnlock(SkillType.CARETAKING, 13, "Astral Palace", "Palace scene, +40% Yield & +2 Purr Hearts"),
        SkillUnlock(SkillType.CARETAKING, 20, "Heartfelt Sanctuary", "+1 extra Purr Heart & +12% Purr Gifts"),
        SkillUnlock(SkillType.CARETAKING, 30, "Serene Haven", "+20% permanent Offline Coin yield"),
        SkillUnlock(SkillType.CARETAKING, 40, "Golden Hearth", "+25% permanent Sanctuary Yield"),
        SkillUnlock(SkillType.CARETAKING, 50, "Eternal Caretaker", "+40% Sanctuary Yield & Max Hearts"),

        SkillUnlock(SkillType.ALCHEMY, 1, "Harmony Altar", "Combine 3 matching cats → Tier+1"),
        SkillUnlock(SkillType.ALCHEMY, 4, "Essence Echo & 5× Burst", "20% Catalyst refund • 5× Scout unlocked"),
        SkillUnlock(SkillType.ALCHEMY, 8, "Master Catalyst", "-15% Fusion Coin cost permanently"),
        SkillUnlock(SkillType.ALCHEMY, 13, "Prismatic Spark", "+50% bonus Shards & Dust on Fusion"),
        SkillUnlock(SkillType.ALCHEMY, 20, "Transmutation Adept", "+25% Essence Dust from Salvaging"),
        SkillUnlock(SkillType.ALCHEMY, 30, "Pattern Sovereign", "+15% Pattern Harmony Yield bonus"),
        SkillUnlock(SkillType.ALCHEMY, 40, "Grand Alchemist", "-25% Fusion Cost (stacks!)"),
        SkillUnlock(SkillType.ALCHEMY, 50, "Philosopher's Paw", "35% Catalyst Echo & Double Dust"),

        SkillUnlock(SkillType.MERCHANTING, 1, "Commodities Market", "Trade Bait, Shards & Catalysts"),
        SkillUnlock(SkillType.MERCHANTING, 3, "Cat Market & Bounties", "Buy/sell Companions & Collector Bounties"),
        SkillUnlock(SkillType.MERCHANTING, 7, "Broker Discount", "-0.50% permanent exchange tax"),
        SkillUnlock(SkillType.MERCHANTING, 12, "Zero Cancel Fee", "Cancel orders/listings for free"),
        SkillUnlock(SkillType.MERCHANTING, 20, "Caravan Tycoon", "+10% Guild Contract Coin rewards"),
        SkillUnlock(SkillType.MERCHANTING, 30, "Gilded Charter", "+20% Collector Bounty offers"),
        SkillUnlock(SkillType.MERCHANTING, 40, "Grand Exchange Master", "Floor exchange tax 0.35%"),
        SkillUnlock(SkillType.MERCHANTING, 50, "Golden Sovereign", "+30% Contract & Bounty rewards")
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
        caretakingLevel >= 50 -> 9
        caretakingLevel >= 20 -> 8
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
    val hazardsHit: Int = 0,
    val maxCombo: Int,
    val coinsEarned: Long,
    val shardsEarned: Long,
    val dustEarned: Long = 0L,
    val baitEarned: Long,
    val catalystsEarned: Long,
    val xpEarned: Long,
    val bossName: String = "",
    val bossCalmed: Boolean = false,
    val bossDamagePct: Int = 0,
    val foundCat: CatEntity? = null,
    val leveledUpTo: Int? = null,
    val retreated: Boolean = false
)
