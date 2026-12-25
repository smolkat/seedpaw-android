package com.smolkat.seedpaw.core

enum class BossDifficulty(
    val displayName: String,
    val badge: String,
    val hpMultPct: Int,
    val dmgMultPct: Int,
    val rewardMultPct: Int,
    val trophyReward: Long,
    val uniqueDropBps: Int,
    val staminaCost: Int,
    val colorArgb: Int,
    val reqPrevClears: Int
) {
    NORMAL("Normal", "I", 100, 100, 100, 1L, 350, 1, 0xFF34D399.toInt(), 0),
    FIERCE("Fierce", "II", 190, 145, 210, 2L, 750, 1, 0xFF38BDF8.toInt(), 1),
    ASCENDED("Ascended", "III", 340, 200, 420, 4L, 1_400, 2, 0xFFC084FC.toInt(), 2),
    MYTHIC("Mythic", "IV", 600, 280, 820, 7L, 2_400, 2, 0xFFF472B6.toInt(), 3),
    SOVEREIGN("Sovereign", "V", 950, 360, 1_500, 12L, 3_600, 3, 0xFFFBBF24.toInt(), 3);

    fun isUnlocked(clearsOfPrevTier: Int): Boolean =
        this == NORMAL || clearsOfPrevTier >= reqPrevClears
}

data class BossCombatProfile(
    val playerMaxHp: Int,
    val playerDef: Int,
    val baseHitDmg: Int,
    val critChanceBps: Int,
    val critDmgMultPct: Int,
    val armorBreakBps: Int,
    val doubleHitBps: Int,
    val elementalStrong: Boolean,
    val elementalLabel: String,
    val uniqueLuckBps: Int,
    val bossMaxHp: Int,
    val bossAttackDmg: Int,
    val bossAttackIntervalMs: Long,
    val bossTelegraphMs: Long
)

data class BossLogRecord(
    val boss: GuardianBoss,
    val killsByTier: Map<BossDifficulty, Int> = emptyMap(),
    val bestTimeMs: Long = 0L,
    val dryStreak: Int = 0,
    val uniqueUnlocked: Boolean = false
) {
    val totalKills: Int get() = killsByTier.values.sum()
    fun killsAt(diff: BossDifficulty): Int = killsByTier[diff] ?: 0
    fun isDifficultyUnlocked(diff: BossDifficulty): Boolean = when (diff) {
        BossDifficulty.NORMAL -> true
        BossDifficulty.FIERCE -> killsAt(BossDifficulty.NORMAL) >= diff.reqPrevClears
        BossDifficulty.ASCENDED -> killsAt(BossDifficulty.FIERCE) >= diff.reqPrevClears
        BossDifficulty.MYTHIC -> killsAt(BossDifficulty.ASCENDED) >= diff.reqPrevClears
        BossDifficulty.SOVEREIGN -> killsAt(BossDifficulty.MYTHIC) >= diff.reqPrevClears
    }
}

data class BossArenaResult(
    val boss: GuardianBoss,
    val difficulty: BossDifficulty,
    val victory: Boolean,
    val durationMs: Long,
    val parries: Int,
    val crits: Int,
    val maxCombo: Int,
    val coinsEarned: Long,
    val shardsEarned: Long,
    val dustEarned: Long,
    val trophiesEarned: Long,
    val catalystsEarned: Long,
    val xpEarned: Long,
    val droppedUnique: GearTemplate? = null,
    val isNewPersonalBest: Boolean = false,
    val isFeaturedBounty: Boolean = false,
    val leveledUpTo: Int? = null,
    val tipText: String = ""
)

object BossCombatMath {
    const val UNIQUE_DRY_PITY = 12

    /** Rotating Featured Boss Bounty grants +50% bonus Coins & Dust! */
    fun featuredBoss(marketTick: Long): GuardianBoss {
        val entries = GuardianBoss.entries
        val idx = (((marketTick.coerceAtLeast(0L) / 6L) % entries.size.toLong()).toInt()).coerceIn(0, entries.lastIndex)
        return entries[idx]
    }

    fun weaknessElement(boss: GuardianBoss): PatternElement = when (boss) {
        GuardianBoss.BRAMBLE_BADGER -> PatternElement.VERDANT
        GuardianBoss.TRUFFLE_TOAD_KING -> PatternElement.BLOOM
        GuardianBoss.LANTERN_CRAB_BARON -> PatternElement.TIDE
        GuardianBoss.STARDUST_MOTH -> PatternElement.ASTRAL
    }

    fun buildProfile(
        boss: GuardianBoss,
        difficulty: BossDifficulty,
        leadCat: CatEntity?,
        loadout: LoadoutSummary,
        activeFood: FoodTier?,
        ascensionStars: Int,
        whetstoneActive: Boolean = false
    ): BossCombatProfile {
        val rarity = leadCat?.traits?.rarity ?: Rarity.COMMON
        val element = leadCat?.traits?.pattern?.element ?: PatternElement.PURE
        val weakness = weaknessElement(boss)
        val strong = (element == weakness)
        val g = loadout.totalStats

        val baseHp = 90 + (rarity.ordinal * 14) + if (element == PatternElement.PURE) 18 else 0
        val playerMaxHp = baseHp + g.maxHp
        val playerDef = 4 + (rarity.ordinal * 3) + g.def + if (element == PatternElement.PURE) 6 else 0

        val ascensionMultPct = 100 + ascensionStars.coerceAtLeast(0) * 15
        val elemDmgMult = if (strong) 128 else 100
        val tonicMult = if (whetstoneActive) 125 else 100
        val rawBaseHit = 12 + rarity.bossAtkBonus + g.atk
        val baseHitDmg = ((((rawBaseHit * elemDmgMult) / 100) * ascensionMultPct / 100) * tonicMult / 100).coerceAtLeast(10)

        val critChance = (800 +
            (if (element == PatternElement.SHADOW) 800 else 0) +
            (if (whetstoneActive) 1_000 else 0) +
            g.critChanceBps +
            (activeFood?.bossCritBps ?: 0)).coerceIn(500, 8_500)
        val critDmgMult = 165 + (rarity.critDmgBonusBps / 100) + (g.critDmgBps / 100)
        val armorBreak = (1_000 + rarity.armorBreakBps + g.armorBreakBps).coerceIn(800, 8_000)
        val doubleHit = (rarity.doubleHitChanceBps + g.doubleHitBps).coerceIn(0, 7_000)
        val uniqueLuck = rarity.uniqueDropBonusBps + g.uniqueLuckBps + (ascensionStars * 500)

        val baseBossHp = when (boss) {
            GuardianBoss.BRAMBLE_BADGER -> 180
            GuardianBoss.TRUFFLE_TOAD_KING -> 420
            GuardianBoss.LANTERN_CRAB_BARON -> 880
            GuardianBoss.STARDUST_MOTH -> 1_650
        }
        val baseBossDmg = when (boss) {
            GuardianBoss.BRAMBLE_BADGER -> 18
            GuardianBoss.TRUFFLE_TOAD_KING -> 26
            GuardianBoss.LANTERN_CRAB_BARON -> 36
            GuardianBoss.STARDUST_MOTH -> 48
        }
        val baseInterval = when (boss) {
            GuardianBoss.BRAMBLE_BADGER -> 3_400L
            GuardianBoss.TRUFFLE_TOAD_KING -> 3_000L
            GuardianBoss.LANTERN_CRAB_BARON -> 2_650L
            GuardianBoss.STARDUST_MOTH -> 2_350L
        }
        val telegraph = when (difficulty) {
            BossDifficulty.NORMAL -> 1_250L
            BossDifficulty.FIERCE -> 1_050L
            BossDifficulty.ASCENDED -> 900L
            BossDifficulty.MYTHIC -> 780L
            BossDifficulty.SOVEREIGN -> 680L
        }
        val speedFactor = when (difficulty) {
            BossDifficulty.NORMAL -> 1.0f
            BossDifficulty.FIERCE -> 0.90f
            BossDifficulty.ASCENDED -> 0.80f
            BossDifficulty.MYTHIC -> 0.72f
            BossDifficulty.SOVEREIGN -> 0.65f
        }

        val elemLabel = when {
            strong -> "★ WEAK! ${element.displayName} +28%"
            element == PatternElement.SHADOW -> "Shadow +8% Crit"
            element == PatternElement.PURE -> "Pure +Shield"
            else -> "Weak to ${weakness.displayName}"
        }

        return BossCombatProfile(
            playerMaxHp = playerMaxHp,
            playerDef = playerDef,
            baseHitDmg = baseHitDmg,
            critChanceBps = critChance,
            critDmgMultPct = critDmgMult,
            armorBreakBps = armorBreak,
            doubleHitBps = doubleHit,
            elementalStrong = strong,
            elementalLabel = elemLabel,
            uniqueLuckBps = uniqueLuck,
            bossMaxHp = (baseBossHp * difficulty.hpMultPct) / 100,
            bossAttackDmg = (baseBossDmg * difficulty.dmgMultPct) / 100,
            bossAttackIntervalMs = (baseInterval * speedFactor).toLong().coerceAtLeast(1_550L),
            bossTelegraphMs = telegraph
        )
    }

    /** Calculates real incoming damage mitigated by DEF and Parry/Guard timing. */
    fun mitigateBossDamage(rawDmg: Int, def: Int, parried: Boolean, guarding: Boolean): Int {
        if (parried) return 0
        val reduced = (rawDmg * 100) / (100 + def.coerceAtLeast(0) * 3)
        return if (guarding) (reduced * 35) / 100 else reduced.coerceAtLeast(2)
    }

    fun uniqueDropChanceBps(diff: BossDifficulty, uniqueLuckBps: Int, dryStreak: Int): Int {
        if (dryStreak + 1 >= UNIQUE_DRY_PITY) return 10_000
        return ((diff.uniqueDropBps * (10_000 + uniqueLuckBps)) / 10_000).coerceIn(100, 9_500)
    }
}
