package com.colornova.launcher.ui.views

import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.colornova.launcher.ColorNovaApp
import com.colornova.launcher.engine.BlurHelper
import com.colornova.launcher.engine.PaletteColors
import com.colornova.launcher.model.AppInfo
import com.colornova.launcher.model.DesktopItem
import com.colornova.launcher.model.DockEntry
import com.colornova.launcher.model.DockStyle
import com.colornova.launcher.model.GestureAction
import com.colornova.launcher.model.LauncherSettings

class DockView(context: Context) : FrameLayout(context) {

    private val dockCard = FrameLayout(context)
    private val pager = ViewPager2(context)

    var onLaunchApp: ((AppInfo, View) -> Unit)? = null
    var onOpenFolder: ((DesktopItem.Folder) -> Unit)? = null
    var onEntryLongClick: ((DockEntry, View) -> Unit)? = null
    var onSwipeUpEntry: ((GestureAction, String?) -> Unit)? = null
    var onEmptySlotClick: ((Int, Int) -> Unit)? = null

    init {
        dockCard.addView(pager, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(dockCard, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    fun bind(entries: List<DockEntry>, settings: LauncherSettings, palette: PaletteColors) {
        val dp = resources.displayMetrics.density
        visibility = if (settings.dockEnabled) VISIBLE else GONE
        if (!settings.dockEnabled) return

        val lp = dockCard.layoutParams as LayoutParams
        when (settings.dockStyle) {
            DockStyle.COLOROS_PILL -> {
                lp.setMargins((16 * dp).toInt(), 0, (16 * dp).toInt(), 0)
                dockCard.background = BlurHelper.createLiquidGlassCard(
                    palette.glassFill,
                    palette.glassFillBottom,
                    palette.glassStroke,
                    30f * dp
                )
            }
            DockStyle.FULL_GLASS -> {
                lp.setMargins(0, 0, 0, 0)
                dockCard.background = BlurHelper.createLiquidGlassCard(
                    palette.glassFill,
                    palette.glassFillBottom,
                    palette.glassStroke,
                    0f,
                    1
                )
            }
            DockStyle.CARD -> {
                lp.setMargins((12 * dp).toInt(), 0, (12 * dp).toInt(), 0)
                dockCard.background = BlurHelper.createLiquidGlassCard(
                    palette.glassCard,
                    palette.glassCardBottom,
                    palette.glassStroke,
                    22f * dp
                )
            }
            DockStyle.TRANSPARENT -> {
                lp.setMargins((12 * dp).toInt(), 0, (12 * dp).toInt(), 0)
                dockCard.background = null
            }
        }
        dockCard.layoutParams = lp
        dockCard.setPadding((10 * dp).toInt(), (7 * dp).toInt(), (10 * dp).toInt(), (7 * dp).toInt())

        pager.adapter = DockPagerAdapter(entries, settings, palette)
    }

    private inner class DockPagerAdapter(
        private val entries: List<DockEntry>,
        private val settings: LauncherSettings,
        private val palette: PaletteColors
    ) : RecyclerView.Adapter<DockPagerAdapter.DockPageVH>() {

        inner class DockPageVH(val row: LinearLayout) : RecyclerView.ViewHolder(row)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): DockPageVH {
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            }
            return DockPageVH(row)
        }

        override fun getItemCount(): Int = settings.dockPages.coerceIn(1, 5)

        override fun onBindViewHolder(holder: DockPageVH, page: Int) {
            val row = holder.row
            row.removeAllViews()
            val repo = ColorNovaApp.instance.appRepository
            val cols = settings.dockCols.coerceIn(3, 8)
            val pageEntries = entries.filter { it.page == page }

            for (slot in 0 until cols) {
                val entry = pageEntries.firstOrNull { it.slot == slot }
                val cellLp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
                if (entry == null) {
                    val empty = FrameLayout(context).apply {
                        setOnLongClickListener {
                            onEmptySlotClick?.invoke(page, slot)
                            true
                        }
                    }
                    row.addView(empty, cellLp)
                } else if (entry.isFolder) {
                    val folderModel = DesktopItem.Folder(
                        id = entry.id,
                        page = entry.page,
                        cellX = entry.slot,
                        cellY = 0,
                        title = entry.folderTitle ?: "Folder",
                        children = entry.folderChildren,
                        folderStyle = entry.folderStyle,
                        swipeUpAction = entry.swipeUpAction,
                        swipeUpAppKey = entry.swipeUpAppKey,
                        customIconPack = entry.customIconPack,
                        customIconDrawable = entry.customIconDrawable
                    )
                    val children = entry.folderChildren.mapNotNull { repo.findByKey(it) }
                    val fv = FolderIconView(context).apply {
                        bind(folderModel, children, settings, palette, settings.dockShowLabels, settings.dockIconScale)
                        onOpenFolder = { this@DockView.onOpenFolder?.invoke(folderModel) }
                        onFolderLongClick = { onEntryLongClick?.invoke(entry, this) }
                        onSwipeUp = { onSwipeUpEntry?.invoke(entry.swipeUpAction, entry.swipeUpAppKey) }
                    }
                    row.addView(fv, cellLp)
                } else {
                    val app = repo.findByKey(entry.componentKey)
                    if (app == null) {
                        row.addView(View(context), cellLp)
                    } else {
                        val icon = AppIconView(context).apply {
                            bind(
                                app = app,
                                displayLabel = repo.getDisplayLabel(app),
                                settings = settings,
                                palette = palette,
                                showLabel = settings.dockShowLabels,
                                iconScale = settings.dockIconScale,
                                swipeUpAction = entry.swipeUpAction
                            )
                            onIconClick = { onLaunchApp?.invoke(app, this) }
                            onIconLongClick = { onEntryLongClick?.invoke(entry, this) }
                            onSwipeUp = { onSwipeUpEntry?.invoke(entry.swipeUpAction, entry.swipeUpAppKey) }
                        }
                        row.addView(icon, cellLp)
                    }
                }
            }
        }
    }
}
