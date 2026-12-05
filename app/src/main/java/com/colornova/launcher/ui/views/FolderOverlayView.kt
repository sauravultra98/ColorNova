package com.colornova.launcher.ui.views

import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.dynamicanimation.animation.DynamicAnimation
import com.colornova.launcher.ColorNovaApp
import com.colornova.launcher.engine.BlurHelper
import com.colornova.launcher.engine.PaletteColors
import com.colornova.launcher.engine.SpringPhysicsEngine
import com.colornova.launcher.model.AppInfo
import com.colornova.launcher.model.DesktopItem
import com.colornova.launcher.model.FolderStyle
import com.colornova.launcher.model.FolderWindowStyle

class FolderOverlayView(context: Context) : FrameLayout(context) {

    private val card = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
    }

    private val headerRow = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }

    private val titleView = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
    }

    private val styleBadge = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        typeface = Typeface.DEFAULT_BOLD
    }

    private val scrollView = ScrollView(context).apply {
        isVerticalScrollBarEnabled = false
    }

    private val grid = GridLayout(context)

    private val footerRow = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER
    }

    var onLaunchApp: ((AppInfo, View) -> Unit)? = null
    var onFolderUpdated: ((DesktopItem.Folder) -> Unit)? = null
    var onRemoveChild: ((DesktopItem.Folder, String) -> Unit)? = null
    var onAddAppsToFolder: ((DesktopItem.Folder) -> Unit)? = null
    var onDismissed: (() -> Unit)? = null

    private var currentFolder: DesktopItem.Folder? = null

    init {
        visibility = GONE
        setOnClickListener { hide() }

        val dp = resources.displayMetrics.density
        card.setOnClickListener { /* absorb clicks */ }

        headerRow.addView(titleView, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        headerRow.addView(styleBadge, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        card.addView(headerRow, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = (14 * dp).toInt() })

        scrollView.addView(grid, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        card.addView(scrollView, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            0,
            1f
        ))

        card.addView(footerRow, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = (12 * dp).toInt() })

        addView(card)
    }

    fun show(folder: DesktopItem.Folder, palette: PaletteColors) {
        this.currentFolder = folder
        val settings = ColorNovaApp.instance.prefsStore.settings
        val repo = ColorNovaApp.instance.appRepository
        val dp = resources.displayMetrics.density

        val isImmersive = settings.folderWindowStyle == FolderWindowStyle.COLOROS_IMMERSIVE
        setBackgroundColor(if (isImmersive) Color.argb(170, 8, 12, 18) else Color.argb(120, 0, 0, 0))

        val lp = if (isImmersive) {
            LayoutParams(LayoutParams.MATCH_PARENT, (resources.displayMetrics.heightPixels * 0.64f).toInt(), Gravity.CENTER).apply {
                val m = (22 * dp).toInt()
                setMargins(m, m, m, m)
            }
        } else {
            LayoutParams((resources.displayMetrics.widthPixels * 0.86f).toInt(), (resources.displayMetrics.heightPixels * 0.50f).toInt(), Gravity.CENTER)
        }
        card.layoutParams = lp
        val pad = (20 * dp).toInt()
        card.setPadding(pad, pad, pad, pad)
        card.background = BlurHelper.createGlassDrawable(
            fillColor = palette.glassFill,
            strokeColor = palette.glassStroke,
            cornerRadiusPx = 28f * dp
        )

        titleView.text = folder.title
        titleView.setTextColor(palette.textPrimary)
        titleView.setOnClickListener { promptRename(folder) }

        styleBadge.text = folder.folderStyle.label
        styleBadge.setTextColor(palette.accent)
        styleBadge.setPadding((10 * dp).toInt(), (5 * dp).toInt(), (10 * dp).toInt(), (5 * dp).toInt())
        styleBadge.background = BlurHelper.createGlassDrawable(
            Color.argb(38, Color.red(palette.accent), Color.green(palette.accent), Color.blue(palette.accent)),
            palette.accent,
            14f * dp,
            1
        )
        styleBadge.setOnClickListener { cycleFolderStyle(folder, palette) }

        val cols = settings.folderGridCols.coerceIn(2, 5)
        grid.removeAllViews()
        grid.columnCount = cols

        val apps = folder.children.mapNotNull { repo.findByKey(it) }
        for ((idx, app) in apps.withIndex()) {
            val icon = AppIconView(context).apply {
                bind(
                    app = app,
                    displayLabel = repo.getDisplayLabel(app),
                    settings = settings,
                    palette = palette,
                    showLabel = true,
                    iconScale = 0.96f
                )
                onIconClick = {
                    hide()
                    onLaunchApp?.invoke(app, this)
                }
                onIconLongClick = {
                    AlertDialog.Builder(context)
                        .setTitle(repo.getDisplayLabel(app))
                        .setItems(arrayOf("Remove from Folder")) { _, _ ->
                            onRemoveChild?.invoke(folder, app.componentKey)
                            show(folder, palette)
                        }
                        .show()
                }
            }
            val glp = GridLayout.LayoutParams(
                GridLayout.spec(idx / cols, 1f),
                GridLayout.spec(idx % cols, 1f)
            ).apply {
                width = 0
                height = (92 * dp).toInt()
            }
            grid.addView(icon, glp)
        }

        footerRow.removeAllViews()
        val addBtn = TextView(context).apply {
            text = "+ Add Apps"
            setTextColor(palette.accent)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding((14 * dp).toInt(), (8 * dp).toInt(), (14 * dp).toInt(), (8 * dp).toInt())
            background = BlurHelper.createGlassDrawable(palette.glassCard, palette.glassStroke, 16f * dp)
            setOnClickListener {
                onAddAppsToFolder?.invoke(folder)
            }
        }
        footerRow.addView(addBtn)

        visibility = VISIBLE
        alpha = 0f
        card.scaleX = 0.84f
        card.scaleY = 0.84f
        if (settings.enableParallelSpringAnimations) {
            SpringPhysicsEngine.springTo(this, DynamicAnimation.ALPHA, 1f, 480f, 0.95f)
            SpringPhysicsEngine.springTo(card, DynamicAnimation.SCALE_X, 1f, settings.springStiffness, settings.springDamping)
            SpringPhysicsEngine.springTo(card, DynamicAnimation.SCALE_Y, 1f, settings.springStiffness, settings.springDamping)
        } else {
            alpha = 1f
            card.scaleX = 1f
            card.scaleY = 1f
        }
    }

    fun hide() {
        if (visibility != VISIBLE) return
        val settings = ColorNovaApp.instance.prefsStore.settings
        if (settings.enableParallelSpringAnimations) {
            SpringPhysicsEngine.springTo(card, DynamicAnimation.SCALE_X, 0.88f, 520f, 0.95f)
            SpringPhysicsEngine.springTo(card, DynamicAnimation.SCALE_Y, 0.88f, 520f, 0.95f)
            SpringPhysicsEngine.springTo(this, DynamicAnimation.ALPHA, 0f, 520f, 0.95f) {
                visibility = GONE
                onDismissed?.invoke()
            }
        } else {
            visibility = GONE
            onDismissed?.invoke()
        }
    }

    private fun promptRename(folder: DesktopItem.Folder) {
        val input = EditText(context).apply { setText(folder.title) }
        AlertDialog.Builder(context)
            .setTitle("Rename Folder")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                val txt = input.text?.toString()?.trim().orEmpty()
                if (txt.isNotEmpty()) {
                    folder.title = txt
                    titleView.text = txt
                    onFolderUpdated?.invoke(folder)
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun cycleFolderStyle(folder: DesktopItem.Folder, palette: PaletteColors) {
        val styles = FolderStyle.entries
        val next = styles[(styles.indexOf(folder.folderStyle) + 1) % styles.size]
        folder.folderStyle = next
        if (next == FolderStyle.LARGE_2X2 || next == FolderStyle.LARGE_3X3) {
            folder.spanX = 2
            folder.spanY = 2
        } else {
            folder.spanX = 1
            folder.spanY = 1
        }
        onFolderUpdated?.invoke(folder)
        show(folder, palette)
    }
}
