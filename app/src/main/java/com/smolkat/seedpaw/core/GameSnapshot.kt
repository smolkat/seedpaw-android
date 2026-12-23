package com.smolkat.seedpaw.core

enum class ThemeMode(val label: String) {
    SYSTEM("Auto"),
    LIGHT("Warm Cream"),
    DARK("Twilight Velvet"),
    AMOLED("Midnight Cozy")
}

data class GameSnapshot(
    val coins: Long,
    val shards: Long,
    val commodities: Map<CommodityType, Long>,
    val cats: List<CatEntity>,
    val activeFood: FoodTier?,
    val foodRemainingMinutes: Int,
    val ownedToys: Set<ToyItem>,
    val catdexStamps: Set<String>,
    val totalYieldPerMin: Long,
    val habitatAppeal: Int,
    val epicPity: Int,
    val mythicPity: Int,
    val marketTick: Long,
    val commodityOrders: List<CommodityOrder>,
    val catListings: List<CatListing>,
    val traitBounties: List<TraitBounty>,
    val priceHistory: List<PricePoint>,
    val recentEvents: List<TradeEvent>,
    val metrics: FaucetSinkMetrics,
    val ledgerAudit: LedgerAudit,
    val marketSavvyCount: Int,
    val effectiveTaxBps: Long,
    val themeMode: ThemeMode,
    val pendingOfflineReport: OfflineReport?,
    val lastScoutedCat: CatEntity?,
    val habitatCapacity: Int = 5,
    val extraHabitatSlots: Int = 0,
    val activeHabitatCount: Int = 0,
    val completedQuests: Set<StarterQuest> = emptySet(),
    val claimedQuests: Set<StarterQuest> = emptySet(),
    val lastScoutedNewCatdex: Boolean = false,
    val auditLoaded: Boolean = true,
    val purrEnergy: Int = 5,
    val maxPurrEnergy: Int = 5,
    val partyRemainingMinutes: Int = 0,
    val harmonyBonusBps: Long = 0L,
    val totalTrades: Int = 0,
    val claimedMilestones: Set<Milestone> = emptySet(),
    val skillXp: Map<SkillType, Long> = SkillType.entries.associateWith { 0L },
    val forageStamina: Int = SkillMath.MAX_FORAGE_STAMINA,
    val maxForageStamina: Int = SkillMath.MAX_FORAGE_STAMINA,
    val tutorialStage: Int = 0,
    val selectedBiome: ForageBiome = ForageBiome.SUNLIT_MEADOW,
    val soundMuted: Boolean = false
) {
    fun skillLevel(skill: SkillType): Int = SkillMath.levelForXp(skillXp[skill] ?: 0L)
    val totalLevel: Int get() = SkillMath.totalLevel(skillXp)
    val sanctuaryRoom: SanctuaryRoom get() = SanctuaryRoom.highestUnlocked(skillLevel(SkillType.CARETAKING))
}
