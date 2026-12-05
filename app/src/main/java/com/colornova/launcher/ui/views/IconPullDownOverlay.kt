package com.colornova.launcher.ui.views

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.dynamicanimation.animation.DynamicAnimation
import com.colornova.launcher.ColorNovaApp
import com.colornova.launcher.engine.BlurHelper
import com.colornova.launcher.engine.PaletteColors
import com.colornova.launcher.engine.SpringPhysicsEngine
import com.colornova.launcher.model.AppInfo

/**
 * ColorOS Signature Icon Pull-Down Gesture Overlay:
 * Fans all current home screen apps down into the lower thumb zone with spring physics.
 */
class IconPullDownOverlay(context: Context) : FrameLayout(context) {

    private val sheet = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
    }

    private val titleView = TextView(context).apply {
        text = "Icon Pull-Down (One-Handed)"
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        typeface = Typeface.DEFAULT_BOLD
    }

    private val grid = GridLayout(context).apply {
        columnCount = 5
    }

    var onLaunchApp: ((AppInfo, View) -> Unit)? = null
    var onDismissed: (() -> Unit)? = null

    init {
        visibility = GONE
        setBackgroundColor(Color.argb(120, 0, 0, 0))
        setOnClickListener { hide() }

        val dp = resources.displayMetrics.density
        val pad = (16 * dp).toInt()
        sheet.setPadding(pad, pad, pad, (24 * dp).toInt())

        sheet.addView(titleView, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = (12 * dp).toInt() })

        sheet.addView(grid, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        val lp = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM).apply {
            val m = (14 * dp).toInt()
            setMargins(m, m, m, (28 * dp).toInt())
        }
        addView(sheet, lp)
    }

    fun show(apps: List<AppInfo>, palette: PaletteColors) {
        val dp = resources.displayMetrics.density
        val settings = ColorNovaApp.instance.prefsStore.settings
        sheet.background = BlurHelper.createGlassDrawable(palette.glassFill, palette.glassStroke, 28f * dp)
        titleView.setTextColor(palette.textSecondary)

        grid.removeAllViews()
        val displayApps = apps.distinctBy { it.componentKey }.take(20)
        for ((index, app) in displayApps.withIndex()) {
            val icon = AppIconView(context).apply {
                bind(
                    app = app,
                    displayLabel = ColorNovaApp.instance.appRepository.getDisplayLabel(app),
                    settings = settings,
                    palette = palette,
                    showLabel = true,
                    iconScale = 0.85f
                )
                onIconClick = {
                    hide()
                    onLaunchApp?.invoke(app, this)
                }
            }
            val lp = GridLayout.LayoutParams(
                GridLayout.spec(index / 5, 1f),
                GridLayout.spec(index % 5, 1f)
            ).apply {
                width = 0
                height = (76 * dp).toInt()
            }
            grid.addView(icon, lp)
            if (settings.enableParallelSpringAnimations) {
                icon.translationY = -40f * dp
                icon.alpha = 0f
                icon.postDelayed({
                    SpringPhysicsEngine.springTo(icon, DynamicAnimation.TRANSLATION_Y, 0f, 420f, 0.78f)
                    SpringPhysicsEngine.springTo(icon, DynamicAnimation.ALPHA, 1f, 420f, 0.95f)
                }, (index * 12L).coerceAtMost(140L))
            }
        }

        visibility = VISIBLE
        alpha = 0f
        SpringPhysicsEngine.springTo(this, DynamicAnimation.ALPHA, 1f, 450f, 0.95f)
        sheet.translationY = 120f * dp
        SpringPhysicsEngine.springTo(sheet, DynamicAnimation.TRANSLATION_Y, 0f, 420f, 0.82f)
    }

    fun hide() {
        if (visibility != VISIBLE) return
        SpringPhysicsEngine.springTo(this, DynamicAnimation.ALPHA, 0f, 520f, 0.95f) {
            visibility = GONE
            onDismissed?.invoke()
        }
    }
}
