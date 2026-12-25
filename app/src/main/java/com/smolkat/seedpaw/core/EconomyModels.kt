package com.smolkat.seedpaw.core

enum class CommodityType(
    val displayName: String,
    val shortName: String,
    val basePrice: Long,
    val minPrice: Long,
    val maxPrice: Long,
    val accentArgb: Int,
    val description: String
) {
    BAIT_TICKET(
        "Bait Ticket", "Bait", 880L, 540L, 2_800L, 0xFF38BDF8.toInt(),
        "Saves Coins vs 920c Scout when bought on dips"
    ),
    CATNIP_SHARD(
        "Catnip Shard", "Shard", 680L, 300L, 3_800L, 0xFF34D399.toInt(),
        "Crafting, Shop & Tempering gem from Bosses & Trails"
    ),
    FUSION_CATALYST(
        "Fusion Catalyst", "Catalyst", 1_250L, 620L, 5_400L, 0xFFC084FC.toInt(),
        "Halves Harmony Fusion coin burn for Epic/Mythic upgrades"
    )
}

enum class FoodTier(
    val displayName: String,
    val costCoins: Long,
    val durationMinutes: Int,
    val appealScore: Int,
    val yieldBonusPct: Int,
    val rarityLuckBps: Int,
    val xpBonusPct: Int,
    val bossCritBps: Int,
    val staminaGain: Int,
    val colorArgb: Int
) {
    KIBBLE("Kibble Bowl", 120L, 60, 12, 25, 0, 0, 0, 1, 0xFFD97706.toInt()),
    SALMON("Salmon Bites", 650L, 90, 32, 45, 600, 10, 0, 2, 0xFFFB7185.toInt()),
    SASHIMI("Sashimi Platter", 3_200L, 120, 60, 75, 1_200, 20, 500, 3, 0xFF38BDF8.toInt()),
    TRUFFLE("Golden Feast", 14_000L, 180, 100, 120, 2_000, 35, 1_000, 6, 0xFFFBBF24.toInt()),
    AMBROSIA("Ambrosia Feast", 65_000L, 240, 150, 175, 2_800, 50, 1_500, 8, 0xFFF472B6.toInt());

    fun buffSummary(): String {
        val parts = mutableListOf("+${yieldBonusPct}% Yield")
        if (rarityLuckBps > 0) parts.add("+${rarityLuckBps / 100}% Luck")
        if (xpBonusPct > 0) parts.add("+${xpBonusPct}% XP")
        if (bossCritBps > 0) parts.add("+${bossCritBps / 100}% Crit")
        return parts.joinToString(" • ")
    }
}

enum class ToyItem(
    val displayName: String,
    val costCoins: Long,
    val costShards: Long,
    val appealScore: Int,
    val yieldBonusBps: Int,
    val bonusEffect: String,
    val accentArgb: Int
) {
    YARN_BALL("Yarn Ball", 350L, 0L, 14, 400, "+4% Yield", 0xFFF472B6.toInt()),
    CARDBOARD_FORT("Cardboard Fort", 1_800L, 0L, 26, 900, "+9% Yield • +10 Max HP", 0xFFD97706.toInt()),
    SCRATCH_TOWER("Scratch Tower", 9_500L, 5L, 44, 1_600, "+16% Yield • +5% Crit DMG", 0xFF34D399.toInt()),
    MOON_HAMMOCK("Moon Hammock", 48_000L, 18L, 68, 2_500, "+25% Yield • +10% Offline Bait", 0xFF818CF8.toInt()),
    STAR_FOUNTAIN("Star Fountain", 260_000L, 60L, 98, 4_000, "+40% Yield • +8% Unique Luck", 0xFF38BDF8.toInt()),
    CELESTIAL_ORRERY("Celestial Orrery", 1_200_000L, 120L, 140, 6_000, "+60% Yield • +12% Unique Luck", 0xFFF472B6.toInt())
}

enum class ShopElixir(
    val displayName: String,
    val costCoins: Long,
    val costShards: Long,
    val chargesGranted: Int,
    val effectText: String,
    val accentArgb: Int
) {
    WHETSTONE_TONIC(
        "Whetstone Tonic", 2_500L, 2L, 3,
        "+25% Boss ATK & +10% Crit (3 Boss fights)", 0xFFFB7185.toInt()
    ),
    GILDED_INCENSE(
        "Gilded Incense", 3_200L, 3L, 3,
        "+35% Loot/Dust & +8% Unique Luck (3 Runs)", 0xFFFBBF24.toInt()
    ),
    SUNLIT_BREW(
        "Sunlit Brew", 1_800L, 1L, 2,
        "Instant +2 ⚡ Stamina (skip rest!)", 0xFF34D399.toInt()
    )
}

enum class OrderSide { BUY, SELL }

enum class OrderStatus { OPEN, PARTIAL, FILLED, CANCELLED }

enum class BotArchetype(val label: String, val badgeArgb: Int) {
    CASUAL_COLLECTOR("Collector", 0xFF34D399.toInt()),
    ARBITRAGE_FLIPPER("Flipper", 0xFF38BDF8.toInt()),
    WHALE_BREEDER("Whale", 0xFFC084FC.toInt())
}

data class CommodityOrder(
    val id: Long,
    val commodity: CommodityType,
    val side: OrderSide,
    val priceCoins: Long,
    val quantity: Long,
    val remaining: Long,
    val ownerName: String,
    val isPlayer: Boolean,
    val archetype: BotArchetype?,
    val status: OrderStatus,
    val createdAtTick: Long
)

data class CatListing(
    val id: Long,
    val catEntityId: Long?,
    val traits: CatTraits,
    val priceCoins: Long,
    val sellerName: String,
    val isPlayer: Boolean,
    val archetype: BotArchetype?,
    val createdAtTick: Long,
    val expiresAtTick: Long
)

data class TraitBounty(
    val id: Long,
    val buyerName: String,
    val isPlayer: Boolean,
    val archetype: BotArchetype?,
    val minRarity: Rarity,
    val requiredPattern: CoatPattern?,
    val minYieldPerMin: Long,
    val offerCoins: Long,
    val createdAtTick: Long
)

data class PricePoint(
    val tick: Long,
    val commodity: CommodityType,
    val priceCoins: Long,
    val volume: Long
)

enum class LedgerTxType(val label: String, val isFaucet: Boolean, val isSink: Boolean) {
    STARTER_GRANT("Starter Grant", true, false),
    HABITAT_YIELD("Habitat Yield", true, false),
    OFFLINE_REWARD("Offline Reward", true, false),
    FOOD_PURCHASE("Food Bowl", false, true),
    TOY_PURCHASE("Habitat Toy", false, true),
    SCOUT_COST("Seed Scout", false, true),
    FUSION_COST("Sanctuary Fusion", false, true),
    MARKET_BUY("Market Buy", false, false),
    MARKET_SELL("Market Sell", false, false),
    MARKET_TAX_BURN("Exchange Tax (2.5%)", false, true),
    LISTING_FEE_BURN("Listing Fee", false, true),
    BOUNTY_ESCROW("Bounty Escrow", false, false),
    BOUNTY_REFUND("Bounty Refund", false, false),
    BOUNTY_FILL("Bounty Fill", false, false),
    SANDBOX_INJECT("Sandbox Shock", true, false),
    QUEST_REWARD("Starter Goal", true, false),
    HABITAT_UPGRADE("Habitat Expansion", false, true),
    PURR_GIFT("Purr Gift", true, false),
    CATNIP_PARTY("Catnip Rush", false, true),
    MILESTONE_REWARD("Milestone", true, false),
    FORAGE_LOOT("Forage Loot", true, false),
    GEAR_UPGRADE("Armory Forge", false, true),
    GEAR_SHOP("Guild Armory Shop", false, true),
    ELIXIR_PURCHASE("Tactical Elixir", false, true),
    GEAR_SALVAGE("Gear Salvage", true, false),
    BOSS_LOOT("Guardian Chest", true, false),
    CONTRACT_REWARD("Guild Contract", true, false),
    ASCENSION_RESET("Ascension", false, true),
    CHAPTER_REWARD("Chronicle Relic", true, false)
}

enum class StarterQuest(
    val title: String,
    val desc: String,
    val rewardCoins: Long,
    val rewardShards: Long,
    val rewardBait: Long
) {
    SCOUT_ONE("1. Scout a Companion", "Spend a Bait Ticket or Coins to meet a new cat", 260L, 1L, 1L),
    REFILL_FOOD("2. Stock a Meal Bowl", "Refill your Food Bowl to buff yield & luck", 220L, 0L, 0L),
    TRADE_MARKET("3. Visit the Bazaar", "Complete 1 commodity trade or fill a bounty", 420L, 1L, 1L),
    FUSE_CATS("4. Harmony Fusion", "Combine 3 matching cats into a higher tier", 850L, 2L, 1L)
}

enum class Milestone(
    val title: String,
    val desc: String,
    val target: Int,
    val rewardCoins: Long,
    val rewardShards: Long,
    val rewardBait: Long,
    val rewardCatalysts: Long
) {
    CATDEX_5("Curious Collector", "Unlock 5 Catdex stamps", 5, 550L, 1L, 1L, 0L),
    CATDEX_12("Pattern Spotter", "Unlock 12 Catdex stamps", 12, 3_400L, 3L, 1L, 1L),
    CATDEX_24("Catdex Archivist", "Unlock 24 Catdex stamps", 24, 24_000L, 8L, 2L, 2L),
    CATDEX_36("Grand Curator", "Complete all 36 Catdex stamps", 36, 180_000L, 25L, 5L, 5L),
    FUSE_1("Apprentice Alchemist", "Complete 1 Sanctuary Fusion", 1, 750L, 1L, 1L, 1L),
    FUSE_5("Master Alchemist", "Complete 5 Sanctuary Fusions", 5, 6_500L, 4L, 1L, 2L),
    FUSE_15("Ascended Sanctuary", "Complete 15 Sanctuary Fusions", 15, 42_000L, 12L, 2L, 4L),
    TRADE_3("Street Trader", "Complete 3 Market trades or bounties", 3, 1_100L, 2L, 1L, 0L),
    TRADE_15("Market Mogul", "Complete 15 Market trades or bounties", 15, 16_000L, 6L, 2L, 2L),
    TOYS_3("Cozy Decorator", "Own 3 permanent Habitat toys", 3, 4_200L, 2L, 1L, 0L),
    TOYS_5("Dream Sanctuary", "Own 5 permanent Habitat toys", 5, 90_000L, 18L, 3L, 3L),
    OWN_PRISMATIC("Prismatic Miracle", "Discover or fuse a Prismatic cat", 1, 180_000L, 25L, 4L, 5L)
}

enum class GamePhasePreset(val label: String, val summary: String) {
    EARLY("Early Game", "2 starter cats • 450c • Tutorial active"),
    MID("Mid Game", "11 cats (Unc–Epic) • 18k c • T2/T3 Gear • Bosses"),
    LATE("Late Game", "20 cats (Rare–Mythic) • 160k c • T4 Gear • Ascended"),
    ENDGAME("End Game", "28 cats (incl. Prismatic) • 1.2M c • T5 Uniques")
}

data class LedgerEntry(
    val id: Long,
    val timestampMillis: Long,
    val txType: LedgerTxType,
    val deltaCoins: Long,
    val deltaShards: Long,
    val referenceId: String
)

data class LedgerAudit(
    val ledgerCoinSum: Long,
    val actualCoins: Long,
    val ledgerShardSum: Long,
    val actualShards: Long,
    val entryCount: Long,
    val isBalanced: Boolean
)

data class FaucetSinkMetrics(
    val totalFaucetCoins: Long,
    val totalSinkCoins: Long,
    val totalTaxBurned: Long,
    val netCoinsCreated: Long,
    val sinkRatioBps: Int,
    val totalFusions: Int,
    val totalCatsBurned: Int
)

data class OfflineReport(
    val elapsedSeconds: Long,
    val cappedSeconds: Long,
    val coinsEarned: Long,
    val shardsEarned: Long,
    val baitFound: Long,
    val visitorsCount: Int,
    val clockTamperDetected: Boolean
)

data class TradeEvent(
    val id: Long,
    val tick: Long,
    val summary: String,
    val coinsAmount: Long,
    val archetype: BotArchetype?
)

data class MarketFillResult(
    val matchedQty: Long,
    val totalGrossCoins: Long,
    val taxBurnedCoins: Long,
    val netCoins: Long,
    val averagePrice: Long,
    val fillsCount: Int
)

data class MarketTickSummary(
    val filledListings: Int,
    val filledOrders: Int,
    val matchedBounties: Int
) {
    val totalFills: Int get() = filledListings + filledOrders + matchedBounties
}
