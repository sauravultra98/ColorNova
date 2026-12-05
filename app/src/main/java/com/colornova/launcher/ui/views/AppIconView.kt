package com.colornova.launcher.ui.views

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.colornova.launcher.ColorNovaApp
import com.colornova.launcher.engine.PaletteColors
import com.colornova.launcher.engine.SpringPhysicsEngine
import com.colornova.launcher.model.AppInfo
import com.colornova.launcher.model.BadgePosition
import com.colornova.launcher.model.BadgeStyle
import com.colornova.launcher.model.GestureAction
import com.colornova.launcher.model.LauncherSettings
import com.colornova.launcher.service.LauncherNotificationListener
import kotlin.math.abs

class AppIconView(context: Context) : FrameLayout(context) {

    private val contentLayout = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        clipChildren = false
        clipToPadding = false
    }

    private val iconContainer = FrameLayout(context).apply {
        clipChildren = false
        clipToPadding = false
    }

    val iconImage = ImageView(context).apply {
        scaleType = ImageView.ScaleType.FIT_CENTER
    }

    private val badgeView = TextView(context).apply {
        gravity = Gravity.CENTER
        setTextColor(Color.WHITE)
        setTypeface(Typeface.DEFAULT_BOLD)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
        visibility = GONE
    }

    private val labelView = TextView(context).apply {
        gravity = Gravity.CENTER_HORIZONTAL
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
        ellipsize = TextUtils.TruncateAt.END
    }

    var onIconClick: (() -> Unit)? = null
    var onIconLongClick: (() -> Unit)? = null
    var onSwipeUp: (() -> Unit)? = null
    var hasSwipeUpAction: Boolean = false

    private var boundApp: AppInfo? = null
    private var settings: LauncherSettings = ColorNovaApp.instance.prefsStore.settings

    private var downX = 0f
    private var downY = 0f
    private var swipeTriggered = false
    private var longPressFired = false
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val longPressTimeout = ViewConfiguration.getLongPressTimeout().toLong()
    private val longPressRunnable = Runnable {
        if (!swipeTriggered) {
            longPressFired = true
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            onIconLongClick?.invoke()
        }
    }

    init {
        clipChildren = false
        clipToPadding = false
        iconContainer.addView(iconImage, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        iconContainer.addView(badgeView, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        contentLayout.addView(iconContainer)
        contentLayout.addView(labelView)
        addView(contentLayout, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    fun bind(
        app: AppInfo,
        displayLabel: String,
        settings: LauncherSettings,
        palette: PaletteColors,
        showLabel: Boolean,
        iconScale: Float,
        swipeUpAction: GestureAction = GestureAction.NONE
    ) {
        this.boundApp = app
        this.settings = settings
        this.hasSwipeUpAction = swipeUpAction != GestureAction.NONE

        val dp = resources.displayMetrics.density
        val iconSize = (52f * dp * iconScale).toInt().coerceIn((32 * dp).toInt(), (88 * dp).toInt())
        iconContainer.layoutParams = LinearLayout.LayoutParams(iconSize, iconSize).apply {
            gravity = Gravity.CENTER_HORIZONTAL
        }

        val effectivePack = settings.customIconPacks[app.componentKey]?.takeIf { it.isNotBlank() }
            ?: settings.iconPackPackage
        val customDrawable = settings.customIconDrawables[app.componentKey]
        val bmp = ColorNovaApp.instance.iconPackManager.getIconBitmap(
            componentName = app.componentName,
            shape = settings.iconShape,
            packPackage = effectivePack,
            customDrawableName = customDrawable,
            sizePx = maxOf(144, iconSize)
        )
        iconImage.setImageBitmap(bmp)

        labelView.visibility = if (showLabel) VISIBLE else GONE
        labelView.text = displayLabel
        labelView.maxLines = if (settings.iconLabelSingleLine) 1 else 2
        labelView.setTextColor(Color.WHITE)
        if (settings.iconLabelShadow) {
            labelView.setShadowLayer(4f, 0f, 1.5f, Color.argb(175, 0, 0, 0))
        } else {
            labelView.setShadowLayer(0f, 0f, 0f, Color.TRANSPARENT)
        }
        labelView.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = (4 * dp).toInt()
        }

        updateBadge(app, settings, effectivePack)
    }

    private fun updateBadge(app: AppInfo, settings: LauncherSettings, effectivePack: String?) {
        val count = LauncherNotificationListener.getCount(app.packageName)
        if (count <= 0 || settings.badgeStyle == BadgeStyle.NONE) {
            badgeView.visibility = GONE
            return
        }
        val dp = resources.displayMetrics.density
        badgeView.visibility = VISIBLE
        val showNumber = settings.badgeStyle == BadgeStyle.DYNAMIC_COUNT || settings.badgeStyle == BadgeStyle.NUMERIC_DOT
        val sizePx = if (showNumber) (18 * dp).toInt() else (10 * dp).toInt()
        val lp = LayoutParams(
            if (showNumber && count >= 10) (24 * dp).toInt() else sizePx,
            sizePx
        )
        lp.gravity = when (settings.badgePosition) {
            BadgePosition.TOP_RIGHT -> Gravity.TOP or Gravity.END
            BadgePosition.TOP_LEFT -> Gravity.TOP or Gravity.START
            BadgePosition.BOTTOM_RIGHT -> Gravity.BOTTOM or Gravity.END
        }
        badgeView.layoutParams = lp
        badgeView.text = if (showNumber) (if (count > 99) "99+" else count.toString()) else ""

        fun applyBadgeColor(color: Int) {
            badgeView.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = sizePx / 2f
                setColor(color)
                setStroke((1.5f * dp).toInt(), Color.argb(200, 255, 255, 255))
            }
        }

        if (settings.badgeStyle == BadgeStyle.NUMERIC_DOT) {
            applyBadgeColor(Color.parseColor("#FF3B5C"))
        } else {
            val initialColor = ColorNovaApp.instance.iconPackManager.getCachedOrComputeBadgeColor(
                app.componentName,
                effectivePack
            ) { computed ->
                if (boundApp?.componentKey == app.componentKey && badgeView.visibility == VISIBLE) {
                    applyBadgeColor(computed)
                }
            }
            applyBadgeColor(initialColor)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.rawX
                downY = event.rawY
                swipeTriggered = false
                longPressFired = false
                SpringPhysicsEngine.pressDownFeedback(iconContainer, true, settings)
                postDelayed(longPressRunnable, longPressTimeout)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.rawX - downX
                val dy = event.rawY - downY
                if (abs(dx) > touchSlop || abs(dy) > touchSlop) {
                    removeCallbacks(longPressRunnable)
                    SpringPhysicsEngine.pressDownFeedback(iconContainer, false, settings)
                }
                if (hasSwipeUpAction && !swipeTriggered && dy < -32f * resources.displayMetrics.density && abs(dy) > abs(dx) * 1.35f) {
                    swipeTriggered = true
                    removeCallbacks(longPressRunnable)
                    SpringPhysicsEngine.pressDownFeedback(iconContainer, false, settings)
                    performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    onSwipeUp?.invoke()
                    return true
                }
                return false
            }
            MotionEvent.ACTION_UP -> {
                removeCallbacks(longPressRunnable)
                SpringPhysicsEngine.pressDownFeedback(iconContainer, false, settings)
                if (!swipeTriggered && !longPressFired) {
                    val dx = event.rawX - downX
                    val dy = event.rawY - downY
                    if (abs(dx) <= touchSlop * 2f && abs(dy) <= touchSlop * 2f) {
                        onIconClick?.invoke()
                    }
                }
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                removeCallbacks(longPressRunnable)
                SpringPhysicsEngine.pressDownFeedback(iconContainer, false, settings)
                return false
            }
        }
        return super.onTouchEvent(event)
    }
}
