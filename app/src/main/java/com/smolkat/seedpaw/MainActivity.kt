package com.smolkat.seedpaw

import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.smolkat.seedpaw.core.GameMath
import com.smolkat.seedpaw.core.GameSnapshot
import com.smolkat.seedpaw.data.GameController
import com.smolkat.seedpaw.ui.CozyIconView
import com.smolkat.seedpaw.ui.Dialogs
import com.smolkat.seedpaw.ui.ForageTab
import com.smolkat.seedpaw.ui.HabitatTab
import com.smolkat.seedpaw.ui.MarketTab
import com.smolkat.seedpaw.ui.Palette
import com.smolkat.seedpaw.ui.ProgressTab
import com.smolkat.seedpaw.ui.SandboxDrawer
import com.smolkat.seedpaw.ui.ScoutFuseTab
import com.smolkat.seedpaw.ui.SoundEngine
import com.smolkat.seedpaw.ui.SparkleBurstOverlay
import com.smolkat.seedpaw.ui.UiTheme

class MainActivity : Activity() {
    private enum class Tab(val label: String) {
        HOME("Home"),
        FORAGE("Forage"),
        SCOUT("Scout"),
        MARKET("Market"),
        PROGRESS("Progress")
    }

    private lateinit var controller: GameController
    private lateinit var rootFrame: FrameLayout
    private lateinit var mainCol: LinearLayout
    private lateinit var headerBar: LinearLayout
    private lateinit var tabContainer: FrameLayout
    private lateinit var navBar: LinearLayout
    private lateinit var bannerPill: TextView

    private lateinit var coinsText: TextView
    private lateinit var shardsText: TextView
    private lateinit var yieldText: TextView
    private lateinit var staminaText: TextView
    private lateinit var coinIcon: CozyIconView
    private lateinit var shardIcon: CozyIconView
    private lateinit var staminaIcon: CozyIconView
    private lateinit var muteIcon: CozyIconView
    private lateinit var muteBtnWrap: FrameLayout
    private var qaBtn: TextView? = null
    private lateinit var helpIcon: CozyIconView
    private lateinit var helpBtnWrap: FrameLayout
    private lateinit var themeIcon: CozyIconView
    private lateinit var themeBtnWrap: FrameLayout

    private lateinit var habitatTab: HabitatTab
    private lateinit var forageTab: ForageTab
    private lateinit var scoutFuseTab: ScoutFuseTab
    private lateinit var marketTab: MarketTab
    private lateinit var progressTab: ProgressTab
    private lateinit var sparkleOverlay: SparkleBurstOverlay

    private var activeTab = Tab.HOME
    private val navItems = mutableListOf<Triple<Tab, NavIconView, TextView>>()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var hideBannerRunnable: Runnable? = null
    private var lastAppliedTheme: String? = null

    private val snapListener: (GameSnapshot) -> Unit = { snap ->
        render(snap)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.setDecorFitsSystemWindows(false)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS)
        }

        SoundEngine.init(this)
        controller = GameController(this)
        savedInstanceState?.getString("tab")?.let { saved ->
            activeTab = runCatching { Tab.valueOf(saved) }.getOrDefault(Tab.HOME)
        }

        habitatTab = HabitatTab(
            context = this,
            controller = controller,
            onBanner = { msg, cel -> showBanner(msg, cel) },
            onNavigateTab = { idx ->
                val target = Tab.entries.getOrNull(idx) ?: Tab.HOME
                navigateTo(target)
            }
        )
        forageTab = ForageTab(this, controller) { idx ->
            navigateTo(Tab.entries.getOrNull(idx) ?: Tab.HOME)
        }
        scoutFuseTab = ScoutFuseTab(this, controller)
        marketTab = MarketTab(this, controller)
        progressTab = ProgressTab(this, controller)

        rootFrame = FrameLayout(this)
        mainCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        // Top Bar
        headerBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val hPad = UiTheme.dp(this@MainActivity, 14f)
            val vPad = UiTheme.dp(this@MainActivity, 10f)
            setPadding(hPad, vPad, hPad, vPad)
        }

        val leftCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val brandTitle = if (EditionConfig.IS_PLAYTESTER) "SeedPaw QA" else "SeedPaw"
        leftCol.addView(UiTheme.label(this, brandTitle, 17.5f, 0xFFFFFFFF.toInt(), bold = true).apply { tag = "title" })

        val walletRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = UiTheme.marginTop(this@MainActivity, 2f)
        }
        val iconSz = UiTheme.dp(this, 13f)
        coinIcon = CozyIconView(this, CozyIconView.Kind.COIN).apply {
            tintColor = 0xFFD47B15.toInt()
            layoutParams = LinearLayout.LayoutParams(iconSz, iconSz).apply { rightMargin = UiTheme.dp(this@MainActivity, 3f) }
        }
        coinsText = UiTheme.label(this, "450c", 13f, 0xFFD47B15.toInt(), bold = true, tabular = true)
        shardIcon = CozyIconView(this, CozyIconView.Kind.SHARD).apply {
            tintColor = 0xFF2E8B64.toInt()
            layoutParams = LinearLayout.LayoutParams(iconSz, iconSz).apply {
                leftMargin = UiTheme.dp(this@MainActivity, 8f)
                rightMargin = UiTheme.dp(this@MainActivity, 3f)
            }
        }
        shardsText = UiTheme.label(this, "0s", 12.5f, 0xFF2E8B64.toInt(), bold = true, tabular = true)
        yieldText = UiTheme.label(this, " (+0/m)", 11.5f, 0xFF7D6659.toInt(), tabular = true)
        staminaIcon = CozyIconView(this, CozyIconView.Kind.STAMINA).apply {
            tintColor = 0xFF2E8B64.toInt()
            layoutParams = LinearLayout.LayoutParams(iconSz, iconSz).apply {
                leftMargin = UiTheme.dp(this@MainActivity, 7f)
                rightMargin = UiTheme.dp(this@MainActivity, 2f)
            }
        }
        staminaText = UiTheme.label(this, "6", 12.5f, 0xFF2E8B64.toInt(), bold = true, tabular = true)
        walletRow.addView(coinIcon)
        walletRow.addView(coinsText)
        walletRow.addView(shardIcon)
        walletRow.addView(shardsText)
        walletRow.addView(yieldText)
        walletRow.addView(staminaIcon)
        walletRow.addView(staminaText)
        leftCol.addView(walletRow)
        headerBar.addView(leftCol)

        if (EditionConfig.IS_PLAYTESTER) {
            qaBtn = TextView(this).apply {
                text = "QA"
                setTextSize(11.5f)
                paint.isFakeBoldText = true
                gravity = Gravity.CENTER
                val h = UiTheme.dp(this@MainActivity, 10f)
                val v = UiTheme.dp(this@MainActivity, 7f)
                setPadding(h, v, h, v)
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    rightMargin = UiTheme.dp(this@MainActivity, 5f)
                }
                setOnClickListener {
                    SoundEngine.playTap()
                    SandboxDrawer.show(this@MainActivity, controller, currentPalette())
                }
            }
            headerBar.addView(qaBtn)
        }

        val btnBox = UiTheme.dp(this, 34f)
        val glyphSz = UiTheme.dp(this, 18f)

        muteIcon = CozyIconView(this, CozyIconView.Kind.SOUND_ON)
        muteBtnWrap = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(btnBox, btnBox).apply {
                rightMargin = UiTheme.dp(this@MainActivity, 6f)
            }
            addView(muteIcon, FrameLayout.LayoutParams(glyphSz, glyphSz, Gravity.CENTER))
            setOnClickListener {
                controller.toggleSoundMuted()
            }
        }
        headerBar.addView(muteBtnWrap)

        themeIcon = CozyIconView(this, CozyIconView.Kind.THEME)
        themeBtnWrap = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(btnBox, btnBox).apply {
                rightMargin = UiTheme.dp(this@MainActivity, 6f)
            }
            addView(themeIcon, FrameLayout.LayoutParams(glyphSz, glyphSz, Gravity.CENTER))
            setOnClickListener {
                SoundEngine.playTap()
                Dialogs.showThemePicker(this@MainActivity, controller, currentPalette())
            }
        }
        headerBar.addView(themeBtnWrap)

        helpIcon = CozyIconView(this, CozyIconView.Kind.HELP)
        helpBtnWrap = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(btnBox, btnBox)
            addView(helpIcon, FrameLayout.LayoutParams(glyphSz, glyphSz, Gravity.CENTER))
            setOnClickListener {
                SoundEngine.playTap()
                Dialogs.showHowToPlayModal(this@MainActivity, currentPalette())
            }
        }
        headerBar.addView(helpBtnWrap)
        mainCol.addView(headerBar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        // Tab Viewport
        tabContainer = FrameLayout(this)
        tabContainer.addView(habitatTab)
        tabContainer.addView(forageTab)
        tabContainer.addView(scoutFuseTab)
        tabContainer.addView(marketTab)
        tabContainer.addView(progressTab)
        mainCol.addView(tabContainer, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

        // 5-Tab Bottom Navigation Bar with Custom Canvas Vector Icons
        navBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            val vPad = UiTheme.dp(this@MainActivity, 6f)
            setPadding(0, vPad, 0, vPad)
        }
        Tab.entries.forEach { tab ->
            val col = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                val padV = UiTheme.dp(this@MainActivity, 4f)
                setPadding(0, padV, 0, padV)
                setOnClickListener {
                    navigateTo(tab)
                }
            }
            val icon = NavIconView(this, tab).apply {
                layoutParams = LinearLayout.LayoutParams(UiTheme.dp(this@MainActivity, 20f), UiTheme.dp(this@MainActivity, 20f))
            }
            val tv = TextView(this).apply {
                text = tab.label
                gravity = Gravity.CENTER
                maxLines = 1
                setTextSize(10.5f)
            }
            col.addView(icon)
            col.addView(tv)
            navBar.addView(col, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            navItems.add(Triple(tab, icon, tv))
        }
        mainCol.addView(navBar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        rootFrame.addView(mainCol, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))

        // Floating Toast Banner
        bannerPill = TextView(this).apply {
            visibility = View.GONE
            gravity = Gravity.CENTER
            setTextSize(13f)
            paint.isFakeBoldText = true
            val h = UiTheme.dp(this@MainActivity, 18f)
            val v = UiTheme.dp(this@MainActivity, 10f)
            setPadding(h, v, h, v)
            elevation = UiTheme.dp(this@MainActivity, 10f).toFloat()
        }
        val bLp = FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            bottomMargin = UiTheme.dp(this@MainActivity, 82f)
        }
        rootFrame.addView(bannerPill, bLp)
        sparkleOverlay = SparkleBurstOverlay(this)
        rootFrame.addView(sparkleOverlay, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))

        setContentView(rootFrame)
        setupInsets()

        controller.attachToast { msg, cel -> showBanner(msg, cel) }
        controller.addListener(snapListener)
        render(controller.snapshot)
    }

    private fun isTabUnlocked(tab: Tab, snap: GameSnapshot): Boolean {
        if (EditionConfig.IS_PLAYTESTER) return true
        return when (tab) {
            Tab.HOME -> true
            Tab.FORAGE -> snap.tutorialStage >= 2
            Tab.SCOUT -> snap.tutorialStage >= 3
            Tab.MARKET -> snap.tutorialStage >= 4
            Tab.PROGRESS -> snap.tutorialStage >= 2
        }
    }

    private fun navigateTo(tab: Tab) {
        val snap = controller.snapshot
        if (!isTabUnlocked(tab, snap)) {
            SoundEngine.playTap()
            val reqStep = when (tab) {
                Tab.FORAGE, Tab.PROGRESS -> "Finish Step 2 (Feed Bowl in Home) to unlock ${tab.label}!"
                Tab.SCOUT -> "Finish Step 3 (Play an Expedition in Forage) to unlock Scout!"
                Tab.MARKET -> "Finish Step 4 (Scout a friend) to unlock Exchange!"
                Tab.HOME -> ""
            }
            if (reqStep.isNotEmpty()) showBanner(reqStep, false)
            return
        }
        if (activeTab != tab) {
            SoundEngine.playTap()
            activeTab = tab
            render(snap)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("tab", activeTab.name)
    }

    override fun onStart() {
        super.onStart()
        controller.onStart()
    }

    override fun onStop() {
        super.onStop()
        controller.onStop()
    }

    override fun onDestroy() {
        controller.removeListener(snapListener)
        controller.shutdown()
        super.onDestroy()
    }

    private fun showBanner(msg: String, celebratory: Boolean) {
        val p = currentPalette()
        if (celebratory) {
            sparkleOverlay.triggerCenterBurst(p.accent)
        }
        bannerPill.text = msg
        bannerPill.setTextColor(if (celebratory) 0xFF0A1412.toInt() else p.textPrimary)
        bannerPill.background = UiTheme.roundedBg(
            if (celebratory) p.positive else p.surfaceHigh,
            UiTheme.dp(this, 24f).toFloat(),
            if (celebratory) android.graphics.Color.TRANSPARENT else p.stroke,
            if (celebratory) 0 else UiTheme.dp(this, 1f).coerceAtLeast(1)
        )
        bannerPill.visibility = View.VISIBLE
        bannerPill.alpha = 0f
        bannerPill.animate().alpha(1f).setDuration(140L).start()
        hideBannerRunnable?.let { mainHandler.removeCallbacks(it) }
        val r = Runnable {
            bannerPill.animate().alpha(0f).setDuration(220L).withEndAction {
                bannerPill.visibility = View.GONE
            }.start()
        }
        hideBannerRunnable = r
        mainHandler.postDelayed(r, 2700L)
    }

    private fun currentPalette(): Palette = UiTheme.resolve(this, controller.snapshot.themeMode)

    private fun render(snap: GameSnapshot) {
        SoundEngine.muted = snap.soundMuted
        muteIcon.iconKind = if (snap.soundMuted) CozyIconView.Kind.SOUND_OFF else CozyIconView.Kind.SOUND_ON

        if (!isTabUnlocked(activeTab, snap)) {
            activeTab = Tab.HOME
        }

        val p = UiTheme.resolve(this, snap.themeMode)
        if (lastAppliedTheme != snap.themeMode.name) {
            lastAppliedTheme = snap.themeMode.name
            applyChromeTheme(p)
        }

        val brandTitle = if (EditionConfig.IS_PLAYTESTER) "SeedPaw QA" else "SeedPaw"
        (headerBar.findViewWithTag<TextView>("title"))?.text = if (snap.ascensionStars > 0) "$brandTitle ★${snap.ascensionStars}" else brandTitle
        val shownYpm = if (snap.partyRemainingMinutes > 0) snap.totalYieldPerMin * 2L else snap.totalYieldPerMin
        coinsText.text = GameMath.formatCompact(snap.coins)
        shardsText.text = "${snap.shards}"
        yieldText.text = if (snap.partyRemainingMinutes > 0) " (+${GameMath.formatCompact(shownYpm)}/m 2×)" else " (+${GameMath.formatCompact(shownYpm)}/m)"
        staminaText.text = "${snap.forageStamina}"
        val stColor = if (snap.forageStamina > 0) p.positive else p.warning
        staminaText.setTextColor(stColor)
        staminaIcon.tintColor = stColor

        habitatTab.visibility = if (activeTab == Tab.HOME) View.VISIBLE else View.GONE
        forageTab.visibility = if (activeTab == Tab.FORAGE) View.VISIBLE else View.GONE
        scoutFuseTab.visibility = if (activeTab == Tab.SCOUT) View.VISIBLE else View.GONE
        marketTab.visibility = if (activeTab == Tab.MARKET) View.VISIBLE else View.GONE
        progressTab.visibility = if (activeTab == Tab.PROGRESS) View.VISIBLE else View.GONE

        navItems.forEach { (tab, icon, tv) ->
            val unlocked = isTabUnlocked(tab, snap)
            val sel = tab == activeTab
            val color = when {
                !unlocked -> UiTheme.withAlpha(p.textSecondary, 90)
                sel -> p.accent
                else -> p.textSecondary
            }
            icon.tintColor = color
            icon.isSelectedTab = sel
            tv.setTextColor(color)
            tv.paint.isFakeBoldText = sel
        }

        when (activeTab) {
            Tab.HOME -> habitatTab.render(snap, p)
            Tab.FORAGE -> forageTab.render(snap, p)
            Tab.SCOUT -> scoutFuseTab.render(snap, p)
            Tab.MARKET -> marketTab.render(snap, p)
            Tab.PROGRESS -> progressTab.render(snap, p)
        }
    }

    private fun applyChromeTheme(p: Palette) {
        rootFrame.setBackgroundColor(p.bg)
        headerBar.setBackgroundColor(p.bg)
        navBar.setBackgroundColor(p.surface)
        coinsText.setTextColor(p.coin)
        coinIcon.tintColor = p.coin
        shardsText.setTextColor(p.shard)
        shardIcon.tintColor = p.shard
        yieldText.setTextColor(p.textSecondary)
        (headerBar.findViewWithTag<TextView>("title"))?.setTextColor(p.textPrimary)

        qaBtn?.apply {
            setTextColor(p.accent)
            background = UiTheme.rippleBg(
                p.accentSoft, UiTheme.dp(this@MainActivity, 14f).toFloat(),
                strokeColor = UiTheme.withAlpha(p.accent, 140),
                strokeWidthPx = UiTheme.dp(this@MainActivity, 1f).coerceAtLeast(1)
            )
        }

        val iconBtns = listOf(muteBtnWrap to muteIcon, themeBtnWrap to themeIcon, helpBtnWrap to helpIcon)
        for ((wrap, ic) in iconBtns) {
            ic.tintColor = p.textPrimary
            wrap.background = UiTheme.rippleBg(
                p.surfaceHigh, UiTheme.dp(this, 12f).toFloat(),
                strokeColor = p.stroke,
                strokeWidthPx = UiTheme.dp(this, 1f).coerceAtLeast(1)
            )
        }

        @Suppress("DEPRECATION")
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        @Suppress("DEPRECATION")
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val ctrl = window.insetsController
            if (p.isLight) {
                ctrl?.setSystemBarsAppearance(
                    android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS,
                    android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                )
            } else {
                ctrl?.setSystemBarsAppearance(
                    0,
                    android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                )
            }
        }
    }

    private fun setupInsets() {
        mainCol.setOnApplyWindowInsetsListener { v, insets ->
            val top = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                insets.getInsets(android.view.WindowInsets.Type.systemBars()).top
            } else {
                @Suppress("DEPRECATION") insets.systemWindowInsetTop
            }
            val bottom = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                insets.getInsets(android.view.WindowInsets.Type.systemBars()).bottom
            } else {
                @Suppress("DEPRECATION") insets.systemWindowInsetBottom
            }
            v.setPadding(0, top, 0, bottom)
            insets
        }
    }

    /** Crisp custom Canvas vector icons for bottom navigation tabs (zero PNG asset bloat). */
    private class NavIconView(context: Context, private val tab: Tab) : View(context) {
        var tintColor: Int = 0xFF9EA6C0.toInt()
            set(value) {
                if (field != value) {
                    field = value
                    invalidate()
                }
            }
        var isSelectedTab: Boolean = false
            set(value) {
                if (field != value) {
                    field = value
                    invalidate()
                }
            }

        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val path = Path()
        private val rect = RectF()

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return
            val s = minOf(w, h)
            paint.color = tintColor
            paint.strokeWidth = (s * 0.11f).coerceAtLeast(2f)
            paint.strokeJoin = Paint.Join.ROUND
            paint.strokeCap = Paint.Cap.ROUND
            paint.style = if (isSelectedTab) Paint.Style.FILL_AND_STROKE else Paint.Style.STROKE

            path.reset()
            when (tab) {
                Tab.HOME -> {
                    path.moveTo(w * 0.15f, h * 0.48f)
                    path.lineTo(w * 0.50f, h * 0.15f)
                    path.lineTo(w * 0.85f, h * 0.48f)
                    path.lineTo(w * 0.76f, h * 0.48f)
                    path.lineTo(w * 0.76f, h * 0.85f)
                    path.lineTo(w * 0.24f, h * 0.85f)
                    path.lineTo(w * 0.24f, h * 0.48f)
                    path.close()
                    canvas.drawPath(path, paint)
                }
                Tab.FORAGE -> {
                    // Botanical leaf silhouette
                    path.moveTo(w * 0.22f, h * 0.82f)
                    path.quadTo(w * 0.18f, h * 0.25f, w * 0.82f, h * 0.18f)
                    path.quadTo(w * 0.78f, h * 0.75f, w * 0.22f, h * 0.82f)
                    canvas.drawPath(path, paint)
                    paint.style = Paint.Style.STROKE
                    canvas.drawLine(w * 0.22f, h * 0.82f, w * 0.62f, h * 0.38f, paint)
                }
                Tab.SCOUT -> {
                    // Radiant star / compass crystal
                    path.moveTo(w * 0.50f, h * 0.12f)
                    path.lineTo(w * 0.62f, h * 0.38f)
                    path.lineTo(w * 0.88f, h * 0.50f)
                    path.lineTo(w * 0.62f, h * 0.62f)
                    path.lineTo(w * 0.50f, h * 0.88f)
                    path.lineTo(w * 0.38f, h * 0.62f)
                    path.lineTo(w * 0.12f, h * 0.50f)
                    path.lineTo(w * 0.38f, h * 0.38f)
                    path.close()
                    canvas.drawPath(path, paint)
                }
                Tab.MARKET -> {
                    rect.set(w * 0.18f, h * 0.18f, w * 0.82f, h * 0.82f)
                    if (isSelectedTab) {
                        paint.style = Paint.Style.FILL
                        paint.color = UiTheme.withAlpha(tintColor, 55)
                        canvas.drawRoundRect(rect, s * 0.18f, s * 0.18f, paint)
                    }
                    paint.color = tintColor
                    paint.style = Paint.Style.STROKE
                    canvas.drawRoundRect(rect, s * 0.18f, s * 0.18f, paint)
                    canvas.drawLine(w * 0.30f, h * 0.65f, w * 0.44f, h * 0.47f, paint)
                    canvas.drawLine(w * 0.44f, h * 0.47f, w * 0.56f, h * 0.57f, paint)
                    canvas.drawLine(w * 0.56f, h * 0.57f, w * 0.71f, h * 0.33f, paint)
                }
                Tab.PROGRESS -> {
                    // Crown / trophy badge
                    path.moveTo(w * 0.18f, h * 0.76f)
                    path.lineTo(w * 0.16f, h * 0.32f)
                    path.lineTo(w * 0.38f, h * 0.52f)
                    path.lineTo(w * 0.50f, h * 0.22f)
                    path.lineTo(w * 0.62f, h * 0.52f)
                    path.lineTo(w * 0.84f, h * 0.32f)
                    path.lineTo(w * 0.82f, h * 0.76f)
                    path.close()
                    canvas.drawPath(path, paint)
                }
            }
        }
    }
}
