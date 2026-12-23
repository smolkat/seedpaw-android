package com.smolkat.seedpaw.ui

import android.content.Context
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import com.smolkat.seedpaw.core.CatGenerator
import com.smolkat.seedpaw.core.CoatPattern
import com.smolkat.seedpaw.core.GameMath
import com.smolkat.seedpaw.core.GameSnapshot
import com.smolkat.seedpaw.core.Rarity
import com.smolkat.seedpaw.core.SplitMix64

/**
 * Permanent Collection Log (Catdex).
 * Crucial rule: stamps and bonuses stay unlocked even after selling or trading cats!
 */
class CatdexTab(private val context: Context) : ScrollView(context) {
    private val content = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        val pad = UiTheme.dp(context, 14f)
        setPadding(pad, UiTheme.dp(context, 8f), pad, UiTheme.dp(context, 24f))
    }
    private var lastSignature = ""

    init {
        isVerticalScrollBarEnabled = false
        addView(content)
    }

    fun render(snap: GameSnapshot, p: Palette) {
        val totalSlots = Rarity.entries.size * CoatPattern.entries.size
        val unlocked = snap.catdexStamps.size
        val sig = "${snap.themeMode.name}|$unlocked|${snap.catdexStamps.hashCode()}"
        if (sig == lastSignature) return
        lastSignature = sig
        content.removeAllViews()

        val header = UiTheme.card(context, p)
        header.addView(UiTheme.label(context, "PERMANENT CATDEX LOG", 11f, p.textSecondary, bold = true))
        header.addView(UiTheme.label(context, "$unlocked / $totalSlots Discovered", 20f, p.textPrimary, bold = true, tabular = true))
        header.addView(
            UiTheme.label(
                context,
                "Account-wide Yield Bonus: +${GameMath.formatBps(unlocked * GameMath.CATDEX_YIELD_BPS_PER_STAMP)}\n" +
                    "Once stamped, bonuses remain unlocked forever — even if you trade or fuse the cat!",
                12f, p.positive
            )
        )
        content.addView(header)

        for (rarity in Rarity.entries) {
            val card = UiTheme.card(context, p).apply { layoutParams = UiTheme.marginTop(context, 10f) }
            val rarUnlocked = CoatPattern.entries.count { snap.catdexStamps.contains("${rarity.name}:${it.name}") }
            val titleRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            titleRow.addView(UiTheme.label(context, rarity.displayName, 14f, rarity.colorArgb, bold = true), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            titleRow.addView(UiTheme.label(context, "$rarUnlocked / ${CoatPattern.entries.size}", 12f, p.textSecondary, tabular = true))
            card.addView(titleRow)

            val chipRow1 = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = UiTheme.marginTop(context, 8f)
            }
            val chipRow2 = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = UiTheme.marginTop(context, 6f)
            }
            CoatPattern.entries.forEachIndexed { idx, pattern ->
                val stamped = snap.catdexStamps.contains("${rarity.name}:${pattern.name}")
                val cell = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    val pad = UiTheme.dp(context, 7f)
                    setPadding(pad, pad, pad, pad)
                    background = UiTheme.roundedBg(
                        if (stamped) UiTheme.withAlpha(rarity.colorArgb, 36) else p.surfaceHigh,
                        UiTheme.dp(context, 14f).toFloat(),
                        if (stamped) rarity.colorArgb else p.stroke,
                        UiTheme.dp(context, 1f).coerceAtLeast(1)
                    )
                }
                if (stamped) {
                    val sampleCat = snap.cats.firstOrNull {
                        it.traits.rarity == rarity && it.traits.pattern == pattern
                    }?.traits ?: CatGenerator.findSeedMeetingRarity(
                        SplitMix64.mix64((rarity.ordinal * 97L + pattern.ordinal).toLong() xor 0xCA7D34L),
                        rarity,
                        rarity
                    ).copy(pattern = pattern)
                    val portrait = CatCanvasView(context).apply {
                        traits = sampleCat
                        animateIdle = false
                        layoutParams = LinearLayout.LayoutParams(UiTheme.dp(context, 34f), UiTheme.dp(context, 34f))
                    }
                    cell.addView(portrait)
                } else {
                    cell.addView(
                        UiTheme.label(context, "?", 18f, p.textSecondary, bold = true).apply {
                            gravity = Gravity.CENTER
                            layoutParams = LinearLayout.LayoutParams(UiTheme.dp(context, 34f), UiTheme.dp(context, 34f))
                        }
                    )
                }
                cell.addView(UiTheme.label(context, pattern.displayName, 11f, if (stamped) p.textPrimary else p.textSecondary, bold = stamped, singleLine = true))
                cell.addView(UiTheme.label(context, if (stamped) "Stamped ★" else "Undiscovered", 9.5f, if (stamped) rarity.colorArgb else p.textSecondary))
                val targetRow = if (idx < 3) chipRow1 else chipRow2
                targetRow.addView(cell, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx % 3 > 0) leftMargin = UiTheme.dp(context, 6f)
                })
            }
            card.addView(chipRow1)
            card.addView(chipRow2)
            content.addView(card)
        }
    }
}
