package com.smolkat.seedpaw.ui

import android.app.Dialog
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.Window
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.smolkat.seedpaw.core.ThemeMode

data class Palette(
    val isLight: Boolean,
    val bg: Int,
    val surface: Int,
    val surfaceHigh: Int,
    val stroke: Int,
    val textPrimary: Int,
    val textSecondary: Int,
    val accent: Int,
    val accentSoft: Int,
    val coin: Int,
    val shard: Int,
    val positive: Int,
    val negative: Int,
    val warning: Int,
    val roomWall: Int,
    val roomFloor: Int
)

object UiTheme {
    private val DARK = Palette(
        isLight = false,
        bg = 0xFF100F1B.toInt(),
        surface = 0xFF1A182B.toInt(),
        surfaceHigh = 0xFF24213A.toInt(),
        stroke = 0xFF322E4D.toInt(),
        textPrimary = 0xFFF5F3FF.toInt(),
        textSecondary = 0xFFA5A1C4.toInt(),
        accent = 0xFFF472B6.toInt(),
        accentSoft = 0x33F472B6,
        coin = 0xFFFBBF24.toInt(),
        shard = 0xFF34D399.toInt(),
        positive = 0xFF34D399.toInt(),
        negative = 0xFFFB7185.toInt(),
        warning = 0xFFFB923C.toInt(),
        roomWall = 0xFF1E1B33.toInt(),
        roomFloor = 0xFF2C2338.toInt()
    )

    private val AMOLED = Palette(
        isLight = false,
        bg = 0xFF000000.toInt(),
        surface = 0xFF0E0D16.toInt(),
        surfaceHigh = 0xFF181624.toInt(),
        stroke = 0xFF272438.toInt(),
        textPrimary = 0xFFF8FAFC.toInt(),
        textSecondary = 0xFF9498B8.toInt(),
        accent = 0xFFC084FC.toInt(),
        accentSoft = 0x33C084FC,
        coin = 0xFFFBBF24.toInt(),
        shard = 0xFF2DD4BF.toInt(),
        positive = 0xFF34D399.toInt(),
        negative = 0xFFFB7185.toInt(),
        warning = 0xFFFB923C.toInt(),
        roomWall = 0xFF110F1D.toInt(),
        roomFloor = 0xFF1A1525.toInt()
    )

    private val LIGHT = Palette(
        isLight = true,
        bg = 0xFFFAF5F2.toInt(),
        surface = 0xFFFFFFFF.toInt(),
        surfaceHigh = 0xFFF3ECF7.toInt(),
        stroke = 0xFFE5DCEB.toInt(),
        textPrimary = 0xFF231D33.toInt(),
        textSecondary = 0xFF6B6280.toInt(),
        accent = 0xFFDB2777.toInt(),
        accentSoft = 0x1FDB2777,
        coin = 0xFFD97706.toInt(),
        shard = 0xFF059669.toInt(),
        positive = 0xFF059669.toInt(),
        negative = 0xFFE11D48.toInt(),
        warning = 0xFFEA580C.toInt(),
        roomWall = 0xFFF7EBF1.toInt(),
        roomFloor = 0xFFE9D8C8.toInt()
    )

    fun resolve(context: Context, mode: ThemeMode): Palette = when (mode) {
        ThemeMode.DARK -> DARK
        ThemeMode.AMOLED -> AMOLED
        ThemeMode.LIGHT -> LIGHT
        ThemeMode.SYSTEM -> {
            val night = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
            if (night == Configuration.UI_MODE_NIGHT_YES) DARK else LIGHT
        }
    }

    fun dp(context: Context, value: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, context.resources.displayMetrics).toInt()

    fun roundedBg(
        fillColor: Int,
        radiusPx: Float,
        strokeColor: Int = Color.TRANSPARENT,
        strokeWidthPx: Int = 0
    ): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = radiusPx
        setColor(fillColor)
        if (strokeWidthPx > 0) setStroke(strokeWidthPx, strokeColor)
    }

    fun rippleBg(
        fillColor: Int,
        radiusPx: Float,
        rippleColor: Int = 0x26FFFFFF,
        strokeColor: Int = Color.TRANSPARENT,
        strokeWidthPx: Int = 0
    ): RippleDrawable = RippleDrawable(
        ColorStateList.valueOf(rippleColor),
        roundedBg(fillColor, radiusPx, strokeColor, strokeWidthPx),
        roundedBg(Color.WHITE, radiusPx)
    )

    fun withAlpha(color: Int, alpha: Int): Int =
        (alpha.coerceIn(0, 255) shl 24) or (color and 0x00FFFFFF)

    fun card(context: Context, p: Palette, radiusDp: Float = 20f, high: Boolean = false): LinearLayout =
        LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val pad = dp(context, 14f)
            setPadding(pad, pad, pad, pad)
            background = roundedBg(
                fillColor = if (high) p.surfaceHigh else p.surface,
                radiusPx = dp(context, radiusDp).toFloat(),
                strokeColor = p.stroke,
                strokeWidthPx = dp(context, 1f).coerceAtLeast(1)
            )
        }

    fun label(
        context: Context,
        text: String,
        sizeSp: Float,
        color: Int,
        bold: Boolean = false,
        tabular: Boolean = false,
        singleLine: Boolean = false
    ): TextView = TextView(context).apply {
        this.text = text
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
        setTextColor(color)
        typeface = if (bold) Typeface.create("sans-serif-medium", Typeface.BOLD) else Typeface.create("sans-serif", Typeface.NORMAL)
        if (tabular) fontFeatureSettings = "tnum"
        if (singleLine) {
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
    }

    fun pillButton(
        context: Context,
        text: String,
        fillColor: Int,
        textColor: Int,
        strokeColor: Int = Color.TRANSPARENT,
        sizeSp: Float = 12.5f,
        onClick: () -> Unit
    ): TextView = TextView(context).apply {
        this.text = text
        gravity = Gravity.CENTER
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
        setTextColor(textColor)
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        val h = dp(context, 14f)
        val v = dp(context, 9f)
        setPadding(h, v, h, v)
        background = rippleBg(
            fillColor = fillColor,
            radiusPx = dp(context, 999f).toFloat(),
            rippleColor = 0x33FFFFFF,
            strokeColor = strokeColor,
            strokeWidthPx = if (strokeColor != Color.TRANSPARENT) dp(context, 1f).coerceAtLeast(1) else 0
        )
        attachPressScale(this)
        setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            onClick()
        }
    }

    fun chip(
        context: Context,
        text: String,
        active: Boolean,
        p: Palette,
        accentColor: Int = p.accent,
        compact: Boolean = false,
        onClick: () -> Unit
    ): TextView = TextView(context).apply {
        this.text = text
        gravity = Gravity.CENTER
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        setTextSize(TypedValue.COMPLEX_UNIT_SP, if (compact) 11.5f else 12f)
        setTextColor(if (active) accentColor else p.textSecondary)
        typeface = Typeface.create("sans-serif-medium", if (active) Typeface.BOLD else Typeface.NORMAL)
        val h = dp(context, if (compact) 8f else 12f)
        val v = dp(context, if (compact) 6f else 7f)
        setPadding(h, v, h, v)
        background = rippleBg(
            fillColor = if (active) withAlpha(accentColor, 42) else p.surfaceHigh,
            radiusPx = dp(context, 12f).toFloat(),
            strokeColor = if (active) withAlpha(accentColor, 170) else p.stroke,
            strokeWidthPx = dp(context, 1f).coerceAtLeast(1)
        )
        setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            onClick()
        }
    }

    fun divider(context: Context, p: Palette): View = View(context).apply {
        setBackgroundColor(p.stroke)
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(context, 1f).coerceAtLeast(1)
        ).apply {
            topMargin = dp(context, 8f)
            bottomMargin = dp(context, 8f)
        }
    }

    fun attachPressScale(view: View) {
        view.setOnTouchListener { v, ev ->
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> v.animate().scaleX(0.95f).scaleY(0.95f).setDuration(80).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                    v.animate().scaleX(1f).scaleY(1f).setDuration(120).start()
            }
            false
        }
    }

    fun celebrateHaptic(view: View) {
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CONFIRM
        } else {
            HapticFeedbackConstants.LONG_PRESS
        }
        view.performHapticFeedback(code)
    }

    fun marginTop(context: Context, dpVal: Float): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(context, dpVal) }

    /** Creates a cohesive palette-matched modal dialog without mismatched Material chrome. */
    fun themedDialog(
        context: Context,
        p: Palette,
        contentView: View,
        closeText: String = "Close"
    ): Dialog = Dialog(context).apply {
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        val wrapper = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg(
                fillColor = p.surface,
                radiusPx = dp(context, 22f).toFloat(),
                strokeColor = p.stroke,
                strokeWidthPx = dp(context, 1f).coerceAtLeast(1)
            )
            val pad = dp(context, 16f)
            setPadding(pad, pad, pad, pad)
        }
        val scroller = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            addView(contentView)
        }
        wrapper.addView(scroller, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        wrapper.addView(
            pillButton(context, closeText, p.surfaceHigh, p.textSecondary, p.stroke, 12.5f) {
                dismiss()
            }.apply { layoutParams = marginTop(context, 12f) }
        )
        setContentView(wrapper)
        window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        val maxW = (context.resources.displayMetrics.widthPixels * 0.92f).toInt()
        window?.setLayout(maxW, LinearLayout.LayoutParams.WRAP_CONTENT)
    }
}
