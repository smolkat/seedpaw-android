package com.smolkat.seedpaw.ui

import android.content.Context
import android.view.Gravity
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import com.smolkat.seedpaw.core.GameMath
import com.smolkat.seedpaw.core.GameSnapshot
import com.smolkat.seedpaw.core.Milestone
import com.smolkat.seedpaw.core.SanctuaryChapter
import com.smolkat.seedpaw.core.SkillMath
import com.smolkat.seedpaw.core.SkillType
import com.smolkat.seedpaw.data.GameController

/**
 * Sanctuary Chronicles, Whisker Guild Mastery Skills, Milestones, and Catdex hub.
 */
class ProgressTab(
    private val context: Context,
    private val controller: GameController
) : LinearLayout(context) {

    private enum class SubTab(val label: String) {
        CHRONICLES("Chronicles"),
        SKILLS("Skills"),
        MILESTONES("Milestones"),
        CATDEX("Catdex")
    }

    private var activeSub = SubTab.CHRONICLES
    private val subBar = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        val pad = UiTheme.dp(context, 14f)
        setPadding(pad, UiTheme.dp(context, 8f), pad, UiTheme.dp(context, 6f))
    }
    private val bodyHolder = FrameLayout(context)
    private val chroniclesScroll = ScrollView(context).apply { isVerticalScrollBarEnabled = false }
    private val chroniclesContent = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        val pad = UiTheme.dp(context, 14f)
        setPadding(pad, UiTheme.dp(context, 4f), pad, UiTheme.dp(context, 18f))
    }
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
        chroniclesScroll.addView(chroniclesContent)
        skillsScroll.addView(skillsContent)
        milestonesScroll.addView(milestonesContent)
        addView(subBar, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        addView(bodyHolder, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        bodyHolder.addView(chroniclesScroll)
        bodyHolder.addView(skillsScroll)
        bodyHolder.addView(milestonesScroll)
        bodyHolder.addView(catdexTab)
    }

    fun render(snap: GameSnapshot, p: Palette) {
        lastSnap = snap
        lastPalette = p
        chroniclesScroll.visibility = if (activeSub == SubTab.CHRONICLES) View.VISIBLE else View.GONE
        skillsScroll.visibility = if (activeSub == SubTab.SKILLS) View.VISIBLE else View.GONE
        milestonesScroll.visibility = if (activeSub == SubTab.MILESTONES) View.VISIBLE else View.GONE
        catdexTab.visibility = if (activeSub == SubTab.CATDEX) View.VISIBLE else View.GONE

        val sig = buildString {
            append(activeSub.name).append('|')
            append(snap.themeMode.name).append('|')
            append(snap.totalLevel).append('|')
            for (s in SkillType.entries) append(snap.skillXp[s] ?: 0L).append(',')
            append('|').append(snap.claimedMilestones.size).append('|')
            append(snap.claimedChapters.size).append('|').append(snap.totalGearRanks).append('|')
            append(snap.totalScouts).append('|').append(snap.bossesCalmed).append('|')
            append(snap.ascensionStars).append('|').append(snap.gearInventory.size).append('|')
            append(snap.cats.size).append('|').append(snap.metrics.totalFusions).append('|')
            append(snap.totalTrades).append('|').append(snap.catdexStamps.size)
        }
        if (sig == lastSig) return
        lastSig = sig

        rebuildSubBar(snap, p)
        when (activeSub) {
            SubTab.CHRONICLES -> renderChronicles(snap, p)
            SubTab.SKILLS -> renderSkills(snap, p)
            SubTab.MILESTONES -> renderMilestones(snap, p)
            SubTab.CATDEX -> catdexTab.render(snap, p)
        }
    }

    private fun rebuildSubBar(snap: GameSnapshot, p: Palette) {
        subBar.removeAllViews()
        for (st in SubTab.entries) {
            val selected = st == activeSub
            val readyBadge = when (st) {
                SubTab.CHRONICLES -> SanctuaryChapter.entries.count { snap.isChapterReady(it) }
                SubTab.MILESTONES -> Milestone.entries.count { m ->
                    !snap.claimedMilestones.contains(m) && Dialogs.milestoneProgress(snap, m) >= m.target
                }
                else -> 0
            }
            val label = if (readyBadge > 0) "${st.label} ($readyBadge)" else st.label
            val btn = UiTheme.chip(
                context,
                label,
                selected,
                p,
                p.accent,
                compact = true
            ) {
                if (activeSub != st) {
                    SoundEngine.playTap()
                    activeSub = st
                    lastSig = ""
                    lastSnap?.let { s -> lastPalette?.let { pal -> render(s, pal) } }
                }
            }
            subBar.addView(btn, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                if (st.ordinal > 0) leftMargin = UiTheme.dp(context, 4f)
            })
        }
    }

    private fun renderChronicles(snap: GameSnapshot, p: Palette) {
        chroniclesContent.removeAllViews()
        val claimedCount = snap.claimedChapters.size
        val hero = UiTheme.card(context, p)
        hero.addView(RibbonHeaderView(context, "SANCTUARY CHRONICLES ($claimedCount / ${SanctuaryChapter.entries.size})", "Restore ancient Relics • Ascension ★${snap.ascensionStars}", p.accent, p))
        val bonusParts = mutableListOf<String>()
        val yBps = snap.claimedChapters.sumOf { it.yieldBonusBps }
        val fBps = snap.claimedChapters.sumOf { it.fusionDiscountBps }
        val stam = snap.claimedChapters.sumOf { it.extraStamina }
        if (yBps > 0) bonusParts.add("+${yBps / 100}% Yield")
        if (fBps > 0) bonusParts.add("-${fBps / 100}% Fusion Cost")
        if (stam > 0) bonusParts.add("+$stam Max ⚡")
        if (snap.ascensionStars > 0) bonusParts.add("★${snap.ascensionStars} (+${snap.ascensionStars * 15}%Y / +${snap.ascensionStars * 20}%L)")
        hero.addView(
            UiTheme.label(
                context,
                if (bonusParts.isEmpty()) "Claim Chapter Relics to unlock permanent Sanctuary blessings." else "Active Relics: ${bonusParts.joinToString(" • ")}",
                12f,
                if (bonusParts.isEmpty()) p.textSecondary else p.positive,
                bold = bonusParts.isNotEmpty()
            ).apply { layoutParams = UiTheme.marginTop(context, 8f) }
        )
        if (snap.canAscend) {
            hero.addView(
                UiTheme.pillButton(
                    context,
                    "✦ Ascend Sanctuary (★${snap.ascensionStars} → ★${snap.ascensionStars + 1})",
                    0xFFC084FC.toInt(),
                    UiTheme.onAccent(p),
                    sizeSp = 11.5f
                ) {
                    val body = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
                    body.addView(UiTheme.label(context, "ASCEND TO ★${snap.ascensionStars + 1} ASTRAL STAR", 16f, 0xFFC084FC.toInt(), bold = true))
                    body.addView(UiTheme.label(
                        context,
                        "• Gain permanent +15% Yield, +20% Loot, +15% Boss DMG & +5% Unique Luck.\n" +
                            "• Keep ALL Gear, Uniques, Skills, Catdex & Relics.\n" +
                            "• Coins reset to ${GameMath.formatCoins(2_400L * (snap.ascensionStars + 1))}c (current: ${GameMath.formatCompact(snap.coins)}c).",
                        12f, p.textPrimary
                    ).apply { layoutParams = UiTheme.marginTop(context, 8f) })
                    val dlg = UiTheme.themedDialog(context, p, body, closeText = "Cancel")
                    body.addView(UiTheme.pillButton(context, "Confirm Ascension ✦", 0xFFC084FC.toInt(), UiTheme.onAccent(p), sizeSp = 12.5f) {
                        dlg.dismiss()
                        SoundEngine.playLevelUp()
                        controller.ascendSanctuary { UiTheme.celebrateHaptic(this) }
                    }.apply { layoutParams = UiTheme.marginTop(context, 12f) })
                    dlg.show()
                }.apply { layoutParams = UiTheme.marginTop(context, 8f) }
            )
        } else if (snap.ascensionStars > 0) {
            hero.addView(
                UiTheme.label(
                    context,
                    "Next Ascension ★${snap.ascensionStars + 1}: Need ${GameMath.formatCompact(snap.ascensionCoinReq)}c & ${snap.mythicOrHigherKills}/${snap.ascensionKillReq} Mythic/Sov kills",
                    11f, p.warning, bold = true
                ).apply { layoutParams = UiTheme.marginTop(context, 6f) }
            )
        }
        chroniclesContent.addView(hero)

        SanctuaryChapter.entries.forEachIndexed { idx, ch ->
            val claimed = snap.claimedChapters.contains(ch)
            val ready = !claimed && ch.isCompleted(snap)
            val card = UiTheme.card(context, p, 18f, high = ready).apply {
                layoutParams = UiTheme.marginTop(context, 10f)
                alpha = 0f
                translationY = UiTheme.dp(context, 10f).toFloat()
            }
            val top = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val emblem = ItemEmblemView(context, ItemEmblemView.EmblemKind.RELIC).apply {
                layoutParams = LayoutParams(UiTheme.dp(context, 38f), UiTheme.dp(context, 38f)).apply {
                    rightMargin = UiTheme.dp(context, 10f)
                }
            }
            top.addView(emblem)
            val col = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
            }
            col.addView(UiTheme.label(context, "${ch.chapterNum} • ${ch.title}", 13.5f, if (claimed) p.positive else p.textPrimary, bold = true))
            col.addView(UiTheme.label(context, ch.storyBlurb, 11f, p.textSecondary))
            top.addView(col)
            card.addView(top)

            card.addView(UiTheme.label(context, "Goal: ${ch.goalSummary} (${ch.progressLabel(snap)})", 11.5f, if (ready) p.accent else p.textPrimary, bold = ready).apply {
                layoutParams = UiTheme.marginTop(context, 6f)
            })
            val rew = buildString {
                append("Relic: ${ch.relicName} (${ch.relicBonusText})")
                append("  •  +${GameMath.formatCompact(ch.rewardCoins)}c")
                if (ch.rewardShards > 0L) append(" +${ch.rewardShards}s")
                if (ch.rewardBait > 0L) append(" +${ch.rewardBait} Bait")
                if (ch.rewardCatalysts > 0L) append(" +${ch.rewardCatalysts} Cat.")
            }
            card.addView(UiTheme.label(context, rew, 11f, p.coin, bold = true).apply {
                layoutParams = UiTheme.marginTop(context, 3f)
            })

            if (claimed) {
                card.addView(UiTheme.chip(context, "✓ Relic Restored", true, p, p.positive, compact = true) {}.apply {
                    layoutParams = UiTheme.marginTop(context, 8f)
                })
            } else if (ready) {
                card.addView(UiTheme.pillButton(context, "✦ Claim ${ch.relicName} Relic", p.positive, UiTheme.onAccent(p), sizeSp = 12.5f) {
                    controller.claimChapter(ch) {
                        SoundEngine.playLevelUp()
                        UiTheme.celebrateHaptic(this)
                    }
                }.apply { layoutParams = UiTheme.marginTop(context, 8f) })
            }
            chroniclesContent.addView(card)
            card.animate().alpha(1f).translationY(0f).setStartDelay(idx * 35L).setDuration(220L)
                .setInterpolator(DecelerateInterpolator()).start()
        }
    }

    private fun renderSkills(snap: GameSnapshot, p: Palette) {
        skillsContent.removeAllViews()
        val maxTotal = SkillType.entries.size * SkillMath.MAX_LEVEL

        val hero = UiTheme.card(context, p)
        hero.addView(RibbonHeaderView(context, "Total Level ${snap.totalLevel} / $maxTotal", "Whisker Guild Mastery • Lv 1 → 50", p.coin, p))
        val heroRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = UiTheme.marginTop(context, 8f)
        }
        heroRow.addView(
            UiTheme.label(context, "Sanctuary: ${snap.sanctuaryRoom.title}", 12.5f, p.textPrimary, bold = true),
            LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        )
        heroRow.addView(UiTheme.chip(context, "${snap.bossesCalmed} Guardians Soothed", false, p, p.accent, compact = true) {})
        hero.addView(heroRow)
        skillsContent.addView(hero)

        SkillType.entries.forEachIndexed { idx, skill ->
            val xp = snap.skillXp[skill] ?: 0L
            val lv = snap.skillLevel(skill)
            val floorXp = SkillMath.xpForLevel(lv)
            val nextXp = SkillMath.xpForLevel((lv + 1).coerceAtMost(SkillMath.MAX_LEVEL))
            val span = (nextXp - floorXp).coerceAtLeast(1L)
            val frac = if (lv >= SkillMath.MAX_LEVEL) 1f else ((xp - floorXp).toFloat() / span.toFloat()).coerceIn(0f, 1f)

            val card = UiTheme.card(context, p).apply {
                layoutParams = UiTheme.marginTop(context, 10f)
                alpha = 0f
                translationY = UiTheme.dp(context, 10f).toFloat()
            }
            val top = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val crest = SkillCrestView(context, skill).apply {
                layoutParams = LayoutParams(UiTheme.dp(context, 40f), UiTheme.dp(context, 40f)).apply {
                    rightMargin = UiTheme.dp(context, 10f)
                }
            }
            top.addView(crest)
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
            card.animate().alpha(1f).translationY(0f).setStartDelay(idx * 40L).setDuration(220L)
                .setInterpolator(DecelerateInterpolator()).start()
        }
    }

    private fun renderMilestones(snap: GameSnapshot, p: Palette) {
        milestonesContent.removeAllViews()
        val claimedCount = snap.claimedMilestones.size
        val head = UiTheme.card(context, p)
        head.addView(RibbonHeaderView(context, "Sanctuary Milestones ($claimedCount / ${Milestone.entries.size})", "Guild honors & generous bounties", p.coin, p))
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
