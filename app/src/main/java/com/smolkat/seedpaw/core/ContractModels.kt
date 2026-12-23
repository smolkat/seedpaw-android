package com.smolkat.seedpaw.core

enum class ContractKind(val label: String, val accentArgb: Int) {
    FORAGE_RUN("Trail Run", 0xFF34D399.toInt()),
    BOSS_KILL("Guardian Hunt", 0xFFF472B6.toInt()),
    SCOUT_CAT("Scout", 0xFF38BDF8.toInt()),
    FUSE_CAT("Harmony Fusion", 0xFFC084FC.toInt()),
    CRAFT_OR_TEMPER("Armory Craft", 0xFFFBBF24.toInt()),
    MARKET_TRADE("Bazaar Trade", 0xFFD97706.toInt()),
    PET_CARE("Sanctuary Care", 0xFFFB7185.toInt())
}

data class GuildContract(
    val slot: Int,
    val kind: ContractKind,
    val title: String,
    val target: Int,
    val progress: Int,
    val rewardCoins: Long,
    val rewardShards: Long,
    val rewardDust: Long,
    val rewardTrophies: Long,
    val rewardXp: Long,
    val skill: SkillType,
    val tier: Int,
    val claimed: Boolean = false
) {
    val isReady: Boolean get() = !claimed && progress >= target

    fun rewardSummary(): String {
        val parts = mutableListOf("+${GameMath.formatCompact(rewardCoins)}c")
        if (rewardShards > 0L) parts.add("+${rewardShards}s")
        if (rewardDust > 0L) parts.add("+${rewardDust} Dust")
        if (rewardTrophies > 0L) parts.add("+${rewardTrophies} Trophy")
        parts.add("+${rewardXp} ${skill.displayName.take(5)} XP")
        return parts.joinToString(" • ")
    }
}

object ContractGenerator {
    fun generate(slot: Int, tier: Int, entropy: Long): GuildContract {
        val safeTier = tier.coerceIn(1, 20)
        val rng = SplitMix64(SplitMix64.mix64(entropy xor (slot * 977L) xor (safeTier * 131_071L)))
        val pool = when (slot) {
            0 -> listOf(ContractKind.FORAGE_RUN, ContractKind.BOSS_KILL)
            1 -> listOf(ContractKind.CRAFT_OR_TEMPER, ContractKind.FUSE_CAT, ContractKind.SCOUT_CAT)
            else -> listOf(ContractKind.MARKET_TRADE, ContractKind.PET_CARE, ContractKind.BOSS_KILL)
        }
        val kind = pool[rng.nextInt(pool.size)]
        val scale = 1L + (safeTier - 1L) * 2L / 3L
        val coinMult = (100L + (safeTier - 1L) * 55L)
        val target: Int
        val title: String
        val skill: SkillType
        var trophies = 0L
        var dust = 0L
        var shards = 0L
        val baseCoins: Long

        when (kind) {
            ContractKind.FORAGE_RUN -> {
                target = if (safeTier <= 2) 1 else minOf(4, 1 + safeTier / 3)
                title = "Complete $target Wild Forage ${if (target == 1) "run" else "runs"}"
                skill = SkillType.FORAGING
                baseCoins = 180L * target
                dust = 8L * scale
                shards = if (safeTier >= 2) 1L else 0L
            }
            ContractKind.BOSS_KILL -> {
                target = if (safeTier <= 2) 1 else minOf(3, 1 + safeTier / 4)
                title = "Defeat $target Guardian ${if (target == 1) "Boss" else "Bosses"}"
                skill = SkillType.FORAGING
                baseCoins = 260L * target
                trophies = if (safeTier >= 2) 2L else 1L
                dust = 10L * scale
                shards = 1L
            }
            ContractKind.SCOUT_CAT -> {
                target = minOf(3, 1 + safeTier / 5)
                title = "Scout $target new ${if (target == 1) "companion" else "companions"}"
                skill = SkillType.ALCHEMY
                baseCoins = 240L * target
                dust = 8L * scale
                shards = 1L
            }
            ContractKind.FUSE_CAT -> {
                target = 1
                title = "Perform 1 Harmony Altar Fusion"
                skill = SkillType.ALCHEMY
                baseCoins = 320L
                dust = 14L * scale
                shards = 2L
            }
            ContractKind.CRAFT_OR_TEMPER -> {
                target = 1
                title = "Craft or Temper 1 Gear piece"
                skill = SkillType.FORAGING
                baseCoins = 280L
                dust = 16L * scale
                trophies = 1L
            }
            ContractKind.MARKET_TRADE -> {
                target = minOf(3, 1 + safeTier / 4)
                title = "Complete $target Bazaar ${if (target == 1) "trade" else "trades"}"
                skill = SkillType.MERCHANTING
                baseCoins = 260L * target
                shards = 1L + if (safeTier >= 4) 1L else 0L
            }
            ContractKind.PET_CARE -> {
                target = minOf(6, 2 + safeTier / 2)
                title = "Pet cats $target times in Sanctuary"
                skill = SkillType.CARETAKING
                baseCoins = 160L
                dust = 6L * scale
            }
        }

        val rewardCoins = (baseCoins * coinMult) / 100L
        val rewardXp = 45L * safeTier.toLong() + 25L
        return GuildContract(
            slot = slot,
            kind = kind,
            title = title,
            target = target,
            progress = 0,
            rewardCoins = rewardCoins,
            rewardShards = shards,
            rewardDust = dust,
            rewardTrophies = trophies,
            rewardXp = rewardXp,
            skill = skill,
            tier = safeTier,
            claimed = false
        )
    }
}
