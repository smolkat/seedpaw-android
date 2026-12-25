package com.smolkat.seedpaw.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.os.SystemClock
import com.smolkat.seedpaw.core.BatchScoutOutcome
import com.smolkat.seedpaw.core.BossArenaResult
import com.smolkat.seedpaw.core.BossCombatMath
import com.smolkat.seedpaw.core.BossDifficulty
import com.smolkat.seedpaw.core.BossLogRecord
import com.smolkat.seedpaw.core.BotArchetype
import com.smolkat.seedpaw.core.CatEntity
import com.smolkat.seedpaw.core.CatGenerator
import com.smolkat.seedpaw.core.CatListing
import com.smolkat.seedpaw.core.CatOrigin
import com.smolkat.seedpaw.core.CoatPattern
import com.smolkat.seedpaw.core.CommodityOrder
import com.smolkat.seedpaw.core.CommodityType
import com.smolkat.seedpaw.core.ContractGenerator
import com.smolkat.seedpaw.core.ContractKind
import com.smolkat.seedpaw.core.FaucetSinkMetrics
import com.smolkat.seedpaw.core.FoodTier
import com.smolkat.seedpaw.core.GameMath
import com.smolkat.seedpaw.core.GamePhasePreset
import com.smolkat.seedpaw.core.GameSnapshot
import com.smolkat.seedpaw.core.GearMath
import com.smolkat.seedpaw.core.GearSlot
import com.smolkat.seedpaw.core.GearTemplate
import com.smolkat.seedpaw.core.GuildContract
import com.smolkat.seedpaw.core.LedgerAudit
import com.smolkat.seedpaw.core.LedgerEntry
import com.smolkat.seedpaw.core.LedgerTxType
import com.smolkat.seedpaw.core.ForageBiome
import com.smolkat.seedpaw.core.ForageExpeditionResult
import com.smolkat.seedpaw.core.ForageGear
import com.smolkat.seedpaw.core.GuardianBoss
import com.smolkat.seedpaw.core.MarketEngine
import com.smolkat.seedpaw.core.MarketFillResult
import com.smolkat.seedpaw.core.MarketTickSummary
import com.smolkat.seedpaw.core.Milestone
import com.smolkat.seedpaw.core.MintedCatOutcome
import com.smolkat.seedpaw.core.OfflineReport
import com.smolkat.seedpaw.core.OrderSide
import com.smolkat.seedpaw.core.OrderStatus
import com.smolkat.seedpaw.core.OwnedGearItem
import com.smolkat.seedpaw.core.PassivePerk
import com.smolkat.seedpaw.core.PricePoint
import com.smolkat.seedpaw.core.Rarity
import com.smolkat.seedpaw.core.SanctuaryChapter
import com.smolkat.seedpaw.core.ScoutTier
import com.smolkat.seedpaw.core.SeedCodec
import com.smolkat.seedpaw.core.ShopElixir
import com.smolkat.seedpaw.core.SkillMath
import com.smolkat.seedpaw.core.SkillType
import com.smolkat.seedpaw.core.SplitMix64
import com.smolkat.seedpaw.core.StarterQuest
import com.smolkat.seedpaw.core.ThemeMode
import com.smolkat.seedpaw.core.ToyItem
import com.smolkat.seedpaw.core.TradeEvent
import com.smolkat.seedpaw.core.TraitBounty

/**
 * Atomic SQLite persistence engine (zero Room bloat, full ACID transactions).
 * Enforces strictly Long currency math and an append-only ledger_entries audit table
 * so wallet balances can be mathematically verified at any time.
 */
class SeedPawDatabase(context: Context) :
    SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE wallet_state (
                id INTEGER PRIMARY KEY CHECK (id = 1),
                coins INTEGER NOT NULL,
                shards INTEGER NOT NULL,
                epic_pity INTEGER NOT NULL,
                mythic_pity INTEGER NOT NULL,
                market_tick INTEGER NOT NULL,
                entropy_cursor INTEGER NOT NULL,
                active_food TEXT,
                food_remaining_min INTEGER NOT NULL,
                last_wall_ms INTEGER NOT NULL,
                last_elapsed_ms INTEGER NOT NULL,
                theme_mode TEXT NOT NULL,
                total_fusions INTEGER NOT NULL,
                total_cats_burned INTEGER NOT NULL,
                extra_habitat_slots INTEGER NOT NULL DEFAULT 0,
                last_scouted_cat_id INTEGER,
                purr_energy INTEGER NOT NULL DEFAULT 5,
                party_remaining_min INTEGER NOT NULL DEFAULT 0,
                total_trades INTEGER NOT NULL DEFAULT 0,
                forage_stamina INTEGER NOT NULL DEFAULT 5,
                tutorial_stage INTEGER NOT NULL DEFAULT 0,
                selected_biome TEXT NOT NULL DEFAULT 'SUNLIT_MEADOW',
                sound_muted INTEGER NOT NULL DEFAULT 0,
                total_scouts INTEGER NOT NULL DEFAULT 0,
                bosses_calmed INTEGER NOT NULL DEFAULT 0,
                essence_dust INTEGER NOT NULL DEFAULT 0,
                boss_trophies INTEGER NOT NULL DEFAULT 0,
                ascension_stars INTEGER NOT NULL DEFAULT 0,
                selected_boss_diff TEXT NOT NULL DEFAULT 'NORMAL',
                whetstone_charges INTEGER NOT NULL DEFAULT 0,
                incense_charges INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE gear_inventory (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                template TEXT NOT NULL,
                temper_level INTEGER NOT NULL DEFAULT 0,
                is_equipped INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE boss_logs (
                boss TEXT PRIMARY KEY,
                kills_normal INTEGER NOT NULL DEFAULT 0,
                kills_fierce INTEGER NOT NULL DEFAULT 0,
                kills_ascended INTEGER NOT NULL DEFAULT 0,
                kills_mythic INTEGER NOT NULL DEFAULT 0,
                kills_sovereign INTEGER NOT NULL DEFAULT 0,
                best_time_ms INTEGER NOT NULL DEFAULT 0,
                dry_streak INTEGER NOT NULL DEFAULT 0,
                unique_unlocked INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE guild_contracts (
                slot INTEGER PRIMARY KEY,
                kind TEXT NOT NULL,
                title TEXT NOT NULL,
                target INTEGER NOT NULL,
                progress INTEGER NOT NULL DEFAULT 0,
                reward_coins INTEGER NOT NULL,
                reward_shards INTEGER NOT NULL DEFAULT 0,
                reward_dust INTEGER NOT NULL DEFAULT 0,
                reward_trophies INTEGER NOT NULL DEFAULT 0,
                reward_xp INTEGER NOT NULL,
                skill TEXT NOT NULL,
                tier INTEGER NOT NULL,
                claimed INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE skill_xp (
                skill TEXT PRIMARY KEY,
                xp INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE commodities (
                code TEXT PRIMARY KEY,
                qty INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE cats (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                canonical_seed TEXT NOT NULL,
                raw_seed INTEGER NOT NULL,
                nickname TEXT NOT NULL,
                acquired_ms INTEGER NOT NULL,
                origin TEXT NOT NULL,
                is_listed INTEGER NOT NULL DEFAULT 0,
                in_habitat INTEGER NOT NULL DEFAULT 1,
                is_sandbox INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE starter_quests (
                code TEXT PRIMARY KEY,
                completed INTEGER NOT NULL,
                claimed INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE claimed_milestones (
                code TEXT PRIMARY KEY,
                claimed_ms INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE claimed_chapters (
                code TEXT PRIMARY KEY,
                claimed_ms INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE forage_gear (
                code TEXT PRIMARY KEY,
                rank INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE owned_toys (
                code TEXT PRIMARY KEY,
                purchased_ms INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE catdex_stamps (
                catdex_key TEXT PRIMARY KEY,
                first_seed TEXT NOT NULL,
                unlocked_ms INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE ledger_entries (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                timestamp_ms INTEGER NOT NULL,
                tx_type TEXT NOT NULL,
                delta_coins INTEGER NOT NULL,
                delta_shards INTEGER NOT NULL,
                reference_id TEXT NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE commodity_orders (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                commodity TEXT NOT NULL,
                side TEXT NOT NULL,
                price_coins INTEGER NOT NULL,
                quantity INTEGER NOT NULL,
                remaining INTEGER NOT NULL,
                owner_name TEXT NOT NULL,
                is_player INTEGER NOT NULL,
                archetype TEXT,
                status TEXT NOT NULL,
                created_tick INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE cat_listings (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                cat_entity_id INTEGER,
                canonical_seed TEXT NOT NULL,
                raw_seed INTEGER NOT NULL,
                price_coins INTEGER NOT NULL,
                seller_name TEXT NOT NULL,
                is_player INTEGER NOT NULL,
                archetype TEXT,
                created_tick INTEGER NOT NULL,
                expires_tick INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE trait_bounties (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                buyer_name TEXT NOT NULL,
                is_player INTEGER NOT NULL,
                archetype TEXT,
                min_rarity TEXT NOT NULL,
                required_pattern TEXT,
                min_yield INTEGER NOT NULL,
                offer_coins INTEGER NOT NULL,
                created_tick INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE price_history (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                tick INTEGER NOT NULL,
                commodity TEXT NOT NULL,
                price_coins INTEGER NOT NULL,
                volume INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE trade_events (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                tick INTEGER NOT NULL,
                summary TEXT NOT NULL,
                coins_amount INTEGER NOT NULL,
                archetype TEXT
            )
            """.trimIndent()
        )
        seedInitialWorld(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE wallet_state ADD COLUMN extra_habitat_slots INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE wallet_state ADD COLUMN last_scouted_cat_id INTEGER")
            db.execSQL("ALTER TABLE cats ADD COLUMN in_habitat INTEGER NOT NULL DEFAULT 1")
            db.execSQL("ALTER TABLE cats ADD COLUMN is_sandbox INTEGER NOT NULL DEFAULT 0")
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS starter_quests (
                    code TEXT PRIMARY KEY,
                    completed INTEGER NOT NULL,
                    claimed INTEGER NOT NULL
                )
                """.trimIndent()
            )
        }
        if (oldVersion < 3) {
            db.execSQL("ALTER TABLE wallet_state ADD COLUMN purr_energy INTEGER NOT NULL DEFAULT 5")
            db.execSQL("ALTER TABLE wallet_state ADD COLUMN party_remaining_min INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE wallet_state ADD COLUMN total_trades INTEGER NOT NULL DEFAULT 0")
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS claimed_milestones (
                    code TEXT PRIMARY KEY,
                    claimed_ms INTEGER NOT NULL
                )
                """.trimIndent()
            )
        }
        if (oldVersion < 4) {
            db.execSQL("ALTER TABLE wallet_state ADD COLUMN forage_stamina INTEGER NOT NULL DEFAULT 5")
            db.execSQL("ALTER TABLE wallet_state ADD COLUMN tutorial_stage INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE wallet_state ADD COLUMN selected_biome TEXT NOT NULL DEFAULT 'SUNLIT_MEADOW'")
            db.execSQL("ALTER TABLE wallet_state ADD COLUMN sound_muted INTEGER NOT NULL DEFAULT 0")
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS skill_xp (
                    skill TEXT PRIMARY KEY,
                    xp INTEGER NOT NULL DEFAULT 0
                )
                """.trimIndent()
            )
            for (s in SkillType.entries) {
                db.execSQL(
                    "INSERT OR IGNORE INTO skill_xp (skill, xp) VALUES (?, 0)",
                    arrayOf<Any?>(s.name)
                )
            }
        }
        if (oldVersion < 5) {
            db.execSQL("ALTER TABLE wallet_state ADD COLUMN total_scouts INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE wallet_state ADD COLUMN bosses_calmed INTEGER NOT NULL DEFAULT 0")
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS claimed_chapters (
                    code TEXT PRIMARY KEY,
                    claimed_ms INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS forage_gear (
                    code TEXT PRIMARY KEY,
                    rank INTEGER NOT NULL DEFAULT 0
                )
                """.trimIndent()
            )
        }
        if (oldVersion < 6) {
            db.execSQL("ALTER TABLE wallet_state ADD COLUMN essence_dust INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE wallet_state ADD COLUMN boss_trophies INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE wallet_state ADD COLUMN ascension_stars INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE wallet_state ADD COLUMN selected_boss_diff TEXT NOT NULL DEFAULT 'NORMAL'")
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS gear_inventory (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    template TEXT NOT NULL,
                    temper_level INTEGER NOT NULL DEFAULT 0,
                    is_equipped INTEGER NOT NULL DEFAULT 0
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS boss_logs (
                    boss TEXT PRIMARY KEY,
                    kills_normal INTEGER NOT NULL DEFAULT 0,
                    kills_fierce INTEGER NOT NULL DEFAULT 0,
                    kills_ascended INTEGER NOT NULL DEFAULT 0,
                    kills_mythic INTEGER NOT NULL DEFAULT 0,
                    best_time_ms INTEGER NOT NULL DEFAULT 0,
                    dry_streak INTEGER NOT NULL DEFAULT 0,
                    unique_unlocked INTEGER NOT NULL DEFAULT 0
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS guild_contracts (
                    slot INTEGER PRIMARY KEY,
                    kind TEXT NOT NULL,
                    title TEXT NOT NULL,
                    target INTEGER NOT NULL,
                    progress INTEGER NOT NULL DEFAULT 0,
                    reward_coins INTEGER NOT NULL,
                    reward_shards INTEGER NOT NULL DEFAULT 0,
                    reward_dust INTEGER NOT NULL DEFAULT 0,
                    reward_trophies INTEGER NOT NULL DEFAULT 0,
                    reward_xp INTEGER NOT NULL,
                    skill TEXT NOT NULL,
                    tier INTEGER NOT NULL,
                    claimed INTEGER NOT NULL DEFAULT 0
                )
                """.trimIndent()
            )
            ensureStarterGearAndContracts(db, 0x5EED_CAFE_B0BA_2026L)
        }
        if (oldVersion < 7) {
            db.execSQL("ALTER TABLE wallet_state ADD COLUMN whetstone_charges INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE wallet_state ADD COLUMN incense_charges INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE boss_logs ADD COLUMN kills_sovereign INTEGER NOT NULL DEFAULT 0")
        }
    }

    private fun seedInitialWorld(db: SQLiteDatabase) {
        val nowWall = System.currentTimeMillis()
        val nowElapsed = SystemClock.elapsedRealtime()
        val initialEntropy = 0x5EED_CAFE_B0BA_2026L

        val w = ContentValues().apply {
            put("id", 1)
            put("coins", 450L)
            put("shards", 0L)
            put("epic_pity", 0)
            put("mythic_pity", 0)
            put("market_tick", 24L)
            put("entropy_cursor", initialEntropy)
            put("active_food", FoodTier.KIBBLE.name)
            put("food_remaining_min", 60)
            put("last_wall_ms", nowWall)
            put("last_elapsed_ms", nowElapsed)
            put("theme_mode", ThemeMode.LIGHT.name)
            put("total_fusions", 0)
            put("total_cats_burned", 0)
            put("extra_habitat_slots", 0)
            put("purr_energy", SkillMath.maxPurrHearts(1))
            put("party_remaining_min", 0)
            put("total_trades", 0)
            put("forage_stamina", SkillMath.MAX_FORAGE_STAMINA)
            put("tutorial_stage", 0)
            put("selected_biome", ForageBiome.SUNLIT_MEADOW.name)
            put("sound_muted", 0)
            put("total_scouts", 0)
            put("bosses_calmed", 0)
            put("essence_dust", 25L)
            put("boss_trophies", 0L)
            put("ascension_stars", 0)
            put("selected_boss_diff", BossDifficulty.NORMAL.name)
            put("whetstone_charges", 0)
            put("incense_charges", 0)
        }
        db.insertOrThrow("wallet_state", null, w)
        ensureStarterGearAndContracts(db, initialEntropy)
        for (s in SkillType.entries) {
            db.insertOrThrow("skill_xp", null, ContentValues().apply {
                put("skill", s.name)
                put("xp", 0L)
            })
        }
        for (q in StarterQuest.entries) {
            db.insertOrThrow("starter_quests", null, ContentValues().apply {
                put("code", q.name)
                put("completed", 0)
                put("claimed", 0)
            })
        }

        appendLedger(db, nowWall, LedgerTxType.STARTER_GRANT, 450L, 0L, "init-world")

        // Initial commodities (paced for true Early Game progression)
        putCommodityQty(db, CommodityType.BAIT_TICKET, 2L)
        putCommodityQty(db, CommodityType.CATNIP_SHARD, 0L)
        putCommodityQty(db, CommodityType.FUSION_CATALYST, 0L)

        // Starter Yarn Ball toy
        db.insertOrThrow("owned_toys", null, ContentValues().apply {
            put("code", ToyItem.YARN_BALL.name)
            put("purchased_ms", nowWall)
        })

        // 2 deterministic starter cats (Common + Uncommon) for crisp Early Game curve
        val starters = listOf(
            CatGenerator.findSeedMeetingRarity(initialEntropy + 11L, Rarity.COMMON, Rarity.COMMON),
            CatGenerator.findSeedMeetingRarity(initialEntropy + 29L, Rarity.UNCOMMON, Rarity.UNCOMMON)
        )
        for (traits in starters) {
            insertCatRow(db, traits.canonicalSeed, traits.rawSeed, traits.displayName, nowWall, CatOrigin.STARTER.label)
            stampCatdex(db, traits.catdexKey, traits.canonicalSeed, nowWall)
        }

        // Seed 24 ticks of realistic historical sparkline data + opening order book
        val rng = SplitMix64(initialEntropy xor 0xABCDEF0123456789uL.toLong())
        for (commodity in CommodityType.entries) {
            var price = commodity.basePrice
            for (t in 1L..24L) {
                val deltaBps = rng.nextIntRange(-450, 460).toLong()
                val revertBps = ((commodity.basePrice - price) * 700L) / commodity.basePrice.coerceAtLeast(1L)
                price = ((price * (10_000L + deltaBps + revertBps)) / 10_000L)
                    .coerceIn(commodity.minPrice, commodity.maxPrice)
                val vol = rng.nextLongRange(3L, 22L)
                db.insertOrThrow("price_history", null, ContentValues().apply {
                    put("tick", t)
                    put("commodity", commodity.name)
                    put("price_coins", price)
                    put("volume", vol)
                })
            }
            // Opening bid/ask depth ladder (3 levels each side)
            for (lvl in 1..3) {
                val bid = (price * (10_000L - lvl * 350L) / 10_000L).coerceIn(commodity.minPrice, commodity.maxPrice)
                val ask = (price * (10_000L + lvl * 350L) / 10_000L).coerceIn(bid + 1L, commodity.maxPrice)
                val arch = if (lvl == 3) BotArchetype.WHALE_BREEDER else BotArchetype.ARBITRAGE_FLIPPER
                val qty = (lvl * 4).toLong()
                insertOrderRow(db, commodity, OrderSide.BUY, bid, qty, qty, "${arch.label}-${lvl}1", false, arch, OrderStatus.OPEN, 24L)
                insertOrderRow(db, commodity, OrderSide.SELL, ask, qty, qty, "${arch.label}-${lvl}2", false, arch, OrderStatus.OPEN, 24L)
            }
        }

        // Opening AI cat listings & collector bounties
        for (i in 0 until 6) {
            val traits = CatGenerator.fromRawSeed(rng.nextLong())
            val fair = MarketEngine.estimateCatFairValue(traits)
            val arch = BotArchetype.entries[i % BotArchetype.entries.size]
            val price = ((fair * rng.nextIntRange(9400, 11800).toLong()) / 10_000L).coerceAtLeast(50L)
            db.insertOrThrow("cat_listings", null, ContentValues().apply {
                put("canonical_seed", traits.canonicalSeed)
                put("raw_seed", traits.rawSeed)
                put("price_coins", price)
                put("seller_name", "${arch.label}-${10 + i}")
                put("is_player", 0)
                put("archetype", arch.name)
                put("created_tick", 24L)
                put("expires_tick", 24L + MarketEngine.ORDER_EXPIRY_TICKS)
            })
        }

        val initialBounties = listOf(
            Triple(Rarity.COMMON, CoatPattern.TABBY, 135L),
            Triple(Rarity.UNCOMMON, CoatPattern.CALICO, 390L),
            Triple(Rarity.RARE, null, 1_120L),
            Triple(Rarity.MYTHIC, CoatPattern.TABBY, 14_200L)
        )
        initialBounties.forEachIndexed { idx, (rar, pat, offer) ->
            db.insertOrThrow("trait_bounties", null, ContentValues().apply {
                put("buyer_name", "Collector-${200 + idx}")
                put("is_player", 0)
                put("archetype", BotArchetype.CASUAL_COLLECTOR.name)
                put("min_rarity", rar.name)
                if (pat != null) put("required_pattern", pat.name)
                put("min_yield", rar.baseYieldMin + 1L)
                put("offer_coins", offer)
                put("created_tick", 24L)
            })
        }

        db.insertOrThrow("trade_events", null, ContentValues().apply {
            put("tick", 24L)
            put("summary", "Simulated Exchange online — 3 AI archetypes active")
            put("coins_amount", 0L)
            put("archetype", BotArchetype.ARBITRAGE_FLIPPER.name)
        })
    }

    fun loadSnapshot(
        pendingOffline: OfflineReport? = null,
        lastScouted: CatEntity? = null,
        includeAudit: Boolean = false,
        lastScoutedNewCatdex: Boolean = false
    ): GameSnapshot {
        val db = readableDatabase
        var coins = 0L
        var shards = 0L
        var epicPity = 0
        var mythicPity = 0
        var marketTick = 0L
        var activeFood: FoodTier? = null
        var foodRemaining = 0
        var themeMode = ThemeMode.LIGHT
        var totalFusions = 0
        var totalCatsBurned = 0
        var extraHabitatSlots = 0
        var lastScoutedCatId: Long? = null
        var purrEnergy = GameMath.MAX_PURR_ENERGY
        var partyRemaining = 0
        var totalTrades = 0
        var forageStamina = SkillMath.MAX_FORAGE_STAMINA
        var tutorialStage = 0
        var selectedBiome = ForageBiome.SUNLIT_MEADOW
        var soundMuted = false
        var totalScouts = 0
        var bossesCalmed = 0
        var essenceDust = 0L
        var bossTrophies = 0L
        var ascensionStars = 0
        var selectedBossDiff = BossDifficulty.NORMAL
        var whetstoneCharges = 0
        var incenseCharges = 0

        db.rawQuery("SELECT * FROM wallet_state WHERE id = 1", null).use { c ->
            if (c.moveToFirst()) {
                coins = c.getLong(c.getColumnIndexOrThrow("coins"))
                shards = c.getLong(c.getColumnIndexOrThrow("shards"))
                epicPity = c.getInt(c.getColumnIndexOrThrow("epic_pity"))
                mythicPity = c.getInt(c.getColumnIndexOrThrow("mythic_pity"))
                marketTick = c.getLong(c.getColumnIndexOrThrow("market_tick"))
                val foodStr = c.getString(c.getColumnIndexOrThrow("active_food"))
                activeFood = foodStr?.let { runCatching { FoodTier.valueOf(it) }.getOrNull() }
                foodRemaining = c.getInt(c.getColumnIndexOrThrow("food_remaining_min"))
                val themeStr = c.getString(c.getColumnIndexOrThrow("theme_mode"))
                themeMode = runCatching { ThemeMode.valueOf(themeStr) }.getOrDefault(ThemeMode.LIGHT)
                totalFusions = c.getInt(c.getColumnIndexOrThrow("total_fusions"))
                totalCatsBurned = c.getInt(c.getColumnIndexOrThrow("total_cats_burned"))
                val extraIdx = c.getColumnIndex("extra_habitat_slots")
                if (extraIdx >= 0) extraHabitatSlots = c.getInt(extraIdx)
                val scoutIdx = c.getColumnIndex("last_scouted_cat_id")
                if (scoutIdx >= 0 && !c.isNull(scoutIdx)) lastScoutedCatId = c.getLong(scoutIdx)
                val purrIdx = c.getColumnIndex("purr_energy")
                if (purrIdx >= 0) purrEnergy = c.getInt(purrIdx)
                val partyIdx = c.getColumnIndex("party_remaining_min")
                if (partyIdx >= 0) partyRemaining = c.getInt(partyIdx)
                val tradesIdx = c.getColumnIndex("total_trades")
                if (tradesIdx >= 0) totalTrades = c.getInt(tradesIdx)
                val stamIdx = c.getColumnIndex("forage_stamina")
                if (stamIdx >= 0) forageStamina = c.getInt(stamIdx)
                val tutIdx = c.getColumnIndex("tutorial_stage")
                if (tutIdx >= 0) tutorialStage = c.getInt(tutIdx)
                val biomeIdx = c.getColumnIndex("selected_biome")
                if (biomeIdx >= 0 && !c.isNull(biomeIdx)) {
                    selectedBiome = runCatching { ForageBiome.valueOf(c.getString(biomeIdx)) }.getOrDefault(ForageBiome.SUNLIT_MEADOW)
                }
                val muteIdx = c.getColumnIndex("sound_muted")
                if (muteIdx >= 0) soundMuted = c.getInt(muteIdx) == 1
                val scoutsIdx = c.getColumnIndex("total_scouts")
                if (scoutsIdx >= 0) totalScouts = c.getInt(scoutsIdx)
                val bossIdx = c.getColumnIndex("bosses_calmed")
                if (bossIdx >= 0) bossesCalmed = c.getInt(bossIdx)
                val dustIdx = c.getColumnIndex("essence_dust")
                if (dustIdx >= 0) essenceDust = c.getLong(dustIdx)
                val trIdx = c.getColumnIndex("boss_trophies")
                if (trIdx >= 0) bossTrophies = c.getLong(trIdx)
                val ascIdx = c.getColumnIndex("ascension_stars")
                if (ascIdx >= 0) ascensionStars = c.getInt(ascIdx)
                val diffIdx = c.getColumnIndex("selected_boss_diff")
                if (diffIdx >= 0 && !c.isNull(diffIdx)) {
                    selectedBossDiff = runCatching { BossDifficulty.valueOf(c.getString(diffIdx)) }.getOrDefault(BossDifficulty.NORMAL)
                }
                val whIdx = c.getColumnIndex("whetstone_charges")
                if (whIdx >= 0) whetstoneCharges = c.getInt(whIdx)
                val inIdx = c.getColumnIndex("incense_charges")
                if (inIdx >= 0) incenseCharges = c.getInt(inIdx)
            }
        }
        val skillXp = querySkillXp(db)
        val caretakingLv = SkillMath.levelForXp(skillXp[SkillType.CARETAKING] ?: 0L)
        val alchemyLv = SkillMath.levelForXp(skillXp[SkillType.ALCHEMY] ?: 0L)
        val merchantLv = SkillMath.levelForXp(skillXp[SkillType.MERCHANTING] ?: 0L)
        val maxPurr = SkillMath.maxPurrHearts(caretakingLv)
        val gearLevels = queryForageGear(db)
        val claimedChapters = queryClaimedChapters(db)
        val relicYieldBps = claimedChapters.sumOf { it.yieldBonusBps }
        val heroBellRank = gearLevels[ForageGear.HERO_BELL] ?: 0
        val maxForageStamina = SkillMath.maxForageStamina(claimedChapters)
        val gearInventory = queryGearInventory(db)
        val loadout = GearMath.summarizeLoadout(gearInventory)
        val bossLogs = queryBossLogs(db)
        val contracts = queryContracts(db)

        val commodities = mutableMapOf<CommodityType, Long>()
        for (ct in CommodityType.entries) commodities[ct] = 0L
        db.rawQuery("SELECT code, qty FROM commodities", null).use { c ->
            while (c.moveToNext()) {
                val ct = runCatching { CommodityType.valueOf(c.getString(0)) }.getOrNull()
                if (ct != null) commodities[ct] = c.getLong(1)
            }
        }
        // Keep Catnip Shard commodity view aligned with wallet shards
        commodities[CommodityType.CATNIP_SHARD] = shards

        val cats = queryCats(db)
        val toys = mutableSetOf<ToyItem>()
        db.rawQuery("SELECT code FROM owned_toys", null).use { c ->
            while (c.moveToNext()) {
                runCatching { ToyItem.valueOf(c.getString(0)) }.getOrNull()?.let { toys.add(it) }
            }
        }
        val stamps = mutableSetOf<String>()
        db.rawQuery("SELECT catdex_key FROM catdex_stamps", null).use { c ->
            while (c.moveToNext()) stamps.add(c.getString(0))
        }

        val orders = queryOrders(db)
        val listings = queryListings(db)
        val bounties = queryBounties(db)
        val history = queryPriceHistory(db)
        val events = queryEvents(db)
        val audit = if (includeAudit) {
            computeLedgerAudit(db, coins, shards)
        } else {
            LedgerAudit(coins, coins, shards, shards, 0L, true)
        }
        val metrics = if (includeAudit) {
            computeMetrics(db, totalFusions, totalCatsBurned)
        } else {
            FaucetSinkMetrics(0L, 0L, 0L, 0L, 0, totalFusions, totalCatsBurned)
        }
        val savvyCount = cats.count { !it.isListed && !it.isSandbox && it.inHabitat && it.traits.perk == PassivePerk.MARKET_SAVVY }
        val savvyDiscountBps = GameMath.marketSavvyDiscountBps(cats)
        val habitatCapacity = GameMath.habitatCapacity(toys.size, extraHabitatSlots)
        val activeHabitatCount = cats.count { !it.isListed && !it.isSandbox && it.inHabitat }
        val (completedQuests, claimedQuests) = queryQuests(db)
        val claimedMilestones = queryClaimedMilestones(db)
        val harmonyBps = GameMath.calculateHarmonyBonusBps(cats, alchemyLv)
        val resolvedLastScouted = lastScouted ?: lastScoutedCatId?.let { id -> cats.firstOrNull { it.id == id } }

        return GameSnapshot(
            coins = coins,
            shards = shards,
            commodities = commodities,
            cats = cats,
            activeFood = if (foodRemaining > 0) activeFood else null,
            foodRemainingMinutes = foodRemaining.coerceAtLeast(0),
            ownedToys = toys,
            catdexStamps = stamps,
            totalYieldPerMin = GameMath.calculateTotalYieldPerMin(
                cats, toys, stamps.size,
                includeOfflineBonus = false,
                caretakingLevel = caretakingLv,
                relicYieldBps = relicYieldBps,
                heroBellRank = heroBellRank,
                gearYieldBps = loadout.totalStats.yieldBonusBps.toLong(),
                ascensionStars = ascensionStars,
                alchemyLevel = alchemyLv
            ),
            habitatAppeal = GameMath.calculateHabitatAppeal(if (foodRemaining > 0) activeFood else null, toys),
            epicPity = epicPity,
            mythicPity = mythicPity,
            marketTick = marketTick,
            commodityOrders = orders,
            catListings = listings,
            traitBounties = bounties,
            priceHistory = history,
            recentEvents = events,
            metrics = metrics,
            ledgerAudit = audit,
            marketSavvyCount = savvyCount,
            effectiveTaxBps = GameMath.effectiveMarketTaxBps(savvyCount, merchantLevel = merchantLv, savvyBonusBpsOverride = savvyDiscountBps),
            themeMode = themeMode,
            pendingOfflineReport = pendingOffline,
            lastScoutedCat = resolvedLastScouted,
            habitatCapacity = habitatCapacity,
            extraHabitatSlots = extraHabitatSlots,
            activeHabitatCount = activeHabitatCount,
            completedQuests = completedQuests,
            claimedQuests = claimedQuests,
            lastScoutedNewCatdex = lastScoutedNewCatdex,
            auditLoaded = includeAudit,
            purrEnergy = purrEnergy.coerceIn(0, maxPurr),
            maxPurrEnergy = maxPurr,
            partyRemainingMinutes = partyRemaining.coerceAtLeast(0),
            harmonyBonusBps = harmonyBps,
            totalTrades = totalTrades,
            claimedMilestones = claimedMilestones,
            skillXp = skillXp,
            forageStamina = forageStamina.coerceIn(0, maxForageStamina),
            maxForageStamina = maxForageStamina,
            tutorialStage = tutorialStage.coerceIn(0, 4),
            selectedBiome = selectedBiome,
            soundMuted = soundMuted,
            totalScouts = totalScouts,
            bossesCalmed = bossesCalmed,
            gearLevels = gearLevels,
            claimedChapters = claimedChapters,
            essenceDust = essenceDust,
            bossTrophies = bossTrophies,
            ascensionStars = ascensionStars,
            gearInventory = gearInventory,
            bossLogs = bossLogs,
            contracts = contracts,
            selectedBossDiff = selectedBossDiff,
            whetstoneCharges = whetstoneCharges.coerceAtLeast(0),
            incenseCharges = incenseCharges.coerceAtLeast(0)
        )
    }

    /** Evaluates offline progression without mutating balance until player clicks Claim. */
    fun computePendingOfflineReport(): OfflineReport? {
        val db = readableDatabase
        var lastWall = 0L
        var lastElapsed = 0L
        var entropy = 0L
        var activeFood: FoodTier? = null
        var foodRemaining = 0
        db.rawQuery("SELECT last_wall_ms, last_elapsed_ms, entropy_cursor, active_food, food_remaining_min FROM wallet_state WHERE id = 1", null).use { c ->
            if (!c.moveToFirst()) return null
            lastWall = c.getLong(0)
            lastElapsed = c.getLong(1)
            entropy = c.getLong(2)
            activeFood = c.getString(3)?.let { runCatching { FoodTier.valueOf(it) }.getOrNull() }
            foodRemaining = c.getInt(4)
        }
        val nowWall = System.currentTimeMillis()
        val nowElapsed = SystemClock.elapsedRealtime()
        val cats = queryCats(db)
        val toys = mutableSetOf<ToyItem>()
        db.rawQuery("SELECT code FROM owned_toys", null).use { c ->
            while (c.moveToNext()) runCatching { ToyItem.valueOf(c.getString(0)) }.getOrNull()?.let { toys.add(it) }
        }
        var stampCount = 0
        db.rawQuery("SELECT COUNT(*) FROM catdex_stamps", null).use { c ->
            if (c.moveToFirst()) stampCount = c.getInt(0)
        }
        val caretakingLv = getSkillLevel(db, SkillType.CARETAKING)
        val relicYieldBps = queryClaimedChapters(db).sumOf { it.yieldBonusBps }
        val gearYieldBps = GearMath.summarizeLoadout(queryGearInventory(db)).totalStats.yieldBonusBps.toLong()
        val wallet = readWallet(db)
        val report = GameMath.calculateOfflineReport(
            lastWallMillis = lastWall,
            nowWallMillis = nowWall,
            lastElapsedMillis = lastElapsed,
            nowElapsedMillis = nowElapsed,
            cats = cats,
            ownedToys = toys,
            activeFood = if (foodRemaining > 0) activeFood else null,
            foodRemainingMinutes = foodRemaining,
            catdexStampCount = stampCount,
            entropySeed = entropy,
            caretakingLevel = caretakingLv,
            relicYieldBps = relicYieldBps,
            gearYieldBps = gearYieldBps,
            ascensionStars = wallet.ascensionStars
        )
        return if (report.coinsEarned > 0L || report.shardsEarned > 0L || report.baitFound > 0L) report else null
    }

    fun claimOfflineReport(report: OfflineReport): Result<Unit> = inTx { db ->
        val nowWall = System.currentTimeMillis()
        val nowElapsed = SystemClock.elapsedRealtime()
        val wallet = readWallet(db)
        val newCoins = wallet.coins + report.coinsEarned
        val newShards = wallet.shards + report.shardsEarned
        val elapsedMin = (report.cappedSeconds / 60L).toInt()
        val newFoodMin = (wallet.foodRemainingMin - elapsedMin).coerceAtLeast(0)

        val caretakingLv = getSkillLevel(db, SkillType.CARETAKING)
        val maxPurr = SkillMath.maxPurrHearts(caretakingLv)
        val maxStam = SkillMath.maxForageStamina(queryClaimedChapters(db))
        db.execSQL(
            "UPDATE wallet_state SET coins = ?, shards = ?, food_remaining_min = ?, active_food = ?, purr_energy = ?, forage_stamina = ?, last_wall_ms = ?, last_elapsed_ms = ? WHERE id = 1",
            arrayOf<Any?>(newCoins, newShards, newFoodMin, if (newFoodMin > 0) wallet.activeFood else null, maxPurr, maxStam, nowWall, nowElapsed)
        )
        if (report.baitFound > 0L) {
            val curBait = getCommodityQty(db, CommodityType.BAIT_TICKET)
            putCommodityQty(db, CommodityType.BAIT_TICKET, curBait + report.baitFound)
        }
        putCommodityQty(db, CommodityType.CATNIP_SHARD, newShards)
        appendLedger(
            db, nowWall, LedgerTxType.OFFLINE_REWARD,
            report.coinsEarned, report.shardsEarned,
            "offline-${report.cappedSeconds}s"
        )
    }

    /** Passive habitat tick called while app is open (credits 1 minute of yield safely). */
    fun collectLiveHabitatTick(updateClock: Boolean = true): Result<Long> = inTx { db ->
        val nowWall = System.currentTimeMillis()
        val nowElapsed = SystemClock.elapsedRealtime()
        val wallet = readWallet(db)
        val cats = queryCats(db)
        val toys = queryToys(db)
        val stampCount = queryStampCount(db)
        val caretakingLv = getSkillLevel(db, SkillType.CARETAKING)
        val alchemyLv = getSkillLevel(db, SkillType.ALCHEMY)
        val maxPurr = SkillMath.maxPurrHearts(caretakingLv)
        val claimedChapters = queryClaimedChapters(db)
        val maxStam = SkillMath.maxForageStamina(claimedChapters)
        val relicYieldBps = claimedChapters.sumOf { it.yieldBonusBps }
        val heroBellRank = queryForageGear(db)[ForageGear.HERO_BELL] ?: 0
        val gearYieldBps = GearMath.summarizeLoadout(queryGearInventory(db)).totalStats.yieldBonusBps.toLong()
        val ypm = GameMath.calculateTotalYieldPerMin(
            cats, toys, stampCount,
            includeOfflineBonus = false,
            caretakingLevel = caretakingLv,
            relicYieldBps = relicYieldBps,
            heroBellRank = heroBellRank,
            gearYieldBps = gearYieldBps,
            ascensionStars = wallet.ascensionStars,
            alchemyLevel = alchemyLv
        )
        val activeFoodObj = if (wallet.foodRemainingMin > 0) wallet.activeFood?.let { runCatching { FoodTier.valueOf(it) }.getOrNull() } else null
        val foodPct = activeFoodObj?.yieldBonusPct?.toLong() ?: 0L
        val fedBonus = if (ypm > 0L && foodPct > 0L) (ypm * foodPct) / 100L else 0L
        val partyMult = if (wallet.partyRemainingMin > 0) 2L else 1L
        val earned = ((ypm + fedBonus) * partyMult).coerceAtLeast(0L)
        val newFoodMin = (wallet.foodRemainingMin - 1).coerceAtLeast(0)
        val newPartyMin = (wallet.partyRemainingMin - 1).coerceAtLeast(0)
        val newPurr = (wallet.purrEnergy + 1).coerceAtMost(maxPurr)
        val newStamina = (wallet.forageStamina + 1).coerceAtMost(maxStam)
        val newCoins = wallet.coins + earned

        if (updateClock) {
            db.execSQL(
                "UPDATE wallet_state SET coins = ?, food_remaining_min = ?, active_food = ?, party_remaining_min = ?, purr_energy = ?, forage_stamina = ?, last_wall_ms = ?, last_elapsed_ms = ? WHERE id = 1",
                arrayOf<Any?>(newCoins, newFoodMin, if (newFoodMin > 0) wallet.activeFood else null, newPartyMin, newPurr, newStamina, nowWall, nowElapsed)
            )
        } else {
            db.execSQL(
                "UPDATE wallet_state SET coins = ?, food_remaining_min = ?, active_food = ?, party_remaining_min = ?, purr_energy = ?, forage_stamina = ? WHERE id = 1",
                arrayOf<Any?>(newCoins, newFoodMin, if (newFoodMin > 0) wallet.activeFood else null, newPartyMin, newPurr, newStamina)
            )
        }
        if (earned > 0L) {
            appendLedger(db, nowWall, LedgerTxType.HABITAT_YIELD, earned, 0L, "hab-tick")
        }
        earned
    }

    /** Recharges +1 Purr Heart (used by 45s active play timer). */
    fun rechargePurrEnergy(): Result<Int> = inTx { db ->
        val wallet = readWallet(db)
        val maxPurr = SkillMath.maxPurrHearts(getSkillLevel(db, SkillType.CARETAKING))
        val next = (wallet.purrEnergy + 1).coerceAtMost(maxPurr)
        if (next != wallet.purrEnergy) {
            db.execSQL("UPDATE wallet_state SET purr_energy = ? WHERE id = 1", arrayOf<Any?>(next))
        }
        next
    }

    /** Grants a tactile active-play Purr Gift when petting a cat with Purr Energy > 0. */
    fun collectPurrGift(): Result<Pair<Long, Boolean>> = inTx { db ->
        val wallet = readWallet(db)
        if (wallet.purrEnergy <= 0) return@inTx (0L to false)
        val cats = queryCats(db)
        val toys = queryToys(db)
        val stampCount = queryStampCount(db)
        val caretakingLv = getSkillLevel(db, SkillType.CARETAKING)
        val alchemyLv = getSkillLevel(db, SkillType.ALCHEMY)
        val relicYieldBps = queryClaimedChapters(db).sumOf { it.yieldBonusBps }
        val heroBellRank = queryForageGear(db)[ForageGear.HERO_BELL] ?: 0
        val gearYieldBps = GearMath.summarizeLoadout(queryGearInventory(db)).totalStats.yieldBonusBps.toLong()
        val ypm = GameMath.calculateTotalYieldPerMin(
            cats, toys, stampCount,
            includeOfflineBonus = false,
            caretakingLevel = caretakingLv,
            relicYieldBps = relicYieldBps,
            heroBellRank = heroBellRank,
            gearYieldBps = gearYieldBps,
            ascensionStars = wallet.ascensionStars,
            alchemyLevel = alchemyLv
        )
        val giftCoins = GameMath.calculatePurrGiftCoins(ypm, caretakingLv)
        val nextEntropy = SplitMix64.mix64(wallet.entropyCursor xor System.nanoTime())
        val bonusBait = SplitMix64(nextEntropy).nextChanceBps(900)
        val nextStage = if (wallet.tutorialStage == 0) 1 else wallet.tutorialStage
        val nowWall = System.currentTimeMillis()
        db.execSQL(
            "UPDATE wallet_state SET coins = ?, purr_energy = ?, entropy_cursor = ?, tutorial_stage = ? WHERE id = 1",
            arrayOf<Any?>(wallet.coins + giftCoins, wallet.purrEnergy - 1, nextEntropy, nextStage)
        )
        if (bonusBait) {
            putCommodityQty(db, CommodityType.BAIT_TICKET, getCommodityQty(db, CommodityType.BAIT_TICKET) + 1L)
        }
        awardSkillXp(db, SkillType.CARETAKING, 25L)
        advanceContracts(db, ContractKind.PET_CARE, 1)
        appendLedger(db, nowWall, LedgerTxType.PURR_GIFT, giftCoins, 0L, "purr-gift")
        giftCoins to bonusBait
    }

    /** Activates a 10-minute 2x Yield Catnip Party booster. */
    fun activateCatnipParty(): Result<Unit> = inTx { db ->
        val wallet = readWallet(db)
        if (wallet.partyRemainingMin > 0) {
            throw IllegalStateException("Catnip Rush already active (${wallet.partyRemainingMin}m left)")
        }
        if (wallet.coins < GameMath.PARTY_COST_COINS) {
            throw IllegalStateException("Need ${GameMath.formatCoins(GameMath.PARTY_COST_COINS)} Coins")
        }
        if (wallet.shards < GameMath.PARTY_COST_SHARDS) {
            throw IllegalStateException("Need ${GameMath.PARTY_COST_SHARDS} Catnip Shards")
        }
        val nowWall = System.currentTimeMillis()
        val newShards = wallet.shards - GameMath.PARTY_COST_SHARDS
        db.execSQL(
            "UPDATE wallet_state SET coins = ?, shards = ?, party_remaining_min = ? WHERE id = 1",
            arrayOf<Any?>(wallet.coins - GameMath.PARTY_COST_COINS, newShards, GameMath.PARTY_DURATION_MINUTES)
        )
        putCommodityQty(db, CommodityType.CATNIP_SHARD, newShards)
        appendLedger(db, nowWall, LedgerTxType.CATNIP_PARTY, -GameMath.PARTY_COST_COINS, -GameMath.PARTY_COST_SHARDS, "catnip-rush")
    }

    fun claimMilestone(milestone: Milestone): Result<Unit> = inTx { db ->
        val claimed = queryClaimedMilestones(db)
        if (claimed.contains(milestone)) throw IllegalStateException("Milestone already claimed")
        val wallet = readWallet(db)
        val cats = queryCats(db)
        val toys = queryToys(db)
        val stampCount = queryStampCount(db)
        val progress = when (milestone) {
            Milestone.CATDEX_5, Milestone.CATDEX_12, Milestone.CATDEX_24, Milestone.CATDEX_36 -> stampCount
            Milestone.FUSE_1, Milestone.FUSE_5, Milestone.FUSE_15 -> wallet.totalFusions
            Milestone.TRADE_3, Milestone.TRADE_15 -> wallet.totalTrades
            Milestone.TOYS_3, Milestone.TOYS_5 -> toys.size
            Milestone.OWN_PRISMATIC -> if (cats.any { !it.isSandbox && it.traits.rarity == Rarity.PRISMATIC }) 1 else 0
        }
        if (progress < milestone.target) {
            throw IllegalStateException("Progress $progress/${milestone.target}")
        }
        val nowWall = System.currentTimeMillis()
        val newCoins = wallet.coins + milestone.rewardCoins
        val newShards = wallet.shards + milestone.rewardShards
        db.execSQL("UPDATE wallet_state SET coins = ?, shards = ? WHERE id = 1", arrayOf<Any?>(newCoins, newShards))
        putCommodityQty(db, CommodityType.CATNIP_SHARD, newShards)
        if (milestone.rewardBait > 0L) {
            putCommodityQty(db, CommodityType.BAIT_TICKET, getCommodityQty(db, CommodityType.BAIT_TICKET) + milestone.rewardBait)
        }
        if (milestone.rewardCatalysts > 0L) {
            putCommodityQty(db, CommodityType.FUSION_CATALYST, getCommodityQty(db, CommodityType.FUSION_CATALYST) + milestone.rewardCatalysts)
        }
        db.insertOrThrow("claimed_milestones", null, ContentValues().apply {
            put("code", milestone.name)
            put("claimed_ms", nowWall)
        })
        appendLedger(db, nowWall, LedgerTxType.MILESTONE_REWARD, milestone.rewardCoins, milestone.rewardShards, milestone.name)
    }

    fun refillFood(tier: FoodTier): Result<Unit> = inTx { db ->
        val wallet = readWallet(db)
        if (wallet.coins < tier.costCoins) {
            throw IllegalStateException("Need ${GameMath.formatCoins(tier.costCoins)} Coins")
        }
        val nowWall = System.currentTimeMillis()
        val maxStam = SkillMath.maxForageStamina(queryClaimedChapters(db))
        val curFood = wallet.activeFood?.let { runCatching { FoodTier.valueOf(it) }.getOrNull() }
        // Stop Kibble infinite-stamina printing: only restore stamina when bowl is low (<= 20m) or upgrading tier!
        val eligibleForStamina = wallet.foodRemainingMin <= 20 || (curFood != null && tier.ordinal > curFood.ordinal)
        val staminaAdded = if (eligibleForStamina) tier.staminaGain else 0
        val newStamina = (wallet.forageStamina + staminaAdded).coerceAtMost(maxStam)
        val nextStage = if (wallet.tutorialStage == 1) 2 else wallet.tutorialStage
        db.execSQL(
            "UPDATE wallet_state SET coins = ?, active_food = ?, food_remaining_min = ?, forage_stamina = ?, tutorial_stage = ? WHERE id = 1",
            arrayOf<Any?>(wallet.coins - tier.costCoins, tier.name, tier.durationMinutes, newStamina, nextStage)
        )
        awardSkillXp(db, SkillType.CARETAKING, 35L * (tier.ordinal + 1))
        appendLedger(db, nowWall, LedgerTxType.FOOD_PURCHASE, -tier.costCoins, 0L, tier.name)
        markQuestCompleted(db, StarterQuest.REFILL_FOOD)
    }

    fun buyToy(toy: ToyItem): Result<Unit> = inTx { db ->
        val wallet = readWallet(db)
        if (queryToys(db).contains(toy)) {
            throw IllegalStateException("${toy.displayName} is already owned")
        }
        if (wallet.coins < toy.costCoins) {
            throw IllegalStateException("Need ${GameMath.formatCoins(toy.costCoins)} Coins")
        }
        if (wallet.shards < toy.costShards) {
            throw IllegalStateException("Need ${toy.costShards} Catnip Shards")
        }
        val nowWall = System.currentTimeMillis()
        val newShards = wallet.shards - toy.costShards
        db.execSQL(
            "UPDATE wallet_state SET coins = ?, shards = ? WHERE id = 1",
            arrayOf<Any?>(wallet.coins - toy.costCoins, newShards)
        )
        putCommodityQty(db, CommodityType.CATNIP_SHARD, newShards)
        db.insertOrThrow("owned_toys", null, ContentValues().apply {
            put("code", toy.name)
            put("purchased_ms", nowWall)
        })
        awardSkillXp(db, SkillType.CARETAKING, 60L + 40L * toy.ordinal)
        appendLedger(db, nowWall, LedgerTxType.TOY_PURCHASE, -toy.costCoins, -toy.costShards, toy.name)
    }

    /** Upgrades active habitat cat capacity by +1 slot. */
    fun upgradeHabitatSlot(): Result<Int> = inTx { db ->
        val wallet = readWallet(db)
        if (wallet.extraHabitatSlots >= GameMath.MAX_EXTRA_HABITAT_SLOTS) {
            throw IllegalStateException("Habitat already at max expansion")
        }
        val cost = GameMath.habitatSlotUpgradeCost(wallet.extraHabitatSlots)
        if (wallet.coins < cost) {
            throw IllegalStateException("Need ${GameMath.formatCoins(cost)} Coins to expand")
        }
        val nowWall = System.currentTimeMillis()
        val nextExtra = wallet.extraHabitatSlots + 1
        db.execSQL(
            "UPDATE wallet_state SET coins = ?, extra_habitat_slots = ? WHERE id = 1",
            arrayOf<Any?>(wallet.coins - cost, nextExtra)
        )
        appendLedger(db, nowWall, LedgerTxType.HABITAT_UPGRADE, -cost, 0L, "slot-$nextExtra")
        GameMath.habitatCapacity(queryToys(db).size, nextExtra)
    }

    /** Moves an unlisted, non-sandbox cat between the Active Habitat and the Sanctuary Bench. */
    fun toggleCatHabitat(catId: Long): Result<Boolean> = inTx { db ->
        val cats = queryCats(db)
        val cat = cats.firstOrNull { it.id == catId } ?: throw IllegalStateException("Cat not found")
        if (cat.isListed) throw IllegalStateException("Unlist cat before changing Habitat slot")
        if (cat.isSandbox) throw IllegalStateException("Sandbox clones stay on the Bench")
        val target = !cat.inHabitat
        if (target) {
            val wallet = readWallet(db)
            val cap = GameMath.habitatCapacity(queryToys(db).size, wallet.extraHabitatSlots)
            val activeCount = cats.count { !it.isListed && !it.isSandbox && it.inHabitat }
            if (activeCount >= cap) {
                throw IllegalStateException("Habitat full ($activeCount/$cap) — bench a cat or expand slots")
            }
        }
        db.execSQL("UPDATE cats SET in_habitat = ? WHERE id = ?", arrayOf<Any?>(if (target) 1 else 0, catId))
        target
    }

    fun claimQuestReward(quest: StarterQuest): Result<Unit> = inTx { db ->
        val (completed, claimed) = queryQuests(db)
        if (!completed.contains(quest)) throw IllegalStateException("Goal not completed yet")
        if (claimed.contains(quest)) throw IllegalStateException("Goal already claimed")
        val wallet = readWallet(db)
        val nowWall = System.currentTimeMillis()
        val newCoins = wallet.coins + quest.rewardCoins
        val newShards = wallet.shards + quest.rewardShards
        db.execSQL(
            "UPDATE wallet_state SET coins = ?, shards = ? WHERE id = 1",
            arrayOf<Any?>(newCoins, newShards)
        )
        putCommodityQty(db, CommodityType.CATNIP_SHARD, newShards)
        if (quest.rewardBait > 0L) {
            putCommodityQty(db, CommodityType.BAIT_TICKET, getCommodityQty(db, CommodityType.BAIT_TICKET) + quest.rewardBait)
        }
        db.execSQL("UPDATE starter_quests SET claimed = 1 WHERE code = ?", arrayOf<Any?>(quest.name))
        appendLedger(db, nowWall, LedgerTxType.QUEST_REWARD, quest.rewardCoins, quest.rewardShards, quest.name)
    }

    /** Executes an atomic pity-aware deterministic scout roll using Bait Ticket, Coins, or Astral Scout. */
    fun scoutCat(useBaitTicket: Boolean, astral: Boolean = false): Result<MintedCatOutcome> = inTx { db ->
        scoutCatsBatchInternal(db, ScoutTier.SINGLE, useBaitTicket, astral).outcomes.first()
    }

    /** Executes an atomic multi-cat Scout Party / Burst / Caravan gated behind Skill Levels & Achievements. */
    fun scoutCatsBatch(tier: ScoutTier, useBaitTicket: Boolean, astral: Boolean = false): Result<BatchScoutOutcome> = inTx { db ->
        scoutCatsBatchInternal(db, tier, useBaitTicket, astral)
    }

    private fun scoutCatsBatchInternal(
        db: SQLiteDatabase,
        tier: ScoutTier,
        useBaitTicket: Boolean,
        astral: Boolean
    ): BatchScoutOutcome {
        val wallet = readWallet(db)
        val skillXp = querySkillXp(db)
        val foragingLv = SkillMath.levelForXp(skillXp[SkillType.FORAGING] ?: 0L)
        val alchemyLv = SkillMath.levelForXp(skillXp[SkillType.ALCHEMY] ?: 0L)
        val totalLv = SkillMath.totalLevel(skillXp)
        val stampCount = queryStampCount(db)
        if (!tier.isUnlocked(foragingLv, alchemyLv, totalLv, wallet.totalScouts, wallet.totalFusions, stampCount)) {
            throw IllegalStateException("${tier.buttonLabel} locked — ${tier.lockHint}")
        }

        val count = tier.count
        val nowWall = System.currentTimeMillis()
        val perCost = when {
            astral -> GameMath.ASTRAL_SCOUT_COIN_COST
            useBaitTicket -> 0L
            else -> GameMath.SCOUT_COIN_COST
        }
        val totalCoinCost = perCost * count.toLong()
        if (useBaitTicket && !astral) {
            val baitQty = getCommodityQty(db, CommodityType.BAIT_TICKET)
            if (baitQty < count.toLong()) throw IllegalStateException("Need $count Bait Tickets (have $baitQty)")
            putCommodityQty(db, CommodityType.BAIT_TICKET, baitQty - count.toLong())
        } else {
            if (wallet.coins < totalCoinCost) {
                throw IllegalStateException("Need ${GameMath.formatCoins(totalCoinCost)} Coins for ${tier.buttonLabel}")
            }
        }

        var nextEpic = wallet.epicPity
        var nextMythic = wallet.mythicPity
        var nextEntropy = wallet.entropyCursor
        var runningShards = wallet.shards
        var lastId = 0L
        val pityStep = if (astral) 2 else 1
        val cap = GameMath.habitatCapacity(queryToys(db).size, wallet.extraHabitatSlots)
        var currentHabCount = queryCats(db).count { !it.isListed && !it.isSandbox && it.inHabitat }
        val mintedList = mutableListOf<MintedCatOutcome>()

        for (i in 0 until count) {
            nextEpic += pityStep
            nextMythic += pityStep
            nextEntropy = SplitMix64.mix64(nextEntropy + 0x9E3779B97F4A7C15uL.toLong() + i.toLong() * 131L)
            val pityFloor = CatGenerator.requiredPityMinRarity(nextEpic, nextMythic)
            val traits = when {
                pityFloor != null -> CatGenerator.findSeedMeetingRarity(nextEntropy, pityFloor)
                astral -> CatGenerator.findSeedMeetingRarity(nextEntropy, Rarity.UNCOMMON)
                else -> CatGenerator.fromRawSeed(SplitMix64(nextEntropy).nextLong())
            }
            if (traits.rarity.ordinal >= Rarity.EPIC.ordinal) nextEpic = 0
            if (traits.rarity.ordinal >= Rarity.MYTHIC.ordinal) nextMythic = 0
            runningShards += traits.rarity.shardBonus
            val putInHab = currentHabCount < cap
            if (putInHab) currentHabCount++
            val cid = insertCatRow(
                db, traits.canonicalSeed, traits.rawSeed, traits.displayName,
                nowWall, CatOrigin.SCOUT.label, inHabitat = putInHab, isSandbox = false
            )
            lastId = cid
            val isNewStamp = stampCatdex(db, traits.catdexKey, traits.canonicalSeed, nowWall)
            appendLedger(
                db, nowWall, LedgerTxType.SCOUT_COST,
                -perCost, traits.rarity.shardBonus, traits.canonicalSeed
            )
            val cat = CatEntity(cid, traits.canonicalSeed, traits, traits.displayName, nowWall, CatOrigin.SCOUT.label, false, putInHab, false)
            mintedList.add(MintedCatOutcome(cat, isNewStamp))
        }

        val newCoins = wallet.coins - totalCoinCost
        val nextStage = if (wallet.tutorialStage == 3) 4 else wallet.tutorialStage
        db.execSQL(
            "UPDATE wallet_state SET coins = ?, shards = ?, epic_pity = ?, mythic_pity = ?, entropy_cursor = ?, last_scouted_cat_id = ?, tutorial_stage = ?, total_scouts = total_scouts + ? WHERE id = 1",
            arrayOf<Any?>(newCoins, runningShards, nextEpic, nextMythic, nextEntropy, lastId, nextStage, count)
        )
        putCommodityQty(db, CommodityType.CATNIP_SHARD, runningShards)
        awardSkillXp(db, SkillType.ALCHEMY, (if (astral) 50L else 20L) * count.toLong())
        advanceContracts(db, ContractKind.SCOUT_CAT, count)
        markQuestCompleted(db, StarterQuest.SCOUT_ONE)
        return BatchScoutOutcome(mintedList, tier)
    }

    fun upgradeForageGear(gear: ForageGear): Result<Int> = inTx { db ->
        val wallet = readWallet(db)
        val gears = queryForageGear(db)
        val current = gears[gear] ?: 0
        if (current >= ForageGear.MAX_RANK) {
            throw IllegalStateException("${gear.displayName} is already Max Rank!")
        }
        val costCoins = gear.upgradeCostCoins(current)
        val costShards = gear.upgradeCostShards(current)
        if (wallet.coins < costCoins) {
            throw IllegalStateException("Need ${GameMath.formatCoins(costCoins)} Coins")
        }
        if (wallet.shards < costShards) {
            throw IllegalStateException("Need $costShards Catnip Shards")
        }
        val nowWall = System.currentTimeMillis()
        val nextRank = current + 1
        val newShards = wallet.shards - costShards
        db.execSQL(
            "UPDATE wallet_state SET coins = ?, shards = ? WHERE id = 1",
            arrayOf<Any?>(wallet.coins - costCoins, newShards)
        )
        putCommodityQty(db, CommodityType.CATNIP_SHARD, newShards)
        db.execSQL("INSERT OR REPLACE INTO forage_gear (code, rank) VALUES (?, ?)", arrayOf<Any?>(gear.name, nextRank))
        awardSkillXp(db, SkillType.FORAGING, 18L * nextRank.toLong())
        appendLedger(db, nowWall, LedgerTxType.GEAR_UPGRADE, -costCoins, -costShards, "${gear.name}:R$nextRank")
        nextRank
    }

    fun claimChapter(chapter: SanctuaryChapter): Result<Unit> = inTx { db ->
        val claimed = queryClaimedChapters(db)
        if (claimed.contains(chapter)) {
            throw IllegalStateException("${chapter.chapterNum} Relic already claimed")
        }
        val snap = loadSnapshot(includeAudit = false)
        if (!chapter.isCompleted(snap)) {
            throw IllegalStateException("Complete: ${chapter.goalSummary}")
        }
        val wallet = readWallet(db)
        val nowWall = System.currentTimeMillis()
        val newCoins = wallet.coins + chapter.rewardCoins
        val newShards = wallet.shards + chapter.rewardShards
        val maxStam = SkillMath.maxForageStamina(claimed + chapter)
        db.execSQL(
            "UPDATE wallet_state SET coins = ?, shards = ?, forage_stamina = ? WHERE id = 1",
            arrayOf<Any?>(newCoins, newShards, (wallet.forageStamina + chapter.extraStamina).coerceAtMost(maxStam))
        )
        putCommodityQty(db, CommodityType.CATNIP_SHARD, newShards)
        if (chapter.rewardBait > 0L) {
            putCommodityQty(db, CommodityType.BAIT_TICKET, getCommodityQty(db, CommodityType.BAIT_TICKET) + chapter.rewardBait)
        }
        if (chapter.rewardCatalysts > 0L) {
            putCommodityQty(db, CommodityType.FUSION_CATALYST, getCommodityQty(db, CommodityType.FUSION_CATALYST) + chapter.rewardCatalysts)
        }
        db.insertOrThrow("claimed_chapters", null, ContentValues().apply {
            put("code", chapter.name)
            put("claimed_ms", nowWall)
        })
        appendLedger(db, nowWall, LedgerTxType.CHAPTER_REWARD, chapter.rewardCoins, chapter.rewardShards, chapter.name)
    }

    /**
     * Imports & verifies a canonical CAT-V1-... seed strictly as a sandbox preview clone
     * (never grants yield, perks, Catdex stamps, fusion eligibility, or tradeable value).
     */
    fun importCatSeedSandbox(rawInput: String): Result<CatEntity> = inTx { db ->
        val rawSeed = SeedCodec.parse(rawInput).getOrThrow()
        val traits = CatGenerator.fromRawSeed(rawSeed)
        val nowWall = System.currentTimeMillis()
        val id = insertCatRow(
            db, traits.canonicalSeed, traits.rawSeed, traits.displayName,
            nowWall, CatOrigin.IMPORT.label, inHabitat = false, isSandbox = true
        )
        CatEntity(id, traits.canonicalSeed, traits, traits.displayName, nowWall, CatOrigin.IMPORT.label, false, false, true)
    }

    /**
     * Sanctuary Fusion Sink: permanently retires 3 unlisted non-sandbox cats of identical rarity
     * to mint 1 self-contained cat seed of the next higher rarity tier.
     */
    fun fuseThreeCats(catIds: List<Long>, useCatalyst: Boolean): Result<MintedCatOutcome> = inTx { db ->
        if (catIds.size != 3 || catIds.toSet().size != 3) {
            throw IllegalArgumentException("Select exactly 3 distinct cats to fuse")
        }
        val allCats = queryCats(db)
        val selected = catIds.map { id ->
            allCats.firstOrNull { it.id == id }
                ?: throw IllegalStateException("Selected cat #$id not found")
        }
        if (selected.any { it.isSandbox }) {
            throw IllegalStateException("Sandbox clones cannot be fused")
        }
        if (selected.any { it.isListed }) {
            throw IllegalStateException("Unlist cats before fusing them")
        }
        val rarity = selected.first().traits.rarity
        if (selected.any { it.traits.rarity != rarity }) {
            throw IllegalStateException("All 3 cats must share the same rarity")
        }
        val targetRarity = rarity.nextTier()
            ?: throw IllegalStateException("Prismatic cats are already max tier")

        val wallet = readWallet(db)
        val alchemyLv = getSkillLevel(db, SkillType.ALCHEMY)
        val relicDiscountBps = queryClaimedChapters(db).sumOf { it.fusionDiscountBps }
        val alchemistCount = allCats.count { !it.isListed && !it.isSandbox && it.inHabitat && it.traits.perk == PassivePerk.ALCHEMIST }
        val alchemistDiscBps = GameMath.alchemistDiscountBps(allCats)
        val catalystQty = getCommodityQty(db, CommodityType.FUSION_CATALYST)
        val actuallyUseCatalyst = useCatalyst && catalystQty > 0L
        val cost = GameMath.calculateFusionCost(
            rarity, alchemistCount, actuallyUseCatalyst,
            alchemyLevel = alchemyLv,
            relicFusionDiscountBps = relicDiscountBps,
            alchemistDiscountBpsOverride = alchemistDiscBps
        )
        if (wallet.coins < cost) {
            throw IllegalStateException("Need ${GameMath.formatCoins(cost)} Coins for fusion")
        }

        val nowWall = System.currentTimeMillis()
        val combinedEntropy = SplitMix64.mix64(
            wallet.entropyCursor xor
                selected[0].traits.rawSeed xor
                SplitMix64.mix64(selected[1].traits.rawSeed) xor
                SplitMix64.mix64(selected[2].traits.rawSeed * 3L)
        )
        val minted = CatGenerator.findSeedMeetingRarity(combinedEntropy, targetRarity, targetRarity)
        val patternHarmonyHit = selected.map { it.traits.pattern }.toSet().size == 1

        // Permanently retire (burn) the 3 input cats
        for (cat in selected) {
            db.delete("cats", "id = ?", arrayOf(cat.id.toString()))
        }
        val refundBps = when {
            alchemyLv >= 50 -> 3_500
            alchemyLv >= 4 -> 2_000
            else -> 0
        }
        val catalystRefunded = actuallyUseCatalyst && refundBps > 0 && SplitMix64(combinedEntropy xor 0xCA7AL).nextChanceBps(refundBps)
        if (actuallyUseCatalyst && !catalystRefunded) {
            putCommodityQty(db, CommodityType.FUSION_CATALYST, catalystQty - 1L)
        }
        val baseBonusShards = if (alchemyLv >= 13) maxOf(1L, targetRarity.shardBonus / 2L) else 0L
        val bonusShards = baseBonusShards + if (patternHarmonyHit) 1L else 0L
        val baseDust = (6L + rarity.ordinal.toLong() * 10L) * (if (alchemyLv >= 50) 2L else 1L)
        val bonusDust = if (patternHarmonyHit) (baseDust * 135L) / 100L else baseDust
        val nextShards = wallet.shards + bonusShards
        val putInHab = hasHabitatSpace(db, wallet.extraHabitatSlots)
        val id = insertCatRow(
            db, minted.canonicalSeed, minted.rawSeed, minted.displayName,
            nowWall, CatOrigin.FUSION.label, inHabitat = putInHab, isSandbox = false
        )
        db.execSQL(
            "UPDATE wallet_state SET coins = ?, shards = ?, essence_dust = essence_dust + ?, entropy_cursor = ?, total_fusions = total_fusions + 1, total_cats_burned = total_cats_burned + 3, last_scouted_cat_id = ? WHERE id = 1",
            arrayOf<Any?>(wallet.coins - cost, nextShards, bonusDust, combinedEntropy, id)
        )
        if (bonusShards > 0L) {
            putCommodityQty(db, CommodityType.CATNIP_SHARD, nextShards)
        }

        val alchemyXp = when (rarity) {
            Rarity.COMMON -> 95L
            Rarity.UNCOMMON -> 260L
            Rarity.RARE -> 740L
            Rarity.EPIC -> 2_000L
            else -> 5_500L
        }
        awardSkillXp(db, SkillType.ALCHEMY, alchemyXp)
        advanceContracts(db, ContractKind.FUSE_CAT, 1)
        val isNewStamp = stampCatdex(db, minted.catdexKey, minted.canonicalSeed, nowWall)
        appendLedger(db, nowWall, LedgerTxType.FUSION_COST, -cost, bonusShards, minted.canonicalSeed)
        markQuestCompleted(db, StarterQuest.FUSE_CATS)
        val cat = CatEntity(id, minted.canonicalSeed, minted, minted.displayName, nowWall, CatOrigin.FUSION.label, false, putInHab, false)
        MintedCatOutcome(cat, isNewStamp, bonusDust = bonusDust, patternHarmonyHit = patternHarmonyHit)
    }

    /**
     * Continuous Double-Auction Order Book matching with partial fills and 2.5% tax burn.
     */
    fun placeCommodityOrder(
        commodity: CommodityType,
        side: OrderSide,
        priceCoins: Long,
        quantity: Long
    ): Result<MarketFillResult> = inTx { db ->
        if (quantity <= 0L) throw IllegalArgumentException("Quantity must be > 0")
        val clampedPrice = priceCoins.coerceIn(commodity.minPrice, commodity.maxPrice)
        val wallet = readWallet(db)
        val merchantLv = getSkillLevel(db, SkillType.MERCHANTING)
        val nowWall = System.currentTimeMillis()
        val savvyCount = queryCats(db).count { !it.isListed && !it.isSandbox && it.inHabitat && it.traits.perk == PassivePerk.MARKET_SAVVY }

        // Check player escrow capacity
        if (side == OrderSide.BUY) {
            val maxCost = clampedPrice * quantity
            if (wallet.coins < maxCost) {
                throw IllegalStateException("Need ${GameMath.formatCoins(maxCost)} Coins to place bid")
            }
        } else {
            val ownedQty = if (commodity == CommodityType.CATNIP_SHARD) wallet.shards else getCommodityQty(db, commodity)
            if (ownedQty < quantity) {
                throw IllegalStateException("Not enough ${commodity.shortName} (have $ownedQty)")
            }
        }

        // Match against best resting opposing orders
        val allOrders = queryOrders(db)
        val opposing = allOrders.filter {
            it.commodity == commodity &&
                it.side != side &&
                !it.isPlayer &&
                it.remaining > 0L &&
                (it.status == OrderStatus.OPEN || it.status == OrderStatus.PARTIAL) &&
                if (side == OrderSide.BUY) it.priceCoins <= clampedPrice else it.priceCoins >= clampedPrice
        }.sortedWith(
            if (side == OrderSide.BUY) compareBy<CommodityOrder> { it.priceCoins }.thenBy { it.id }
            else compareByDescending<CommodityOrder> { it.priceCoins }.thenBy { it.id }
        )

        var remaining = quantity
        var matchedQty = 0L
        var totalGross = 0L
        var totalTax = 0L
        var fillsCount = 0

        for (match in opposing) {
            if (remaining <= 0L) break
            val fillQty = minOf(remaining, match.remaining)
            val fillPrice = match.priceCoins
            val gross = fillPrice * fillQty
            val tax = GameMath.calculateMarketTax(gross, savvyCount, merchantLevel = merchantLv)
            remaining -= fillQty
            matchedQty += fillQty
            totalGross += gross
            totalTax += tax
            fillsCount++

            val newMatchRem = match.remaining - fillQty
            val newMatchStatus = if (newMatchRem == 0L) OrderStatus.FILLED else OrderStatus.PARTIAL
            db.execSQL(
                "UPDATE commodity_orders SET remaining = ?, status = ? WHERE id = ?",
                arrayOf(newMatchRem, newMatchStatus.name, match.id)
            )
            db.insertOrThrow("price_history", null, ContentValues().apply {
                put("tick", wallet.marketTick)
                put("commodity", commodity.name)
                put("price_coins", fillPrice)
                put("volume", fillQty)
            })
        }

        var coinsDelta = 0L
        var shardsDelta = 0L
        val currentQty = if (commodity == CommodityType.CATNIP_SHARD) wallet.shards else getCommodityQty(db, commodity)

        if (side == OrderSide.BUY) {
            // Immediate fills pay fill price + escrow any resting unfilled qty at limit price
            val escrowForRest = remaining * clampedPrice
            coinsDelta = -(totalGross + escrowForRest)
            if (commodity == CommodityType.CATNIP_SHARD) {
                shardsDelta = matchedQty
            } else {
                putCommodityQty(db, commodity, currentQty + matchedQty)
            }
            if (matchedQty > 0L) {
                appendLedger(db, nowWall, LedgerTxType.MARKET_BUY, -totalGross, shardsDelta, "${commodity.shortName}x$matchedQty")
            }
            if (escrowForRest > 0L) {
                appendLedger(db, nowWall, LedgerTxType.BOUNTY_ESCROW, -escrowForRest, 0L, "bid-${commodity.shortName}")
            }
        } else {
            // Selling removes full quantity immediately (matched + escrowed in order book)
            if (commodity == CommodityType.CATNIP_SHARD) {
                shardsDelta = -quantity
            } else {
                putCommodityQty(db, commodity, currentQty - quantity)
            }
            val netSaleCoins = (totalGross - totalTax).coerceAtLeast(0L)
            coinsDelta = netSaleCoins
            if (matchedQty > 0L) {
                appendLedger(db, nowWall, LedgerTxType.MARKET_SELL, totalGross, 0L, "${commodity.shortName}x$matchedQty")
                if (totalTax > 0L) {
                    appendLedger(db, nowWall, LedgerTxType.MARKET_TAX_BURN, -totalTax, 0L, "tax-${commodity.shortName}")
                }
            }
            if (shardsDelta != 0L && matchedQty == 0L) {
                appendLedger(db, nowWall, LedgerTxType.MARKET_SELL, 0L, shardsDelta, "ask-${commodity.shortName}")
            }
        }

        val finalCoins = wallet.coins + coinsDelta
        val finalShards = wallet.shards + shardsDelta
        db.execSQL(
            "UPDATE wallet_state SET coins = ?, shards = ? WHERE id = 1",
            arrayOf(finalCoins, finalShards)
        )
        putCommodityQty(db, CommodityType.CATNIP_SHARD, finalShards)

        if (remaining > 0L) {
            val status = if (matchedQty > 0L) OrderStatus.PARTIAL else OrderStatus.OPEN
            insertOrderRow(db, commodity, side, clampedPrice, quantity, remaining, "You", true, null, status, wallet.marketTick)
        }

        if (matchedQty > 0L) {
            markQuestCompleted(db, StarterQuest.TRADE_MARKET)
            advanceContracts(db, ContractKind.MARKET_TRADE, 1)
            db.execSQL("UPDATE wallet_state SET total_trades = total_trades + 1 WHERE id = 1")
            awardSkillXp(db, SkillType.MERCHANTING, (15L * fillsCount + matchedQty * 3L).coerceAtMost(250L))
            db.insertOrThrow("trade_events", null, ContentValues().apply {
                put("tick", wallet.marketTick)
                put("summary", "Filled ${side.name} ${matchedQty}x ${commodity.shortName} @ ${GameMath.formatCoins(totalGross / matchedQty)}")
                put("coins_amount", totalGross)
                putNull("archetype")
            })
        }

        val avgPrice = if (matchedQty > 0L) totalGross / matchedQty else clampedPrice
        MarketFillResult(
            matchedQty = matchedQty,
            totalGrossCoins = totalGross,
            taxBurnedCoins = totalTax,
            netCoins = if (side == OrderSide.SELL) totalGross - totalTax else totalGross,
            averagePrice = avgPrice,
            fillsCount = fillsCount
        )
    }

    fun cancelCommodityOrder(orderId: Long): Result<Long> = inTx { db ->
        val order = queryOrders(db).firstOrNull { it.id == orderId && it.isPlayer }
            ?: throw IllegalStateException("Order not found")
        if (order.remaining <= 0L) throw IllegalStateException("Order already filled")
        val wallet = readWallet(db)
        val merchantLv = getSkillLevel(db, SkillType.MERCHANTING)
        val nowWall = System.currentTimeMillis()
        var refundCoins = 0L
        var refundShards = 0L
        if (order.side == OrderSide.BUY) {
            val escrow = order.remaining * order.priceCoins
            val fee = GameMath.calculateCancelFee(escrow, merchantLevel = merchantLv)
            refundCoins = (escrow - fee).coerceAtLeast(0L)
            db.execSQL("UPDATE wallet_state SET coins = ? WHERE id = 1", arrayOf(wallet.coins + refundCoins))
            appendLedger(db, nowWall, LedgerTxType.BOUNTY_REFUND, escrow, 0L, "cancel-ord-$orderId")
            appendLedger(db, nowWall, LedgerTxType.LISTING_FEE_BURN, -fee, 0L, "fee-ord-$orderId")
        } else {
            if (order.commodity == CommodityType.CATNIP_SHARD) {
                refundShards = order.remaining
                val newShards = wallet.shards + refundShards
                db.execSQL("UPDATE wallet_state SET shards = ? WHERE id = 1", arrayOf(newShards))
                putCommodityQty(db, CommodityType.CATNIP_SHARD, newShards)
                appendLedger(db, nowWall, LedgerTxType.BOUNTY_REFUND, 0L, refundShards, "cancel-ask-$orderId")
            } else {
                val cur = getCommodityQty(db, order.commodity)
                putCommodityQty(db, order.commodity, cur + order.remaining)
            }
        }
        db.execSQL(
            "UPDATE commodity_orders SET remaining = 0, status = ? WHERE id = ?",
            arrayOf(OrderStatus.CANCELLED.name, orderId)
        )
        refundCoins
    }

    /** Lists an owned cat seed on the exchange; auto-matches open Trait Bounties paying >= asking price. */
    fun listCatForSale(catEntityId: Long, priceCoins: Long): Result<Long> = inTx { db ->
        if (priceCoins < 40L) throw IllegalArgumentException("Minimum listing price is 40 Coins")
        val cats = queryCats(db)
        val cat = cats.firstOrNull { it.id == catEntityId }
            ?: throw IllegalStateException("Cat not found")
        if (cat.isSandbox) throw IllegalStateException("Sandbox clones cannot be traded on the Exchange")
        if (cat.isListed) throw IllegalStateException("Cat is already listed")
        val wallet = readWallet(db)
        val merchantLv = getSkillLevel(db, SkillType.MERCHANTING)
        val nowWall = System.currentTimeMillis()
        val savvyCount = cats.count { !it.isListed && !it.isSandbox && it.inHabitat && it.traits.perk == PassivePerk.MARKET_SAVVY }

        // Check for instant matching Trait Bounty paying >= ask price
        val matchingBounty = queryBounties(db)
            .filter { !it.isPlayer && it.offerCoins >= priceCoins && MarketEngine.matchesBounty(cat.traits, it) }
            .maxByOrNull { it.offerCoins }

        if (matchingBounty != null) {
            val tax = GameMath.calculateMarketTax(matchingBounty.offerCoins, savvyCount, merchantLevel = merchantLv)
            val net = (matchingBounty.offerCoins - tax).coerceAtLeast(0L)
            db.delete("cats", "id = ?", arrayOf(cat.id.toString()))
            db.delete("trait_bounties", "id = ?", arrayOf(matchingBounty.id.toString()))
            db.execSQL("UPDATE wallet_state SET coins = ? WHERE id = 1", arrayOf<Any?>(wallet.coins + net))
            appendLedger(db, nowWall, LedgerTxType.BOUNTY_FILL, matchingBounty.offerCoins, 0L, cat.canonicalSeed)
            appendLedger(db, nowWall, LedgerTxType.MARKET_TAX_BURN, -tax, 0L, "bounty-tax-${matchingBounty.id}")
            markQuestCompleted(db, StarterQuest.TRADE_MARKET)
            advanceContracts(db, ContractKind.MARKET_TRADE, 1)
            db.execSQL("UPDATE wallet_state SET total_trades = total_trades + 1 WHERE id = 1")
            awardSkillXp(db, SkillType.MERCHANTING, 75L)
            db.insertOrThrow("trade_events", null, ContentValues().apply {
                put("tick", wallet.marketTick)
                put("summary", "Auto-filled bounty! Sold ${cat.traits.displayName} for ${GameMath.formatCoins(matchingBounty.offerCoins)}")
                put("coins_amount", matchingBounty.offerCoins)
                put("archetype", matchingBounty.archetype?.name)
            })
            return@inTx matchingBounty.offerCoins
        }

        db.execSQL("UPDATE cats SET is_listed = 1, in_habitat = 0 WHERE id = ?", arrayOf<Any?>(cat.id))
        val id = db.insertOrThrow("cat_listings", null, ContentValues().apply {
            put("cat_entity_id", cat.id)
            put("canonical_seed", cat.canonicalSeed)
            put("raw_seed", cat.traits.rawSeed)
            put("price_coins", priceCoins)
            put("seller_name", "You")
            put("is_player", 1)
            putNull("archetype")
            put("created_tick", wallet.marketTick)
            put("expires_tick", wallet.marketTick + MarketEngine.ORDER_EXPIRY_TICKS)
        })
        id
    }

    fun cancelCatListing(listingId: Long): Result<Long> = inTx { db ->
        val listing = queryListings(db).firstOrNull { it.id == listingId && it.isPlayer }
            ?: throw IllegalStateException("Listing not found")
        val wallet = readWallet(db)
        val merchantLv = getSkillLevel(db, SkillType.MERCHANTING)
        val fee = GameMath.calculateCancelFee(listing.priceCoins, merchantLevel = merchantLv).coerceAtMost(wallet.coins)
        val nowWall = System.currentTimeMillis()
        listing.catEntityId?.let { catId ->
            val putInHab = if (hasHabitatSpace(db, wallet.extraHabitatSlots)) 1 else 0
            db.execSQL("UPDATE cats SET is_listed = 0, in_habitat = ? WHERE id = ?", arrayOf<Any?>(putInHab, catId))
        }
        db.delete("cat_listings", "id = ?", arrayOf(listingId.toString()))
        if (fee > 0L) {
            db.execSQL("UPDATE wallet_state SET coins = ? WHERE id = 1", arrayOf(wallet.coins - fee))
            appendLedger(db, nowWall, LedgerTxType.LISTING_FEE_BURN, -fee, 0L, "cancel-lst-$listingId")
        }
        fee
    }

    fun buyCatListing(listingId: Long): Result<CatEntity> = inTx { db ->
        val listing = queryListings(db).firstOrNull { it.id == listingId && !it.isPlayer }
            ?: throw IllegalStateException("Listing no longer available")
        val wallet = readWallet(db)
        if (wallet.coins < listing.priceCoins) {
            throw IllegalStateException("Need ${GameMath.formatCoins(listing.priceCoins)} Coins")
        }
        val nowWall = System.currentTimeMillis()
        val putInHab = hasHabitatSpace(db, wallet.extraHabitatSlots)
        db.execSQL("UPDATE wallet_state SET coins = ? WHERE id = 1", arrayOf<Any?>(wallet.coins - listing.priceCoins))
        db.delete("cat_listings", "id = ?", arrayOf(listingId.toString()))
        val id = insertCatRow(
            db, listing.traits.canonicalSeed, listing.traits.rawSeed, listing.traits.displayName,
            nowWall, CatOrigin.MARKET.label, inHabitat = putInHab, isSandbox = false
        )
        stampCatdex(db, listing.traits.catdexKey, listing.traits.canonicalSeed, nowWall)
        appendLedger(db, nowWall, LedgerTxType.MARKET_BUY, -listing.priceCoins, 0L, listing.traits.canonicalSeed)
        markQuestCompleted(db, StarterQuest.TRADE_MARKET)
        advanceContracts(db, ContractKind.MARKET_TRADE, 1)
        db.execSQL("UPDATE wallet_state SET total_trades = total_trades + 1 WHERE id = 1")
        awardSkillXp(db, SkillType.MERCHANTING, 50L)
        db.insertOrThrow("trade_events", null, ContentValues().apply {
            put("tick", wallet.marketTick)
            put("summary", "Bought ${listing.traits.displayName} (${listing.traits.rarity.displayName})")
            put("coins_amount", listing.priceCoins)
            put("archetype", listing.archetype?.name)
        })
        CatEntity(id, listing.traits.canonicalSeed, listing.traits, listing.traits.displayName, nowWall, CatOrigin.MARKET.label, false, putInHab, false)
    }

    fun postTraitBounty(
        minRarity: Rarity,
        requiredPattern: CoatPattern?,
        minYieldPerMin: Long,
        offerCoins: Long
    ): Result<Long> = inTx { db ->
        if (offerCoins < 60L) throw IllegalArgumentException("Minimum bounty offer is 60 Coins")
        val wallet = readWallet(db)
        if (wallet.coins < offerCoins) {
            throw IllegalStateException("Need ${GameMath.formatCoins(offerCoins)} Coins to escrow bounty")
        }
        val nowWall = System.currentTimeMillis()
        db.execSQL("UPDATE wallet_state SET coins = ? WHERE id = 1", arrayOf(wallet.coins - offerCoins))
        appendLedger(db, nowWall, LedgerTxType.BOUNTY_ESCROW, -offerCoins, 0L, "bounty-${minRarity.name}")

        val bountyId = db.insertOrThrow("trait_bounties", null, ContentValues().apply {
            put("buyer_name", "You")
            put("is_player", 1)
            putNull("archetype")
            put("min_rarity", minRarity.name)
            if (requiredPattern != null) put("required_pattern", requiredPattern.name)
            put("min_yield", minYieldPerMin.coerceAtLeast(1L))
            put("offer_coins", offerCoins)
            put("created_tick", wallet.marketTick)
        })

        // Immediately match any listed AI cat satisfying the bounty!
        val candidateBounty = TraitBounty(
            id = bountyId, buyerName = "You", isPlayer = true, archetype = null,
            minRarity = minRarity, requiredPattern = requiredPattern,
            minYieldPerMin = minYieldPerMin.coerceAtLeast(1L),
            offerCoins = offerCoins, createdAtTick = wallet.marketTick
        )
        val matchedListing = queryListings(db)
            .filter { !it.isPlayer && it.priceCoins <= offerCoins && MarketEngine.matchesBounty(it.traits, candidateBounty) }
            .minByOrNull { it.priceCoins }
        if (matchedListing != null) {
            val refund = (offerCoins - matchedListing.priceCoins).coerceAtLeast(0L)
            val putInHab = hasHabitatSpace(db, wallet.extraHabitatSlots)
            db.delete("cat_listings", "id = ?", arrayOf(matchedListing.id.toString()))
            db.delete("trait_bounties", "id = ?", arrayOf(bountyId.toString()))
            if (refund > 0L) {
                db.execSQL("UPDATE wallet_state SET coins = ? WHERE id = 1", arrayOf<Any?>(wallet.coins - offerCoins + refund))
                appendLedger(db, nowWall, LedgerTxType.BOUNTY_REFUND, refund, 0L, "bounty-surplus-$bountyId")
            }
            insertCatRow(
                db, matchedListing.traits.canonicalSeed, matchedListing.traits.rawSeed, matchedListing.traits.displayName,
                nowWall, CatOrigin.MARKET.label, inHabitat = putInHab, isSandbox = false
            )
            stampCatdex(db, matchedListing.traits.catdexKey, matchedListing.traits.canonicalSeed, nowWall)
            markQuestCompleted(db, StarterQuest.TRADE_MARKET)
            advanceContracts(db, ContractKind.MARKET_TRADE, 1)
            db.execSQL("UPDATE wallet_state SET total_trades = total_trades + 1 WHERE id = 1")
            awardSkillXp(db, SkillType.MERCHANTING, 75L)
            db.insertOrThrow("trade_events", null, ContentValues().apply {
                put("tick", wallet.marketTick)
                put("summary", "Bounty matched! Acquired ${matchedListing.traits.displayName}")
                put("coins_amount", matchedListing.priceCoins)
                put("archetype", matchedListing.archetype?.name)
            })
        }
        bountyId
    }

    fun cancelTraitBounty(bountyId: Long): Result<Long> = inTx { db ->
        val bounty = queryBounties(db).firstOrNull { it.id == bountyId && it.isPlayer }
            ?: throw IllegalStateException("Bounty not found")
        val wallet = readWallet(db)
        val merchantLv = getSkillLevel(db, SkillType.MERCHANTING)
        val nowWall = System.currentTimeMillis()
        val fee = GameMath.calculateCancelFee(bounty.offerCoins, merchantLevel = merchantLv)
        val refund = (bounty.offerCoins - fee).coerceAtLeast(0L)
        db.delete("trait_bounties", "id = ?", arrayOf(bountyId.toString()))
        db.execSQL("UPDATE wallet_state SET coins = ? WHERE id = 1", arrayOf(wallet.coins + refund))
        appendLedger(db, nowWall, LedgerTxType.BOUNTY_REFUND, bounty.offerCoins, 0L, "cancel-bnt-$bountyId")
        appendLedger(db, nowWall, LedgerTxType.LISTING_FEE_BURN, -fee, 0L, "fee-bnt-$bountyId")
        refund
    }

    fun fulfillBountyWithCat(bountyId: Long, catEntityId: Long): Result<Long> = inTx { db ->
        val bounty = queryBounties(db).firstOrNull { it.id == bountyId && !it.isPlayer }
            ?: throw IllegalStateException("Bounty no longer available")
        val cats = queryCats(db)
        val cat = cats.firstOrNull { it.id == catEntityId && !it.isListed && !it.isSandbox }
            ?: throw IllegalStateException("Cat unavailable")
        if (!MarketEngine.matchesBounty(cat.traits, bounty)) {
            throw IllegalStateException("Cat does not meet bounty trait requirements")
        }
        val wallet = readWallet(db)
        val merchantLv = getSkillLevel(db, SkillType.MERCHANTING)
        val nowWall = System.currentTimeMillis()
        val savvyCount = cats.count { !it.isListed && !it.isSandbox && it.inHabitat && it.traits.perk == PassivePerk.MARKET_SAVVY }
        val tax = GameMath.calculateMarketTax(bounty.offerCoins, savvyCount, merchantLevel = merchantLv)
        val net = (bounty.offerCoins - tax).coerceAtLeast(0L)

        db.delete("cats", "id = ?", arrayOf(cat.id.toString()))
        db.delete("trait_bounties", "id = ?", arrayOf(bountyId.toString()))
        db.execSQL("UPDATE wallet_state SET coins = ? WHERE id = 1", arrayOf<Any?>(wallet.coins + net))
        appendLedger(db, nowWall, LedgerTxType.BOUNTY_FILL, bounty.offerCoins, 0L, cat.canonicalSeed)
        appendLedger(db, nowWall, LedgerTxType.MARKET_TAX_BURN, -tax, 0L, "bounty-tax-$bountyId")
        markQuestCompleted(db, StarterQuest.TRADE_MARKET)
        advanceContracts(db, ContractKind.MARKET_TRADE, 1)
        db.execSQL("UPDATE wallet_state SET total_trades = total_trades + 1 WHERE id = 1")
        awardSkillXp(db, SkillType.MERCHANTING, 90L)
        db.insertOrThrow("trade_events", null, ContentValues().apply {
            put("tick", wallet.marketTick)
            put("summary", "Fulfilled bounty: ${cat.traits.displayName} → +${GameMath.formatCoins(net)}")
            put("coins_amount", bounty.offerCoins)
            put("archetype", bounty.archetype?.name)
        })
        net
    }

    /** Advances the deterministic simulated market by [tickCount] ticks (used by live loop & Sandbox fast-forward). */
    fun advanceMarketTicks(tickCount: Int, shockMultiplierBps: Long = 10_000L): Result<MarketTickSummary> = inTx { db ->
        val wallet = readWallet(db)
        val merchantLv = getSkillLevel(db, SkillType.MERCHANTING)
        var currentTick = wallet.marketTick
        var currentCoins = wallet.coins
        var currentShards = wallet.shards
        val nowWall = System.currentTimeMillis()
        val cats = queryCats(db)
        val savvyCount = cats.count { !it.isListed && !it.isSandbox && it.inHabitat && it.traits.perk == PassivePerk.MARKET_SAVVY }
        var totalFilledPlayerListings = 0
        var totalFilledPlayerOrders = 0
        var totalMatchedPlayerBounties = 0
        var totalTradesInc = 0

        val safeTicks = tickCount.coerceIn(1, 24)
        for (step in 0 until safeTicks) {
            currentTick++
            // Apply shock only on the first tick so markets mean-revert cleanly afterwards
            val shock = if (step == 0) shockMultiplierBps else 10_000L
            val orders = queryOrders(db)
            val listings = queryListings(db)
            val bounties = queryBounties(db)
            val history = queryPriceHistory(db)

            val savvyDiscountBps = GameMath.marketSavvyDiscountBps(cats)
            val output = MarketEngine.simulateBotTick(
                tick = currentTick,
                entropySeed = wallet.entropyCursor,
                existingOrders = orders,
                existingListings = listings,
                existingBounties = bounties,
                priceHistory = history,
                marketSavvyCount = savvyCount,
                nextIdStart = currentTick * 1000L,
                shockMultiplierBps = shock,
                merchantLevel = merchantLv,
                savvyBonusBpsOverride = savvyDiscountBps
            )

            // Prune stale AI orders (3-tick quote refresh keeps book tight and uncrossed)
            db.delete(
                "commodity_orders",
                "is_player = 0 AND created_tick < ?",
                arrayOf((currentTick - 2L).toString())
            )
            for (c in CommodityType.entries) {
                val minNewAsk = output.newOrders.filter { it.commodity == c && it.side == OrderSide.SELL }.minOfOrNull { it.priceCoins }
                val maxNewBid = output.newOrders.filter { it.commodity == c && it.side == OrderSide.BUY }.maxOfOrNull { it.priceCoins }
                if (minNewAsk != null) {
                    db.delete(
                        "commodity_orders",
                        "is_player = 0 AND commodity = ? AND side = 'BUY' AND price_coins >= ?",
                        arrayOf(c.name, minNewAsk.toString())
                    )
                }
                if (maxNewBid != null) {
                    db.delete(
                        "commodity_orders",
                        "is_player = 0 AND commodity = ? AND side = 'SELL' AND price_coins <= ?",
                        arrayOf(c.name, maxNewBid.toString())
                    )
                }
            }
            db.delete(
                "cat_listings",
                "is_player = 0 AND expires_tick < ?",
                arrayOf(currentTick.toString())
            )
            for (ord in output.newOrders) {
                insertOrderRow(
                    db, ord.commodity, ord.side, ord.priceCoins, ord.quantity, ord.remaining,
                    ord.ownerName, false, ord.archetype, ord.status, ord.createdAtTick
                )
            }
            for (lst in output.newListings) {
                db.insertOrThrow("cat_listings", null, ContentValues().apply {
                    put("canonical_seed", lst.traits.canonicalSeed)
                    put("raw_seed", lst.traits.rawSeed)
                    put("price_coins", lst.priceCoins)
                    put("seller_name", lst.sellerName)
                    put("is_player", 0)
                    put("archetype", lst.archetype?.name)
                    put("created_tick", lst.createdAtTick)
                    put("expires_tick", lst.expiresAtTick)
                })
            }
            for (bnt in output.newBounties) {
                db.insertOrThrow("trait_bounties", null, ContentValues().apply {
                    put("buyer_name", bnt.buyerName)
                    put("is_player", 0)
                    put("archetype", bnt.archetype?.name)
                    put("min_rarity", bnt.minRarity.name)
                    if (bnt.requiredPattern != null) put("required_pattern", bnt.requiredPattern.name)
                    put("min_yield", bnt.minYieldPerMin)
                    put("offer_coins", bnt.offerCoins)
                    put("created_tick", bnt.createdAtTick)
                })
            }
            for (pt in output.pricePoints) {
                db.insertOrThrow("price_history", null, ContentValues().apply {
                    put("tick", pt.tick)
                    put("commodity", pt.commodity.name)
                    put("price_coins", pt.priceCoins)
                    put("volume", pt.volume)
                })
            }
            for (ev in output.events) {
                db.insertOrThrow("trade_events", null, ContentValues().apply {
                    put("tick", ev.tick)
                    put("summary", ev.summary)
                    put("coins_amount", ev.coinsAmount)
                    put("archetype", ev.archetype?.name)
                })
            }

            // Cross resting player commodity limit orders against open bot orders
            val liveOrders = queryOrders(db)
            val playerOrders = liveOrders.filter { it.isPlayer }
            val botOrders = liveOrders.filter { !it.isPlayer }
            val restingMatches = MarketEngine.matchRestingPlayerOrders(playerOrders, botOrders)
            if (restingMatches.isNotEmpty()) {
                val pRem = playerOrders.associate { it.id to it.remaining }.toMutableMap()
                val bRem = botOrders.associate { it.id to it.remaining }.toMutableMap()
                for (m in restingMatches) {
                    pRem[m.playerOrderId] = (pRem[m.playerOrderId] ?: 0L) - m.fillQty
                    bRem[m.botOrderId] = (bRem[m.botOrderId] ?: 0L) - m.fillQty
                    if (m.playerSide == OrderSide.BUY) {
                        val escrowReleased = m.fillQty * m.playerLimitPrice
                        val actualCost = m.fillQty * m.executionPrice
                        currentCoins += (escrowReleased - actualCost)
                        val shardsAdded = if (m.commodity == CommodityType.CATNIP_SHARD) m.fillQty else 0L
                        if (shardsAdded > 0L) {
                            currentShards += shardsAdded
                            putCommodityQty(db, CommodityType.CATNIP_SHARD, currentShards)
                        } else {
                            putCommodityQty(db, m.commodity, getCommodityQty(db, m.commodity) + m.fillQty)
                        }
                        appendLedger(db, nowWall, LedgerTxType.BOUNTY_REFUND, escrowReleased, 0L, "fill-escrow-${m.playerOrderId}")
                        appendLedger(db, nowWall, LedgerTxType.MARKET_BUY, -actualCost, shardsAdded, "limit-${m.commodity.shortName}x${m.fillQty}")
                    } else {
                        val gross = m.fillQty * m.executionPrice
                        val tax = GameMath.calculateMarketTax(gross, savvyCount, merchantLevel = merchantLv)
                        val net = (gross - tax).coerceAtLeast(0L)
                        currentCoins += net
                        appendLedger(db, nowWall, LedgerTxType.MARKET_SELL, gross, 0L, "limit-${m.commodity.shortName}x${m.fillQty}")
                        if (tax > 0L) {
                            appendLedger(db, nowWall, LedgerTxType.MARKET_TAX_BURN, -tax, 0L, "limit-tax-${m.playerOrderId}")
                        }
                    }
                    db.insertOrThrow("price_history", null, ContentValues().apply {
                        put("tick", currentTick)
                        put("commodity", m.commodity.name)
                        put("price_coins", m.executionPrice)
                        put("volume", m.fillQty)
                    })
                    db.insertOrThrow("trade_events", null, ContentValues().apply {
                        put("tick", currentTick)
                        put("summary", "Limit ${m.playerSide.name} filled: ${m.fillQty}x ${m.commodity.shortName} @ ${GameMath.formatCoins(m.executionPrice)}")
                        put("coins_amount", m.fillQty * m.executionPrice)
                        putNull("archetype")
                    })
                    totalFilledPlayerOrders++
                }
                for ((oid, rem) in pRem) {
                    val orig = playerOrders.first { it.id == oid }
                    if (rem != orig.remaining) {
                        val safeRem = rem.coerceAtLeast(0L)
                        val status = if (safeRem == 0L) OrderStatus.FILLED else OrderStatus.PARTIAL
                        db.execSQL("UPDATE commodity_orders SET remaining = ?, status = ? WHERE id = ?", arrayOf<Any?>(safeRem, status.name, oid))
                    }
                }
                for ((oid, rem) in bRem) {
                    val orig = botOrders.first { it.id == oid }
                    if (rem != orig.remaining) {
                        val safeRem = rem.coerceAtLeast(0L)
                        val status = if (safeRem == 0L) OrderStatus.FILLED else OrderStatus.PARTIAL
                        db.execSQL("UPDATE commodity_orders SET remaining = ?, status = ? WHERE id = ?", arrayOf<Any?>(safeRem, status.name, oid))
                    }
                }
                markQuestCompleted(db, StarterQuest.TRADE_MARKET)
                totalTradesInc += restingMatches.size
            }

            // Cross resting player trait bounties against open AI cat listings
            val liveBounties = queryBounties(db)
            val liveListings = queryListings(db)
            val bountyMatches = MarketEngine.matchRestingPlayerBounties(liveBounties, liveListings)
            for (bm in bountyMatches) {
                val surplus = (bm.bountyOfferCoins - bm.listingPriceCoins).coerceAtLeast(0L)
                currentCoins += surplus
                db.delete("cat_listings", "id = ?", arrayOf(bm.listingId.toString()))
                db.delete("trait_bounties", "id = ?", arrayOf(bm.bountyId.toString()))
                appendLedger(db, nowWall, LedgerTxType.BOUNTY_REFUND, bm.bountyOfferCoins, 0L, "bounty-match-${bm.bountyId}")
                appendLedger(db, nowWall, LedgerTxType.MARKET_BUY, -bm.listingPriceCoins, 0L, bm.traits.canonicalSeed)
                val putInHab = hasHabitatSpace(db, wallet.extraHabitatSlots)
                insertCatRow(
                    db, bm.traits.canonicalSeed, bm.traits.rawSeed, bm.traits.displayName,
                    nowWall, CatOrigin.MARKET.label, inHabitat = putInHab, isSandbox = false
                )
                stampCatdex(db, bm.traits.catdexKey, bm.traits.canonicalSeed, nowWall)
                markQuestCompleted(db, StarterQuest.TRADE_MARKET)
                totalTradesInc++
                db.insertOrThrow("trade_events", null, ContentValues().apply {
                    put("tick", currentTick)
                    put("summary", "Bounty auto-matched! Acquired ${bm.traits.displayName}")
                    put("coins_amount", bm.listingPriceCoins)
                    put("archetype", bm.sellerArchetype?.name)
                })
                totalMatchedPlayerBounties++
            }

            // Handle player listings purchased by AI traders
            for (filledId in output.filledListingIds) {
                val lst = listings.firstOrNull { it.id == filledId } ?: continue
                db.delete("cat_listings", "id = ?", arrayOf(filledId.toString()))
                lst.catEntityId?.let { cid -> db.delete("cats", "id = ?", arrayOf(cid.toString())) }
                totalFilledPlayerListings++
            }
            if (output.coinsEarnedByPlayer > 0L || output.taxBurnedForPlayer > 0L) {
                val gross = output.coinsEarnedByPlayer + output.taxBurnedForPlayer
                currentCoins += output.coinsEarnedByPlayer
                appendLedger(db, nowWall, LedgerTxType.MARKET_SELL, gross, 0L, "bot-fill-t$currentTick")
                if (output.taxBurnedForPlayer > 0L) {
                    appendLedger(db, nowWall, LedgerTxType.MARKET_TAX_BURN, -output.taxBurnedForPlayer, 0L, "bot-tax-t$currentTick")
                }
                markQuestCompleted(db, StarterQuest.TRADE_MARKET)
                totalTradesInc++
            }
        }

        // Trim price history to last 180 points per commodity & last 35 trade events
        db.execSQL(
            "DELETE FROM price_history WHERE id NOT IN (SELECT id FROM price_history ORDER BY id DESC LIMIT 360)"
        )
        db.execSQL(
            "DELETE FROM trade_events WHERE id NOT IN (SELECT id FROM trade_events ORDER BY id DESC LIMIT 35)"
        )
        db.execSQL(
            "UPDATE wallet_state SET coins = ?, shards = ?, market_tick = ?, total_trades = total_trades + ? WHERE id = 1",
            arrayOf<Any?>(currentCoins, currentShards, currentTick, totalTradesInc)
        )
        val merchantXp = totalFilledPlayerOrders * 25L + totalMatchedPlayerBounties * 75L + totalFilledPlayerListings * 60L
        if (merchantXp > 0L) {
            awardSkillXp(db, SkillType.MERCHANTING, merchantXp)
        }
        MarketTickSummary(
            filledListings = totalFilledPlayerListings,
            filledOrders = totalFilledPlayerOrders,
            matchedBounties = totalMatchedPlayerBounties
        )
    }

    /** Sandbox liquidity injection for testing economy stress scenarios. */
    fun injectSandboxLiquidity(coinsDelta: Long, shardsDelta: Long, label: String): Result<Unit> = inTx { db ->
        val wallet = readWallet(db)
        val nowWall = System.currentTimeMillis()
        val newCoins = (wallet.coins + coinsDelta).coerceAtLeast(0L)
        val newShards = (wallet.shards + shardsDelta).coerceAtLeast(0L)
        val actualCoinDelta = newCoins - wallet.coins
        val actualShardDelta = newShards - wallet.shards
        db.execSQL(
            "UPDATE wallet_state SET coins = ?, shards = ? WHERE id = 1",
            arrayOf(newCoins, newShards)
        )
        putCommodityQty(db, CommodityType.CATNIP_SHARD, newShards)
        appendLedger(db, nowWall, LedgerTxType.SANDBOX_INJECT, actualCoinDelta, actualShardDelta, label)
    }

    /** Playtester Toolkit: jumps cleanly to Early / Mid / Late / End game state with balanced ledger. */
    fun applyPhasePreset(preset: GamePhasePreset): Result<Unit> = inTx { db ->
        val nowWall = System.currentTimeMillis()
        val nowElapsed = SystemClock.elapsedRealtime()
        val seedBase = 0x5EED_0000_0000_2026L + preset.ordinal * 9973L

        val currentTheme = db.rawQuery("SELECT theme_mode FROM wallet_state WHERE id = 1", null).use { c ->
            if (c.moveToFirst()) c.getString(0) else ThemeMode.LIGHT.name
        }
        db.delete("cats", null, null)
        db.delete("owned_toys", null, null)
        db.delete("catdex_stamps", null, null)
        db.delete("ledger_entries", null, null)
        db.delete("starter_quests", null, null)
        db.delete("claimed_milestones", null, null)
        db.delete("claimed_chapters", null, null)
        db.delete("forage_gear", null, null)
        db.delete("gear_inventory", null, null)
        db.delete("boss_logs", null, null)
        db.delete("guild_contracts", null, null)
        db.delete("cat_listings", "is_player = 1", null)
        db.delete("commodity_orders", "is_player = 1", null)
        db.delete("trait_bounties", "is_player = 1", null)

        val coins: Long
        val shards: Long
        val baits: Long
        val catalysts: Long
        val toys: List<ToyItem>
        val extraSlots: Int
        val food: FoodTier
        val fusions: Int
        val trades: Int
        val rarities: List<Rarity>

        val targetSkillLv: Int
        val presetBiome: ForageBiome
        val presetTutStage: Int

        when (preset) {
            GamePhasePreset.EARLY -> {
                coins = 450L; shards = 0L; baits = 2L; catalysts = 0L
                toys = listOf(ToyItem.YARN_BALL); extraSlots = 0
                food = FoodTier.KIBBLE; fusions = 0; trades = 0
                targetSkillLv = 1; presetBiome = ForageBiome.SUNLIT_MEADOW; presetTutStage = 0
                rarities = listOf(Rarity.COMMON, Rarity.UNCOMMON)
            }
            GamePhasePreset.MID -> {
                coins = 18_000L; shards = 12L; baits = 6L; catalysts = 3L
                toys = listOf(ToyItem.YARN_BALL, ToyItem.CARDBOARD_FORT, ToyItem.SCRATCH_TOWER)
                extraSlots = 2; food = FoodTier.SALMON; fusions = 4; trades = 5
                targetSkillLv = 5; presetBiome = ForageBiome.MOSSY_HOLLOW; presetTutStage = 4
                rarities = listOf(
                    Rarity.EPIC, Rarity.RARE, Rarity.RARE, Rarity.RARE,
                    Rarity.UNCOMMON, Rarity.UNCOMMON, Rarity.UNCOMMON, Rarity.UNCOMMON,
                    Rarity.COMMON, Rarity.COMMON, Rarity.COMMON
                )
            }
            GamePhasePreset.LATE -> {
                coins = 160_000L; shards = 60L; baits = 12L; catalysts = 8L
                toys = ToyItem.entries.toList(); extraSlots = 4
                food = FoodTier.SASHIMI; fusions = 14; trades = 18
                targetSkillLv = 9; presetBiome = ForageBiome.MOONLIT_WHARF; presetTutStage = 4
                rarities = listOf(
                    Rarity.MYTHIC, Rarity.MYTHIC, Rarity.EPIC, Rarity.EPIC, Rarity.EPIC,
                    Rarity.RARE, Rarity.RARE, Rarity.RARE, Rarity.RARE,
                    Rarity.UNCOMMON, Rarity.UNCOMMON, Rarity.UNCOMMON, Rarity.UNCOMMON,
                    Rarity.COMMON, Rarity.COMMON, Rarity.COMMON,
                    Rarity.EPIC, Rarity.RARE, Rarity.UNCOMMON, Rarity.COMMON
                )
            }
            GamePhasePreset.ENDGAME -> {
                coins = 1_250_000L; shards = 240L; baits = 25L; catalysts = 18L
                toys = ToyItem.entries.toList(); extraSlots = GameMath.MAX_EXTRA_HABITAT_SLOTS
                food = FoodTier.TRUFFLE; fusions = 32; trades = 40
                targetSkillLv = 15; presetBiome = ForageBiome.ASTRAL_CANOPY; presetTutStage = 4
                rarities = listOf(
                    Rarity.PRISMATIC, Rarity.MYTHIC, Rarity.MYTHIC, Rarity.MYTHIC,
                    Rarity.EPIC, Rarity.EPIC, Rarity.EPIC, Rarity.EPIC,
                    Rarity.RARE, Rarity.RARE, Rarity.RARE, Rarity.RARE,
                    Rarity.UNCOMMON, Rarity.UNCOMMON, Rarity.UNCOMMON, Rarity.UNCOMMON,
                    Rarity.COMMON, Rarity.COMMON, Rarity.COMMON, Rarity.COMMON,
                    Rarity.MYTHIC, Rarity.EPIC, Rarity.RARE, Rarity.UNCOMMON,
                    Rarity.PRISMATIC, Rarity.EPIC, Rarity.RARE, Rarity.COMMON
                )
            }
        }

        val presetPurr = SkillMath.maxPurrHearts(targetSkillLv)
        val presetScouts = when (preset) {
            GamePhasePreset.EARLY -> 0
            GamePhasePreset.MID -> 8
            GamePhasePreset.LATE -> 22
            GamePhasePreset.ENDGAME -> 45
        }
        val presetBosses = when (preset) {
            GamePhasePreset.EARLY -> 0
            GamePhasePreset.MID -> 3
            GamePhasePreset.LATE -> 7
            GamePhasePreset.ENDGAME -> 14
        }
        db.execSQL(
            """
            UPDATE wallet_state SET
                coins = ?, shards = ?, epic_pity = ?, mythic_pity = ?,
                active_food = ?, food_remaining_min = ?, last_wall_ms = ?, last_elapsed_ms = ?,
                theme_mode = ?, total_fusions = ?, total_cats_burned = ?,
                extra_habitat_slots = ?, last_scouted_cat_id = NULL,
                purr_energy = ?, party_remaining_min = 0, total_trades = ?,
                forage_stamina = ?, tutorial_stage = ?, selected_biome = ?,
                total_scouts = ?, bosses_calmed = ?,
                essence_dust = ?, boss_trophies = ?, ascension_stars = ?, selected_boss_diff = ?
            WHERE id = 1
            """.trimIndent(),
            arrayOf<Any?>(
                coins, shards, if (preset == GamePhasePreset.EARLY) 0 else 8, if (preset == GamePhasePreset.EARLY) 0 else 24,
                food.name, food.durationMinutes, nowWall, nowElapsed,
                currentTheme, fusions, fusions * 3, extraSlots, presetPurr, trades,
                SkillMath.MAX_FORAGE_STAMINA + if (preset.ordinal >= 2) 2 else if (preset == GamePhasePreset.MID) 1 else 0,
                presetTutStage, presetBiome.name, presetScouts, presetBosses,
                when (preset) {
                    GamePhasePreset.EARLY -> 25L
                    GamePhasePreset.MID -> 90L
                    GamePhasePreset.LATE -> 280L
                    GamePhasePreset.ENDGAME -> 850L
                },
                when (preset) {
                    GamePhasePreset.EARLY -> 0L
                    GamePhasePreset.MID -> 4L
                    GamePhasePreset.LATE -> 12L
                    GamePhasePreset.ENDGAME -> 28L
                },
                when (preset) {
                    GamePhasePreset.ENDGAME -> 2
                    GamePhasePreset.LATE -> 1
                    else -> 0
                },
                BossDifficulty.NORMAL.name
            )
        )
        ensureStarterGearAndContracts(db, seedBase)
        when (preset) {
            GamePhasePreset.EARLY -> Unit
            GamePhasePreset.MID -> {
                insertGearRow(db, GearTemplate.COPPER_PAWBLADE, 2, true)
                insertGearRow(db, GearTemplate.MOSS_VEST, 2, true)
                insertGearRow(db, GearTemplate.CLOVER_BOOTS, 2, true)
                insertGearRow(db, GearTemplate.BRAMBLEFANG_DAGGER, 1, false)
                db.execSQL("UPDATE gear_inventory SET is_equipped = 0 WHERE template IN ('TWIG_PAWSTAFF','LINEN_CAPE')")
                db.execSQL("INSERT OR REPLACE INTO boss_logs (boss, kills_normal, kills_fierce, kills_ascended, kills_mythic, best_time_ms, dry_streak, unique_unlocked) VALUES ('BRAMBLE_BADGER', 3, 1, 0, 0, 14500, 1, 1)")
            }
            GamePhasePreset.LATE -> {
                db.delete("gear_inventory", null, null)
                insertGearRow(db, GearTemplate.STARFORGED_HALBERD, 3, true)
                insertGearRow(db, GearTemplate.TOADKING_MANTLE, 3, true)
                insertGearRow(db, GearTemplate.SILVER_CHARM, 2, true)
                insertGearRow(db, GearTemplate.CRAB_TIDE_LANTERN, 2, true)
                insertGearRow(db, GearTemplate.SILVER_REAPER, 1, false)
                db.execSQL("INSERT OR REPLACE INTO boss_logs (boss, kills_normal, kills_fierce, kills_ascended, kills_mythic, best_time_ms, dry_streak, unique_unlocked) VALUES ('BRAMBLE_BADGER', 4, 3, 1, 0, 11200, 0, 1)")
                db.execSQL("INSERT OR REPLACE INTO boss_logs (boss, kills_normal, kills_fierce, kills_ascended, kills_mythic, best_time_ms, dry_streak, unique_unlocked) VALUES ('TRUFFLE_TOAD_KING', 3, 2, 1, 0, 15800, 2, 1)")
                db.execSQL("INSERT OR REPLACE INTO boss_logs (boss, kills_normal, kills_fierce, kills_ascended, kills_mythic, best_time_ms, dry_streak, unique_unlocked) VALUES ('LANTERN_CRAB_BARON', 2, 1, 0, 0, 18900, 0, 1)")
            }
            GamePhasePreset.ENDGAME -> {
                db.delete("gear_inventory", null, null)
                insertGearRow(db, GearTemplate.ASTRAL_SCEPTER, 5, true)
                insertGearRow(db, GearTemplate.PRISMATIC_AEGIS, 5, true)
                insertGearRow(db, GearTemplate.STARDUST_CROWN, 4, true)
                insertGearRow(db, GearTemplate.CRAB_TIDE_LANTERN, 4, true)
                insertGearRow(db, GearTemplate.BRAMBLEFANG_DAGGER, 3, false)
                insertGearRow(db, GearTemplate.TOADKING_MANTLE, 3, false)
                for (b in GuardianBoss.entries) {
                    db.execSQL("INSERT OR REPLACE INTO boss_logs (boss, kills_normal, kills_fierce, kills_ascended, kills_mythic, best_time_ms, dry_streak, unique_unlocked) VALUES (?, 5, 4, 3, 1, 9800, 0, 1)", arrayOf<Any?>(b.name))
                }
            }
        }
        val gearRank = when (preset) {
            GamePhasePreset.EARLY -> 0
            GamePhasePreset.MID -> 2
            GamePhasePreset.LATE -> 3
            GamePhasePreset.ENDGAME -> 5
        }
        if (gearRank > 0) {
            for (g in ForageGear.entries) {
                db.execSQL("INSERT OR REPLACE INTO forage_gear (code, rank) VALUES (?, ?)", arrayOf<Any?>(g.name, gearRank))
            }
        }
        val presetChapters = when (preset) {
            GamePhasePreset.EARLY -> emptyList()
            GamePhasePreset.MID -> listOf(SanctuaryChapter.CH1_COTTAGE, SanctuaryChapter.CH2_HOLLOW)
            GamePhasePreset.LATE -> listOf(SanctuaryChapter.CH1_COTTAGE, SanctuaryChapter.CH2_HOLLOW, SanctuaryChapter.CH3_ALTAR, SanctuaryChapter.CH4_HARBOR)
            GamePhasePreset.ENDGAME -> SanctuaryChapter.entries.toList()
        }
        for (ch in presetChapters) {
            db.insertOrThrow("claimed_chapters", null, ContentValues().apply {
                put("code", ch.name)
                put("claimed_ms", nowWall)
            })
        }
        val presetXp = SkillMath.xpForLevel(targetSkillLv)
        for (s in SkillType.entries) {
            db.execSQL(
                "INSERT OR REPLACE INTO skill_xp (skill, xp) VALUES (?, ?)",
                arrayOf<Any?>(s.name, presetXp)
            )
        }
        appendLedger(db, nowWall, LedgerTxType.STARTER_GRANT, coins, shards, "preset-${preset.name}")
        putCommodityQty(db, CommodityType.BAIT_TICKET, baits)
        putCommodityQty(db, CommodityType.CATNIP_SHARD, shards)
        putCommodityQty(db, CommodityType.FUSION_CATALYST, catalysts)

        for (toy in toys) {
            db.insertOrThrow("owned_toys", null, ContentValues().apply {
                put("code", toy.name)
                put("purchased_ms", nowWall)
            })
        }

        val cap = GameMath.habitatCapacity(toys.size, extraSlots)
        rarities.forEachIndexed { idx, r ->
            val traits = CatGenerator.findSeedMeetingRarity(seedBase + idx * 131L, r, r)
            val inHab = idx < cap
            insertCatRow(db, traits.canonicalSeed, traits.rawSeed, traits.displayName, nowWall, CatOrigin.SCOUT.label, inHabitat = inHab, isSandbox = false)
            stampCatdex(db, traits.catdexKey, traits.canonicalSeed, nowWall)
        }

        val targetStamps = when (preset) {
            GamePhasePreset.EARLY -> 2
            GamePhasePreset.MID -> 14
            GamePhasePreset.LATE -> 26
            GamePhasePreset.ENDGAME -> 35
        }
        var stampCursor = 0
        outer@ for (r in Rarity.entries) {
            for (pat in CoatPattern.entries) {
                if (queryStampCount(db) >= targetStamps) break@outer
                val key = "${r.name}:${pat.name}"
                val dummyTraits = CatGenerator.findSeedMeetingRarity(seedBase + 50_000L + stampCursor++, r, r)
                stampCatdex(db, key, dummyTraits.canonicalSeed, nowWall)
            }
        }

        val questDone = preset != GamePhasePreset.EARLY
        for (q in StarterQuest.entries) {
            db.insertOrThrow("starter_quests", null, ContentValues().apply {
                put("code", q.name)
                put("completed", if (questDone) 1 else 0)
                put("claimed", if (questDone) 1 else 0)
            })
        }
    }

    /** Playtester Toolkit: mints a real cat of any exact rarity for testing fusion/market/visuals. */
    fun mintRarityPlaytest(rarity: Rarity): Result<MintedCatOutcome> = inTx { db ->
        val wallet = readWallet(db)
        val nowWall = System.currentTimeMillis()
        val nextEntropy = SplitMix64.mix64(wallet.entropyCursor xor System.nanoTime())
        val traits = CatGenerator.findSeedMeetingRarity(nextEntropy, rarity, rarity)
        val putInHab = hasHabitatSpace(db, wallet.extraHabitatSlots)
        val id = insertCatRow(
            db, traits.canonicalSeed, traits.rawSeed, traits.displayName,
            nowWall, "Playtest", inHabitat = putInHab, isSandbox = false
        )
        db.execSQL("UPDATE wallet_state SET entropy_cursor = ?, last_scouted_cat_id = ? WHERE id = 1", arrayOf<Any?>(nextEntropy, id))
        val isNew = stampCatdex(db, traits.catdexKey, traits.canonicalSeed, nowWall)
        MintedCatOutcome(CatEntity(id, traits.canonicalSeed, traits, traits.displayName, nowWall, "Playtest", false, putInHab, false), isNew)
    }

    /** Playtester Toolkit: backdates last_wall_ms & last_elapsed_ms to test Offline Progression reports. */
    fun simulateOfflineWarp(minutes: Int): Result<Unit> = inTx { db ->
        val deltaMs = minutes.coerceIn(1, 1_440).toLong() * 60_000L
        db.execSQL(
            "UPDATE wallet_state SET last_wall_ms = last_wall_ms - ?, last_elapsed_ms = CASE WHEN last_elapsed_ms > ? THEN last_elapsed_ms - ? ELSE 1 END WHERE id = 1",
            arrayOf<Any?>(deltaMs, deltaMs, deltaMs)
        )
    }

    fun setThemeMode(mode: ThemeMode): Result<Unit> = inTx { db ->
        db.execSQL("UPDATE wallet_state SET theme_mode = ? WHERE id = 1", arrayOf(mode.name))
    }

    fun setSelectedBiome(biome: ForageBiome): Result<Unit> = inTx { db ->
        val lv = getSkillLevel(db, SkillType.FORAGING)
        if (lv < biome.reqForagingLevel) {
            throw IllegalStateException("Requires Foraging Lv ${biome.reqForagingLevel}")
        }
        db.execSQL("UPDATE wallet_state SET selected_biome = ? WHERE id = 1", arrayOf(biome.name))
    }

    fun toggleSoundMuted(): Result<Boolean> = inTx { db ->
        val wallet = readWallet(db)
        val next = !wallet.soundMuted
        db.execSQL("UPDATE wallet_state SET sound_muted = ? WHERE id = 1", arrayOf(if (next) 1 else 0))
        next
    }

    fun setTutorialStagePlaytest(stage: Int): Result<Unit> = inTx { db ->
        db.execSQL("UPDATE wallet_state SET tutorial_stage = ? WHERE id = 1", arrayOf(stage.coerceIn(0, 4)))
    }

    fun boostAllSkillsPlaytest(levelsToAdd: Int = 2): Result<Unit> = inTx { db ->
        val xpMap = querySkillXp(db)
        for (s in SkillType.entries) {
            val curLv = SkillMath.levelForXp(xpMap[s] ?: 0L)
            val nextLv = (curLv + levelsToAdd).coerceAtMost(SkillMath.MAX_LEVEL)
            val nextXp = maxOf(xpMap[s] ?: 0L, SkillMath.xpForLevel(nextLv))
            db.execSQL(
                "INSERT OR REPLACE INTO skill_xp (skill, xp) VALUES (?, ?)",
                arrayOf<Any?>(s.name, nextXp)
            )
        }
        val careLv = getSkillLevel(db, SkillType.CARETAKING)
        val maxStam = SkillMath.maxForageStamina(queryClaimedChapters(db))
        db.execSQL(
            "UPDATE wallet_state SET forage_stamina = ?, purr_energy = ? WHERE id = 1",
            arrayOf(maxStam, SkillMath.maxPurrHearts(careLv))
        )
    }

    /** Completes an active 2D Forage Expedition with hazards, AFK guard, Gear/Food/Rarity bonuses & Dust drops. */
    fun completeForageRun(
        biome: ForageBiome,
        nodesHit: Int,
        maxCombo: Int,
        bossDamagePct: Int = 0,
        bossCalmed: Boolean = false,
        hazardsHit: Int = 0
    ): Result<ForageExpeditionResult> = inTx { db ->
        val wallet = readWallet(db)
        val foragingLv = getSkillLevel(db, SkillType.FORAGING)
        if (foragingLv < biome.reqForagingLevel) {
            throw IllegalStateException("Unlock ${biome.displayName} at Foraging Lv ${biome.reqForagingLevel}")
        }
        if (wallet.forageStamina < biome.staminaCost) {
            throw IllegalStateException("Low Stamina (${wallet.forageStamina}/${biome.staminaCost}) — rest or eat a higher meal!")
        }

        val rawHits = nodesHit.coerceIn(0, 32)
        val clampedBossPct = if (bossCalmed) 100 else bossDamagePct.coerceIn(0, 100)
        // Stop zero-effort AFK printing: 0 finds & 0 boss damage yields zero loot!
        if (rawHits == 0 && clampedBossPct == 0) {
            val boss = GuardianBoss.forBiome(biome)
            db.execSQL(
                "UPDATE wallet_state SET forage_stamina = ? WHERE id = 1",
                arrayOf((wallet.forageStamina - 1).coerceAtLeast(0))
            )
            return@inTx ForageExpeditionResult(
                biome = biome, nodesHit = 0, hazardsHit = hazardsHit, maxCombo = 0,
                coinsEarned = 0L, shardsEarned = 0L, dustEarned = 0L, baitEarned = 0L,
                catalystsEarned = 0L, xpEarned = 0L, bossName = boss.bossName,
                bossCalmed = false, bossDamagePct = 0, retreated = true
            )
        }

        val hits = rawHits
        val combo = maxCombo.coerceIn(0, 25)
        val loadout = GearMath.summarizeLoadout(queryGearInventory(db))
        val g = loadout.totalStats
        val activeFood = if (wallet.foodRemainingMin > 0) wallet.activeFood?.let { runCatching { FoodTier.valueOf(it) }.getOrNull() } else null
        val boss = GuardianBoss.forBiome(biome)
        val cats = queryCats(db)
        val leadCat = cats.filter { !it.isListed && !it.isSandbox && it.inHabitat }
            .maxByOrNull { it.traits.rarity.ordinal * 1_000L + it.traits.baseYieldPerMin }
        val rarityBonusBps = (leadCat?.traits?.rarity?.forageBonusPct ?: 0) * 100L
        val comboBonusBps = combo * 650L
        val gearLootBps = g.lootBonusBps.toLong()
        val skillLootBps = when {
            foragingLv >= 50 -> 3_500L
            foragingLv >= 20 -> 1_500L
            else -> 0L
        }
        val ascLootBps = wallet.ascensionStars.toLong() * 2_000L
        val incenseActive = wallet.incenseCharges > 0
        val incenseLootBps = if (incenseActive) 3_500L else 0L
        val bossPartialBps = clampedBossPct * 20L
        val totalMultBps = 10_000L + rarityBonusBps + comboBonusBps + gearLootBps + skillLootBps + ascLootBps + incenseLootBps + bossPartialBps

        var coinsEarned = ((hits.toLong() * biome.baseCoinsPerNode * totalMultBps) / 10_000L)
        val xpBonusPct = 100L + (g.xpBonusBps / 100L) + (activeFood?.xpBonusPct ?: 0).toLong() +
            (if (foragingLv >= 40) 25L else 0L)
        var xpEarned = ((hits.toLong() * biome.xpPerNode + combo * 4L) * xpBonusPct) / 100L

        val nowWall = System.currentTimeMillis()
        val nextEntropy = SplitMix64.mix64(wallet.entropyCursor xor nowWall xor (hits.toLong() * 31L))
        val rng = SplitMix64(nextEntropy)
        val luckBonus = (activeFood?.rarityLuckBps ?: 0) + (g.uniqueLuckBps / 2) + (if (incenseActive) 800 else 0)

        var shardsEarned = 0L
        var baitEarned = 0L
        var catalystsEarned = 0L
        var dustEarned = (hits.toLong() * (1L + biome.ordinal.toLong()))
        if (incenseActive) dustEarned = (dustEarned * 135L) / 100L
        var rolledStray = false
        val catalystChanceBps = when (biome) {
            ForageBiome.SUNLIT_MEADOW -> 0
            ForageBiome.MOSSY_HOLLOW -> 300
            ForageBiome.MOONLIT_WHARF -> 650
            ForageBiome.ASTRAL_CANOPY -> 1_100
        }
        for (i in 0 until hits) {
            if (rng.nextChanceBps(biome.shardChanceBps + luckBonus / 3)) shardsEarned++
            if (rng.nextChanceBps(biome.baitChanceBps + luckBonus / 4)) baitEarned++
            if (catalystChanceBps > 0 && rng.nextChanceBps(catalystChanceBps)) catalystsEarned++
            if (!rolledStray && rng.nextChanceBps(biome.catChanceBps + (if (bossCalmed) 400 else 0))) rolledStray = true
        }
        if (bossCalmed) {
            coinsEarned += boss.bonusCoins
            shardsEarned += boss.bonusShards
            baitEarned += boss.bonusBait
            catalystsEarned += boss.bonusCatalysts
            dustEarned += 6L + biome.ordinal.toLong() * 6L
            xpEarned += boss.bonusXp
        }
        if (wallet.tutorialStage == 2 && baitEarned == 0L) {
            baitEarned = 1L
        }

        var strayCat: CatEntity? = null
        if (rolledStray) {
            val minRarity = when (biome) {
                ForageBiome.SUNLIT_MEADOW -> Rarity.COMMON
                ForageBiome.MOSSY_HOLLOW -> Rarity.UNCOMMON
                ForageBiome.MOONLIT_WHARF -> Rarity.RARE
                ForageBiome.ASTRAL_CANOPY -> Rarity.RARE
            }
            val strayTraits = CatGenerator.findSeedMeetingRarity(SplitMix64.mix64(nextEntropy + 777L), minRarity)
            val putInHab = hasHabitatSpace(db, wallet.extraHabitatSlots)
            val cid = insertCatRow(
                db, strayTraits.canonicalSeed, strayTraits.rawSeed, strayTraits.displayName,
                nowWall, CatOrigin.SCOUT.label, inHabitat = putInHab, isSandbox = false
            )
            stampCatdex(db, strayTraits.catdexKey, strayTraits.canonicalSeed, nowWall)
            strayCat = CatEntity(cid, strayTraits.canonicalSeed, strayTraits, strayTraits.displayName, nowWall, CatOrigin.SCOUT.label, false, putInHab, false)
        }

        val newShards = wallet.shards + shardsEarned
        val nextStage = if (wallet.tutorialStage == 2) 3 else wallet.tutorialStage
        val nextIncense = if (incenseActive) (wallet.incenseCharges - 1).coerceAtLeast(0) else 0
        db.execSQL(
            "UPDATE wallet_state SET coins = ?, shards = ?, essence_dust = essence_dust + ?, forage_stamina = ?, incense_charges = ?, entropy_cursor = ?, tutorial_stage = ?, selected_biome = ?, bosses_calmed = bosses_calmed + ? WHERE id = 1",
            arrayOf<Any?>(
                wallet.coins + coinsEarned,
                newShards,
                dustEarned,
                (wallet.forageStamina - biome.staminaCost).coerceAtLeast(0),
                nextIncense,
                nextEntropy,
                nextStage,
                biome.name,
                if (bossCalmed) 1 else 0
            )
        )
        if (shardsEarned > 0L) putCommodityQty(db, CommodityType.CATNIP_SHARD, newShards)
        if (baitEarned > 0L) putCommodityQty(db, CommodityType.BAIT_TICKET, getCommodityQty(db, CommodityType.BAIT_TICKET) + baitEarned)
        if (catalystsEarned > 0L) putCommodityQty(db, CommodityType.FUSION_CATALYST, getCommodityQty(db, CommodityType.FUSION_CATALYST) + catalystsEarned)
        advanceContracts(db, ContractKind.FORAGE_RUN, 1)
        if (bossCalmed) advanceContracts(db, ContractKind.BOSS_KILL, 1)
        val leveledUpTo = awardSkillXp(db, SkillType.FORAGING, xpEarned)
        appendLedger(db, nowWall, LedgerTxType.FORAGE_LOOT, coinsEarned, shardsEarned, biome.name)

        ForageExpeditionResult(
            biome = biome, nodesHit = hits, hazardsHit = hazardsHit, maxCombo = combo,
            coinsEarned = coinsEarned, shardsEarned = shardsEarned, dustEarned = dustEarned,
            baitEarned = baitEarned, catalystsEarned = catalystsEarned, xpEarned = xpEarned,
            bossName = boss.bossName, bossCalmed = bossCalmed, bossDamagePct = clampedBossPct,
            foundCat = strayCat, leveledUpTo = leveledUpTo, retreated = false
        )
    }

    // ==================== v2.0 ARMORY GEAR, BOSS ARENA, CONTRACTS & ASCENSION ====================

    fun buyShopGear(template: GearTemplate): Result<OwnedGearItem> = inTx { db ->
        if (!template.isShopItem) {
            throw IllegalStateException("This item must be forged in the Armory")
        }
        val wallet = readWallet(db)
        val foragingLv = getSkillLevel(db, SkillType.FORAGING)
        if (foragingLv < template.tier.reqSkillLevel) {
            throw IllegalStateException("Requires Foraging Lv ${template.tier.reqSkillLevel}")
        }
        if (wallet.coins < template.craftCoins) {
            throw IllegalStateException("Need ${GameMath.formatCoins(template.craftCoins)} Coins")
        }
        if (wallet.shards < template.craftShards) {
            throw IllegalStateException("Need ${template.craftShards} Shards")
        }
        val nowWall = System.currentTimeMillis()
        val newShards = wallet.shards - template.craftShards
        db.execSQL(
            "UPDATE wallet_state SET coins = ?, shards = ? WHERE id = 1",
            arrayOf<Any?>(wallet.coins - template.craftCoins, newShards)
        )
        putCommodityQty(db, CommodityType.CATNIP_SHARD, newShards)
        val inv = queryGearInventory(db)
        val curEquipped = inv.firstOrNull { it.isEquipped && it.template.slot == template.slot }
        val newPower = template.baseStats.powerScore()
        val autoEquip = curEquipped == null || newPower > curEquipped.powerScore()
        if (autoEquip && curEquipped != null) {
            db.execSQL("UPDATE gear_inventory SET is_equipped = 0 WHERE id = ?", arrayOf<Any?>(curEquipped.id))
        }
        val newId = insertGearRow(db, template, 0, equip = autoEquip)
        awardSkillXp(db, SkillType.MERCHANTING, 30L * template.tier.tierNum.toLong())
        advanceContracts(db, ContractKind.CRAFT_OR_TEMPER, 1)
        appendLedger(db, nowWall, LedgerTxType.GEAR_SHOP, -template.craftCoins, -template.craftShards, "shop:${template.name}")
        OwnedGearItem(newId, template, 0, autoEquip)
    }

    fun buyElixir(elixir: ShopElixir): Result<Unit> = inTx { db ->
        val wallet = readWallet(db)
        if (wallet.coins < elixir.costCoins) {
            throw IllegalStateException("Need ${GameMath.formatCoins(elixir.costCoins)} Coins")
        }
        if (wallet.shards < elixir.costShards) {
            throw IllegalStateException("Need ${elixir.costShards} Shards")
        }
        val nowWall = System.currentTimeMillis()
        val newShards = wallet.shards - elixir.costShards
        var newStam = wallet.forageStamina
        var newWhet = wallet.whetstoneCharges
        var newIncense = wallet.incenseCharges
        val maxStam = SkillMath.maxForageStamina(queryClaimedChapters(db))
        when (elixir) {
            ShopElixir.WHETSTONE_TONIC -> newWhet = (newWhet + elixir.chargesGranted).coerceAtMost(15)
            ShopElixir.GILDED_INCENSE -> newIncense = (newIncense + elixir.chargesGranted).coerceAtMost(15)
            ShopElixir.SUNLIT_BREW -> {
                if (newStam >= maxStam) throw IllegalStateException("Stamina is already full ($newStam/$maxStam)!")
                newStam = (newStam + elixir.chargesGranted).coerceAtMost(maxStam)
            }
        }
        db.execSQL(
            "UPDATE wallet_state SET coins = ?, shards = ?, forage_stamina = ?, whetstone_charges = ?, incense_charges = ? WHERE id = 1",
            arrayOf<Any?>(wallet.coins - elixir.costCoins, newShards, newStam, newWhet, newIncense)
        )
        putCommodityQty(db, CommodityType.CATNIP_SHARD, newShards)
        appendLedger(db, nowWall, LedgerTxType.ELIXIR_PURCHASE, -elixir.costCoins, -elixir.costShards, elixir.name)
    }

    fun craftGear(template: GearTemplate): Result<OwnedGearItem> = inTx { db ->
        val wallet = readWallet(db)
        val foragingLv = getSkillLevel(db, SkillType.FORAGING)
        if (foragingLv < template.tier.reqSkillLevel) {
            throw IllegalStateException("Requires Foraging Lv ${template.tier.reqSkillLevel}")
        }
        if (wallet.coins < template.craftCoins) {
            throw IllegalStateException("Need ${GameMath.formatCoins(template.craftCoins)} Coins")
        }
        if (wallet.shards < template.craftShards) {
            throw IllegalStateException("Need ${template.craftShards} Shards")
        }
        if (wallet.essenceDust < template.craftDust) {
            throw IllegalStateException("Need ${template.craftDust} Essence Dust")
        }
        if (wallet.bossTrophies < template.craftTrophies) {
            throw IllegalStateException("Need ${template.craftTrophies} Boss Trophies")
        }
        val nowWall = System.currentTimeMillis()
        val newShards = wallet.shards - template.craftShards
        db.execSQL(
            "UPDATE wallet_state SET coins = ?, shards = ?, essence_dust = ?, boss_trophies = ? WHERE id = 1",
            arrayOf<Any?>(wallet.coins - template.craftCoins, newShards, wallet.essenceDust - template.craftDust, wallet.bossTrophies - template.craftTrophies)
        )
        putCommodityQty(db, CommodityType.CATNIP_SHARD, newShards)
        val existingInSlot = queryGearInventory(db).any { it.isEquipped && it.template.slot == template.slot }
        val newId = insertGearRow(db, template, 0, equip = !existingInSlot)
        if (template.isUnique) {
            template.uniqueSource?.let { boss ->
                db.execSQL("INSERT OR IGNORE INTO boss_logs (boss) VALUES (?)", arrayOf<Any?>(boss.name))
                db.execSQL("UPDATE boss_logs SET unique_unlocked = 1 WHERE boss = ?", arrayOf<Any?>(boss.name))
            }
        }
        awardSkillXp(db, SkillType.FORAGING, 35L * template.tier.tierNum.toLong())
        advanceContracts(db, ContractKind.CRAFT_OR_TEMPER, 1)
        appendLedger(db, nowWall, LedgerTxType.GEAR_UPGRADE, -template.craftCoins, -template.craftShards, "craft:${template.name}")
        OwnedGearItem(newId, template, 0, !existingInSlot)
    }

    fun equipGear(gearId: Long): Result<Unit> = inTx { db ->
        val inv = queryGearInventory(db)
        val target = inv.firstOrNull { it.id == gearId } ?: throw IllegalStateException("Gear item not found")
        for (item in inv) {
            if (item.template.slot == target.template.slot && item.isEquipped && item.id != target.id) {
                db.execSQL("UPDATE gear_inventory SET is_equipped = 0 WHERE id = ?", arrayOf<Any?>(item.id))
            }
        }
        db.execSQL("UPDATE gear_inventory SET is_equipped = 1 WHERE id = ?", arrayOf<Any?>(target.id))
    }

    fun autoEquipBest(): Result<Int> = inTx { db ->
        val inv = queryGearInventory(db)
        var changed = 0
        for (slot in GearSlot.entries) {
            val best = inv.filter { it.template.slot == slot }.maxByOrNull { it.powerScore() } ?: continue
            for (item in inv.filter { it.template.slot == slot }) {
                val shouldEquip = item.id == best.id
                if (item.isEquipped != shouldEquip) {
                    db.execSQL("UPDATE gear_inventory SET is_equipped = ? WHERE id = ?", arrayOf<Any?>(if (shouldEquip) 1 else 0, item.id))
                    changed++
                }
            }
        }
        changed
    }

    fun temperGear(gearId: Long): Result<OwnedGearItem> = inTx { db ->
        val item = queryGearInventory(db).firstOrNull { it.id == gearId } ?: throw IllegalStateException("Gear item not found")
        if (item.temperLevel >= GearTemplate.MAX_TEMPER) throw IllegalStateException("Already tempered to +${GearTemplate.MAX_TEMPER}!")
        val wallet = readWallet(db)
        val cCost = item.temperCostCoins()
        val dCost = item.temperCostDust()
        val sCost = item.temperCostShards()
        val tCost = item.temperCostTrophies()
        if (wallet.coins < cCost) throw IllegalStateException("Need ${GameMath.formatCoins(cCost)}c")
        if (wallet.essenceDust < dCost) throw IllegalStateException("Need $dCost Dust")
        if (wallet.shards < sCost) throw IllegalStateException("Need $sCost Shards")
        if (wallet.bossTrophies < tCost) throw IllegalStateException("Need $tCost Boss Trophies")

        val nowWall = System.currentTimeMillis()
        val nextTemper = item.temperLevel + 1
        val newShards = wallet.shards - sCost
        db.execSQL(
            "UPDATE wallet_state SET coins = ?, shards = ?, essence_dust = ?, boss_trophies = ? WHERE id = 1",
            arrayOf<Any?>(wallet.coins - cCost, newShards, wallet.essenceDust - dCost, wallet.bossTrophies - tCost)
        )
        putCommodityQty(db, CommodityType.CATNIP_SHARD, newShards)
        db.execSQL("UPDATE gear_inventory SET temper_level = ? WHERE id = ?", arrayOf<Any?>(nextTemper, item.id))
        awardSkillXp(db, SkillType.FORAGING, 25L * nextTemper.toLong() * item.template.tier.tierNum.toLong())
        advanceContracts(db, ContractKind.CRAFT_OR_TEMPER, 1)
        appendLedger(db, nowWall, LedgerTxType.GEAR_UPGRADE, -cCost, -sCost, "temper:${item.template.name}+$nextTemper")
        item.copy(temperLevel = nextTemper)
    }

    fun salvageGear(gearId: Long): Result<Long> = inTx { db ->
        val item = queryGearInventory(db).firstOrNull { it.id == gearId } ?: throw IllegalStateException("Gear item not found")
        if (item.isEquipped) throw IllegalStateException("Unequip before salvaging")
        val alchemyLv = getSkillLevel(db, SkillType.ALCHEMY)
        val baseDust = item.salvageDustValue()
        val gainedDust = if (alchemyLv >= 20) (baseDust * 125L) / 100L else baseDust
        val coinRefund = item.template.craftCoins / 4L
        val nowWall = System.currentTimeMillis()
        db.delete("gear_inventory", "id = ?", arrayOf(gearId.toString()))
        db.execSQL(
            "UPDATE wallet_state SET coins = coins + ?, essence_dust = essence_dust + ? WHERE id = 1",
            arrayOf<Any?>(coinRefund, gainedDust)
        )
        appendLedger(db, nowWall, LedgerTxType.GEAR_SALVAGE, coinRefund, 0L, "salvage:${item.template.name}")
        gainedDust
    }

    fun setSelectedBossDiff(diff: BossDifficulty): Result<Unit> = inTx { db ->
        db.execSQL("UPDATE wallet_state SET selected_boss_diff = ? WHERE id = 1", arrayOf<Any?>(diff.name))
    }

    fun completeBossFight(
        boss: GuardianBoss,
        difficulty: BossDifficulty,
        victory: Boolean,
        durationMs: Long,
        parries: Int,
        crits: Int,
        maxCombo: Int
    ): Result<BossArenaResult> = inTx { db ->
        val wallet = readWallet(db)
        if (wallet.forageStamina < difficulty.staminaCost) {
            throw IllegalStateException("Need ${difficulty.staminaCost} ⚡ Stamina")
        }
        val logs = queryBossLogs(db)
        val log = logs[boss] ?: BossLogRecord(boss)
        if (!log.isDifficultyUnlocked(difficulty)) {
            throw IllegalStateException("Unlock ${difficulty.displayName} by clearing previous tier ${difficulty.reqPrevClears}×")
        }

        val nowWall = System.currentTimeMillis()
        db.execSQL("INSERT OR IGNORE INTO boss_logs (boss) VALUES (?)", arrayOf<Any?>(boss.name))

        if (!victory) {
            // Cozy defeat safety: zero gear loss, only 1 stamina consumed, helpful hint!
            db.execSQL(
                "UPDATE wallet_state SET forage_stamina = ? WHERE id = 1",
                arrayOf((wallet.forageStamina - 1).coerceAtLeast(0))
            )
            val weak = BossCombatMath.weaknessElement(boss)
            return@inTx BossArenaResult(
                boss = boss, difficulty = difficulty, victory = false,
                durationMs = durationMs, parries = parries, crits = crits, maxCombo = maxCombo,
                coinsEarned = 0L, shardsEarned = 0L, dustEarned = 0L, trophiesEarned = 0L,
                catalystsEarned = 0L, xpEarned = 12L,
                tipText = "Try a ${weak.displayName} cat (+28% DMG), tap PARRY on red rings, or upgrade Armor!"
            )
        }

        val loadout = GearMath.summarizeLoadout(queryGearInventory(db))
        val g = loadout.totalStats
        val cats = queryCats(db)
        val lead = cats.filter { !it.isListed && !it.isSandbox && it.inHabitat }
            .maxByOrNull { it.traits.rarity.ordinal * 1_000L + it.traits.baseYieldPerMin }
        val foragingLv = getSkillLevel(db, SkillType.FORAGING)
        val activeFood = if (wallet.foodRemainingMin > 0) wallet.activeFood?.let { runCatching { FoodTier.valueOf(it) }.getOrNull() } else null

        val nextEntropy = SplitMix64.mix64(wallet.entropyCursor xor nowWall xor durationMs)
        val rng = SplitMix64(nextEntropy)

        val rewardMult = difficulty.rewardMultPct.toLong()
        val ascMult = 100L + wallet.ascensionStars.toLong() * 20L
        val lootBonus = 100L + (g.lootBonusBps / 100L) + (if (foragingLv >= 50) 35L else 0L)
        val isFeatured = BossCombatMath.featuredBoss(wallet.marketTick) == boss
        val featuredMult = if (isFeatured) 150L else 100L
        val incenseActive = wallet.incenseCharges > 0
        val whetstoneActive = wallet.whetstoneCharges > 0
        val incenseMult = if (incenseActive) 135L else 100L
        val coinsEarned = ((((boss.bonusCoins * rewardMult / 100L) * ascMult / 100L) * lootBonus / 100L) * featuredMult / 100L) * incenseMult / 100L + parries * 15L
        val shardsEarned = maxOf(1L, (boss.bonusShards * rewardMult) / 100L)
        val dustEarned = (((10L + boss.ordinal.toLong() * 12L) * (difficulty.ordinal.toLong() + 1L)) * featuredMult / 100L) * incenseMult / 100L
        val trophiesEarned = difficulty.trophyReward
        val catalystsEarned = boss.bonusCatalysts + if (difficulty.ordinal >= BossDifficulty.ASCENDED.ordinal) 1L else 0L
        val xpBonus = 100L + (g.xpBonusBps / 100L) + (activeFood?.xpBonusPct ?: 0).toLong()
        val xpEarned = ((boss.bonusXp * rewardMult) / 100L) * xpBonus / 100L

        val uniqueLuck = g.uniqueLuckBps + (lead?.traits?.rarity?.uniqueDropBonusBps ?: 0) +
            (if (foragingLv >= 30) 1_000 else 0) + wallet.ascensionStars * 500 + (if (incenseActive) 800 else 0)
        val dropChance = BossCombatMath.uniqueDropChanceBps(difficulty, uniqueLuck, log.dryStreak)
        var droppedUnique: GearTemplate? = null
        var nextDry = log.dryStreak + 1
        if (rng.nextChanceBps(dropChance)) {
            val uniq = GearTemplate.uniqueForBoss(boss)
            val alreadyEquipped = queryGearInventory(db).any { it.isEquipped && it.template.slot == uniq.slot }
            insertGearRow(db, uniq, 0, equip = !alreadyEquipped)
            droppedUnique = uniq
            nextDry = 0
        }

        val colName = when (difficulty) {
            BossDifficulty.NORMAL -> "kills_normal"
            BossDifficulty.FIERCE -> "kills_fierce"
            BossDifficulty.ASCENDED -> "kills_ascended"
            BossDifficulty.MYTHIC -> "kills_mythic"
            BossDifficulty.SOVEREIGN -> "kills_sovereign"
        }
        val isNewPb = log.bestTimeMs == 0L || durationMs < log.bestTimeMs
        val newBest = if (isNewPb) durationMs else log.bestTimeMs
        val unlockedFlag = if (log.uniqueUnlocked || droppedUnique != null) 1 else 0
        db.execSQL(
            "UPDATE boss_logs SET $colName = $colName + 1, best_time_ms = ?, dry_streak = ?, unique_unlocked = ? WHERE boss = ?",
            arrayOf<Any?>(newBest, nextDry, unlockedFlag, boss.name)
        )

        val newShards = wallet.shards + shardsEarned
        val nextWhet = if (whetstoneActive) (wallet.whetstoneCharges - 1).coerceAtLeast(0) else 0
        val nextIncense = if (incenseActive) (wallet.incenseCharges - 1).coerceAtLeast(0) else 0
        db.execSQL(
            "UPDATE wallet_state SET coins = ?, shards = ?, essence_dust = essence_dust + ?, boss_trophies = boss_trophies + ?, forage_stamina = ?, whetstone_charges = ?, incense_charges = ?, entropy_cursor = ?, bosses_calmed = bosses_calmed + 1 WHERE id = 1",
            arrayOf<Any?>(
                wallet.coins + coinsEarned, newShards, dustEarned, trophiesEarned,
                (wallet.forageStamina - difficulty.staminaCost).coerceAtLeast(0), nextWhet, nextIncense, nextEntropy
            )
        )
        putCommodityQty(db, CommodityType.CATNIP_SHARD, newShards)
        if (catalystsEarned > 0L) {
            putCommodityQty(db, CommodityType.FUSION_CATALYST, getCommodityQty(db, CommodityType.FUSION_CATALYST) + catalystsEarned)
        }
        advanceContracts(db, ContractKind.BOSS_KILL, 1)
        val leveledUpTo = awardSkillXp(db, SkillType.FORAGING, xpEarned)
        appendLedger(db, nowWall, LedgerTxType.BOSS_LOOT, coinsEarned, shardsEarned, "${boss.name}:${difficulty.name}")

        BossArenaResult(
            boss = boss, difficulty = difficulty, victory = true,
            durationMs = durationMs, parries = parries, crits = crits, maxCombo = maxCombo,
            coinsEarned = coinsEarned, shardsEarned = shardsEarned, dustEarned = dustEarned,
            trophiesEarned = trophiesEarned, catalystsEarned = catalystsEarned,
            xpEarned = xpEarned, droppedUnique = droppedUnique,
            isNewPersonalBest = isNewPb, isFeaturedBounty = isFeatured, leveledUpTo = leveledUpTo
        )
    }

    fun claimContract(slot: Int): Result<GuildContract> = inTx { db ->
        val cur = queryContracts(db).firstOrNull { it.slot == slot } ?: throw IllegalStateException("Contract missing")
        if (!cur.isReady) throw IllegalStateException("Progress ${cur.progress}/${cur.target}")
        val wallet = readWallet(db)
        val merchantLv = getSkillLevel(db, SkillType.MERCHANTING)
        val coinMult = when {
            merchantLv >= 50 -> 130L
            merchantLv >= 20 -> 110L
            else -> 100L
        }
        val coins = (cur.rewardCoins * coinMult) / 100L
        val nowWall = System.currentTimeMillis()
        val newShards = wallet.shards + cur.rewardShards
        db.execSQL(
            "UPDATE wallet_state SET coins = ?, shards = ?, essence_dust = essence_dust + ?, boss_trophies = boss_trophies + ? WHERE id = 1",
            arrayOf<Any?>(wallet.coins + coins, newShards, cur.rewardDust, cur.rewardTrophies)
        )
        putCommodityQty(db, CommodityType.CATNIP_SHARD, newShards)
        awardSkillXp(db, cur.skill, cur.rewardXp)
        appendLedger(db, nowWall, LedgerTxType.CONTRACT_REWARD, coins, cur.rewardShards, "contract-s$slot-t${cur.tier}")

        val nextEntropy = SplitMix64.mix64(wallet.entropyCursor xor nowWall xor (slot.toLong() * 313L))
        db.execSQL("UPDATE wallet_state SET entropy_cursor = ? WHERE id = 1", arrayOf<Any?>(nextEntropy))
        val nextContract = ContractGenerator.generate(slot, cur.tier + 1, nextEntropy)
        upsertContractRow(db, nextContract)
        nextContract
    }

    fun rerollContract(slot: Int): Result<GuildContract> = inTx { db ->
        val cur = queryContracts(db).firstOrNull { it.slot == slot } ?: throw IllegalStateException("Contract missing")
        val wallet = readWallet(db)
        val nextEntropy = SplitMix64.mix64(wallet.entropyCursor xor System.nanoTime() xor slot.toLong())
        db.execSQL("UPDATE wallet_state SET entropy_cursor = ? WHERE id = 1", arrayOf<Any?>(nextEntropy))
        val replacement = ContractGenerator.generate(slot, cur.tier, nextEntropy)
        upsertContractRow(db, replacement)
        replacement
    }

    fun ascendSanctuary(): Result<Int> = inTx { db ->
        val snap = loadSnapshot(includeAudit = false)
        if (!snap.canAscend) {
            val msg = if (snap.ascensionStars == 0) {
                "Complete Chapter VI or defeat an Ascended Boss first!"
            } else {
                "Need ${GameMath.formatCompact(snap.ascensionCoinReq)}c & ${snap.ascensionKillReq} Mythic/Sov kills!"
            }
            throw IllegalStateException(msg)
        }
        val wallet = readWallet(db)
        val nowWall = System.currentTimeMillis()
        val newStars = wallet.ascensionStars + 1
        val keptCoins = 2_400L * newStars.toLong()
        val coinDelta = keptCoins - wallet.coins
        db.execSQL(
            "UPDATE wallet_state SET coins = ?, ascension_stars = ?, forage_stamina = ? WHERE id = 1",
            arrayOf<Any?>(keptCoins, newStars, SkillMath.maxForageStamina(snap.claimedChapters))
        )
        appendLedger(db, nowWall, LedgerTxType.ASCENSION_RESET, coinDelta, 0L, "ascension-star-$newStars")
        newStars
    }

    fun queryRecentLedger(limit: Int = 25): List<LedgerEntry> {
        val list = mutableListOf<LedgerEntry>()
        readableDatabase.rawQuery(
            "SELECT id, timestamp_ms, tx_type, delta_coins, delta_shards, reference_id FROM ledger_entries ORDER BY id DESC LIMIT ?",
            arrayOf(limit.toString())
        ).use { c ->
            while (c.moveToNext()) {
                val tx = runCatching { LedgerTxType.valueOf(c.getString(2)) }.getOrDefault(LedgerTxType.HABITAT_YIELD)
                list.add(LedgerEntry(c.getLong(0), c.getLong(1), tx, c.getLong(3), c.getLong(4), c.getString(5)))
            }
        }
        return list
    }

    private fun <T> inTx(block: (SQLiteDatabase) -> T): Result<T> {
        val db = writableDatabase
        db.beginTransaction()
        return try {
            val out = block(db)
            db.setTransactionSuccessful()
            Result.success(out)
        } catch (t: Throwable) {
            Result.failure(t)
        } finally {
            db.endTransaction()
        }
    }

    private fun querySkillXp(db: SQLiteDatabase): Map<SkillType, Long> {
        val map = SkillType.entries.associateWith { 0L }.toMutableMap()
        runCatching {
            db.rawQuery("SELECT skill, xp FROM skill_xp", null).use { c ->
                while (c.moveToNext()) {
                    val s = runCatching { SkillType.valueOf(c.getString(0)) }.getOrNull()
                    if (s != null) map[s] = c.getLong(1).coerceAtLeast(0L)
                }
            }
        }
        return map
    }

    private fun getSkillLevel(db: SQLiteDatabase, skill: SkillType): Int {
        var xp = 0L
        runCatching {
            db.rawQuery("SELECT xp FROM skill_xp WHERE skill = ?", arrayOf(skill.name)).use { c ->
                if (c.moveToFirst()) xp = c.getLong(0).coerceAtLeast(0L)
            }
        }
        return SkillMath.levelForXp(xp)
    }

    private fun awardSkillXp(db: SQLiteDatabase, skill: SkillType, amount: Long): Int? {
        if (amount <= 0L) return null
        var currentXp = 0L
        db.rawQuery("SELECT xp FROM skill_xp WHERE skill = ?", arrayOf(skill.name)).use { c ->
            if (c.moveToFirst()) currentXp = c.getLong(0).coerceAtLeast(0L)
        }
        val oldLv = SkillMath.levelForXp(currentXp)
        val nextXp = currentXp + amount
        val newLv = SkillMath.levelForXp(nextXp)
        db.execSQL(
            "INSERT OR REPLACE INTO skill_xp (skill, xp) VALUES (?, ?)",
            arrayOf<Any?>(skill.name, nextXp)
        )
        return if (newLv > oldLv) newLv else null
    }

    private data class WalletRow(
        val coins: Long,
        val shards: Long,
        val epicPity: Int,
        val mythicPity: Int,
        val marketTick: Long,
        val entropyCursor: Long,
        val activeFood: String?,
        val foodRemainingMin: Int,
        val extraHabitatSlots: Int,
        val purrEnergy: Int,
        val partyRemainingMin: Int,
        val totalFusions: Int,
        val totalTrades: Int,
        val forageStamina: Int,
        val tutorialStage: Int,
        val selectedBiome: ForageBiome,
        val soundMuted: Boolean,
        val totalScouts: Int,
        val bossesCalmed: Int,
        val essenceDust: Long,
        val bossTrophies: Long,
        val ascensionStars: Int,
        val selectedBossDiff: BossDifficulty,
        val whetstoneCharges: Int,
        val incenseCharges: Int
    )

    private fun readWallet(db: SQLiteDatabase): WalletRow {
        db.rawQuery(
            "SELECT coins, shards, epic_pity, mythic_pity, market_tick, entropy_cursor, active_food, food_remaining_min, extra_habitat_slots, purr_energy, party_remaining_min, total_fusions, total_trades, forage_stamina, tutorial_stage, selected_biome, sound_muted, total_scouts, bosses_calmed, essence_dust, boss_trophies, ascension_stars, selected_boss_diff, whetstone_charges, incense_charges FROM wallet_state WHERE id = 1",
            null
        ).use { c ->
            if (!c.moveToFirst()) throw IllegalStateException("Wallet state missing")
            val biomeStr = c.getString(15)
            val diffStr = c.getString(22)
            return WalletRow(
                coins = c.getLong(0),
                shards = c.getLong(1),
                epicPity = c.getInt(2),
                mythicPity = c.getInt(3),
                marketTick = c.getLong(4),
                entropyCursor = c.getLong(5),
                activeFood = c.getString(6),
                foodRemainingMin = c.getInt(7),
                extraHabitatSlots = c.getInt(8),
                purrEnergy = c.getInt(9),
                partyRemainingMin = c.getInt(10),
                totalFusions = c.getInt(11),
                totalTrades = c.getInt(12),
                forageStamina = c.getInt(13),
                tutorialStage = c.getInt(14),
                selectedBiome = biomeStr?.let { runCatching { ForageBiome.valueOf(it) }.getOrNull() } ?: ForageBiome.SUNLIT_MEADOW,
                soundMuted = c.getInt(16) == 1,
                totalScouts = c.getInt(17),
                bossesCalmed = c.getInt(18),
                essenceDust = c.getLong(19),
                bossTrophies = c.getLong(20),
                ascensionStars = c.getInt(21),
                selectedBossDiff = diffStr?.let { runCatching { BossDifficulty.valueOf(it) }.getOrNull() } ?: BossDifficulty.NORMAL,
                whetstoneCharges = c.getInt(23),
                incenseCharges = c.getInt(24)
            )
        }
    }

    private fun ensureStarterGearAndContracts(db: SQLiteDatabase, entropy: Long) {
        val gearCount = db.rawQuery("SELECT COUNT(*) FROM gear_inventory", null).use { c ->
            if (c.moveToFirst()) c.getInt(0) else 0
        }
        if (gearCount == 0) {
            insertGearRow(db, GearTemplate.TWIG_PAWSTAFF, 0, equip = true)
            insertGearRow(db, GearTemplate.LINEN_CAPE, 0, equip = true)
        }
        val contractCount = db.rawQuery("SELECT COUNT(*) FROM guild_contracts", null).use { c ->
            if (c.moveToFirst()) c.getInt(0) else 0
        }
        if (contractCount == 0) {
            for (slot in 0..2) {
                upsertContractRow(db, ContractGenerator.generate(slot, 1, entropy))
            }
        }
    }

    private fun insertGearRow(db: SQLiteDatabase, template: GearTemplate, temper: Int, equip: Boolean): Long =
        db.insertOrThrow("gear_inventory", null, ContentValues().apply {
            put("template", template.name)
            put("temper_level", temper.coerceIn(0, GearTemplate.MAX_TEMPER))
            put("is_equipped", if (equip) 1 else 0)
        })

    private fun queryGearInventory(db: SQLiteDatabase): List<OwnedGearItem> {
        val list = mutableListOf<OwnedGearItem>()
        runCatching {
            db.rawQuery("SELECT id, template, temper_level, is_equipped FROM gear_inventory ORDER BY id DESC", null).use { c ->
                while (c.moveToNext()) {
                    val tmpl = runCatching { GearTemplate.valueOf(c.getString(1)) }.getOrNull() ?: continue
                    list.add(OwnedGearItem(c.getLong(0), tmpl, c.getInt(2), c.getInt(3) == 1))
                }
            }
        }
        return list
    }

    private fun queryBossLogs(db: SQLiteDatabase): Map<GuardianBoss, BossLogRecord> {
        val map = GuardianBoss.entries.associateWith { BossLogRecord(it) }.toMutableMap()
        runCatching {
            db.rawQuery("SELECT boss, kills_normal, kills_fierce, kills_ascended, kills_mythic, best_time_ms, dry_streak, unique_unlocked, kills_sovereign FROM boss_logs", null).use { c ->
                while (c.moveToNext()) {
                    val b = runCatching { GuardianBoss.valueOf(c.getString(0)) }.getOrNull() ?: continue
                    map[b] = BossLogRecord(
                        boss = b,
                        killsByTier = mapOf(
                            BossDifficulty.NORMAL to c.getInt(1),
                            BossDifficulty.FIERCE to c.getInt(2),
                            BossDifficulty.ASCENDED to c.getInt(3),
                            BossDifficulty.MYTHIC to c.getInt(4),
                            BossDifficulty.SOVEREIGN to c.getInt(8)
                        ),
                        bestTimeMs = c.getLong(5),
                        dryStreak = c.getInt(6),
                        uniqueUnlocked = c.getInt(7) == 1
                    )
                }
            }
        }
        return map
    }

    private fun queryContracts(db: SQLiteDatabase): List<GuildContract> {
        val list = mutableListOf<GuildContract>()
        runCatching {
            db.rawQuery("SELECT slot, kind, title, target, progress, reward_coins, reward_shards, reward_dust, reward_trophies, reward_xp, skill, tier, claimed FROM guild_contracts ORDER BY slot ASC", null).use { c ->
                while (c.moveToNext()) {
                    val kind = runCatching { ContractKind.valueOf(c.getString(1)) }.getOrNull() ?: continue
                    val skill = runCatching { SkillType.valueOf(c.getString(10)) }.getOrDefault(SkillType.FORAGING)
                    list.add(
                        GuildContract(
                            slot = c.getInt(0), kind = kind, title = c.getString(2),
                            target = c.getInt(3), progress = c.getInt(4),
                            rewardCoins = c.getLong(5), rewardShards = c.getLong(6),
                            rewardDust = c.getLong(7), rewardTrophies = c.getLong(8),
                            rewardXp = c.getLong(9), skill = skill,
                            tier = c.getInt(11), claimed = c.getInt(12) == 1
                        )
                    )
                }
            }
        }
        return list
    }

    private fun upsertContractRow(db: SQLiteDatabase, c: GuildContract) {
        db.insertWithOnConflict(
            "guild_contracts",
            null,
            ContentValues().apply {
                put("slot", c.slot)
                put("kind", c.kind.name)
                put("title", c.title)
                put("target", c.target)
                put("progress", c.progress)
                put("reward_coins", c.rewardCoins)
                put("reward_shards", c.rewardShards)
                put("reward_dust", c.rewardDust)
                put("reward_trophies", c.rewardTrophies)
                put("reward_xp", c.rewardXp)
                put("skill", c.skill.name)
                put("tier", c.tier)
                put("claimed", if (c.claimed) 1 else 0)
            },
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    private fun advanceContracts(db: SQLiteDatabase, kind: ContractKind, delta: Int) {
        if (delta <= 0) return
        runCatching {
            db.execSQL(
                "UPDATE guild_contracts SET progress = MIN(target, progress + ?) WHERE kind = ? AND claimed = 0 AND progress < target",
                arrayOf<Any?>(delta, kind.name)
            )
        }
    }

    private fun appendLedger(
        db: SQLiteDatabase,
        timestampMs: Long,
        type: LedgerTxType,
        deltaCoins: Long,
        deltaShards: Long,
        refId: String
    ) {
        db.insertOrThrow("ledger_entries", null, ContentValues().apply {
            put("timestamp_ms", timestampMs)
            put("tx_type", type.name)
            put("delta_coins", deltaCoins)
            put("delta_shards", deltaShards)
            put("reference_id", refId)
        })
    }

    private fun insertCatRow(
        db: SQLiteDatabase,
        canonicalSeed: String,
        rawSeed: Long,
        nickname: String,
        acquiredMs: Long,
        origin: String,
        inHabitat: Boolean = true,
        isSandbox: Boolean = false
    ): Long = db.insertOrThrow("cats", null, ContentValues().apply {
        put("canonical_seed", canonicalSeed)
        put("raw_seed", rawSeed)
        put("nickname", nickname)
        put("acquired_ms", acquiredMs)
        put("origin", origin)
        put("is_listed", 0)
        put("in_habitat", if (inHabitat) 1 else 0)
        put("is_sandbox", if (isSandbox) 1 else 0)
    })

    private fun stampCatdex(db: SQLiteDatabase, key: String, seed: String, nowWall: Long): Boolean {
        val rowId = db.insertWithOnConflict(
            "catdex_stamps",
            null,
            ContentValues().apply {
                put("catdex_key", key)
                put("first_seed", seed)
                put("unlocked_ms", nowWall)
            },
            SQLiteDatabase.CONFLICT_IGNORE
        )
        return rowId != -1L
    }

    private fun hasHabitatSpace(db: SQLiteDatabase, extraSlots: Int): Boolean {
        val cap = GameMath.habitatCapacity(queryToys(db).size, extraSlots)
        var active = 0
        db.rawQuery("SELECT COUNT(*) FROM cats WHERE is_listed = 0 AND is_sandbox = 0 AND in_habitat = 1", null).use { c ->
            if (c.moveToFirst()) active = c.getInt(0)
        }
        return active < cap
    }

    private fun markQuestCompleted(db: SQLiteDatabase, quest: StarterQuest) {
        db.insertWithOnConflict(
            "starter_quests",
            null,
            ContentValues().apply {
                put("code", quest.name)
                put("completed", 1)
                put("claimed", 0)
            },
            SQLiteDatabase.CONFLICT_IGNORE
        )
        db.execSQL("UPDATE starter_quests SET completed = 1 WHERE code = ?", arrayOf<Any?>(quest.name))
    }

    private fun queryQuests(db: SQLiteDatabase): Pair<Set<StarterQuest>, Set<StarterQuest>> {
        val completed = mutableSetOf<StarterQuest>()
        val claimed = mutableSetOf<StarterQuest>()
        db.rawQuery("SELECT code, completed, claimed FROM starter_quests", null).use { c ->
            while (c.moveToNext()) {
                val q = runCatching { StarterQuest.valueOf(c.getString(0)) }.getOrNull() ?: continue
                if (c.getInt(1) == 1) completed.add(q)
                if (c.getInt(2) == 1) claimed.add(q)
            }
        }
        return completed to claimed
    }

    private fun queryClaimedMilestones(db: SQLiteDatabase): Set<Milestone> {
        val claimed = mutableSetOf<Milestone>()
        db.rawQuery("SELECT code FROM claimed_milestones", null).use { c ->
            while (c.moveToNext()) {
                runCatching { Milestone.valueOf(c.getString(0)) }.getOrNull()?.let { claimed.add(it) }
            }
        }
        return claimed
    }

    private fun queryClaimedChapters(db: SQLiteDatabase): Set<SanctuaryChapter> {
        val claimed = mutableSetOf<SanctuaryChapter>()
        runCatching {
            db.rawQuery("SELECT code FROM claimed_chapters", null).use { c ->
                while (c.moveToNext()) {
                    runCatching { SanctuaryChapter.valueOf(c.getString(0)) }.getOrNull()?.let { claimed.add(it) }
                }
            }
        }
        return claimed
    }

    private fun queryForageGear(db: SQLiteDatabase): Map<ForageGear, Int> {
        val map = ForageGear.entries.associateWith { 0 }.toMutableMap()
        runCatching {
            db.rawQuery("SELECT code, rank FROM forage_gear", null).use { c ->
                while (c.moveToNext()) {
                    val g = runCatching { ForageGear.valueOf(c.getString(0)) }.getOrNull()
                    if (g != null) map[g] = c.getInt(1).coerceIn(0, ForageGear.MAX_RANK)
                }
            }
        }
        return map
    }

    private fun getCommodityQty(db: SQLiteDatabase, type: CommodityType): Long {
        db.rawQuery("SELECT qty FROM commodities WHERE code = ?", arrayOf(type.name)).use { c ->
            return if (c.moveToFirst()) c.getLong(0) else 0L
        }
    }

    private fun putCommodityQty(db: SQLiteDatabase, type: CommodityType, qty: Long) {
        db.insertWithOnConflict(
            "commodities",
            null,
            ContentValues().apply {
                put("code", type.name)
                put("qty", qty.coerceAtLeast(0L))
            },
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    private fun insertOrderRow(
        db: SQLiteDatabase,
        commodity: CommodityType,
        side: OrderSide,
        priceCoins: Long,
        quantity: Long,
        remaining: Long,
        ownerName: String,
        isPlayer: Boolean,
        archetype: BotArchetype?,
        status: OrderStatus,
        createdTick: Long
    ) {
        db.insertOrThrow("commodity_orders", null, ContentValues().apply {
            put("commodity", commodity.name)
            put("side", side.name)
            put("price_coins", priceCoins)
            put("quantity", quantity)
            put("remaining", remaining)
            put("owner_name", ownerName)
            put("is_player", if (isPlayer) 1 else 0)
            if (archetype != null) put("archetype", archetype.name)
            put("status", status.name)
            put("created_tick", createdTick)
        })
    }

    private fun queryCats(db: SQLiteDatabase): List<CatEntity> {
        val list = mutableListOf<CatEntity>()
        db.rawQuery("SELECT id, canonical_seed, raw_seed, nickname, acquired_ms, origin, is_listed, in_habitat, is_sandbox FROM cats ORDER BY id DESC", null).use { c ->
            while (c.moveToNext()) {
                val rawSeed = c.getLong(2)
                val traits = CatGenerator.fromRawSeed(rawSeed)
                list.add(
                    CatEntity(
                        id = c.getLong(0),
                        canonicalSeed = c.getString(1),
                        traits = traits,
                        nickname = c.getString(3),
                        acquiredAtMillis = c.getLong(4),
                        origin = c.getString(5),
                        isListed = c.getInt(6) == 1,
                        inHabitat = c.getInt(7) == 1,
                        isSandbox = c.getInt(8) == 1
                    )
                )
            }
        }
        return list
    }

    private fun queryToys(db: SQLiteDatabase): Set<ToyItem> {
        val set = mutableSetOf<ToyItem>()
        db.rawQuery("SELECT code FROM owned_toys", null).use { c ->
            while (c.moveToNext()) runCatching { ToyItem.valueOf(c.getString(0)) }.getOrNull()?.let { set.add(it) }
        }
        return set
    }

    private fun queryStampCount(db: SQLiteDatabase): Int {
        db.rawQuery("SELECT COUNT(*) FROM catdex_stamps", null).use { c ->
            return if (c.moveToFirst()) c.getInt(0) else 0
        }
    }

    private fun queryOrders(db: SQLiteDatabase): List<CommodityOrder> {
        val list = mutableListOf<CommodityOrder>()
        db.rawQuery(
            "SELECT id, commodity, side, price_coins, quantity, remaining, owner_name, is_player, archetype, status, created_tick FROM commodity_orders WHERE status IN ('OPEN','PARTIAL') ORDER BY id DESC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                val comm = runCatching { CommodityType.valueOf(c.getString(1)) }.getOrNull() ?: continue
                val side = runCatching { OrderSide.valueOf(c.getString(2)) }.getOrNull() ?: continue
                val arch = c.getString(8)?.let { runCatching { BotArchetype.valueOf(it) }.getOrNull() }
                val status = runCatching { OrderStatus.valueOf(c.getString(9)) }.getOrDefault(OrderStatus.OPEN)
                list.add(
                    CommodityOrder(
                        c.getLong(0), comm, side, c.getLong(3), c.getLong(4), c.getLong(5),
                        c.getString(6), c.getInt(7) == 1, arch, status, c.getLong(10)
                    )
                )
            }
        }
        return list
    }

    private fun queryListings(db: SQLiteDatabase): List<CatListing> {
        val list = mutableListOf<CatListing>()
        db.rawQuery(
            "SELECT id, cat_entity_id, raw_seed, price_coins, seller_name, is_player, archetype, created_tick, expires_tick FROM cat_listings ORDER BY price_coins ASC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                val catEntityId = if (c.isNull(1)) null else c.getLong(1)
                val traits = CatGenerator.fromRawSeed(c.getLong(2))
                val arch = c.getString(6)?.let { runCatching { BotArchetype.valueOf(it) }.getOrNull() }
                list.add(
                    CatListing(
                        c.getLong(0), catEntityId, traits, c.getLong(3), c.getString(4),
                        c.getInt(5) == 1, arch, c.getLong(7), c.getLong(8)
                    )
                )
            }
        }
        return list
    }

    private fun queryBounties(db: SQLiteDatabase): List<TraitBounty> {
        val list = mutableListOf<TraitBounty>()
        db.rawQuery(
            "SELECT id, buyer_name, is_player, archetype, min_rarity, required_pattern, min_yield, offer_coins, created_tick FROM trait_bounties ORDER BY offer_coins DESC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                val arch = c.getString(3)?.let { runCatching { BotArchetype.valueOf(it) }.getOrNull() }
                val rar = runCatching { Rarity.valueOf(c.getString(4)) }.getOrDefault(Rarity.COMMON)
                val pat = c.getString(5)?.let { runCatching { CoatPattern.valueOf(it) }.getOrNull() }
                list.add(
                    TraitBounty(c.getLong(0), c.getString(1), c.getInt(2) == 1, arch, rar, pat, c.getLong(6), c.getLong(7), c.getLong(8))
                )
            }
        }
        return list
    }

    private fun queryPriceHistory(db: SQLiteDatabase): List<PricePoint> {
        val list = mutableListOf<PricePoint>()
        db.rawQuery(
            "SELECT tick, commodity, price_coins, volume FROM price_history ORDER BY id ASC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                val comm = runCatching { CommodityType.valueOf(c.getString(1)) }.getOrNull() ?: continue
                list.add(PricePoint(c.getLong(0), comm, c.getLong(2), c.getLong(3)))
            }
        }
        return list
    }

    private fun queryEvents(db: SQLiteDatabase): List<TradeEvent> {
        val list = mutableListOf<TradeEvent>()
        db.rawQuery(
            "SELECT id, tick, summary, coins_amount, archetype FROM trade_events ORDER BY id DESC LIMIT 20",
            null
        ).use { c ->
            while (c.moveToNext()) {
                val arch = c.getString(4)?.let { runCatching { BotArchetype.valueOf(it) }.getOrNull() }
                list.add(TradeEvent(c.getLong(0), c.getLong(1), c.getString(2), c.getLong(3), arch))
            }
        }
        return list
    }

    private fun computeLedgerAudit(db: SQLiteDatabase, actualCoins: Long, actualShards: Long): LedgerAudit {
        var sumCoins = 0L
        var sumShards = 0L
        var count = 0L
        db.rawQuery("SELECT COALESCE(SUM(delta_coins),0), COALESCE(SUM(delta_shards),0), COUNT(*) FROM ledger_entries", null).use { c ->
            if (c.moveToFirst()) {
                sumCoins = c.getLong(0)
                sumShards = c.getLong(1)
                count = c.getLong(2)
            }
        }
        return LedgerAudit(
            ledgerCoinSum = sumCoins,
            actualCoins = actualCoins,
            ledgerShardSum = sumShards,
            actualShards = actualShards,
            entryCount = count,
            isBalanced = (sumCoins == actualCoins && sumShards == actualShards)
        )
    }

    private fun computeMetrics(db: SQLiteDatabase, totalFusions: Int, totalCatsBurned: Int): FaucetSinkMetrics {
        var faucet = 0L
        var sink = 0L
        var tax = 0L
        db.rawQuery("SELECT tx_type, COALESCE(SUM(delta_coins),0) FROM ledger_entries GROUP BY tx_type", null).use { c ->
            while (c.moveToNext()) {
                val tx = runCatching { LedgerTxType.valueOf(c.getString(0)) }.getOrNull() ?: continue
                val sum = c.getLong(1)
                if (tx.isFaucet && sum > 0L) faucet += sum
                if (tx.isSink && sum < 0L) sink += -sum
                if (tx == LedgerTxType.MARKET_TAX_BURN && sum < 0L) tax += -sum
            }
        }
        val ratioBps = if (faucet > 0L) ((sink * 10_000L) / faucet).toInt().coerceIn(0, 99_999) else 0
        return FaucetSinkMetrics(
            totalFaucetCoins = faucet,
            totalSinkCoins = sink,
            totalTaxBurned = tax,
            netCoinsCreated = faucet - sink,
            sinkRatioBps = ratioBps,
            totalFusions = totalFusions,
            totalCatsBurned = totalCatsBurned
        )
    }

    companion object {
        private const val DB_NAME = "seedpaw_v1.db"
        private const val DB_VERSION = 7
    }
}
