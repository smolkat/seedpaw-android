package com.smolkat.seedpaw.data

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.smolkat.seedpaw.core.CatEntity
import com.smolkat.seedpaw.core.CoatPattern
import com.smolkat.seedpaw.core.CommodityType
import com.smolkat.seedpaw.core.FoodTier
import com.smolkat.seedpaw.core.GameSnapshot
import com.smolkat.seedpaw.core.LedgerEntry
import com.smolkat.seedpaw.core.MarketFillResult
import com.smolkat.seedpaw.core.OfflineReport
import com.smolkat.seedpaw.core.OrderSide
import com.smolkat.seedpaw.core.Rarity
import com.smolkat.seedpaw.core.ThemeMode
import com.smolkat.seedpaw.core.ToyItem

/**
 * Single source of truth connecting SQLite atomic store, MarketRepository,
 * lifecycle offline checks, and lightweight UI state listeners.
 */
class GameController(context: Context) {
    private val db = SeedPawDatabase(context.applicationContext)
    val market: MarketRepository = SimulatedMarketRepository(db)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val listeners = mutableListOf<(GameSnapshot) -> Unit>()

    private var pendingOffline: OfflineReport? = null
    private var lastScouted: CatEntity? = null
    private var lastToast: ((String, Boolean) -> Unit)? = null

    var snapshot: GameSnapshot = db.loadSnapshot()
        private set

    private var tickActive = false
    private var tickCounter = 0

    private val simTickRunnable = object : Runnable {
        override fun run() {
            if (!tickActive) return
            tickCounter++
            // Advance simulated AI market every 6 seconds
            val filled = market.advanceMarketTicks(1).getOrDefault(0)
            if (filled > 0) {
                lastToast?.invoke("AI trader bought $filled of your listed cat(s)!", true)
            }
            // Credit 1 minute of passive habitat yield every 30 seconds for live cozy progression
            if (tickCounter % 5 == 0) {
                db.collectLiveHabitatTick()
            }
            refresh()
            mainHandler.postDelayed(this, 6_000L)
        }
    }

    fun attachToast(cb: (String, Boolean) -> Unit) {
        lastToast = cb
    }

    fun addListener(listener: (GameSnapshot) -> Unit) {
        if (!listeners.contains(listener)) listeners.add(listener)
        listener(snapshot)
    }

    fun removeListener(listener: (GameSnapshot) -> Unit) {
        listeners.remove(listener)
    }

    fun onStart() {
        pendingOffline = db.computePendingOfflineReport()
        refresh()
        if (!tickActive) {
            tickActive = true
            mainHandler.postDelayed(simTickRunnable, 6_000L)
        }
    }

    fun onStop() {
        tickActive = false
        mainHandler.removeCallbacks(simTickRunnable)
    }

    fun refresh() {
        snapshot = db.loadSnapshot(pendingOffline = pendingOffline, lastScouted = lastScouted)
        for (l in listeners.toList()) l(snapshot)
    }

    fun claimOfflineReward(): Boolean {
        val report = pendingOffline ?: return false
        val res = db.claimOfflineReport(report)
        if (res.isSuccess) {
            pendingOffline = null
            lastToast?.invoke("Claimed ${report.coinsEarned} Coins offline!", true)
            refresh()
            return true
        }
        lastToast?.invoke(res.exceptionOrNull()?.message ?: "Failed to claim reward", false)
        return false
    }

    fun dismissOfflineBanner() {
        pendingOffline = null
        refresh()
    }

    fun refillFood(tier: FoodTier): Boolean {
        val res = db.refillFood(tier)
        return handleUnit(res, "Filled ${tier.displayName}!")
    }

    fun buyToy(toy: ToyItem): Boolean {
        val res = db.buyToy(toy)
        return handleUnit(res, "Placed ${toy.displayName} in habitat!")
    }

    fun scoutCat(useBaitTicket: Boolean): CatEntity? {
        val res = db.scoutCat(useBaitTicket)
        return res.onSuccess { cat ->
            lastScouted = cat
            lastToast?.invoke("Discovered ${cat.traits.displayName} (${cat.traits.rarity.displayName})!", cat.traits.rarity.isHighTier)
            refresh()
        }.onFailure { err ->
            lastToast?.invoke(err.message ?: "Scout failed", false)
        }.getOrNull()
    }

    fun fuseCats(catIds: List<Long>, useCatalyst: Boolean): CatEntity? {
        val res = db.fuseThreeCats(catIds, useCatalyst)
        return res.onSuccess { cat ->
            lastScouted = cat
            lastToast?.invoke("Fused into ${cat.traits.rarity.displayName} ${cat.traits.displayName}!", true)
            refresh()
        }.onFailure { err ->
            lastToast?.invoke(err.message ?: "Fusion failed", false)
        }.getOrNull()
    }

    fun placeCommodityOrder(
        commodity: CommodityType,
        side: OrderSide,
        priceCoins: Long,
        quantity: Long
    ): MarketFillResult? {
        val res = market.placeCommodityOrder(commodity, side, priceCoins, quantity)
        return res.onSuccess { fill ->
            val msg = if (fill.matchedQty > 0L) {
                "Filled ${fill.matchedQty}x ${commodity.shortName} @ ${fill.averagePrice}"
            } else {
                "Posted ${side.name} order for ${quantity}x ${commodity.shortName}"
            }
            lastToast?.invoke(msg, fill.matchedQty > 0L)
            refresh()
        }.onFailure { err ->
            lastToast?.invoke(err.message ?: "Order rejected", false)
        }.getOrNull()
    }

    fun cancelOrder(orderId: Long): Boolean =
        handleUnit(market.cancelCommodityOrder(orderId).map { }, "Order cancelled (fee burned)")

    fun listCat(catEntityId: Long, priceCoins: Long): Boolean {
        val res = market.listCatForSale(catEntityId, priceCoins)
        return res.onSuccess {
            lastToast?.invoke("Listed cat on Exchange (auto-matches bounties)", true)
            refresh()
        }.onFailure { err ->
            lastToast?.invoke(err.message ?: "Listing failed", false)
        }.isSuccess
    }

    fun cancelListing(listingId: Long): Boolean =
        handleUnit(market.cancelCatListing(listingId).map { }, "Listing cancelled (expiry fee burned)")

    fun buyListing(listingId: Long): CatEntity? {
        val res = market.buyCatListing(listingId)
        return res.onSuccess { cat ->
            lastToast?.invoke("Bought ${cat.traits.displayName}!", true)
            refresh()
        }.onFailure { err ->
            lastToast?.invoke(err.message ?: "Buyout failed", false)
        }.getOrNull()
    }

    fun postBounty(minRarity: Rarity, pattern: CoatPattern?, minYield: Long, offerCoins: Long): Boolean =
        handleUnit(
            market.postTraitBounty(minRarity, pattern, minYield, offerCoins).map { },
            "Trait Bounty posted & escrowed"
        )

    fun cancelBounty(bountyId: Long): Boolean =
        handleUnit(market.cancelTraitBounty(bountyId).map { }, "Bounty cancelled & refunded")

    fun fulfillBounty(bountyId: Long, catEntityId: Long): Boolean =
        handleUnit(market.fulfillBountyWithCat(bountyId, catEntityId).map { }, "Bounty fulfilled!")

    fun importSeedSandbox(rawSeed: String): CatEntity? {
        val res = db.importCatSeedSandbox(rawSeed)
        return res.onSuccess { cat ->
            lastScouted = cat
            lastToast?.invoke("Verified & imported ${cat.traits.displayName}!", true)
            refresh()
        }.onFailure { err ->
            lastToast?.invoke(err.message ?: "Invalid seed", false)
        }.getOrNull()
    }

    fun fastForwardMarket(ticks: Int, shockMultiplierBps: Long = 10_000L, label: String = "Fast-forwarded +${ticks}h") {
        market.advanceMarketTicks(ticks, shockMultiplierBps)
        lastToast?.invoke(label, false)
        refresh()
    }

    fun injectLiquidity(coinsDelta: Long, shardsDelta: Long, label: String) {
        db.injectSandboxLiquidity(coinsDelta, shardsDelta, label)
        lastToast?.invoke(label, true)
        refresh()
    }

    fun setThemeMode(mode: ThemeMode) {
        db.setThemeMode(mode)
        refresh()
    }

    fun recentLedger(limit: Int = 20): List<LedgerEntry> = db.queryRecentLedger(limit)

    private fun handleUnit(res: Result<Unit>, successMsg: String): Boolean {
        return res.onSuccess {
            lastToast?.invoke(successMsg, false)
            refresh()
        }.onFailure { err ->
            lastToast?.invoke(err.message ?: "Action failed", false)
        }.isSuccess
    }
}
