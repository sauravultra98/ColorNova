package com.colornova.launcher.ui.views

import android.appwidget.AppWidgetHostView
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.colornova.launcher.ColorNovaApp
import com.colornova.launcher.engine.PaletteColors
import com.colornova.launcher.engine.WidgetHostHelper
import com.colornova.launcher.model.AppInfo
import com.colornova.launcher.model.DesktopItem
import com.colornova.launcher.model.GestureAction
import com.colornova.launcher.model.LauncherSettings

class DesktopPageGridView(context: Context) : FrameLayout(context) {

    var pageIndex: Int = 0
    var onLaunchApp: ((AppInfo, View) -> Unit)? = null
    var onOpenFolder: ((DesktopItem.Folder) -> Unit)? = null
    var onItemLongClick: ((DesktopItem, View) -> Unit)? = null
    var onSwipeUpItem: ((GestureAction, String?) -> Unit)? = null
    var onOpenSearch: (() -> Unit)? = null
    var onOpenSettings: (() -> Unit)? = null
    var onWidgetResizeRequested: ((DesktopItem, Int, Int) -> Unit)? = null
    var onWidgetDeleteRequested: ((DesktopItem) -> Unit)? = null

    private var boundItems: List<DesktopItem> = emptyList()
    private var widgetHostHelper: WidgetHostHelper? = null
    private var resizingWidgetId: String? = null
    private var editMode: Boolean = false

    fun bind(
        pageIndex: Int,
        items: List<DesktopItem>,
        settings: LauncherSettings,
        palette: PaletteColors,
        widgetHostHelper: WidgetHostHelper,
        editMode: Boolean,
        resizingWidgetId: String?
    ) {
        this.pageIndex = pageIndex
        this.boundItems = items
        this.widgetHostHelper = widgetHostHelper
        this.editMode = editMode
        this.resizingWidgetId = resizingWidgetId

        val dp = resources.displayMetrics.density
        val pad = (settings.desktopPaddingDp * dp).toInt()
        setPadding(pad, 0, pad, 0)
        requestLayout()
        rebuildViews(palette)
    }

    private fun rebuildViews(palette: PaletteColors) {
        removeAllViews()
        val settings = ColorNovaApp.instance.prefsStore.settings
        val repo = ColorNovaApp.instance.appRepository

        for (item in boundItems) {
            when (item) {
                is DesktopItem.AppShortcut -> {
                    val app = repo.findByKey(item.componentKey) ?: continue
                    val label = item.customLabel?.takeIf { it.isNotBlank() } ?: repo.getDisplayLabel(app)
                    val iconView = AppIconView(context).apply {
                        bind(
                            app = app,
                            displayLabel = label,
                            settings = settings,
                            palette = palette,
                            showLabel = settings.showDesktopLabels,
                            iconScale = settings.desktopIconScale,
                            swipeUpAction = item.swipeUpAction
                        )
                        onIconClick = { onLaunchApp?.invoke(app, this) }
                        onIconLongClick = { onItemLongClick?.invoke(item, this) }
                        onSwipeUp = { onSwipeUpItem?.invoke(item.swipeUpAction, item.swipeUpAppKey) }
                    }
                    iconView.tag = item
                    addView(iconView)
                }
                is DesktopItem.Folder -> {
                    val children = item.children.mapNotNull { repo.findByKey(it) }
                    val folderView = FolderIconView(context).apply {
                        bind(
                            folder = item,
                            apps = children,
                            settings = settings,
                            palette = palette,
                            showLabel = settings.showDesktopLabels,
                            iconScale = settings.desktopIconScale
                        )
                        onOpenFolder = { this@DesktopPageGridView.onOpenFolder?.invoke(item) }
                        onDirectLaunchApp = { app, view -> onLaunchApp?.invoke(app, view) }
                        onFolderLongClick = { onItemLongClick?.invoke(item, this) }
                        onSwipeUp = { onSwipeUpItem?.invoke(item.swipeUpAction, item.swipeUpAppKey) }
                    }
                    folderView.tag = item
                    addView(folderView)
                }
                is DesktopItem.Widget -> {
                    val container = FrameLayout(context)
                    val hostView: AppWidgetHostView? = widgetHostHelper?.createView(item.appWidgetId)
                    if (hostView != null) {
                        container.addView(hostView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
                    } else {
                        val fallback = TextView(context).apply {
                            text = "Widget Unavailable"
                            setTextColor(Color.WHITE)
                            gravity = Gravity.CENTER
                        }
                        container.addView(fallback)
                    }
                    if (resizingWidgetId == item.id || editMode) {
                        val overlay = createWidgetResizeOverlay(item, palette)
                        container.addView(overlay, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
                    }
                    container.setOnLongClickListener {
                        onItemLongClick?.invoke(item, container)
                        true
                    }
                    container.tag = item
                    addView(container)
                }
                is DesktopItem.BuiltInWidget -> {
                    val container = FrameLayout(context)
                    val wView = BuiltInWidgetView(context).apply {
                        onOpenSearch = { this@DesktopPageGridView.onOpenSearch?.invoke() }
                        onOpenSettings = { this@DesktopPageGridView.onOpenSettings?.invoke() }
                        onWidgetLongClick = { onItemLongClick?.invoke(item, container) }
                        bind(item.widgetType, palette)
                    }
                    container.addView(wView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
                    if (resizingWidgetId == item.id || editMode) {
                        val overlay = createWidgetResizeOverlay(item, palette)
                        container.addView(overlay, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
                    }
                    container.tag = item
                    addView(container)
                }
            }
        }
    }

    private fun createWidgetResizeOverlay(widget: DesktopItem, palette: PaletteColors): View {
        val dp = resources.displayMetrics.density
        val frame = FrameLayout(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 16f * dp
                setColor(Color.argb(65, 0, 145, 255))
                setStroke((2 * dp).toInt(), palette.accent)
            }
        }
        val controls = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        fun btn(txt: String, onClick: () -> Unit) = TextView(context).apply {
            text = txt
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding((8 * dp).toInt(), (4 * dp).toInt(), (8 * dp).toInt(), (4 * dp).toInt())
            background = GradientDrawable().apply {
                cornerRadius = 10f * dp
                setColor(Color.argb(200, 16, 20, 30))
            }
            setOnClickListener { onClick() }
        }
        controls.addView(btn("W-") { onWidgetResizeRequested?.invoke(widget, -1, 0) }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { marginEnd = (4 * dp).toInt() })
        controls.addView(btn("W+") { onWidgetResizeRequested?.invoke(widget, +1, 0) }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { marginEnd = (4 * dp).toInt() })
        controls.addView(btn("H-") { onWidgetResizeRequested?.invoke(widget, 0, -1) }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { marginEnd = (4 * dp).toInt() })
        controls.addView(btn("H+") { onWidgetResizeRequested?.invoke(widget, 0, +1) }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { marginEnd = (4 * dp).toInt() })
        controls.addView(btn("✕") { onWidgetDeleteRequested?.invoke(widget) })

        frame.addView(controls, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
            bottomMargin = (6 * dp).toInt()
        })
        return frame
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        val settings = ColorNovaApp.instance.prefsStore.settings
        val cols = settings.desktopCols.coerceAtLeast(3)
        val rows = settings.desktopRows.coerceAtLeast(4)

        val availW = (right - left - paddingLeft - paddingRight).coerceAtLeast(1)
        val availH = (bottom - top - paddingTop - paddingBottom).coerceAtLeast(1)
        val cellW = availW.toFloat() / cols
        val cellH = availH.toFloat() / rows
        val density = resources.displayMetrics.density

        for (i in 0 until childCount) {
            val child = getChildAt(i)
            val item = child.tag as? DesktopItem ?: continue
            val cx = item.cellX.coerceIn(0, cols - 1)
            val cy = item.cellY.coerceIn(0, rows - 1)
            val sx = item.spanX.coerceIn(1, cols - cx)
            val sy = item.spanY.coerceIn(1, rows - cy)

            val cLeft = paddingLeft + (cx * cellW).toInt()
            val cTop = paddingTop + (cy * cellH).toInt()
            val cRight = paddingLeft + ((cx + sx) * cellW).toInt()
            val cBottom = paddingTop + ((cy + sy) * cellH).toInt()

            child.measure(
                MeasureSpec.makeMeasureSpec(cRight - cLeft, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(cBottom - cTop, MeasureSpec.EXACTLY)
            )
            child.layout(cLeft, cTop, cRight, cBottom)

            if (item is DesktopItem.Widget) {
                val container = child as? FrameLayout
                val hostView = container?.getChildAt(0) as? AppWidgetHostView
                if (hostView != null) {
                    widgetHostHelper?.updateWidgetSize(
                        hostView,
                        ((cRight - cLeft) / density).toInt(),
                        ((cBottom - cTop) / density).toInt()
                    )
                }
            }
        }
    }
}
