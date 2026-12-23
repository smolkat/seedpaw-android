package com.smolkat.seedpaw

import android.app.Activity
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.smolkat.seedpaw.core.GameMath
import com.smolkat.seedpaw.core.GameSnapshot
import com.smolkat.seedpaw.data.GameController
import com.smolkat.seedpaw.ui.CatdexTab
import com.smolkat.seedpaw.ui.Dialogs
import com.smolkat.seedpaw.ui.HabitatTab
import com.smolkat.seedpaw.ui.MarketTab
import com.smolkat.seedpaw.ui.Palette
import com.smolkat.seedpaw.ui.SandboxDrawer
import com.smolkat.seedpaw.ui.ScoutFuseTab
import com.smolkat.seedpaw.ui.UiTheme

class MainActivity : Activity() {
    private enum class Tab(val label: String) {
        HABITAT("Habitat"),
        SCOUT("Scout"),
        MARKET("Market"),
        CATDEX("Catdex")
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
    private var qaBtn: TextView? = null
    private lateinit var menuBtn: TextView
    private val navItems = mutableMapOf<Tab, TextView>()

    private lateinit var habitatTab: HabitatTab
    private lateinit var scoutFuseTab: ScoutFuseTab
    private lateinit var marketTab: MarketTab
    private lateinit var catdexTab: CatdexTab

    private var activeTab = Tab.HABITAT
    private var lastAppliedTheme = ""
    private val bannerHandler = Handler(Looper.getMainLooper())
    private val hideBannerRunnable = Runnable {
        bannerPill.animate().alpha(0f).setDuration(180).withEndAction {
            bannerPill.visibility = View.GONE
        }.start()
    }

    private val stateListener: (GameSnapshot) -> Unit = { snap ->
        runOnUiThread { render(snap) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        savedInstanceState?.getString("active_tab")?.let { name ->
            activeTab = runCatching { Tab.valueOf(name) }.getOrDefault(Tab.HABITAT)
        }

        controller = GameController(this)
        controller.attachToast { msg, celebratory ->
            runOnUiThread { showBanner(msg, celebratory) }
        }

        habitatTab = HabitatTab(
            context = this,
            controller = controller,
            onBanner = { msg, celebratory -> showBanner(msg, celebratory) },
            onNavigateTab = { idx ->
                activeTab = Tab.entries.getOrElse(idx) { Tab.HABITAT }
                render(controller.snapshot)
            }
        )
        scoutFuseTab = ScoutFuseTab(this, controller)
        marketTab = MarketTab(this, controller)
        catdexTab = CatdexTab(this)

        rootFrame = FrameLayout(this)
        mainCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        // Top compact economy bar
        headerBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val h = UiTheme.dp(this@MainActivity, 14f)
            val v = UiTheme.dp(this@MainActivity, 10f)
            setPadding(h, v, h, v)
        }
        val walletCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val titleStr = if (EditionConfig.IS_PLAYTESTER) "SeedPaw QA" else "SeedPaw"
        val appTitle = UiTheme.label(this, titleStr, 16f, 0xFFF5F3FF.toInt(), bold = true).apply {
            tag = "title"
            if (EditionConfig.IS_PLAYTESTER) {
                setOnLongClickListener {
                    SandboxDrawer.show(this@MainActivity, controller, currentPalette())
                    true
                }
            }
        }
        val curRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        coinsText = UiTheme.label(this, "0c", 13.5f, 0xFFFBBF24.toInt(), bold = true, tabular = true)
        shardsText = UiTheme.label(this, "  •  0s", 12.5f, 0xFF34D399.toInt(), bold = true, tabular = true)
        yieldText = UiTheme.label(this, "  (+0/m)", 11f, 0xFFA5A1C4.toInt(), tabular = true)
        curRow.addView(coinsText)
        curRow.addView(shardsText)
        curRow.addView(yieldText)
        walletCol.addView(appTitle)
        walletCol.addView(curRow)
        headerBar.addView(walletCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        val btnSize = UiTheme.dp(this, 48f)
        if (EditionConfig.IS_PLAYTESTER) {
            val qa = TextView(this).apply {
                text = "QA"
                setTextSize(12f)
                typeface = android.graphics.Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                minWidth = btnSize
                minHeight = btnSize
                setOnClickListener {
                    SandboxDrawer.show(this@MainActivity, controller, currentPalette())
                }
            }
            qaBtn = qa
            headerBar.addView(qa, LinearLayout.LayoutParams(btnSize, btnSize).apply {
                rightMargin = UiTheme.dp(this@MainActivity, 6f)
            })
        }

        menuBtn = TextView(this).apply {
            text = "⚙"
            setTextSize(18f)
            gravity = Gravity.CENTER
            minWidth = btnSize
            minHeight = btnSize
            setOnClickListener {
                Dialogs.showThemePicker(this@MainActivity, controller, currentPalette())
            }
        }
        headerBar.addView(menuBtn, LinearLayout.LayoutParams(btnSize, btnSize))
        mainCol.addView(headerBar)

        // Tab content frame
        tabContainer = FrameLayout(this)
        tabContainer.addView(habitatTab)
        tabContainer.addView(scoutFuseTab)
        tabContainer.addView(marketTab)
        tabContainer.addView(catdexTab)
        mainCol.addView(tabContainer, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

        // Bottom navigation bar
        navBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val h = UiTheme.dp(this@MainActivity, 10f)
            val v = UiTheme.dp(this@MainActivity, 8f)
            setPadding(h, v, h, v)
        }
        Tab.entries.forEach { tab ->
            val tv = TextView(this).apply {
                text = tab.label
                gravity = Gravity.CENTER
                maxLines = 1
                setTextSize(12f)
                val v = UiTheme.dp(this@MainActivity, 12f)
                setPadding(0, v, 0, v)
                setOnClickListener {
                    activeTab = tab
                    render(controller.snapshot)
                }
            }
            navItems[tab] = tv
            navBar.addView(tv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                leftMargin = UiTheme.dp(this@MainActivity, 3f)
                rightMargin = UiTheme.dp(this@MainActivity, 3f)
            })
        }
        mainCol.addView(navBar)

        rootFrame.addView(mainCol, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))

        bannerPill = UiTheme.label(this, "", 12.5f, 0xFFF5F3FF.toInt(), bold = true).apply {
            gravity = Gravity.CENTER
            visibility = View.GONE
            val h = UiTheme.dp(this@MainActivity, 16f)
            val v = UiTheme.dp(this@MainActivity, 10f)
            setPadding(h, v, h, v)
            elevation = UiTheme.dp(this@MainActivity, 6f).toFloat()
            setOnClickListener {
                bannerHandler.removeCallbacks(hideBannerRunnable)
                hideBannerRunnable.run()
            }
        }
        rootFrame.addView(
            bannerPill,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            ).apply {
                bottomMargin = UiTheme.dp(this@MainActivity, 76f)
                leftMargin = UiTheme.dp(this@MainActivity, 20f)
                rightMargin = UiTheme.dp(this@MainActivity, 20f)
            }
        )

        setupInsets()
        setContentView(rootFrame)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("active_tab", activeTab.name)
    }

    override fun onStart() {
        super.onStart()
        controller.addListener(stateListener)
        controller.onStart()
    }

    override fun onStop() {
        controller.onStop()
        controller.removeListener(stateListener)
        super.onStop()
    }

    override fun onDestroy() {
        bannerHandler.removeCallbacks(hideBannerRunnable)
        controller.shutdown()
        super.onDestroy()
    }

    private fun showBanner(msg: String, celebratory: Boolean) {
        val p = currentPalette()
        bannerPill.text = msg
        bannerPill.setTextColor(if (celebratory) 0xFF0A1412.toInt() else p.textPrimary)
        bannerPill.background = UiTheme.roundedBg(
            fillColor = if (celebratory) p.positive else p.surfaceHigh,
            radiusPx = UiTheme.dp(this, 999f).toFloat(),
            strokeColor = if (celebratory) p.positive else p.accent,
            strokeWidthPx = UiTheme.dp(this, 1f).coerceAtLeast(1)
        )
        bannerPill.alpha = 0f
        bannerPill.visibility = View.VISIBLE
        bannerPill.animate().alpha(1f).setDuration(140).start()
        if (celebratory) UiTheme.celebrateHaptic(rootFrame)
        bannerHandler.removeCallbacks(hideBannerRunnable)
        bannerHandler.postDelayed(hideBannerRunnable, 2_500L)
    }

    private fun currentPalette(): Palette = UiTheme.resolve(this, controller.snapshot.themeMode)

    private fun render(snap: GameSnapshot) {
        val p = UiTheme.resolve(this, snap.themeMode)
        if (lastAppliedTheme != snap.themeMode.name) {
            lastAppliedTheme = snap.themeMode.name
            applyChromeTheme(p)
        }

        val shownYpm = if (snap.partyRemainingMinutes > 0) snap.totalYieldPerMin * 2L else snap.totalYieldPerMin
        coinsText.text = "${GameMath.formatCompact(snap.coins)}c"
        shardsText.text = "  •  ${snap.shards}s"
        yieldText.text = if (snap.partyRemainingMinutes > 0) "  (+${GameMath.formatCompact(shownYpm)}/m 2×)" else "  (+${GameMath.formatCompact(shownYpm)}/m)"

        habitatTab.visibility = if (activeTab == Tab.HABITAT) View.VISIBLE else View.GONE
        scoutFuseTab.visibility = if (activeTab == Tab.SCOUT) View.VISIBLE else View.GONE
        marketTab.visibility = if (activeTab == Tab.MARKET) View.VISIBLE else View.GONE
        catdexTab.visibility = if (activeTab == Tab.CATDEX) View.VISIBLE else View.GONE

        navItems.forEach { (tab, tv) ->
            val selected = tab == activeTab
            tv.setTextColor(if (selected) p.accent else p.textSecondary)
            tv.setTypeface(null, if (selected) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL)
            tv.background = UiTheme.rippleBg(
                fillColor = if (selected) p.accentSoft else android.graphics.Color.TRANSPARENT,
                radiusPx = UiTheme.dp(this, 14f).toFloat()
            )
        }

        when (activeTab) {
            Tab.HABITAT -> habitatTab.render(snap, p)
            Tab.SCOUT -> scoutFuseTab.render(snap, p)
            Tab.MARKET -> marketTab.render(snap, p)
            Tab.CATDEX -> catdexTab.render(snap, p)
        }
    }

    private fun applyChromeTheme(p: Palette) {
        rootFrame.setBackgroundColor(p.bg)
        headerBar.setBackgroundColor(p.bg)
        navBar.setBackgroundColor(p.surface)
        coinsText.setTextColor(p.coin)
        shardsText.setTextColor(p.shard)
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

        menuBtn.setTextColor(p.textPrimary)
        menuBtn.background = UiTheme.rippleBg(
            p.surfaceHigh, UiTheme.dp(this, 14f).toFloat(),
            strokeColor = p.stroke,
            strokeWidthPx = UiTheme.dp(this, 1f).coerceAtLeast(1)
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            window.insetsController?.setSystemBarsAppearance(if (p.isLight) mask else 0, mask)
        } else {
            @Suppress("DEPRECATION")
            var flags = window.decorView.systemUiVisibility
            flags = if (p.isLight) {
                flags or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
            } else {
                flags and (View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR).inv()
            }
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = flags
        }
    }

    private fun setupInsets() {
        val hHead = UiTheme.dp(this, 14f)
        val vHead = UiTheme.dp(this, 10f)
        val hNav = UiTheme.dp(this, 10f)
        val vNav = UiTheme.dp(this, 8f)
        rootFrame.setOnApplyWindowInsetsListener { _, insets ->
            val top: Int
            val bottom: Int
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val bars = insets.getInsets(WindowInsets.Type.systemBars())
                top = bars.top
                bottom = bars.bottom
            } else {
                @Suppress("DEPRECATION")
                top = insets.systemWindowInsetTop
                @Suppress("DEPRECATION")
                bottom = insets.systemWindowInsetBottom
            }
            headerBar.setPadding(hHead, vHead + top, hHead, vHead)
            navBar.setPadding(hNav, vNav, hNav, vNav + bottom)
            (bannerPill.layoutParams as? FrameLayout.LayoutParams)?.bottomMargin = UiTheme.dp(this, 76f) + bottom
            insets
        }
    }
}
