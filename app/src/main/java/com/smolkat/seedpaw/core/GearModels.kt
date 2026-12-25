package com.smolkat.seedpaw.core

enum class GearSlot(val displayName: String, val shortName: String) {
    WEAPON("Weapon", "Wpn"),
    ARMOR("Armor", "Arm"),
    ACCESSORY("Accessory", "Acc"),
    TOOL("Tool", "Tool")
}

enum class GearSource(val badge: String) {
    FORGE("Forge"),
    SHOP("Shop"),
    UNIQUE("Boss Unique")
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
    T5(5, "T5 Astral", 0xFFFBBF24.toInt(), 240L, 14),
    T6(6, "T6 Celestial", 0xFFF472B6.toInt(), 520L, 18);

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
    MERCHANT(
        "Gilded Guild",
        0xFFD97706.toInt(),
        "+14% Habitat Yield & +12% Loot",
        "+28% Habitat Yield, +22% Loot & +10% Crit"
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
    ),
    CELESTIAL(
        "Celestial",
        0xFFF472B6.toInt(),
        "+18% All Stats & +20% Yield",
        "+35% All Stats, +40% Yield, +15% 2xHit & +18% Luck"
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
    val loreNote: String,
    val source: GearSource = if (isUnique) GearSource.UNIQUE else GearSource.FORGE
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
        1_100L, 2L, 12L, 0L, "Balanced copper edge tuned for young Guardians."
    ),
    GUILD_KNIFE(
        "Guild Merchant Knife", GearSlot.WEAPON, ItemTier.T2, GearSet.MERCHANT, false, null,
        GearStats(atk = 11, critChanceBps = 500, lootBonusBps = 600),
        1_650L, 2L, 0L, 0L, "Guild Armory • Instant buy blade for mid-tier trails.",
        GearSource.SHOP
    ),
    BRAMBLEFANG_DAGGER(
        "Bramblefang Dagger", GearSlot.WEAPON, ItemTier.T2, GearSet.RELIC, true, GuardianBoss.BRAMBLE_BADGER,
        GearStats(atk = 14, critChanceBps = 800, critDmgBps = 1_500, lootBonusBps = 1_000, armorBreakBps = 1_400),
        2_400L, 4L, 25L, 3L, "Bramble Badger unique • Shreds woodland armor."
    ),
    SILVER_REAPER(
        "Silver Tideblade", GearSlot.WEAPON, ItemTier.T3, GearSet.TIDEBORN, false, null,
        GearStats(atk = 18, critChanceBps = 750, critDmgBps = 2_000, doubleHitBps = 500),
        5_600L, 6L, 45L, 0L, "Moon-tempered blade drawn from wharf mist."
    ),
    STARFORGED_HALBERD(
        "Starforged Halberd", GearSlot.WEAPON, ItemTier.T4, GearSet.ASTRAL, false, null,
        GearStats(atk = 30, critChanceBps = 1_100, critDmgBps = 3_000, armorBreakBps = 2_000, doubleHitBps = 800),
        22_000L, 18L, 110L, 2L, "Heavy celestial polearm with crushing staggers."
    ),
    GILDED_GREATSWORD(
        "Gilded Greatsword", GearSlot.WEAPON, ItemTier.T4, GearSet.MERCHANT, false, null,
        GearStats(atk = 32, critChanceBps = 1_200, critDmgBps = 2_600, lootBonusBps = 1_400),
        34_000L, 24L, 0L, 0L, "Guild Armory • Ornate blade gleaming with bazaar gold.",
        GearSource.SHOP
    ),
    ASTRAL_SCEPTER(
        "Astral Sovereign Staff", GearSlot.WEAPON, ItemTier.T5, GearSet.ASTRAL, false, null,
        GearStats(atk = 46, critChanceBps = 1_500, critDmgBps = 4_500, yieldBonusBps = 1_800, doubleHitBps = 1_400, armorBreakBps = 2_800),
        85_000L, 42L, 260L, 5L, "Pinnacle weapon humming with Prismatic starlight."
    ),
    CELESTIAL_REAVER(
        "Celestial Reaver", GearSlot.WEAPON, ItemTier.T6, GearSet.CELESTIAL, false, null,
        GearStats(atk = 68, critChanceBps = 1_800, critDmgBps = 5_500, doubleHitBps = 1_800, armorBreakBps = 3_200),
        420_000L, 110L, 0L, 0L, "Guild Armory • Apex T6 blade forged of falling stars.",
        GearSource.SHOP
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
        1_050L, 2L, 10L, 0L, "Springy bark plates woven with forest moss."
    ),
    TOADKING_MANTLE(
        "Toadking Moss Mantle", GearSlot.ARMOR, ItemTier.T3, GearSet.RELIC, true, GuardianBoss.TRUFFLE_TOAD_KING,
        GearStats(maxHp = 78, def = 15, yieldBonusBps = 1_200, uniqueLuckBps = 600),
        8_400L, 10L, 65L, 4L, "Truffle Toad King unique • Bulwark of the Hollow."
    ),
    TIDE_MAIL(
        "Tidecrest Mail", GearSlot.ARMOR, ItemTier.T3, GearSet.TIDEBORN, false, null,
        GearStats(maxHp = 65, def = 12, critDmgBps = 1_200),
        5_200L, 6L, 40L, 0L, "Sea-glass scales that turn fierce blows aside."
    ),
    BRONZE_BRIGANDINE(
        "Guild Brigandine", GearSlot.ARMOR, ItemTier.T3, GearSet.MERCHANT, false, null,
        GearStats(maxHp = 78, def = 14, yieldBonusBps = 1_000),
        8_500L, 8L, 0L, 0L, "Guild Armory • Sturdy caravan plate with brass trim.",
        GearSource.SHOP
    ),
    STARWEAVE_COAT(
        "Starweave Mantle", GearSlot.ARMOR, ItemTier.T4, GearSet.ASTRAL, false, null,
        GearStats(maxHp = 110, def = 20, yieldBonusBps = 1_600, xpBonusBps = 1_200),
        20_000L, 16L, 95L, 2L, "Woven from twilight silk; boosts every Sanctuary."
    ),
    PRISMATIC_AEGIS(
        "Prismatic Aegis", GearSlot.ARMOR, ItemTier.T5, GearSet.ASTRAL, false, null,
        GearStats(maxHp = 175, def = 32, yieldBonusBps = 2_400, uniqueLuckBps = 1_200, armorBreakBps = 1_500),
        78_000L, 38L, 230L, 5L, "Radiant shield-coat of the Astral Canopy."
    ),
    SOVEREIGN_CUIRASS(
        "Sovereign Cuirass", GearSlot.ARMOR, ItemTier.T5, GearSet.MERCHANT, false, null,
        GearStats(maxHp = 195, def = 36, yieldBonusBps = 2_800, uniqueLuckBps = 1_000),
        125_000L, 55L, 0L, 0L, "Guild Armory • Masterwork golden sanctuary armor.",
        GearSource.SHOP
    ),
    CELESTIAL_VESTMENTS(
        "Celestial Vestments", GearSlot.ARMOR, ItemTier.T6, GearSet.CELESTIAL, false, null,
        GearStats(maxHp = 260, def = 48, yieldBonusBps = 3_600, uniqueLuckBps = 1_500),
        390_000L, 100L, 0L, 0L, "Guild Armory • Apex T6 mantle woven from nebulae.",
        GearSource.SHOP
    ),

    // --- ACCESSORIES ---
    COPPER_BELL(
        "Copper Sanctuary Bell", GearSlot.ACCESSORY, ItemTier.T1, GearSet.WILDWOOD, false, null,
        GearStats(yieldBonusBps = 800, xpBonusBps = 400),
        220L, 0L, 0L, 0L, "Gentle chime that calms your Sanctuary cats."
    ),
    AMBER_PENDANT(
        "Amber Guild Pendant", GearSlot.ACCESSORY, ItemTier.T2, GearSet.MERCHANT, false, null,
        GearStats(atk = 3, yieldBonusBps = 1_200, xpBonusBps = 600),
        1_400L, 2L, 0L, 0L, "Guild Armory • Fills the T2 accessory gap for mid-game.",
        GearSource.SHOP
    ),
    SILVER_CHARM(
        "Silver Tide Charm", GearSlot.ACCESSORY, ItemTier.T3, GearSet.TIDEBORN, false, null,
        GearStats(atk = 6, critChanceBps = 500, yieldBonusBps = 1_400, xpBonusBps = 800),
        6_200L, 7L, 50L, 0L, "Talisman favoring steady trades & crit strikes."
    ),
    STAR_AMULET(
        "Starforged Amulet", GearSlot.ACCESSORY, ItemTier.T4, GearSet.ASTRAL, false, null,
        GearStats(atk = 12, critDmgBps = 2_200, yieldBonusBps = 2_200, uniqueLuckBps = 800),
        24_000L, 20L, 120L, 2L, "Resonates with rare patterns and high-tier cats."
    ),
    SUNBREAK_CHARM(
        "Sunbreak Medallion", GearSlot.ACCESSORY, ItemTier.T5, GearSet.ASTRAL, false, null,
        GearStats(atk = 18, critDmgBps = 2_800, yieldBonusBps = 3_000, uniqueLuckBps = 1_400),
        140_000L, 60L, 0L, 0L, "Guild Armory • Dawn-lit amulet pulsing with fortune.",
        GearSource.SHOP
    ),
    STARDUST_CROWN(
        "Stardust Sovereign Crown", GearSlot.ACCESSORY, ItemTier.T5, GearSet.RELIC, true, GuardianBoss.STARDUST_MOTH,
        GearStats(atk = 24, maxHp = 45, def = 10, critChanceBps = 900, critDmgBps = 3_000, yieldBonusBps = 3_500, uniqueLuckBps = 2_000, xpBonusBps = 2_000),
        115_000L, 55L, 340L, 8L, "Stardust Moth unique • Apex relic of SeedPaw."
    ),
    CELESTIAL_SIGNET(
        "Celestial Signet", GearSlot.ACCESSORY, ItemTier.T6, GearSet.CELESTIAL, false, null,
        GearStats(atk = 32, yieldBonusBps = 4_000, xpBonusBps = 2_400, uniqueLuckBps = 1_800),
        460_000L, 125L, 0L, 0L, "Guild Armory • Apex T6 ring of the Sovereign Court.",
        GearSource.SHOP
    ),

    // --- TOOLS ---
    LEATHER_SLING(
        "Leather Scout Sling", GearSlot.TOOL, ItemTier.T1, GearSet.MERCHANT, false, null,
        GearStats(atk = 2, lootBonusBps = 400, xpBonusBps = 400),
        180L, 0L, 0L, 0L, "Guild Armory • Starter T1 tool for faster trail hauls.",
        GearSource.SHOP
    ),
    CLOVER_BOOTS(
        "Clover Dash Boots", GearSlot.TOOL, ItemTier.T2, GearSet.WILDWOOD, false, null,
        GearStats(atk = 4, critChanceBps = 400, critDmgBps = 1_000, lootBonusBps = 1_000),
        920L, 1L, 8L, 0L, "Nimble boots — EVERY rank boosts real strike & crit."
    ),
    STARLIGHT_NET(
        "Starlight Trail Net", GearSlot.TOOL, ItemTier.T2, GearSet.TIDEBORN, false, null,
        GearStats(lootBonusBps = 1_800, xpBonusBps = 900, uniqueLuckBps = 300),
        1_350L, 2L, 14L, 0L, "Wide enchanted net pulling extra Forage treasures."
    ),
    GILDED_SATCHEL(
        "Gilded Harvest Satchel", GearSlot.TOOL, ItemTier.T3, GearSet.MERCHANT, false, null,
        GearStats(atk = 6, lootBonusBps = 1_800, yieldBonusBps = 1_200, xpBonusBps = 800),
        7_800L, 8L, 0L, 0L, "Guild Armory • Fills T3 tool slot with big loot gains.",
        GearSource.SHOP
    ),
    AURORA_LANTERN(
        "Aurora Trail Lantern", GearSlot.TOOL, ItemTier.T4, GearSet.TIDEBORN, false, null,
        GearStats(atk = 10, lootBonusBps = 2_600, xpBonusBps = 1_400, uniqueLuckBps = 900),
        32_000L, 22L, 0L, 0L, "Guild Armory • Sea-glow lantern revealing rare drops.",
        GearSource.SHOP
    ),
    CRAB_TIDE_LANTERN(
        "Crab Baron Tide Lantern", GearSlot.TOOL, ItemTier.T4, GearSet.RELIC, true, GuardianBoss.LANTERN_CRAB_BARON,
        GearStats(atk = 10, critDmgBps = 2_200, lootBonusBps = 2_800, xpBonusBps = 1_500, uniqueLuckBps = 1_200),
        28_000L, 22L, 130L, 5L, "Lantern Crab Baron unique • Illuminates rare drops."
    ),
    ASTRAL_COMPASS(
        "Astral Wayfinder", GearSlot.TOOL, ItemTier.T5, GearSet.ASTRAL, false, null,
        GearStats(lootBonusBps = 3_600, yieldBonusBps = 1_600, xpBonusBps = 2_200, uniqueLuckBps = 1_500, doubleHitBps = 800),
        74_000L, 35L, 220L, 4L, "Points straight toward mythics & secret troves."
    ),
    CELESTIAL_ASTROLABE(
        "Celestial Astrolabe", GearSlot.TOOL, ItemTier.T6, GearSet.CELESTIAL, false, null,
        GearStats(atk = 18, lootBonusBps = 4_800, yieldBonusBps = 2_500, xpBonusBps = 2_600, uniqueLuckBps = 1_800, doubleHitBps = 1_200),
        410_000L, 115L, 0L, 0L, "Guild Armory • Apex T6 instrument guiding every treasure.",
        GearSource.SHOP
    );

    val isShopItem: Boolean get() = source == GearSource.SHOP

    companion object {
        const val MAX_TEMPER = 8

        fun uniqueForBoss(boss: GuardianBoss): GearTemplate =
            entries.first { it.uniqueSource == boss }

        fun shopItems(): List<GearTemplate> =
            entries.filter { it.source == GearSource.SHOP }.sortedBy { it.tier.tierNum }

        fun forgeBlueprints(): List<GearTemplate> =
            entries.filter { it.source != GearSource.SHOP }.sortedWith(compareBy<GearTemplate> { it.tier.tierNum }.thenBy { it.isUnique })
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
                GearSet.MERCHANT -> {
                    if (count >= 4) {
                        stats += GearStats(critChanceBps = 1_000, lootBonusBps = 2_200, yieldBonusBps = 2_800)
                        activeBonuses.add(set to "4pc: ${set.bonus4Desc}")
                    } else if (count >= 2) {
                        stats += GearStats(lootBonusBps = 1_200, yieldBonusBps = 1_400)
                        activeBonuses.add(set to "2pc: ${set.bonus2Desc}")
                    }
                }
                GearSet.CELESTIAL -> {
                    if (count >= 4) {
                        stats = GearStats(
                            atk = (stats.atk * 135) / 100,
                            maxHp = (stats.maxHp * 135) / 100,
                            def = (stats.def * 135) / 100,
                            critChanceBps = stats.critChanceBps + 1_200,
                            critDmgBps = stats.critDmgBps + 3_500,
                            lootBonusBps = stats.lootBonusBps + 3_000,
                            yieldBonusBps = stats.yieldBonusBps + 4_000,
                            xpBonusBps = stats.xpBonusBps + 2_500,
                            uniqueLuckBps = stats.uniqueLuckBps + 1_800,
                            doubleHitBps = stats.doubleHitBps + 1_500,
                            armorBreakBps = stats.armorBreakBps + 2_000
                        )
                        activeBonuses.add(set to "4pc: ${set.bonus4Desc}")
                    } else if (count >= 2) {
                        stats = GearStats(
                            atk = (stats.atk * 118) / 100,
                            maxHp = (stats.maxHp * 118) / 100,
                            def = (stats.def * 118) / 100,
                            critChanceBps = stats.critChanceBps + 500,
                            critDmgBps = stats.critDmgBps + 1_500,
                            lootBonusBps = stats.lootBonusBps + 1_500,
                            yieldBonusBps = stats.yieldBonusBps + 2_000,
                            xpBonusBps = stats.xpBonusBps + 1_000,
                            uniqueLuckBps = stats.uniqueLuckBps + 900,
                            doubleHitBps = stats.doubleHitBps + 600,
                            armorBreakBps = stats.armorBreakBps + 1_000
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
