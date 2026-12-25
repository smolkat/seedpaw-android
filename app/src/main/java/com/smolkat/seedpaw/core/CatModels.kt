package com.smolkat.seedpaw.core

enum class PatternElement(val displayName: String, val badge: String, val colorArgb: Int, val shortPerk: String) {
    PURE("Pure", "◆", 0xFFCBD5E1.toInt(), "+18 HP & +6 DEF"),
    VERDANT("Verdant", "♣", 0xFF34D399.toInt(), "+28% vs Badger"),
    BLOOM("Bloom", "❀", 0xFFF472B6.toInt(), "+28% vs Toad King"),
    SHADOW("Shadow", "☾", 0xFF94A3B8.toInt(), "+8% Crit vs all"),
    TIDE("Tide", "≈", 0xFF38BDF8.toInt(), "+28% vs Crab Baron"),
    ASTRAL("Astral", "✦", 0xFFC084FC.toInt(), "+28% vs Moth")
}

enum class Rarity(
    val displayName: String,
    val tierTitle: String,
    val weightBps: Int,
    val baseYieldMin: Long,
    val baseYieldMax: Long,
    val colorArgb: Int,
    val marketFloorCoins: Long,
    val fusionCostCoins: Long,
    val shardBonus: Long,
    val perkPowerPct: Int,
    val forageBonusPct: Int,
    val bossAtkBonus: Int,
    val critDmgBonusBps: Int,
    val armorBreakBps: Int,
    val doubleHitChanceBps: Int,
    val uniqueDropBonusBps: Int
) {
    COMMON(
        "Common", "Tier I", 5500, 4L, 7L, 0xFF94A3B8.toInt(),
        110L, 220L, 0L, 100, 0, 0, 0, 0, 0, 0
    ),
    UNCOMMON(
        "Uncommon", "Tier II", 2600, 10L, 16L, 0xFF34D399.toInt(),
        320L, 720L, 0L, 125, 10, 5, 600, 300, 0, 100
    ),
    RARE(
        "Rare", "Tier III", 1200, 24L, 38L, 0xFF38BDF8.toInt(),
        950L, 2_400L, 1L, 160, 22, 12, 1_400, 800, 600, 250
    ),
    EPIC(
        "Epic", "Tier IV", 500, 60L, 95L, 0xFFC084FC.toInt(),
        3_200L, 8_500L, 2L, 210, 38, 22, 2_400, 1_500, 1_200, 500
    ),
    MYTHIC(
        "Mythic", "Tier V", 170, 150L, 240L, 0xFFFB923C.toInt(),
        12_000L, 34_000L, 6L, 280, 60, 36, 3_800, 2_400, 1_800, 800
    ),
    PRISMATIC(
        "Prismatic", "Tier VI", 30, 380L, 600L, 0xFFF472B6.toInt(),
        52_000L, 0L, 15L, 400, 90, 56, 5_500, 3_500, 3_200, 1_200
    );

    fun nextTier(): Rarity? = when (this) {
        COMMON -> UNCOMMON
        UNCOMMON -> RARE
        RARE -> EPIC
        EPIC -> MYTHIC
        MYTHIC -> PRISMATIC
        PRISMATIC -> null
    }

    val isHighTier: Boolean get() = ordinal >= EPIC.ordinal

    fun tierIdentitySummary(): String {
        val parts = mutableListOf("${perkPowerPct}% Perk", "+${forageBonusPct}% Loot")
        if (bossAtkBonus > 0) parts.add("+$bossAtkBonus ATK")
        if (doubleHitChanceBps > 0) parts.add("${doubleHitChanceBps / 100}% 2×Hit")
        if (uniqueDropBonusBps > 0) parts.add("+${uniqueDropBonusBps / 100}% Luck")
        return parts.joinToString(" • ")
    }
}

enum class EarShape(val displayName: String) {
    POINTED("Pointed"),
    FOLDED("Folded"),
    TUFTED("Tufted"),
    ROUND("Round")
}

enum class TailType(val displayName: String) {
    WHIP("Whip"),
    BOB("Bob"),
    PLUME("Plume"),
    CURLED("Curled")
}

enum class BodyBuild(val displayName: String) {
    SLEEK("Sleek"),
    CLASSIC("Classic"),
    CHONKY("Chonky")
}

enum class EyeStyle(val displayName: String) {
    ALMOND("Almond"),
    ROUND("Round"),
    SLEEPY("Sleepy"),
    STARRY("Starry")
}

enum class CoatPattern(
    val displayName: String,
    val yieldBonusBps: Int,
    val element: PatternElement
) {
    SOLID("Solid", 200, PatternElement.PURE),
    TABBY("Tabby", 400, PatternElement.VERDANT),
    CALICO("Calico", 600, PatternElement.BLOOM),
    TUXEDO("Tuxedo", 550, PatternElement.SHADOW),
    SIAMESE("Siamese", 750, PatternElement.TIDE),
    COSMIC("Cosmic", 1_200, PatternElement.ASTRAL)
}

enum class PassivePerk(val displayName: String, val shortDesc: String) {
    MARKET_SAVVY("Market Savvy", "Exchange fee discount (scales w/ tier)"),
    FORAGER("Forager", "Rare drop & bait luck (scales w/ tier)"),
    CHARMING("Charming", "Offline visitor rate (scales w/ tier)"),
    ZEN_PURR("Zen Purr", "Offline Coin yield (scales w/ tier)"),
    ALCHEMIST("Alchemist", "Fusion coin discount (scales w/ tier)");

    fun scaledSummary(rarity: Rarity): String {
        val m = rarity.perkPowerPct
        return when (this) {
            MARKET_SAVVY -> "-${GameMath.formatBps((10L * m) / 100L)} exchange fee"
            FORAGER -> "+${(3 * m) / 100}% rare drop luck"
            CHARMING -> "+${(5 * m) / 100}% visitor rate"
            ZEN_PURR -> "+${(4 * m) / 100}% offline yield"
            ALCHEMIST -> "-${(3 * m) / 100}% fusion fee"
        }
    }
}

/** Pure integer-backed ARGB palette produced deterministically from seed bits. */
data class CatPalette(
    val primaryArgb: Int,
    val secondaryArgb: Int,
    val accentArgb: Int,
    val eyeArgb: Int,
    val noseArgb: Int,
    val auraArgb: Int,
    val primaryHueDeg: Int
)

data class CatTraits(
    val rawSeed: Long,
    val canonicalSeed: String,
    val rarity: Rarity,
    val rarityRollBps: Int,
    val earShape: EarShape,
    val tailType: TailType,
    val bodyBuild: BodyBuild,
    val eyeStyle: EyeStyle,
    val pattern: CoatPattern,
    val palette: CatPalette,
    val baseYieldPerMin: Long,
    val perk: PassivePerk,
    val displayName: String,
    val catdexKey: String
)

data class CatEntity(
    val id: Long,
    val canonicalSeed: String,
    val traits: CatTraits,
    val nickname: String,
    val acquiredAtMillis: Long,
    val origin: String,
    val isListed: Boolean = false,
    val inHabitat: Boolean = true,
    val isSandbox: Boolean = false
)

data class MintedCatOutcome(
    val cat: CatEntity,
    val isNewCatdex: Boolean,
    val bonusDust: Long = 0L,
    val patternHarmonyHit: Boolean = false
)

data class BatchScoutOutcome(
    val outcomes: List<MintedCatOutcome>,
    val tier: ScoutTier
)

enum class CatOrigin(val label: String) {
    STARTER("Starter"),
    HABITAT("Habitat"),
    SCOUT("Scout"),
    FUSION("Fusion"),
    MARKET("Market"),
    IMPORT("Imported"),
    BOSS("Boss Trophy")
}
