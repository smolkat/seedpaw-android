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
    COMMON("Common", 5500, 4L, 8L, 0xFF94A3B8.toInt(), 90L, 120L, 0L),
    UNCOMMON("Uncommon", 2600, 9L, 15L, 0xFF34D399.toInt(), 210L, 300L, 0L),
    RARE("Rare", 1200, 17L, 27L, 0xFF38BDF8.toInt(), 560L, 720L, 1L),
    EPIC("Epic", 500, 30L, 48L, 0xFFC084FC.toInt(), 1_650L, 2_100L, 2L),
    MYTHIC("Mythic", 170, 52L, 84L, 0xFFFB923C.toInt(), 5_400L, 6_500L, 5L),
    PRISMATIC("Prismatic", 30, 95L, 150L, 0xFFF472B6.toInt(), 16_000L, 0L, 12L);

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

enum class CatOrigin(val label: String) {
    STARTER("Starter"),
    HABITAT("Habitat"),
    SCOUT("Scout"),
    FUSION("Fusion"),
    MARKET("Market"),
    IMPORT("Imported")
}
