package com.smolkat.seedpaw.ui

import android.content.Context
import android.view.Gravity
import android.widget.LinearLayout
import com.smolkat.seedpaw.EditionConfig
import com.smolkat.seedpaw.core.GameMath
import com.smolkat.seedpaw.core.GamePhasePreset
import com.smolkat.seedpaw.core.GameSnapshot
import com.smolkat.seedpaw.core.LedgerEntry
import com.smolkat.seedpaw.core.Rarity
import com.smolkat.seedpaw.data.GameController

/**
 * Playtester Toolkit Drawer (active only in the `playtester` build flavor, stripped from `user` APK by R8):
 * - 1-tap Phase Presets (Early / Mid / Late / End Game)
 * - Mint any exact Rarity cat to test Fusion / Market / Visuals
 * - Simulate Offline Time Warp (+15m / +2h / +24h Away)
 * - Fast-forward Market ticks (+1h / +24h) & inject liquidity shocks
 * - Full Ledger Audit & Faucet-vs-Sink inflation telemetry
 */
object SandboxDrawer {
    fun show(context: Context, controller: GameController, p: Palette) {
        if (!EditionConfig.IS_PLAYTESTER) return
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
        root.addView(UiTheme.label(context, "PLAYTESTER TOOLKIT", 17f, p.accent, bold = true))
        root.addView(UiTheme.label(context, "Phase Jumpers, Economy Shocks & Ledger Telemetry", 12f, p.textSecondary))

        val dialog = UiTheme.themedDialog(context, p, root, closeText = "Close")

        // 1. Game Phase Presets (Early / Mid / Late / End Game)
        root.addView(UiTheme.label(context, "JUMP TO GAME PHASE", 10.5f, p.textSecondary, bold = true).apply { layoutParams = UiTheme.marginTop(context, 12f) })
        val presets = GamePhasePreset.entries
        for (i in presets.indices step 2) {
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = UiTheme.marginTop(context, 6f)
            }
            for (j in 0..1) {
                val pr = presets[i + j]
                row.addView(
                    UiTheme.pillButton(context, pr.label, p.surfaceHigh, p.accent, UiTheme.withAlpha(p.accent, 140), 11.5f) {
                        controller.applyPhasePreset(pr)
                        dialog.dismiss()
                    },
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (j == 0) rightMargin = UiTheme.dp(context, 4f) else leftMargin = UiTheme.dp(context, 4f)
                    }
                )
            }
            root.addView(row)
        }

        // 2. Quick Mint Any Rarity
        root.addView(UiTheme.label(context, "MINT EXACT RARITY CAT", 10.5f, p.textSecondary, bold = true).apply { layoutParams = UiTheme.marginTop(context, 12f) })
        val rarities = Rarity.entries
        for (i in rarities.indices step 3) {
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = UiTheme.marginTop(context, 6f)
            }
            for (j in 0..2) {
                val r = rarities[i + j]
                row.addView(
                    UiTheme.pillButton(context, r.displayName, p.surfaceHigh, r.colorArgb, r.colorArgb, 10.5f, compact = true) {
                        controller.mintRarityPlaytest(r)
                        dialog.dismiss()
                    },
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (j > 0) leftMargin = UiTheme.dp(context, 4f)
                    }
                )
            }
            root.addView(row)
        }

        // 3. Offline Progression & Market Time Warps
        root.addView(UiTheme.label(context, "SIMULATE OFFLINE AWAY", 10.5f, p.textSecondary, bold = true).apply { layoutParams = UiTheme.marginTop(context, 12f) })
        val offRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = UiTheme.marginTop(context, 6f)
        }
        listOf("15m" to 15, "2h" to 120, "24h" to 1440).forEachIndexed { idx, (lbl, mins) ->
            offRow.addView(
                UiTheme.pillButton(context, "+$lbl Away", p.surfaceHigh, p.positive, p.stroke, 11f) {
                    controller.simulateOfflineWarp(mins)
                    dialog.dismiss()
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx > 0) leftMargin = UiTheme.dp(context, 4f)
                }
            )
        }
        root.addView(offRow)

        // 3b. Skills & Tutorial Onboarding QA
        root.addView(UiTheme.label(context, "SKILLS & TUTORIAL QA", 10.5f, p.textSecondary, bold = true).apply { layoutParams = UiTheme.marginTop(context, 12f) })
        val skillQaRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = UiTheme.marginTop(context, 6f)
        }
        skillQaRow.addView(UiTheme.pillButton(context, "+2 All Skills", p.accent, UiTheme.onAccent(p), sizeSp = 11f) {
            controller.boostAllSkillsPlaytest(2)
            dialog.dismiss()
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = UiTheme.dp(context, 4f) })
        skillQaRow.addView(UiTheme.pillButton(context, "Reset Tutorial", p.surfaceHigh, p.textPrimary, p.stroke, 11f) {
            controller.setTutorialStagePlaytest(0)
            dialog.dismiss()
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { leftMargin = UiTheme.dp(context, 4f); rightMargin = UiTheme.dp(context, 4f) })
        skillQaRow.addView(UiTheme.pillButton(context, "Skip Tut", p.surfaceHigh, p.positive, p.stroke, 11f) {
            controller.setTutorialStagePlaytest(4)
            dialog.dismiss()
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.8f).apply { leftMargin = UiTheme.dp(context, 4f) })
        root.addView(skillQaRow)

        root.addView(UiTheme.label(context, "MARKET TIME WARP", 10.5f, p.textSecondary, bold = true).apply { layoutParams = UiTheme.marginTop(context, 12f) })
        val warpRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = UiTheme.marginTop(context, 6f)
        }
        warpRow.addView(UiTheme.pillButton(context, "+1h Tick", p.surfaceHigh, p.textPrimary, p.stroke, 11.5f) {
            controller.fastForwardMarket(1, label = "Advanced market +1 tick")
            dialog.dismiss()
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = UiTheme.dp(context, 4f) })
        warpRow.addView(UiTheme.pillButton(context, "+24h Warp", p.accent, UiTheme.onAccent(p), sizeSp = 11.5f) {
            controller.fastForwardMarket(24, label = "Fast-forwarded market +24 ticks")
            dialog.dismiss()
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { leftMargin = UiTheme.dp(context, 4f) })
        root.addView(warpRow)

        // 4. Liquidity Shocks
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
        grantRow.addView(UiTheme.pillButton(context, "+50k Coins & +25 Shards", p.surfaceHigh, p.coin, p.stroke, 11.5f) {
            controller.injectLiquidity(50_000L, 25L, "Injected +50k Coins / +25 Shards")
            dialog.dismiss()
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        root.addView(grantRow)

        root.addView(UiTheme.pillButton(context, "Inspect / Import Sandbox Clone", p.surfaceHigh, p.textPrimary, p.stroke, 11.5f) {
            val example = snap.cats.firstOrNull()?.canonicalSeed ?: "CAT-V1-8F3A91C044E2B719-3D4A"
            dialog.dismiss()
            Dialogs.showSeedInspector(context, example, controller, p, allowImport = true)
        }.apply { layoutParams = UiTheme.marginTop(context, 10f) })

        // 5. Mathematical Ledger Integrity & Faucet vs Sink Telemetry
        val auditCard = UiTheme.card(context, p, 14f, high = true).apply { layoutParams = UiTheme.marginTop(context, 12f) }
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
                11.5f, p.textPrimary, tabular = true
            )
        )
        root.addView(metricCard)

        val ledgerCard = UiTheme.card(context, p, 12f, high = true).apply { layoutParams = UiTheme.marginTop(context, 10f) }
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
