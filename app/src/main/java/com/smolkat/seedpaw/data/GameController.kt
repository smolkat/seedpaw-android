package com.smolkat.seedpaw.data

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.smolkat.seedpaw.core.BatchScoutOutcome
import com.smolkat.seedpaw.core.BossArenaResult
import com.smolkat.seedpaw.core.BossDifficulty
import com.smolkat.seedpaw.core.CatEntity
import com.smolkat.seedpaw.core.CoatPattern
import com.smolkat.seedpaw.core.CommodityType
import com.smolkat.seedpaw.core.FoodTier
import com.smolkat.seedpaw.core.ForageBiome
import com.smolkat.seedpaw.core.ForageExpeditionResult
import com.smolkat.seedpaw.core.ForageGear
import com.smolkat.seedpaw.core.GamePhasePreset
import com.smolkat.seedpaw.core.GameSnapshot
import com.smolkat.seedpaw.core.GearTemplate
import com.smolkat.seedpaw.core.GuardianBoss
import com.smolkat.seedpaw.core.GuildContract
import com.smolkat.seedpaw.core.LedgerEntry
import com.smolkat.seedpaw.core.MarketFillResult
import com.smolkat.seedpaw.core.Milestone
import com.smolkat.seedpaw.core.MintedCatOutcome
import com.smolkat.seedpaw.core.OfflineReport
import com.smolkat.seedpaw.core.OrderSide
import com.smolkat.seedpaw.core.OwnedGearItem
import com.smolkat.seedpaw.core.Rarity
import com.smolkat.seedpaw.core.SanctuaryChapter
import com.smolkat.seedpaw.core.ScoutTier
import com.smolkat.seedpaw.core.ShopElixir
import com.smolkat.seedpaw.core.StarterQuest
import com.smolkat.seedpaw.core.ThemeMode
import com.smolkat.seedpaw.core.ToyItem
import java.util.concurrent.Executors

/**
 * Single source of truth connecting SQLite atomic store, MarketRepository,
 * lifecycle offline checks, and lightweight UI state listeners.
 * All SQLite reads/writes execute on a dedicated single-thread background executor
 * so the 60fps Canvas UI thread never stalls.
 */
class GameController(context: Context) {
    private val db = SeedPawDatabase(context.applicationContext)
    val market: MarketRepository = SimulatedMarketRepository(db)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val dbExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "SeedPaw-DB").apply { isDaemon = true }
    }
    private val listeners = mutableListOf<(GameSnapshot) -> Unit>()

    @Volatile
    private var pendingOffline: OfflineReport? = null
    @Volatile
    private var lastScouted: CatEntity? = null
    @Volatile
    private var lastScoutedNewCatdex: Boolean = false
    private var lastToast: ((String, Boolean) -> Unit)? = null

    @Volatile
    var snapshot: GameSnapshot = db.loadSnapshot(includeAudit = false)
        private set

    private var tickActive = false
    private var tickCounter = 0

    private val simTickRunnable = object : Runnable {
        override fun run() {
            if (!tickActive) return
            tickCounter++
            val runHabitatTick = (tickCounter % 10 == 0)
            val runPurrRecharge = (tickCounter % 8 == 0) && !runHabitatTick
            dbExecutor.execute {
                // Advance simulated AI market every 6 seconds
                val summary = market.advanceMarketTicks(1).getOrNull()
                if (summary != null && summary.totalFills > 0) {
                    val parts = mutableListOf<String>()
                    if (summary.filledListings > 0) parts.add("${summary.filledListings} cat sale(s)")
                    if (summary.filledOrders > 0) parts.add("${summary.filledOrders} limit order(s)")
                    if (summary.matchedBounties > 0) parts.add("${summary.matchedBounties} bounty match(es)")
                    notifyToast("Exchange filled: ${parts.joinToString(", ")}!", true)
                }
                // Credit 1 minute of passive habitat yield every 60 seconds (1:1 real-time parity)
                if (runHabitatTick) {
                    db.collectLiveHabitatTick(updateClock = (pendingOffline == null))
                } else if (runPurrRecharge) {
                    db.rechargePurrEnergy()
                }
                refreshSync()
            }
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
        dbExecutor.execute {
            pendingOffline = db.computePendingOfflineReport()
            refreshSync()
        }
        if (!tickActive) {
            tickActive = true
            mainHandler.postDelayed(simTickRunnable, 6_000L)
        }
    }

    fun onStop() {
        tickActive = false
        mainHandler.removeCallbacks(simTickRunnable)
    }

    fun shutdown() {
        onStop()
        dbExecutor.shutdown()
    }

    fun refresh() {
        dbExecutor.execute { refreshSync() }
    }

    private fun refreshSync(includeAudit: Boolean = false) {
        val snap = db.loadSnapshot(
            pendingOffline = pendingOffline,
            lastScouted = lastScouted,
            includeAudit = includeAudit,
            lastScoutedNewCatdex = lastScoutedNewCatdex
        )
        snapshot = snap
        mainHandler.post {
            for (l in listeners.toList()) l(snap)
        }
    }

    private fun notifyToast(msg: String, celebratory: Boolean) {
        mainHandler.post { lastToast?.invoke(msg, celebratory) }
    }

    fun loadSandboxAudit(onReady: (GameSnapshot, List<LedgerEntry>) -> Unit) {
        dbExecutor.execute {
            val snap = db.loadSnapshot(
                pendingOffline = pendingOffline,
                lastScouted = lastScouted,
                includeAudit = true,
                lastScoutedNewCatdex = lastScoutedNewCatdex
            )
            val entries = db.queryRecentLedger(6)
            snapshot = snap
            mainHandler.post {
                for (l in listeners.toList()) l(snap)
                onReady(snap, entries)
            }
        }
    }

    fun claimOfflineReward(onSuccess: (() -> Unit)? = null) {
        val report = pendingOffline ?: return
        dbExecutor.execute {
            val res = db.claimOfflineReport(report)
            if (res.isSuccess) {
                pendingOffline = null
                notifyToast("Claimed ${report.coinsEarned} Coins offline!", true)
                refreshSync()
                onSuccess?.let { mainHandler.post(it) }
            } else {
                notifyToast(res.exceptionOrNull()?.message ?: "Failed to claim reward", false)
            }
        }
    }

    fun refillFood(tier: FoodTier, onSuccess: (() -> Unit)? = null) {
        runUnitAction("Filled ${tier.displayName}!", celebratory = false, onSuccess = onSuccess) {
            db.refillFood(tier)
        }
    }

    fun buyToy(toy: ToyItem, onSuccess: (() -> Unit)? = null) {
        runUnitAction("Placed ${toy.displayName} in habitat!", celebratory = true, onSuccess = onSuccess) {
            db.buyToy(toy)
        }
    }

    fun upgradeHabitatSlot(onSuccess: (() -> Unit)? = null) {
        dbExecutor.execute {
            db.upgradeHabitatSlot().onSuccess { cap ->
                notifyToast("Expanded Habitat to $cap active slots!", true)
                refreshSync()
                onSuccess?.let { mainHandler.post(it) }
            }.onFailure { err ->
                notifyToast(err.message ?: "Expansion failed", false)
            }
        }
    }

    fun toggleCatHabitat(catId: Long, onDone: ((Boolean) -> Unit)? = null) {
        dbExecutor.execute {
            db.toggleCatHabitat(catId).onSuccess { nowInHab ->
                notifyToast(if (nowInHab) "Moved cat into Active Habitat" else "Moved cat to Sanctuary Bench", false)
                refreshSync()
                onDone?.let { cb -> mainHandler.post { cb(nowInHab) } }
            }.onFailure { err ->
                notifyToast(err.message ?: "Could not move cat", false)
            }
        }
    }

    fun claimQuestReward(quest: StarterQuest, onSuccess: (() -> Unit)? = null) {
        runUnitAction("Claimed ${quest.title} (+${quest.rewardCoins}c)!", celebratory = true, onSuccess = onSuccess) {
            db.claimQuestReward(quest)
        }
    }

    fun collectPurrGift(onDone: ((Long, Boolean) -> Unit)? = null) {
        dbExecutor.execute {
            val (coins, gotBait) = db.collectPurrGift().getOrDefault(0L to false)
            if (coins > 0L) refreshSync()
            onDone?.let { cb -> mainHandler.post { cb(coins, gotBait) } }
        }
    }

    fun activateCatnipParty(onSuccess: (() -> Unit)? = null) {
        runUnitAction("Catnip Rush! 2× Yield for 10m!", celebratory = true, onSuccess = onSuccess) {
            db.activateCatnipParty()
        }
    }

    fun claimMilestone(milestone: Milestone, onSuccess: (() -> Unit)? = null) {
        runUnitAction("Milestone claimed: ${milestone.title}!", celebratory = true, onSuccess = onSuccess) {
            db.claimMilestone(milestone)
        }
    }

    fun scoutCat(useBaitTicket: Boolean, astral: Boolean = false, onMinted: ((MintedCatOutcome) -> Unit)? = null) {
        dbExecutor.execute {
            db.scoutCat(useBaitTicket, astral = astral).onSuccess { outcome ->
                lastScouted = outcome.cat
                lastScoutedNewCatdex = outcome.isNewCatdex
                if (onMinted == null) {
                    notifyToast(
                        "Discovered ${outcome.cat.traits.displayName} (${outcome.cat.traits.rarity.displayName})!",
                        outcome.cat.traits.rarity.isHighTier
                    )
                }
                refreshSync()
                onMinted?.let { cb -> mainHandler.post { cb(outcome) } }
            }.onFailure { err ->
                notifyToast(err.message ?: "Scout failed", false)
            }
        }
    }

    fun scoutCatsBatch(
        tier: ScoutTier,
        useBaitTicket: Boolean,
        astral: Boolean = false,
        onMinted: ((BatchScoutOutcome) -> Unit)? = null
    ) {
        dbExecutor.execute {
            db.scoutCatsBatch(tier, useBaitTicket, astral = astral).onSuccess { batch ->
                batch.outcomes.lastOrNull()?.let {
                    lastScouted = it.cat
                    lastScoutedNewCatdex = it.isNewCatdex
                }
                refreshSync()
                onMinted?.let { cb -> mainHandler.post { cb(batch) } }
            }.onFailure { err ->
                notifyToast(err.message ?: "Scout party failed", false)
            }
        }
    }

    fun claimChapter(chapter: SanctuaryChapter, onSuccess: (() -> Unit)? = null) {
        runUnitAction("${chapter.chapterNum} Complete • ${chapter.relicName} Relic Unlocked!", celebratory = true, onSuccess = onSuccess) {
            db.claimChapter(chapter)
        }
    }

    fun upgradeForageGear(gear: ForageGear, onSuccess: ((Int) -> Unit)? = null) {
        dbExecutor.execute {
            db.upgradeForageGear(gear).onSuccess { rank ->
                notifyToast("Upgraded ${gear.displayName} to Rank $rank!", true)
                refreshSync()
                onSuccess?.let { cb -> mainHandler.post { cb(rank) } }
            }.onFailure { err ->
                notifyToast(err.message ?: "Gear upgrade failed", false)
            }
        }
    }

    fun fuseCats(catIds: List<Long>, useCatalyst: Boolean, onMinted: ((MintedCatOutcome) -> Unit)? = null) {
        dbExecutor.execute {
            db.fuseThreeCats(catIds, useCatalyst).onSuccess { outcome ->
                lastScouted = outcome.cat
                lastScoutedNewCatdex = outcome.isNewCatdex
                if (onMinted == null) {
                    notifyToast(
                        "Fused into ${outcome.cat.traits.rarity.displayName} ${outcome.cat.traits.displayName}!",
                        true
                    )
                }
                refreshSync()
                onMinted?.let { cb -> mainHandler.post { cb(outcome) } }
            }.onFailure { err ->
                notifyToast(err.message ?: "Fusion failed", false)
            }
        }
    }

    fun placeCommodityOrder(
        commodity: CommodityType,
        side: OrderSide,
        priceCoins: Long,
        quantity: Long,
        onDone: ((MarketFillResult) -> Unit)? = null
    ) {
        dbExecutor.execute {
            market.placeCommodityOrder(commodity, side, priceCoins, quantity).onSuccess { fill ->
                val msg = if (fill.matchedQty > 0L) {
                    "Filled ${fill.matchedQty}x ${commodity.shortName} @ ${fill.averagePrice}"
                } else {
                    "Posted resting ${side.name} order for ${quantity}x ${commodity.shortName}"
                }
                notifyToast(msg, fill.matchedQty > 0L)
                refreshSync()
                onDone?.let { cb -> mainHandler.post { cb(fill) } }
            }.onFailure { err ->
                notifyToast(err.message ?: "Order rejected", false)
            }
        }
    }

    fun cancelOrder(orderId: Long) {
        runUnitAction("Order cancelled (1% fee burned)", celebratory = false) {
            market.cancelCommodityOrder(orderId).map { }
        }
    }

    fun listCat(catEntityId: Long, priceCoins: Long, onSuccess: (() -> Unit)? = null) {
        dbExecutor.execute {
            market.listCatForSale(catEntityId, priceCoins).onSuccess {
                notifyToast("Listed cat on Exchange (auto-matches bounties)", true)
                refreshSync()
                onSuccess?.let { mainHandler.post(it) }
            }.onFailure { err ->
                notifyToast(err.message ?: "Listing failed", false)
            }
        }
    }

    fun cancelListing(listingId: Long) {
        runUnitAction("Listing cancelled (fee burned)", celebratory = false) {
            market.cancelCatListing(listingId).map { }
        }
    }

    fun buyListing(listingId: Long, onSuccess: ((CatEntity) -> Unit)? = null) {
        dbExecutor.execute {
            market.buyCatListing(listingId).onSuccess { cat ->
                notifyToast("Bought ${cat.traits.displayName}!", true)
                refreshSync()
                onSuccess?.let { cb -> mainHandler.post { cb(cat) } }
            }.onFailure { err ->
                notifyToast(err.message ?: "Buyout failed", false)
            }
        }
    }

    fun postBounty(
        minRarity: Rarity,
        pattern: CoatPattern?,
        minYield: Long,
        offerCoins: Long,
        onSuccess: (() -> Unit)? = null
    ) {
        runUnitAction("Trait Bounty posted & escrowed", celebratory = false, onSuccess = onSuccess) {
            market.postTraitBounty(minRarity, pattern, minYield, offerCoins).map { }
        }
    }

    fun cancelBounty(bountyId: Long) {
        runUnitAction("Bounty cancelled & refunded (fee burned)", celebratory = false) {
            market.cancelTraitBounty(bountyId).map { }
        }
    }

    fun fulfillBounty(bountyId: Long, catEntityId: Long, onSuccess: (() -> Unit)? = null) {
        runUnitAction("Bounty fulfilled!", celebratory = true, onSuccess = onSuccess) {
            market.fulfillBountyWithCat(bountyId, catEntityId).map { }
        }
    }

    fun importSeedSandbox(rawSeed: String, onSuccess: ((CatEntity) -> Unit)? = null) {
        dbExecutor.execute {
            db.importCatSeedSandbox(rawSeed).onSuccess { cat ->
                notifyToast("Imported sandbox clone: ${cat.traits.displayName}", false)
                refreshSync()
                onSuccess?.let { cb -> mainHandler.post { cb(cat) } }
            }.onFailure { err ->
                notifyToast(err.message ?: "Invalid seed", false)
            }
        }
    }

    fun fastForwardMarket(ticks: Int, shockMultiplierBps: Long = 10_000L, label: String = "Fast-forwarded +${ticks}h") {
        dbExecutor.execute {
            market.advanceMarketTicks(ticks, shockMultiplierBps)
            notifyToast(label, false)
            refreshSync()
        }
    }

    fun injectLiquidity(coinsDelta: Long, shardsDelta: Long, label: String) {
        dbExecutor.execute {
            db.injectSandboxLiquidity(coinsDelta, shardsDelta, label)
            notifyToast(label, true)
            refreshSync()
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        dbExecutor.execute {
            db.setThemeMode(mode)
            refreshSync()
        }
    }

    fun setSelectedBiome(biome: ForageBiome) {
        dbExecutor.execute {
            db.setSelectedBiome(biome).onFailure { err ->
                notifyToast(err.message ?: "Biome locked", false)
            }
            refreshSync()
        }
    }

    fun toggleSoundMuted(onDone: ((Boolean) -> Unit)? = null) {
        dbExecutor.execute {
            db.toggleSoundMuted().onSuccess { muted ->
                notifyToast(if (muted) "Sound muted" else "Sound enabled", false)
                refreshSync()
                onDone?.let { mainHandler.post { it(muted) } }
            }
        }
    }

    fun completeForageRun(
        biome: ForageBiome,
        nodesHit: Int,
        maxCombo: Int,
        bossDamagePct: Int = 0,
        bossCalmed: Boolean = false,
        hazardsHit: Int = 0,
        onResult: ((ForageExpeditionResult) -> Unit)? = null
    ) {
        dbExecutor.execute {
            db.completeForageRun(biome, nodesHit, maxCombo, bossDamagePct, bossCalmed, hazardsHit).onSuccess { res ->
                val msg = if (res.retreated) {
                    "Retreated empty-handed — pounce finds & dodge thorns!"
                } else {
                    val lvMsg = res.leveledUpTo?.let { " • FORAGING LV $it!" } ?: ""
                    val bossMsg = if (res.bossCalmed) " • ${res.bossName} Defeated!" else ""
                    "Foraged +${res.coinsEarned}c +${res.dustEarned} Dust +${res.xpEarned} XP$bossMsg$lvMsg"
                }
                notifyToast(msg, !res.retreated && (res.leveledUpTo != null || res.foundCat != null || res.bossCalmed))
                if (res.foundCat != null) lastScouted = res.foundCat
                refreshSync()
                onResult?.let { cb -> mainHandler.post { cb(res) } }
            }.onFailure { err ->
                notifyToast(err.message ?: "Expedition failed", false)
            }
        }
    }

    fun buyShopGear(template: GearTemplate, onDone: ((OwnedGearItem) -> Unit)? = null) {
        dbExecutor.execute {
            db.buyShopGear(template).onSuccess { item ->
                val eqNote = if (item.isEquipped) " (Equipped!)" else ""
                notifyToast("Bought ${item.template.displayName} [${item.template.tier.badgeLabel}]$eqNote", true)
                refreshSync()
                onDone?.let { cb -> mainHandler.post { cb(item) } }
            }.onFailure { err -> notifyToast(err.message ?: "Purchase failed", false) }
        }
    }

    fun buyElixir(elixir: ShopElixir, onDone: (() -> Unit)? = null) {
        runUnitAction("${elixir.displayName} ready!", celebratory = true, onSuccess = onDone) {
            db.buyElixir(elixir)
        }
    }

    fun craftGear(template: GearTemplate, onDone: ((OwnedGearItem) -> Unit)? = null) {
        dbExecutor.execute {
            db.craftGear(template).onSuccess { item ->
                notifyToast("Forged ${item.template.displayName} (${item.template.tier.badgeLabel})!", true)
                refreshSync()
                onDone?.let { cb -> mainHandler.post { cb(item) } }
            }.onFailure { err -> notifyToast(err.message ?: "Craft failed", false) }
        }
    }

    fun equipGear(gearId: Long, onDone: (() -> Unit)? = null) {
        runUnitAction("Equipped gear!", celebratory = false, onSuccess = onDone) { db.equipGear(gearId) }
    }

    fun autoEquipBest() {
        dbExecutor.execute {
            db.autoEquipBest().onSuccess { count ->
                notifyToast(if (count > 0) "Auto-equipped best loadout!" else "Best loadout already equipped!", count > 0)
                refreshSync()
            }
        }
    }

    fun temperGear(gearId: Long, onDone: ((OwnedGearItem) -> Unit)? = null) {
        dbExecutor.execute {
            db.temperGear(gearId).onSuccess { item ->
                notifyToast("Tempered ${item.displayNameWithTemper()}!", true)
                refreshSync()
                onDone?.let { cb -> mainHandler.post { cb(item) } }
            }.onFailure { err -> notifyToast(err.message ?: "Temper failed", false) }
        }
    }

    fun salvageGear(gearId: Long) {
        dbExecutor.execute {
            db.salvageGear(gearId).onSuccess { dust ->
                notifyToast("Salvaged for +$dust Essence Dust!", false)
                refreshSync()
            }.onFailure { err -> notifyToast(err.message ?: "Salvage failed", false) }
        }
    }

    fun setSelectedBossDiff(diff: BossDifficulty) {
        dbExecutor.execute {
            db.setSelectedBossDiff(diff)
            refreshSync()
        }
    }

    fun completeBossFight(
        boss: GuardianBoss,
        difficulty: BossDifficulty,
        victory: Boolean,
        durationMs: Long,
        parries: Int,
        crits: Int,
        maxCombo: Int,
        onResult: ((BossArenaResult) -> Unit)? = null
    ) {
        dbExecutor.execute {
            db.completeBossFight(boss, difficulty, victory, durationMs, parries, crits, maxCombo).onSuccess { res ->
                val msg = if (res.victory) {
                    val uniq = res.droppedUnique?.let { " ★ ${it.displayName}!" } ?: ""
                    "Victory! +${res.trophiesEarned} Trophy +${res.coinsEarned}c$uniq"
                } else {
                    "Defeated by ${boss.bossName} — gear safe!"
                }
                notifyToast(msg, res.victory)
                refreshSync()
                onResult?.let { cb -> mainHandler.post { cb(res) } }
            }.onFailure { err -> notifyToast(err.message ?: "Battle error", false) }
        }
    }

    fun claimContract(slot: Int, onDone: ((GuildContract) -> Unit)? = null) {
        dbExecutor.execute {
            db.claimContract(slot).onSuccess { next ->
                notifyToast("Contract claimed! Next: ${next.title}", true)
                refreshSync()
                onDone?.let { cb -> mainHandler.post { cb(next) } }
            }.onFailure { err -> notifyToast(err.message ?: "Claim failed", false) }
        }
    }

    fun rerollContract(slot: Int) {
        dbExecutor.execute {
            db.rerollContract(slot).onSuccess { next ->
                notifyToast("New contract: ${next.title}", false)
                refreshSync()
            }
        }
    }

    fun ascendSanctuary(onDone: ((Int) -> Unit)? = null) {
        dbExecutor.execute {
            db.ascendSanctuary().onSuccess { stars ->
                notifyToast("✦ ASCENDED! Now ★$stars Astral Star (+${stars * 15}% Yield & +${stars * 20}% Loot)!", true)
                refreshSync()
                onDone?.let { cb -> mainHandler.post { cb(stars) } }
            }.onFailure { err -> notifyToast(err.message ?: "Ascension locked", false) }
        }
    }

    fun boostAllSkillsPlaytest(levelsToAdd: Int = 2) {
        dbExecutor.execute {
            db.boostAllSkillsPlaytest(levelsToAdd).onSuccess {
                notifyToast("Boosted all Skills +$levelsToAdd Lv & refilled Stamina!", true)
                refreshSync()
            }
        }
    }

    fun setTutorialStagePlaytest(stage: Int) {
        dbExecutor.execute {
            db.setTutorialStagePlaytest(stage).onSuccess {
                notifyToast(if (stage == 0) "Reset Tutorial to Stage 0" else "Set Tutorial Stage $stage", false)
                refreshSync()
            }
        }
    }

    fun applyPhasePreset(preset: GamePhasePreset) {
        dbExecutor.execute {
            db.applyPhasePreset(preset).onSuccess {
                pendingOffline = null
                lastScouted = null
                lastScoutedNewCatdex = false
                notifyToast("Loaded ${preset.label} preset!", true)
                refreshSync()
            }.onFailure { err ->
                notifyToast(err.message ?: "Preset failed", false)
            }
        }
    }

    fun mintRarityPlaytest(rarity: Rarity) {
        dbExecutor.execute {
            db.mintRarityPlaytest(rarity).onSuccess { outcome ->
                lastScouted = outcome.cat
                lastScoutedNewCatdex = outcome.isNewCatdex
                notifyToast("Minted ${rarity.displayName}: ${outcome.cat.traits.displayName}", rarity.isHighTier)
                refreshSync()
            }.onFailure { err ->
                notifyToast(err.message ?: "Mint failed", false)
            }
        }
    }

    fun simulateOfflineWarp(minutes: Int) {
        dbExecutor.execute {
            db.simulateOfflineWarp(minutes).onSuccess {
                pendingOffline = db.computePendingOfflineReport()
                notifyToast("Simulated ${minutes}m away — check Habitat!", true)
                refreshSync()
            }.onFailure { err ->
                notifyToast(err.message ?: "Offline warp failed", false)
            }
        }
    }

    private fun runUnitAction(
        successMsg: String,
        celebratory: Boolean,
        onSuccess: (() -> Unit)? = null,
        block: () -> Result<Unit>
    ) {
        dbExecutor.execute {
            block().onSuccess {
                notifyToast(successMsg, celebratory)
                refreshSync()
                onSuccess?.let { mainHandler.post(it) }
            }.onFailure { err ->
                notifyToast(err.message ?: "Action failed", false)
            }
        }
    }
}
