package com.smolkat.seedpaw.ui

import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.text.InputType
import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.smolkat.seedpaw.core.CatEntity
import com.smolkat.seedpaw.core.CatGenerator
import com.smolkat.seedpaw.core.CoatPattern
import com.smolkat.seedpaw.core.CommodityType
import com.smolkat.seedpaw.core.GameMath
import com.smolkat.seedpaw.core.MarketEngine
import com.smolkat.seedpaw.core.OrderSide
import com.smolkat.seedpaw.core.Rarity
import com.smolkat.seedpaw.core.SeedCodec
import com.smolkat.seedpaw.core.ThemeMode
import com.smolkat.seedpaw.data.GameController

object Dialogs {
    fun showCatDetail(context: Context, cat: CatEntity, controller: GameController, p: Palette) {
        val traits = cat.traits
        val fairVal = MarketEngine.estimateCatFairValue(traits)
        val snap = controller.snapshot
        val matchingBounties = snap.traitBounties.filter {
            !it.isPlayer && !cat.isListed && MarketEngine.matchesBounty(traits, it)
        }

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(p.surface)
            val pad = UiTheme.dp(context, 18f)
            setPadding(pad, pad, pad, pad)
        }

        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(CatCanvasView(context).apply {
            this.traits = traits
            showPurrParticles = true
            layoutParams = LinearLayout.LayoutParams(UiTheme.dp(context, 92f), UiTheme.dp(context, 92f))
        })
        val meta = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(UiTheme.dp(context, 12f), 0, 0, 0)
        }
        meta.addView(UiTheme.label(context, traits.displayName, 19f, p.textPrimary, bold = true))
        meta.addView(UiTheme.label(context, "${traits.rarity.displayName} • ${traits.pattern.displayName}", 13f, traits.rarity.colorArgb, bold = true))
        meta.addView(UiTheme.label(context, "+${traits.baseYieldPerMin} Coins/min  •  Est. ${GameMath.formatCoins(fairVal)}", 12f, p.coin, tabular = true))
        meta.addView(UiTheme.label(context, "Perk: ${traits.perk.displayName} (${traits.perk.shortDesc})", 11.5f, p.textSecondary))
        header.addView(meta, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        root.addView(header)

        // Canonical Seed Box (tap to copy)
        val seedCard = UiTheme.card(context, p, 12f, high = true).apply {
            layoutParams = UiTheme.marginTop(context, 12f)
            setOnClickListener {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("cat_seed", traits.canonicalSeed))
                Toast.makeText(context, "Copied seed", Toast.LENGTH_SHORT).show()
            }
        }
        seedCard.addView(UiTheme.label(context, "VERIFIABLE SEED (TAP TO COPY)", 10f, p.textSecondary, bold = true))
        seedCard.addView(UiTheme.label(context, traits.canonicalSeed, 12.5f, p.accent, bold = true, tabular = true))
        root.addView(seedCard)

        val stats = UiTheme.label(
            context,
            "Ears: ${traits.earShape.displayName}  •  Tail: ${traits.tailType.displayName}  •  Build: ${traits.bodyBuild.displayName}\n" +
                "Eyes: ${traits.eyeStyle.displayName}  •  Roll: ${traits.rarityRollBps}/10000  •  Origin: ${cat.origin}",
            12f, p.textSecondary
        ).apply {
            layoutParams = UiTheme.marginTop(context, 10f)
        }
        root.addView(stats)

        val dialog = AlertDialog.Builder(context)
            .setView(ScrollView(context).apply { addView(root) })
            .setNegativeButton("Close", null)
            .create()

        if (!cat.isListed) {
            val priceRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = UiTheme.marginTop(context, 12f)
            }
            val priceInput = EditText(context).apply {
                inputType = InputType.TYPE_CLASS_NUMBER
                setText(fairVal.toString())
                setTextColor(p.textPrimary)
                setHintTextColor(p.textSecondary)
                hint = "Ask price"
                background = UiTheme.roundedBg(p.surfaceHigh, UiTheme.dp(context, 10f).toFloat(), p.stroke, 1)
                val ph = UiTheme.dp(context, 10f)
                setPadding(ph, ph, ph, ph)
            }
            priceRow.addView(priceInput, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            priceRow.addView(UiTheme.pillButton(context, "List Seed", p.accent, 0xFF100F1B.toInt()) {
                val price = priceInput.text.toString().toLongOrNull() ?: fairVal
                if (controller.listCat(cat.id, price)) {
                    dialog.dismiss()
                }
            }.apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { leftMargin = UiTheme.dp(context, 8f) }
            })
            root.addView(priceRow)

            if (matchingBounties.isNotEmpty()) {
                val best = matchingBounties.maxByOrNull { it.offerCoins }!!
                root.addView(UiTheme.pillButton(
                    context,
                    "Instant Fill Bounty (+${GameMath.formatCoins(best.offerCoins)} gross)",
                    p.positive, 0xFF0A1412.toInt()
                ) {
                    if (controller.fulfillBounty(best.id, cat.id)) {
                        UiTheme.celebrateHaptic(root)
                        dialog.dismiss()
                    }
                }.apply { layoutParams = UiTheme.marginTop(context, 10f) })
            }
        } else {
            root.addView(UiTheme.label(context, "Currently listed on the Cat Seed Market.", 12f, p.warning, bold = true).apply {
                layoutParams = UiTheme.marginTop(context, 10f)
            })
        }

        dialog.show()
    }

    fun showCommodityOrderDialog(
        context: Context,
        commodity: CommodityType,
        defaultSide: OrderSide,
        refPrice: Long,
        controller: GameController,
        p: Palette
    ) {
        var side = defaultSide
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(p.surface)
            val pad = UiTheme.dp(context, 18f)
            setPadding(pad, pad, pad, pad)
        }
        root.addView(UiTheme.label(context, "Trade ${commodity.displayName}", 18f, p.textPrimary, bold = true))
        root.addView(UiTheme.label(context, "Ref price: ${GameMath.formatCoins(refPrice)} Coins • Tax ${GameMath.formatBps(controller.snapshot.effectiveTaxBps)}", 12f, p.textSecondary, tabular = true))

        val sideRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = UiTheme.marginTop(context, 12f)
        }
        lateinit var buyChip: TextView
        lateinit var sellChip: TextView
        fun refreshChips() {
            buyChip.setTextColor(if (side == OrderSide.BUY) p.positive else p.textSecondary)
            buyChip.background = UiTheme.roundedBg(
                if (side == OrderSide.BUY) UiTheme.withAlpha(p.positive, 45) else p.surfaceHigh,
                UiTheme.dp(context, 12f).toFloat(),
                if (side == OrderSide.BUY) p.positive else p.stroke, 2
            )
            sellChip.setTextColor(if (side == OrderSide.SELL) p.negative else p.textSecondary)
            sellChip.background = UiTheme.roundedBg(
                if (side == OrderSide.SELL) UiTheme.withAlpha(p.negative, 45) else p.surfaceHigh,
                UiTheme.dp(context, 12f).toFloat(),
                if (side == OrderSide.SELL) p.negative else p.stroke, 2
            )
        }
        buyChip = UiTheme.chip(context, "BUY BID", side == OrderSide.BUY, p, p.positive) {
            side = OrderSide.BUY; refreshChips()
        }
        sellChip = UiTheme.chip(context, "SELL ASK", side == OrderSide.SELL, p, p.negative) {
            side = OrderSide.SELL; refreshChips()
        }
        sideRow.addView(buyChip, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = UiTheme.dp(context, 6f) })
        sideRow.addView(sellChip, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { leftMargin = UiTheme.dp(context, 6f) })
        root.addView(sideRow)
        refreshChips()

        root.addView(UiTheme.label(context, "Limit Price (Coins)", 11.5f, p.textSecondary).apply { layoutParams = UiTheme.marginTop(context, 12f) })
        val priceInput = EditText(context).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            setText(refPrice.toString())
            setTextColor(p.textPrimary)
            background = UiTheme.roundedBg(p.surfaceHigh, UiTheme.dp(context, 10f).toFloat(), p.stroke, 1)
            val pad = UiTheme.dp(context, 10f)
            setPadding(pad, pad, pad, pad)
        }
        root.addView(priceInput)

        root.addView(UiTheme.label(context, "Quantity (owned: ${controller.snapshot.commodities[commodity] ?: 0L})", 11.5f, p.textSecondary).apply { layoutParams = UiTheme.marginTop(context, 10f) })
        val qtyInput = EditText(context).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            setText("1")
            setTextColor(p.textPrimary)
            background = UiTheme.roundedBg(p.surfaceHigh, UiTheme.dp(context, 10f).toFloat(), p.stroke, 1)
            val pad = UiTheme.dp(context, 10f)
            setPadding(pad, pad, pad, pad)
        }
        root.addView(qtyInput)

        val dialog = AlertDialog.Builder(context)
            .setView(root)
            .setNegativeButton("Cancel", null)
            .create()

        root.addView(UiTheme.pillButton(context, "Submit Order", p.accent, 0xFF100F1B.toInt()) {
            val price = priceInput.text.toString().toLongOrNull() ?: refPrice
            val qty = qtyInput.text.toString().toLongOrNull() ?: 1L
            val fill = controller.placeCommodityOrder(commodity, side, price, qty)
            if (fill != null) {
                if (fill.matchedQty > 0L) UiTheme.celebrateHaptic(root)
                dialog.dismiss()
            }
        }.apply { layoutParams = UiTheme.marginTop(context, 14f) })

        dialog.show()
    }

    fun showCreateBountyDialog(context: Context, controller: GameController, p: Palette) {
        var selectedRarity = Rarity.RARE
        var selectedPattern: CoatPattern? = CoatPattern.TABBY

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(p.surface)
            val pad = UiTheme.dp(context, 18f)
            setPadding(pad, pad, pad, pad)
        }
        root.addView(UiTheme.label(context, "Post Trait Bounty", 18f, p.textPrimary, bold = true))
        root.addView(UiTheme.label(context, "Auto-matches any listed cat meeting your criteria. Coins are escrowed safely.", 12f, p.textSecondary))

        root.addView(UiTheme.label(context, "Minimum Rarity", 11.5f, p.textSecondary, bold = true).apply { layoutParams = UiTheme.marginTop(context, 10f) })
        val rarRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        val rarChips = mutableListOf<Pair<Rarity, TextView>>()
        fun updateRar() {
            for ((r, tv) in rarChips) {
                val active = r == selectedRarity
                tv.setTextColor(if (active) r.colorArgb else p.textSecondary)
                tv.background = UiTheme.roundedBg(
                    if (active) UiTheme.withAlpha(r.colorArgb, 45) else p.surfaceHigh,
                    UiTheme.dp(context, 10f).toFloat(),
                    if (active) r.colorArgb else p.stroke, 1
                )
            }
        }
        listOf(Rarity.COMMON, Rarity.UNCOMMON, Rarity.RARE, Rarity.EPIC, Rarity.MYTHIC).forEach { r ->
            val tv = UiTheme.chip(context, r.displayName.take(4), r == selectedRarity, p, r.colorArgb, compact = true) {
                selectedRarity = r; updateRar()
            }
            rarChips.add(r to tv)
            rarRow.addView(tv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = UiTheme.dp(context, 4f) })
        }
        root.addView(rarRow)

        root.addView(UiTheme.label(context, "Required Pattern (optional)", 11.5f, p.textSecondary, bold = true).apply { layoutParams = UiTheme.marginTop(context, 10f) })
        val patRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        val patOptions = listOf<CoatPattern?>(null, CoatPattern.TABBY, CoatPattern.CALICO, CoatPattern.SIAMESE, CoatPattern.COSMIC)
        val patChips = mutableListOf<Pair<CoatPattern?, TextView>>()
        fun updatePat() {
            for ((pat, tv) in patChips) {
                val active = pat == selectedPattern
                tv.setTextColor(if (active) p.accent else p.textSecondary)
                tv.background = UiTheme.roundedBg(
                    if (active) p.accentSoft else p.surfaceHigh,
                    UiTheme.dp(context, 10f).toFloat(),
                    if (active) p.accent else p.stroke, 1
                )
            }
        }
        patOptions.forEach { pat ->
            val label = pat?.displayName?.take(4) ?: "Any"
            val tv = UiTheme.chip(context, label, pat == selectedPattern, p, p.accent, compact = true) {
                selectedPattern = pat; updatePat()
            }
            patChips.add(pat to tv)
            patRow.addView(tv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = UiTheme.dp(context, 4f) })
        }
        root.addView(patRow)

        val minYieldInput = EditText(context).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            setText("18")
            setTextColor(p.textPrimary)
            hint = "Min Coins/min"
            background = UiTheme.roundedBg(p.surfaceHigh, UiTheme.dp(context, 10f).toFloat(), p.stroke, 1)
            val pad = UiTheme.dp(context, 10f); setPadding(pad, pad, pad, pad)
        }
        root.addView(UiTheme.label(context, "Minimum Yield (/min)", 11.5f, p.textSecondary).apply { layoutParams = UiTheme.marginTop(context, 10f) })
        root.addView(minYieldInput)

        val offerInput = EditText(context).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            setText("850")
            setTextColor(p.textPrimary)
            hint = "Offer Coins"
            background = UiTheme.roundedBg(p.surfaceHigh, UiTheme.dp(context, 10f).toFloat(), p.stroke, 1)
            val pad = UiTheme.dp(context, 10f); setPadding(pad, pad, pad, pad)
        }
        root.addView(UiTheme.label(context, "Bounty Offer (Coins)", 11.5f, p.textSecondary).apply { layoutParams = UiTheme.marginTop(context, 10f) })
        root.addView(offerInput)

        val dialog = AlertDialog.Builder(context).setView(root).setNegativeButton("Cancel", null).create()
        root.addView(UiTheme.pillButton(context, "Escrow & Post Bounty", p.accent, 0xFF100F1B.toInt()) {
            val minY = minYieldInput.text.toString().toLongOrNull() ?: 1L
            val offer = offerInput.text.toString().toLongOrNull() ?: 60L
            if (controller.postBounty(selectedRarity, selectedPattern, minY, offer)) dialog.dismiss()
        }.apply { layoutParams = UiTheme.marginTop(context, 14f) })
        dialog.show()
    }

    fun showThemePicker(context: Context, controller: GameController, p: Palette) {
        val modes = ThemeMode.entries
        val names = modes.map { "${it.label} Theme" }.toTypedArray()
        AlertDialog.Builder(context)
            .setTitle("Appearance")
            .setItems(names) { _, idx -> controller.setThemeMode(modes[idx]) }
            .show()
    }

    fun showSeedInspector(context: Context, initialSeed: String, controller: GameController, p: Palette, allowImport: Boolean = false) {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(p.surface)
            val pad = UiTheme.dp(context, 18f)
            setPadding(pad, pad, pad, pad)
        }
        root.addView(UiTheme.label(context, "Canonical Seed Verifier", 18f, p.textPrimary, bold = true))
        val input = EditText(context).apply {
            setText(initialSeed)
            hint = "CAT-V1-8F3A91C044E2B719-3D4A"
            setTextColor(p.textPrimary)
            setHintTextColor(p.textSecondary)
            textSize = 12.5f
            background = UiTheme.roundedBg(p.surfaceHigh, UiTheme.dp(context, 10f).toFloat(), p.stroke, 1)
            val pad = UiTheme.dp(context, 10f); setPadding(pad, pad, pad, pad)
            layoutParams = UiTheme.marginTop(context, 10f)
        }
        root.addView(input)

        val preview = CatCanvasView(context).apply {
            layoutParams = LinearLayout.LayoutParams(UiTheme.dp(context, 110f), UiTheme.dp(context, 110f)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = UiTheme.dp(context, 10f)
            }
        }
        val info = UiTheme.label(context, "Tap Verify to check CRC-16 and decode traits.", 12f, p.textSecondary)
        root.addView(preview)
        root.addView(info)

        fun decode() {
            val res = SeedCodec.parse(input.text.toString())
            res.onSuccess { raw ->
                val t = CatGenerator.fromRawSeed(raw)
                preview.traits = t
                info.setTextColor(p.positive)
                info.text = "✓ CRC-16 Valid • ${t.displayName}\n${t.rarity.displayName} ${t.pattern.displayName} • ${t.baseYieldPerMin}/min • ${t.perk.displayName}\n${t.earShape.displayName} ears, ${t.tailType.displayName} tail, ${t.bodyBuild.displayName}, ${t.eyeStyle.displayName} eyes"
            }.onFailure { err ->
                preview.traits = null
                info.setTextColor(p.negative)
                info.text = "✗ ${err.message}"
            }
        }
        decode()

        val btnRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = UiTheme.marginTop(context, 12f)
        }
        btnRow.addView(UiTheme.pillButton(context, "Verify CRC", p.surfaceHigh, p.textPrimary, p.stroke) { decode() },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = UiTheme.dp(context, 6f) })

        val dialog = AlertDialog.Builder(context).setView(root).setNegativeButton("Close", null).create()
        if (allowImport) {
            btnRow.addView(UiTheme.pillButton(context, "Import Clone", p.accent, 0xFF100F1B.toInt()) {
                if (controller.importSeedSandbox(input.text.toString()) != null) dialog.dismiss()
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { leftMargin = UiTheme.dp(context, 6f) })
        }
        root.addView(btnRow)
        dialog.show()
    }
}
