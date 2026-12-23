package com.smolkat.seedpaw.ui

import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.smolkat.seedpaw.core.GameMath
import com.smolkat.seedpaw.core.GameSnapshot
import com.smolkat.seedpaw.core.Milestone
import com.smolkat.seedpaw.core.SkillMath
import com.smolkat.seedpaw.core.SkillType
import com.smolkat.seedpaw.data.GameController

/**
 * RuneScape-inspired Progress hub housing Skills & Level Unlocks, Milestones, and Catdex.
 */
class ProgressTab(
    private val context: Context,
    private val controller: GameController
) : LinearLayout(context) {

    private enum class SubTab(val label: String) {
        SKILLS("Skills"),
        MILESTONES("Milestones"),
        CATDEX("Catdex")
    }

    private var activeSub = SubTab.SKILLS
    private val subBar = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        val pad = UiTheme.dp(context, 14f)
        setPadding(pad, UiTheme.dp(context, 8f), pad, UiTheme.dp(context, 6f))
    }
    private val bodyHolder = FrameLayout(context)
    private val skillsScroll = ScrollView(context).apply { isVerticalScrollBarEnabled = false }
    private val skillsContent = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        val pad = UiTheme.dp(context, 14f)
        setPadding(pad, UiTheme.dp(context, 4f), pad, UiTheme.dp(context, 18f))
    }
    private val milestonesScroll = ScrollView(context).apply { isVerticalScrollBarEnabled = false }
    private val milestonesContent = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        val pad = UiTheme.dp(context, 14f)
        setPadding(pad, UiTheme.dp(context, 4f), pad, UiTheme.dp(context, 18f))
    }
    private val catdexTab = CatdexTab(context)

    private var lastSnap: GameSnapshot? = null
    private var lastPalette: Palette? = null
    private var lastSig = ""

    init {
        orientation = LinearLayout.VERTICAL
        skillsScroll.addView(skillsContent)
        milestonesScroll.addView(milestonesContent)
        addView(subBar, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        addView(bodyHolder, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        bodyHolder.addView(skillsScroll)
        bodyHolder.addView(milestonesScroll)
        bodyHolder.addView(catdexTab)
    }

    fun render(snap: GameSnapshot, p: Palette) {
        lastSnap = snap
        lastPalette = p
        skillsScroll.visibility = if (activeSub == SubTab.SKILLS) View.VISIBLE else View.GONE
        milestonesScroll.visibility = if (activeSub == SubTab.MILESTONES) View.VISIBLE else View.GONE
        catdexTab.visibility = if (activeSub == SubTab.CATDEX) View.VISIBLE else View.GONE

        val sig = buildString {
            append(activeSub.name).append('|')
            append(snap.themeMode.name).append('|')
            append(snap.totalLevel).append('|')
            for (s in SkillType.entries) append(snap.skillXp[s] ?: 0L).append(',')
            append('|').append(snap.claimedMilestones.size).append('|')
            append(snap.cats.size).append('|').append(snap.metrics.totalFusions).append('|')
            append(snap.totalTrades).append('|').append(snap.catdexStamps.size)
        }
        if (sig == lastSig) return
        lastSig = sig

        rebuildSubBar(snap, p)
        when (activeSub) {
            SubTab.SKILLS -> renderSkills(snap, p)
            SubTab.MILESTONES -> renderMilestones(snap, p)
            SubTab.CATDEX -> catdexTab.render(snap, p)
        }
    }

    private fun rebuildSubBar(snap: GameSnapshot, p: Palette) {
        subBar.removeAllViews()
        for (st in SubTab.entries) {
            val selected = st == activeSub
            val unclaimedCount = if (st == SubTab.MILESTONES) {
                Milestone.entries.count { m ->
                    !snap.claimedMilestones.contains(m) && Dialogs.milestoneProgress(snap, m) >= m.target
                }
            } else 0
            val label = if (unclaimedCount > 0) "${st.label} ($unclaimedCount)" else st.label
            val btn = UiTheme.chip(
                context,
                label,
                selected,
                p,
                p.accent,
                compact = false
            ) {
                if (activeSub != st) {
                    SoundEngine.playTap()
                    activeSub = st
                    lastSig = ""
                    lastSnap?.let { s -> lastPalette?.let { pal -> render(s, pal) } }
                }
            }
            subBar.addView(btn, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                if (st.ordinal > 0) leftMargin = UiTheme.dp(context, 6f)
            })
        }
    }

    private fun renderSkills(snap: GameSnapshot, p: Palette) {
        skillsContent.removeAllViews()
        val maxTotal = SkillType.entries.size * SkillMath.MAX_LEVEL

        val hero = UiTheme.card(context, p)
        val heroRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val titleCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        }
        titleCol.addView(UiTheme.label(context, "Total Level ${snap.totalLevel} / $maxTotal", 17f, p.coin, bold = true))
        titleCol.addView(UiTheme.label(context, "Exponential RuneScape-style mastery • Lv 1 → 50", 11.5f, p.textSecondary))
        heroRow.addView(titleCol)
        heroRow.addView(UiTheme.chip(context, snap.sanctuaryRoom.displayName, false, p, p.accent, compact = true) {})
        hero.addView(heroRow)
        skillsContent.addView(hero)

        for (skill in SkillType.entries) {
            val xp = snap.skillXp[skill] ?: 0L
            val lv = snap.skillLevel(skill)
            val floorXp = SkillMath.xpForLevel(lv)
            val nextXp = SkillMath.xpForLevel((lv + 1).coerceAtMost(SkillMath.MAX_LEVEL))
            val span = (nextXp - floorXp).coerceAtLeast(1L)
            val frac = if (lv >= SkillMath.MAX_LEVEL) 1f else ((xp - floorXp).toFloat() / span.toFloat()).coerceIn(0f, 1f)

            val card = UiTheme.card(context, p).apply {
                layoutParams = UiTheme.marginTop(context, 10f)
            }
            val top = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val infoCol = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
            }
            infoCol.addView(UiTheme.label(context, skill.displayName, 15.5f, p.textPrimary, bold = true))
            infoCol.addView(UiTheme.label(context, skill.summary, 11.5f, p.textSecondary))
            top.addView(infoCol)

            val lvBadge = UiTheme.chip(
                context,
                "Lv $lv / ${SkillMath.MAX_LEVEL}",
                false,
                p,
                skill.accentArgb,
                compact = false
            ) {}
            top.addView(lvBadge)
            card.addView(top)

            val xpLine = if (lv >= SkillMath.MAX_LEVEL) {
                "MAX LEVEL REACHED • ${GameMath.formatCompact(xp)} XP"
            } else {
                "XP: ${GameMath.formatCompact(xp)} / ${GameMath.formatCompact(nextXp)}  (${GameMath.formatCompact((nextXp - xp).coerceAtLeast(0L))} to Lv ${lv + 1})"
            }
            card.addView(UiTheme.label(context, xpLine, 11f, p.textSecondary).apply {
                layoutParams = UiTheme.marginTop(context, 6f)
            })

            // Progress Bar
            val barRadius = UiTheme.dp(context, 6f).toFloat()
            val bar = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                background = UiTheme.roundedBg(p.surfaceHigh, barRadius, p.stroke, UiTheme.dp(context, 1f).coerceAtLeast(1))
                layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, UiTheme.dp(context, 8f)).apply {
                    topMargin = UiTheme.dp(context, 4f)
                }
            }
            bar.addView(View(context).apply {
                background = UiTheme.roundedBg(skill.accentArgb, barRadius)
            }, LayoutParams(0, LayoutParams.MATCH_PARENT, frac.coerceAtLeast(0.02f)))
            bar.addView(View(context), LayoutParams(0, LayoutParams.MATCH_PARENT, (1f - frac).coerceAtLeast(0f)))
            card.addView(bar)

            // Unlock Roadmap
            val unlocks = SkillMath.UNLOCKS.filter { it.skill == skill }
            if (unlocks.isNotEmpty()) {
                card.addView(UiTheme.divider(context, p).apply {
                    layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, UiTheme.dp(context, 1f)).apply {
                        topMargin = UiTheme.dp(context, 8f)
                        bottomMargin = UiTheme.dp(context, 6f)
                    }
                })
                for (u in unlocks) {
                    val done = lv >= u.level
                    val row = LinearLayout(context).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        val topM = UiTheme.dp(context, 3f)
                        setPadding(0, topM, 0, topM)
                    }
                    val tag = UiTheme.label(
                        context,
                        if (done) "✓ Lv ${u.level}" else "○ Lv ${u.level}",
                        11.5f,
                        if (done) p.positive else p.textSecondary,
                        bold = true
                    ).apply {
                        layoutParams = LayoutParams(UiTheme.dp(context, 56f), LayoutParams.WRAP_CONTENT)
                    }
                    val descCol = LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL
                        layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
                    }
                    descCol.addView(UiTheme.label(context, u.title, 12.5f, if (done) p.textPrimary else p.textSecondary, bold = done))
                    descCol.addView(UiTheme.label(context, u.desc, 11f, p.textSecondary))
                    row.addView(tag)
                    row.addView(descCol)
                    card.addView(row)
                }
            }
            skillsContent.addView(card)
        }
    }

    private fun renderMilestones(snap: GameSnapshot, p: Palette) {
        milestonesContent.removeAllViews()
        val claimedCount = snap.claimedMilestones.size
        val head = UiTheme.card(context, p)
        head.addView(UiTheme.label(context, "Sanctuary Milestones ($claimedCount / ${Milestone.entries.size})", 16f, p.textPrimary, bold = true))
        head.addView(UiTheme.label(context, "Long-term goals awarding Coins & Catnip Shards as your Sanctuary grows.", 11.5f, p.textSecondary))
        milestonesContent.addView(head)

        for (m in Milestone.entries) {
            val claimed = snap.claimedMilestones.contains(m)
            val progress = Dialogs.milestoneProgress(snap, m)
            val ready = !claimed && progress >= m.target
            val row = UiTheme.card(context, p, 16f, high = ready).apply {
                layoutParams = UiTheme.marginTop(context, 8f)
                val pad = UiTheme.dp(context, 12f)
                setPadding(pad, pad, pad, pad)
            }
            val top = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val col = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
            }
            col.addView(UiTheme.label(context, m.title, 13.5f, if (claimed) p.positive else p.textPrimary, bold = true))
            col.addView(UiTheme.label(context, "${m.desc} (${minOf(progress, m.target)}/${m.target})", 11.5f, p.textSecondary))
            val rewardText = buildString {
                append("+${GameMath.formatCompact(m.rewardCoins)}c")
                if (m.rewardShards > 0L) append(" +${m.rewardShards}s")
            }
            col.addView(UiTheme.label(context, "Reward: $rewardText", 11.5f, p.coin, bold = true))
            top.addView(col)

            when {
                claimed -> top.addView(UiTheme.chip(context, "Claimed", true, p, p.positive, compact = true) {})
                ready -> top.addView(UiTheme.pillButton(context, "Claim", p.positive, UiTheme.onAccent(p), sizeSp = 12f) {
                    controller.claimMilestone(m) {
                        SoundEngine.playLevelUp()
                        UiTheme.celebrateHaptic(this)
                    }
                })
                else -> top.addView(UiTheme.chip(context, "$progress/${m.target}", false, p, p.textSecondary, compact = true) {})
            }
            row.addView(top)
            milestonesContent.addView(row)
        }
    }
}
