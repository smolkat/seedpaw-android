package com.smolkat.seedpaw.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.os.SystemClock
import com.smolkat.seedpaw.core.BotArchetype
import com.smolkat.seedpaw.core.CatEntity
import com.smolkat.seedpaw.core.CatGenerator
import com.smolkat.seedpaw.core.CatListing
import com.smolkat.seedpaw.core.CatOrigin
import com.smolkat.seedpaw.core.CoatPattern
import com.smolkat.seedpaw.core.CommodityOrder
import com.smolkat.seedpaw.core.CommodityType
import com.smolkat.seedpaw.core.FaucetSinkMetrics
import com.smolkat.seedpaw.core.FoodTier
import com.smolkat.seedpaw.core.GameMath
import com.smolkat.seedpaw.core.GameSnapshot
import com.smolkat.seedpaw.core.LedgerAudit
import com.smolkat.seedpaw.core.LedgerEntry
import com.smolkat.seedpaw.core.LedgerTxType
import com.smolkat.seedpaw.core.MarketEngine
import com.smolkat.seedpaw.core.MarketFillResult
import com.smolkat.seedpaw.core.OfflineReport
import com.smolkat.seedpaw.core.OrderSide
import com.smolkat.seedpaw.core.OrderStatus
import com.smolkat.seedpaw.core.PassivePerk
import com.smolkat.seedpaw.core.PricePoint
import com.smolkat.seedpaw.core.Rarity
import com.smolkat.seedpaw.core.SeedCodec
import com.smolkat.seedpaw.core.SplitMix64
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
                total_cats_burned INTEGER NOT NULL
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
                is_listed INTEGER NOT NULL DEFAULT 0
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
        // Version 1 schema is initial production release.
    }

    private fun seedInitialWorld(db: SQLiteDatabase) {
        val nowWall = System.currentTimeMillis()
        val nowElapsed = SystemClock.elapsedRealtime()
        val initialEntropy = 0x5EED_CAFE_B0BA_2026L

        val w = ContentValues().apply {
            put("id", 1)
            put("coins", 2_400L)
            put("shards", 3L)
            put("epic_pity", 0)
            put("mythic_pity", 0)
            put("market_tick", 24L)
            put("entropy_cursor", initialEntropy)
            put("active_food", FoodTier.SALMON.name)
            put("food_remaining_min", 75)
            put("last_wall_ms", nowWall)
            put("last_elapsed_ms", nowElapsed)
            put("theme_mode", ThemeMode.DARK.name)
            put("total_fusions", 0)
            put("total_cats_burned", 0)
        }
        db.insertOrThrow("wallet_state", null, w)

        appendLedger(db, nowWall, LedgerTxType.STARTER_GRANT, 2_400L, 3L, "init-world")

        // Initial commodities
        putCommodityQty(db, CommodityType.BAIT_TICKET, 4L)
        putCommodityQty(db, CommodityType.CATNIP_SHARD, 3L)
        putCommodityQty(db, CommodityType.FUSION_CATALYST, 1L)

        // Starter Yarn Ball toy
        db.insertOrThrow("owned_toys", null, ContentValues().apply {
            put("code", ToyItem.YARN_BALL.name)
            put("purchased_ms", nowWall)
        })

        // 3 deterministic starter cats (Common, Uncommon, Rare) so players can immediately enjoy habitat + market
        val starters = listOf(
            CatGenerator.findSeedMeetingRarity(initialEntropy + 11L, Rarity.COMMON, Rarity.COMMON),
            CatGenerator.findSeedMeetingRarity(initialEntropy + 29L, Rarity.UNCOMMON, Rarity.UNCOMMON),
            CatGenerator.findSeedMeetingRarity(initialEntropy + 73L, Rarity.RARE, Rarity.RARE)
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
            Triple(Rarity.COMMON, CoatPattern.TABBY, 140L),
            Triple(Rarity.UNCOMMON, CoatPattern.CALICO, 310L),
            Triple(Rarity.RARE, null, 720L),
            Triple(Rarity.MYTHIC, CoatPattern.TABBY, 7_600L)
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
        lastScouted: CatEntity? = null
    ): GameSnapshot {
        val db = readableDatabase
        var coins = 0L
        var shards = 0L
        var epicPity = 0
        var mythicPity = 0
        var marketTick = 0L
        var activeFood: FoodTier? = null
        var foodRemaining = 0
        var themeMode = ThemeMode.DARK
        var totalFusions = 0
        var totalCatsBurned = 0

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
                themeMode = runCatching { ThemeMode.valueOf(themeStr) }.getOrDefault(ThemeMode.DARK)
                totalFusions = c.getInt(c.getColumnIndexOrThrow("total_fusions"))
                totalCatsBurned = c.getInt(c.getColumnIndexOrThrow("total_cats_burned"))
            }
        }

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
        val audit = computeLedgerAudit(db, coins, shards)
        val metrics = computeMetrics(db, totalFusions, totalCatsBurned)
        val savvyCount = cats.count { !it.isListed && it.traits.perk == PassivePerk.MARKET_SAVVY }

        return GameSnapshot(
            coins = coins,
            shards = shards,
            commodities = commodities,
            cats = cats,
            activeFood = if (foodRemaining > 0) activeFood else null,
            foodRemainingMinutes = foodRemaining.coerceAtLeast(0),
            ownedToys = toys,
            catdexStamps = stamps,
            totalYieldPerMin = GameMath.calculateTotalYieldPerMin(cats, toys, stamps.size, includeOfflineBonus = false),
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
            effectiveTaxBps = GameMath.effectiveMarketTaxBps(savvyCount),
            themeMode = themeMode,
            pendingOfflineReport = pendingOffline,
            lastScoutedCat = lastScouted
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
            entropySeed = entropy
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

        db.execSQL(
            "UPDATE wallet_state SET coins = ?, shards = ?, food_remaining_min = ?, active_food = ?, last_wall_ms = ?, last_elapsed_ms = ? WHERE id = 1",
            arrayOf(newCoins, newShards, newFoodMin, if (newFoodMin > 0) wallet.activeFood else null, nowWall, nowElapsed)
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
    fun collectLiveHabitatTick(): Result<Long> = inTx { db ->
        val nowWall = System.currentTimeMillis()
        val nowElapsed = SystemClock.elapsedRealtime()
        val wallet = readWallet(db)
        val cats = queryCats(db)
        val toys = queryToys(db)
        val stampCount = queryStampCount(db)
        val ypm = GameMath.calculateTotalYieldPerMin(cats, toys, stampCount, includeOfflineBonus = false)
        val fedBonus = if (wallet.foodRemainingMin > 0 && wallet.activeFood != null) (ypm * 25L) / 100L else 0L
        val earned = (ypm + fedBonus).coerceAtLeast(1L)
        val newFoodMin = (wallet.foodRemainingMin - 1).coerceAtLeast(0)
        val newCoins = wallet.coins + earned

        db.execSQL(
            "UPDATE wallet_state SET coins = ?, food_remaining_min = ?, active_food = ?, last_wall_ms = ?, last_elapsed_ms = ? WHERE id = 1",
            arrayOf(newCoins, newFoodMin, if (newFoodMin > 0) wallet.activeFood else null, nowWall, nowElapsed)
        )
        appendLedger(db, nowWall, LedgerTxType.HABITAT_YIELD, earned, 0L, "hab-tick")
        earned
    }

    fun refillFood(tier: FoodTier): Result<Unit> = inTx { db ->
        val wallet = readWallet(db)
        if (wallet.coins < tier.costCoins) {
            throw IllegalStateException("Need ${GameMath.formatCoins(tier.costCoins)} Coins")
        }
        val nowWall = System.currentTimeMillis()
        db.execSQL(
            "UPDATE wallet_state SET coins = ?, active_food = ?, food_remaining_min = ? WHERE id = 1",
            arrayOf(wallet.coins - tier.costCoins, tier.name, tier.durationMinutes)
        )
        appendLedger(db, nowWall, LedgerTxType.FOOD_PURCHASE, -tier.costCoins, 0L, tier.name)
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
            arrayOf(wallet.coins - toy.costCoins, newShards)
        )
        putCommodityQty(db, CommodityType.CATNIP_SHARD, newShards)
        db.insertOrThrow("owned_toys", null, ContentValues().apply {
            put("code", toy.name)
            put("purchased_ms", nowWall)
        })
        appendLedger(db, nowWall, LedgerTxType.TOY_PURCHASE, -toy.costCoins, -toy.costShards, toy.name)
    }

    /** Executes an atomic pity-aware deterministic scout roll using Bait Ticket or Fish Coins. */
    fun scoutCat(useBaitTicket: Boolean): Result<CatEntity> = inTx { db ->
        val wallet = readWallet(db)
        val nowWall = System.currentTimeMillis()
        val coinCost = if (useBaitTicket) 0L else GameMath.SCOUT_COIN_COST
        if (useBaitTicket) {
            val baitQty = getCommodityQty(db, CommodityType.BAIT_TICKET)
            if (baitQty < 1L) throw IllegalStateException("No Bait Tickets left")
            putCommodityQty(db, CommodityType.BAIT_TICKET, baitQty - 1L)
        } else {
            if (wallet.coins < coinCost) {
                throw IllegalStateException("Need ${GameMath.formatCoins(coinCost)} Coins to scout")
            }
        }

        val nextEpic = wallet.epicPity + 1
        val nextMythic = wallet.mythicPity + 1
        val nextEntropy = SplitMix64.mix64(wallet.entropyCursor + 0x9E3779B97F4A7C15uL.toLong())
        val pityFloor = CatGenerator.requiredPityMinRarity(nextEpic, nextMythic)

        val traits = if (pityFloor != null) {
            CatGenerator.findSeedMeetingRarity(nextEntropy, pityFloor)
        } else {
            val rng = SplitMix64(nextEntropy)
            CatGenerator.fromRawSeed(rng.nextLong())
        }

        val updatedEpicPity = if (traits.rarity.ordinal >= Rarity.EPIC.ordinal) 0 else nextEpic
        val updatedMythicPity = if (traits.rarity.ordinal >= Rarity.MYTHIC.ordinal) 0 else nextMythic
        val bonusShards = traits.rarity.shardBonus
        val newCoins = wallet.coins - coinCost
        val newShards = wallet.shards + bonusShards

        db.execSQL(
            "UPDATE wallet_state SET coins = ?, shards = ?, epic_pity = ?, mythic_pity = ?, entropy_cursor = ? WHERE id = 1",
            arrayOf(newCoins, newShards, updatedEpicPity, updatedMythicPity, nextEntropy)
        )
        putCommodityQty(db, CommodityType.CATNIP_SHARD, newShards)

        val id = insertCatRow(db, traits.canonicalSeed, traits.rawSeed, traits.displayName, nowWall, CatOrigin.SCOUT.label)
        stampCatdex(db, traits.catdexKey, traits.canonicalSeed, nowWall)
        appendLedger(
            db, nowWall, LedgerTxType.SCOUT_COST,
            -coinCost, bonusShards, traits.canonicalSeed
        )
        CatEntity(id, traits.canonicalSeed, traits, traits.displayName, nowWall, CatOrigin.SCOUT.label, false)
    }

    /**
     * Imports & verifies a canonical CAT-V1-... seed strictly as a Catdex preview/sandbox clone
     * or validates it cleanly without altering economy balances.
     */
    fun importCatSeedSandbox(rawInput: String): Result<CatEntity> = inTx { db ->
        val rawSeed = SeedCodec.parse(rawInput).getOrThrow()
        val traits = CatGenerator.fromRawSeed(rawSeed)
        val nowWall = System.currentTimeMillis()
        val id = insertCatRow(db, traits.canonicalSeed, traits.rawSeed, traits.displayName, nowWall, CatOrigin.IMPORT.label)
        stampCatdex(db, traits.catdexKey, traits.canonicalSeed, nowWall)
        CatEntity(id, traits.canonicalSeed, traits, traits.displayName, nowWall, CatOrigin.IMPORT.label, false)
    }

    /**
     * Sanctuary Fusion Sink: permanently retires 3 unlisted cats of identical rarity
     * to mint 1 self-contained cat seed of the next higher rarity tier.
     */
    fun fuseThreeCats(catIds: List<Long>, useCatalyst: Boolean): Result<CatEntity> = inTx { db ->
        if (catIds.size != 3 || catIds.toSet().size != 3) {
            throw IllegalArgumentException("Select exactly 3 distinct cats to fuse")
        }
        val allCats = queryCats(db)
        val selected = catIds.map { id ->
            allCats.firstOrNull { it.id == id }
                ?: throw IllegalStateException("Selected cat #$id not found")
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
        val alchemistCount = allCats.count { !it.isListed && it.traits.perk == PassivePerk.ALCHEMIST }
        val catalystQty = getCommodityQty(db, CommodityType.FUSION_CATALYST)
        val actuallyUseCatalyst = useCatalyst && catalystQty > 0L
        val cost = GameMath.calculateFusionCost(rarity, alchemistCount, actuallyUseCatalyst)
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

        // Permanently retire (burn) the 3 input cats
        for (cat in selected) {
            db.delete("cats", "id = ?", arrayOf(cat.id.toString()))
        }
        if (actuallyUseCatalyst) {
            putCommodityQty(db, CommodityType.FUSION_CATALYST, catalystQty - 1L)
        }
        db.execSQL(
            "UPDATE wallet_state SET coins = ?, entropy_cursor = ?, total_fusions = total_fusions + 1, total_cats_burned = total_cats_burned + 3 WHERE id = 1",
            arrayOf(wallet.coins - cost, combinedEntropy)
        )

        val id = insertCatRow(db, minted.canonicalSeed, minted.rawSeed, minted.displayName, nowWall, CatOrigin.FUSION.label)
        stampCatdex(db, minted.catdexKey, minted.canonicalSeed, nowWall)
        appendLedger(db, nowWall, LedgerTxType.FUSION_COST, -cost, 0L, minted.canonicalSeed)
        CatEntity(id, minted.canonicalSeed, minted, minted.displayName, nowWall, CatOrigin.FUSION.label, false)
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
        val nowWall = System.currentTimeMillis()
        val savvyCount = queryCats(db).count { !it.isListed && it.traits.perk == PassivePerk.MARKET_SAVVY }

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
            val tax = GameMath.calculateMarketTax(gross, savvyCount)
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
        val nowWall = System.currentTimeMillis()
        var refundCoins = 0L
        var refundShards = 0L
        if (order.side == OrderSide.BUY) {
            val escrow = order.remaining * order.priceCoins
            val fee = GameMath.calculateCancelFee(escrow)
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
        if (cat.isListed) throw IllegalStateException("Cat is already listed")
        val wallet = readWallet(db)
        val nowWall = System.currentTimeMillis()
        val savvyCount = cats.count { !it.isListed && it.traits.perk == PassivePerk.MARKET_SAVVY }

        // Check for instant matching Trait Bounty paying >= ask price
        val matchingBounty = queryBounties(db)
            .filter { !it.isPlayer && it.offerCoins >= priceCoins && MarketEngine.matchesBounty(cat.traits, it) }
            .maxByOrNull { it.offerCoins }

        if (matchingBounty != null) {
            val tax = GameMath.calculateMarketTax(matchingBounty.offerCoins, savvyCount)
            val net = (matchingBounty.offerCoins - tax).coerceAtLeast(0L)
            db.delete("cats", "id = ?", arrayOf(cat.id.toString()))
            db.delete("trait_bounties", "id = ?", arrayOf(matchingBounty.id.toString()))
            db.execSQL("UPDATE wallet_state SET coins = ? WHERE id = 1", arrayOf(wallet.coins + net))
            appendLedger(db, nowWall, LedgerTxType.BOUNTY_FILL, matchingBounty.offerCoins, 0L, cat.canonicalSeed)
            appendLedger(db, nowWall, LedgerTxType.MARKET_TAX_BURN, -tax, 0L, "bounty-tax-${matchingBounty.id}")
            db.insertOrThrow("trade_events", null, ContentValues().apply {
                put("tick", wallet.marketTick)
                put("summary", "Auto-filled bounty! Sold ${cat.traits.displayName} for ${GameMath.formatCoins(matchingBounty.offerCoins)}")
                put("coins_amount", matchingBounty.offerCoins)
                put("archetype", matchingBounty.archetype?.name)
            })
            return@inTx matchingBounty.offerCoins
        }

        db.execSQL("UPDATE cats SET is_listed = 1 WHERE id = ?", arrayOf(cat.id))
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
        val fee = GameMath.calculateCancelFee(listing.priceCoins).coerceAtMost(wallet.coins)
        val nowWall = System.currentTimeMillis()
        listing.catEntityId?.let { catId ->
            db.execSQL("UPDATE cats SET is_listed = 0 WHERE id = ?", arrayOf(catId))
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
        db.execSQL("UPDATE wallet_state SET coins = ? WHERE id = 1", arrayOf(wallet.coins - listing.priceCoins))
        db.delete("cat_listings", "id = ?", arrayOf(listingId.toString()))
        val id = insertCatRow(db, listing.traits.canonicalSeed, listing.traits.rawSeed, listing.traits.displayName, nowWall, CatOrigin.MARKET.label)
        stampCatdex(db, listing.traits.catdexKey, listing.traits.canonicalSeed, nowWall)
        appendLedger(db, nowWall, LedgerTxType.MARKET_BUY, -listing.priceCoins, 0L, listing.traits.canonicalSeed)
        db.insertOrThrow("trade_events", null, ContentValues().apply {
            put("tick", wallet.marketTick)
            put("summary", "Bought ${listing.traits.displayName} (${listing.traits.rarity.displayName})")
            put("coins_amount", listing.priceCoins)
            put("archetype", listing.archetype?.name)
        })
        CatEntity(id, listing.traits.canonicalSeed, listing.traits, listing.traits.displayName, nowWall, CatOrigin.MARKET.label, false)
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
            db.delete("cat_listings", "id = ?", arrayOf(matchedListing.id.toString()))
            db.delete("trait_bounties", "id = ?", arrayOf(bountyId.toString()))
            if (refund > 0L) {
                db.execSQL("UPDATE wallet_state SET coins = ? WHERE id = 1", arrayOf(wallet.coins - offerCoins + refund))
                appendLedger(db, nowWall, LedgerTxType.BOUNTY_REFUND, refund, 0L, "bounty-surplus-$bountyId")
            }
            insertCatRow(db, matchedListing.traits.canonicalSeed, matchedListing.traits.rawSeed, matchedListing.traits.displayName, nowWall, CatOrigin.MARKET.label)
            stampCatdex(db, matchedListing.traits.catdexKey, matchedListing.traits.canonicalSeed, nowWall)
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
        val nowWall = System.currentTimeMillis()
        val fee = GameMath.calculateCancelFee(bounty.offerCoins)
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
        val cat = cats.firstOrNull { it.id == catEntityId && !it.isListed }
            ?: throw IllegalStateException("Cat unavailable")
        if (!MarketEngine.matchesBounty(cat.traits, bounty)) {
            throw IllegalStateException("Cat does not meet bounty trait requirements")
        }
        val wallet = readWallet(db)
        val nowWall = System.currentTimeMillis()
        val savvyCount = cats.count { !it.isListed && it.traits.perk == PassivePerk.MARKET_SAVVY }
        val tax = GameMath.calculateMarketTax(bounty.offerCoins, savvyCount)
        val net = (bounty.offerCoins - tax).coerceAtLeast(0L)

        db.delete("cats", "id = ?", arrayOf(cat.id.toString()))
        db.delete("trait_bounties", "id = ?", arrayOf(bountyId.toString()))
        db.execSQL("UPDATE wallet_state SET coins = ? WHERE id = 1", arrayOf(wallet.coins + net))
        appendLedger(db, nowWall, LedgerTxType.BOUNTY_FILL, bounty.offerCoins, 0L, cat.canonicalSeed)
        appendLedger(db, nowWall, LedgerTxType.MARKET_TAX_BURN, -tax, 0L, "bounty-tax-$bountyId")
        db.insertOrThrow("trade_events", null, ContentValues().apply {
            put("tick", wallet.marketTick)
            put("summary", "Fulfilled bounty: ${cat.traits.displayName} → +${GameMath.formatCoins(net)}")
            put("coins_amount", bounty.offerCoins)
            put("archetype", bounty.archetype?.name)
        })
        net
    }

    /** Advances the deterministic simulated market by [tickCount] ticks (used by live loop & Sandbox fast-forward). */
    fun advanceMarketTicks(tickCount: Int, shockMultiplierBps: Long = 10_000L): Result<Int> = inTx { db ->
        val wallet = readWallet(db)
        var currentTick = wallet.marketTick
        var currentCoins = wallet.coins
        val nowWall = System.currentTimeMillis()
        val cats = queryCats(db)
        val savvyCount = cats.count { !it.isListed && it.traits.perk == PassivePerk.MARKET_SAVVY }
        var totalFilledPlayerListings = 0

        val safeTicks = tickCount.coerceIn(1, 24)
        for (step in 0 until safeTicks) {
            currentTick++
            // Apply shock only on the first tick so markets mean-revert cleanly afterwards
            val shock = if (step == 0) shockMultiplierBps else 10_000L
            val orders = queryOrders(db)
            val listings = queryListings(db)
            val bounties = queryBounties(db)
            val history = queryPriceHistory(db)

            val output = MarketEngine.simulateBotTick(
                tick = currentTick,
                entropySeed = wallet.entropyCursor,
                existingOrders = orders,
                existingListings = listings,
                existingBounties = bounties,
                priceHistory = history,
                marketSavvyCount = savvyCount,
                nextIdStart = currentTick * 1000L,
                shockMultiplierBps = shock
            )

            // Prune stale AI orders to keep local SQLite table crisp and fast
            db.delete(
                "commodity_orders",
                "is_player = 0 AND created_tick < ?",
                arrayOf((currentTick - 6L).toString())
            )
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
            "UPDATE wallet_state SET coins = ?, market_tick = ? WHERE id = 1",
            arrayOf(currentCoins, currentTick)
        )
        totalFilledPlayerListings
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

    fun setThemeMode(mode: ThemeMode): Result<Unit> = inTx { db ->
        db.execSQL("UPDATE wallet_state SET theme_mode = ? WHERE id = 1", arrayOf(mode.name))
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

    private data class WalletRow(
        val coins: Long,
        val shards: Long,
        val epicPity: Int,
        val mythicPity: Int,
        val marketTick: Long,
        val entropyCursor: Long,
        val activeFood: String?,
        val foodRemainingMin: Int
    )

    private fun readWallet(db: SQLiteDatabase): WalletRow {
        db.rawQuery(
            "SELECT coins, shards, epic_pity, mythic_pity, market_tick, entropy_cursor, active_food, food_remaining_min FROM wallet_state WHERE id = 1",
            null
        ).use { c ->
            if (!c.moveToFirst()) throw IllegalStateException("Wallet state missing")
            return WalletRow(
                coins = c.getLong(0),
                shards = c.getLong(1),
                epicPity = c.getInt(2),
                mythicPity = c.getInt(3),
                marketTick = c.getLong(4),
                entropyCursor = c.getLong(5),
                activeFood = c.getString(6),
                foodRemainingMin = c.getInt(7)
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
        origin: String
    ): Long = db.insertOrThrow("cats", null, ContentValues().apply {
        put("canonical_seed", canonicalSeed)
        put("raw_seed", rawSeed)
        put("nickname", nickname)
        put("acquired_ms", acquiredMs)
        put("origin", origin)
        put("is_listed", 0)
    })

    private fun stampCatdex(db: SQLiteDatabase, key: String, seed: String, nowWall: Long) {
        db.insertWithOnConflict(
            "catdex_stamps",
            null,
            ContentValues().apply {
                put("catdex_key", key)
                put("first_seed", seed)
                put("unlocked_ms", nowWall)
            },
            SQLiteDatabase.CONFLICT_IGNORE
        )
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
        db.rawQuery("SELECT id, canonical_seed, raw_seed, nickname, acquired_ms, origin, is_listed FROM cats ORDER BY id DESC", null).use { c ->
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
                        isListed = c.getInt(6) == 1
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
        private const val DB_VERSION = 1
    }
}
