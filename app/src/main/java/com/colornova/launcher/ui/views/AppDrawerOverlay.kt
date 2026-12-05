package com.colornova.launcher.ui.views

import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.colornova.launcher.ColorNovaApp
import com.colornova.launcher.engine.BlurHelper
import com.colornova.launcher.engine.PaletteColors
import com.colornova.launcher.engine.SpringPhysicsEngine
import com.colornova.launcher.model.AppInfo
import com.colornova.launcher.model.DrawerLayoutMode
import com.colornova.launcher.model.DrawerSearchPosition
import com.colornova.launcher.model.DrawerTab
import java.util.UUID
import kotlin.math.abs

class AppDrawerOverlay(context: Context) : FrameLayout(context) {

    private val mainColumn = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
    }

    private val searchBar = EditText(context).apply {
        hint = "Search apps…"
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
        background = null
        isSingleLine = true
    }

    private val tabsScroll = HorizontalScrollView(context).apply {
        isHorizontalScrollBarEnabled = false
    }
    private val tabsRow = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }

    private val suggestionsContainer = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
    }
    private val suggestionsRow = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
    }

    private val contentFrame = FrameLayout(context)
    private val recyclerView = RecyclerView(context).apply {
        setHasFixedSize(true)
        setItemViewCacheSize(28)
        overScrollMode = View.OVER_SCROLL_ALWAYS
    }
    private val horizontalPager = ViewPager2(context)

    private val fastScroller = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
    }

    var onLaunchApp: ((AppInfo, View) -> Unit)? = null
    var onAppLongClick: ((AppInfo, View) -> Unit)? = null
    var onDrawerProgressChanged: ((Float) -> Unit)? = null
    var onDrawerClosed: (() -> Unit)? = null

    private var activeTabId: String = TAB_ALL
    private var currentQuery: String = ""
    private var displayedApps: List<AppInfo> = emptyList()
    private var openProgress: Float = 0f

    // Properly tracked pull-to-close from top of RecyclerView
    private var rvTouchStartY = 0f
    private var rvTrackingActive = false
    private var rvStartedAtTop = false

    init {
        visibility = GONE
        val dp = resources.displayMetrics.density
        mainColumn.setPadding((14 * dp).toInt(), (42 * dp).toInt(), (14 * dp).toInt(), (18 * dp).toInt())

        tabsScroll.addView(tabsRow, ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        contentFrame.addView(recyclerView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        contentFrame.addView(horizontalPager, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        contentFrame.addView(fastScroller, LayoutParams((24 * dp).toInt(), LayoutParams.MATCH_PARENT, Gravity.END))

        addView(mainColumn, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        searchBar.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                currentQuery = s?.toString().orEmpty().trim()
                refreshAppsList()
            }
        })

        // Observe ACTION_DOWN via OnItemTouchListener even when AppIconView consumes touch
        recyclerView.addOnItemTouchListener(object : RecyclerView.SimpleOnItemTouchListener() {
            override fun onInterceptTouchEvent(rv: RecyclerView, e: MotionEvent): Boolean {
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        rvTouchStartY = e.rawY
                        rvTrackingActive = true
                        rvStartedAtTop = !rv.canScrollVertically(-1)
                    }
                    MotionEvent.ACTION_MOVE -> {
                        if (rvTrackingActive && rvStartedAtTop && !rv.canScrollVertically(-1)) {
                            val dy = e.rawY - rvTouchStartY
                            if (dy > 96 * dp) {
                                rvTrackingActive = false
                                closeWithSpring()
                                return true
                            }
                        } else if (rv.canScrollVertically(-1)) {
                            rvStartedAtTop = false
                        }
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        rvTrackingActive = false
                        rvStartedAtTop = false
                    }
                }
                return false
            }
        })
    }

    fun isOpen(): Boolean = visibility == VISIBLE && openProgress > 0.2f

    fun setDragProgress(progress: Float) {
        val p = progress.coerceIn(0f, 1f)
        if (visibility != VISIBLE && p > 0f) {
            visibility = VISIBLE
            reloadData()
            setLayerType(LAYER_TYPE_HARDWARE, null)
        }
        openProgress = p
        val h = resources.displayMetrics.heightPixels.toFloat()
        translationY = (1f - p) * h
        alpha = (p * 1.15f).coerceIn(0f, 1f)
        onDrawerProgressChanged?.invoke(p)
        if (p == 0f) {
            setLayerType(LAYER_TYPE_NONE, null)
            visibility = GONE
            onDrawerClosed?.invoke()
        }
    }

    fun openWithSpring(velocityPxPerSec: Float = 0f) {
        if (visibility != VISIBLE) {
            visibility = VISIBLE
            reloadData()
            translationY = resources.displayMetrics.heightPixels.toFloat()
            alpha = 0f
        }
        val settings = ColorNovaApp.instance.prefsStore.settings
        openProgress = 1f
        onDrawerProgressChanged?.invoke(1f)
        if (settings.enableParallelSpringAnimations) {
            SpringPhysicsEngine.springTo(
                this,
                DynamicAnimation.TRANSLATION_Y,
                0f,
                stiffness = settings.springStiffness,
                dampingRatio = settings.springDamping.coerceAtLeast(0.84f),
                startVelocity = velocityPxPerSec
            )
            SpringPhysicsEngine.springTo(this, DynamicAnimation.ALPHA, 1f, 520f, 0.95f)
        } else {
            translationY = 0f
            alpha = 1f
        }
    }

    fun closeWithSpring(velocityPxPerSec: Float = 0f) {
        if (visibility != VISIBLE) return
        val settings = ColorNovaApp.instance.prefsStore.settings
        val h = resources.displayMetrics.heightPixels.toFloat()
        openProgress = 0f
        onDrawerProgressChanged?.invoke(0f)
        if (searchBar.text?.isNotEmpty() == true) {
            searchBar.setText("")
        }
        if (settings.enableParallelSpringAnimations) {
            SpringPhysicsEngine.springTo(
                this,
                DynamicAnimation.TRANSLATION_Y,
                h,
                stiffness = settings.springStiffness,
                dampingRatio = 0.92f,
                startVelocity = velocityPxPerSec
            ) {
                visibility = GONE
                onDrawerClosed?.invoke()
            }
            SpringPhysicsEngine.springTo(this, DynamicAnimation.ALPHA, 0f, 560f, 0.95f)
        } else {
            visibility = GONE
            onDrawerClosed?.invoke()
        }
    }

    fun reloadData() {
        val prefs = ColorNovaApp.instance.prefsStore
        val settings = prefs.settings
        val palette = BlurHelper.resolvePalette(context, settings)
        val dp = resources.displayMetrics.density

        val bgBase = if (palette.isDark) Color.rgb(12, 16, 24) else Color.rgb(240, 244, 250)
        setBackgroundColor(Color.argb(settings.drawerBackgroundAlpha, Color.red(bgBase), Color.green(bgBase), Color.blue(bgBase)))

        mainColumn.removeAllViews()
        val handlePill = View(context).apply {
            background = BlurHelper.createGlassDrawable(
                Color.argb(110, 255, 255, 255),
                Color.TRANSPARENT,
                3f * dp,
                0
            )
            setOnClickListener { closeWithSpring() }
        }
        mainColumn.addView(handlePill, LinearLayout.LayoutParams((42 * dp).toInt(), (4.5f * dp).toInt()).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            bottomMargin = (12 * dp).toInt()
        })

        searchBar.background = BlurHelper.createLiquidGlassCard(
            palette.glassCard,
            palette.glassCardBottom,
            palette.glassStroke,
            24f * dp
        )
        searchBar.setTextColor(palette.textPrimary)
        searchBar.setHintTextColor(palette.textSecondary)
        searchBar.setPadding((16 * dp).toInt(), (12 * dp).toInt(), (16 * dp).toInt(), (12 * dp).toInt())

        val searchLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            bottomMargin = (10 * dp).toInt()
            topMargin = (6 * dp).toInt()
        }

        if (settings.drawerSearchPosition == DrawerSearchPosition.TOP) {
            mainColumn.addView(searchBar, searchLp)
        }

        if (settings.drawerTabsEnabled) {
            rebuildTabs(palette)
            mainColumn.addView(tabsScroll, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (10 * dp).toInt() })
        }

        if (settings.drawerShowSuggestions && currentQuery.isEmpty()) {
            rebuildSuggestions(palette)
            mainColumn.addView(suggestionsContainer, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (12 * dp).toInt() })
        }

        mainColumn.addView(contentFrame, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            0,
            1f
        ))

        if (settings.drawerSearchPosition == DrawerSearchPosition.BOTTOM) {
            mainColumn.addView(searchBar, searchLp)
        }

        refreshAppsList()
    }

    private fun rebuildTabs(palette: PaletteColors) {
        val dp = resources.displayMetrics.density
        val prefs = ColorNovaApp.instance.prefsStore
        val tabs = prefs.loadDrawerTabs()
        tabsRow.removeAllViews()

        val allEntries = mutableListOf(DrawerTab(TAB_ALL, "All"))
        allEntries.addAll(tabs)

        for (tab in allEntries) {
            val selected = tab.id == activeTabId
            val chip = TextView(context).apply {
                text = tab.name
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                setTextColor(if (selected) Color.WHITE else palette.textSecondary)
                setPadding((14 * dp).toInt(), (7 * dp).toInt(), (14 * dp).toInt(), (7 * dp).toInt())
                background = BlurHelper.createGlassDrawable(
                    fillColor = if (selected) palette.accent else palette.glassCard,
                    strokeColor = palette.glassStroke,
                    cornerRadiusPx = 18f * dp
                )
                setOnClickListener {
                    activeTabId = tab.id
                    rebuildTabs(palette)
                    refreshAppsList()
                }
                setOnLongClickListener {
                    if (tab.id != TAB_ALL) {
                        manageCustomTab(tab, palette)
                    }
                    true
                }
            }
            tabsRow.addView(chip, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = (8 * dp).toInt() })
        }

        val addChip = TextView(context).apply {
            text = "+ Tab"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(palette.accent)
            setPadding((12 * dp).toInt(), (7 * dp).toInt(), (12 * dp).toInt(), (7 * dp).toInt())
            background = BlurHelper.createGlassDrawable(palette.glassCard, palette.glassStroke, 18f * dp)
            setOnClickListener { promptCreateTab(palette) }
        }
        tabsRow.addView(addChip)
    }

    private fun promptCreateTab(palette: PaletteColors) {
        val input = EditText(context).apply { hint = "Tab name (e.g., Games, Work)" }
        AlertDialog.Builder(context)
            .setTitle("New Drawer Tab")
            .setView(input)
            .setPositiveButton("Create") { _, _ ->
                val name = input.text?.toString()?.trim().orEmpty()
                if (name.isNotEmpty()) {
                    val prefs = ColorNovaApp.instance.prefsStore
                    val tabs = prefs.loadDrawerTabs()
                    val newTab = DrawerTab(UUID.randomUUID().toString(), name)
                    tabs.add(newTab)
                    prefs.saveDrawerTabs(tabs)
                    activeTabId = newTab.id
                    manageCustomTab(newTab, palette)
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun manageCustomTab(tab: DrawerTab, palette: PaletteColors) {
        val repo = ColorNovaApp.instance.appRepository
        val apps = repo.getVisibleDrawerApps()
        val labels = apps.map { repo.getDisplayLabel(it) }.toTypedArray()
        val checked = BooleanArray(apps.size) { tab.componentKeys.contains(apps[it].componentKey) }
        AlertDialog.Builder(context)
            .setTitle("Apps in \"${tab.name}\"")
            .setMultiChoiceItems(labels, checked) { _, which, isChecked ->
                val key = apps[which].componentKey
                if (isChecked && !tab.componentKeys.contains(key)) {
                    tab.componentKeys.add(key)
                } else if (!isChecked) {
                    tab.componentKeys.remove(key)
                }
            }
            .setPositiveButton("Save") { _, _ ->
                val prefs = ColorNovaApp.instance.prefsStore
                val tabs = prefs.loadDrawerTabs().map { if (it.id == tab.id) tab else it }
                prefs.saveDrawerTabs(tabs)
                rebuildTabs(palette)
                refreshAppsList()
            }
            .setNeutralButton("Delete Tab") { _, _ ->
                val prefs = ColorNovaApp.instance.prefsStore
                val tabs = prefs.loadDrawerTabs().filterNot { it.id == tab.id }
                prefs.saveDrawerTabs(tabs)
                activeTabId = TAB_ALL
                rebuildTabs(palette)
                refreshAppsList()
            }
            .show()
    }

    private fun rebuildSuggestions(palette: PaletteColors) {
        val dp = resources.displayMetrics.density
        val settings = ColorNovaApp.instance.prefsStore.settings
        val repo = ColorNovaApp.instance.appRepository
        suggestionsContainer.removeAllViews()
        suggestionsContainer.background = BlurHelper.createLiquidGlassCard(
            palette.glassCard,
            palette.glassCardBottom,
            palette.glassStroke,
            22f * dp
        )
        suggestionsContainer.setPadding((10 * dp).toInt(), (10 * dp).toInt(), (10 * dp).toInt(), (10 * dp).toInt())

        val header = TextView(context).apply {
            text = "Recent & Suggested"
            setTextColor(palette.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.DEFAULT_BOLD
        }
        suggestionsContainer.addView(header, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = (6 * dp).toInt() })

        suggestionsRow.removeAllViews()
        val suggested = repo.getSuggestedApps(settings.drawerCols.coerceAtMost(5))
        for (app in suggested) {
            val icon = AppIconView(context).apply {
                bind(app, repo.getDisplayLabel(app), settings, palette, showLabel = true, iconScale = 0.88f)
                onIconClick = { onLaunchApp?.invoke(app, this) }
                onIconLongClick = { onAppLongClick?.invoke(app, this) }
            }
            suggestionsRow.addView(icon, LinearLayout.LayoutParams(0, (80 * dp).toInt(), 1f))
        }
        suggestionsContainer.addView(suggestionsRow)
    }

    private fun refreshAppsList() {
        val prefs = ColorNovaApp.instance.prefsStore
        val settings = prefs.settings
        val palette = BlurHelper.resolvePalette(context, settings)
        val repo = ColorNovaApp.instance.appRepository

        var apps = repo.getVisibleDrawerApps()
        if (settings.drawerTabsEnabled && activeTabId != TAB_ALL) {
            val tab = prefs.loadDrawerTabs().firstOrNull { it.id == activeTabId }
            if (tab != null) {
                val allowed = tab.componentKeys.toSet()
                apps = apps.filter { allowed.contains(it.componentKey) }
            }
        }
        if (currentQuery.isNotEmpty()) {
            val q = currentQuery.lowercase()
            apps = apps.filter { repo.getDisplayLabel(it).lowercase().contains(q) }
        }
        displayedApps = apps

        when (settings.drawerLayout) {
            DrawerLayoutMode.VERTICAL_GRID, DrawerLayoutMode.LIST -> {
                horizontalPager.visibility = GONE
                recyclerView.visibility = VISIBLE
                val cols = if (settings.drawerLayout == DrawerLayoutMode.LIST) 1 else settings.drawerCols
                recyclerView.layoutManager = if (cols == 1) {
                    LinearLayoutManager(context)
                } else {
                    GridLayoutManager(context, cols)
                }
                recyclerView.adapter = DrawerAdapter(apps, settings.drawerLayout == DrawerLayoutMode.LIST, palette)
                buildFastScroller(apps, palette)
            }
            DrawerLayoutMode.HORIZONTAL_PAGED -> {
                recyclerView.visibility = GONE
                fastScroller.visibility = GONE
                horizontalPager.visibility = VISIBLE
                val perPage = settings.drawerCols * 5
                val pages = if (apps.isEmpty()) listOf(emptyList()) else apps.chunked(perPage)
                horizontalPager.adapter = PagedDrawerAdapter(pages, settings.drawerCols, palette)
            }
        }
    }

    private fun buildFastScroller(apps: List<AppInfo>, palette: PaletteColors) {
        val settings = ColorNovaApp.instance.prefsStore.settings
        if (!settings.drawerFastScroll || apps.isEmpty()) {
            fastScroller.visibility = GONE
            return
        }
        val dp = resources.displayMetrics.density
        fastScroller.visibility = VISIBLE
        fastScroller.removeAllViews()
        fastScroller.background = BlurHelper.createGlassDrawable(
            Color.argb(45, 255, 255, 255),
            Color.TRANSPARENT,
            12f * dp,
            0
        )
        val repo = ColorNovaApp.instance.appRepository
        val letters = apps.mapNotNull { repo.getDisplayLabel(it).firstOrNull()?.uppercaseChar() }.distinct()
        for (ch in letters) {
            val tv = TextView(context).apply {
                text = ch.toString()
                setTextColor(palette.textSecondary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
            }
            fastScroller.addView(tv, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            ))
        }
        // Interactive drag scrub along A-Z pill
        fastScroller.setOnTouchListener { v, ev ->
            if (ev.actionMasked == MotionEvent.ACTION_DOWN || ev.actionMasked == MotionEvent.ACTION_MOVE) {
                val frac = (ev.y / v.height.coerceAtLeast(1)).coerceIn(0f, 0.999f)
                val letterIdx = (frac * letters.size).toInt().coerceIn(0, letters.size - 1)
                val targetChar = letters[letterIdx]
                val pos = apps.indexOfFirst { repo.getDisplayLabel(it).startsWith(targetChar, ignoreCase = true) }
                if (pos >= 0) {
                    (recyclerView.layoutManager as? LinearLayoutManager)?.scrollToPositionWithOffset(pos, 0)
                        ?: recyclerView.scrollToPosition(pos)
                }
                true
            } else {
                false
            }
        }
    }

    private inner class DrawerAdapter(
        private val items: List<AppInfo>,
        private val isList: Boolean,
        private val palette: PaletteColors
    ) : RecyclerView.Adapter<DrawerAdapter.VH>() {

        inner class VH(val root: View) : RecyclerView.ViewHolder(root)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val dp = resources.displayMetrics.density
            val view = if (isList) {
                LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding((10 * dp).toInt(), (8 * dp).toInt(), (10 * dp).toInt(), (8 * dp).toInt())
                    layoutParams = RecyclerView.LayoutParams(RecyclerView.LayoutParams.MATCH_PARENT, (60 * dp).toInt())
                }
            } else {
                AppIconView(context).apply {
                    layoutParams = RecyclerView.LayoutParams(RecyclerView.LayoutParams.MATCH_PARENT, (96 * dp).toInt())
                }
            }
            return VH(view)
        }

        override fun getItemCount(): Int = items.size

        override fun onBindViewHolder(holder: VH, position: Int) {
            val app = items[position]
            val repo = ColorNovaApp.instance.appRepository
            val settings = ColorNovaApp.instance.prefsStore.settings
            val label = repo.getDisplayLabel(app)
            if (isList) {
                val row = holder.root as LinearLayout
                row.removeAllViews()
                val dp = resources.displayMetrics.density
                val effPack = settings.customIconPacks[app.componentKey]?.takeIf { it.isNotBlank() } ?: settings.iconPackPackage
                val iv = ImageView(context).apply {
                    setImageBitmap(
                        ColorNovaApp.instance.iconPackManager.getIconBitmap(
                            app.componentName,
                            settings.iconShape,
                            effPack,
                            settings.customIconDrawables[app.componentKey],
                            112
                        )
                    )
                }
                val sz = (40 * dp).toInt()
                row.addView(iv, LinearLayout.LayoutParams(sz, sz).apply { marginEnd = (14 * dp).toInt() })
                val tv = TextView(context).apply {
                    text = label
                    setTextColor(palette.textPrimary)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                }
                row.addView(tv)
                row.setOnClickListener { onLaunchApp?.invoke(app, iv) }
                row.setOnLongClickListener {
                    onAppLongClick?.invoke(app, iv)
                    true
                }
            } else {
                val iconView = holder.root as AppIconView
                iconView.bind(app, label, settings, palette, showLabel = true, iconScale = 0.96f)
                iconView.onIconClick = { onLaunchApp?.invoke(app, iconView) }
                iconView.onIconLongClick = { onAppLongClick?.invoke(app, iconView) }
            }
        }
    }

    private inner class PagedDrawerAdapter(
        private val pages: List<List<AppInfo>>,
        private val cols: Int,
        private val palette: PaletteColors
    ) : RecyclerView.Adapter<PagedDrawerAdapter.PageVH>() {

        inner class PageVH(val grid: android.widget.GridLayout) : RecyclerView.ViewHolder(grid)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PageVH {
            val grid = android.widget.GridLayout(context).apply {
                columnCount = cols
                rowCount = 5
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            }
            return PageVH(grid)
        }

        override fun getItemCount(): Int = pages.size

        override fun onBindViewHolder(holder: PageVH, position: Int) {
            val pageApps = pages[position]
            val repo = ColorNovaApp.instance.appRepository
            val settings = ColorNovaApp.instance.prefsStore.settings
            holder.grid.removeAllViews()
            pageApps.forEachIndexed { idx, app ->
                val icon = AppIconView(context).apply {
                    bind(app, repo.getDisplayLabel(app), settings, palette, showLabel = true, iconScale = 0.94f)
                    onIconClick = { onLaunchApp?.invoke(app, this) }
                    onIconLongClick = { onAppLongClick?.invoke(app, this) }
                }
                val lp = android.widget.GridLayout.LayoutParams(
                    android.widget.GridLayout.spec(idx / cols, 1f),
                    android.widget.GridLayout.spec(idx % cols, 1f)
                ).apply {
                    width = 0
                    height = 0
                }
                holder.grid.addView(icon, lp)
            }
        }
    }

    companion object {
        private const val TAB_ALL = "__ALL__"
    }
}
