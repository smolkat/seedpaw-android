package com.smolkat.seedpaw.data

import com.smolkat.seedpaw.core.CatEntity
import com.smolkat.seedpaw.core.CoatPattern
import com.smolkat.seedpaw.core.CommodityType
import com.smolkat.seedpaw.core.MarketFillResult
import com.smolkat.seedpaw.core.MarketTickSummary
import com.smolkat.seedpaw.core.OrderSide
import com.smolkat.seedpaw.core.Rarity

/**
 * Clean backend-agnostic market boundary.
 * Currently backed by SimulatedMarketRepository (local SQLite + 3 AI archetypes),
 * ready to be swapped for a REST/WebSocket implementation without changing UI or domain logic.
 */
interface MarketRepository {
    fun placeCommodityOrder(
        commodity: CommodityType,
        side: OrderSide,
        priceCoins: Long,
        quantity: Long
    ): Result<MarketFillResult>

    fun cancelCommodityOrder(orderId: Long): Result<Long>

    fun listCatForSale(catEntityId: Long, priceCoins: Long): Result<Long>

    fun cancelCatListing(listingId: Long): Result<Long>

    fun buyCatListing(listingId: Long): Result<CatEntity>

    fun postTraitBounty(
        minRarity: Rarity,
        requiredPattern: CoatPattern?,
        minYieldPerMin: Long,
        offerCoins: Long
    ): Result<Long>

    fun cancelTraitBounty(bountyId: Long): Result<Long>

    fun fulfillBountyWithCat(bountyId: Long, catEntityId: Long): Result<Long>

    fun advanceMarketTicks(tickCount: Int, shockMultiplierBps: Long = 10_000L): Result<MarketTickSummary>
}

class SimulatedMarketRepository(
    private val db: SeedPawDatabase
) : MarketRepository {

    override fun placeCommodityOrder(
        commodity: CommodityType,
        side: OrderSide,
        priceCoins: Long,
        quantity: Long
    ): Result<MarketFillResult> = db.placeCommodityOrder(commodity, side, priceCoins, quantity)

    override fun cancelCommodityOrder(orderId: Long): Result<Long> =
        db.cancelCommodityOrder(orderId)

    override fun listCatForSale(catEntityId: Long, priceCoins: Long): Result<Long> =
        db.listCatForSale(catEntityId, priceCoins)

    override fun cancelCatListing(listingId: Long): Result<Long> =
        db.cancelCatListing(listingId)

    override fun buyCatListing(listingId: Long): Result<CatEntity> =
        db.buyCatListing(listingId)

    override fun postTraitBounty(
        minRarity: Rarity,
        requiredPattern: CoatPattern?,
        minYieldPerMin: Long,
        offerCoins: Long
    ): Result<Long> = db.postTraitBounty(minRarity, requiredPattern, minYieldPerMin, offerCoins)

    override fun cancelTraitBounty(bountyId: Long): Result<Long> =
        db.cancelTraitBounty(bountyId)

    override fun fulfillBountyWithCat(bountyId: Long, catEntityId: Long): Result<Long> =
        db.fulfillBountyWithCat(bountyId, catEntityId)

    override fun advanceMarketTicks(tickCount: Int, shockMultiplierBps: Long): Result<MarketTickSummary> =
        db.advanceMarketTicks(tickCount, shockMultiplierBps)
}
