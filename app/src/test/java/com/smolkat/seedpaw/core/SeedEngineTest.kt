package com.smolkat.seedpaw.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SeedEngineTest {

    @Test
    fun splitMix64IsStrictlyDeterministic() {
        val a = SplitMix64(0x1234_5678_9ABC_DEF0L)
        val b = SplitMix64(0x1234_5678_9ABC_DEF0L)
        for (i in 0 until 50) {
            assertEquals(a.nextLong(), b.nextLong())
        }
    }

    @Test
    fun splitMix64BoundsAreRespected() {
        val rng = SplitMix64(42L)
        for (i in 0 until 1000) {
            val v = rng.nextInt(7)
            assertTrue(v in 0 until 7)
            val r = rng.nextIntRange(10, 20)
            assertTrue(r in 10..20)
            val bps = rng.nextBps()
            assertTrue(bps in 0..9999)
        }
    }

    @Test
    fun seedCodecRoundTripAndCrcValidation() {
        val seed = 0x7F3A_91C0_44E2_B719L
        val canonical = SeedCodec.format(seed)
        assertTrue(canonical.startsWith("CAT-V1-"))
        assertEquals(28, canonical.length)
        assertEquals(seed, SeedCodec.parse(canonical).getOrThrow())
        assertEquals(seed, SeedCodec.parse("  ${canonical.lowercase()}  ").getOrThrow())

        // Flip a single hex character -> must fail CRC-16 check
        val chars = canonical.toCharArray()
        chars[10] = if (chars[10] == '0') '1' else '0'
        val corrupted = String(chars)
        assertFalse(SeedCodec.isValid(corrupted))
    }

    @Test
    fun seedCodecRejectsMalformedStrings() {
        assertFalse(SeedCodec.isValid("DOG-V1-0000000000000000-0000"))
        assertFalse(SeedCodec.isValid("CAT-V1-SHORT-0000"))
        assertFalse(SeedCodec.isValid("CAT-V1-ZZZZZZZZZZZZZZZZ-0000"))
    }

    @Test
    fun catGeneratorProducesIdenticalTraitsForSameSeed() {
        val seed = 0x1A2B_3C4D_5E6F_7788L
        val t1 = CatGenerator.fromRawSeed(seed)
        val t2 = CatGenerator.fromCanonicalSeed(t1.canonicalSeed).getOrThrow()
        assertEquals(t1, t2)
    }

    @Test
    fun rarityWeightsSumToExact10000Bps() {
        val total = Rarity.entries.sumOf { it.weightBps }
        assertEquals(10_000, total)
        assertEquals(Rarity.COMMON, CatGenerator.rarityFromRoll(0))
        assertEquals(Rarity.COMMON, CatGenerator.rarityFromRoll(5499))
        assertEquals(Rarity.UNCOMMON, CatGenerator.rarityFromRoll(5500))
        assertEquals(Rarity.PRISMATIC, CatGenerator.rarityFromRoll(9999))
    }

    @Test
    fun pityFloorsAndSelfContainedSeedsWork() {
        assertEquals(null, CatGenerator.requiredPityMinRarity(24, 99))
        assertEquals(Rarity.EPIC, CatGenerator.requiredPityMinRarity(25, 25))
        assertEquals(Rarity.MYTHIC, CatGenerator.requiredPityMinRarity(100, 100))

        val epic = CatGenerator.findSeedMeetingRarity(999L, Rarity.EPIC)
        assertTrue(epic.rarity.ordinal >= Rarity.EPIC.ordinal)
        assertEquals(epic, CatGenerator.fromCanonicalSeed(epic.canonicalSeed).getOrThrow())

        val mythic = CatGenerator.findSeedMeetingRarity(2026L, Rarity.MYTHIC)
        assertTrue(mythic.rarity.ordinal >= Rarity.MYTHIC.ordinal)
        assertEquals(mythic, CatGenerator.fromCanonicalSeed(mythic.canonicalSeed).getOrThrow())
    }

    @Test
    fun differentSeedsProduceDifferentCats() {
        val a = CatGenerator.fromRawSeed(101L)
        val b = CatGenerator.fromRawSeed(202L)
        assertNotEquals(a.canonicalSeed, b.canonicalSeed)
    }
}
