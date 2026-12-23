package com.smolkat.seedpaw.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.smolkat.seedpaw.core.CatEntity
import com.smolkat.seedpaw.core.CatGenerator
import com.smolkat.seedpaw.core.CoatPattern
import com.smolkat.seedpaw.core.CommodityType
import com.smolkat.seedpaw.core.GameMath
import com.smolkat.seedpaw.core.MarketEngine
import com.smolkat.seedpaw.core.MintedCatOutcome
import com.smolkat.seedpaw.core.OrderSide
import com.smolkat.seedpaw.core.Rarity
import com.smolkat.seedpaw.core.SeedCodec
import com.smolkat.seedpaw.core.ThemeMode
import com.smolkat.seedpaw.data.GameController

object Dialogs {
    fun showRevealModal(
        context: Context,
        outcome: MintedCatOutcome,
        headline: String,
        controller: GameController,
        p: Palette
    ) {
        val cat = outcome.cat
        val traits = cat.traits
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }

        root.addView(UiTheme.label(context, headline.uppercase(), 11f, traits.rarity.colorArgb, bold = true))
        root.addView(CatCanvasView(context).apply {
            this.traits = traits
            showPurrParticles = true
            layoutParams = LinearLayout.LayoutParams(UiTheme.dp(context, 136f), UiTheme.dp(context, 136f)).apply {
                topMargin = UiTheme.dp(context, 8f)
            }
        })
        root.addView(UiTheme.label(context, traits.displayName, 21f, p.textPrimary, bold = true))
        root.addView(
            UiTheme.label(
                context,
                "${traits.rarity.displayName} ${traits.pattern.displayName} • +${traits.baseYieldPerMin} Coins/min",
                13f, traits.rarity.colorArgb, bold = true, tabular = true
            )
        )
        root.addView(
            UiTheme.label(
                context,
                "Perk: ${traits.perk.displayName} (${traits.perk.shortDesc})",
                12f, p.textSecondary
            ).apply { layoutParams = UiTheme.marginTop(context, 4f) }
        )
        if (outcome.isNewCatdex) {
            val badge = UiTheme.label(
                context,
                "★ NEW CATDEX STAMP! +1.50% Permanent Yield",
                11.5f, p.positive, bold = true
            ).apply {
                gravity = Gravity.CENTER
                val pad = UiTheme.dp(context, 8f)
                setPadding(pad, pad / 2, pad, pad / 2)
                background = UiTheme.roundedBg(
                    UiTheme.withAlpha(p.positive, 36),
                    UiTheme.dp(context, 12f).toFloat(),
                    p.positive,
                    1
                )
                layoutParams = UiTheme.marginTop(context, 10f)
            }
            root.addView(badge)
        }
        val slotText = if (cat.inHabitat) "Placed directly into Active Habitat!" else "Habitat full — placed on Sanctuary Bench."
        root.addView(UiTheme.label(context, slotText, 11.5f, p.textSecondary).apply {
            layoutParams = UiTheme.marginTop(context, 8f)
        })

        val dialog = UiTheme.themedDialog(context, p, root, closeText = "Awesome!")
        root.addView(
            UiTheme.pillButton(context, "Inspect Seed & Market", p.surfaceHigh, p.accent, p.stroke, 12f) {
                dialog.dismiss()
                showCatDetail(context, cat, controller, p)
            }.apply { layoutParams = UiTheme.marginTop(context, 12f) }
        )
        dialog.show()
    }

    fun showCatDetail(context: Context, cat: CatEntity, controller: GameController, p: Palette) {
        val traits = cat.traits
        val fairVal = MarketEngine.estimateCatFairValue(traits)
        val snap = controller.snapshot
        val matchingBounties = snap.traitBounties.filter {
            !it.isPlayer && !cat.isListed && !cat.isSandbox && MarketEngine.matchesBounty(traits, it)
        }

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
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
        val statusTag = when {
            cat.isSandbox -> " [SANDBOX]"
            cat.isListed -> " [LISTED]"
            cat.inHabitat -> " [HABITAT]"
            else -> " [BENCH]"
        }
        meta.addView(UiTheme.label(context, "${traits.displayName}$statusTag", 17.5f, p.textPrimary, bold = true))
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

        val dialog = UiTheme.themedDialog(context, p, root, closeText = "Close")

        if (cat.isSandbox) {
            root.addView(
                UiTheme.label(
                    context,
                    "Sandbox preview clone — excluded from Habitat yield, Catdex stamps, Fusion, and Market trading.",
                    11.5f, p.warning, bold = true
                ).apply { layoutParams = UiTheme.marginTop(context, 12f) }
            )
        } else if (!cat.isListed) {
            val moveLabel = if (cat.inHabitat) "Move to Sanctuary Bench" else "Place in Active Habitat"
            root.addView(
                UiTheme.pillButton(context, moveLabel, p.surfaceHigh, p.textPrimary, p.stroke, 12f) {
                    controller.toggleCatHabitat(cat.id) { dialog.dismiss() }
                }.apply { layoutParams = UiTheme.marginTop(context, 12f) }
            )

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
            val netPreview = UiTheme.label(context, "", 11f, p.textSecondary, tabular = true).apply {
                layoutParams = UiTheme.marginTop(context, 6f)
            }
            fun updateNet() {
                val ask = priceInput.text.toString().toLongOrNull() ?: 0L
                val tax = GameMath.calculateMarketTax(ask, snap.marketSavvyCount)
                val net = (ask - tax).coerceAtLeast(0L)
                val cancelFee = GameMath.calculateCancelFee(ask)
                netPreview.text = "Est. net after ${GameMath.formatBps(snap.effectiveTaxBps)} tax: ${GameMath.formatCoins(net)}c  •  Cancel fee: ${GameMath.formatCoins(cancelFee)}c"
            }
            updateNet()
            priceInput.addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                override fun afterTextChanged(s: Editable?) = updateNet()
            })

            priceRow.addView(priceInput, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            priceRow.addView(UiTheme.pillButton(context, "List Seed", p.accent, 0xFF100F1B.toInt()) {
                val price = priceInput.text.toString().toLongOrNull() ?: fairVal
                controller.listCat(cat.id, price) { dialog.dismiss() }
            }.apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { leftMargin = UiTheme.dp(context, 8f) }
            })
            root.addView(priceRow)
            root.addView(netPreview)

            if (matchingBounties.isNotEmpty()) {
                val best = matchingBounties.maxByOrNull { it.offerCoins }!!
                root.addView(UiTheme.pillButton(
                    context,
                    "Instant Fill Bounty (+${GameMath.formatCoins(best.offerCoins)} gross)",
                    p.positive, 0xFF0A1412.toInt()
                ) {
                    controller.fulfillBounty(best.id, cat.id) {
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
        val snap = controller.snapshot
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        root.addView(UiTheme.label(context, "Trade ${commodity.displayName}", 18f, p.textPrimary, bold = true))
        root.addView(UiTheme.label(context, "Ref price: ${GameMath.formatCoins(refPrice)} Coins • Tax ${GameMath.formatBps(snap.effectiveTaxBps)}", 12f, p.textSecondary, tabular = true))

        val sideRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = UiTheme.marginTop(context, 12f)
        }
        lateinit var buyChip: TextView
        lateinit var sellChip: TextView
        val previewLabel = UiTheme.label(context, "", 11.5f, p.coin, bold = true, tabular = true).apply {
            layoutParams = UiTheme.marginTop(context, 10f)
        }

        lateinit var priceInput: EditText
        lateinit var qtyInput: EditText

        fun updatePreview() {
            val pr = priceInput.text.toString().toLongOrNull()?.coerceIn(commodity.minPrice, commodity.maxPrice) ?: 0L
            val q = qtyInput.text.toString().toLongOrNull()?.coerceAtLeast(0L) ?: 0L
            val gross = pr * q
            if (side == OrderSide.BUY) {
                previewLabel.setTextColor(p.coin)
                previewLabel.text = "Max escrow: ${GameMath.formatCoins(gross)} Coins (surplus refunded if filled cheaper)"
            } else {
                val tax = GameMath.calculateMarketTax(gross, snap.marketSavvyCount)
                val net = (gross - tax).coerceAtLeast(0L)
                previewLabel.setTextColor(p.positive)
                previewLabel.text = "Est. net: ${GameMath.formatCoins(net)} Coins (tax ${GameMath.formatCoins(tax)}c)"
            }
        }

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
            updatePreview()
        }

        root.addView(UiTheme.label(context, "Limit Price (Coins)", 11.5f, p.textSecondary).apply { layoutParams = UiTheme.marginTop(context, 12f) })
        priceInput = EditText(context).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            setText(refPrice.toString())
            setTextColor(p.textPrimary)
            background = UiTheme.roundedBg(p.surfaceHigh, UiTheme.dp(context, 10f).toFloat(), p.stroke, 1)
            val pad = UiTheme.dp(context, 10f)
            setPadding(pad, pad, pad, pad)
        }
        root.addView(UiTheme.label(context, "Quantity (owned: ${snap.commodities[commodity] ?: 0L})", 11.5f, p.textSecondary).apply { layoutParams = UiTheme.marginTop(context, 10f) })
        qtyInput = EditText(context).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            setText("1")
            setTextColor(p.textPrimary)
            background = UiTheme.roundedBg(p.surfaceHigh, UiTheme.dp(context, 10f).toFloat(), p.stroke, 1)
            val pad = UiTheme.dp(context, 10f)
            setPadding(pad, pad, pad, pad)
        }
        val watcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) = updatePreview()
        }
        priceInput.addTextChangedListener(watcher)
        qtyInput.addTextChangedListener(watcher)

        // Rebuild order: put sideRow above inputs cleanly
        root.removeAllViews()
        root.addView(UiTheme.label(context, "Trade ${commodity.displayName}", 18f, p.textPrimary, bold = true))
        root.addView(UiTheme.label(context, "Ref price: ${GameMath.formatCoins(refPrice)} Coins • Tax ${GameMath.formatBps(snap.effectiveTaxBps)}", 12f, p.textSecondary, tabular = true))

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
        root.addView(priceInput)
        root.addView(UiTheme.label(context, "Quantity (owned: ${snap.commodities[commodity] ?: 0L})", 11.5f, p.textSecondary).apply { layoutParams = UiTheme.marginTop(context, 10f) })
        root.addView(qtyInput)
        root.addView(previewLabel)

        val dialog = UiTheme.themedDialog(context, p, root, closeText = "Cancel")
        root.addView(UiTheme.pillButton(context, "Submit Order", p.accent, 0xFF100F1B.toInt()) {
            val price = priceInput.text.toString().toLongOrNull() ?: refPrice
            val qty = qtyInput.text.toString().toLongOrNull() ?: 1L
            controller.placeCommodityOrder(commodity, side, price, qty) { fill ->
                if (fill.matchedQty > 0L) UiTheme.celebrateHaptic(root)
                dialog.dismiss()
            }
        }.apply { layoutParams = UiTheme.marginTop(context, 12f) })

        dialog.show()
    }

    fun showCreateBountyDialog(context: Context, controller: GameController, p: Palette) {
        var selectedRarity = Rarity.RARE
        var selectedPattern: CoatPattern? = CoatPattern.TABBY

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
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

        val dialog = UiTheme.themedDialog(context, p, root, closeText = "Cancel")
        root.addView(UiTheme.pillButton(context, "Escrow & Post Bounty", p.accent, 0xFF100F1B.toInt()) {
            val minY = minYieldInput.text.toString().toLongOrNull() ?: 1L
            val offer = offerInput.text.toString().toLongOrNull() ?: 60L
            controller.postBounty(selectedRarity, selectedPattern, minY, offer) { dialog.dismiss() }
        }.apply { layoutParams = UiTheme.marginTop(context, 14f) })
        dialog.show()
    }

    fun showThemePicker(context: Context, controller: GameController, p: Palette) {
        val current = controller.snapshot.themeMode
        val root = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        root.addView(UiTheme.label(context, "Appearance & Tools", 18f, p.textPrimary, bold = true))
        root.addView(UiTheme.label(context, "Choose a palette or open seed/economy utilities", 12f, p.textSecondary))

        val dialog = UiTheme.themedDialog(context, p, root, closeText = "Close")
        ThemeMode.entries.forEach { mode ->
            val active = mode == current
            root.addView(
                UiTheme.chip(context, "${mode.label} Theme${if (active) " ✓" else ""}", active, p, p.accent) {
                    controller.setThemeMode(mode)
                    dialog.dismiss()
                }.apply { layoutParams = UiTheme.marginTop(context, 8f) }
            )
        }
        root.addView(UiTheme.divider(context, p))
        root.addView(
            UiTheme.pillButton(context, "Inspect CAT-V1 Seed", p.surfaceHigh, p.textPrimary, p.stroke, 12f) {
                dialog.dismiss()
                val example = controller.snapshot.cats.firstOrNull()?.canonicalSeed ?: "CAT-V1-8F3A91C044E2B719-3D4A"
                showSeedInspector(context, example, controller, p, allowImport = false)
            }.apply { layoutParams = UiTheme.marginTop(context, 4f) }
        )
        root.addView(
            UiTheme.pillButton(context, "Open Economy Lab (Debug)", p.accentSoft, p.accent, UiTheme.withAlpha(p.accent, 140), 12f) {
                dialog.dismiss()
                SandboxDrawer.show(context, controller, p)
            }.apply { layoutParams = UiTheme.marginTop(context, 8f) }
        )
        dialog.show()
    }

    fun showSeedInspector(context: Context, initialSeed: String, controller: GameController, p: Palette, allowImport: Boolean = false) {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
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
        btnRow.addView(
            UiTheme.pillButton(context, "Verify CRC", p.surfaceHigh, p.textPrimary, p.stroke) { decode() },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (allowImport) rightMargin = UiTheme.dp(context, 6f)
            }
        )

        val dialog = UiTheme.themedDialog(context, p, root, closeText = "Close")
        if (allowImport) {
            btnRow.addView(UiTheme.pillButton(context, "Sandbox Clone", p.accent, 0xFF100F1B.toInt()) {
                controller.importSeedSandbox(input.text.toString()) { dialog.dismiss() }
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { leftMargin = UiTheme.dp(context, 6f) })
            root.addView(UiTheme.label(context, "Sandbox clones preview only — no yield, Catdex, fusion, or market.", 10.5f, p.textSecondary).apply {
                layoutParams = UiTheme.marginTop(context, 6f)
            })
        }
        root.addView(btnRow)
        dialog.show()
    }
}
