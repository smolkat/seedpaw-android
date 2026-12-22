# SeedPaw

Ultra-lightweight native Android cat-collecting and live-modeled seed-trading game powered by a deterministic `SplitMix64` + `CRC-16` economy.

Zero third-party runtime dependencies. Zero PNG sprite sheets. 100% procedural Canvas vector graphics & R8-shrunk APK.

## Features

- **Deterministic Seed Engine (`CAT-V1-<16_HEX>-<4_CRC16>`)**
  - Portable integer-only `SplitMix64` PRNG (never uses unseeded `Random`, wall-clock time, or map iteration order).
  - `CRC-16/CCITT-FALSE` verification on seed inspection and import.
  - Weighted rarity tiers (Common 55%, Uncommon 26%, Rare 12%, Epic 5%, Mythic 1.7%, Prismatic 0.3%) with transparent deterministic pity (Epic+ every 25 scouts, Mythic+ every 100 scouts).
  - Procedural morphology (4 ear shapes, 4 tail types, 3 body builds, 4 eye styles), 6 coat patterns, harmonious HSL seed palettes, base Coin yield/min, and 5 passive perks.
- **100% Procedural Vector Graphics**
  - 60fps `CatCanvasView` with breathing, blinking, tail sway, prismatic shimmer, and floating purr particles.
  - Animated `HabitatCanvasView` cozy room diorama that reacts to equipped Food Bowls and permanent Toys.
  - Crisp financial `SparklineView` charts for commodity price history (24h / 7d toggle).
- **Gameplay & Economy Loops**
  - **Passive Habitat:** Food Bowls (consumable sink) + permanent Toys, bounded offline progression (`<= 86,400s`) with monotonic clock tamper protection.
  - **Active Scouting & Sanctuary Fusion:** Retire 3 same-rarity cats (optional Fusion Catalyst halves coin cost) to mint 1 higher-tier seed.
  - **Permanent Catdex:** Discovering any `Rarity × Pattern` permanently stamps the log and grants account-wide yield bonuses even after selling or fusing.
- **Live-Modeled Trading Exchange (Solo Bot Sim)**
  - Continuous double-auction **Commodities Order Book** (Bait Tickets, Catnip Shards, Fusion Catalysts) with partial fills and sparklines.
  - **Cat Seed Market** (instant buyout listings) & **Trait Bounties** (auto-matches listed seeds meeting rarity/pattern/yield rules).
  - 2.5% burned exchange tax (discounted by *Market Savvy* perk, floored at 0.5%) + listing cancel fees.
  - 3 autonomous AI trader archetypes (*Casual Collector*, *Arbitrage Flipper*, *Whale Breeder*) behind a clean swappable `MarketRepository` interface.
- **Financial Integrity & Economy Sandbox**
  - All balances and prices strictly `Long` (64-bit integers).
  - Atomic SQLite transactions (`beginTransaction()` / `setTransactionSuccessful()` / `endTransaction()`).
  - Append-only `ledger_entries` audit table with live balance sum verification.
  - Toggleable **LAB (Economy Sandbox)** drawer: CRC-16 seed inspector, +1h/+24h market fast-forward, liquidity shocks, and faucet-vs-sink telemetry.

## Architecture

```text
app/src/main/java/com/smolkat/seedpaw/
├── core/   # Pure Kotlin, zero Android imports (JVM unit-tested)
├── data/   # Atomic SQLiteOpenHelper store, MarketRepository interface, GameController
└── ui/     # Programmatic Kotlin Views, procedural Canvas art, 3-theme palette, Sandbox drawer
```

## Build & Download

Built automatically via GitHub Actions (JDK 17, Gradle 8.13, AGP 8.13.2, Kotlin 2.2.21, R8 minification & resource shrinking, `android.useAndroidX=false`).

```bash
# Download the latest signed release APK artifact from CI
gh run download <RUN_ID> -R smolkat/seedpaw-android -n SeedPaw-release-apk

# Create a tagged release
git tag v1.0.0 && git push --tags
```

### Persistent Release Signing Secrets

To preserve in-place updates across CI runs, configure these 4 repository secrets:
- `RELEASE_KEYSTORE_BASE64`
- `RELEASE_KEYSTORE_PASSWORD`
- `RELEASE_KEY_ALIAS`
- `RELEASE_KEY_PASSWORD`

No secrets or keystore files are committed to this repository.
