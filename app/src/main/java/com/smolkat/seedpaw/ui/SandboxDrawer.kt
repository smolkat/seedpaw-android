package com.smolkat.seedpaw.ui

import android.content.Context
import android.view.Gravity
import android.widget.LinearLayout
import com.smolkat.seedpaw.core.GameMath
import com.smolkat.seedpaw.core.GameSnapshot
import com.smolkat.seedpaw.core.LedgerEntry
import com.smolkat.seedpaw.data.GameController

/**
 * Toggleable "Economy Sandbox" Developer Debug Drawer:
 * - Lazy-loads full ledger audit & faucet/sink telemetry off the UI thread
 * - Inspect raw seed breakdown (CRC-16 validator + Sandbox Clone import)
 * - Fast-forward simulated market ticks (+1h / +24h)
 * - Inject liquidity shocks (Bull Surge, Crash, +10k Coins)
 */
object SandboxDrawer {
    fun show(context: Context, controller: GameController, p: Palette) {
        controller.loadSandboxAudit { snap, ledgerEntries ->
            showWithAudit(context, controller, snap, ledgerEntries, p)
        }
    }

    private fun showWithAudit(
        context: Context,
        controller: GameController,
        snap: GameSnapshot,
        ledgerEntries: List<LedgerEntry>,
        p: Palette
    ) {
        val m = snap.metrics
        val audit = snap.ledgerAudit

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        root.addView(UiTheme.label(context, "ECONOMY SANDBOX", 17f, p.accent, bold = true))
        root.addView(UiTheme.label(context, "Solo Debug & Inflation Telemetry", 12f, p.textSecondary))

        // Mathematical Ledger Integrity Card
        val auditCard = UiTheme.card(context, p, 14f, high = true).apply { layoutParams = UiTheme.marginTop(context, 10f) }
        val statusColor = if (audit.isBalanced) p.positive else p.negative
        auditCard.addView(UiTheme.label(context, if (audit.isBalanced) "✓ LEDGER AUDIT BALANCED" else "✗ LEDGER MISMATCH", 11.5f, statusColor, bold = true))
        auditCard.addView(
            UiTheme.label(
                context,
                "Entries: ${audit.entryCount}\n" +
                    "Coins Σ: ${GameMath.formatCoins(audit.ledgerCoinSum)}  /  Wallet: ${GameMath.formatCoins(audit.actualCoins)}\n" +
                    "Shards Σ: ${audit.ledgerShardSum}  /  Wallet: ${audit.actualShards}",
                11.5f, p.textPrimary, tabular = true
            )
        )
        root.addView(auditCard)

        // Faucet vs Sink Inflation Metrics
        val metricCard = UiTheme.card(context, p, 14f, high = true).apply { layoutParams = UiTheme.marginTop(context, 10f) }
        metricCard.addView(UiTheme.label(context, "FAUCET VS SINK METRICS", 10.5f, p.textSecondary, bold = true))
        metricCard.addView(
            UiTheme.label(
                context,
                "Faucets Created: +${GameMath.formatCoins(m.totalFaucetCoins)}c\n" +
                    "Sinks Burned: -${GameMath.formatCoins(m.totalSinkCoins)}c (ratio ${GameMath.formatBps(m.sinkRatioBps.toLong())})\n" +
                    "2.5% Tax Burned: ${GameMath.formatCoins(m.totalTaxBurned)}c\n" +
                    "Net Money Supply: ${GameMath.formatCoins(m.netCoinsCreated)}c\n" +
                    "Sanctuary Fusions: ${m.totalFusions} (${m.totalCatsBurned} cats burned)",
                12f, p.textPrimary, tabular = true
            )
        )
        root.addView(metricCard)

        val dialog = UiTheme.themedDialog(context, p, root, closeText = "Close")

        // Fast-forward Market Simulation Controls
        root.addView(UiTheme.label(context, "MARKET TIME WARP", 10.5f, p.textSecondary, bold = true).apply { layoutParams = UiTheme.marginTop(context, 12f) })
        val warpRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = UiTheme.marginTop(context, 6f)
        }
        warpRow.addView(UiTheme.pillButton(context, "+1h Tick", p.surfaceHigh, p.textPrimary, p.stroke, 11.5f) {
            controller.fastForwardMarket(1, label = "Advanced market +1 tick")
            dialog.dismiss()
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = UiTheme.dp(context, 4f) })
        warpRow.addView(UiTheme.pillButton(context, "+24h Warp", p.accent, 0xFF100F1B.toInt(), sizeSp = 11.5f) {
            controller.fastForwardMarket(24, label = "Fast-forwarded market +24 ticks")
            dialog.dismiss()
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { leftMargin = UiTheme.dp(context, 4f) })
        root.addView(warpRow)

        // Liquidity Shocks
        root.addView(UiTheme.label(context, "LIQUIDITY SHOCKS", 10.5f, p.textSecondary, bold = true).apply { layoutParams = UiTheme.marginTop(context, 12f) })
        val shockRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = UiTheme.marginTop(context, 6f)
        }
        shockRow.addView(UiTheme.pillButton(context, "Bull +25%", p.positive, 0xFF0A1412.toInt(), sizeSp = 11f) {
            controller.fastForwardMarket(3, shockMultiplierBps = 12_500L, label = "Injected +25% Bull Surge")
            dialog.dismiss()
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = UiTheme.dp(context, 4f) })
        shockRow.addView(UiTheme.pillButton(context, "Crash -25%", p.negative, 0xFFFFFFFF.toInt(), sizeSp = 11f) {
            controller.fastForwardMarket(3, shockMultiplierBps = 7_500L, label = "Injected -25% Market Crash")
            dialog.dismiss()
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { leftMargin = UiTheme.dp(context, 4f) })
        root.addView(shockRow)

        val grantRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = UiTheme.marginTop(context, 6f)
        }
        grantRow.addView(UiTheme.pillButton(context, "+10k Coins & +10 Shards", p.surfaceHigh, p.coin, p.stroke, 11.5f) {
            controller.injectLiquidity(10_000L, 10L, "Injected +10k Coins / +10 Shards")
            dialog.dismiss()
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        root.addView(grantRow)

        // Seed Breakdown Inspector Shortcut (Sandbox import enabled ONLY here in LAB)
        root.addView(UiTheme.pillButton(context, "Inspect / Import Sandbox Clone", p.surfaceHigh, p.textPrimary, p.stroke, 11.5f) {
            val example = snap.cats.firstOrNull()?.canonicalSeed ?: "CAT-V1-8F3A91C044E2B719-3D4A"
            dialog.dismiss()
            Dialogs.showSeedInspector(context, example, controller, p, allowImport = true)
        }.apply { layoutParams = UiTheme.marginTop(context, 10f) })

        // Recent append-only Ledger log preview
        val ledgerCard = UiTheme.card(context, p, 12f, high = true).apply { layoutParams = UiTheme.marginTop(context, 12f) }
        ledgerCard.addView(UiTheme.label(context, "RECENT LEDGER ENTRIES", 10f, p.textSecondary, bold = true))
        ledgerEntries.forEach { e ->
            val r = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = UiTheme.marginTop(context, 4f)
            }
            r.addView(UiTheme.label(context, e.txType.label, 10.5f, p.textSecondary, singleLine = true), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            val cStr = (if (e.deltaCoins >= 0) "+" else "") + GameMath.formatCompact(e.deltaCoins) + "c"
            val cColor = if (e.deltaCoins >= 0) p.positive else p.negative
            r.addView(UiTheme.label(context, cStr, 10.5f, cColor, bold = true, tabular = true))
            ledgerCard.addView(r)
        }
        root.addView(ledgerCard)

        dialog.show()
    }
}
