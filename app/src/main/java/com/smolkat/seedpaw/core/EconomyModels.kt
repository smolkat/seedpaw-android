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
    KIBBLE("Kibble Bowl", 60L, 60, 12, 0, 0xFFD97706.toInt()),
    SALMON("Salmon Bites", 180L, 90, 28, 350, 0xFFFB7185.toInt()),
    SASHIMI("Sashimi Platter", 480L, 120, 52, 850, 0xFF38BDF8.toInt()),
    TRUFFLE("Golden Feast", 1_200L, 180, 90, 1_500, 0xFFFBBF24.toInt())
}

enum class ToyItem(
    val displayName: String,
    val costCoins: Long,
    val costShards: Long,
    val appealScore: Int,
    val yieldBonusBps: Int,
    val accentArgb: Int
) {
    YARN_BALL("Yarn Ball", 240L, 0L, 14, 400, 0xFFF472B6.toInt()),
    CARDBOARD_FORT("Cardboard Fort", 650L, 0L, 24, 700, 0xFFD97706.toInt()),
    SCRATCH_TOWER("Scratch Tower", 1_400L, 2L, 38, 1_100, 0xFF34D399.toInt()),
    MOON_HAMMOCK("Moon Hammock", 3_200L, 5L, 58, 1_650, 0xFF818CF8.toInt()),
    STAR_FOUNTAIN("Star Fountain", 7_500L, 12L, 86, 2_400, 0xFF38BDF8.toInt())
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
    HABITAT_UPGRADE("Habitat Expansion", false, true)
}

enum class StarterQuest(
    val title: String,
    val desc: String,
    val rewardCoins: Long,
    val rewardShards: Long,
    val rewardBait: Long
) {
    SCOUT_ONE("Scout a New Friend", "Scout any cat on the Scout tab", 160L, 0L, 1L),
    REFILL_FOOD("Keep the Bowl Full", "Refill the Habitat Food Bowl", 120L, 0L, 0L),
    TRADE_MARKET("Play the Exchange", "Buy, sell, or fill a Bounty on Market", 240L, 0L, 1L),
    FUSE_CATS("Sanctuary Fusion", "Fuse 3 same-rarity cats into 1", 480L, 2L, 0L)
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
