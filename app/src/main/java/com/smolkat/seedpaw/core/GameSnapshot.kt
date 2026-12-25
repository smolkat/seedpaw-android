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
    val soundMuted: Boolean = false,
    val totalScouts: Int = 0,
    val bossesCalmed: Int = 0,
    val gearLevels: Map<ForageGear, Int> = emptyMap(),
    val claimedChapters: Set<SanctuaryChapter> = emptySet(),
    // --- v2.0 Progression, Armory Gear, Boss Log, Contracts & Ascension ---
    val essenceDust: Long = 0L,
    val bossTrophies: Long = 0L,
    val ascensionStars: Int = 0,
    val gearInventory: List<OwnedGearItem> = emptyList(),
    val bossLogs: Map<GuardianBoss, BossLogRecord> = emptyMap(),
    val contracts: List<GuildContract> = emptyList(),
    val selectedBossDiff: BossDifficulty = BossDifficulty.NORMAL,
    val whetstoneCharges: Int = 0,
    val incenseCharges: Int = 0
) {
    val loadout: LoadoutSummary by lazy { GearMath.summarizeLoadout(gearInventory) }

    fun skillLevel(skill: SkillType): Int = SkillMath.levelForXp(skillXp[skill] ?: 0L)
    val totalLevel: Int get() = SkillMath.totalLevel(skillXp)
    val sanctuaryRoom: SanctuaryRoom get() = SanctuaryRoom.highestUnlocked(skillLevel(SkillType.CARETAKING))
    fun gearRank(gear: ForageGear): Int = (gearLevels[gear] ?: 0).coerceIn(0, ForageGear.MAX_RANK)
    val totalGearRanks: Int get() = ForageGear.entries.sumOf { gearRank(it) }
    val distinctActivePatterns: Int
        get() = cats.filter { !it.isListed && !it.isSandbox && it.inHabitat }.map { it.traits.pattern }.toSet().size
    val totalFusionsEstimate: Int get() = metrics.totalFusions
    fun bossLog(boss: GuardianBoss): BossLogRecord = bossLogs[boss] ?: BossLogRecord(boss)
    val mythicOrHigherKills: Int
        get() = bossLogs.values.sumOf { it.killsAt(BossDifficulty.MYTHIC) + it.killsAt(BossDifficulty.SOVEREIGN) }
    val ascensionCoinReq: Long get() = GameMath.ascensionCoinRequirement(ascensionStars)
    val ascensionKillReq: Int get() = GameMath.ascensionMythicKillRequirement(ascensionStars)
    val canAscend: Boolean
        get() = if (ascensionStars == 0) {
            claimedChapters.contains(SanctuaryChapter.CH6_LOFT) ||
                bossLogs.values.any { it.killsAt(BossDifficulty.ASCENDED) >= 1 }
        } else {
            coins >= ascensionCoinReq && mythicOrHigherKills >= ascensionKillReq
        }
    val featuredBoss: GuardianBoss get() = BossCombatMath.featuredBoss(marketTick)
    fun isScoutTierUnlocked(tier: ScoutTier): Boolean = tier.isUnlocked(
        foragingLv = skillLevel(SkillType.FORAGING),
        alchemyLv = skillLevel(SkillType.ALCHEMY),
        totalLv = totalLevel,
        totalScouts = totalScouts,
        totalFusions = metrics.totalFusions,
        catdexCount = catdexStamps.size
    )
    fun isChapterReady(chapter: SanctuaryChapter): Boolean =
        !claimedChapters.contains(chapter) && chapter.isCompleted(this)
    fun leadCompanion(): CatEntity? = cats
        .filter { !it.isListed && !it.isSandbox && it.inHabitat }
        .maxByOrNull { it.traits.rarity.ordinal * 1_000L + it.traits.baseYieldPerMin }
}
