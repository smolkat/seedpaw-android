package com.smolkat.seedpaw.core

enum class GearSlot(val displayName: String, val shortName: String) {
    WEAPON("Weapon", "Wpn"),
    ARMOR("Armor", "Arm"),
    ACCESSORY("Accessory", "Acc"),
    TOOL("Tool", "Tool")
}

enum class ItemTier(
    val tierNum: Int,
    val displayName: String,
    val colorArgb: Int,
    val salvageDust: Long,
    val reqSkillLevel: Int
) {
    T1(1, "T1 Twig", 0xFF94A3B8.toInt(), 8L, 1),
    T2(2, "T2 Copper", 0xFF34D399.toInt(), 20L, 3),
    T3(3, "T3 Silver", 0xFF38BDF8.toInt(), 48L, 6),
    T4(4, "T4 Starforged", 0xFFC084FC.toInt(), 110L, 10),
    T5(5, "T5 Astral", 0xFFFBBF24.toInt(), 240L, 14);

    val badgeLabel: String get() = "T$tierNum"
}

enum class GearSet(
    val displayName: String,
    val accentArgb: Int,
    val bonus2Desc: String,
    val bonus4Desc: String
) {
    NONE("Independent", 0xFF94A3B8.toInt(), "", ""),
    WILDWOOD(
        "Wildwood",
        0xFF34D399.toInt(),
        "+15% Forage Loot & +6 ATK",
        "+25% Forage Loot, +14 ATK & +10% Crit"
    ),
    TIDEBORN(
        "Tideborn",
        0xFF38BDF8.toInt(),
        "+20% Crit DMG & +18 HP",
        "+35% Crit DMG, +45 HP & +12% Unique Luck"
    ),
    ASTRAL(
        "Astral",
        0xFFC084FC.toInt(),
        "+22% Habitat Yield & +15% XP",
        "+40% Habitat Yield, +28% XP & +12% Double-Hit"
    ),
    RELIC(
        "Guardian Relic",
        0xFFFBBF24.toInt(),
        "+12% All Stats & +10% Boss Loot",
        "+25% All Stats, +22% Boss Loot & +15% Unique Luck"
    )
}

data class GearStats(
    val atk: Int = 0,
    val maxHp: Int = 0,
    val def: Int = 0,
    val critChanceBps: Int = 0,
    val critDmgBps: Int = 0,
    val lootBonusBps: Int = 0,
    val yieldBonusBps: Int = 0,
    val xpBonusBps: Int = 0,
    val uniqueLuckBps: Int = 0,
    val doubleHitBps: Int = 0,
    val armorBreakBps: Int = 0
) {
    operator fun plus(other: GearStats): GearStats = GearStats(
        atk = atk + other.atk,
        maxHp = maxHp + other.maxHp,
        def = def + other.def,
        critChanceBps = critChanceBps + other.critChanceBps,
        critDmgBps = critDmgBps + other.critDmgBps,
        lootBonusBps = lootBonusBps + other.lootBonusBps,
        yieldBonusBps = yieldBonusBps + other.yieldBonusBps,
        xpBonusBps = xpBonusBps + other.xpBonusBps,
        uniqueLuckBps = uniqueLuckBps + other.uniqueLuckBps,
        doubleHitBps = doubleHitBps + other.doubleHitBps,
        armorBreakBps = armorBreakBps + other.armorBreakBps
    )

    fun powerScore(): Int =
        atk * 6 +
            maxHp / 2 +
            def * 4 +
            critChanceBps / 45 +
            critDmgBps / 90 +
            lootBonusBps / 75 +
            yieldBonusBps / 75 +
            xpBonusBps / 110 +
            uniqueLuckBps / 60 +
            doubleHitBps / 50 +
            armorBreakBps / 60

    fun compactSummary(): String {
        val parts = mutableListOf<String>()
        if (atk > 0) parts.add("+$atk ATK")
        if (maxHp > 0) parts.add("+$maxHp HP")
        if (def > 0) parts.add("+$def DEF")
        if (critChanceBps > 0) parts.add("+${critChanceBps / 100}% Crit")
        if (critDmgBps > 0) parts.add("+${critDmgBps / 100}% CDmg")
        if (lootBonusBps > 0) parts.add("+${lootBonusBps / 100}% Loot")
        if (yieldBonusBps > 0) parts.add("+${yieldBonusBps / 100}% Yield")
        if (xpBonusBps > 0) parts.add("+${xpBonusBps / 100}% XP")
        if (uniqueLuckBps > 0) parts.add("+${uniqueLuckBps / 100}% Luck")
        if (doubleHitBps > 0) parts.add("+${doubleHitBps / 100}% 2xHit")
        if (armorBreakBps > 0) parts.add("+${armorBreakBps / 100}% Break")
        return parts.joinToString(" • ")
    }
}

enum class GearTemplate(
    val displayName: String,
    val slot: GearSlot,
    val tier: ItemTier,
    val gearSet: GearSet,
    val isUnique: Boolean,
    val uniqueSource: GuardianBoss?,
    val baseStats: GearStats,
    val craftCoins: Long,
    val craftShards: Long,
    val craftDust: Long,
    val craftTrophies: Long,
    val loreNote: String
) {
    // --- WEAPONS ---
    TWIG_PAWSTAFF(
        "Twig Pawstaff", GearSlot.WEAPON, ItemTier.T1, GearSet.WILDWOOD, false, null,
        GearStats(atk = 4, critChanceBps = 200, xpBonusBps = 300),
        160L, 0L, 0L, 0L, "Carved starter staff for meadow trails."
    ),
    COPPER_PAWBLADE(
        "Copper Pawblade", GearSlot.WEAPON, ItemTier.T2, GearSet.WILDWOOD, false, null,
        GearStats(atk = 9, critChanceBps = 450, armorBreakBps = 800),
        620L, 2L, 12L, 0L, "Balanced copper edge tuned for young Guardians."
    ),
    BRAMBLEFANG_DAGGER(
        "Bramblefang Dagger", GearSlot.WEAPON, ItemTier.T2, GearSet.RELIC, true, GuardianBoss.BRAMBLE_BADGER,
        GearStats(atk = 14, critChanceBps = 800, critDmgBps = 1_500, lootBonusBps = 1_000, armorBreakBps = 1_400),
        1_800L, 4L, 25L, 3L, "Bramble Badger unique • Shreds woodland armor."
    ),
    SILVER_REAPER(
        "Silver Tideblade", GearSlot.WEAPON, ItemTier.T3, GearSet.TIDEBORN, false, null,
        GearStats(atk = 18, critChanceBps = 750, critDmgBps = 2_000, doubleHitBps = 500),
        2_800L, 6L, 45L, 0L, "Moon-tempered blade drawn from wharf mist."
    ),
    STARFORGED_HALBERD(
        "Starforged Halberd", GearSlot.WEAPON, ItemTier.T4, GearSet.ASTRAL, false, null,
        GearStats(atk = 30, critChanceBps = 1_100, critDmgBps = 3_000, armorBreakBps = 2_000, doubleHitBps = 800),
        12_500L, 18L, 110L, 2L, "Heavy celestial polearm with crushing staggers."
    ),
    ASTRAL_SCEPTER(
        "Astral Sovereign Staff", GearSlot.WEAPON, ItemTier.T5, GearSet.ASTRAL, false, null,
        GearStats(atk = 46, critChanceBps = 1_500, critDmgBps = 4_500, yieldBonusBps = 1_800, doubleHitBps = 1_400, armorBreakBps = 2_800),
        48_000L, 42L, 260L, 5L, "Pinnacle weapon humming with Prismatic starlight."
    ),

    // --- ARMOR ---
    LINEN_CAPE(
        "Linen Scout Cape", GearSlot.ARMOR, ItemTier.T1, GearSet.WILDWOOD, false, null,
        GearStats(maxHp = 20, def = 3),
        140L, 0L, 0L, 0L, "Light woven cloak that softens bramble scrapes."
    ),
    MOSS_VEST(
        "Mossbark Vest", GearSlot.ARMOR, ItemTier.T2, GearSet.WILDWOOD, false, null,
        GearStats(maxHp = 40, def = 7, lootBonusBps = 600),
        580L, 2L, 10L, 0L, "Springy bark plates woven with forest moss."
    ),
    TOADKING_MANTLE(
        "Toadking Moss Mantle", GearSlot.ARMOR, ItemTier.T3, GearSet.RELIC, true, GuardianBoss.TRUFFLE_TOAD_KING,
        GearStats(maxHp = 78, def = 15, yieldBonusBps = 1_200, uniqueLuckBps = 600),
        5_200L, 10L, 65L, 4L, "Truffle Toad King unique • Bulwark of the Hollow."
    ),
    TIDE_MAIL(
        "Tidecrest Mail", GearSlot.ARMOR, ItemTier.T3, GearSet.TIDEBORN, false, null,
        GearStats(maxHp = 65, def = 12, critDmgBps = 1_200),
        2_600L, 6L, 40L, 0L, "Sea-glass scales that turn fierce blows aside."
    ),
    STARWEAVE_COAT(
        "Starweave Mantle", GearSlot.ARMOR, ItemTier.T4, GearSet.ASTRAL, false, null,
        GearStats(maxHp = 110, def = 20, yieldBonusBps = 1_600, xpBonusBps = 1_200),
        11_500L, 16L, 95L, 2L, "Woven from twilight silk; boosts every Sanctuary."
    ),
    PRISMATIC_AEGIS(
        "Prismatic Aegis", GearSlot.ARMOR, ItemTier.T5, GearSet.ASTRAL, false, null,
        GearStats(maxHp = 175, def = 32, yieldBonusBps = 2_400, uniqueLuckBps = 1_200, armorBreakBps = 1_500),
        44_000L, 38L, 230L, 5L, "Radiant shield-coat of the Astral Canopy."
    ),

    // --- ACCESSORIES ---
    COPPER_BELL(
        "Copper Sanctuary Bell", GearSlot.ACCESSORY, ItemTier.T1, GearSet.WILDWOOD, false, null,
        GearStats(yieldBonusBps = 800, xpBonusBps = 400),
        220L, 0L, 0L, 0L, "Gentle chime that calms your Sanctuary cats."
    ),
    SILVER_CHARM(
        "Silver Tide Charm", GearSlot.ACCESSORY, ItemTier.T3, GearSet.TIDEBORN, false, null,
        GearStats(atk = 6, critChanceBps = 500, yieldBonusBps = 1_400, xpBonusBps = 800),
        3_100L, 7L, 50L, 0L, "Talisman favoring steady trades & crit strikes."
    ),
    STAR_AMULET(
        "Starforged Amulet", GearSlot.ACCESSORY, ItemTier.T4, GearSet.ASTRAL, false, null,
        GearStats(atk = 12, critDmgBps = 2_200, yieldBonusBps = 2_200, uniqueLuckBps = 800),
        14_000L, 20L, 120L, 2L, "Resonates with rare patterns and high-tier cats."
    ),
    STARDUST_CROWN(
        "Stardust Sovereign Crown", GearSlot.ACCESSORY, ItemTier.T5, GearSet.RELIC, true, GuardianBoss.STARDUST_MOTH,
        GearStats(atk = 24, maxHp = 45, def = 10, critChanceBps = 900, critDmgBps = 3_000, yieldBonusBps = 3_500, uniqueLuckBps = 2_000, xpBonusBps = 2_000),
        68_000L, 55L, 340L, 8L, "Stardust Moth unique • Apex relic of SeedPaw."
    ),

    // --- TOOLS ---
    CLOVER_BOOTS(
        "Clover Dash Boots", GearSlot.TOOL, ItemTier.T2, GearSet.WILDWOOD, false, null,
        GearStats(atk = 4, critChanceBps = 400, critDmgBps = 1_000, lootBonusBps = 1_000),
        480L, 1L, 8L, 0L, "Nimble boots — EVERY rank now boosts real strike & crit."
    ),
    STARLIGHT_NET(
        "Starlight Trail Net", GearSlot.TOOL, ItemTier.T2, GearSet.TIDEBORN, false, null,
        GearStats(lootBonusBps = 1_800, xpBonusBps = 900, uniqueLuckBps = 300),
        740L, 2L, 14L, 0L, "Wide enchanted net pulling extra Forage treasures."
    ),
    CRAB_TIDE_LANTERN(
        "Crab Baron Tide Lantern", GearSlot.TOOL, ItemTier.T4, GearSet.RELIC, true, GuardianBoss.LANTERN_CRAB_BARON,
        GearStats(atk = 10, critDmgBps = 2_200, lootBonusBps = 2_800, xpBonusBps = 1_500, uniqueLuckBps = 1_200),
        16_500L, 22L, 130L, 5L, "Lantern Crab Baron unique • Illuminates rare drops."
    ),
    ASTRAL_COMPASS(
        "Astral Wayfinder", GearSlot.TOOL, ItemTier.T5, GearSet.ASTRAL, false, null,
        GearStats(lootBonusBps = 3_600, yieldBonusBps = 1_600, xpBonusBps = 2_200, uniqueLuckBps = 1_500, doubleHitBps = 800),
        42_000L, 35L, 220L, 4L, "Points straight toward mythics & secret troves."
    );

    companion object {
        const val MAX_TEMPER = 5

        fun uniqueForBoss(boss: GuardianBoss): GearTemplate =
            entries.first { it.uniqueSource == boss }
    }
}

data class OwnedGearItem(
    val id: Long,
    val template: GearTemplate,
    val temperLevel: Int,
    val isEquipped: Boolean
) {
    /** Real linear scaling per +1 temper: +18% to every single stat at +1..+5 (+90% at +5!). */
    fun effectiveStats(): GearStats {
        val safeTemper = temperLevel.coerceIn(0, GearTemplate.MAX_TEMPER)
        val pct = 100 + safeTemper * 18
        val b = template.baseStats
        return GearStats(
            atk = (b.atk * pct) / 100,
            maxHp = (b.maxHp * pct) / 100,
            def = (b.def * pct) / 100,
            critChanceBps = (b.critChanceBps * pct) / 100,
            critDmgBps = (b.critDmgBps * pct) / 100,
            lootBonusBps = (b.lootBonusBps * pct) / 100,
            yieldBonusBps = (b.yieldBonusBps * pct) / 100,
            xpBonusBps = (b.xpBonusBps * pct) / 100,
            uniqueLuckBps = (b.uniqueLuckBps * pct) / 100,
            doubleHitBps = (b.doubleHitBps * pct) / 100,
            armorBreakBps = (b.armorBreakBps * pct) / 100
        )
    }

    fun powerScore(): Int = effectiveStats().powerScore()

    fun displayNameWithTemper(): String =
        if (temperLevel > 0) "${template.displayName} +$temperLevel" else template.displayName

    fun temperCostCoins(): Long {
        if (temperLevel >= GearTemplate.MAX_TEMPER) return 0L
        val base = maxOf(180L, template.craftCoins / 2L)
        return base * (temperLevel + 1L) * (temperLevel + 1L)
    }

    fun temperCostDust(): Long {
        if (temperLevel >= GearTemplate.MAX_TEMPER) return 0L
        return (template.tier.tierNum.toLong() * 8L) * (temperLevel + 1L)
    }

    fun temperCostShards(): Long {
        if (temperLevel >= GearTemplate.MAX_TEMPER || temperLevel == 0) return 0L
        return (template.tier.tierNum.toLong() * temperLevel.toLong()).coerceAtLeast(1L)
    }

    fun temperCostTrophies(): Long {
        if (temperLevel < 3 || temperLevel >= GearTemplate.MAX_TEMPER) return 0L
        return if (template.isUnique || template.tier.tierNum >= 4) (temperLevel - 2).toLong() else 0L
    }

    fun salvageDustValue(): Long =
        template.tier.salvageDust + temperLevel.toLong() * template.tier.tierNum.toLong() * 6L +
            if (template.isUnique) 30L else 0L
}

data class LoadoutSummary(
    val equipped: Map<GearSlot, OwnedGearItem>,
    val totalStats: GearStats,
    val activeSetBonuses: List<Pair<GearSet, String>>,
    val totalPower: Int
)

object GearMath {
    fun summarizeLoadout(items: List<OwnedGearItem>): LoadoutSummary {
        val equipped = items.filter { it.isEquipped }.associateBy { it.template.slot }
        var stats = GearStats()
        val setCounts = mutableMapOf<GearSet, Int>()
        for (item in equipped.values) {
            stats += item.effectiveStats()
            val set = item.template.gearSet
            if (set != GearSet.NONE) {
                setCounts[set] = (setCounts[set] ?: 0) + 1
            }
        }
        val activeBonuses = mutableListOf<Pair<GearSet, String>>()
        for ((set, count) in setCounts) {
            when (set) {
                GearSet.WILDWOOD -> {
                    if (count >= 4) {
                        stats += GearStats(atk = 14, critChanceBps = 1_000, lootBonusBps = 2_500)
                        activeBonuses.add(set to "4pc: ${set.bonus4Desc}")
                    } else if (count >= 2) {
                        stats += GearStats(atk = 6, lootBonusBps = 1_500)
                        activeBonuses.add(set to "2pc: ${set.bonus2Desc}")
                    }
                }
                GearSet.TIDEBORN -> {
                    if (count >= 4) {
                        stats += GearStats(maxHp = 45, critDmgBps = 3_500, uniqueLuckBps = 1_200)
                        activeBonuses.add(set to "4pc: ${set.bonus4Desc}")
                    } else if (count >= 2) {
                        stats += GearStats(maxHp = 18, critDmgBps = 2_000)
                        activeBonuses.add(set to "2pc: ${set.bonus2Desc}")
                    }
                }
                GearSet.ASTRAL -> {
                    if (count >= 4) {
                        stats += GearStats(yieldBonusBps = 4_000, xpBonusBps = 2_800, doubleHitBps = 1_200)
                        activeBonuses.add(set to "4pc: ${set.bonus4Desc}")
                    } else if (count >= 2) {
                        stats += GearStats(yieldBonusBps = 2_200, xpBonusBps = 1_500)
                        activeBonuses.add(set to "2pc: ${set.bonus2Desc}")
                    }
                }
                GearSet.RELIC -> {
                    if (count >= 4) {
                        stats = GearStats(
                            atk = (stats.atk * 125) / 100,
                            maxHp = (stats.maxHp * 125) / 100,
                            def = (stats.def * 125) / 100,
                            critChanceBps = stats.critChanceBps + 800,
                            critDmgBps = stats.critDmgBps + 2_500,
                            lootBonusBps = stats.lootBonusBps + 2_200,
                            yieldBonusBps = stats.yieldBonusBps + 2_200,
                            xpBonusBps = stats.xpBonusBps + 1_500,
                            uniqueLuckBps = stats.uniqueLuckBps + 1_500,
                            doubleHitBps = stats.doubleHitBps + 800,
                            armorBreakBps = stats.armorBreakBps + 1_500
                        )
                        activeBonuses.add(set to "4pc: ${set.bonus4Desc}")
                    } else if (count >= 2) {
                        stats = GearStats(
                            atk = (stats.atk * 112) / 100,
                            maxHp = (stats.maxHp * 112) / 100,
                            def = (stats.def * 112) / 100,
                            critChanceBps = stats.critChanceBps + 300,
                            critDmgBps = stats.critDmgBps + 1_000,
                            lootBonusBps = stats.lootBonusBps + 1_000,
                            yieldBonusBps = stats.yieldBonusBps + 1_000,
                            xpBonusBps = stats.xpBonusBps + 600,
                            uniqueLuckBps = stats.uniqueLuckBps + 600,
                            doubleHitBps = stats.doubleHitBps + 300,
                            armorBreakBps = stats.armorBreakBps + 600
                        )
                        activeBonuses.add(set to "2pc: ${set.bonus2Desc}")
                    }
                }
                GearSet.NONE -> Unit
            }
        }
        return LoadoutSummary(equipped, stats, activeBonuses, stats.powerScore())
    }
}
