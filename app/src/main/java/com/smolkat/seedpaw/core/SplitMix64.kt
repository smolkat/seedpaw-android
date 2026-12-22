package com.smolkat.seedpaw.core

/**
 * Portable, integer-only SplitMix64 deterministic PRNG.
 * Produces identical sequences across all JVM versions, CPUs, and architectures.
 * Never uses java.util.Random, kotlin.random.Random, wall-clock time, or hash ordering.
 */
class SplitMix64(initialSeed: Long) {
    private var state: Long = initialSeed

    fun nextLong(): Long {
        state += GOLDEN_GAMMA
        var z = state
        z = (z xor (z ushr 30)) * MIX_MUL_1
        z = (z xor (z ushr 27)) * MIX_MUL_2
        return z xor (z ushr 31)
    }

    /** Returns an unbiased integer in [0, bound). */
    fun nextInt(bound: Int): Int {
        require(bound > 0) { "bound must be > 0" }
        val b = bound.toLong()
        val threshold = java.lang.Long.remainderUnsigned(0L - b, b)
        while (true) {
            val r = nextLong()
            val ur = java.lang.Long.remainderUnsigned(r, b)
            // Rejection sampling only needed when r falls in the top incomplete bucket.
            val check = java.lang.Long.compareUnsigned(r - ur, 0L - b)
            if (check <= 0 || threshold == 0L) {
                return ur.toInt()
            }
        }
    }

    /** Returns an integer in [minInclusive, maxInclusive]. */
    fun nextIntRange(minInclusive: Int, maxInclusive: Int): Int {
        require(maxInclusive >= minInclusive) { "maxInclusive < minInclusive" }
        if (maxInclusive == minInclusive) return minInclusive
        return minInclusive + nextInt(maxInclusive - minInclusive + 1)
    }

    /** Returns a Long in [0, bound) without floating-point math. */
    fun nextLongBound(bound: Long): Long {
        require(bound > 0L) { "bound must be > 0" }
        while (true) {
            val r = nextLong()
            val ur = java.lang.Long.remainderUnsigned(r, bound)
            if (java.lang.Long.compareUnsigned(r - ur, 0L - bound) <= 0) {
                return ur
            }
        }
    }

    /** Returns a Long in [minInclusive, maxInclusive]. */
    fun nextLongRange(minInclusive: Long, maxInclusive: Long): Long {
        require(maxInclusive >= minInclusive) { "maxInclusive < minInclusive" }
        if (maxInclusive == minInclusive) return minInclusive
        return minInclusive + nextLongBound(maxInclusive - minInclusive + 1L)
    }

    /** Returns a value in [0, 9999] representing basis points (0.00% .. 99.99%). */
    fun nextBps(): Int = nextInt(10_000)

    /** Returns a deterministic Boolean with probability pBps / 10000. */
    fun nextChanceBps(pBps: Int): Boolean {
        if (pBps <= 0) return false
        if (pBps >= 10_000) return true
        return nextBps() < pBps
    }

    companion object {
        // Unsigned constants represented in two's complement signed Long.
        private const val GOLDEN_GAMMA: Long = -7046029254386353131L // 0x9E3779B97F4A7C15
        private const val MIX_MUL_1: Long = -4658895280553007687L    // 0xBF58476D1CE4E5B9
        private const val MIX_MUL_2: Long = -7723592293110705685L    // 0x94D049BB133111EB

        /** Pure integer mixing hash for deriving independent sub-streams without mutating callers. */
        fun mix64(value: Long): Long {
            var z = value
            z = (z xor (z ushr 30)) * MIX_MUL_1
            z = (z xor (z ushr 27)) * MIX_MUL_2
            return z xor (z ushr 31)
        }
    }
}
