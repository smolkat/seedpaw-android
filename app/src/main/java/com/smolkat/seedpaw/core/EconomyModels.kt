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
        "Bait Ticket", "Bait", 180L, 60L, 1_200L, 0xFF38BDF8.toInt(),
        "Used for active seed scouting instead of 220 Coins"
    ),
    CATNIP_SHARD(
        "Catnip Shard", "Shard", 420L, 140L, 2_800L, 0xFF34D399.toInt(),
        "Rare crafting shard dropped by high-tier visitors"
    ),
    FUSION_CATALYST(
        "Fusion Catalyst", "Catalyst", 680L, 220L, 4_500L, 0xFFC084FC.toInt(),
        "Halves Sanctuary Fusion coin burn when consumed"
    )
}

enum class FoodTier(
    val displayName: String,
    val costCoins: Long,
    val durationMinutes: Int,
    val appealScore: Int,
    val rarityLuckBps: Int,
    val colorArgb: Int
) {
    KIBBLE("Kibble Bowl", 80L, 60, 12, 0, 0xFFD97706.toInt()),
    SALMON("Salmon Bites", 450L, 90, 30, 350, 0xFFFB7185.toInt()),
    SASHIMI("Sashimi Platter", 2_600L, 120, 58, 850, 0xFF38BDF8.toInt()),
    TRUFFLE("Golden Feast", 16_000L, 180, 100, 1_500, 0xFFFBBF24.toInt())
}

enum class ToyItem(
    val displayName: String,
    val costCoins: Long,
    val costShards: Long,
    val appealScore: Int,
    val yieldBonusBps: Int,
    val accentArgb: Int
) {
    YARN_BALL("Yarn Ball", 350L, 0L, 14, 400, 0xFFF472B6.toInt()),
    CARDBOARD_FORT("Cardboard Fort", 1_800L, 0L, 26, 800, 0xFFD97706.toInt()),
    SCRATCH_TOWER("Scratch Tower", 9_500L, 4L, 42, 1_300, 0xFF34D399.toInt()),
    MOON_HAMMOCK("Moon Hammock", 52_000L, 18L, 64, 2_000, 0xFF818CF8.toInt()),
    STAR_FOUNTAIN("Star Fountain", 320_000L, 75L, 95, 3_000, 0xFF38BDF8.toInt())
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
    val catEntityId: Long?, // non-null if owned by player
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
    val requiredPattern: CoatPattern?, // null = any pattern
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
    GEAR_UPGRADE("Forage Gear", false, true),
    CHAPTER_REWARD("Chronicle Relic", true, false)
}

enum class StarterQuest(
    val title: String,
    val desc: String,
    val rewardCoins: Long,
    val rewardShards: Long,
    val rewardBait: Long
) {
    SCOUT_ONE("1. Scout a New Companion", "Tap Scout below to meet a new cat", 180L, 0L, 1L),
    REFILL_FOOD("2. Feed the Habitat", "Pick any Food Bowl to boost yield", 160L, 0L, 0L),
    TRADE_MARKET("3. Try the Market", "Trade supplies or fill a Collector Bounty", 320L, 1L, 1L),
    FUSE_CATS("4. First Sanctuary Fusion", "Combine 3 matching cats into a higher tier", 650L, 2L, 0L)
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
    CATDEX_5("Curious Collector", "Unlock 5 Catdex stamps", 5, 450L, 0L, 2L, 0L),
    CATDEX_12("Pattern Spotter", "Unlock 12 Catdex stamps", 12, 2_800L, 2L, 0L, 1L),
    CATDEX_24("Catdex Archivist", "Unlock 24 Catdex stamps", 24, 22_000L, 6L, 0L, 2L),
    CATDEX_36("Grand Curator", "Complete all 36 Catdex stamps", 36, 200_000L, 25L, 0L, 5L),
    FUSE_1("Apprentice Alchemist", "Complete 1 Sanctuary Fusion", 1, 700L, 1L, 0L, 1L),
    FUSE_5("Master Alchemist", "Complete 5 Sanctuary Fusions", 5, 6_500L, 3L, 0L, 2L),
    FUSE_15("Ascended Sanctuary", "Complete 15 Sanctuary Fusions", 15, 48_000L, 10L, 0L, 4L),
    TRADE_3("Street Trader", "Complete 3 Market trades or bounties", 3, 1_100L, 1L, 2L, 0L),
    TRADE_15("Market Mogul", "Complete 15 Market trades or bounties", 15, 16_000L, 5L, 0L, 2L),
    TOYS_3("Cozy Decorator", "Own 3 permanent Habitat toys", 3, 4_200L, 2L, 2L, 0L),
    TOYS_5("Dream Sanctuary", "Own all 5 permanent Habitat toys", 5, 95_000L, 18L, 0L, 3L),
    OWN_PRISMATIC("Prismatic Miracle", "Discover or fuse a Prismatic cat", 1, 250_000L, 25L, 0L, 5L)
}

enum class GamePhasePreset(val label: String, val summary: String) {
    EARLY("Early Game", "2 starter cats • 450c • Tutorial active"),
    MID("Mid Game", "11 cats (Unc–Epic) • 18k c • 3 toys • 14/36 Catdex"),
    LATE("Late Game", "20 cats (Rare–Mythic) • 160k c • 5 toys • 26/36 Catdex"),
    ENDGAME("End Game", "28 cats (incl. Prismatic) • 1.2M c • 35/36 Catdex")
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
