package com.colornova.launcher.ui.views

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.colornova.launcher.ColorNovaApp
import com.colornova.launcher.engine.BlurHelper
import com.colornova.launcher.engine.PaletteColors
import com.colornova.launcher.engine.SpringPhysicsEngine
import com.colornova.launcher.model.AppInfo
import com.colornova.launcher.model.DesktopItem
import com.colornova.launcher.model.FolderStyle
import com.colornova.launcher.model.GestureAction
import com.colornova.launcher.model.LauncherSettings
import kotlin.math.abs

class FolderIconView(context: Context) : FrameLayout(context) {

    private val rootColumn = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
    }

    private val cardContainer = FrameLayout(context)

    private val labelView = TextView(context).apply {
        gravity = Gravity.CENTER_HORIZONTAL
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
        ellipsize = TextUtils.TruncateAt.END
        maxLines = 1
        setTextColor(Color.WHITE)
    }

    var onOpenFolder: (() -> Unit)? = null
    var onDirectLaunchApp: ((AppInfo, View) -> Unit)? = null
    var onFolderLongClick: (() -> Unit)? = null
    var onSwipeUp: (() -> Unit)? = null

    private var hasSwipeUpAction = false
    private var settings = ColorNovaApp.instance.prefsStore.settings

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
            onFolderLongClick?.invoke()
        }
    }

    init {
        rootColumn.addView(cardContainer)
        rootColumn.addView(labelView)
        addView(rootColumn, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    fun bind(
        folder: DesktopItem.Folder,
        apps: List<AppInfo>,
        settings: LauncherSettings,
        palette: PaletteColors,
        showLabel: Boolean,
        iconScale: Float
    ) {
        this.settings = settings
        this.hasSwipeUpAction = folder.swipeUpAction != GestureAction.NONE
        val dp = resources.displayMetrics.density

        cardContainer.removeAllViews()

        val isLarge = folder.folderStyle == FolderStyle.LARGE_2X2 || folder.folderStyle == FolderStyle.LARGE_3X3
        val customPack = folder.customIconPack
        val customDrawable = folder.customIconDrawable
        val customBmp = if (!isLarge && !customPack.isNullOrBlank() && !customDrawable.isNullOrBlank()) {
            ColorNovaApp.instance.iconPackManager.getCustomDrawableBitmap(
                customPack,
                customDrawable,
                settings.iconShape,
                192
            )
        } else null

        if (customBmp != null) {
            // Nova-style custom folder icon
            val sizePx = (52f * dp * iconScale).toInt().coerceIn((34 * dp).toInt(), (84 * dp).toInt())
            cardContainer.layoutParams = LinearLayout.LayoutParams(sizePx, sizePx).apply {
                gravity = Gravity.CENTER_HORIZONTAL
            }
            cardContainer.background = null
            cardContainer.setPadding(0, 0, 0, 0)
            val iv = ImageView(context).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                setImageBitmap(customBmp)
            }
            cardContainer.addView(iv, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        } else if (isLarge) {
            val cols = if (folder.folderStyle == FolderStyle.LARGE_2X2) 2 else 3
            val directSlots = cols * cols - 1
            cardContainer.layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            ).apply {
                val m = (4 * dp).toInt()
                setMargins(m, m, m, m)
            }
            cardContainer.background = BlurHelper.createLiquidGlassCard(
                palette.glassCard,
                palette.glassCardBottom,
                palette.glassStroke,
                24f * dp
            )
            val pad = (10 * dp).toInt()
            cardContainer.setPadding(pad, pad, pad, pad)

            val grid = GridLayout(context).apply {
                columnCount = cols
                rowCount = cols
            }

            val iconManager = ColorNovaApp.instance.iconPackManager
            for (slot in 0 until cols * cols) {
                val cell = FrameLayout(context)
                val lp = GridLayout.LayoutParams(
                    GridLayout.spec(slot / cols, 1f),
                    GridLayout.spec(slot % cols, 1f)
                ).apply {
                    width = 0
                    height = 0
                    val gap = (4 * dp).toInt()
                    setMargins(gap, gap, gap, gap)
                }

                if (slot < directSlots && slot < apps.size) {
                    val app = apps[slot]
                    val effPack = settings.customIconPacks[app.componentKey]?.takeIf { it.isNotBlank() } ?: settings.iconPackPackage
                    val iv = ImageView(context).apply {
                        scaleType = ImageView.ScaleType.FIT_CENTER
                        setImageBitmap(
                            iconManager.getIconBitmap(
                                app.componentName,
                                settings.iconShape,
                                effPack,
                                settings.customIconDrawables[app.componentKey],
                                144
                            )
                        )
                        setOnClickListener {
                            SpringPhysicsEngine.pressDownFeedback(this, true, settings)
                            postDelayed({ SpringPhysicsEngine.pressDownFeedback(this, false, settings) }, 90)
                            onDirectLaunchApp?.invoke(app, this)
                        }
                        setOnLongClickListener {
                            onFolderLongClick?.invoke()
                            true
                        }
                    }
                    cell.addView(iv, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
                } else if (slot == directSlots && apps.size > directSlots) {
                    val miniGrid = GridLayout(context).apply {
                        columnCount = 2
                        rowCount = 2
                        val p = (3 * dp).toInt()
                        setPadding(p, p, p, p)
                        background = GradientDrawable().apply {
                            shape = GradientDrawable.RECTANGLE
                            cornerRadius = 12f * dp
                            setColor(Color.argb(42, 255, 255, 255))
                        }
                    }
                    val overflow = apps.drop(directSlots).take(4)
                    for (i in 0 until 4) {
                        val miniIv = ImageView(context).apply {
                            scaleType = ImageView.ScaleType.FIT_CENTER
                            if (i < overflow.size) {
                                val a = overflow[i]
                                val effPack = settings.customIconPacks[a.componentKey]?.takeIf { it.isNotBlank() } ?: settings.iconPackPackage
                                setImageBitmap(
                                    iconManager.getIconBitmap(
                                        a.componentName,
                                        settings.iconShape,
                                        effPack,
                                        settings.customIconDrawables[a.componentKey],
                                        64
                                    )
                                )
                            }
                        }
                        val mlp = GridLayout.LayoutParams(
                            GridLayout.spec(i / 2, 1f),
                            GridLayout.spec(i % 2, 1f)
                        ).apply {
                            width = 0
                            height = 0
                            val mg = (1.5f * dp).toInt()
                            setMargins(mg, mg, mg, mg)
                        }
                        miniGrid.addView(miniIv, mlp)
                    }
                    miniGrid.setOnClickListener { onOpenFolder?.invoke() }
                    cell.addView(miniGrid, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
                } else {
                    cell.setOnClickListener { onOpenFolder?.invoke() }
                }
                grid.addView(cell, lp)
            }
            cardContainer.addView(grid, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        } else {
            val sizePx = (52f * dp * iconScale).toInt().coerceIn((34 * dp).toInt(), (84 * dp).toInt())
            cardContainer.layoutParams = LinearLayout.LayoutParams(sizePx, sizePx).apply {
                gravity = Gravity.CENTER_HORIZONTAL
            }
            cardContainer.background = BlurHelper.createLiquidGlassCard(
                palette.glassCard,
                palette.glassCardBottom,
                palette.glassStroke,
                sizePx * 0.28f
            )
            val pad = (6 * dp).toInt()
            cardContainer.setPadding(pad, pad, pad, pad)
            renderCompactFolderPreview(folder.folderStyle, apps, settings, sizePx - pad * 2)
        }

        labelView.visibility = if (showLabel) VISIBLE else GONE
        labelView.text = folder.title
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
    }

    private fun renderCompactFolderPreview(
        style: FolderStyle,
        apps: List<AppInfo>,
        settings: LauncherSettings,
        innerPx: Int
    ) {
        val iconManager = ColorNovaApp.instance.iconPackManager
        when (style) {
            FolderStyle.STACK -> {
                val preview = apps.take(3).reversed()
                preview.forEachIndexed { idx, app ->
                    val sz = (innerPx * 0.68f).toInt()
                    val effPack = settings.customIconPacks[app.componentKey]?.takeIf { it.isNotBlank() } ?: settings.iconPackPackage
                    val iv = ImageView(context).apply {
                        setImageBitmap(iconManager.getIconBitmap(app.componentName, settings.iconShape, effPack, settings.customIconDrawables[app.componentKey], 72))
                        translationX = (idx - 1) * innerPx * 0.12f
                        translationY = (1 - idx) * innerPx * 0.08f
                    }
                    cardContainer.addView(iv, LayoutParams(sz, sz, Gravity.CENTER))
                }
            }
            FolderStyle.FAN -> {
                val preview = apps.take(3)
                preview.forEachIndexed { idx, app ->
                    val sz = (innerPx * 0.62f).toInt()
                    val effPack = settings.customIconPacks[app.componentKey]?.takeIf { it.isNotBlank() } ?: settings.iconPackPackage
                    val iv = ImageView(context).apply {
                        setImageBitmap(iconManager.getIconBitmap(app.componentName, settings.iconShape, effPack, settings.customIconDrawables[app.componentKey], 72))
                        rotation = (idx - 1) * 16f
                        translationX = (idx - 1) * innerPx * 0.14f
                    }
                    cardContainer.addView(iv, LayoutParams(sz, sz, Gravity.CENTER))
                }
            }
            FolderStyle.LINE -> {
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER
                }
                apps.take(3).forEach { app ->
                    val sz = (innerPx * 0.30f).toInt()
                    val effPack = settings.customIconPacks[app.componentKey]?.takeIf { it.isNotBlank() } ?: settings.iconPackPackage
                    val iv = ImageView(context).apply {
                        setImageBitmap(iconManager.getIconBitmap(app.componentName, settings.iconShape, effPack, settings.customIconDrawables[app.componentKey], 56))
                    }
                    row.addView(iv, LinearLayout.LayoutParams(sz, sz).apply { marginEnd = 2 })
                }
                cardContainer.addView(row, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
            }
            else -> {
                val grid = GridLayout(context).apply {
                    columnCount = 2
                    rowCount = 2
                }
                for (i in 0 until 4) {
                    val iv = ImageView(context).apply {
                        scaleType = ImageView.ScaleType.FIT_CENTER
                        if (i < apps.size) {
                            val a = apps[i]
                            val effPack = settings.customIconPacks[a.componentKey]?.takeIf { it.isNotBlank() } ?: settings.iconPackPackage
                            setImageBitmap(iconManager.getIconBitmap(a.componentName, settings.iconShape, effPack, settings.customIconDrawables[a.componentKey], 64))
                        }
                    }
                    val lp = GridLayout.LayoutParams(
                        GridLayout.spec(i / 2, 1f),
                        GridLayout.spec(i % 2, 1f)
                    ).apply {
                        width = 0
                        height = 0
                        setMargins(2, 2, 2, 2)
                    }
                    grid.addView(iv, lp)
                }
                cardContainer.addView(grid, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
            }
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.rawX
                downY = event.rawY
                swipeTriggered = false
                longPressFired = false
                SpringPhysicsEngine.pressDownFeedback(cardContainer, true, settings)
                postDelayed(longPressRunnable, longPressTimeout)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.rawX - downX
                val dy = event.rawY - downY
                if (abs(dx) > touchSlop || abs(dy) > touchSlop) {
                    removeCallbacks(longPressRunnable)
                    SpringPhysicsEngine.pressDownFeedback(cardContainer, false, settings)
                }
                if (hasSwipeUpAction && !swipeTriggered && dy < -32f * resources.displayMetrics.density && abs(dy) > abs(dx) * 1.35f) {
                    swipeTriggered = true
                    removeCallbacks(longPressRunnable)
                    SpringPhysicsEngine.pressDownFeedback(cardContainer, false, settings)
                    performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    onSwipeUp?.invoke()
                    return true
                }
                return false
            }
            MotionEvent.ACTION_UP -> {
                removeCallbacks(longPressRunnable)
                SpringPhysicsEngine.pressDownFeedback(cardContainer, false, settings)
                if (!swipeTriggered && !longPressFired) {
                    val dx = event.rawX - downX
                    val dy = event.rawY - downY
                    if (abs(dx) <= touchSlop * 2f && abs(dy) <= touchSlop * 2f) {
                        onOpenFolder?.invoke()
                    }
                }
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                removeCallbacks(longPressRunnable)
                SpringPhysicsEngine.pressDownFeedback(cardContainer, false, settings)
                return false
            }
        }
        return super.onTouchEvent(event)
    }
}
