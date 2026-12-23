package com.smolkat.seedpaw.core

enum class Rarity(
    val displayName: String,
    val weightBps: Int,
    val baseYieldMin: Long,
    val baseYieldMax: Long,
    val colorArgb: Int,
    val marketFloorCoins: Long,
    val fusionCostCoins: Long,
    val shardBonus: Long
) {
    COMMON("Common", 5500, 5L, 9L, 0xFF94A3B8.toInt(), 120L, 350L, 0L),
    UNCOMMON("Uncommon", 2600, 12L, 20L, 0xFF34D399.toInt(), 480L, 1_600L, 0L),
    RARE("Rare", 1200, 28L, 45L, 0xFF38BDF8.toInt(), 2_000L, 7_500L, 1L),
    EPIC("Epic", 500, 65L, 105L, 0xFFC084FC.toInt(), 8_500L, 36_000L, 3L),
    MYTHIC("Mythic", 170, 150L, 240L, 0xFFFB923C.toInt(), 38_000L, 180_000L, 8L),
    PRISMATIC("Prismatic", 30, 340L, 520L, 0xFFF472B6.toInt(), 180_000L, 0L, 20L);

    fun nextTier(): Rarity? = when (this) {
        COMMON -> UNCOMMON
        UNCOMMON -> RARE
        RARE -> EPIC
        EPIC -> MYTHIC
        MYTHIC -> PRISMATIC
        PRISMATIC -> null
    }

    val isHighTier: Boolean get() = ordinal >= EPIC.ordinal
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

enum class CoatPattern(val displayName: String, val yieldBonusBps: Int) {
    SOLID("Solid", 0),
    TABBY("Tabby", 250),
    CALICO("Calico", 400),
    TUXEDO("Tuxedo", 350),
    SIAMESE("Siamese", 500),
    COSMIC("Cosmic", 850)
}

enum class PassivePerk(val displayName: String, val shortDesc: String) {
    MARKET_SAVVY("Market Savvy", "-0.25% exchange fee"),
    FORAGER("Forager", "+5% rare bait drop"),
    CHARMING("Charming", "+8% visitor rate"),
    ZEN_PURR("Zen Purr", "+6% offline yield"),
    ALCHEMIST("Alchemist", "-5% fusion fee")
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
    val isNewCatdex: Boolean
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
    IMPORT("Imported")
}
