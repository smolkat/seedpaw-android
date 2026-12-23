package com.smolkat.seedpaw.core

/**
 * Bulletproof deterministic seed-to-trait pipeline.
 * Pure Kotlin + integer math only (except HSL->RGB helper using bounded float math
 * strictly for visual ARGB tinting, never for economy or trait decisions).
 */
object CatGenerator {
    const val EPIC_PITY_THRESHOLD = 25
    const val MYTHIC_PITY_THRESHOLD = 100

    private val NAME_PREFIXES = arrayOf(
        "Mochi", "Biscuit", "Luna", "Clover", "Pebble", "Miso",
        "Nori", "Cinder", "Maple", "Yuzu", "Pip", "Opal",
        "Taro", "Nimbus", "Saffron", "Bramble", "Velvet", "Pixel",
        "Comet", "Koko", "Sora", "Chai", "Fable", "Wren"
    )

    private val NAME_SUFFIXES = arrayOf(
        "Paw", "Whisker", "Purr", "Cloud", "Bean", "Tail",
        "Tuft", "Spark", "Mittens", "Leaf", "Drift", "Bloom",
        "Star", "Berry", "Mint", "Glow"
    )

    private val traitsCache: MutableMap<Long, CatTraits> = java.util.Collections.synchronizedMap(
        object : java.util.LinkedHashMap<Long, CatTraits>(256, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, CatTraits>): Boolean = size > 512
        }
    )

    /** Maps a 64-bit raw seed strictly deterministically into CatTraits. */
    fun fromRawSeed(rawSeed: Long): CatTraits {
        traitsCache[rawSeed]?.let { return it }
        val rng = SplitMix64(rawSeed)

        val rarityRollBps = rng.nextBps()
        val rarity = rarityFromRoll(rarityRollBps)

        val earShape = EarShape.entries[rng.nextInt(EarShape.entries.size)]
        val tailType = TailType.entries[rng.nextInt(TailType.entries.size)]
        val bodyBuild = BodyBuild.entries[rng.nextInt(BodyBuild.entries.size)]
        val eyeStyle = EyeStyle.entries[rng.nextInt(EyeStyle.entries.size)]

        // Pattern weighting slightly favors richer patterns on higher rarities, purely from seed bits.
        val patternRoll = rng.nextBps()
        val pattern = when {
            rarity == Rarity.PRISMATIC && patternRoll < 4800 -> CoatPattern.COSMIC
            rarity == Rarity.MYTHIC && patternRoll < 2600 -> CoatPattern.COSMIC
            patternRoll < 2600 -> CoatPattern.SOLID
            patternRoll < 4900 -> CoatPattern.TABBY
            patternRoll < 6700 -> CoatPattern.CALICO
            patternRoll < 8100 -> CoatPattern.TUXEDO
            patternRoll < 9300 -> CoatPattern.SIAMESE
            else -> CoatPattern.COSMIC
        }

        val palette = derivePalette(rng, rarity)

        val yieldRange = (rarity.baseYieldMax - rarity.baseYieldMin).coerceAtLeast(1L)
        val rawYield = rarity.baseYieldMin + rng.nextLongBound(yieldRange + 1L)
        val patternBonus = (rawYield * pattern.yieldBonusBps.toLong()) / 10_000L
        val baseYield = (rawYield + patternBonus).coerceAtLeast(1L)

        val perk = PassivePerk.entries[rng.nextInt(PassivePerk.entries.size)]

        val prefix = NAME_PREFIXES[rng.nextInt(NAME_PREFIXES.size)]
        val suffix = NAME_SUFFIXES[rng.nextInt(NAME_SUFFIXES.size)]
        val canonical = SeedCodec.format(rawSeed)

        val built = CatTraits(
            rawSeed = rawSeed,
            canonicalSeed = canonical,
            rarity = rarity,
            rarityRollBps = rarityRollBps,
            earShape = earShape,
            tailType = tailType,
            bodyBuild = bodyBuild,
            eyeStyle = eyeStyle,
            pattern = pattern,
            palette = palette,
            baseYieldPerMin = baseYield,
            perk = perk,
            displayName = "$prefix $suffix",
            catdexKey = "${rarity.name}:${pattern.name}"
        )
        traitsCache[rawSeed] = built
        return built
    }

    /** Parses and generates traits from a canonical seed string with CRC-16 check. */
    fun fromCanonicalSeed(canonicalSeed: String): Result<CatTraits> =
        SeedCodec.parse(canonicalSeed).map { fromRawSeed(it) }

    /** Deterministically maps a basis-point roll [0, 9999] to a Rarity tier. */
    fun rarityFromRoll(rollBps: Int): Rarity {
        val r = rollBps.coerceIn(0, 9999)
        var acc = 0
        for (tier in Rarity.entries) {
            acc += tier.weightBps
            if (r < acc) return tier
        }
        return Rarity.COMMON
    }

    /**
     * Generates a self-contained deterministic seed meeting optional minimum rarity
     * (used for pity counters, fusion outputs, and starter cats).
     * The resulting seed always validates on its own via fromRawSeed(seed).
     */
    fun findSeedMeetingRarity(
        baseEntropy: Long,
        minRarity: Rarity,
        maxRarity: Rarity = Rarity.PRISMATIC
    ): CatTraits {
        var cursor = SplitMix64(baseEntropy)
        // Bounded search; even Prismatic (0.3%) hits quickly, and deterministic fallback covers worst case.
        for (attempt in 0 until 40_000) {
            val candidateSeed = cursor.nextLong()
            val roll = SplitMix64(candidateSeed).nextBps()
            val rarity = rarityFromRoll(roll)
            if (rarity.ordinal in minRarity.ordinal..maxRarity.ordinal) {
                return fromRawSeed(candidateSeed)
            }
        }
        // Fallback: keep scanning strictly forward from a secondary stream until matching.
        cursor = SplitMix64(SplitMix64.mix64(baseEntropy xor 0x5A5A5A5A5A5A5A5AL))
        while (true) {
            val candidateSeed = cursor.nextLong()
            val rarity = rarityFromRoll(SplitMix64(candidateSeed).nextBps())
            if (rarity.ordinal in minRarity.ordinal..maxRarity.ordinal) {
                return fromRawSeed(candidateSeed)
            }
        }
    }

    /**
     * Determines the minimum rarity enforced by the transparent pity system
     * before executing the next scout (1-indexed after increment).
     */
    fun requiredPityMinRarity(nextEpicCounter: Int, nextMythicCounter: Int): Rarity? = when {
        nextMythicCounter >= MYTHIC_PITY_THRESHOLD -> Rarity.MYTHIC
        nextEpicCounter >= EPIC_PITY_THRESHOLD -> Rarity.EPIC
        else -> null
    }

    private fun derivePalette(rng: SplitMix64, rarity: Rarity): CatPalette {
        // Warm cozy pastel hues for standard tiers, astral/iridescent spectrum for high tiers.
        val primaryHue = rng.nextInt(360)
        val primarySat = when (rarity) {
            Rarity.COMMON -> rng.nextIntRange(18, 38)
            Rarity.UNCOMMON -> rng.nextIntRange(26, 48)
            Rarity.RARE -> rng.nextIntRange(34, 58)
            Rarity.EPIC -> rng.nextIntRange(46, 72)
            Rarity.MYTHIC -> rng.nextIntRange(56, 80)
            Rarity.PRISMATIC -> rng.nextIntRange(68, 92)
        }
        val primaryLight = rng.nextIntRange(54, 78)

        val secondaryHue = (primaryHue + rng.nextIntRange(24, 58)) % 360
        val secondarySat = (primarySat - 8).coerceIn(14, 85)
        val secondaryLight = (primaryLight - rng.nextIntRange(14, 24)).coerceIn(22, 62)

        val accentHue = (primaryHue + 180 + rng.nextIntRange(-28, 28) + 360) % 360
        val eyeHue = (primaryHue + rng.nextIntRange(95, 220)) % 360

        val primary = hslToArgb(primaryHue, primarySat, primaryLight)
        val secondary = hslToArgb(secondaryHue, secondarySat, secondaryLight)
        val accent = hslToArgb(accentHue, 68, 72)
        val eye = hslToArgb(eyeHue, 74, if (rarity == Rarity.PRISMATIC) 68 else 48)
        val nose = hslToArgb(350, 62, 72)
        val aura = when (rarity) {
            Rarity.PRISMATIC -> hslToArgb((primaryHue + 60) % 360, 88, 74)
            Rarity.MYTHIC -> 0xFFFB923C.toInt()
            Rarity.EPIC -> 0xFFC084FC.toInt()
            else -> rarity.colorArgb
        }
        return CatPalette(primary, secondary, accent, eye, nose, aura, primaryHue)
    }

    /** Integer-keyed HSL [0..360, 0..100, 0..100] -> opaque ARGB color. */
    fun hslToArgb(hueDeg: Int, satPct: Int, lightPct: Int): Int {
        val h = ((hueDeg % 360) + 360) % 360
        val s = satPct.coerceIn(0, 100) / 100.0
        val l = lightPct.coerceIn(0, 100) / 100.0
        val c = (1.0 - kotlin.math.abs(2.0 * l - 1.0)) * s
        val x = c * (1.0 - kotlin.math.abs(((h / 60.0) % 2.0) - 1.0))
        val m = l - c / 2.0
        val (r1, g1, b1) = when (h / 60) {
            0 -> Triple(c, x, 0.0)
            1 -> Triple(x, c, 0.0)
            2 -> Triple(0.0, c, x)
            3 -> Triple(0.0, x, c)
            4 -> Triple(x, 0.0, c)
            else -> Triple(c, 0.0, x)
        }
        val r = ((r1 + m) * 255.0 + 0.5).toInt().coerceIn(0, 255)
        val g = ((g1 + m) * 255.0 + 0.5).toInt().coerceIn(0, 255)
        val b = ((b1 + m) * 255.0 + 0.5).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }
}
