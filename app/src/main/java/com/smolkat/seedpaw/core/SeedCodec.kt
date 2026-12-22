package com.smolkat.seedpaw.core

/**
 * Canonical cat seed format: CAT-V1-<16_CHAR_HEX_SEED>-<4_CHAR_CRC16>
 * Uses CRC-16/CCITT-FALSE (poly 0x1021, init 0xFFFF) over the ASCII payload "CAT-V1-<16_HEX>".
 */
object SeedCodec {
    const val PREFIX = "CAT-V1-"
    private const val HEX_CHARS = "0123456789ABCDEF"

    /** Computes CRC-16/CCITT-FALSE strictly with integer operations. */
    fun crc16(payload: String): Int {
        var crc = 0xFFFF
        for (i in payload.indices) {
            val b = payload[i].code and 0xFF
            crc = crc xor (b shl 8)
            for (bit in 0 until 8) {
                crc = if ((crc and 0x8000) != 0) {
                    ((crc shl 1) xor 0x1021) and 0xFFFF
                } else {
                    (crc shl 1) and 0xFFFF
                }
            }
        }
        return crc and 0xFFFF
    }

    /** Formats a raw 64-bit seed into canonical uppercase CAT-V1-XXXXXXXXXXXXXXXX-YYYY form. */
    fun format(seed: Long): String {
        val hexSeed = toFixedHex(seed, 16)
        val payload = PREFIX + hexSeed
        val checksum = toFixedHex(crc16(payload).toLong(), 4)
        return "$payload-$checksum"
    }

    /**
     * Validates canonical seed syntax and CRC-16 checksum.
     * Accepts lowercase or surrounding whitespace, normalizing before verification.
     */
    fun parse(raw: String): Result<Long> {
        val normalized = raw.trim().uppercase()
        if (!normalized.startsWith(PREFIX)) {
            return Result.failure(IllegalArgumentException("Seed must start with CAT-V1-"))
        }
        // CAT-V1- (7) + 16 hex + - (1) + 4 hex = 28 chars
        if (normalized.length != 28 || normalized[23] != '-') {
            return Result.failure(IllegalArgumentException("Expected CAT-V1-<16 HEX>-<4 CRC16>"))
        }
        val hexSeed = normalized.substring(7, 23)
        val hexCrc = normalized.substring(24, 28)
        if (!isHex(hexSeed) || !isHex(hexCrc)) {
            return Result.failure(IllegalArgumentException("Seed contains non-hexadecimal characters"))
        }
        val payload = PREFIX + hexSeed
        val expectedCrc = crc16(payload)
        val actualCrc = hexToLong(hexCrc).toInt()
        if (expectedCrc != actualCrc) {
            return Result.failure(
                IllegalArgumentException(
                    "CRC-16 mismatch (expected ${toFixedHex(expectedCrc.toLong(), 4)}, got $hexCrc)"
                )
            )
        }
        return Result.success(hexToLong(hexSeed))
    }

    fun isValid(raw: String): Boolean = parse(raw).isSuccess

    fun toFixedHex(value: Long, width: Int): String {
        val chars = CharArray(width)
        var v = value
        for (i in width - 1 downTo 0) {
            chars[i] = HEX_CHARS[(v and 0xFL).toInt()]
            v = v ushr 4
        }
        return String(chars)
    }

    private fun isHex(s: String): Boolean {
        for (i in s.indices) {
            val c = s[i]
            val ok = (c in '0'..'9') || (c in 'A'..'F')
            if (!ok) return false
        }
        return true
    }

    private fun hexToLong(hex: String): Long {
        var result = 0L
        for (i in hex.indices) {
            val c = hex[i]
            val digit = if (c in '0'..'9') c - '0' else (c - 'A') + 10
            result = (result shl 4) or (digit.toLong() and 0xFL)
        }
        return result
    }
}
